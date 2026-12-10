/*
 * MurderMystery - Find the murderer, kill him and survive!
 * Copyright (c) 2022  Plugily Projects - maintained by Tigerpanzer_02 and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package plugily.projects.murdermystery.handlers.lobby;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import plugily.projects.minigamesbox.classic.utils.configuration.ConfigUtils;
import plugily.projects.murdermystery.Main;

import java.util.logging.Level;

/**
 * The shared network lobby, ported from the BedWars1058 fork.
 * <p>
 * BedWars1058 stores the main lobby in {@code lobbyLoc} and sends every player
 * there when they leave an arena or when a game ends. MurderMystery keeps the
 * same value in {@code lobby.yml} so {@code /mma setlobby} does not rewrite the
 * commented {@code config.yml}.
 *
 * @author Plugily Projects
 */
public class LobbyManager {

  private final Main plugin;
  private String rawLocation = "";
  private Location lobbyLocation;
  private boolean voidTeleportEnabled;
  private int voidTeleportHeight;

  public LobbyManager(Main plugin) {
    this.plugin = plugin;
    reload();
  }

  /**
   * Re-reads the lobby location from {@code lobby.yml}.
   */
  public void reload() {
    FileConfiguration config = config();
    rawLocation = config.getString("Location", "");
    lobbyLocation = parse(rawLocation);
    voidTeleportEnabled = config.getBoolean("Void-Teleport.Enabled", true);
    voidTeleportHeight = config.getInt("Void-Teleport.Height", 0);
    if(isSet()) {
      // The world may have just been loaded, keep its spawn at the lobby
      Bukkit.getScheduler().runTask(plugin, this::applyWorldSpawn);
    }
  }

  /**
   * @return true when a lobby location is configured and its world is loaded
   */
  public boolean isSet() {
    return getLobbyLocation() != null;
  }

  /**
   * @return a copy of the shared lobby location or null when it is not set
   */
  public Location getLobbyLocation() {
    if(lobbyLocation == null || lobbyLocation.getWorld() == null) {
      // The world may have been loaded after this plugin started
      lobbyLocation = parse(rawLocation);
    }
    return lobbyLocation == null ? null : lobbyLocation.clone();
  }

  /**
   * @return lobby world name or an empty string
   */
  public String getWorldName() {
    Location location = getLobbyLocation();
    return location == null || location.getWorld() == null ? "" : location.getWorld().getName();
  }

  /**
   * @return serialized lobby location or an empty string when it is not set
   */
  public String getSerializedLocation() {
    Location location = getLobbyLocation();
    return location == null ? "" : serialize(location);
  }

  /**
   * @param player player to check
   * @return true when the player is in the lobby world
   */
  public boolean isInLobbyWorld(Player player) {
    Location location = getLobbyLocation();
    return location != null && player != null && player.getWorld() != null
        && player.getWorld().equals(location.getWorld());
  }

  public boolean isVoidTeleportEnabled() {
    return voidTeleportEnabled;
  }

  public int getVoidTeleportHeight() {
    return voidTeleportHeight;
  }

  /**
   * Sets the lobby world spawn to the lobby location, like BedWars1058 does, so
   * vanilla respawns also end up at the lobby.
   */
  public void applyWorldSpawn() {
    Location location = getLobbyLocation();
    if(location == null || location.getWorld() == null) {
      return;
    }
    if(plugin.getArenaWorldManager() != null
        && plugin.getArenaWorldManager().isArenaWorld(location.getWorld().getName())) {
      return;
    }
    location.getWorld().setSpawnLocation(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    if(location.getWorld().getPVP()) {
      //the shared lobby is a safe zone, players cannot hurt each other here
      location.getWorld().setPVP(false);
    }
    if(plugin.getWeatherHandler() != null && plugin.getWeatherHandler().isHandledWorld(location.getWorld())) {
      plugin.getWeatherHandler().clearWorld(location.getWorld());
    }
  }

  /**
   * Sets and saves the shared lobby location.
   *
   * @param location new lobby location
   * @return true when it was saved
   */
  public boolean setLobbyLocation(Location location) {
    if(location == null || location.getWorld() == null) {
      return false;
    }
    lobbyLocation = location.clone();
    rawLocation = serialize(lobbyLocation);
    FileConfiguration config = config();
    config.set("Location", rawLocation);
    save(config);
    applyWorldSpawn();
    return true;
  }

  private void save(FileConfiguration config) {
    // Keep a header because a Bukkit YAML save does not keep the original comments
    config.options().header(
        "MurderMystery shared lobby.\n"
            + "Every arena sends players here when they leave or when a game ends.\n"
            + "Set it in game with /mma setlobby (stand where players should appear).\n"
            + "Format: world,x,y,z,yaw,pitch\n"
            + "Leave the value empty to fall back to each arena's own endlocation.");
    ConfigUtils.saveConfig(plugin, config, "lobby");
  }

  private FileConfiguration config() {
    return ConfigUtils.getConfig(plugin, "lobby");
  }

  private Location parse(String serialized) {
    if(serialized == null || serialized.trim().isEmpty()) {
      return null;
    }
    String[] parts = serialized.split(",");
    if(parts.length < 4) {
      return null;
    }
    World world = Bukkit.getWorld(parts[0].trim());
    if(world == null) {
      plugin.getLogger().log(Level.FINE, "[Lobby] World ''{0}'' of the lobby is not loaded yet.", parts[0]);
      return null;
    }
    try {
      double x = Double.parseDouble(parts[1]);
      double y = Double.parseDouble(parts[2]);
      double z = Double.parseDouble(parts[3]);
      float yaw = parts.length > 4 ? Float.parseFloat(parts[4]) : 0f;
      float pitch = parts.length > 5 ? Float.parseFloat(parts[5]) : 0f;
      return new Location(world, x, y, z, yaw, pitch);
    } catch(NumberFormatException exception) {
      plugin.getLogger().warning("[Lobby] Invalid lobby location '" + serialized + "' in lobby.yml.");
      return null;
    }
  }

  private String serialize(Location location) {
    return location.getWorld().getName() + "," + round(location.getX()) + "," + round(location.getY()) + ","
        + round(location.getZ()) + "," + round(location.getYaw()) + "," + round(location.getPitch());
  }

  private double round(double value) {
    return Math.round(value * 100.0D) / 100.0D;
  }
}

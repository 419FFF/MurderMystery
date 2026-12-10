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

package plugily.projects.murdermystery.arena.world;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.Arena;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/**
 * Handles arena maps for a multi arena setup.
 * <p>
 * Every arena can use its own map template. When {@code Clone-Maps} is enabled the
 * template is copied/cloned to the arena world name, so the same map can be used by
 * multiple arenas at the same time and every game starts on a fresh copy.
 * <p>
 * Supported map sources:
 * <ul>
 *   <li>Slime World Manager / Advanced Slime World Manager / SlimePaper (slime maps)</li>
 *   <li>Normal world folders inside the server directory</li>
 * </ul>
 * After every game the arena world is unloaded and loaded again, which fully resets
 * the map (blocks, chests, entities) instead of restoring it block by block. Servers
 * that tick worlds in parallel (WindSpigot) cannot unload worlds at runtime without
 * crashing, so on those the transient entities are cleaned in place instead.
 *
 * @author Plugily Projects
 */
public class ArenaWorldManager {

  private final Main plugin;
  private final Map<String, ArenaWorldData> arenaWorlds = new HashMap<>();
  private final List<ArenaWorldAdapter> adapters = new ArrayList<>();
  private final Set<String> warnedWorlds = new java.util.HashSet<>();

  private boolean enabled;
  private boolean cloneMaps;
  private boolean resetAfterGame;
  private boolean deleteOnDisable;
  private boolean shuttingDown;
  private boolean safeWorldUnload = true;

  public ArenaWorldManager(Main plugin) {
    this.plugin = plugin;
  }

  /**
   * Reads the configuration and detects map adapters.
   */
  public void init() {
    FileConfiguration config = plugin.getConfig();
    enabled = config.getBoolean("World-Manager.Enabled", true);
    cloneMaps = config.getBoolean("World-Manager.Clone-Maps", true);
    resetAfterGame = config.getBoolean("World-Manager.Reset-After-Game", true);
    deleteOnDisable = config.getBoolean("World-Manager.Delete-Worlds-On-Disable", false);

    adapters.clear();
    SlimeWorldAdapter slime = SlimeWorldAdapter.create(plugin.getLogger());
    if(slime != null) {
      adapters.add(slime);
    }
    adapters.add(new BukkitFolderAdapter());

    safeWorldUnload = supportsRuntimeWorldUnload();
    if(!safeWorldUnload) {
      plugin.getLogger().warning("[Arena Worlds] This server ticks worlds in parallel (WindSpigot style). "
          + "Unloading arena worlds at runtime crashes the server, so map worlds are cleaned in place after every game instead.");
    }

    if(!enabled) {
      plugin.getDebugger().debug("[Arena Worlds] World management is disabled, arenas will use their world as it is.");
    }
  }

  /**
   * Some 1.8 forks (WindSpigot) keep ticking a world after it was unloaded, which
   * makes runtime world unloading crash the server with a null chunk provider.
   *
   * @return true when worlds can be unloaded and loaded again at runtime
   */
  private boolean supportsRuntimeWorldUnload() {
    try {
      Class.forName("com.windpvp.windspigot.world.WorldTickManager");
      return false;
    } catch(ClassNotFoundException ignored) {
      // not WindSpigot
    }
    return !Bukkit.getVersion().toLowerCase(Locale.ENGLISH).contains("windspigot");
  }

  /**
   * Loads the world of the given arena.
   *
   * @param arenaId     arena identifier
   * @param runtimeName world name the arena should run in
   * @param mapName     stored map template, may be null/empty to use the runtime name
   * @return loaded world or null if it does not exist and could not be loaded
   */
  public World loadArenaWorld(String arenaId, String runtimeName, String mapName) {
    return loadArenaWorld(arenaId, runtimeName, mapName, false);
  }

  /**
   * @param forceClone true to clone the map even when world management is disabled or clone maps is off,
   *                   used for generated arena copies such as infection arenas
   * @see #loadArenaWorld(String, String, String)
   */
  public World loadArenaWorld(String arenaId, String runtimeName, String mapName, boolean forceClone) {
    String runtime = sanitize(runtimeName == null || runtimeName.isEmpty() ? arenaId : runtimeName);
    String map = sanitize(mapName == null || mapName.isEmpty() ? runtime : mapName);

    World loaded = Bukkit.getWorld(runtime);
    if(loaded != null) {
      arenaWorlds.putIfAbsent(arenaId, new ArenaWorldData(runtime, map, !runtime.equals(map)));
      applyWorldSettings(loaded);
      return loaded;
    }

    if(!enabled && !forceClone) {
      return null;
    }

    boolean clone = cloneMaps || forceClone;
    for(ArenaWorldAdapter adapter : adapters) {
      if(!adapter.exists(map)) {
        continue;
      }
      try {
        World world = adapter.load(map, clone ? runtime : map);
        boolean cloned = !world.getName().equals(map);
        arenaWorlds.put(arenaId, new ArenaWorldData(world.getName(), map, cloned));
        plugin.getDebugger().debug("[Arena Worlds] Loaded arena {0} world {1} from map {2} using {3}",
            arenaId, world.getName(), map, adapter.getName());
        applyWorldSettings(world);
        return world;
      } catch(ArenaWorldException exception) {
        plugin.getLogger().log(Level.WARNING, "[Arena Worlds] Could not load map '" + map + "' via "
            + adapter.getName() + " for arena " + arenaId + ": " + exception.getMessage());
      }
    }

    plugin.getLogger().warning("[Arena Worlds] Arena " + arenaId + " has no valid world/map '"
        + map + "'. Use /murdermysteryadmin setuparena " + arenaId + " to create one.");
    return null;
  }


  /**
   * Reloads the arena world to fully restore the map. Called after a game ended.
   *
   * @param arena arena to restore
   */
  public void resetArenaWorld(Arena arena) {
    ArenaWorldData data = arenaWorlds.get(arena.getId());
    if(!resetAfterGame || shuttingDown || data == null) {
      return;
    }
    if(!enabled && !data.isCloned()) {
      return;
    }

    World world = Bukkit.getWorld(data.getRuntimeName());
    if(world == null) {
      reloadArenaWorld(arena, data);
      return;
    }
    if(!world.getPlayers().isEmpty()) {
      plugin.getDebugger().debug("[Arena Worlds] Skipped reset of world {0} because players are still inside.", world.getName());
      return;
    }

    plugin.getDebugger().debug("[Arena Worlds] Resetting world {0} of arena {1}", world.getName(), arena.getId());
    cleanArenaWorld(world);
    if(!safeWorldUnload) {
      plugin.getDebugger().debug("[Arena Worlds] Cleaned world {0} of arena {1} in place, this server cannot unload worlds at runtime", world.getName(), arena.getId());
      return;
    }
    if(!Bukkit.unloadWorld(world, false)) {
      if(warnedWorlds.add(world.getName())) {
        plugin.getLogger().warning("[Arena Worlds] Could not unload world '" + world.getName()
            + "' of arena " + arena.getId() + ". The main world cannot be used as an arena map if it should be reset.");
      }
      return;
    }
    if(data.isCloned()) {
      deleteWorldFolder(new File(Bukkit.getWorldContainer(), data.getRuntimeName()));
    }
    reloadArenaWorld(arena, data);
  }

  /**
   * @param arenaId arena identifier
   * @return world the arena is running in, may be null
   */
  public World getArenaWorld(String arenaId) {
    ArenaWorldData data = arenaWorlds.get(arenaId);
    if(data == null) {
      return Bukkit.getWorld(arenaId);
    }
    return Bukkit.getWorld(data.getRuntimeName());
  }

  /**
   * @param arenaId arena identifier
   * @return true if the arena world is managed by this manager
   */
  public boolean isManaged(String arenaId) {
    return arenaWorlds.containsKey(arenaId);
  }

  /**
   * @param worldName world name to check
   * @return true when the world is used as an arena world
   */
  public boolean isArenaWorld(String worldName) {
    if(worldName == null) {
      return false;
    }
    for(ArenaWorldData data : arenaWorlds.values()) {
      if(data.getRuntimeName().equalsIgnoreCase(worldName)) {
        return true;
      }
    }
    return false;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setShuttingDown(boolean shuttingDown) {
    this.shuttingDown = shuttingDown;
  }

  /**
   * Unloads all managed arena worlds (used on plugin disable).
   */
  public void unloadAll() {
    shuttingDown = true;
    World fallback = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
    for(ArenaWorldData data : new ArrayList<>(arenaWorlds.values())) {
      World world = Bukkit.getWorld(data.getRuntimeName());
      if(world != null) {
        for(Player player : new ArrayList<>(world.getPlayers())) {
          if(fallback != null && !fallback.equals(world)) {
            player.teleport(fallback.getSpawnLocation());
          }
        }
        if(safeWorldUnload) {
          Bukkit.unloadWorld(world, false);
        }
      }
      if(safeWorldUnload && data.isCloned() && deleteOnDisable) {
        deleteWorldFolder(new File(Bukkit.getWorldContainer(), data.getRuntimeName()));
      }
    }
    arenaWorlds.clear();
  }

  /**
   * @return all known maps, used for tab completion
   */
  public List<String> getMaps() {
    Set<String> maps = new LinkedHashSet<>();
    for(ArenaWorldAdapter adapter : adapters) {
      maps.addAll(adapter.getMaps());
    }
    return new ArrayList<>(maps);
  }

  /**
   * Parses a serialized location and binds it to the given arena world.
   *
   * @param arenaId    arena identifier
   * @param serialized location string like {@code world,10,60,10,0,0}
   * @return location or null if it is invalid
   */
  public Location parseLocation(String arenaId, String serialized) {
    return parseLocation(arenaId, serialized, false);
  }

  /**
   * Parses a serialized location.
   *
   * @param arenaId         arena identifier
   * @param serialized      location string like {@code world,10,60,10,0,0}
   * @param keepStoredWorld true to keep the world written in the string when that
   *                        world is loaded. Used for locations that may point at
   *                        the shared lobby (arena end location).
   * @return location or null if it is invalid
   */
  public Location parseLocation(String arenaId, String serialized, boolean keepStoredWorld) {
    if(serialized == null || serialized.trim().isEmpty()) {
      return null;
    }
    String[] parts = serialized.split(",");
    if(parts.length < 4) {
      return null;
    }
    World world = keepStoredWorld ? Bukkit.getWorld(parts[0].trim()) : null;
    if(world == null) {
      World arenaWorld = getArenaWorld(arenaId);
      world = arenaWorld == null ? Bukkit.getWorld(parts[0].trim()) : arenaWorld;
    }
    if(world == null) {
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
      return null;
    }
  }

  /**
   * Re-binds a location to the arena world if needed.
   *
   * @param arenaId  arena identifier
   * @param location location to bind
   * @return location with the arena world
   */
  public Location bindLocation(String arenaId, Location location) {
    if(location == null) {
      return null;
    }
    World world = getArenaWorld(arenaId);
    if(world != null && !world.equals(location.getWorld())) {
      location.setWorld(world);
    }
    return location;
  }

  /**
   * Creates an empty void world, used by the arena setup.
   *
   * @param name world name
   * @return created world or null
   */
  public World createVoidWorld(String name) {
    World world = Bukkit.getWorld(name);
    if(world != null) {
      applyWorldSettings(world);
      return world;
    }
    WorldCreator creator = new WorldCreator(name);
    creator.type(WorldType.FLAT);
    creator.generatorSettings("3;minecraft:air");
    creator.generateStructures(false);
    world = Bukkit.createWorld(creator);
    if(world != null) {
      world.setSpawnLocation(0, 64, 0);
      world.setDifficulty(org.bukkit.Difficulty.NORMAL);
      applyWorldSettings(world);
    }
    return world;
  }

  /**
   * Deletes a world folder recursively.
   *
   * @param folder folder to delete
   */
  public void deleteWorldFolder(File folder) {
    if(!folder.exists()) {
      return;
    }
    File[] files = folder.listFiles();
    if(files != null) {
      for(File file : files) {
        if(file.isDirectory()) {
          deleteWorldFolder(file);
        } else if(!file.delete()) {
          plugin.getLogger().warning("[Arena Worlds] Could not delete file " + file.getAbsolutePath());
        }
      }
    }
    if(!folder.delete()) {
      plugin.getLogger().warning("[Arena Worlds] Could not delete folder " + folder.getAbsolutePath());
    }
  }

  public String getRuntimeWorldName(String arenaId) {
    ArenaWorldData data = arenaWorlds.get(arenaId);
    return data == null ? null : data.getRuntimeName();
  }

  public String getMapName(String arenaId) {
    ArenaWorldData data = arenaWorlds.get(arenaId);
    return data == null ? null : data.getMapName();
  }

  private void reloadArenaWorld(Arena arena, ArenaWorldData data) {
    World fresh = loadArenaWorld(arena.getId(), data.getRuntimeName(), data.getMapName(), data.isCloned());
    if(fresh == null) {
      plugin.getLogger().warning("[Arena Worlds] Arena " + arena.getId() + " world could not be reloaded, the arena stays disabled.");
      arena.setReady(false);
      return;
    }
    arena.rebindWorlds(fresh);
    // Sign locations hold a World instance, reload them so they point to the new one
    plugin.getSignManager().loadSigns();
    plugin.getSignManager().updateSigns();
  }

  private String sanitize(String name) {
    return name == null ? "" : name.trim().replace(' ', '_');
  }

  /**
   * Applies the MurderMystery world settings to a freshly loaded arena world.
   * Copied map worlds may still be saved while raining and inherit pvp from
   * server.properties. Pvp is only enabled while a round is running, so lobby
   * areas of the world can never hurt players.
   *
   * @param world loaded world
   */
  private void applyWorldSettings(World world) {
    // Melee pvp is enabled again by StartingState/InGameState for each round,
    // every other player damage is still cancelled by ArenaEvents.
    if(world.getPVP()) {
      world.setPVP(false);
      plugin.getDebugger().debug("[Arena Worlds] Disabled pvp in world {0}, it is only enabled while a round is running.", world.getName());
    }
    if(plugin.getWeatherHandler() != null && plugin.getWeatherHandler().isHandledWorld(world)) {
      plugin.getWeatherHandler().clearWorld(world);
    }
  }

  /**
   * Removes transient entities (dropped items, arrows, experience, tnt, invisible
   * armor stands) of an arena world. Used as the in place map reset on servers that
   * cannot unload worlds at runtime.
   *
   * @param world world to clean
   */
  private void cleanArenaWorld(World world) {
    for(Entity entity : new ArrayList<>(world.getEntities())) {
      if(entity instanceof Player) {
        continue;
      }
      if(entity instanceof Item || entity instanceof Arrow || entity instanceof ExperienceOrb
          || entity instanceof TNTPrimed || entity instanceof FallingBlock) {
        entity.remove();
        continue;
      }
      if(entity instanceof ArmorStand && !((ArmorStand) entity).isVisible()) {
        entity.remove();
      }
    }
  }

  /**
   * Holds the world information of one arena.
   */
  public static class ArenaWorldData {

    private final String runtimeName;
    private final String mapName;
    private final boolean cloned;

    public ArenaWorldData(String runtimeName, String mapName, boolean cloned) {
      this.runtimeName = runtimeName;
      this.mapName = mapName;
      this.cloned = cloned;
    }

    public String getRuntimeName() {
      return runtimeName;
    }

    public String getMapName() {
      return mapName;
    }

    public boolean isCloned() {
      return cloned;
    }
  }
}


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

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import plugily.projects.minigamesbox.classic.utils.version.VersionUtils;
import plugily.projects.murdermystery.Main;

/**
 * Keeps players in the shared lobby. Mirrors BedWars1058's lobby void teleport:
 * falling out of the lobby world puts the player back at the lobby location.
 *
 * @author Plugily Projects
 */
public class LobbyListener implements Listener {

  private final Main plugin;

  public LobbyListener(Main plugin) {
    this.plugin = plugin;
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
  }

  /**
   * Lobby players must never be damaged by other players. Arena players are
   * handled by {@code ArenaEvents}, which cancels every player hit as well.
   *
   * @param event damage event
   */
  @EventHandler(ignoreCancelled = true)
  public void onLobbyDamage(EntityDamageByEntityEvent event) {
    if(!(event.getEntity() instanceof Player)) {
      return;
    }
    LobbyManager lobby = plugin.getLobbyManager();
    Player victim = (Player) event.getEntity();
    if(lobby == null || !lobby.isInLobbyWorld(victim) || plugin.getArenaRegistry().getArena(victim) != null) {
      return;
    }
    if(isPlayerDamage(event.getDamager())) {
      event.setCancelled(true);
    }
  }

  /**
   * Players in the shared lobby take no environmental damage such as fall damage.
   * Void damage stays so the void teleport can still work.
   *
   * @param event damage event
   */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onLobbyEnvironmentDamage(org.bukkit.event.entity.EntityDamageEvent event) {
    if(!(event.getEntity() instanceof Player)
        || event.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.VOID) {
      return;
    }
    if(isInLobbyForFood((Player) event.getEntity())) {
      event.setCancelled(true);
    }
  }

  /**
   * Players always join at the lobby spawn instead of where they logged out.
   *
   * @param event join event
   */
  @EventHandler(priority = EventPriority.MONITOR)
  public void onLobbyJoin(org.bukkit.event.player.PlayerJoinEvent event) {
    Player player = event.getPlayer();
    // delayed so other plugins that move players on join cannot override it
    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      if(!player.isOnline() || plugin.getArenaRegistry().getArena(player) != null) {
        return;
      }
      LobbyManager lobby = plugin.getLobbyManager();
      Location target = lobby == null ? null : lobby.getLobbyLocation();
      if(target == null) {
        org.bukkit.World main = plugin.getServer().getWorlds().isEmpty() ? null : plugin.getServer().getWorlds().get(0);
        if(main == null) {
          return;
        }
        target = main.getSpawnLocation();
      }
      VersionUtils.teleport(player, target);
    }, 2L);
  }

  private boolean isPlayerDamage(Entity damager) {
    if(damager instanceof Player) {
      return true;
    }
    return damager instanceof Projectile && ((Projectile) damager).getShooter() instanceof Player;
  }

  /**
   * The shared lobby must stay intact, so players cannot break blocks there.
   * Arena players are handled by {@code PluginEvents#onBlockBreak(BlockBreakEvent)}.
   *
   * @param event block break event
   */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onLobbyBlockBreak(BlockBreakEvent event) {
    if(!isProtectedLobbyPlayer(event.getPlayer())) {
      return;
    }
    event.setCancelled(true);
  }

  /**
   * Same as {@link #onLobbyBlockBreak(BlockBreakEvent)} for placing blocks.
   *
   * @param event block place event
   */
  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  public void onLobbyBlockPlace(BlockPlaceEvent event) {
    if(!isProtectedLobbyPlayer(event.getPlayer())) {
      return;
    }
    event.setCancelled(true);
  }

  /**
   * Hunger never drops for players in the shared lobby.
   *
   * @param event food level change event
   */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onLobbyFoodChange(FoodLevelChangeEvent event) {
    if(!(event.getEntity() instanceof Player)) {
      return;
    }
    Player player = (Player) event.getEntity();
    if(!isInLobbyForFood(player)) {
      return;
    }
    if(event.getFoodLevel() < player.getFoodLevel()) {
      event.setCancelled(true);
      player.setFoodLevel(20);
      player.setSaturation(20f);
    }
  }

  /**
   * @param player player to check
   * @return true when the player is in the shared lobby world and not in an arena
   */
  private boolean isInLobbyForFood(Player player) {
    LobbyManager lobby = plugin.getLobbyManager();
    return lobby != null && lobby.isInLobbyWorld(player) && plugin.getArenaRegistry().getArena(player) == null;
  }

  /**
   * @param player player to check
   * @return true when the player is in the lobby world and may not modify it
   */
  private boolean isProtectedLobbyPlayer(Player player) {
    LobbyManager lobby = plugin.getLobbyManager();
    if(lobby == null || !lobby.isInLobbyWorld(player)) {
      return false;
    }
    return plugin.getArenaRegistry().getArena(player) == null;
  }

  @EventHandler(ignoreCancelled = true)
  public void onMove(PlayerMoveEvent event) {
    LobbyManager lobby = plugin.getLobbyManager();
    if(lobby == null || !lobby.isVoidTeleportEnabled() || event.getTo() == null) {
      return;
    }
    if(event.getTo().getY() > lobby.getVoidTeleportHeight()) {
      return;
    }
    Player player = event.getPlayer();
    if(plugin.getArenaRegistry().getArena(player) != null) {
      return;
    }
    if(!lobby.isInLobbyWorld(player)) {
      return;
    }
    Location location = lobby.getLobbyLocation();
    if(location == null) {
      return;
    }
    VersionUtils.teleport(player, location);
  }
}

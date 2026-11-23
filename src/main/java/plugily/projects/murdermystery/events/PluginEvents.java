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

package plugily.projects.murdermystery.events;

import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Vector;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.utils.version.ServerVersion;
import plugily.projects.minigamesbox.classic.utils.version.VersionUtils;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XMaterial;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XSound;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.Arena;
import plugily.projects.murdermystery.arena.ArenaUtils;
import plugily.projects.murdermystery.arena.role.Role;

/**
 * @author Plajer
 * <p>Created at 05.08.2018
 */
public class PluginEvents implements Listener {

  private final Main plugin;

  public PluginEvents(Main plugin) {
    this.plugin = plugin;
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
  }

  @EventHandler
  public void onSwordThrow(PlayerInteractEvent event) {
    if(event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK || event.getAction() == Action.PHYSICAL) {
      return;
    }
    Player attacker = event.getPlayer();
    Arena arena = plugin.getArenaRegistry().getArena(attacker);
    if(arena == null) {
      return;
    }

    IUser attackerUser = plugin.getUserManager().getUser(attacker);
    if(!Role.isRole(Role.MURDERER, attackerUser, arena)) {
      return;
    }

    ItemStack murdererSword = plugin.getSwordSkinManager().getMurdererSword(attacker);

    if(murdererSword == null) {
      return;
    }

    if(VersionUtils.getItemInHand(attacker).getType() != murdererSword.getType()) {
      return;
    }
    if(attackerUser.getCooldown("sword_shoot") > 0) {
      return;
    }
    createFlyingSword(attacker, attackerUser);

    int swordFlyCooldown = plugin.getConfig().getInt("Sword.Cooldown.Fly", 5);
    if(swordFlyCooldown <= 0) {
      return;
    }
    attackerUser.setCooldown("sword_shoot", swordFlyCooldown);
    int swordAttackCooldown = plugin.getConfig().getInt("Sword.Cooldown.Attack", 1);
    attackerUser.setCooldown("sword_attack", swordAttackCooldown);
    VersionUtils.setMaterialCooldown(attacker, plugin.getSwordSkinManager().getMurdererSword(attacker).getType(), 20 * swordAttackCooldown);
    plugin.getBukkitHelper().applyActionBarCooldown(attacker, swordFlyCooldown);
  }

  /**
   * Calls a boolean setter that does not exist on 1.8 (e.g. ArmorStand#setSilent).
   *
   * @param target object to call the method on
   * @param method method name
   * @param value  value to set
   */
  private void invokeBoolean(Object target, String method, boolean value) {
    try {
      target.getClass().getMethod(method, boolean.class).invoke(target, value);
    } catch(Exception ignored) {
      // method does not exist on this server version
    }
  }

  private void createFlyingSword(Player attacker, IUser attackerUser) {
    Location loc = attacker.getLocation();
    Vector vec = loc.getDirection();
    vec.normalize().multiply(plugin.getConfig().getDouble("Sword.Speed", 0.65));
    Location standStart = plugin.getBukkitHelper().rotateAroundAxisY(new Vector(1.0D, 0.0D, 0.0D), loc.getYaw()).toLocation(attacker.getWorld()).add(loc);
    standStart.setYaw(loc.getYaw());
    ArmorStand stand = (ArmorStand) attacker.getWorld().spawnEntity(standStart, EntityType.ARMOR_STAND);
    stand.setVisible(false);
    if(ServerVersion.Version.isCurrentHigher(ServerVersion.Version.v1_8_8)) {
      invokeBoolean(stand, "setInvulnerable", true);
      invokeBoolean(stand, "setSilent", true);
    }

    VersionUtils.setItemInHand(stand, plugin.getSwordSkinManager().getMurdererSword(attacker));

    stand.setRightArmPose(new EulerAngle(Math.toRadians(350.0), Math.toRadians(loc.getPitch() * -1.0), Math.toRadians(90.0)));
    VersionUtils.setCollidable(stand, false);

    stand.setGravity(false);
    stand.setRemoveWhenFarAway(true);

    if(ServerVersion.Version.isCurrentEqualOrHigher(ServerVersion.Version.v1_8_8)) {
      stand.setMarker(true);
    }

    Location initialise = plugin.getBukkitHelper().rotateAroundAxisY(new Vector(-0.8D, 1.45D, 0.0D), loc.getYaw()).toLocation(attacker.getWorld()).add(standStart)
      .add(plugin.getBukkitHelper().rotateAroundAxisY(plugin.getBukkitHelper().rotateAroundAxisX(new Vector(0.0D, 0.0D, 1.0D), loc.getPitch()), loc.getYaw()));
    int maxRange = plugin.getConfig().getInt("Sword.Fly.Max-Range", 0);
    double maxHitRange = plugin.getConfig().getDouble("Sword.Fly.Radius", 0.5);
    double nearMissRange = plugin.getConfig().getDouble("Achievements.Near-Miss-Radius", 2.5D);
    final java.util.Set<java.util.UUID> nearPlayers = new java.util.HashSet<>();
    new BukkitRunnable() {
      boolean hit;

      @Override
      public void run() {
        // The sword only flies until the arena ends, the murderer leaves or it hits
        // a player or a block - no time or distance limit by default.
        Arena currentArena = plugin.getArenaRegistry().getArena(attacker);
        if(!plugin.isEnabled() || !attacker.isOnline() || currentArena == null
            || currentArena.getArenaState() != IArenaState.IN_GAME) {
          removeSword();
          return;
        }
        VersionUtils.teleport(stand, standStart.add(vec));
        initialise.add(vec);
        for(Entity entity : new java.util.ArrayList<>(initialise.getWorld().getNearbyEntities(initialise, maxHitRange, maxHitRange, maxHitRange))) {
          if(!(entity instanceof Player)) {
            continue;
          }
          Player victim = (Player) entity;
          Arena victimArena = plugin.getArenaRegistry().getArena(victim);
          if(victimArena == null || plugin.getUserManager().getUser(victim).isSpectator() || victim.equals(attacker)) {
            continue;
          }
          hit = true;
          killBySword(currentArena, attackerUser, victim);
          removeSword();
          return;
        }
        initialise.getWorld().getNearbyEntities(initialise, nearMissRange, nearMissRange, nearMissRange)
          .forEach(entity -> {
            if(entity instanceof Player && !entity.equals(attacker)) {
              nearPlayers.add(entity.getUniqueId());
            }
          });
        boolean blockHit = initialise.getBlock().getType().isSolid();
        // Safety cap only, way beyond any arena map, so a sword shot over the void
        // cannot load chunks forever
        int hardLimit = maxRange > 0 ? maxRange : 512;
        boolean outOfRange = loc.distance(initialise) > hardLimit;
        boolean outOfWorld = initialise.getY() < 0 || initialise.getY() > attacker.getWorld().getMaxHeight();
        if(blockHit || outOfRange || outOfWorld) {
          removeSword();
          if(!hit && !nearPlayers.isEmpty()) {
            java.util.List<Player> dodged = new java.util.ArrayList<>();
            for(java.util.UUID uuid : nearPlayers) {
              Player player = org.bukkit.Bukkit.getPlayer(uuid);
              if(player != null && player.isOnline()) {
                dodged.add(player);
              }
            }
            plugin.getAchievementManager().handleSwordNearMiss(attacker, dodged);
          }
        }
      }

      private void removeSword() {
        cancel();
        if(stand.isValid()) {
          stand.remove();
        }
      }
    }.runTaskTimer(plugin, 0, 1);
  }

  private void killBySword(Arena arena, IUser attackerUser, Player victim) {
    Arena victimArena = plugin.getArenaRegistry().getArena(victim);
    if(victimArena == null) {
      return;
    }
    IUser user = plugin.getUserManager().getUser(victim);

    // check if victim is murderer
    if(Role.isRole(Role.MURDERER, user, victimArena)) {
      return;
    }
    XSound.ENTITY_PLAYER_DEATH.play(victim.getLocation(), 50, 1);
    Player attacker = attackerUser.getPlayer();
    if(attacker != null) {
      plugin.getAchievementManager().markDamager(victim, attacker);
    }
    victim.damage(100.0);
    if(attacker != null) {
      plugin.getAchievementManager().handleSwordThrowKill(attacker, victim);
    }
    attackerUser.adjustStatistic("LOCAL_KILLS", 1);
    attackerUser.adjustStatistic("KILLS", 1);
    arena.adjustContributorValue(Role.DETECTIVE, user, plugin.getRandom().nextInt(2));
    ArenaUtils.addScore(attackerUser, ArenaUtils.ScoreAction.KILL_PLAYER, 0);
    if(Role.isRole(Role.ANY_DETECTIVE, user, victimArena) && arena.lastAliveDetective()) {
      if(Role.isRole(Role.FAKE_DETECTIVE, user, victimArena)) {
        arena.setCharacter(Arena.CharacterType.FAKE_DETECTIVE, null);
      }
      ArenaUtils.dropBowAndAnnounce(arena, victim);
    }
  }

  @EventHandler(priority = EventPriority.HIGH)
  // highest priority to fully protect our game
  public void onBlockBreak(BlockBreakEvent event) {
    Arena arena = plugin.getArenaRegistry().getArena(event.getPlayer());
    if(arena == null) {
      return;
    }
    event.setCancelled(true);
  }

  @EventHandler(priority = EventPriority.HIGH)
  // highest priority to fully protect our game
  public void onBuild(BlockPlaceEvent event) {
    Arena arena = plugin.getArenaRegistry().getArena(event.getPlayer());
    if(arena == null) {
      return;
    }
    event.setCancelled(true);
  }
}

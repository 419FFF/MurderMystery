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

package plugily.projects.murdermystery.arena;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.api.arena.IPluginArena;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.arena.PluginArenaEvents;
import plugily.projects.minigamesbox.classic.handlers.items.SpecialItem;
import plugily.projects.minigamesbox.classic.handlers.language.MessageBuilder;
import plugily.projects.minigamesbox.classic.handlers.language.TitleBuilder;
import plugily.projects.minigamesbox.classic.utils.misc.complement.ComplementAccessor;
import plugily.projects.minigamesbox.classic.utils.version.ServerVersion;
import plugily.projects.minigamesbox.classic.utils.version.VersionUtils;
import plugily.projects.minigamesbox.classic.utils.version.events.api.PlugilyEntityPickupItemEvent;
import plugily.projects.minigamesbox.classic.utils.version.events.api.PlugilyPlayerPickupArrow;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XPotion;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XSound;
import plugily.projects.minigamesbox.classic.utils.version.xseries.inventory.XInventoryView;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.api.events.game.MurderGameGetBowEvent;
import plugily.projects.murdermystery.api.events.game.MurderGameGoldPickupEvent;
import plugily.projects.murdermystery.arena.infection.InfectionGame;
import plugily.projects.murdermystery.arena.managers.MapRestorerManager;
import plugily.projects.murdermystery.arena.role.Role;
import plugily.projects.murdermystery.arena.special.pray.PrayerRegistry;
import plugily.projects.murdermystery.utils.ItemPosition;

/**
 * @author Plajer
 * <p>Created at 13.03.2018
 */
public class ArenaEvents extends PluginArenaEvents {

  private final Main plugin;
  /**
   * Timestamp of the last real melee damage event per player. Used by the swing
   * fallback to detect whether the server already handled the hit itself.
   */
  private final Map<UUID, Long> lastMeleeDamage = new HashMap<>();

  public ArenaEvents(Main plugin) {
    super(plugin);
    this.plugin = plugin;
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
  }

  @Override
  public void handleIngameVoidDeath(Player victim, IPluginArena arena) {
    Arena pluginArena = plugin.getArenaRegistry().getArena(arena.getId());
    if(pluginArena == null) {
      return;
    }
    victim.damage(1000.0);
    if(arena.getArenaState() == IArenaState.IN_GAME) {
      VersionUtils.teleport(victim, pluginArena.getPlayerSpawnPoints().get(0));
    }
  }

  @EventHandler
  public void onBowShot(EntityShootBowEvent event) {
    if(event.getEntityType() != EntityType.PLAYER) {
      return;
    }
    Player player = (Player) event.getEntity();
    Arena arena = plugin.getArenaRegistry().getArena(player);
    if(arena == null) {
      return;
    }
    IUser user = plugin.getUserManager().getUser(player);
    if(!Role.isRole(Role.ANY_DETECTIVE, user, arena)) {
      return;
    }
    if(user.getCooldown("bow_shot") > 0) {
      event.setCancelled(true);
      return;
    }
    int bowCooldown = plugin.getConfig().getInt("Bow.Cooldown", 5);
    if(bowCooldown <= 0) {
      return;
    }
    user.setCooldown("bow_shot", bowCooldown);
    plugin.getBukkitHelper().applyActionBarCooldown(player, bowCooldown);
    if(event.getBow() != null) {
      VersionUtils.setMaterialCooldown(player, event.getBow().getType(), 20 * bowCooldown);
    }
  }

  @EventHandler
  public void onMeleeTrackerQuit(org.bukkit.event.player.PlayerQuitEvent event) {
    lastMeleeDamage.remove(event.getPlayer().getUniqueId());
  }

  @EventHandler
  public void onArrowPickup(PlugilyPlayerPickupArrow e) {
    if(plugin.getArenaRegistry().isInArena(e.getPlayer())) {
      e.getItem().remove();
      e.setCancelled(true);
    }
  }

  @EventHandler
  public void onItemPickup(PlugilyEntityPickupItemEvent e) {
    if(!(e.getEntity() instanceof Player)) {
      return;
    }
    Player player = (Player) e.getEntity();
    Arena arena = plugin.getArenaRegistry().getArena(player);
    if(arena == null) {
      return;
    }
    IUser user = plugin.getUserManager().getUser(player);
    e.setCancelled(true);
    if(arena.getBowHologram() != null
      && e.getItem().equals(arena.getBowHologram().getEntityItem())) {
      if(!user.isSpectator() && Role.isRole(Role.INNOCENT, user, arena)) {
        MurderGameGetBowEvent murderGameGetBowEvent = new MurderGameGetBowEvent(arena, player);
        Bukkit.getPluginManager().callEvent(murderGameGetBowEvent);
        if(murderGameGetBowEvent.isCancelled()) {
          return;
        }

        XSound.BLOCK_LAVA_POP.play(player.getLocation(), 1F, 2F);

        ((MapRestorerManager) arena.getMapRestorerManager()).removeBowHolo();
        e.getItem().remove();

        for(Player loopPlayer : arena.getPlayersLeft()) {
          IUser loopUser = plugin.getUserManager().getUser(loopPlayer);
          if(Role.isRole(Role.INNOCENT, loopUser)) {
            ItemPosition.setItem(loopUser, ItemPosition.BOW_LOCATOR, new ItemStack(Material.AIR, 1));
          }
        }

        arena.setCharacter(Arena.CharacterType.FAKE_DETECTIVE, player);
        ItemPosition.setItem(user, ItemPosition.BOW, new ItemStack(Material.BOW, 1));
        ItemPosition.setItem(user, ItemPosition.INFINITE_ARROWS, new ItemStack(Material.ARROW, plugin.getConfig().getInt("Bow.Amount.Arrows.Fake", 3)));
        new MessageBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_BOW_PICKUP").asKey().player(player).arena(arena).sendArena();
        plugin.getAchievementManager().handleBowPickup(player);
      }

      return;
    }

    if(e.getItem().getItemStack().getType() != Material.GOLD_INGOT) {
      return;
    }

    if(user.isSpectator() || arena.getArenaState() != IArenaState.IN_GAME) {
      return;
    }

    if(PrayerRegistry.getBan().contains(player)) {
      e.setCancelled(true);
      return;
    }

    int pickedUpAmount = e.getItem().getItemStack().getAmount();
    if(PrayerRegistry.getRush().contains(player)) {
      pickedUpAmount = 3 * pickedUpAmount;
    }
    MurderGameGoldPickupEvent murderGameGoldPickupEvent = new MurderGameGoldPickupEvent(arena, player, pickedUpAmount);
    Bukkit.getPluginManager().callEvent(murderGameGoldPickupEvent);
    if(murderGameGoldPickupEvent.isCancelled()) {
      return;
    }

    e.getItem().remove();

    XSound.BLOCK_LAVA_POP.play(player.getLocation(), 1, 1);
    arena.getGoldSpawned().remove(e.getItem());

    ItemStack stack = new ItemStack(Material.GOLD_INGOT, murderGameGoldPickupEvent.getAmount());
    ItemPosition.addItem(user, ItemPosition.GOLD_INGOTS, stack);
    user.adjustStatistic("LOCAL_GOLD", stack.getAmount());
    plugin.getAchievementManager().handleGoldPickup(player, stack.getAmount(), user.getStatistic("LOCAL_GOLD"));
    ArenaUtils.addScore(user, ArenaUtils.ScoreAction.GOLD_PICKUP, stack.getAmount());

    new MessageBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_SCORE_GOLD").asKey().player(player).arena(arena).sendPlayer();
    plugin.getRewardsHandler().performReward(player, plugin.getRewardsHandler().getRewardType("GOLD_PICKUP"));

    if(arena.isInfection()) {
      return;
    }

    if(Role.isRole(Role.ANY_DETECTIVE, user, arena)) {
      ItemPosition.addItem(user, ItemPosition.ARROWS, new ItemStack(Material.ARROW, e.getItem().getItemStack().getAmount() * plugin.getConfig().getInt("Bow.Amount.Arrows.Detective", 3)));
      return;
    }

    if(user.getStatistic("LOCAL_GOLD") >= plugin.getConfig().getInt("Gold.Amount.Bow", 10)) {
      MurderGameGetBowEvent murderGameGetBowEvent = new MurderGameGetBowEvent(arena, player);
      Bukkit.getPluginManager().callEvent(murderGameGetBowEvent);
      if(murderGameGetBowEvent.isCancelled()) {
        return;
      }

      user.setStatistic("LOCAL_GOLD", 0);
      new TitleBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_BOW_SHOT_TITLE")
        .asKey()
        .player(player)
        .arena(arena)
        .sendPlayer();
      ItemPosition.setItem(user, ItemPosition.BOW, new ItemStack(Material.BOW, 1));
      ItemPosition.addItem(
        user,
        ItemPosition.ARROWS,
        new ItemStack(Material.ARROW, plugin.getConfig().getInt("Bow.Amount.Arrows.Gold", 3)));
      player
        .getInventory()
        .setItem(
          /* same for all roles */ ItemPosition.GOLD_INGOTS.getOtherRolesItemPosition(),
          null);
    }
  }


  @EventHandler
  public void onProjectileHit(ProjectileHitEvent event) {
    if(!(event.getEntity() instanceof Arrow)) {
      return;
    }
    Arrow arrow = (Arrow) event.getEntity();
    if(!(arrow.getShooter() instanceof Player)) {
      return;
    }
    Player shooter = (Player) arrow.getShooter();
    Arena arena = plugin.getArenaRegistry().getArena(shooter);
    if(arena == null) {
      return;
    }
    plugin.getAchievementManager().handleArrowNearMiss(shooter, arena, arrow.getLocation());
  }

  @EventHandler
  public void onMurdererDamage(EntityDamageByEntityEvent e) {
    if(!(e.getDamager() instanceof Player) || e.getEntityType() != EntityType.PLAYER) {
      return;
    }
    Player attacker = (Player) e.getDamager();
    lastMeleeDamage.put(attacker.getUniqueId(), System.currentTimeMillis());
    IUser userAttacker = plugin.getUserManager().getUser(attacker);
    Player victim = (Player) e.getEntity();
    IUser userVictim = plugin.getUserManager().getUser(victim);
    if(!ArenaUtils.areInSameArena(attacker, victim)) {
      return;
    }
    Arena meleeArena = plugin.getArenaRegistry().getArena(attacker);
    if(meleeArena != null && meleeArena.isInfection()) {
      InfectionGame.adjustHit(meleeArena, e, attacker, victim);
      return;
    }
    //we are killing player via damage() method so event can be cancelled safely, will work for detective damage murderer and others
    e.setCancelled(true);

    //better check this for future even if anyone else cannot use sword
    if(!Role.isRole(Role.MURDERER, userAttacker)) {
      return;
    }

    //check if victim is murderer
    if(Role.isRole(Role.MURDERER, userVictim)) {
      return;
    }
    if(VersionUtils.getItemInHand(attacker) == null || plugin.getSwordSkinManager().getMurdererSword(attacker) == null) {
      return;
    }
    //just don't kill user if item isn't murderer sword
    if(VersionUtils.getItemInHand(attacker).getType() != plugin.getSwordSkinManager().getMurdererSword(attacker).getType()) {
      return;
    }

    //check if sword has cooldown
    if(plugin.getUserManager().getUser(attacker).getCooldown("sword_attack") > 0) {
      return;
    }

    applyMurdererHit(attacker, userAttacker, victim, userVictim);
  }

  /**
   * Applies a murderer sword hit: rewards, statistics, score and the kill itself.
   *
   * @param attacker     murderer that hit
   * @param userAttacker murderer user
   * @param victim       hit player
   * @param userVictim   hit player user
   */
  private void applyMurdererHit(Player attacker, IUser userAttacker, Player victim, IUser userVictim) {
    if(Role.isRole(Role.ANY_DETECTIVE, userVictim)) {
      plugin.getRewardsHandler().performReward(attacker, plugin.getRewardsHandler().getRewardType("KILL_DETECTIVE"));
    }

    XSound.ENTITY_PLAYER_DEATH.play(victim.getLocation());
    plugin.getAchievementManager().markDamager(victim, attacker);
    victim.damage(100.0);

    userAttacker.adjustStatistic("KILLS", 1);
    userAttacker.adjustStatistic("LOCAL_KILLS", 1);
    ArenaUtils.addScore(userAttacker, ArenaUtils.ScoreAction.KILL_PLAYER, 0);

    Arena arena = plugin.getArenaRegistry().getArena(attacker);
    if(arena == null) {
      return;
    }
    if(Role.isRole(Role.ANY_DETECTIVE, userVictim) && arena.lastAliveDetective()) {
      //if already true, no effect is done :)
      arena.setDetectiveDead(true);
      if(Role.isRole(Role.FAKE_DETECTIVE, userVictim)) {
        arena.setCharacter(Arena.CharacterType.FAKE_DETECTIVE, null);
      }
      ArenaUtils.dropBowAndAnnounce(arena, victim);
    }
  }

  /**
   * Fallback for servers that do not honour {@link org.bukkit.World#setPVP(boolean)}.
   * 1.8 never fires {@link EntityDamageByEntityEvent} for player melee while the
   * world pvp flag is disabled, so the swing itself is evaluated here. The hit is
   * only applied when no melee damage event was fired for the same swing, therefore
   * servers with working pvp keep the vanilla handling.
   *
   * @param event arm swing animation event
   */
  @EventHandler(priority = EventPriority.MONITOR)
  public void onMurdererSwing(PlayerAnimationEvent event) {
    if(event.getAnimationType() != PlayerAnimationType.ARM_SWING) {
      return;
    }
    Player attacker = event.getPlayer();
    Arena arena = plugin.getArenaRegistry().getArena(attacker);
    if(arena == null || arena.getArenaState() != IArenaState.IN_GAME) {
      return;
    }
    if(arena.isInfection()) {
      return;
    }
    IUser userAttacker = plugin.getUserManager().getUser(attacker);
    if(userAttacker.isSpectator() || !Role.isRole(Role.MURDERER, userAttacker, arena)) {
      return;
    }
    ItemStack murdererSword = plugin.getSwordSkinManager().getMurdererSword(attacker);
    ItemStack itemInHand = VersionUtils.getItemInHand(attacker);
    if(murdererSword == null || itemInHand == null || itemInHand.getType() != murdererSword.getType()) {
      return;
    }
    Player target = findSwordTarget(attacker, arena);
    if(target == null) {
      return;
    }
    long swingTime = System.currentTimeMillis();
    //the melee damage event (if this server fires one) is processed in the same tick
    Bukkit.getScheduler().runTaskLater(plugin, () -> {
      Long lastDamage = lastMeleeDamage.get(attacker.getUniqueId());
      if(lastDamage != null && lastDamage >= swingTime) {
        return;
      }
      if(!target.isOnline() || target.isDead()) {
        return;
      }
      Arena currentArena = plugin.getArenaRegistry().getArena(attacker);
      if(currentArena == null || currentArena.getArenaState() != IArenaState.IN_GAME
        || !currentArena.isMurderAlive(attacker) || !currentArena.getPlayersLeft().contains(target)) {
        return;
      }
      IUser userVictim = plugin.getUserManager().getUser(target);
      if(userVictim.isSpectator() || Role.isRole(Role.MURDERER, userVictim, currentArena)) {
        return;
      }
      if(userAttacker.getCooldown("sword_attack") > 0) {
        return;
      }
      applyMurdererHit(attacker, userAttacker, target, userVictim);
      //blocks a following melee damage event from counting this kill twice
      userAttacker.setCooldown("sword_attack", 0.5);
    }, 2L);
  }

  /**
   * Finds the closest player the murderer is looking at within sword reach.
   *
   * @param attacker murderer to check
   * @param arena    arena of the murderer
   * @return player in front of the murderer or null if none is there
   */
  private Player findSwordTarget(Player attacker, Arena arena) {
    Location eyes = attacker.getEyeLocation();
    Vector look = eyes.getDirection();
    if(look.lengthSquared() < 1.0E-4) {
      return null;
    }
    look = look.normalize();
    Player best = null;
    double bestAngle = 0.90D;
    for(Player candidate : arena.getPlayersLeft()) {
      if(candidate.equals(attacker) || candidate.isDead() || !candidate.isOnline()) {
        continue;
      }
      if(!candidate.getWorld().equals(eyes.getWorld())) {
        continue;
      }
      IUser candidateUser = plugin.getUserManager().getUser(candidate);
      if(candidateUser.isSpectator() || Role.isRole(Role.MURDERER, candidateUser, arena)) {
        continue;
      }
      Location target = candidate.getLocation().add(0, 0.9D, 0);
      double distance = eyes.distance(target);
      if(distance > 3.0D || distance < 0.1D) {
        continue;
      }
      double dot = look.dot(target.toVector().subtract(eyes.toVector()).normalize());
      if(dot < bestAngle) {
        continue;
      }
      if(!attacker.hasLineOfSight(candidate)) {
        continue;
      }
      best = candidate;
      bestAngle = dot;
    }
    return best;
  }


  @EventHandler
  public void onArrowDamage(EntityDamageByEntityEvent e) {
    if(!(e.getDamager() instanceof Arrow)) {
      return;
    }
    if(!(((Arrow) e.getDamager()).getShooter() instanceof Player)) {
      return;
    }
    Player attacker = (Player) ((Arrow) e.getDamager()).getShooter();
    IUser userAttacker = plugin.getUserManager().getUser(attacker);
    Arena arrowArena = plugin.getArenaRegistry().getArena(attacker);
    if(arrowArena != null && arrowArena.isInfection()) {
      if(e.getEntityType() != EntityType.PLAYER) {
        return;
      }
      Player infectedVictim = (Player) e.getEntity();
      if(!ArenaUtils.areInSameArena(attacker, infectedVictim) || attacker.equals(infectedVictim)) {
        e.setCancelled(true);
        e.getDamager().remove();
        return;
      }
      InfectionGame.adjustHit(arrowArena, e, attacker, infectedVictim);
      if(e.isCancelled()) {
        e.getDamager().remove();
      }
      return;
    }
    if(plugin.getArenaRegistry().isInArena(attacker)) {
      e.setCancelled(true);
      e.getDamager().remove();
    }
    if(e.getEntityType() != EntityType.PLAYER) {
      return;
    }
    Player victim = (Player) e.getEntity();
    IUser userVictim = plugin.getUserManager().getUser(victim);
    if(!ArenaUtils.areInSameArena(attacker, victim)) {
      return;
    }
    //we won't allow to suicide
    if(attacker.equals(victim)) {
      e.setCancelled(true);
      return;
    }
    //dont kill murderer on bow damage if attacker is murderer
    if(Role.isRole(Role.MURDERER, userAttacker) && Role.isRole(Role.MURDERER, userVictim)) {
      e.setCancelled(true);
      return;
    }
    Arena arena = plugin.getArenaRegistry().getArena(attacker);
    if (arena == null) {
      return;
    }
    //we need to set it before the victim die, because of hero character
    if(Role.isRole(Role.MURDERER, userVictim)) {
      arena.setCharacter(Arena.CharacterType.HERO, attacker);
    }
    XSound.ENTITY_PLAYER_DEATH.play(victim.getLocation());
    plugin.getAchievementManager().markDamager(victim, attacker);
    victim.damage(100.0);


    userAttacker.adjustStatistic("KILLS", 1);
    plugin.getAchievementManager().handleBowKill(attacker, victim, arena);
    if(Role.isRole(Role.MURDERER, userAttacker)) {
      userAttacker.adjustStatistic("LOCAL_KILLS", 1);
      arena.adjustContributorValue(Role.DETECTIVE, userAttacker, plugin.getRandom().nextInt(2));
      ArenaUtils.addScore(userAttacker, ArenaUtils.ScoreAction.KILL_PLAYER, 0);
    }

    VersionUtils.sendTitles(victim, new MessageBuilder("IN_GAME_DEATH_SCREEN").asKey().build(), null, 5, 40, 50);

    if(Role.isRole(Role.MURDERER, userVictim)) {
      ArenaUtils.addScore(userAttacker, ArenaUtils.ScoreAction.KILL_MURDERER, 0);
      arena.adjustContributorValue(Role.MURDERER, userAttacker, plugin.getRandom().nextInt(2));
    } else if(plugin.getConfigPreferences().getOption("BOW_KILL_DETECTIVE") && (Role.isRole(Role.ANY_DETECTIVE, userVictim) || Role.isRole(Role.INNOCENT, userVictim))) {
      if(Role.isRole(Role.MURDERER, userAttacker)) {
        VersionUtils.sendTitles(victim, null, new MessageBuilder("IN_GAME_MESSAGES_GAME_END_PLACEHOLDERS_MURDERER_KILLED_YOU").asKey().build(), 5, 40, 5);
      } else {
        VersionUtils.sendTitles(victim, null, new MessageBuilder("IN_GAME_MESSAGES_GAME_END_PLACEHOLDERS_INNOCENT_KILLED_YOU").asKey().build(), 5, 40, 5);
      }

      //if else, murderer killed, so don't kill him :)
      if(Role.isRole(Role.ANY_DETECTIVE, userAttacker) || Role.isRole(Role.INNOCENT, userAttacker)) {
        VersionUtils.sendSubTitle(attacker, new MessageBuilder("IN_GAME_MESSAGES_GAME_END_PLACEHOLDERS_INNOCENT_KILLED_WRONGLY").asKey().build(), 5, 40, 5);

        attacker.damage(100.0);
        ArenaUtils.addScore(userAttacker, ArenaUtils.ScoreAction.INNOCENT_KILL, 0);
        plugin.getRewardsHandler().performReward(attacker, plugin.getRewardsHandler().getRewardType("KILL_DETECTIVE"));
        if(Role.isRole(Role.ANY_DETECTIVE, userAttacker) && arena.lastAliveDetective()) {
          arena.setDetectiveDead(true);
          if(Role.isRole(Role.FAKE_DETECTIVE, userAttacker)) {
            arena.setCharacter(Arena.CharacterType.FAKE_DETECTIVE, null);
          }
          ArenaUtils.dropBowAndAnnounce(arena, victim);
        }
      }
    }
  }

  @EventHandler(priority = EventPriority.HIGH)
  public void onPlayerDie(PlayerDeathEvent e) {
    Player player = e.getEntity();
    Arena arena = plugin.getArenaRegistry().getArena(player);
    if(arena == null) {
      return;
    }
    IUser user = plugin.getUserManager().getUser(player);
    Player trackedKiller = plugin.getAchievementManager().getDamager(player);
    Player killer = player.getKiller() != null ? player.getKiller() : trackedKiller;
    boolean inGame = arena.getArenaState() == IArenaState.IN_GAME;
    if(inGame && player.getLastDamageCause() != null
        && player.getLastDamageCause().getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.DROWNING) {
      plugin.getAchievementManager().handleDrowning(player);
    }
    if(inGame && killer != null && Role.isRole(Role.MURDERER, plugin.getUserManager().getUser(killer), arena)) {
      plugin.getAchievementManager().handleMurdererKill(killer);
    }
    ComplementAccessor.getComplement().setDeathMessage(e, "");
    e.getDrops().clear();
    e.setDroppedExp(0);
    if(arena.isInfection() && InfectionGame.killedByInfected(arena, player, killer)) {
      InfectionGame.queueRespawn(player, killer);
      Bukkit.getScheduler().runTaskLater(plugin, () -> {
        if(player.isOnline()) {
          player.spigot().respawn();
        }
      }, 5L);
      return;
    }
    plugin.getCorpseHandler().spawnCorpse(player, arena, player.getKiller());
    XPotion.BLINDNESS.buildPotionEffect(3 * 20, 1).apply(player);
    if(arena.getArenaState() == IArenaState.STARTING) {
      return;
    } else if(arena.getArenaState() == IArenaState.ENDING || arena.getArenaState() == IArenaState.RESTARTING) {
      player.getInventory().clear();
      player.setFlying(false);
      player.setAllowFlight(false);
      user.setStatistic("LOCAL_GOLD", 0);
      return;
    }
    boolean infectedDeath = false;
    if(arena.isInfection()) {
      if(Role.isRole(Role.INFECTED, user, arena)) {
        infectedDeath = true;
        arena.removeInfected(player);
        InfectionGame.resetBody(player);
        new MessageBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_INFECTED_DEATH").asKey().player(player).arena(arena).sendArena();
      }
    } else if(Role.isRole(Role.MURDERER, user, arena)) {
      plugin.getAchievementManager().handleMurdererDeath(player, killer, arena);
    }
    if(!arena.isInfection() && Role.isRole(Role.MURDERER, user, arena) && arena.lastAliveMurderer()) {
      ArenaUtils.onMurdererDeath(arena);
    }
    if(!arena.isInfection() && Role.isRole(Role.ANY_DETECTIVE, user) && arena.lastAliveDetective()) {
      arena.setDetectiveDead(true);
      if(Role.isRole(Role.FAKE_DETECTIVE, user)) {
        arena.setCharacter(Arena.CharacterType.FAKE_DETECTIVE, null);
      }
      ArenaUtils.dropBowAndAnnounce(arena, player);
    }
    user.adjustStatistic("DEATHS", 1);
    user.setSpectator(true);
    VersionUtils.setCollidable(player, false);
    player.setGameMode(GameMode.SURVIVAL);
    user.setStatistic("LOCAL_GOLD", 0);
    ArenaUtils.hidePlayer(player, arena);
    player.setAllowFlight(true);
    player.setFlying(true);
    player.getInventory().clear();
    // an infected player already got its own death message above
    if(!infectedDeath && plugin.getConfigPreferences().getOption("HIDE_DEATH")) {
      new MessageBuilder(MessageBuilder.ActionType.DEATH).player(player).arena(arena).sendArena();
    }

    if(arena.getArenaState() != IArenaState.ENDING && arena.getArenaState() != IArenaState.RESTARTING) {
      arena.addDeathPlayer(player);
    }
    if(arena.isInfection() && arena.getArenaState() == IArenaState.IN_GAME) {
      InfectionGame.checkWin(arena);
    }
    //we must call it ticks later due to instant respawn bug
    Bukkit.getScheduler().runTaskLater(plugin, () -> {
      player.spigot().respawn();
      plugin.getSpecialItemManager().addSpecialItemsOfStage(player, SpecialItem.DisplayStage.SPECTATOR);
      if(plugin.getArenaRegistry().getArena(player) != null) {
        plugin.getPlayAgainManager().giveItem(player);
      }
    }, 5);
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void onRespawn(PlayerRespawnEvent event) {
    Player player = event.getPlayer();
    Arena arena = plugin.getArenaRegistry().getArena(player);
    if(arena == null) {
      return;
    }
    if(arena.getArenaState() == IArenaState.STARTING || arena.getArenaState() == IArenaState.WAITING_FOR_PLAYERS) {
      event.setRespawnLocation(arena.getLobbyLocation());
      return;
    }
    if(arena.isInfection() && InfectionGame.hasQueuedRespawn(player)) {
      event.setRespawnLocation(InfectionGame.randomSpawn(arena, player));
      Bukkit.getScheduler().runTask(plugin, () -> {
        if(player.isOnline()) {
          player.setAllowFlight(false);
          player.setFlying(false);
          player.setGameMode(GameMode.SURVIVAL);
          VersionUtils.setCollidable(player, true);
          InfectionGame.finishRespawn(arena, player);
        }
      });
      return;
    }
    if(arena.getArenaState() == IArenaState.RESTARTING) {
      event.setRespawnLocation(arena.getEndLocation());
      return;
    }
    if(arena.getPlayers().contains(player)) {
      IUser user = plugin.getUserManager().getUser(player);
      org.bukkit.Location firstSpawn = arena.getPlayerSpawnPoints().get(0);

      if(player.getLocation().getWorld().equals(firstSpawn.getWorld())) {
        event.setRespawnLocation(player.getLocation());
      } else {
        event.setRespawnLocation(firstSpawn);
      }
      player.setAllowFlight(true);
      player.setFlying(true);
      user.setSpectator(true);
      ArenaUtils.hidePlayer(player, arena);
      VersionUtils.setCollidable(player, false);
      player.setGameMode(GameMode.SURVIVAL);
      player.removePotionEffect(PotionEffectType.NIGHT_VISION);
      user.setStatistic("LOCAL_GOLD", 0);
      if(arena.isInfection()) {
        Bukkit.getScheduler().runTask(plugin, () -> InfectionGame.resetBody(player));
      }
      plugin.getRewardsHandler().performReward(player, plugin.getRewardsHandler().getRewardType("PLAYER_DEATH"));
    }
  }


  @EventHandler
  public void locatorDistanceUpdate(PlayerMoveEvent event) {
    Player player = event.getPlayer();
    Arena arena = plugin.getArenaRegistry().getArena(player);
    if(arena == null) {
      return;
    }
    IUser user = plugin.getUserManager().getUser(player);
    //skip spectators
    if(user.isSpectator()) {
      return;
    }
    if(arena.getArenaState() == IArenaState.IN_GAME) {
      if(Role.isRole(Role.INNOCENT, user, arena)) {
        if(player.getInventory().getItem(ItemPosition.BOW_LOCATOR.getOtherRolesItemPosition()) != null) {
          ItemStack bowLocator = new ItemStack(Material.COMPASS, 1);
          ItemMeta bowMeta = bowLocator.getItemMeta();
          ComplementAccessor.getComplement().setDisplayName(bowMeta, new MessageBuilder("IN_GAME_MESSAGES_ARENA_LOCATOR_BOW").asKey().player(player).arena(arena).build() + " §7| §a" + formatDistance(player));
          bowLocator.setItemMeta(bowMeta);
          ItemPosition.setItem(user, ItemPosition.BOW_LOCATOR, bowLocator);
          return;
        }
      }
      if(arena.isMurdererLocatorReceived() && Role.isRole(Role.MURDERER, user, arena) && arena.isMurderAlive(player)) {
        ItemStack innocentLocator = new ItemStack(Material.COMPASS, 1);
        ItemMeta innocentMeta = innocentLocator.getItemMeta();
        for(Player p : arena.getPlayersLeft()) {
          Arena playerArena = plugin.getArenaRegistry().getArena(p);
          IUser playerUser = plugin.getUserManager().getUser(p);

          if(Role.isRole(Role.INNOCENT, playerUser, playerArena) || Role.isRole(Role.ANY_DETECTIVE, playerUser, playerArena)) {
            String distance = p.getWorld().equals(player.getWorld())
                ? String.valueOf((int) Math.round(player.getLocation().distance(p.getLocation()))) : "?";
            ComplementAccessor.getComplement().setDisplayName(innocentMeta, new MessageBuilder("IN_GAME_MESSAGES_ARENA_LOCATOR_INNOCENT").asKey().player(player).arena(arena).build() + " §7| §a" + distance);
            innocentLocator.setItemMeta(innocentMeta);
            ItemPosition.setItem(user, ItemPosition.INNOCENTS_LOCATOR, innocentLocator);
          }
        }
      }
    }
  }

  private String formatDistance(Player player) {
    org.bukkit.Location target = player.getCompassTarget();
    if(target == null || target.getWorld() == null || !target.getWorld().equals(player.getWorld())) {
      return "?";
    }
    return String.valueOf((int) Math.round(player.getLocation().distance(target)));
  }

  @EventHandler
  public void onDrop(PlayerDropItemEvent event) {
    if(plugin.getArenaRegistry().getArena(event.getPlayer()) != null && plugin.getArenaRegistry().getArena(event.getPlayer()).getArenaState() == IArenaState.IN_GAME) {
      event.setCancelled(true);
    }
  }

  @EventHandler
  public void onItemMove(InventoryClickEvent event) {
    if(event.getWhoClicked() instanceof Player && plugin.getArenaRegistry().isInArena((Player) event.getWhoClicked())) {
      if(XInventoryView.of(event.getView()).getType() == InventoryType.CRAFTING || XInventoryView.of(event.getView()).getType() == InventoryType.PLAYER) {
        event.setResult(Event.Result.DENY);
      }
    }
  }
}

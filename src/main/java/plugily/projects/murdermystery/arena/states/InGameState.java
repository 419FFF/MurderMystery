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

package plugily.projects.murdermystery.arena.states;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.arena.PluginArena;
import plugily.projects.minigamesbox.classic.arena.states.PluginInGameState;
import plugily.projects.minigamesbox.classic.handlers.language.MessageBuilder;
import plugily.projects.minigamesbox.classic.handlers.language.TitleBuilder;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XMaterial;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XSound;
import plugily.projects.murdermystery.api.events.game.MurderGameGoldSpawnEvent;
import plugily.projects.murdermystery.arena.Arena;
import plugily.projects.murdermystery.arena.ArenaUtils;
import plugily.projects.murdermystery.arena.infection.InfectionGame;
import plugily.projects.murdermystery.arena.role.Role;
import plugily.projects.murdermystery.utils.ItemPosition;

/**
 * @author Plajer
 * <p>Created at 03.06.2019
 */
public class InGameState extends PluginInGameState {

  @Override
  public void handleCall(PluginArena arena) {
    super.handleCall(arena);
    Arena pluginArena = (Arena) getPlugin().getArenaRegistry().getArena(arena.getId());
    if(pluginArena == null) {
      return;
    }

    forceWorldPvp(pluginArena);

    if(pluginArena.isInfection()) {
      handleInfection(pluginArena);
      return;
    }

    // winner checks
    int inGameLimit = getPlugin().getConfig().getInt("Time-Manager.In-Game", -1);
    if(inGameLimit <= 0) {
      // No time limit: the arena timer counts up so the scoreboard can show the
      // elapsed game time. The round only ends when the murderer or the innocents win.
      pluginArena.setTimer(pluginArena.incrementElapsedTime() + 1);
    } else if(pluginArena.getTimer() <= 0) {
      getPlugin().getArenaManager().stopGame(false, pluginArena);
      return;
    }
    if(pluginArena.getPlayersLeft().size() == pluginArena.aliveMurderer()) {
      getPlugin().getArenaManager().stopGame(false, pluginArena);
      return;
    }

    distributeMurdererSword(pluginArena);
    //every 30 secs survive reward
    givePlayerSurviveReward(pluginArena);
    addInnocentLocator(pluginArena);
    if(pluginArena.getPlayersLeft().size() == pluginArena.aliveMurderer() + 1) {
      addMurdererSpeed(pluginArena);
    }
    spawnGold(pluginArena);
  }

  private void handleInfection(Arena pluginArena) {
    pluginArena.setTimer(pluginArena.incrementElapsedTime() + 1);
    if(pluginArena.aliveSurvivors() <= 0 || pluginArena.aliveInfected() <= 0) {
      getPlugin().getArenaManager().stopGame(false, pluginArena);
      return;
    }
    InfectionGame.tick(pluginArena);
    givePlayerSurviveReward(pluginArena);
    spawnGold(pluginArena);
  }

  /**
   * Keeps melee pvp enabled while the round is running. 1.8 does not fire melee
   * damage events for player attacks while the world pvp flag is off, so the
   * murderer sword would be useless after a server or plugin reset the flag.
   *
   * @param arena arena to check
   */
  private void forceWorldPvp(Arena arena) {
    ArenaUtils.setArenaPvp(arena, true);
  }

  private void addMurdererSpeed(Arena pluginArena) {
    int multiplier = getPlugin().getConfig().getInt("Murderer.Speed", 3);
    if(multiplier > 1 && multiplier <= 10) {
      for(Player player : pluginArena.getMurdererList()) {
        if(pluginArena.isMurderAlive(player)) {
          // no potion because it adds particles which can be identified
          player.setWalkSpeed(0.1f * multiplier);
        }
      }
    }
  }

  /**
   * @param pluginArena arena to check
   * @return seconds since the game started
   */
  private int getGameSeconds(Arena pluginArena) {
    int limit = getPlugin().getConfig().getInt("Time-Manager.In-Game", -1);
    if(limit <= 0) {
      return pluginArena.getElapsedTime();
    }
    return Math.max(0, limit - pluginArena.getTimer());
  }

  private void distributeMurdererSword(Arena pluginArena) {
    int gameSeconds = getGameSeconds(pluginArena);
    if(gameSeconds < 10 || gameSeconds >= 15) {
      return;
    }
    new MessageBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_SWORD_SOON").asKey().integer(15 - gameSeconds).arena(pluginArena).sendArena();
    for(Player p : pluginArena.getPlayers()) {
      XSound.UI_BUTTON_CLICK.play(p.getLocation(), 1, 1);
    }

    if(gameSeconds == 14) {
      if(pluginArena.getMurdererList().isEmpty()) {
        getPlugin().getArenaManager().stopGame(false, pluginArena);
        return;
      }

      for(Player p : pluginArena.getMurdererList()) {
        IUser murderer = getPlugin().getUserManager().getUser(p);

        if(murderer.isSpectator() || !p.isOnline())
          continue;

        p.getInventory().setHeldItemSlot(ItemPosition.MURDERER_SWORD.getMurdererItemPosition());
        ItemPosition.setItem(murderer, ItemPosition.MURDERER_SWORD, pluginArena.getPlugin().getSwordSkinManager().getRandomSwordSkin(p));
      }
    }
  }

  private void spawnGold(Arena pluginArena) {
    if(pluginArena.isInfection()) {
      int interval = Math.max(1, getPlugin().getConfig().getInt("Infection.Gold-Interval", 2));
      if(pluginArena.getSpawnGoldTimer() + 1 >= interval) {
        spawnSomeGold(pluginArena);
        pluginArena.setSpawnGoldTimer(0);
      } else {
        pluginArena.setSpawnGoldTimer(pluginArena.getSpawnGoldTimer() + 1);
      }
      return;
    }
    //don't spawn it every time
    if(pluginArena.getSpawnGoldTimer() == pluginArena.getSpawnGoldTime()) {
      spawnSomeGold(pluginArena);
      pluginArena.setSpawnGoldTimer(0);
    } else {
      pluginArena.setSpawnGoldTimer(pluginArena.getSpawnGoldTimer() + 1);
    }
  }

  private void givePlayerSurviveReward(Arena pluginArena) {
    int gameSeconds = getGameSeconds(pluginArena);
    if(gameSeconds <= 0 || gameSeconds % 30 != 0) {
      return;
    }
    if(getPlugin().getConfig().getInt("Time-Manager.In-Game", -1) > 0) {
      // The "time left" title only makes sense when the game has a time limit
      new TitleBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_TIME_LEFT").arena(pluginArena).sendArena();
    }
    for(Player p : pluginArena.getPlayersLeft()) {
      IUser user = getPlugin().getUserManager().getUser(p);
      if(Role.isRole(Role.INNOCENT, user, pluginArena)) {
        ArenaUtils.addScore(user, ArenaUtils.ScoreAction.SURVIVE_TIME, 0);
      }
    }
  }

  private void addInnocentLocator(Arena pluginArena) {
    boolean lastSeconds = getPlugin().getConfig().getInt("Time-Manager.In-Game", -1) > 0 && pluginArena.getTimer() <= 30;
    if(lastSeconds || pluginArena.getPlayersLeft().size() == pluginArena.aliveMurderer() + 1) {
      if(getPlugin().getConfigPreferences().getOption("MURDERER_LOCATOR")) {
        ArenaUtils.updateInnocentLocator(pluginArena);
      }
    }
  }

  private void spawnSomeGold(Arena arena) {
    int spawnPointsSize = arena.getGoldSpawnPoints().size();

    if(spawnPointsSize == 0) {
      return;
    }
    //may users want to disable it and want much gold on their map xD
    if(!getPlugin().getConfigPreferences().getOption("GOLD_LIMITER")) {
      //do not exceed amount of gold per spawn
      if(arena.getGoldSpawned().size() >= spawnPointsSize) {
        return;
      }
    }
    if(getPlugin().getConfigPreferences().getOption("GOLD_SPAWNER_MODE_ALL")) {
      for(Location location : arena.getGoldSpawnPoints()) {
        dropGold(arena, location);
      }
    } else {
      Location loc = arena.getGoldSpawnPoints().get(getPlugin().getRandom().nextInt(spawnPointsSize));
      dropGold(arena, loc);
    }
  }

  private void dropGold(Arena arena, Location location) {
    //spawn maximum 1 gold per spawner
    if(!getPlugin().getConfigPreferences().getOption("GOLD_MULTIPLE")) {
      for(Entity entity : location.getWorld().getNearbyEntities(location, 2, 2, 2)) {
        if(entity instanceof Item && XMaterial.GOLD_INGOT.isSimilar(((Item) entity).getItemStack())) {
          return;
        }
      }
    }
    MurderGameGoldSpawnEvent murderGameGoldSpawnEvent = new MurderGameGoldSpawnEvent(arena, location.clone());
    Bukkit.getPluginManager().callEvent(murderGameGoldSpawnEvent);
    if(murderGameGoldSpawnEvent.isCancelled()) {
      return;
    }

    Location dropLocation = murderGameGoldSpawnEvent.getLocation();
    arena.getGoldSpawned().add(dropLocation.getWorld().dropItem(dropLocation, new ItemStack(Material.GOLD_INGOT, 1)));
    getPlugin().getPowerupRegistry().spawnPowerup(dropLocation, arena);
  }
}

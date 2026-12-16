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

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.arena.PluginArena;
import plugily.projects.minigamesbox.classic.arena.managers.PluginMapRestorerManager;
import plugily.projects.minigamesbox.classic.handlers.language.MessageBuilder;
import plugily.projects.minigamesbox.classic.utils.configuration.ConfigUtils;
import plugily.projects.minigamesbox.classic.utils.hologram.ArmorStandHologram;
import plugily.projects.minigamesbox.classic.utils.version.VersionUtils;
import plugily.projects.murdermystery.HookManager;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.corpse.Corpse;
import plugily.projects.murdermystery.arena.corpse.Stand;
import plugily.projects.murdermystery.arena.managers.MapRestorerManager;
import plugily.projects.murdermystery.arena.managers.ScoreboardManager;
import plugily.projects.murdermystery.arena.role.Role;
import plugily.projects.murdermystery.arena.special.SpecialBlock;
import plugily.projects.murdermystery.arena.states.InGameState;
import plugily.projects.murdermystery.arena.states.RestartingState;
import plugily.projects.murdermystery.arena.states.StartingState;
import plugily.projects.murdermystery.arena.states.WaitingState;

import java.util.*;

/**
 * @author Tigerpanzer_02
 * <p>
 * Created at 17.12.2021
 */
public class Arena extends PluginArena {

  private static Main plugin;

  private final List<Player> spectators = new ArrayList<>();
  private final List<Player> deaths = new ArrayList<>();
  private final List<Player> detectives = new ArrayList<>();
  private final List<Player> murderers = new ArrayList<>();
  private final List<Player> infected = new ArrayList<>();
  private final List<Item> goldSpawned = new ArrayList<>();
  private final List<Corpse> corpses = new ArrayList<>();
  private final List<Stand> stands = new ArrayList<>();
  private final List<SpecialBlock> specialBlocks = new ArrayList<>();
  private List<Location> goldSpawnPoints = new ArrayList<>();
  private List<Location> playerSpawnPoints = new ArrayList<>();
  private int spawnGoldTimer = 0;
  private int spawnGoldTime = 0;
  private int elapsedTime = 0;
  private boolean detectiveDead;
  private boolean murdererLocatorReceived;
  private boolean hideChances;
  private boolean goldVisuals = false;
  private boolean roundEnding;
  private ArenaGameMode gameMode = ArenaGameMode.CLASSIC;
  private int infectionTier;
  private double infectionDefense;
  private String group = "default";
  private String worldName = "";
  private final Map<CharacterType, Player> gameCharacters = new EnumMap<>(CharacterType.class);
  private final MapRestorerManager mapRestorerManager;
  private ArmorStandHologram bowHologram;

  public Arena(String id) {
    super(id);
    setPluginValues();
    setScoreboardManager(new ScoreboardManager(this));
    mapRestorerManager = new MapRestorerManager(this);
    setMapRestorerManager(mapRestorerManager);
    addGameStateHandler(IArenaState.IN_GAME, new InGameState());
    addGameStateHandler(IArenaState.RESTARTING, new RestartingState());
    addGameStateHandler(IArenaState.STARTING, new StartingState());
    addGameStateHandler(IArenaState.WAITING_FOR_PLAYERS, new WaitingState());
  }

  public static void init(Main plugin) {
    Arena.plugin = plugin;
  }

  @Override
  public Main getPlugin() {
    return plugin;
  }


  @Override
  public PluginMapRestorerManager getMapRestorerManager() {
    return mapRestorerManager;
  }


  private void setPluginValues() {
  }

  public void addCorpse(Corpse corpse) {
    if(plugin.getHookManager().isFeatureEnabled(HookManager.HookFeature.CORPSES)) {
      corpses.add(corpse);
    }
  }

  public List<Corpse> getCorpses() {
    return corpses;
  }

  public List<Stand> getStands() {
    return stands;
  }

  public void addHead(Stand stand) {
    stands.add(stand);
  }

  public void setSpawnGoldTime(int spawnGoldTime) {
    this.spawnGoldTime = spawnGoldTime;
  }

  public void setHideChances(boolean hideChances) {
    this.hideChances = hideChances;
  }

  public ArenaGameMode getGameMode() {
    return gameMode == null ? ArenaGameMode.CLASSIC : gameMode;
  }

  public void setGameMode(ArenaGameMode gameMode) {
    this.gameMode = gameMode == null ? ArenaGameMode.CLASSIC : gameMode;
  }

  public boolean isInfection() {
    return getGameMode() == ArenaGameMode.INFECTION;
  }

  /**
   * One player per role the mode needs: murderer, detective and an innocent for classic,
   * the infected and a survivor for infection. MiniGamesBox resets the configured minimum to 1
   * after every round when the arena config does not set it, so the mode minimum is enforced
   * here and can only be raised by the configured value, never lowered.
   *
   * @return players needed before the countdown may start
   */
  @Override
  public int getMinimumPlayers() {
    int modeMinimum = isInfection() ? 2 : 3;
    return SlopParties.minPlayers(this, Math.max(super.getMinimumPlayers(), modeMinimum));
  }

  public List<Player> getInfected() {
    return infected;
  }

  public void addInfected(Player player) {
    if(player != null && !infected.contains(player)) {
      infected.add(player);
    }
  }

  public void removeInfected(Player player) {
    infected.remove(player);
  }

  public int aliveInfected() {
    int alive = 0;
    for(Player player : getPlayersLeft()) {
      if(!infected.contains(player) || isDeathPlayer(player) || isSpectatorPlayer(player)) {
        continue;
      }
      alive++;
    }
    return alive;
  }

  public int aliveSurvivors() {
    int alive = 0;
    for(Player player : getPlayersLeft()) {
      if(infected.contains(player) || isDeathPlayer(player) || isSpectatorPlayer(player)) {
        continue;
      }
      alive++;
    }
    return alive;
  }

  public int getInfectionTier() {
    return infectionTier;
  }

  public void setInfectionTier(int infectionTier) {
    this.infectionTier = Math.max(0, infectionTier);
  }

  public boolean isRoundEnding() {
    return roundEnding;
  }

  public void setRoundEnding(boolean roundEnding) {
    this.roundEnding = roundEnding;
  }

  public double getInfectionDefense() {
    return infectionDefense;
  }

  public void setInfectionDefense(double infectionDefense) {
    this.infectionDefense = infectionDefense;
  }

  /**
   * @return map selector group of this arena, arenas with the same group are listed together
   */
  public String getGroup() {
    return group;
  }

  public void setGroup(String group) {
    this.group = group == null || group.isEmpty() ? "default" : group;
  }

  /**
   * @return world this arena is running in
   */
  public String getWorldName() {
    return worldName;
  }

  public void setWorldName(String worldName) {
    this.worldName = worldName;
  }

  /**
   * Re-binds every stored location to the given world. Used after an arena world
   * was unloaded and loaded again, because the old world instance is invalid then.
   *
   * @param world new world instance
   */
  public void rebindWorlds(@NotNull World world) {
    setLobbyLocation(rebind(getLobbyLocation(), world));
    setStartLocation(rebind(getStartLocation(), world));
    setEndLocation(rebind(getEndLocation(), world));
    setSpectatorLocation(rebind(getSpectatorLocation(), world));
    playerSpawnPoints.replaceAll(location -> rebind(location, world));
    goldSpawnPoints.replaceAll(location -> rebind(location, world));
    for(SpecialBlock specialBlock : specialBlocks) {
      specialBlock.setLocation(rebind(specialBlock.getLocation(), world));
    }
    worldName = world.getName();
  }

  @Nullable
  private Location rebind(@Nullable Location location, @NotNull World world) {
    if(location == null || location.getWorld() == null) {
      return location;
    }
    String locationWorld = location.getWorld().getName();
    if(!locationWorld.equalsIgnoreCase(world.getName())
        && !locationWorld.equalsIgnoreCase(getMapName())
        && !locationWorld.equalsIgnoreCase(getWorldName())
        && !locationWorld.equalsIgnoreCase(getId())) {
      // The location belongs to another world (e.g. the shared lobby end location),
      // never drag it into the arena world
      return location;
    }
    location.setWorld(world);
    return location;
  }

  /**
   * Sends a player out of the arena. Every arena uses the same shared lobby, like
   * BedWars1058's {@code /bw setLobby} location. When no lobby is configured (or
   * BungeeCord hub mode is active) the arena end location is used instead.
   *
   * @param player player to teleport
   */
  @Override
  public void teleportToEndLocation(Player player) {
    if(plugin == null || player == null) {
      return;
    }
    if(plugin.isEnabled() && plugin.getConfigPreferences().getOption("BUNGEEMODE")
        && ConfigUtils.getConfig(plugin, "bungee").getBoolean("End-Location-Hub", true)) {
      super.teleportToEndLocation(player);
      return;
    }
    // Leaving an arena sends the player to the main world's spawn
    org.bukkit.World mainWorld = org.bukkit.Bukkit.getWorlds().isEmpty() ? null : org.bukkit.Bukkit.getWorlds().get(0);
    if(mainWorld == null) {
      super.teleportToEndLocation(player);
      return;
    }
    VersionUtils.teleport(player, mainWorld.getSpawnLocation());
  }

  public boolean isDetectiveDead() {
    return detectiveDead;
  }

  public void setDetectiveDead(boolean detectiveDead) {
    this.detectiveDead = detectiveDead;
  }

  public boolean isMurdererLocatorReceived() {
    return murdererLocatorReceived;
  }

  public void setMurdererLocatorReceived(boolean murdererLocatorReceived) {
    this.murdererLocatorReceived = murdererLocatorReceived;
  }

  public Map<CharacterType, Player> getGameCharacters() {
    return gameCharacters;
  }

  public boolean isHideChances() {
    return hideChances;
  }

  @NotNull
  public List<Item> getGoldSpawned() {
    return goldSpawned;
  }

  @NotNull
  public List<Location> getGoldSpawnPoints() {
    return goldSpawnPoints;
  }

  public void setGoldSpawnPoints(@NotNull List<Location> goldSpawnPoints) {
    this.goldSpawnPoints = goldSpawnPoints;
  }

  private BukkitTask visualTask;

  public void startGoldVisuals() {
    if(visualTask != null || !goldVisuals) {
      return;
    }
    visualTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
      if(!goldVisuals || !plugin.isEnabled() || goldSpawnPoints.isEmpty() || getArenaState() != IArenaState.WAITING_FOR_PLAYERS) {
        //we need to cancel it that way as the arena class is an task
        stopGoldVisuals();
        return;
      }
      for(Location goldLocations : goldSpawnPoints) {
        Location goldLocation = goldLocations.clone();
        goldLocation.add(0, 0.4, 0);
        Bukkit.getOnlinePlayers().forEach(player -> VersionUtils.sendParticles("REDSTONE", player, goldLocation, 10));
      }
    }, 20L, 20L);
  }

  public void stopGoldVisuals() {
    if(visualTask != null) {
      visualTask.cancel();
      visualTask = null;
    }
  }

  public boolean isGoldVisuals() {
    return goldVisuals;
  }

  public void setGoldVisuals(boolean goldVisuals) {
    this.goldVisuals = goldVisuals;
    if(goldVisuals) {
      startGoldVisuals();
    } else {
      stopGoldVisuals();
    }
  }

  public void loadSpecialBlock(SpecialBlock block) {
    if(!specialBlocks.contains(block)) {
      specialBlocks.add(block);
    }

    switch(block.getSpecialBlockType()) {
      case MYSTERY_CAULDRON:
        block.setArmorStandHologram(new ArmorStandHologram(plugin.getBukkitHelper().getBlockCenter(block.getLocation()), new MessageBuilder(plugin.getLanguageManager().getLanguageMessage("In-Game.Messages.Arena.Playing.Special-Blocks.Cauldron.Hologram")).build()));
        break;
      case PRAISE_DEVELOPER:
        ArmorStandHologram prayer = new ArmorStandHologram(plugin.getBukkitHelper().getBlockCenter(block.getLocation()));
        for(String str : plugin.getLanguageManager().getLanguageMessage("In-Game.Messages.Arena.Playing.Special-Blocks.Pray.Hologram").split(";")) {
          prayer.appendLine(new MessageBuilder(str).build());
        }
        block.setArmorStandHologram(prayer);
        break;
      case HORSE_PURCHASE:
      case RAPID_TELEPORTATION:
        //not yet implemented
      default:
        break;
    }
  }

  public List<SpecialBlock> getSpecialBlocks() {
    return specialBlocks;
  }

  public int getTotalRoleChances(Role role) {
    int totalRoleChances = 0;

    for(Player p : getPlayersLeft()) {
      IUser user = getPlugin().getUserManager().getUser(p);
      totalRoleChances += getContributorValue(role, user);
    }
    //avoid division / 0
    return totalRoleChances == 0 ? 1 : totalRoleChances;
  }

  public boolean isCharacterSet(Arena.CharacterType type) {
    return gameCharacters.containsKey(type);
  }

  public void setCharacter(Arena.CharacterType type, Player player) {
    gameCharacters.put(type, player);
  }

  public void setCharacter(Role role, Player player) {
    gameCharacters.put(role == Role.MURDERER ? CharacterType.MURDERER : CharacterType.DETECTIVE, player);
  }

  @Nullable
  public Player getCharacter(Arena.CharacterType type) {
    return gameCharacters.get(type);
  }

  public void addToDetectiveList(Player player) {
    detectives.add(player);
  }

  public boolean lastAliveDetective() {
    return aliveDetective() <= 1;
  }

  public int aliveDetective() {
    int alive = 0;
    for(Player player : getPlayersLeft()) {
      if(Role.isRole(Role.ANY_DETECTIVE, plugin.getUserManager().getUser(player), this) && isDetectiveAlive(player)) {
        alive++;
      }
    }
    return alive;
  }

  public boolean isDetectiveAlive(Player player) {
    for(Player p : getPlayersLeft()) {
      if(p == player && detectives.contains(p)) {
        return true;
      }
    }
    return false;
  }

  public List<Player> getDetectiveList() {
    return detectives;
  }

  public void addToMurdererList(Player player) {
    murderers.add(player);
  }

  public void removeFromMurdererList(Player player) {
    murderers.remove(player);
  }


  public boolean lastAliveMurderer() {
    return aliveMurderer() == 1;
  }

  public int aliveMurderer() {
    int alive = 0;
    for(Player player : getPlayersLeft()) {
      if(Role.isRole(Role.MURDERER, plugin.getUserManager().getUser(player), this) && isMurderAlive(player)) {
        alive++;
      }
    }
    return alive;
  }

  public boolean isMurderAlive(Player player) {
    for(Player p : getPlayersLeft()) {
      if(p == player && murderers.contains(p)) {
        return true;
      }
    }
    return false;
  }

  public List<Player> getMurdererList() {
    return murderers;
  }

  public void setBowHologram(ArmorStandHologram bowHologram) {
    if(bowHologram == null) {
      this.bowHologram = null;
      return;
    }

    this.bowHologram = bowHologram;
  }

  public ArmorStandHologram getBowHologram() {
    return bowHologram;
  }

  public void addDeathPlayer(Player player) {
    deaths.add(player);
  }

  public void removeDeathPlayer(Player player) {
    deaths.remove(player);
  }

  public boolean isDeathPlayer(Player player) {
    return deaths.contains(player);
  }

  public List<Player> getDeaths() {
    return deaths;
  }

  public void addSpectatorPlayer(Player player) {
    spectators.add(player);
  }

  public void removeSpectatorPlayer(Player player) {
    spectators.remove(player);
  }

  public boolean isSpectatorPlayer(Player player) {
    return spectators.contains(player);
  }

  public List<Location> getPlayerSpawnPoints() {
    return playerSpawnPoints;
  }

  public int getSpawnGoldTime() {
    return spawnGoldTime;
  }

  /**
   * @return seconds since the current game started, used when the game has no time limit
   */
  public int getElapsedTime() {
    return elapsedTime;
  }

  /**
   * Increases the elapsed game time by one second.
   *
   * @return new elapsed time
   */
  public int incrementElapsedTime() {
    return ++elapsedTime;
  }

  public void resetElapsedTime() {
    elapsedTime = 0;
  }

  public int getSpawnGoldTimer() {
    return spawnGoldTimer;
  }

  public void setSpawnGoldTimer(int spawnGoldTimer) {
    this.spawnGoldTimer = spawnGoldTimer;
  }


  public void setPlayerSpawnPoints(@NotNull List<Location> playerSpawnPoints) {
    this.playerSpawnPoints = playerSpawnPoints;
  }

  public void adjustContributorValue(Role role, IUser user, int number) {
    user.adjustStatistic("CONTRIBUTION_" + role.name(), number);
  }

  private final Map<IUser, Integer> murdererContributions = new HashMap<>();
  private final Map<IUser, Integer> detectiveContributions = new HashMap<>();

  public Map<IUser, Integer> getMurdererContributions() {
    return murdererContributions;
  }

  public Map<IUser, Integer> getDetectiveContributions() {
    return detectiveContributions;
  }

  public int getContributorValue(Role role, IUser user) {
    if(role == Role.MURDERER && murdererContributions.containsKey(user)) {
      return murdererContributions.get(user);
    }
    if(role != Role.MURDERER && detectiveContributions.containsKey(user)) {
      return detectiveContributions.get(user);
    }
    Player player = user.getPlayer();
    int contributor = user.getStatistic("CONTRIBUTION_" + role.name());
    int increase = plugin.getPermissionsManager().getPermissionCategoryValue(role.name() + "_BOOSTER", player);
    int multiplicator = plugin.getPermissionsManager().getPermissionCategoryValue("CHANCES_BOOSTER", player);
    int calculatedContributor = (contributor + increase) * (multiplicator == 0 ? 1 :multiplicator);
    if(role == Role.MURDERER) {
      murdererContributions.put(user, calculatedContributor);
    } else {
      detectiveContributions.put(user, calculatedContributor);
    }
    return calculatedContributor;
  }

  public void resetContributorValue(Role role, IUser user) {
    user.setStatistic("CONTRIBUTION_" + role.name(), 1);
  }

  public enum CharacterType {
    MURDERER, DETECTIVE, FAKE_DETECTIVE, HERO
  }
}
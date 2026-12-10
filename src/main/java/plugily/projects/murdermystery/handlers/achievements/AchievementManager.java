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

package plugily.projects.murdermystery.handlers.achievements;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.utils.configuration.ConfigUtils;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.Arena;
import plugily.projects.murdermystery.arena.role.Role;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * MurderMystery achievements based on the SLOP achievement reference document.
 * <p>
 * Unlocks and tier progress are stored in slopCore when it is installed, so they
 * are shared with the Velocity proxy and shown in slopCore's {@code /achievements}
 * chest. Without slopCore the unlocks are kept in {@code internal/data.yml} and
 * progress uses the plugin statistics, so the plugin still works standalone.
 *
 * @author Plugily Projects
 */
public class AchievementManager {

  private static final int[] AGENT47_THRESHOLDS = {2, 5, 10, 25, 50};
  private static final int[] AGENT47_POINTS = {5, 10, 20, 35, 50};
  private static final int[] SHERLOCK_THRESHOLDS = {2, 5, 10, 25, 50};
  private static final int[] SHERLOCK_POINTS = {5, 10, 20, 35, 50};
  private static final int[] SURVIVOR_THRESHOLDS = {10, 25, 50, 100};
  private static final int[] SURVIVOR_POINTS = {5, 10, 20, 35};
  private static final int[] HOARDER_THRESHOLDS = {100, 500, 750, 1000};
  private static final int[] HOARDER_POINTS = {5, 10, 20, 35};

  private static final String PROGRESS_GOLD = "mm.progress.gold";
  private static final String PROGRESS_DROWNS = "mm.progress.drowns";
  private static final String PROGRESS_SPECIAL_WINS = "mm.progress.special-wins";
  private static final String PROGRESS_DETECTIVE_WINS = "mm.progress.detective-wins";
  private static final String PROGRESS_INNOCENT_WINS = "mm.progress.innocent-wins";

  private static final String STAT_GOLD = "ACHIEVEMENT_GOLD";
  private static final String STAT_DROWNS = "ACHIEVEMENT_DROWNS";
  private static final String STAT_SPECIAL_WINS = "ACHIEVEMENT_SPECIAL_WINS";
  private static final String STAT_DETECTIVE_WINS = "ACHIEVEMENT_DETECTIVE_WINS";
  private static final String STAT_INNOCENT_WINS = "ACHIEVEMENT_INNOCENT_WINS";

  private final Main plugin;
  private final SlopHook slop;
  private final Map<String, AchievementDefinition> catalog = new LinkedHashMap<>();
  private final Map<UUID, Set<String>> localUnlocks = new HashMap<>();
  private final Map<UUID, Boolean> lastGameSpecial = new HashMap<>();
  private final Map<UUID, Long> lastMurdererKill = new HashMap<>();
  private final Map<UUID, UUID> lastDamagers = new HashMap<>();
  private final Map<UUID, Long> lastDamagerAt = new HashMap<>();
  private final Set<String> runningGames = new HashSet<>();

  private boolean enabled;
  private double nearMissRadius;

  public AchievementManager(Main plugin) {
    this.plugin = plugin;
    this.slop = new SlopHook(plugin);
    reloadSettings();
    buildCatalog();
    loadLocalUnlocks();
    if(slop.isAvailable()) {
      slop.register(catalog.values());
    }
    plugin.getDebugger().debug("Registered {0} MurderMystery achievements ({1}).",
        catalog.size(), slop.isAvailable() ? "slopCore" : "local");
  }

  /**
   * Re-reads the achievement settings from config.yml.
   */
  public void reloadSettings() {
    enabled = plugin.getConfig().getBoolean("Achievements.Enabled", true);
    nearMissRadius = plugin.getConfig().getDouble("Achievements.Near-Miss-Radius", 2.5D);
  }

  public boolean isEnabled() {
    return enabled;
  }

  public boolean isNetworkEnabled() {
    return slop.isAvailable();
  }

  /**
   * @return every registered achievement definition by id
   */
  public Map<String, AchievementDefinition> getCatalog() {
    return catalog;
  }

  private void buildCatalog() {
    catalog.clear();
    for(MurderAchievement achievement : MurderAchievement.values()) {
      catalog.put(achievement.getId(), achievement.toDefinition());
    }
    addTier("mm.agent47", "Agent 47", "Win %d games as the Murderer or Detective.", Material.NETHER_STAR,
        AGENT47_THRESHOLDS, AGENT47_POINTS);
    addTier("mm.sherlock", "Sherlock Holmes", "Win %d games as the Detective.", Material.BOOK,
        SHERLOCK_THRESHOLDS, SHERLOCK_POINTS);
    addTier("mm.survivor", "Survivor", "Win %d games as an Innocent.", Material.APPLE,
        SURVIVOR_THRESHOLDS, SURVIVOR_POINTS);
    addTier("mm.hoarder-tier", "Hoarder", "Obtain %d gold in total.", Material.GOLD_INGOT,
        HOARDER_THRESHOLDS, HOARDER_POINTS);
  }

  private void addTier(String baseId, String name, String description, Material icon, int[] thresholds, int[] points) {
    for(int i = 0; i < thresholds.length; i++) {
      String id = baseId + "." + thresholds[i];
      catalog.put(id, new AchievementDefinition(id, name, String.format(description, thresholds[i]), points[i], icon, false));
    }
  }

  private void loadLocalUnlocks() {
    ConfigurationSection section = plugin.getInternalData().getConfigurationSection("achievements");
    if(section == null) {
      return;
    }
    for(String key : section.getKeys(false)) {
      try {
        UUID uuid = UUID.fromString(key);
        localUnlocks.put(uuid, new HashSet<>(section.getStringList(key)));
      } catch(IllegalArgumentException ignored) {
        // not a player entry
      }
    }
  }

  private void saveLocalUnlocks(UUID uuid, Set<String> ids) {
    FileConfiguration data = plugin.getInternalData();
    data.set("achievements." + uuid, new ArrayList<>(ids));
    ConfigUtils.saveConfig(plugin, data, "internal/data");
  }

  /**
   * Unlocks a single achievement.
   *
   * @param player      player to unlock it for
   * @param achievement achievement to unlock
   */
  public void unlock(Player player, MurderAchievement achievement) {
    if(achievement != null) {
      unlock(player, achievement.getId());
    }
  }

  /**
   * Unlocks an achievement by id. slopCore announces and stores it; otherwise the
   * local data file is used and a chat message is sent.
   *
   * @param player player to unlock it for
   * @param id     achievement id
   */
  public void unlock(Player player, String id) {
    if(!enabled || player == null || id == null || id.isEmpty()) {
      return;
    }
    // Cheap in-memory check first, slopCore has a database write in unlockAchievement
    if(has(player, id)) {
      return;
    }
    if(slop.isAvailable()) {
      slop.unlock(player, id);
      return;
    }
    Set<String> unlocked = localUnlocks.computeIfAbsent(player.getUniqueId(), key -> new HashSet<>());
    if(!unlocked.add(id)) {
      return;
    }
    saveLocalUnlocks(player.getUniqueId(), unlocked);

    AchievementDefinition definition = catalog.get(id);
    String name = definition == null ? id : definition.getName();
    int points = definition == null ? 0 : definition.getPoints();
    player.sendMessage(ChatColor.GREEN + "" + ChatColor.BOLD + "ACHIEVEMENT UNLOCKED! " + ChatColor.YELLOW + name
        + ChatColor.GRAY + " (+" + points + ")");
  }

  /**
   * @param player player to check
   * @param id     achievement id
   * @return true when the player already unlocked it
   */
  public boolean has(Player player, String id) {
    if(player == null || id == null) {
      return false;
    }
    if(slop.isAvailable() && slop.has(player, id)) {
      return true;
    }
    Set<String> unlocked = localUnlocks.get(player.getUniqueId());
    return unlocked != null && unlocked.contains(id);
  }

  /**
   * Adds progress to a counter. Both the local statistic and slopCore are updated
   * so removing or adding slopCore later does not lose progress.
   *
   * @param player     player to add progress for
   * @param progressId slopCore progress id
   * @param statistic  local statistic name
   * @param amount     amount to add
   * @return the highest known total
   */
  public int addProgress(Player player, String progressId, String statistic, int amount) {
    if(!enabled || player == null) {
      return 0;
    }
    IUser user = plugin.getUserManager().getUser(player);
    user.adjustStatistic(statistic, amount);
    int localTotal = user.getStatistic(statistic);
    if(slop.isAvailable()) {
      int remoteTotal = slop.addProgress(player, progressId, amount);
      return Math.max(localTotal, remoteTotal);
    }
    return localTotal;
  }

  private void unlockTiers(Player player, String baseId, int value, int[] thresholds) {
    for(int threshold : thresholds) {
      if(value >= threshold) {
        unlock(player, baseId + "." + threshold);
      }
    }
  }

  /**
   * Called once when a game starts (roles have been assigned).
   *
   * @param arena started arena
   */
  public void handleGameStart(Arena arena) {
    if(!enabled || arena == null || !runningGames.add(arena.getId())) {
      return;
    }
    lastMurdererKill.clear();
    lastDamagers.clear();
    lastDamagerAt.clear();
    for(Player player : arena.getPlayersLeft()) {
      IUser user = plugin.getUserManager().getUser(player);
      boolean special = Role.isRole(Role.MURDERER, user, arena) || Role.isRole(Role.ANY_DETECTIVE, user, arena);
      boolean wasSpecial = Boolean.TRUE.equals(lastGameSpecial.get(player.getUniqueId()));
      if(special && wasSpecial) {
        unlock(player, MurderAchievement.CHOSEN_ONE);
      }
      lastGameSpecial.put(player.getUniqueId(), special);
      slop.noteStart(player);
    }
  }

  /**
   * Called once when a game ends.
   *
   * @param arena       ended arena
   * @param murdererWon true when the murderer won
   * @param timeRanOut  true when the in-game timer reached zero
   */
  public void handleGameEnd(Arena arena, boolean murdererWon, boolean timeRanOut) {
    if(arena == null || !runningGames.remove(arena.getId())) {
      return;
    }
    lastMurdererKill.clear();
    lastDamagers.clear();
    lastDamagerAt.clear();
    if(!enabled) {
      return;
    }
    int remaining = arena.getPlayersLeft().size();
    if(arena.isInfection()) {
      for(Player player : new ArrayList<>(arena.getPlayersLeft())) {
        IUser user = plugin.getUserManager().getUser(player);
        boolean infected = Role.isRole(Role.INFECTED, user, arena);
        if(murdererWon != infected) {
          continue;
        }
        slop.noteWin(player);
        if(infected) {
          continue;
        }
        int innocentWins = addProgress(player, PROGRESS_INNOCENT_WINS, STAT_INNOCENT_WINS, 1);
        unlockTiers(player, "mm.survivor", innocentWins, SURVIVOR_THRESHOLDS);
        if(timeRanOut) {
          unlock(player, MurderAchievement.CANT_TOUCH_THIS);
        }
        if(remaining <= 3) {
          unlock(player, MurderAchievement.RUN_FORREST);
        }
      }
      return;
    }
    for(Player player : new ArrayList<>(arena.getPlayersLeft())) {
      IUser user = plugin.getUserManager().getUser(player);
      boolean isMurderer = Role.isRole(Role.MURDERER, user, arena);
      if(murdererWon) {
        if(!isMurderer) {
          continue;
        }
        slop.noteWin(player);
        int specialWins = addProgress(player, PROGRESS_SPECIAL_WINS, STAT_SPECIAL_WINS, 1);
        unlockTiers(player, "mm.agent47", specialWins, AGENT47_THRESHOLDS);
        continue;
      }
      if(isMurderer) {
        continue;
      }
      slop.noteWin(player);
      if(Role.isRole(Role.DETECTIVE, user, arena)) {
        int detectiveWins = addProgress(player, PROGRESS_DETECTIVE_WINS, STAT_DETECTIVE_WINS, 1);
        int specialWins = addProgress(player, PROGRESS_SPECIAL_WINS, STAT_SPECIAL_WINS, 1);
        unlockTiers(player, "mm.sherlock", detectiveWins, SHERLOCK_THRESHOLDS);
        unlockTiers(player, "mm.agent47", specialWins, AGENT47_THRESHOLDS);
      } else {
        int innocentWins = addProgress(player, PROGRESS_INNOCENT_WINS, STAT_INNOCENT_WINS, 1);
        unlockTiers(player, "mm.survivor", innocentWins, SURVIVOR_THRESHOLDS);
      }
      if(timeRanOut) {
        unlock(player, MurderAchievement.CANT_TOUCH_THIS);
      }
      if(remaining <= 3) {
        unlock(player, MurderAchievement.RUN_FORREST);
      }
    }
  }

  /**
   * Called when a player picks up gold.
   *
   * @param player    player that picked it up
   * @param amount    picked up amount
   * @param localGold gold the player has in the current round
   */
  public void handleGoldPickup(Player player, int amount, int localGold) {
    if(!enabled || player == null || amount <= 0) {
      return;
    }
    unlock(player, MurderAchievement.OOH_SHINY);
    int total = addProgress(player, PROGRESS_GOLD, STAT_GOLD, amount);
    if(localGold >= 10) {
      unlock(player, MurderAchievement.HOARDER);
    }
    if(total >= 1000) {
      unlock(player, MurderAchievement.MAGNATE);
    }
    unlockTiers(player, "mm.hoarder-tier", total, HOARDER_THRESHOLDS);
  }

  /**
   * Called when a player dies by drowning.
   *
   * @param player drowned player
   */
  public void handleDrowning(Player player) {
    if(!enabled || player == null) {
      return;
    }
    unlock(player, MurderAchievement.LEARN_TO_SWIM);
    int drowns = addProgress(player, PROGRESS_DROWNS, STAT_DROWNS, 1);
    if(drowns >= 5) {
      unlock(player, MurderAchievement.SLEEPING_WITH_THE_FISHES);
    }
  }

  /**
   * Called when a player picks up the dead detective's bow.
   *
   * @param player player that picked it up
   */
  public void handleBowPickup(Player player) {
    unlock(player, MurderAchievement.HES_DEAD_JIM);
  }

  /**
   * Remembers who damaged a player. Kills are applied with {@code damage()}, so
   * {@link Player#getKiller()} is not reliable and the death handler uses this.
   *
   * @param victim   damaged player
   * @param attacker player that damaged him
   */
  public void markDamager(Player victim, Player attacker) {
    if(victim == null || attacker == null || victim.equals(attacker)) {
      return;
    }
    lastDamagers.put(victim.getUniqueId(), attacker.getUniqueId());
    lastDamagerAt.put(victim.getUniqueId(), System.currentTimeMillis());
  }

  /**
   * @param victim dead player
   * @return the last player that damaged him, or null
   */
  public Player getDamager(Player victim) {
    if(victim == null) {
      return null;
    }
    Long at = lastDamagerAt.remove(victim.getUniqueId());
    UUID damagerId = lastDamagers.remove(victim.getUniqueId());
    if(damagerId == null || at == null || System.currentTimeMillis() - at > 10000L) {
      return null;
    }
    Player damager = Bukkit.getPlayer(damagerId);
    return damager != null && damager.isOnline() ? damager : null;
  }

  /**
   * Records that the murderer killed someone (used by the "within 5 seconds"
   * achievements).
   *
   * @param murderer murderer that killed
   */
  public void handleMurdererKill(Player murderer) {
    if(murderer != null) {
      lastMurdererKill.put(murderer.getUniqueId(), System.currentTimeMillis());
    }
  }

  /**
   * Called when the murderer dies.
   *
   * @param murderer dead murderer
   * @param killer   player that killed him, may be null
   * @param arena    arena of the murderer
   */
  public void handleMurdererDeath(Player murderer, Player killer, Arena arena) {
    if(!enabled || murderer == null || arena == null) {
      return;
    }
    long now = System.currentTimeMillis();
    Long killedAt = lastMurdererKill.get(murderer.getUniqueId());
    boolean recentKill = killedAt != null && now - killedAt <= 5000L;

    if(killer != null) {
      IUser killerUser = plugin.getUserManager().getUser(killer);
      boolean detective = Role.isRole(Role.DETECTIVE, killerUser, arena);
      if(detective) {
        unlock(killer, MurderAchievement.JOB_WELL_DONE);
      }
      if(Role.isRole(Role.INNOCENT, killerUser, arena) || Role.isRole(Role.FAKE_DETECTIVE, killerUser, arena)) {
        unlock(killer, MurderAchievement.VIGILANTE);
      }
      if(recentKill) {
        unlock(killer, MurderAchievement.CAUGHT_IN_THE_ACT);
      }
      if(arena.getDeaths().isEmpty()) {
        unlock(killer, MurderAchievement.LUCKY_GUESS);
      }
      int inGameLength = plugin.getConfig().getInt("Time-Manager.In-Game", -1);
      // Without a time limit the arena timer counts up, so it already is the elapsed time
      int elapsed = inGameLength > 0 ? inGameLength - arena.getTimer() : arena.getElapsedTime();
      if(elapsed >= 0 && elapsed <= 30) {
        unlock(killer, MurderAchievement.QUICK_SERVICE);
      }
      if(arena.getPlayersLeft().size() <= 2) {
        unlock(killer, MurderAchievement.FRIENDS);
        if(detective) {
          unlock(killer, MurderAchievement.TOOK_YOU_LONG_ENOUGH);
        }
      }
    }

    if(recentKill && killer != null && Role.isRole(Role.DETECTIVE, plugin.getUserManager().getUser(killer), arena)) {
      unlock(murderer, MurderAchievement.WASNT_ME);
    }
  }

  /**
   * Called when a thrown knife kills a player.
   *
   * @param murderer murderer that threw the knife
   * @param victim   killed player
   */
  public void handleSwordThrowKill(Player murderer, Player victim) {
    if(!enabled || murderer == null) {
      return;
    }
    handleMurdererKill(murderer);
    if(distance(murderer, victim) >= 30) {
      unlock(murderer, MurderAchievement.ON_POINT);
    }
  }

  /**
   * Called when a bow shot kills a player.
   *
   * @param shooter player that shot
   * @param victim  killed player
   * @param arena   arena of the shooter
   */
  public void handleBowKill(Player shooter, Player victim, Arena arena) {
    if(!enabled || shooter == null || victim == null || arena == null) {
      return;
    }
    IUser shooterUser = plugin.getUserManager().getUser(shooter);
    IUser victimUser = plugin.getUserManager().getUser(victim);
    if(Role.isRole(Role.MURDERER, shooterUser, arena)) {
      handleMurdererKill(shooter);
      if(Role.isRole(Role.ANY_DETECTIVE, victimUser, arena)) {
        unlock(shooter, MurderAchievement.HUMILIATED);
      }
      return;
    }
    if(Role.isRole(Role.MURDERER, victimUser, arena) && distance(shooter, victim) >= 30) {
      unlock(shooter, MurderAchievement.BULLSEYE);
    }
  }

  /**
   * Called when a thrown knife missed every player.
   *
   * @param thrower     murderer that threw the knife
   * @param nearPlayers players the knife passed closely
   */
  public void handleSwordNearMiss(Player thrower, Collection<Player> nearPlayers) {
    if(!enabled || thrower == null || nearPlayers == null || nearPlayers.isEmpty()) {
      return;
    }
    Arena arena = plugin.getArenaRegistry().getArena(thrower);
    if(arena == null) {
      return;
    }
    for(Player nearby : nearPlayers) {
      if(nearby == null || nearby.equals(thrower) || !plugin.getArenaRegistry().isInArena(nearby)) {
        continue;
      }
      IUser user = plugin.getUserManager().getUser(nearby);
      if(user.isSpectator() || Role.isRole(Role.MURDERER, user, arena)) {
        continue;
      }
      unlock(nearby, MurderAchievement.FLASHBACK);
    }
  }

  /**
   * Called when an arrow hit a block. When the murderer stood close to the impact
   * he narrowly dodged the shot.
   *
   * @param shooter  player that shot the arrow
   * @param arena    arena of the shooter
   * @param location impact location
   */
  public void handleArrowNearMiss(Player shooter, Arena arena, Location location) {
    if(!enabled || shooter == null || arena == null || location == null || location.getWorld() == null) {
      return;
    }
    for(Player nearby : location.getWorld().getPlayers()) {
      if(nearby.getLocation().distanceSquared(location) <= 1.44D) {
        // the arrow hit a player, not a block
        return;
      }
    }
    double radiusSquared = nearMissRadius * nearMissRadius;
    for(Player nearby : location.getWorld().getPlayers()) {
      if(nearby.equals(shooter) || !plugin.getArenaRegistry().isInArena(nearby)) {
        continue;
      }
      IUser user = plugin.getUserManager().getUser(nearby);
      if(user.isSpectator() || !Role.isRole(Role.MURDERER, user, arena)) {
        continue;
      }
      if(nearby.getLocation().distanceSquared(location) <= radiusSquared) {
        unlock(nearby, MurderAchievement.ALMOST_CAUGHT);
      }
    }
  }

  private double distance(Player first, Player second) {
    if(first == null || second == null || first.getWorld() == null || !first.getWorld().equals(second.getWorld())) {
      return -1;
    }
    return first.getLocation().distance(second.getLocation());
  }

  /**
   * Sends a short achievement summary to a command sender.
   *
   * @param viewer player that runs the command
   * @param target player the summary is about
   */
  public void sendSummary(Player viewer, Player target) {
    if(viewer == null || target == null) {
      return;
    }
    int unlocked = 0;
    int points = 0;
    java.util.List<String> names = new ArrayList<>();
    for(AchievementDefinition definition : catalog.values()) {
      if(has(target, definition.getId())) {
        unlocked++;
        points += definition.getPoints();
        names.add(definition.getName());
      }
    }
    viewer.sendMessage(ChatColor.GOLD + "" + ChatColor.BOLD + "MurderMystery achievements " + ChatColor.GRAY + "- " + target.getName());
    viewer.sendMessage(ChatColor.GRAY + "Unlocked: " + ChatColor.GREEN + unlocked + ChatColor.GRAY + "/" + catalog.size()
        + ChatColor.DARK_GRAY + " | " + ChatColor.GRAY + "Points: " + ChatColor.GREEN + points);
    if(slop.isAvailable()) {
      viewer.sendMessage(ChatColor.GRAY + "Open " + ChatColor.YELLOW + "/achievements" + ChatColor.GRAY
          + " for the shared slopCore menu.");
      return;
    }
    if(names.isEmpty()) {
      viewer.sendMessage(ChatColor.GRAY + "No achievements unlocked yet.");
      return;
    }
    viewer.sendMessage(ChatColor.GRAY + "Unlocked: " + ChatColor.GREEN + String.join(ChatColor.GRAY + ", " + ChatColor.GREEN, names));
  }
}


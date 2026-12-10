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

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.api.arena.IPluginArena;
import plugily.projects.minigamesbox.classic.arena.PluginArena;
import plugily.projects.minigamesbox.classic.arena.PluginArenaRegistry;
import plugily.projects.minigamesbox.classic.handlers.language.MessageBuilder;
import plugily.projects.minigamesbox.classic.utils.configuration.ConfigUtils;
import plugily.projects.minigamesbox.classic.utils.serialization.LocationSerializer;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.special.SpecialBlock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Created by Tom on 27/07/2014.
 */
public class ArenaRegistry extends PluginArenaRegistry {

  /**
   * Order in which arenas are displayed in the arena selector.
   */
  private static final List<IArenaState> STATE_ORDER = new ArrayList<>();

  static {
    STATE_ORDER.add(IArenaState.WAITING_FOR_PLAYERS);
    STATE_ORDER.add(IArenaState.STARTING);
    STATE_ORDER.add(IArenaState.IN_GAME);
    STATE_ORDER.add(IArenaState.ENDING);
    STATE_ORDER.add(IArenaState.RESTARTING);
    STATE_ORDER.add(IArenaState.FULL_GAME);
  }

  private final Main plugin;

  public ArenaRegistry(Main plugin) {
    super(plugin);
    this.plugin = plugin;
  }

  @Override
  public PluginArena getNewArena(String id) {
    return new Arena(id);
  }

  @Override
  public void registerArenas() {
    if(plugin.getLobbyManager() != null) {
      plugin.getLobbyManager().reload();
    }
    if(plugin.getAchievementManager() != null) {
      // /mma reload calls this after reloadConfig(), keep achievement settings in sync
      plugin.getAchievementManager().reloadSettings();
    }
    if(plugin.getWeatherHandler() != null) {
      plugin.getWeatherHandler().reloadSettings();
    }
    // MiniGamesBox registers every arena through registerArena(String), which
    // prepares its world before validation, so no separate pass is needed here.
    new ArenaModeSplitter(plugin).splitMissingModes();
    super.registerArenas();
  }

  @Override
  public void registerArena(String key) {
    prepareArenaWorld(key);
    super.registerArena(key);
  }

  /**
   * Loads the map/world of one arena.
   *
   * @param id arena identifier
   */
  private void prepareArenaWorld(String id) {
    if(id == null || id.equalsIgnoreCase("default")) {
      return;
    }
    FileConfiguration config = ConfigUtils.getConfig(plugin, "arenas");
    if(!config.contains("instances." + id)) {
      return;
    }
    // The shared lobby also works when world management is disabled
    ensureEndLocation(config, id);
    String path = "instances." + id + ".";
    // generated copies (e.g. infection arenas) always run in their own cloned world
    String clonedFrom = config.getString(path + "cloned-from", "");
    boolean forceClone = clonedFrom != null && !clonedFrom.trim().isEmpty();
    if(!plugin.getArenaWorldManager().isEnabled() && !forceClone) {
      return;
    }
    String worldName = config.getString(path + "world");
    if(worldName == null || worldName.isEmpty()) {
      // Fall back to the world stored in the arena locations (older configs)
      worldName = extractWorldName(config.getString(path + "lobbylocation"));
    }
    if(worldName == null || worldName.isEmpty()) {
      worldName = extractWorldName(config.getString(path + "startlocation"));
    }
    if(worldName == null || worldName.isEmpty()) {
      worldName = id;
    }
    String mapName = config.getString(path + "use-map", worldName);
    // ArenaWorldManager logs a warning itself when the map cannot be loaded
    plugin.getArenaWorldManager().loadArenaWorld(id, worldName, mapName, forceClone);
  }

  /**
   * Arenas leave through the shared lobby, so a missing end location is filled with
   * the lobby location. This keeps MiniGamesBox arena validation working without
   * asking admins to set an end location for every arena (BedWars1058 style).
   *
   * @param config arena configuration
   * @param id     arena identifier
   */
  private void ensureEndLocation(FileConfiguration config, String id) {
    if(plugin.getLobbyManager() == null || !plugin.getLobbyManager().isSet()) {
      return;
    }
    String path = "instances." + id + ".endlocation";
    String current = config.getString(path);
    if(current != null && !current.trim().isEmpty()) {
      return;
    }
    config.set(path, plugin.getLobbyManager().getSerializedLocation());
    ConfigUtils.saveConfig(plugin, config, "arenas");
    plugin.getDebugger().debug("[Lobby] Arena {0} has no end location, using the shared lobby.", id);
  }

  /**
   * Reads the world name from a serialized location.
   *
   * @param serialized location string
   * @return world name or null
   */
  private String extractWorldName(String serialized) {
    if(serialized == null || serialized.isEmpty() || !serialized.contains(",")) {
      return null;
    }
    String worldName = serialized.split(",")[0];
    return worldName.isEmpty() ? null : worldName;
  }

  @Override
  public boolean additionalValidatorChecks(ConfigurationSection section, PluginArena arena, String id) {
    if(!super.additionalValidatorChecks(section, arena, id)) {
      section.set(id + ".isdone", false);
      return false;
    }
    return loadArenaData(section, (Arena) arena, id);
  }

  /**
   * Reads all MurderMystery specific arena settings from the config.
   *
   * @param section arena configuration section
   * @param arena   arena to fill
   * @param id      arena identifier
   * @return true if the arena configuration is valid
   */
  public boolean loadArenaData(ConfigurationSection section, Arena arena, String id) {
    String path = id + ".";
    World arenaWorld = plugin.getArenaWorldManager().getArenaWorld(id);
    if(arenaWorld == null) {
      // World management disabled or the world name differs from the arena id:
      // the start location is always inside the map
      Location configuredStart = parseLocation(id, section.getString(path + "startlocation"), true);
      if(configuredStart != null) {
        arenaWorld = configuredStart.getWorld();
      }
    }
    if(arenaWorld == null) {
      plugin.getDebugger().sendConsoleMsg(new MessageBuilder("VALIDATOR_INVALID_ARENA_CONFIGURATION")
          .asKey().value("WORLD IS NOT LOADED").arena(arena).build());
      section.set(path + "isdone", false);
      return false;
    }

    String mapName = section.getString(path + "use-map", section.getString(path + "mapname", arenaWorld.getName()));
    arena.setWorldName(arenaWorld.getName());
    arena.setMapName(mapName);
    arena.setGroup(section.getString(path + "group", "default"));
    arena.setGameMode(ArenaGameMode.parse(section.getString(path + "gamemode", "classic")));

    // MiniGamesBox defaults every missing location to the *main world* spawn. Never
    // let that leak into the arena world: read the waiting location from the config
    // and fall back to the start location or the arena world spawn instead.
    Location waitingLocation = parseLocation(id, section.getString(path + "lobbylocation"), true);
    if(waitingLocation != null && !isArenaWorldLocation(waitingLocation, arenaWorld, mapName, id)) {
      // A waiting spot outside the map (e.g. the shared lobby) would put players at
      // the lobby coordinates inside the arena world after binding - reject it.
      plugin.getDebugger().sendConsoleMsg(new MessageBuilder("VALIDATOR_INVALID_ARENA_CONFIGURATION")
          .asKey().value("WAITING LOBBY LOCATION IS OUTSIDE THE ARENA WORLD - USING THE START LOCATION").arena(arena).build());
      waitingLocation = null;
    }
    if(waitingLocation != null && !arenaWorld.equals(waitingLocation.getWorld())) {
      // Map template world (world folders/slime clones) -> running arena world
      waitingLocation.setWorld(arenaWorld);
    }
    if(waitingLocation == null) {
      waitingLocation = parseLocation(id, section.getString(path + "startlocation"));
      if(waitingLocation != null) {
        section.set(path + "lobbylocation", serializeLocation(waitingLocation));
        saveArenaConfig(section);
        plugin.getDebugger().sendConsoleMsg(new MessageBuilder("VALIDATOR_INVALID_ARENA_CONFIGURATION")
            .asKey().value("NO VALID WAITING LOBBY LOCATION SET - USING THE START LOCATION").arena(arena).build());
      }
    }
    if(waitingLocation == null) {
      waitingLocation = arenaWorld.getSpawnLocation().clone();
      plugin.getDebugger().sendConsoleMsg(new MessageBuilder("VALIDATOR_INVALID_ARENA_CONFIGURATION")
          .asKey().value("NO VALID WAITING LOBBY LOCATION SET - USING THE ARENA WORLD SPAWN").arena(arena).build());
    }
    arena.setLobbyLocation(waitingLocation);

    Location startLocation = parseLocation(id, section.getString(path + "startlocation"));
    if(startLocation != null) {
      arena.setStartLocation(startLocation);
    }
    Location spectateLocation = parseLocation(id, section.getString(path + "spectatorlocation"));
    if(spectateLocation != null) {
      arena.setSpectatorLocation(spectateLocation);
    }
    // The end location may deliberately point at the shared lobby, keep its world
    Location endLocation = parseLocation(id, section.getString(path + "endlocation"), true);
    if(endLocation != null) {
      arena.setEndLocation(endLocation);
    }

    List<Location> playerSpawnPoints = parseLocations(id, section.getStringList(path + "playerspawnpoints"));
    if(playerSpawnPoints.isEmpty()) {
      plugin.getDebugger().sendConsoleMsg(new MessageBuilder("VALIDATOR_INVALID_ARENA_CONFIGURATION")
          .asKey().value("NO PLAYER SPAWN POINTS SET").arena(arena).build());
      section.set(path + "isdone", false);
      return false;
    }
    arena.setPlayerSpawnPoints(playerSpawnPoints);

    List<Location> goldSpawnPoints = parseLocations(id, section.getStringList(path + "goldspawnpoints"));
    if(goldSpawnPoints.isEmpty()) {
      plugin.getDebugger().sendConsoleMsg(new MessageBuilder("VALIDATOR_INVALID_ARENA_CONFIGURATION")
          .asKey().value("NO GOLD SPAWN POINTS SET (ARENA WILL NOT SPAWN GOLD)").arena(arena).build());
    }
    arena.setGoldSpawnPoints(goldSpawnPoints);

    arena.setSpawnGoldTime(section.getInt(path + "spawngoldtime", 5));
    arena.setHideChances(section.getBoolean(path + "hidechances"));
    arena.setGoldVisuals(section.getBoolean(path + "goldvisuals"));
    arena.setArenaOption("MURDERER_DIVIDER", section.getInt(path + "playerpermurderer", 5));
    arena.setArenaOption("DETECTIVE_DIVIDER", section.getInt(path + "playerperdetective", 7));

    List<SpecialBlock> specialBlocks = new ArrayList<>();
    for(Location location : parseLocations(id, section.getStringList(path + "mystery-cauldrons"))) {
      specialBlocks.add(new SpecialBlock(location, SpecialBlock.SpecialBlockType.MYSTERY_CAULDRON));
    }
    for(Location location : parseLocations(id, section.getStringList(path + "confessionals"))) {
      specialBlocks.add(new SpecialBlock(location, SpecialBlock.SpecialBlockType.PRAISE_DEVELOPER));
    }
    specialBlocks.forEach(arena::loadSpecialBlock);
    return true;
  }

  /**
   * Parses serialized locations and binds them to the arena world.
   *
   * @param arenaId   arena identifier
   * @param locations serialized locations
   * @return list of valid locations
   */
  private List<Location> parseLocations(String arenaId, List<String> locations) {
    List<Location> parsed = new ArrayList<>();
    if(locations == null) {
      return parsed;
    }
    for(String serialized : locations) {
      Location location = parseLocation(arenaId, serialized);
      if(location != null) {
        parsed.add(location);
      }
    }
    return parsed;
  }

  /**
   * Parses one serialized location.
   *
   * @param arenaId    arena identifier
   * @param serialized serialized location
   * @return location or null
   */
  private Location parseLocation(String arenaId, String serialized) {
    return parseLocation(arenaId, serialized, false);
  }

  /**
   * Parses one serialized location.
   *
   * @param arenaId         arena identifier
   * @param serialized      serialized location
   * @param keepStoredWorld keep the world written in the string when it is loaded
   * @return location or null
   */
  private Location parseLocation(String arenaId, String serialized, boolean keepStoredWorld) {
    Location location = plugin.getArenaWorldManager().parseLocation(arenaId, serialized, keepStoredWorld);
    if(location == null && !plugin.getArenaWorldManager().isEnabled()) {
      location = LocationSerializer.getLocation(serialized);
    }
    return location != null && location.getWorld() != null ? location : null;
  }

  private String serializeLocation(Location location) {
    return location.getWorld().getName() + "," + round(location.getX()) + "," + round(location.getY()) + ","
        + round(location.getZ()) + "," + round(location.getYaw()) + "," + round(location.getPitch());
  }

  private double round(double value) {
    return Math.round(value * 100.0D) / 100.0D;
  }

  private void saveArenaConfig(ConfigurationSection section) {
    if(section.getRoot() instanceof FileConfiguration) {
      ConfigUtils.saveConfig(plugin, (FileConfiguration) section.getRoot(), "arenas");
    }
  }

  /**
   * Checks whether a configured location belongs to the arena (running world, map
   * template or arena id) instead of another world such as the shared lobby.
   *
   * @param location   location to check
   * @param arenaWorld running arena world
   * @param mapName    map template name
   * @param arenaId    arena identifier
   * @return true when the location is an arena location
   */
  private boolean isArenaWorldLocation(Location location, World arenaWorld, String mapName, String arenaId) {
    if(location == null || location.getWorld() == null || arenaWorld == null) {
      return false;
    }
    String worldName = location.getWorld().getName();
    return worldName.equalsIgnoreCase(arenaWorld.getName())
        || (mapName != null && worldName.equalsIgnoreCase(mapName))
        || (arenaId != null && worldName.equalsIgnoreCase(arenaId));
  }

  /**
   * Reloads an arena after it was changed in the setup, e.g. to reload all
   * locations and mark the arena as ready.
   *
   * @param id arena identifier
   */
  public void reloadArena(String id) {
    List<String> created = new ArenaModeSplitter(plugin).splitMissingModes();
    Arena existing = getArena(id);
    FileConfiguration config = ConfigUtils.getConfig(plugin, "arenas");
    ConfigurationSection section = config.getConfigurationSection("instances");
    if(section == null) {
      return;
    }
    if(existing == null) {
      registerArena(id.toLowerCase(Locale.ENGLISH));
      registerCreated(created);
      return;
    }

    existing.stopGoldVisuals();
    for(SpecialBlock specialBlock : existing.getSpecialBlocks()) {
      if(specialBlock.getArmorStandHologram() != null) {
        specialBlock.getArmorStandHologram().delete();
      }
    }
    existing.getSpecialBlocks().clear();

    // Reset options first, loadArenaData applies the configured values afterwards
    existing.loadArenaOptions();
    boolean valid = loadArenaData(section, existing, id);
    existing.setReady(valid);
    if(!valid) {
      section.set(id + ".isdone", false);
    }
    ConfigUtils.saveConfig(plugin, config, "arenas");
    registerCreated(created);
  }

  private void registerCreated(List<String> created) {
    for(String createdId : created) {
      if(getArena(createdId) == null) {
        registerArena(createdId.toLowerCase(Locale.ENGLISH));
      }
    }
  }

  /**
   * @param group map selector group, "default" for all arenas, or a game mode (classic, infection)
   * @return arenas of the group sorted by state and player amount
   */
  public List<Arena> getSortedArenas(String group) {
    boolean modeFilter = group != null && (group.equalsIgnoreCase("classic") || group.equalsIgnoreCase("infection"));
    ArenaGameMode mode = modeFilter ? ArenaGameMode.parse(group) : null;
    List<Arena> arenas = new ArrayList<>();
    for(Arena arena : getPluginArenas()) {
      if(modeFilter) {
        if(arena.getGameMode() == mode) {
          arenas.add(arena);
        }
        continue;
      }
      if(group == null || group.isEmpty() || group.equalsIgnoreCase("default") || group.equalsIgnoreCase(arena.getGroup())) {
        arenas.add(arena);
      }
    }
    arenas.sort(Comparator.<Arena>comparingInt(arena -> STATE_ORDER.indexOf(arena.getArenaState()))
        .thenComparing(Comparator.comparingInt((Arena arena) -> arena.getPlayers().size()).reversed()));
    return arenas;
  }


  @Override
  public @Nullable Arena getArena(Player player) {
    IPluginArena pluginArena = super.getArena(player);
    if(pluginArena instanceof Arena) {
      return (Arena) pluginArena;
    }
    return null;
  }

  @Override
  public @Nullable Arena getArena(String id) {
    IPluginArena pluginArena = super.getArena(id);
    if(pluginArena instanceof Arena) {
      return (Arena) pluginArena;
    }
    return null;
  }

  public @NotNull List<Arena> getPluginArenas() {
    List<Arena> arenas = new ArrayList<>();
    for(IPluginArena pluginArena : super.getArenas()) {
      if(pluginArena instanceof Arena) {
        arenas.add((Arena) pluginArena);
      }
    }
    return arenas;
  }
}

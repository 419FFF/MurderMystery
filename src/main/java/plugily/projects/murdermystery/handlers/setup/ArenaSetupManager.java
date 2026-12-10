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

package plugily.projects.murdermystery.handlers.setup;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import plugily.projects.minigamesbox.classic.utils.configuration.ConfigUtils;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.Arena;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * BedWars1058 style arena setup.
 * <p>
 * {@code /mma setuparena <map>} creates the arena world (or loads the map from
 * SlimeWorldManager/world folder), teleports the admin inside it and gives him a
 * setup item. The setup item opens a chest GUI where every value of the arena is
 * one click away: locations are taken from the player position, numbers are typed
 * in chat and toggles flip instantly. {@code Save & Exit} validates the arena and
 * registers it.
 *
 * @author Plugily Projects
 */
public class ArenaSetupManager implements Listener {

  private final Main plugin;
  private final Map<UUID, SetupSession> sessions = new HashMap<>();
  private final Map<UUID, Consumer<String>> chatPrompts = new ConcurrentHashMap<>();

  public ArenaSetupManager(Main plugin) {
    this.plugin = plugin;
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
  }

  /**
   * @param player player to check
   * @return true if the player is currently editing an arena
   */
  public boolean isInSetup(Player player) {
    return player != null && sessions.containsKey(player.getUniqueId());
  }

  /**
   * @param player player to check
   * @return setup session or null
   */
  public SetupSession getSession(Player player) {
    return player == null ? null : sessions.get(player.getUniqueId());
  }

  /**
   * Starts (or continues) the setup of an arena.
   *
   * @param player  player that runs the setup
   * @param arenaId arena identifier/world name
   */
  public void openSetup(Player player, String arenaId) {
    String id = arenaId.toLowerCase(java.util.Locale.ENGLISH).replace(' ', '_');
    if(!id.equals(arenaId)) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Arena names must be lower case and without spaces. Using: " + ChatColor.GREEN + id);
    }
    if(sessions.containsKey(player.getUniqueId())) {
      SetupSession current = sessions.get(player.getUniqueId());
      if(current.getArenaId().equals(id)) {
        giveSetupItem(player);
        openGUI(player);
        return;
      }
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "You are already in a setup session. Use /mma setuparena exit first.");
      return;
    }
    Arena existing = plugin.getArenaRegistry().getArena(id);
    if(existing != null && !existing.getPlayers().isEmpty()) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Arena " + id + " is currently playing. Stop the game before editing it.");
      return;
    }
    if(plugin.getLobbyManager() != null && !plugin.getLobbyManager().isSet()) {
      player.sendMessage(ChatColor.YELLOW + "[MM] " + ChatColor.GRAY + "No shared lobby is set yet. Players will leave through the arena end location. Use "
          + ChatColor.YELLOW + "/" + plugin.getCommandAdminPrefix() + " setlobby" + ChatColor.GRAY + " to set one.");
    }

    createArenaConfig(id);
    World world = prepareWorld(id);
    if(world == null) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Could not create or load a world for arena " + ChatColor.YELLOW + id);
      return;
    }

    SetupSession session = new SetupSession(player.getUniqueId(), id);
    session.setPreviousLocation(player.getLocation());
    session.setPreviousGameMode(player.getGameMode());
    session.setPreviousAllowFlight(player.getAllowFlight());
    session.setPreviousFlying(player.isFlying());
    session.setPreviousItem(player.getInventory().getItem(0));
    sessions.put(player.getUniqueId(), session);

    Location teleport = readLocation(id, "lobbylocation");
    if(teleport == null || teleport.getWorld() == null) {
      teleport = world.getSpawnLocation().clone().add(0, 1, 0);
    }
    player.teleport(teleport);
    player.setGameMode(GameMode.CREATIVE);
    player.setAllowFlight(true);
    player.setFlying(true);
    giveSetupItem(player);
    openGUI(player);
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Editing arena " + ChatColor.YELLOW + id
        + ChatColor.GRAY + ". Click the blaze rod to open the setup menu.");
  }

  /**
   * Ends the setup session and restores the player.
   *
   * @param player       player to end the session for
   * @param teleportBack should the player be teleported back to his previous location
   */
  public void endSetup(Player player, boolean teleportBack) {
    SetupSession session = sessions.remove(player.getUniqueId());
    if(session == null) {
      return;
    }
    chatPrompts.remove(player.getUniqueId());
    player.closeInventory();
    player.getInventory().setItem(0, session.getPreviousItem());
    player.setGameMode(session.getPreviousGameMode());
    player.setAllowFlight(session.getPreviousAllowFlight());
    player.setFlying(session.getPreviousFlying());
    if(teleportBack && session.getPreviousLocation() != null) {
      player.teleport(session.getPreviousLocation());
    }
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Left the setup of " + ChatColor.YELLOW + session.getArenaId());
  }

  /**
   * Opens the setup GUI of the player session.
   *
   * @param player player to open it for
   */
  public void openGUI(Player player) {
    SetupSession session = getSession(player);
    if(session == null) {
      return;
    }
    FileConfiguration config = arenasConfig();
    String id = session.getArenaId();
    SetupHolder holder = new SetupHolder(id);
    Inventory inventory = Bukkit.createInventory(holder, 54, ChatColor.DARK_GRAY + "MurderMystery setup | " + id);
    holder.setInventory(inventory);

    ItemStack filler = item(Material.STAINED_GLASS_PANE, (short) 7, " ", null);
    for(int slot = 0; slot < inventory.getSize(); slot++) {
      inventory.setItem(slot, filler);
    }

    inventory.setItem(4, item(Material.PAPER, (short) 0, "&6&l" + id, null,
        "&7World: &f" + config.getString(path(id, "world"), id),
        "&7Map: &f" + config.getString(path(id, "use-map"), id),
        "&7Group: &f" + config.getString(path(id, "group"), "default"),
        "&7Shared lobby: &f" + (plugin.getLobbyManager() != null && plugin.getLobbyManager().isSet()
            ? plugin.getLobbyManager().getWorldName() : "&cnot set (/mma setlobby)"),
        "&7Status: " + (config.getBoolean(path(id, "isdone"), false) ? "&aRegistered" : "&cNot registered")));

    inventory.setItem(9, item(Material.LAPIS_BLOCK, (short) 0, "&9Waiting location", config.getString(path(id, "lobbylocation")),
        "&7Where players wait inside the map before the game.",
        "&7The shared lobby set with /mma setlobby is where they leave.",
        "&eLeft click to set it to your location."));
    inventory.setItem(10, item(Material.EMERALD_BLOCK, (short) 0, "&aStart location", config.getString(path(id, "startlocation")),
        "&7Where players are teleported when the game starts.",
        "&eLeft click to set it to your location."));
    inventory.setItem(11, item(Material.REDSTONE_BLOCK, (short) 0, "&cEnd location", config.getString(path(id, "endlocation")),
        "&7Only used when no shared lobby is set.",
        "&7All arenas leave through the lobby set with /mma setlobby.",
        "&7Must be outside of the arena world!",
        "&eLeft click to set it to your location."));
    inventory.setItem(12, item(Material.COMPASS, (short) 0, "&bSpectator location", config.getString(path(id, "spectatorlocation")),
        "&7Where spectators are teleported.",
        "&eLeft click to set it to your location."));

    inventory.setItem(14, item(Material.EMERALD, (short) 0, "&aPlayer spawn points",
        "&f" + config.getStringList(path(id, "playerspawnpoints")).size() + " set",
        "&7Random spots for players when the round starts.",
        "&eLeft click to add your location.",
        "&eShift click to clear the list."));
    inventory.setItem(16, item(Material.GOLD_INGOT, (short) 0, "&6Gold spawn points",
        "&f" + config.getStringList(path(id, "goldspawnpoints")).size() + " set",
        "&7Locations where gold ingots will spawn.",
        "&eLeft click to add your location.",
        "&eShift click to clear the list."));
    inventory.setItem(19, item(Material.CAULDRON, (short) 0, "&5Mystery cauldrons",
        "&f" + config.getStringList(path(id, "mystery-cauldrons")).size() + " set",
        "&7Look at a cauldron and click to add it.",
        "&7Configure potions in special_blocks.yml.",
        "&eShift click to clear the list."));
    inventory.setItem(20, item(Material.ENCHANTMENT_TABLE, (short) 0, "&dConfessionals",
        "&f" + config.getStringList(path(id, "confessionals")).size() + " set",
        "&7Look at an enchanting table and click to add it.",
        "&eShift click to clear the list."));

    fillSettings(inventory, config, id);
    player.openInventory(inventory);
  }

  private void fillSettings(Inventory inventory, FileConfiguration config, String id) {
    inventory.setItem(28, item(Material.PAPER, (short) 0, "&eMinimum players", "&f" + config.getInt(path(id, "minimumplayers"), 4),
        "&7Amount of players needed to start.",
        "&eClick to type a new value."));
    inventory.setItem(29, item(Material.PAPER, (short) 0, "&eMaximum players", "&f" + config.getInt(path(id, "maximumplayers"), 16),
        "&7Maximum amount of players of the arena.",
        "&eClick to type a new value."));
    inventory.setItem(30, item(Material.IRON_SWORD, (short) 0, "&cPlayers per murderer", "&f" + config.getInt(path(id, "playerpermurderer"), 5),
        "&71 murderer for that amount of players.",
        "&eClick to type a new value."));
    inventory.setItem(31, item(Material.BOW, (short) 0, "&bPlayers per detective", "&f" + config.getInt(path(id, "playerperdetective"), 7),
        "&71 detective for that amount of players.",
        "&eClick to type a new value."));
    inventory.setItem(32, item(Material.REDSTONE_TORCH_ON, (short) 0, "&6Gold spawn time",
        "&f" + config.getInt(path(id, "spawngoldtime"), 5) + "s",
        "&7Seconds between two gold spawns.",
        "&eClick to type a new value."));
    inventory.setItem(34, item(Material.REDSTONE, (short) 0, "&6Gold visuals", toggle(config.getBoolean(path(id, "goldvisuals"), false)),
        "&7Particles above gold spawn points.",
        "&eClick to toggle."));
    inventory.setItem(35, item(Material.GLOWSTONE_DUST, (short) 0, "&dHide role chances", toggle(config.getBoolean(path(id, "hidechances"), false)),
        "&7Hides the role chance action bar.",
        "&eClick to toggle."));
    inventory.setItem(37, item(Material.EMPTY_MAP, (short) 0, "&aMap template", "&f" + config.getString(path(id, "use-map"), id),
        "&7Slime world or world folder this arena is copied from.",
        "&eClick to type the map name."));
    inventory.setItem(39, item(Material.NAME_TAG, (short) 0, "&aArena group", "&f" + config.getString(path(id, "group"), "default"),
        "&7Group used by the arena selector.",
        "&eClick to type the group name."));
    inventory.setItem(45, item(Material.ARROW, (short) 0, "&cBack to lobby", null, "&7Leaves the setup without saving."));
    inventory.setItem(48, item(Material.EMERALD_BLOCK, (short) 0, "&a&lSave & Exit", null,
        "&7Validates the arena, saves the config",
        "&7and registers the arena.",
        "&eClick to save."));
    inventory.setItem(50, item(Material.TNT, (short) 0, "&4&lDelete arena", null,
        "&7Removes the arena from the config.",
        "&cShift click to delete!"));
  }

  @EventHandler
  public void onInventoryClick(InventoryClickEvent event) {
    if(!(event.getWhoClicked() instanceof Player)) {
      return;
    }
    Inventory topInventory = event.getView().getTopInventory();
    if(topInventory == null || !(topInventory.getHolder() instanceof SetupHolder)) {
      return;
    }
    event.setCancelled(true);
    if(event.getClickedInventory() == null || !event.getClickedInventory().equals(topInventory)) {
      return;
    }
    Player player = (Player) event.getWhoClicked();
    SetupSession session = getSession(player);
    if(session == null) {
      player.closeInventory();
      return;
    }
    if(chatPrompts.containsKey(player.getUniqueId())) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Finish the current chat input first.");
      return;
    }

    String id = session.getArenaId();
    boolean shift = event.isShiftClick();
    FileConfiguration config = arenasConfig();
    switch(event.getRawSlot()) {
      case 9:
        setLocation(player, id, "lobbylocation");
        break;
      case 10:
        setLocation(player, id, "startlocation");
        break;
      case 11:
        setLocation(player, id, "endlocation");
        break;
      case 12:
        setLocation(player, id, "spectatorlocation");
        break;
      case 14:
        if(shift) {
          clearList(player, id, "playerspawnpoints");
        } else {
          addToList(player, id, "playerspawnpoints", player.getLocation());
        }
        break;
      case 16:
        if(shift) {
          clearList(player, id, "goldspawnpoints");
        } else {
          addToList(player, id, "goldspawnpoints", player.getLocation());
        }
        break;
      case 19:
        if(shift) {
          clearList(player, id, "mystery-cauldrons");
        } else {
          addTargetedBlock(player, id, "mystery-cauldrons", Material.CAULDRON);
        }
        break;
      case 20:
        if(shift) {
          clearList(player, id, "confessionals");
        } else {
          addTargetedBlock(player, id, "confessionals", Material.ENCHANTMENT_TABLE);
        }
        break;
      case 28:
        askForNumber(player, "Minimum players", 1, 100, value -> setInt(player, id, "minimumplayers", value));
        return;
      case 29:
        askForNumber(player, "Maximum players", 1, 100, value -> setInt(player, id, "maximumplayers", value));
        return;
      case 30:
        askForNumber(player, "Players per murderer", 1, 50, value -> setInt(player, id, "playerpermurderer", value));
        return;
      case 31:
        askForNumber(player, "Players per detective", 1, 50, value -> setInt(player, id, "playerperdetective", value));
        return;
      case 32:
        askForNumber(player, "Gold spawn time", 1, 300, value -> setInt(player, id, "spawngoldtime", value));
        return;
      case 34:
        config.set(path(id, "goldvisuals"), !config.getBoolean(path(id, "goldvisuals")));
        saveConfig(config);
        break;
      case 35:
        config.set(path(id, "hidechances"), !config.getBoolean(path(id, "hidechances")));
        saveConfig(config);
        break;
      case 37:
        askForText(player, "Map template", value -> {
          FileConfiguration mapConfig = arenasConfig();
          mapConfig.set(path(id, "use-map"), value);
          saveConfig(mapConfig);
          player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Map set to " + ChatColor.YELLOW + value
              + ChatColor.GRAY + ". Restart the server to load it.");
          openGUI(player);
        });
        return;
      case 39:
        askForText(player, "Arena group", value -> {
          FileConfiguration groupConfig = arenasConfig();
          groupConfig.set(path(id, "group"), value);
          saveConfig(groupConfig);
          openGUI(player);
        });
        return;
      case 45:
        endSetup(player, true);
        return;
      case 48:
        saveArena(player, id);
        return;
      case 50:
        if(shift) {
          deleteArena(player, id);
        } else {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Shift click the TNT to delete this arena.");
        }
        return;
      default:
        return;
    }
    openGUI(player);
  }

  @EventHandler
  public void onSetupItemUse(PlayerInteractEvent event) {
    if(event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
      return;
    }
    Player player = event.getPlayer();
    if(!isInSetup(player)) {
      return;
    }
    ItemStack item = player.getItemInHand();
    if(item == null || item.getType() != Material.BLAZE_ROD || !item.hasItemMeta() || item.getItemMeta() == null
        || !item.getItemMeta().hasDisplayName() || !item.getItemMeta().getDisplayName().contains("Arena Setup")) {
      return;
    }
    event.setCancelled(true);
    openGUI(player);
  }

  @EventHandler(priority = EventPriority.LOWEST)
  public void onChat(AsyncPlayerChatEvent event) {
    Consumer<String> prompt = chatPrompts.remove(event.getPlayer().getUniqueId());
    if(prompt == null) {
      return;
    }
    event.setCancelled(true);
    String message = event.getMessage().trim();
    Bukkit.getScheduler().runTask(plugin, () -> prompt.accept(message));
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    chatPrompts.remove(event.getPlayer().getUniqueId());
    sessions.remove(event.getPlayer().getUniqueId());
  }

  /**
   * Validates and saves the arena, then registers it.
   *
   * @param player player that saves
   * @param id     arena identifier
   */
  public void saveArena(Player player, String id) {
    FileConfiguration config = arenasConfig();
    List<String> missing = new ArrayList<>();
    for(String key : new String[]{"lobbylocation", "startlocation", "spectatorlocation"}) {
      if(config.getString(path(id, key)) == null) {
        missing.add(key);
      }
    }
    if(config.getString(path(id, "endlocation")) == null) {
      if(plugin.getLobbyManager() != null && plugin.getLobbyManager().isSet()) {
        // Leaving uses the shared lobby, the end location is only a MGB fallback
        config.set(path(id, "endlocation"), plugin.getLobbyManager().getSerializedLocation());
      } else {
        missing.add("endlocation");
      }
    }
    if(config.getStringList(path(id, "playerspawnpoints")).isEmpty()) {
      missing.add("playerspawnpoints");
    }
    if(config.getStringList(path(id, "goldspawnpoints")).isEmpty()) {
      missing.add("goldspawnpoints");
    }
    int minimum = config.getInt(path(id, "minimumplayers"), 4);
    int maximum = config.getInt(path(id, "maximumplayers"), 16);
    if(minimum > maximum) {
      missing.add("minimumplayers is bigger than maximumplayers");
    }
    if(!missing.isEmpty()) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Cannot save the arena yet. Missing: "
          + ChatColor.YELLOW + String.join(", ", missing));
      return;
    }

    config.set(path(id, "isdone"), true);
    saveConfig(config);
    plugin.getArenaRegistry().reloadArena(id);

    if(plugin.getArenaRegistry().getArena(id) == null) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Arena was saved but could not be registered. Check the console for details.");
      return;
    }
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Arena " + ChatColor.YELLOW + id
        + ChatColor.GRAY + " was saved and registered!");
    endSetup(player, true);
  }

  /**
   * Deletes an arena from the config.
   *
   * @param player player that deletes it
   * @param id     arena identifier
   */
  public void deleteArena(Player player, String id) {
    FileConfiguration config = arenasConfig();
    config.set("instances." + id, null);
    saveConfig(config);
    endSetup(player, true);
    plugin.getArenaRegistry().registerArenas();
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Arena " + ChatColor.YELLOW + id + ChatColor.GRAY + " was deleted.");
  }

  /**
   * Creates the arena section in arenas.yml if it does not exist yet.
   *
   * @param id arena identifier
   */
  public void createArenaConfig(String id) {
    FileConfiguration config = arenasConfig();
    if(config.contains("instances." + id)) {
      return;
    }
    config.set(path(id, "isdone"), false);
    config.set(path(id, "minimumplayers"), 4);
    config.set(path(id, "maximumplayers"), 16);
    config.set(path(id, "mapname"), id);
    config.set(path(id, "world"), id);
    config.set(path(id, "use-map"), id);
    config.set(path(id, "group"), "default");
    config.set(path(id, "gamemode"), "classic");
    config.set(path(id, "playerpermurderer"), 5);
    config.set(path(id, "playerperdetective"), 7);
    config.set(path(id, "spawngoldtime"), 5);
    config.set(path(id, "goldvisuals"), false);
    config.set(path(id, "hidechances"), false);
    config.set(path(id, "playerspawnpoints"), new ArrayList<String>());
    config.set(path(id, "goldspawnpoints"), new ArrayList<String>());
    config.set(path(id, "mystery-cauldrons"), new ArrayList<String>());
    config.set(path(id, "confessionals"), new ArrayList<String>());
    config.set(path(id, "signs"), new ArrayList<String>());
    saveConfig(config);
  }

  /**
   * Loads the arena world or creates an empty void world for the setup.
   *
   * @param id arena identifier
   * @return world or null
   */
  private World prepareWorld(String id) {
    FileConfiguration config = arenasConfig();
    String worldName = config.getString(path(id, "world"));
    if(worldName == null || worldName.isEmpty()) {
      worldName = readWorldFromLocation(config.getString(path(id, "lobbylocation")));
    }
    if(worldName == null || worldName.isEmpty()) {
      worldName = readWorldFromLocation(config.getString(path(id, "startlocation")));
    }
    if(worldName == null || worldName.isEmpty()) {
      worldName = id;
    }
    config.set(path(id, "world"), worldName);
    config.set(path(id, "use-map"), config.getString(path(id, "use-map"), worldName));
    saveConfig(config);

    String mapName = config.getString(path(id, "use-map"), worldName);
    World world = plugin.getArenaWorldManager().loadArenaWorld(id, worldName, mapName);
    if(world == null) {
      world = plugin.getArenaWorldManager().createVoidWorld(worldName);
      if(world != null) {
        plugin.getArenaWorldManager().loadArenaWorld(id, worldName, worldName);
        world = plugin.getArenaWorldManager().getArenaWorld(id);
      }
    }
    return world;
  }

  private String readWorldFromLocation(String serialized) {
    if(serialized == null || serialized.isEmpty() || !serialized.contains(",")) {
      return null;
    }
    String worldName = serialized.split(",")[0];
    return worldName.isEmpty() ? null : worldName;
  }

  private void giveSetupItem(Player player) {
    ItemStack item = item(Material.BLAZE_ROD, (short) 0, "&a&lArena Setup", null,
        "&7Right click to open the setup menu.");
    player.getInventory().setItem(0, item);
  }

  private void setLocation(Player player, String id, String key) {
    FileConfiguration config = arenasConfig();
    config.set(path(id, key), serializeLocation(player.getLocation()));
    saveConfig(config);
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Set " + ChatColor.YELLOW + key + ChatColor.GRAY + " to your location.");
  }

  private void addToList(Player player, String id, String key, Location location) {
    FileConfiguration config = arenasConfig();
    List<String> locations = config.getStringList(path(id, key));
    String serialized = serializeLocation(location);
    if(locations.contains(serialized)) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "That location is already in the list.");
      return;
    }
    locations.add(serialized);
    config.set(path(id, key), locations);
    saveConfig(config);
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Added location to " + ChatColor.YELLOW + key
        + ChatColor.GRAY + " (" + locations.size() + " total).");
  }

  private void clearList(Player player, String id, String key) {
    FileConfiguration config = arenasConfig();
    config.set(path(id, key), new ArrayList<String>());
    saveConfig(config);
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Cleared " + ChatColor.YELLOW + key + ChatColor.GRAY + ".");
  }

  private void addTargetedBlock(Player player, String id, String key, Material expected) {
    Block block = player.getTargetBlock((Set<Material>) null, 6);
    if(block == null || block.getType() != expected) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Look at a " + ChatColor.YELLOW
          + expected.name().toLowerCase(java.util.Locale.ENGLISH).replace('_', ' ') + ChatColor.GRAY + " and click again.");
      return;
    }
    addToList(player, id, key, block.getLocation());
  }

  private void setInt(Player player, String id, String key, int value) {
    FileConfiguration config = arenasConfig();
    config.set(path(id, key), value);
    saveConfig(config);
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Set " + ChatColor.YELLOW + key
        + ChatColor.GRAY + " to " + ChatColor.YELLOW + value + ChatColor.GRAY + ".");
    openGUI(player);
  }

  private void askForNumber(Player player, String name, int minimum, int maximum, Consumer<Integer> consumer) {
    askForText(player, name + " (&7" + minimum + "-" + maximum + "&f)", value -> {
      try {
        int number = Integer.parseInt(value);
        if(number < minimum || number > maximum) {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Value must be between " + minimum + " and " + maximum + ". Aborted.");
          openGUI(player);
          return;
        }
        consumer.accept(number);
      } catch(NumberFormatException exception) {
        player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "That is not a number. Aborted.");
        openGUI(player);
      }
    });
  }

  private void askForText(Player player, String name, Consumer<String> consumer) {
    player.closeInventory();
    player.sendMessage(ChatColor.GREEN + "[MM] " + ChatColor.GRAY + "Type the new value for " + ChatColor.YELLOW + name
        + ChatColor.GRAY + " in chat or type " + ChatColor.RED + "cancel" + ChatColor.GRAY + ".");
    chatPrompts.put(player.getUniqueId(), value -> {
      if(value.equalsIgnoreCase("cancel")) {
        player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Cancelled.");
        openGUI(player);
        return;
      }
      consumer.accept(value);
    });
  }

  private FileConfiguration arenasConfig() {
    return ConfigUtils.getConfig(plugin, "arenas");
  }

  private void saveConfig(FileConfiguration config) {
    ConfigUtils.saveConfig(plugin, config, "arenas");
  }

  private String path(String id, String key) {
    return "instances." + id + "." + key;
  }

  private ItemStack item(Material material, String name, String lore, String... extraLore) {
    return item(material, (short) 0, name, lore, extraLore);
  }

  private ItemStack item(Material material, short data, String name, String lore, String... extraLore) {
    ItemStack item = new ItemStack(material, 1, data);
    ItemMeta meta = item.getItemMeta();
    if(meta != null) {
      meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
      List<String> lines = new ArrayList<>();
      if(lore != null && !lore.isEmpty()) {
        lines.add(ChatColor.GRAY + lore);
      }
      for(String line : extraLore) {
        lines.add(ChatColor.translateAlternateColorCodes('&', line));
      }
      if(!lines.isEmpty()) {
        meta.setLore(lines);
      }
      item.setItemMeta(meta);
    }
    return item;
  }

  private String toggle(boolean value) {
    return value ? "&aEnabled" : "&cDisabled";
  }

  private String serializeLocation(Location location) {
    return location.getWorld().getName() + "," + round(location.getX()) + "," + round(location.getY()) + ","
        + round(location.getZ()) + "," + round(location.getYaw()) + "," + round(location.getPitch());
  }

  private double round(double value) {
    return Math.round(value * 100.0D) / 100.0D;
  }

  private Location readLocation(String id, String key) {
    return plugin.getArenaWorldManager().parseLocation(id, arenasConfig().getString(path(id, key)));
  }

  /**
   * Setup state of one player.
   */
  public static class SetupSession {

    private final UUID playerId;
    private final String arenaId;
    private Location previousLocation;
    private GameMode previousGameMode = GameMode.SURVIVAL;
    private boolean previousAllowFlight;
    private boolean previousFlying;
    private ItemStack previousItem;

    public SetupSession(UUID playerId, String arenaId) {
      this.playerId = playerId;
      this.arenaId = arenaId;
    }

    public UUID getPlayerId() {
      return playerId;
    }

    public String getArenaId() {
      return arenaId;
    }

    public Location getPreviousLocation() {
      return previousLocation;
    }

    public void setPreviousLocation(Location previousLocation) {
      this.previousLocation = previousLocation;
    }

    public GameMode getPreviousGameMode() {
      return previousGameMode;
    }

    public void setPreviousGameMode(GameMode previousGameMode) {
      this.previousGameMode = previousGameMode == null ? GameMode.SURVIVAL : previousGameMode;
    }

    public boolean getPreviousAllowFlight() {
      return previousAllowFlight;
    }

    public void setPreviousAllowFlight(boolean previousAllowFlight) {
      this.previousAllowFlight = previousAllowFlight;
    }

    public boolean getPreviousFlying() {
      return previousFlying;
    }

    public void setPreviousFlying(boolean previousFlying) {
      this.previousFlying = previousFlying;
    }

    public ItemStack getPreviousItem() {
      return previousItem;
    }

    public void setPreviousItem(ItemStack previousItem) {
      this.previousItem = previousItem;
    }
  }

  /**
   * Inventory holder of the setup GUI.
   */
  public static class SetupHolder implements InventoryHolder {

    private final String arenaId;
    private Inventory inventory;

    public SetupHolder(String arenaId) {
      this.arenaId = arenaId;
    }

    public String getArenaId() {
      return arenaId;
    }

    public Inventory getInventory() {
      return inventory;
    }

    public void setInventory(Inventory inventory) {
      this.inventory = inventory;
    }
  }
}

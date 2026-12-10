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

package plugily.projects.murdermystery.arena.selector;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.classic.utils.configuration.ConfigUtils;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XMaterial;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.Arena;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Arena/map selector. This is the BedWars1058 arena GUI ported to MurderMystery:
 * arenas are placed into fixed configurable slots, show their state, map and
 * player amount and can be joined or spectated with a click.
 * <p>
 * Arenas are grouped with the {@code group} option in arenas.yml, so one selector
 * can display different map pools, e.g. {@code /mm arenas solo}.
 *
 * @author Plugily Projects
 */
public class ArenaSelectorGUI implements Listener {

  private final Main plugin;
  private final Map<UUID, Long> openCooldown = new HashMap<>();
  private FileConfiguration config;

  public ArenaSelectorGUI(Main plugin) {
    this.plugin = plugin;
    this.config = ConfigUtils.getConfig(plugin, "arena_selector");
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
    plugin.getServer().getScheduler().runTaskTimer(plugin, this::refreshOpenInventories, 40L, 20L);
  }

  /**
   * Reloads the selector configuration.
   */
  public void reload() {
    this.config = ConfigUtils.getConfig(plugin, "arena_selector");
  }

  public boolean isEnabled() {
    return config.getBoolean("Arena-Selector.Enabled", true);
  }

  /**
   * Opens the arena selector.
   *
   * @param player player to open it for
   * @param group  arena group, {@code default} shows all arenas
   */
  public void open(Player player, String group) {
    if(!isEnabled()) {
      player.sendMessage(ChatColor.RED + "The arena selector is disabled.");
      return;
    }
    if(plugin.getArenaRegistry().getArena(player) != null) {
      player.sendMessage(ChatColor.RED + "You are already in a game!");
      return;
    }
    if(plugin.getArenaSetupManager().isInSetup(player)) {
      player.sendMessage(ChatColor.RED + "You cannot open the arena selector while editing an arena.");
      return;
    }
    String selectedGroup = group == null || group.trim().isEmpty() ? "default" : group.toLowerCase(Locale.ENGLISH);
    int size = normalizeSize(config.getInt("Arena-Selector.Inventory-Size", 54));
    String title = colorize(config.getString("Arena-Selector.Title", "&8Arena Selector &7(%group%)")
        .replace("%group%", selectedGroup));

    ArenaSelectorHolder holder = new ArenaSelectorHolder(selectedGroup);
    Inventory inventory = Bukkit.createInventory(holder, size, title);
    holder.setInventory(inventory);
    fill(holder);
    player.openInventory(inventory);
  }

  /**
   * Re-draws all currently opened selectors.
   */
  public void refreshOpenInventories() {
    if(!isEnabled()) {
      return;
    }
    for(Player player : Bukkit.getOnlinePlayers()) {
      Inventory topInventory = player.getOpenInventory().getTopInventory();
      if(topInventory == null || !(topInventory.getHolder() instanceof ArenaSelectorHolder)) {
        continue;
      }
      ArenaSelectorHolder holder = (ArenaSelectorHolder) topInventory.getHolder();
      if(holder.getInventory() != null && holder.getInventory().equals(topInventory)) {
        fill(holder);
      }
    }
  }

  private void fill(ArenaSelectorHolder holder) {
    Inventory inventory = holder.getInventory();
    if(inventory == null) {
      return;
    }
    inventory.clear();
    holder.getArenaSlots().clear();

    ItemStack filler = createFiller();
    if(filler != null) {
      for(int slot = 0; slot < inventory.getSize(); slot++) {
        inventory.setItem(slot, filler);
      }
    }

    List<Arena> arenas = plugin.getArenaRegistry().getSortedArenas(holder.getGroup());
    List<Integer> slots = getUsedSlots(inventory.getSize());
    boolean showPlaying = config.getBoolean("Arena-Selector.Show-Playing", true);

    int index = 0;
    for(Arena arena : arenas) {
      if(index >= slots.size()) {
        break;
      }
      if(!arena.isReady()) {
        continue;
      }
      IArenaState state = arena.getArenaState();
      if(!showPlaying && (state == IArenaState.IN_GAME || state == IArenaState.ENDING)) {
        continue;
      }
      int slot = slots.get(index);
      inventory.setItem(slot, createArenaItem(arena));
      holder.getArenaSlots().put(slot, arena.getId());
      index++;
    }
  }

  private ItemStack createArenaItem(Arena arena) {
    String stateName = arena.getArenaState().name();
    String path = "Arena-Selector.States." + stateName + ".";
    if(!config.contains(path + "Material")) {
      path = "Arena-Selector.States.WAITING_FOR_PLAYERS.";
    }

    Material material = matchMaterial(config.getString(path + "Material", "WOOL"), Material.WOOL);
    ItemStack item = new ItemStack(material, 1, (short) config.getInt(path + "Data", 0));
    ItemMeta meta = item.getItemMeta();
    if(meta != null) {
      meta.setDisplayName(applyPlaceholders(arena, config.getString(path + "Name", "&e%arena%")));
      List<String> lore = new ArrayList<>();
      for(String line : config.getStringList(path + "Lore")) {
        lore.add(applyPlaceholders(arena, line));
      }
      lore.add(colorize("&7Mode: &f" + arena.getGameMode().getDisplayName()));
      if(!lore.isEmpty()) {
        meta.setLore(lore);
      }
      item.setItemMeta(meta);
    }
    return item;
  }

  private String applyPlaceholders(Arena arena, String text) {
    if(text == null) {
      return "";
    }
    String status = config.getString("Arena-Selector.Status." + arena.getArenaState().name(), arena.getArenaState().name());
    return colorize(text
        .replace("%arena%", arena.getId())
        .replace("%map%", arena.getMapName())
        .replace("%group%", arena.getGroup())
        .replace("%gamemode%", arena.getGameMode().getDisplayName())
        .replace("%players%", String.valueOf(arena.getPlayers().size()))
        .replace("%maxplayers%", String.valueOf(arena.getMaximumPlayers()))
        .replace("%status%", status));
  }

  private ItemStack createFiller() {
    if(!config.getBoolean("Arena-Selector.Filler.Enabled", true)) {
      return null;
    }
    Material material = matchMaterial(config.getString("Arena-Selector.Filler.Material", "STAINED_GLASS_PANE"), Material.STAINED_GLASS_PANE);
    ItemStack item = new ItemStack(material, 1, (short) config.getInt("Arena-Selector.Filler.Data", 15));
    ItemMeta meta = item.getItemMeta();
    if(meta != null) {
      meta.setDisplayName(colorize(config.getString("Arena-Selector.Filler.Name", "&r")));
      item.setItemMeta(meta);
    }
    return item;
  }

  @EventHandler
  public void onInventoryClick(InventoryClickEvent event) {
    if(!(event.getWhoClicked() instanceof Player)) {
      return;
    }
    Inventory topInventory = event.getView().getTopInventory();
    if(topInventory == null || !(topInventory.getHolder() instanceof ArenaSelectorHolder)) {
      return;
    }
    event.setCancelled(true);

    ArenaSelectorHolder holder = (ArenaSelectorHolder) topInventory.getHolder();
    String arenaId = holder.getArenaSlots().get(event.getRawSlot());
    if(arenaId == null) {
      return;
    }
    Player player = (Player) event.getWhoClicked();
    long now = System.currentTimeMillis();
    Long cooldown = openCooldown.get(player.getUniqueId());
    if(cooldown != null && cooldown > now) {
      return;
    }
    openCooldown.put(player.getUniqueId(), now + 2000L);

    Arena arena = plugin.getArenaRegistry().getArena(arenaId);
    if(arena == null || !arena.isReady()) {
      player.sendMessage(ChatColor.RED + "That arena is not ready yet.");
      return;
    }
    if(!config.getBoolean("Arena-Selector.Show-Playing", true)
        && (arena.getArenaState() == IArenaState.IN_GAME || arena.getArenaState() == IArenaState.ENDING)) {
      player.sendMessage(ChatColor.RED + "That arena is already playing.");
      return;
    }

    player.closeInventory();
    plugin.getArenaManager().joinAttempt(player, arena);
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    openCooldown.remove(event.getPlayer().getUniqueId());
  }

  private List<Integer> getUsedSlots(int inventorySize) {
    List<Integer> slots = new ArrayList<>();
    String raw = config.getString("Arena-Selector.Use-Slots", "10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34");
    for(String part : raw.split(",")) {
      try {
        int slot = Integer.parseInt(part.trim());
        if(slot >= 0 && slot < inventorySize && !slots.contains(slot)) {
          slots.add(slot);
        }
      } catch(NumberFormatException ignored) {
        // ignore broken slot entries
      }
    }
    return slots;
  }

  private int normalizeSize(int size) {
    int normalized = Math.max(9, Math.min(54, size));
    int rest = normalized % 9;
    if(rest != 0) {
      normalized += 9 - rest;
    }
    return Math.min(54, normalized);
  }

  private Material matchMaterial(String name, Material fallback) {
    if(name == null || name.isEmpty()) {
      return fallback;
    }
    try {
      XMaterial material = XMaterial.matchXMaterial(name.toUpperCase(Locale.ENGLISH)).orElse(null);
      if(material == null) {
        material = XMaterial.matchXMaterial(fallback.name()).orElse(XMaterial.STONE);
      }
      return material.parseMaterial();
    } catch(Exception ignored) {
      return fallback;
    }
  }

  private String colorize(String text) {
    return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
  }

  /**
   * Inventory holder of the selector. Stores the opened group and the arena of
   * every used slot so clicks can be resolved without reading the item stack.
   */
  public static class ArenaSelectorHolder implements InventoryHolder {

    private final String group;
    private final Map<Integer, String> arenaSlots = new HashMap<>();
    private Inventory inventory;

    public ArenaSelectorHolder(String group) {
      this.group = group;
    }

    public String getGroup() {
      return group;
    }

    public Map<Integer, String> getArenaSlots() {
      return arenaSlots;
    }

    public Inventory getInventory() {
      return inventory;
    }

    public void setInventory(Inventory inventory) {
      this.inventory = inventory;
    }
  }
}


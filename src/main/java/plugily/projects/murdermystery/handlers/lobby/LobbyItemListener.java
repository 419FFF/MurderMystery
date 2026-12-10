package plugily.projects.murdermystery.handlers.lobby;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import plugily.projects.minigamesbox.classic.utils.version.VersionUtils;
import plugily.projects.murdermystery.Main;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hotbar items of the shared lobby: a nether star in the first slot that opens the arena
 * selector ({@code /mm gui}) and a bed in the last slot that sends the player to the hub
 * ({@code /hub}). Both run as the player, so permissions and other plugins behave as if
 * the player typed the command. The items cannot be moved, dropped or lost on death.
 */
public class LobbyItemListener implements Listener {

  private static final String STAR_MARKER = ChatColor.BLACK + "mm-lobby-star";
  private static final String BED_MARKER = ChatColor.BLACK + "mm-lobby-bed";
  private static final int STAR_SLOT = 0;
  private static final int BED_SLOT = 8;
  private static final long CLICK_COOLDOWN_MS = 500L;

  private final Main plugin;
  private final Map<UUID, Long> lastUse = new HashMap<>();

  public LobbyItemListener(Main plugin) {
    this.plugin = plugin;
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
  }

  /**
   * @param player player to check
   * @return true when the player is in the lobby world and not in an arena
   */
  private boolean inLobby(Player player) {
    LobbyManager lobby = plugin.getLobbyManager();
    return lobby != null && lobby.isInLobbyWorld(player) && plugin.getArenaRegistry().getArena(player) == null;
  }

  /**
   * Gives the lobby items. Anything that was in those two slots is moved to a free slot
   * (or dropped when the inventory is full).
   *
   * @param player player to give the items to
   */
  public void giveItems(Player player) {
    PlayerInventory inventory = player.getInventory();
    place(player, inventory, STAR_SLOT, createItem(Material.NETHER_STAR, ChatColor.GREEN + "" + ChatColor.BOLD + "Arena Selector " + ChatColor.GRAY + "(Right Click)",
        "Pick a game to join", STAR_MARKER), STAR_MARKER);
    place(player, inventory, BED_SLOT, createItem(Material.BED, ChatColor.RED + "" + ChatColor.BOLD + "Back to Hub " + ChatColor.GRAY + "(Right Click)",
        "Return to the hub", BED_MARKER), BED_MARKER);
    player.updateInventory();
  }

  private void place(Player player, PlayerInventory inventory, int slot, ItemStack item, String marker) {
    // remove stray copies so there is exactly one of each item
    for(int i = 0; i < inventory.getSize(); i++) {
      if(i != slot && hasMarker(inventory.getItem(i), marker)) {
        inventory.setItem(i, null);
      }
    }
    ItemStack existing = inventory.getItem(slot);
    inventory.setItem(slot, item);
    if(existing != null && existing.getType() != Material.AIR && !hasMarker(existing, marker)) {
      for(ItemStack leftover : inventory.addItem(existing).values()) {
        player.getWorld().dropItemNaturally(player.getLocation(), leftover);
      }
    }
  }

  private ItemStack createItem(Material material, String name, String lore, String marker) {
    ItemStack item = new ItemStack(material, 1);
    ItemMeta meta = item.getItemMeta();
    if(meta != null) {
      meta.setDisplayName(name);
      List<String> lines = new ArrayList<>();
      lines.add(ChatColor.GRAY + lore);
      lines.add(marker);
      meta.setLore(lines);
      item.setItemMeta(meta);
    }
    return item;
  }

  private boolean hasMarker(ItemStack item, String marker) {
    return item != null && item.hasItemMeta() && item.getItemMeta().hasLore() && item.getItemMeta().getLore().contains(marker);
  }

  private boolean isLobbyItem(ItemStack item) {
    return hasMarker(item, STAR_MARKER) || hasMarker(item, BED_MARKER);
  }

  /**
   * Gives the items a moment after something moved or reset the player's inventory.
   */
  private void giveLater(Player player) {
    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
      if(player.isOnline() && inLobby(player)) {
        giveItems(player);
      }
    }, 5L);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent event) {
    giveLater(event.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onWorldChange(PlayerChangedWorldEvent event) {
    // covers leaving an arena: the saved inventory is restored after the teleport
    giveLater(event.getPlayer());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onRespawn(PlayerRespawnEvent event) {
    giveLater(event.getPlayer());
  }

  @EventHandler(priority = EventPriority.HIGH)
  public void onInteract(PlayerInteractEvent event) {
    Action action = event.getAction();
    if(action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
      return;
    }
    Player player = event.getPlayer();
    ItemStack item = VersionUtils.getItemInHand(player);
    boolean star = hasMarker(item, STAR_MARKER);
    boolean bed = hasMarker(item, BED_MARKER);
    if(!star && !bed) {
      return;
    }
    event.setCancelled(true);
    if(plugin.getArenaRegistry().getArena(player) != null) {
      return;
    }
    long now = System.currentTimeMillis();
    Long last = lastUse.get(player.getUniqueId());
    if(last != null && now - last < CLICK_COOLDOWN_MS) {
      return;
    }
    lastUse.put(player.getUniqueId(), now);
    player.performCommand(star ? plugin.getPluginNamePrefix() + " gui" : "hub");
  }

  @EventHandler(priority = EventPriority.HIGH)
  public void onClick(InventoryClickEvent event) {
    if(!(event.getWhoClicked() instanceof Player) || !inLobby((Player) event.getWhoClicked())) {
      return;
    }
    Player player = (Player) event.getWhoClicked();
    boolean swap = event.getHotbarButton() >= 0 && isLobbyItem(player.getInventory().getItem(event.getHotbarButton()));
    if(isLobbyItem(event.getCurrentItem()) || isLobbyItem(event.getCursor()) || swap) {
      event.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.HIGH)
  public void onDrag(InventoryDragEvent event) {
    if(event.getWhoClicked() instanceof Player && inLobby((Player) event.getWhoClicked()) && isLobbyItem(event.getOldCursor())) {
      event.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.HIGH)
  public void onDrop(PlayerDropItemEvent event) {
    if(isLobbyItem(event.getItemDrop().getItemStack())) {
      event.setCancelled(true);
    }
  }

  @EventHandler
  public void onDeath(PlayerDeathEvent event) {
    event.getDrops().removeIf(this::isLobbyItem);
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    lastUse.remove(event.getPlayer().getUniqueId());
  }
}

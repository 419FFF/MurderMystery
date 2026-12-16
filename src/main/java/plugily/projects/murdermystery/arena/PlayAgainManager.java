package plugily.projects.murdermystery.arena;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.utils.version.VersionUtils;
import plugily.projects.murdermystery.Main;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "Play again" for eliminated players.
 * <p>
 * A player who died gets an item. Using it (or {@code /mm playagain}) takes the player out
 * of the finished-for-them game and queues them for another game of the same game mode.
 * The queue is first come, first served and is checked every second: as soon as an arena
 * of that mode is waiting for players or counting down with a free slot, the player is
 * placed in the fullest such arena. Using the item or command again while queued cancels
 * the queue, joining any arena manually also removes the player from it.
 */
public class PlayAgainManager implements Listener {

  private static final String MARKER = ChatColor.BLACK + "mm-play-again";
  private static final int ITEM_SLOT = 2;
  private static final int MIN_COUNTDOWN_LEFT = 5;

  private final Main plugin;
  private final Map<UUID, ArenaGameMode> queued = new LinkedHashMap<>();

  public PlayAgainManager(Main plugin) {
    this.plugin = plugin;
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
    plugin.getServer().getScheduler().runTaskTimer(plugin, this::processQueue, 20L, 20L);
  }

  /**
   * Gives the play again item to an eliminated player.
   *
   * @param player player to give it to
   */
  public void giveItem(Player player) {
    ItemStack item = new ItemStack(Material.EMERALD, 1);
    ItemMeta meta = item.getItemMeta();
    if(meta != null) {
      meta.setDisplayName(ChatColor.GREEN + "" + ChatColor.BOLD + "Play Again " + ChatColor.GRAY + "(Right Click)");
      List<String> lore = new ArrayList<>();
      lore.add(ChatColor.GRAY + "Queue for another game of the same mode");
      lore.add(MARKER);
      meta.setLore(lore);
      item.setItemMeta(meta);
    }
    player.getInventory().setItem(ITEM_SLOT, item);
  }

  private boolean isItem(ItemStack item) {
    return item != null && item.hasItemMeta() && item.getItemMeta().hasLore() && item.getItemMeta().getLore().contains(MARKER);
  }

  /**
   * Handles the item or command. In a game it leaves the game and queues the player,
   * while queued it cancels the queue.
   *
   * @param player player that asked for another game
   */
  public void request(Player player) {
    Arena arena = plugin.getArenaRegistry().getArena(player);
    if(arena == null) {
      if(queued.remove(player.getUniqueId()) != null) {
        player.sendMessage(ChatColor.GOLD + "[MM] " + ChatColor.GRAY + "You left the play again queue.");
      } else {
        player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "You can only use play again after you were eliminated.");
      }
      return;
    }
    IUser user = plugin.getUserManager().getUser(player);
    boolean running = arena.getArenaState() == IArenaState.IN_GAME || arena.getArenaState() == IArenaState.ENDING;
    if(!running || !user.isSpectator()) {
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "You can only use play again after you were eliminated.");
      return;
    }
    ArenaGameMode mode = arena.getGameMode();
    plugin.getArenaManager().leaveAttempt(player, arena);
    queued.put(player.getUniqueId(), mode);
    player.sendMessage(ChatColor.GOLD + "[MM] " + ChatColor.GREEN + "You are queued for another " + ChatColor.WHITE
        + mode.getDisplayName() + ChatColor.GREEN + " game. " + ChatColor.GRAY
        + "You will be placed as soon as one is open. Use /" + plugin.getPluginNamePrefix() + " playagain to cancel.");
    if(tryPlace(player, mode)) {
      queued.remove(player.getUniqueId());
    }
  }

  private void processQueue() {
    if(queued.isEmpty()) {
      return;
    }
    for(Map.Entry<UUID, ArenaGameMode> entry : new ArrayList<>(queued.entrySet())) {
      Player player = Bukkit.getPlayer(entry.getKey());
      if(player == null || !player.isOnline() || plugin.getArenaRegistry().getArena(player) != null) {
        queued.remove(entry.getKey());
        continue;
      }
      if(tryPlace(player, entry.getValue())) {
        queued.remove(entry.getKey());
      }
    }
  }

  /**
   * Puts the player in the fullest open arena of the mode.
   *
   * @return true when the player is now in an arena
   */
  private boolean tryPlace(Player player, ArenaGameMode mode) {
    Arena best = null;
    for(Arena candidate : plugin.getArenaRegistry().getPluginArenas()) {
      if(!candidate.isReady() || candidate.getGameMode() != mode) {
        continue;
      }
      IArenaState state = candidate.getArenaState();
      boolean open = state == IArenaState.WAITING_FOR_PLAYERS
          || (state == IArenaState.STARTING && candidate.getTimer() > MIN_COUNTDOWN_LEFT);
      if(!open || candidate.getPlayers().size() >= candidate.getMaximumPlayers()) {
        continue;
      }
      if(!SlopParties.fits(player, candidate, candidate.getMaximumPlayers(), candidate.getMaximumPlayers(), candidate.getPlayers().size())) {
        continue;
      }
      if(best == null || candidate.getPlayers().size() > best.getPlayers().size()) {
        best = candidate;
      }
    }
    if(best == null) {
      return false;
    }
    plugin.getArenaManager().joinAttempt(player, best);
    if(plugin.getArenaRegistry().getArena(player) == null) {
      // the join was refused (permission, setup mode, ...), do not retry forever
      player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Could not place you in a game, the queue was cancelled.");
      return true;
    }
    return true;
  }

  @EventHandler(priority = EventPriority.HIGH)
  public void onInteract(PlayerInteractEvent event) {
    Action action = event.getAction();
    if(action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
      return;
    }
    if(!isItem(VersionUtils.getItemInHand(event.getPlayer()))) {
      return;
    }
    event.setCancelled(true);
    request(event.getPlayer());
  }

  @EventHandler
  public void onQuit(PlayerQuitEvent event) {
    queued.remove(event.getPlayer().getUniqueId());
  }
}

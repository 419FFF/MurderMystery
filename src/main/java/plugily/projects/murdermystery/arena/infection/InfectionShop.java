/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.ChatColor
 *  org.bukkit.Material
 *  org.bukkit.enchantments.Enchantment
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.Listener
 *  org.bukkit.event.block.Action
 *  org.bukkit.event.inventory.InventoryClickEvent
 *  org.bukkit.event.inventory.InventoryDragEvent
 *  org.bukkit.event.player.PlayerInteractEvent
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.InventoryHolder
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.plugin.Plugin
 */
package plugily.projects.murdermystery.arena.infection;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.Arena;
import plugily.projects.murdermystery.arena.infection.InfectionGame;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.handlers.language.MessageBuilder;
import plugily.projects.minigamesbox.classic.utils.misc.complement.ComplementAccessor;
import plugily.projects.minigamesbox.classic.utils.version.VersionUtils;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XSound;

public class InfectionShop
implements Listener {
    private static final String SWORD_WOOD = ChatColor.BLACK + "mm-shop-sword-wood";
    private static final String SWORD_STONE = ChatColor.BLACK + "mm-shop-sword-stone";
    private static final String SWORD_IRON = ChatColor.BLACK + "mm-shop-sword-iron";
    private static final String SWORD_DIAMOND = ChatColor.BLACK + "mm-shop-sword-diamond";
    private static final String BOW = ChatColor.BLACK + "mm-shop-bow";
    private static final String BOW_POWER = ChatColor.BLACK + "mm-shop-bow-power";
    private static final String ARROWS = ChatColor.BLACK + "mm-shop-arrows";
    private static final String ARMOR_LEATHER = ChatColor.BLACK + "mm-shop-armor-leather";
    private static final String ARMOR_IRON = ChatColor.BLACK + "mm-shop-armor-iron";
    private static final String ARMOR_DIAMOND = ChatColor.BLACK + "mm-shop-armor-diamond";
    private static final String APPLE = ChatColor.BLACK + "mm-shop-apple";
    private static final String GAPPLE = ChatColor.BLACK + "mm-shop-gapple";
    private static final String STEAK = ChatColor.BLACK + "mm-shop-steak";
    private final Main plugin;

    public InfectionShop(Main plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents((Listener)this, (Plugin)plugin);
    }

    @EventHandler
    public void onOpen(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!InfectionGame.isShopOpener(VersionUtils.getItemInHand(player))) {
            return;
        }
        Arena arena = this.plugin.getArenaRegistry().getArena(player);
        if (arena == null || !arena.isInfection() || arena.getArenaState() != IArenaState.IN_GAME) {
            return;
        }
        event.setCancelled(true);
        IUser user = this.plugin.getUserManager().getUser(player);
        if (user.isSpectator()) {
            return;
        }
        this.open(player);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player) || !(event.getInventory().getHolder() instanceof ShopHolder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) {
            return;
        }
        Player player = (Player)event.getWhoClicked();
        Arena arena = this.plugin.getArenaRegistry().getArena(player);
        if (arena == null || !arena.isInfection() || arena.getArenaState() != IArenaState.IN_GAME) {
            player.closeInventory();
            return;
        }
        IUser user = this.plugin.getUserManager().getUser(player);
        if (user.isSpectator()) {
            player.closeInventory();
            return;
        }
        this.buy(arena, player, user, clicked);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof ShopHolder) {
            event.setCancelled(true);
        }
    }

    private void open(Player player) {
        ShopHolder holder = new ShopHolder();
        Inventory inventory = Bukkit.createInventory((InventoryHolder)holder, (int)27, (String)(ChatColor.DARK_GRAY + "Item Shop"));
        holder.setInventory(inventory);
        inventory.setItem(0, this.shopItem(new ItemStack(Material.WOOD_SWORD), "&eWood Sword", SWORD_WOOD, this.price("Infection.Shop.Wood-Sword", 10), "Light melee"));
        inventory.setItem(1, this.shopItem(new ItemStack(Material.STONE_SWORD), "&eStone Sword", SWORD_STONE, this.price("Infection.Shop.Stone-Sword", 22), "Stronger melee"));
        inventory.setItem(2, this.shopItem(new ItemStack(Material.IRON_SWORD), "&eIron Sword", SWORD_IRON, this.price("Infection.Shop.Iron-Sword", 40), "Heavy melee"));
        inventory.setItem(3, this.shopItem(new ItemStack(Material.DIAMOND_SWORD), "&bDiamond Sword", SWORD_DIAMOND, this.price("Infection.Shop.Diamond-Sword", 80), "Best melee"));
        inventory.setItem(4, this.shopItem(new ItemStack(Material.BOW), "&eBow", BOW, this.price("Infection.Shop.Bow.Cost", 36), "Comes with 1 arrow"));
        ItemStack power = new ItemStack(Material.BOW);
        power.addUnsafeEnchantment(Enchantment.ARROW_DAMAGE, 1);
        inventory.setItem(5, this.shopItem(power, "&bPower Bow", BOW_POWER, this.price("Infection.Shop.Power-Bow", 64), "Harder hitting bow, 1 arrow"));
        inventory.setItem(6, this.shopItem(new ItemStack(Material.ARROW), "&eArrows", ARROWS, this.price("Infection.Shop.Arrows.Cost", 14), this.plugin.getConfig().getInt("Infection.Shop.Arrows.Amount", 2) + " arrows"));
        inventory.setItem(9, this.shopItem(new ItemStack(Material.LEATHER_CHESTPLATE), "&eLeather Armor", ARMOR_LEATHER, this.price("Infection.Shop.Leather-Armor", 24), "Full leather set"));
        inventory.setItem(10, this.shopItem(new ItemStack(Material.IRON_CHESTPLATE), "&eIron Armor", ARMOR_IRON, this.price("Infection.Shop.Iron-Armor", 56), "Full iron set"));
        inventory.setItem(11, this.shopItem(new ItemStack(Material.DIAMOND_CHESTPLATE), "&bDiamond Armor", ARMOR_DIAMOND, this.price("Infection.Shop.Diamond-Armor", 120), "Full diamond set"));
        inventory.setItem(13, this.shopItem(new ItemStack(Material.COOKED_BEEF, this.plugin.getConfig().getInt("Infection.Shop.Steak.Amount", 3)), "&eSteak", STEAK, this.price("Infection.Shop.Steak.Cost", 6), "Food"));
        inventory.setItem(14, this.shopItem(new ItemStack(Material.GOLDEN_APPLE), "&eGolden Apple", APPLE, this.price("Infection.Shop.Apple.Cost", 18), "Heals you"));
        inventory.setItem(15, this.shopItem(new ItemStack(Material.GOLDEN_APPLE, 1, (short) 1), "&bEnchanted Apple", GAPPLE, this.price("Infection.Shop.Enchanted-Apple", 48), "Heals much more"));
        player.openInventory(inventory);
    }

    private void buy(Arena arena, Player player, IUser user, ItemStack clicked) {
        if (this.hasMarker(clicked, SWORD_WOOD)) {
            this.buySword(arena, player, user, Material.WOOD_SWORD, 1, this.price("Infection.Shop.Wood-Sword", 10), "a wood sword");
        } else if (this.hasMarker(clicked, SWORD_STONE)) {
            this.buySword(arena, player, user, Material.STONE_SWORD, 2, this.price("Infection.Shop.Stone-Sword", 22), "a stone sword");
        } else if (this.hasMarker(clicked, SWORD_IRON)) {
            this.buySword(arena, player, user, Material.IRON_SWORD, 3, this.price("Infection.Shop.Iron-Sword", 40), "an iron sword");
        } else if (this.hasMarker(clicked, SWORD_DIAMOND)) {
            this.buySword(arena, player, user, Material.DIAMOND_SWORD, 4, this.price("Infection.Shop.Diamond-Sword", 80), "a diamond sword");
        } else if (this.hasMarker(clicked, BOW)) {
            this.buyBow(arena, player, user, false, this.price("Infection.Shop.Bow.Cost", 36), "a bow");
        } else if (this.hasMarker(clicked, BOW_POWER)) {
            this.buyBow(arena, player, user, true, this.price("Infection.Shop.Power-Bow", 64), "a power bow");
        } else if (this.hasMarker(clicked, ARROWS)) {
            int amount = this.plugin.getConfig().getInt("Infection.Shop.Arrows.Amount", 2);
            this.purchase(arena, player, user, this.price("Infection.Shop.Arrows.Cost", 14), "arrows", () -> this.giveArrows(player, amount));
        } else if (this.hasMarker(clicked, ARMOR_LEATHER)) {
            this.buyArmor(arena, player, user, 1, this.price("Infection.Shop.Leather-Armor", 24), "leather armor");
        } else if (this.hasMarker(clicked, ARMOR_IRON)) {
            this.buyArmor(arena, player, user, 2, this.price("Infection.Shop.Iron-Armor", 56), "iron armor");
        } else if (this.hasMarker(clicked, ARMOR_DIAMOND)) {
            this.buyArmor(arena, player, user, 3, this.price("Infection.Shop.Diamond-Armor", 120), "diamond armor");
        } else if (this.hasMarker(clicked, STEAK)) {
            int amount = this.plugin.getConfig().getInt("Infection.Shop.Steak.Amount", 3);
            this.purchase(arena, player, user, this.price("Infection.Shop.Steak.Cost", 6), "steak", () -> this.giveOrDrop(player, new ItemStack(Material.COOKED_BEEF, amount)));
        } else if (this.hasMarker(clicked, APPLE)) {
            this.purchase(arena, player, user, this.price("Infection.Shop.Apple.Cost", 18), "a golden apple", () -> this.giveOrDrop(player, new ItemStack(Material.GOLDEN_APPLE, 1)));
        } else if (this.hasMarker(clicked, GAPPLE)) {
            this.purchase(arena, player, user, this.price("Infection.Shop.Enchanted-Apple", 48), "an enchanted apple", () -> this.giveOrDrop(player, new ItemStack(Material.GOLDEN_APPLE, 1, (short) 1)));
        }
    }

    private void buySword(Arena arena, Player player, IUser user, Material material, int tier, int cost, String goods) {
        if (this.swordTier(player) >= tier) {
            player.sendMessage(ChatColor.RED + "You already have this.");
            return;
        }
        this.purchase(arena, player, user, cost, goods, () -> {
            this.stripSwords(player);
            player.getInventory().setItem(0, new ItemStack(material, 1));
        });
    }

    private void buyBow(Arena arena, Player player, IUser user, boolean power, int cost, String goods) {
        int tier;
        int n = tier = power ? 2 : 1;
        if (this.bowTier(player) >= tier) {
            player.sendMessage(ChatColor.RED + "You already have this.");
            return;
        }
        this.purchase(arena, player, user, cost, goods, () -> {
            this.stripBows(player);
            ItemStack bow = new ItemStack(Material.BOW, 1);
            if (power) {
                bow.addUnsafeEnchantment(Enchantment.ARROW_DAMAGE, 1);
            }
            player.getInventory().setItem(1, bow);
            this.giveArrows(player, 1);
        });
    }

    private void buyArmor(Arena arena, Player player, IUser user, int tier, int cost, String goods) {
        if (this.armorTier(player) >= tier) {
            player.sendMessage(ChatColor.RED + "You already have this.");
            return;
        }
        this.purchase(arena, player, user, cost, goods, () -> {
            if (tier == 1) {
                player.getInventory().setArmorContents(new ItemStack[]{new ItemStack(Material.LEATHER_BOOTS), new ItemStack(Material.LEATHER_LEGGINGS), new ItemStack(Material.LEATHER_CHESTPLATE), new ItemStack(Material.LEATHER_HELMET)});
            } else if (tier == 2) {
                player.getInventory().setArmorContents(new ItemStack[]{new ItemStack(Material.IRON_BOOTS), new ItemStack(Material.IRON_LEGGINGS), new ItemStack(Material.IRON_CHESTPLATE), new ItemStack(Material.IRON_HELMET)});
            } else {
                player.getInventory().setArmorContents(new ItemStack[]{new ItemStack(Material.DIAMOND_BOOTS), new ItemStack(Material.DIAMOND_LEGGINGS), new ItemStack(Material.DIAMOND_CHESTPLATE), new ItemStack(Material.DIAMOND_HELMET)});
            }
        });
    }

    private void giveArrows(Player player, int amount) {
        ItemStack existing = player.getInventory().getItem(2);
        if (existing == null || existing.getType() == Material.AIR) {
            player.getInventory().setItem(2, new ItemStack(Material.ARROW, amount));
            return;
        }
        if (existing.getType() == Material.ARROW) {
            existing.setAmount(Math.min(64, existing.getAmount() + amount));
            return;
        }
        this.giveOrDrop(player, new ItemStack(Material.ARROW, amount));
    }

    /**
     * Gold is already taken when an item is handed out, so anything that does not fit
     * in the inventory is dropped at the player's feet instead of being lost.
     */
    private void giveOrDrop(Player player, ItemStack item) {
        for (ItemStack left : player.getInventory().addItem(new ItemStack[]{item}).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
    }

    private void stripSwords(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; ++slot) {
            ItemStack item = contents[slot];
            if (item == null || this.swordTier(item.getType()) <= 0) continue;
            contents[slot] = null;
        }
        player.getInventory().setContents(contents);
    }

    private void stripBows(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; ++slot) {
            ItemStack item = contents[slot];
            if (item == null || item.getType() != Material.BOW) continue;
            contents[slot] = null;
        }
        player.getInventory().setContents(contents);
    }

    private int swordTier(Player player) {
        int best = 0;
        ItemStack[] contents = player.getInventory().getContents();
        if (contents == null) {
            return 0;
        }
        for (ItemStack item : contents) {
            int tier;
            if (item == null || (tier = this.swordTier(item.getType())) <= best) continue;
            best = tier;
        }
        return best;
    }

    private int swordTier(Material material) {
        if (material == Material.WOOD_SWORD || material == Material.GOLD_SWORD) {
            return 1;
        }
        if (material == Material.STONE_SWORD) {
            return 2;
        }
        if (material == Material.IRON_SWORD) {
            return 3;
        }
        if (material == Material.DIAMOND_SWORD) {
            return 4;
        }
        return 0;
    }

    private int bowTier(Player player) {
        int best = 0;
        ItemStack[] contents = player.getInventory().getContents();
        if (contents == null) {
            return 0;
        }
        for (ItemStack item : contents) {
            int tier;
            if (item == null || item.getType() != Material.BOW) continue;
            int n = tier = item.getEnchantmentLevel(Enchantment.ARROW_DAMAGE) > 0 ? 2 : 1;
            if (tier <= best) continue;
            best = tier;
        }
        return best;
    }

    private int armorTier(Player player) {
        ItemStack chest = player.getInventory().getChestplate();
        if (chest == null) {
            return 0;
        }
        Material type = chest.getType();
        if (type == Material.LEATHER_CHESTPLATE || type == Material.GOLD_CHESTPLATE || type == Material.CHAINMAIL_CHESTPLATE) {
            return 1;
        }
        if (type == Material.IRON_CHESTPLATE) {
            return 2;
        }
        if (type == Material.DIAMOND_CHESTPLATE) {
            return 3;
        }
        return 0;
    }

    private void purchase(Arena arena, Player player, IUser user, int cost, String goods, Runnable give) {
        if (!InfectionGame.takeGold(player, user, cost)) {
            new MessageBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_SPECIAL_BLOCKS_NOT_ENOUGH_GOLD").asKey().player(player).arena(arena).integer(cost).sendPlayer();
            return;
        }
        give.run();
        XSound.BLOCK_LAVA_POP.play(player.getLocation(), 1.0f, 1.4f);
        String bought = new MessageBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_SHOP_BOUGHT").asKey().player(player).arena(arena).value(goods).build();
        if (bought == null || bought.contains("NOT_FOUND") || bought.contains("ERR_MESSAGE_")) {
            player.sendMessage(ChatColor.GREEN + "You bought " + goods + ".");
            return;
        }
        player.sendMessage(bought);
    }

    private ItemStack shopItem(ItemStack item, String name, String marker, int cost, String detail) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            ComplementAccessor.getComplement().setDisplayName(meta, ChatColor.translateAlternateColorCodes((char)'&', (String)name));
            ArrayList<String> lore = new ArrayList<String>();
            lore.add(ChatColor.GRAY + detail);
            lore.add(ChatColor.GOLD + "Cost: " + ChatColor.YELLOW + cost + " gold");
            lore.add(marker);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private boolean hasMarker(ItemStack item, String marker) {
        if (item == null || !item.hasItemMeta() || !item.getItemMeta().hasLore()) {
            return false;
        }
        List lore = item.getItemMeta().getLore();
        return lore != null && lore.contains(marker);
    }

    private int price(String path, int fallback) {
        return Math.max(0, this.plugin.getConfig().getInt(path, fallback));
    }

    public static class ShopHolder
    implements InventoryHolder {
        private Inventory inventory;

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        public Inventory getInventory() {
            return this.inventory;
        }
    }
}

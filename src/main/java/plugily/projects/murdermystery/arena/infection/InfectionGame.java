/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.ChatColor
 *  org.bukkit.GameMode
 *  org.bukkit.Location
 *  org.bukkit.Material
 *  org.bukkit.entity.Player
 *  org.bukkit.event.entity.EntityDamageByEntityEvent
 *  org.bukkit.event.entity.EntityDamageEvent$DamageModifier
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.potion.PotionEffect
 *  org.bukkit.potion.PotionEffectType
 */
package plugily.projects.murdermystery.arena.infection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.Arena;
import plugily.projects.murdermystery.arena.ArenaUtils;
import plugily.projects.murdermystery.arena.role.Role;
import plugily.projects.murdermystery.arena.role.RoleHistory;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.handlers.language.MessageBuilder;
import plugily.projects.minigamesbox.classic.handlers.language.TitleBuilder;
import plugily.projects.minigamesbox.classic.utils.misc.complement.ComplementAccessor;
import plugily.projects.minigamesbox.classic.utils.version.xseries.XSound;
import plugily.projects.murdermystery.utils.ItemPosition;

public final class InfectionGame {
    public static final String STAR_MARKER = ChatColor.BLACK + "mm-infected-star";
    public static final String SHOP_MARKER = ChatColor.BLACK + "mm-item-shop";
    private static final Map<UUID, InfectedRespawn> RESPAWNS = new HashMap<UUID, InfectedRespawn>();

    private InfectionGame() {
    }

    public static void assignRoles(Arena arena, Set<Player> players) {
        List ranking = arena.getPlugin().getUserManager().getUsers(arena).stream().filter(user -> players.contains(user.getPlayer())).sorted(Comparator.comparingInt(user -> arena.getContributorValue(Role.MURDERER, (IUser)user))).collect(Collectors.toList());
        Collections.reverse(ranking);
        if (ranking.isEmpty()) {
            return;
        }
        // like the murderer, nobody starts as the infected twice in a row when someone else can
        IUser chosen = (IUser)ranking.get(0);
        for (Object candidate : ranking) {
            if (!RoleHistory.repeats(((IUser)candidate).getPlayer().getUniqueId(), Role.MURDERER)) {
                chosen = (IUser)candidate;
                break;
            }
        }
        Player infected = chosen.getPlayer();
        for (Player roundPlayer : players) {
            RoleHistory.record(roundPlayer.getUniqueId(), roundPlayer.equals(infected) ? Role.MURDERER : null);
        }
        arena.addInfected(infected);
        arena.resetContributorValue(Role.MURDERER, chosen);
        players.remove(infected);
        new TitleBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_ROLE_INFECTED").asKey().player(infected).arena(arena).sendPlayer();
        for (Player player : players) {
            new TitleBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_ROLE_SURVIVOR").asKey().player(player).arena(arena).sendPlayer();
        }
        arena.setInfectionTier(0);
        InfectionGame.clearRoundHurt(arena);
        Bukkit.getScheduler().runTaskLater((Plugin)arena.getPlugin(), () -> InfectionGame.clearRoundHurt(arena), 1L);
        Bukkit.getScheduler().runTaskLater((Plugin)arena.getPlugin(), () -> {
            if (arena.getArenaState() != IArenaState.IN_GAME) {
                return;
            }
            InfectionGame.applyPower(arena, true);
            for (Player player : arena.getPlayersLeft()) {
                if (arena.getInfected().contains(player)) {
                    InfectionGame.giveInfectedGear(arena, player);
                } else {
                    InfectionGame.giveSurvivorGear(arena, player);
                }
                InfectionGame.equipLeather(player);
            }
            InfectionGame.clearRoundHurt(arena);
        }, 20L);
        Bukkit.getScheduler().runTaskLater((Plugin)arena.getPlugin(), () -> InfectionGame.clearRoundHurt(arena), 40L);
    }

    public static void tick(Arena arena) {
        InfectionGame.ensureLoadout(arena);
        int interval = Math.max(5, arena.getPlugin().getConfig().getInt("Infection.Scale-Interval", 30));
        int tier = InfectionGame.gameSeconds(arena) / interval;
        if (tier <= arena.getInfectionTier()) {
            return;
        }
        arena.setInfectionTier(tier);
        InfectionGame.applyPower(arena, false);
    }

    public static void applyPower(Arena arena, boolean fullHeal) {
        double health = InfectionGame.maxHealth(arena);
        double defense = InfectionGame.defense(arena);
        float speed = InfectionGame.walkSpeed(arena);
        arena.setInfectionDefense(defense);
        double gain = arena.getPlugin().getConfig().getDouble("Infection.Health-Per-Interval", 4.0);
        for (Player player : new ArrayList<Player>(arena.getInfected())) {
            if (!player.isOnline() || player.isDead() || !arena.getPlayersLeft().contains(player)) continue;
            player.setMaxHealth(health);
            if (fullHeal) {
                player.setHealth(health);
            } else {
                player.setHealth(Math.min(health, player.getHealth() + Math.max(0.0, gain)));
            }
            player.setWalkSpeed(speed);
            InfectionGame.matchHealthBar(player);
        }
    }

    public static void adjustHit(Arena arena, EntityDamageByEntityEvent event, Player attacker, Player victim) {
        if (!InfectionGame.canFight(arena, attacker, victim)) {
            event.setCancelled(true);
            return;
        }
        IUser attackerUser = arena.getPlugin().getUserManager().getUser(attacker);
        IUser victimUser = arena.getPlugin().getUserManager().getUser(victim);
        if (attackerUser.isSpectator() || victimUser.isSpectator() || arena.isDeathPlayer(attacker) || arena.isDeathPlayer(victim)) {
            event.setCancelled(true);
            return;
        }
        boolean attackerInfected = arena.getInfected().contains(attacker);
        boolean victimInfected = arena.getInfected().contains(victim);
        if (attackerInfected && victimInfected) {
            event.setCancelled(true);
            return;
        }
        if (!attackerInfected && !victimInfected) {
            event.setDamage(0.0);
            InfectionGame.releaseHurtWindow(arena, victim);
            return;
        }
        if (attackerInfected) {
            InfectionGame.addBonus(arena, event);
            if (event.getFinalDamage() <= 0.0) {
                InfectionGame.floorHit(event);
            }
        }
    }

    public static boolean killedByInfected(Arena arena, Player victim, Player killer) {
        if (arena == null || killer == null || victim == null || arena.getArenaState() != IArenaState.IN_GAME) {
            return false;
        }
        IUser victimUser = arena.getPlugin().getUserManager().getUser(victim);
        IUser killerUser = arena.getPlugin().getUserManager().getUser(killer);
        if (victimUser.isSpectator() || arena.isDeathPlayer(victim) || Role.isRole(Role.INFECTED, victimUser, arena)) {
            return false;
        }
        return Role.isRole(Role.INFECTED, killerUser, arena);
    }

    public static void queueRespawn(Player victim, Player killer) {
        RESPAWNS.put(victim.getUniqueId(), new InfectedRespawn(InfectionGame.countGold(victim), killer == null ? null : killer.getUniqueId()));
    }

    /**
     * Drops a pending infection respawn, for example when the player leaves or the round ends
     * before the respawn finished. Otherwise the stale entry would convert the player on a later death.
     *
     * @param player player to clear
     */
    public static void clearQueuedRespawn(Player player) {
        if (player != null) {
            RESPAWNS.remove(player.getUniqueId());
        }
    }

    public static boolean hasQueuedRespawn(Player player) {
        return player != null && RESPAWNS.containsKey(player.getUniqueId());
    }

    public static Location randomSpawn(Arena arena, Player player) {
        List<Location> spawns = arena.getPlayerSpawnPoints();
        if (spawns == null || spawns.isEmpty()) {
            Location lobby = arena.getLobbyLocation();
            return lobby != null ? lobby.clone() : player.getLocation();
        }
        return spawns.get(arena.getPlugin().getRandom().nextInt(spawns.size())).clone();
    }

    public static void finishRespawn(Arena arena, Player player) {
        InfectedRespawn pending = RESPAWNS.remove(player.getUniqueId());
        if (pending == null || !player.isOnline()) {
            return;
        }
        Player attacker = pending.attacker == null ? null : Bukkit.getPlayer((UUID)pending.attacker);
        InfectionGame.convert(arena, player, attacker, pending.gold);
    }

    public static void convert(Arena arena, Player victim, Player attacker, int gold) {
        if (Role.isRole(Role.INFECTED, arena.getPlugin().getUserManager().getUser(victim), arena)) {
            return;
        }
        arena.addInfected(victim);
        victim.getInventory().clear();
        victim.getInventory().setArmorContents(new ItemStack[4]);
        for (PotionEffect effect : new ArrayList<PotionEffect>(victim.getActivePotionEffects())) {
            victim.removePotionEffect(effect.getType());
        }
        InfectionGame.giveInfectedGear(arena, victim);
        if (gold > 0) {
            ItemPosition.addItem(arena.getPlugin().getUserManager().getUser(victim), ItemPosition.GOLD_INGOTS, new ItemStack(Material.GOLD_INGOT, gold));
        }
        double health = InfectionGame.maxHealth(arena);
        victim.setMaxHealth(health);
        victim.setHealth(health);
        victim.setWalkSpeed(InfectionGame.walkSpeed(arena));
        InfectionGame.matchHealthBar(victim);
        XSound.ENTITY_ZOMBIE_INFECT.play(victim.getLocation(), 1.0f, 0.8f);
        new TitleBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_ROLE_INFECTED").asKey().player(victim).arena(arena).sendPlayer();
        new MessageBuilder("IN_GAME_MESSAGES_ARENA_PLAYING_INFECTED_CONVERT").asKey().player(victim).arena(arena).sendArena();
        if (attacker != null) {
            IUser attackerUser = arena.getPlugin().getUserManager().getUser(attacker);
            attackerUser.adjustStatistic("KILLS", 1);
            attackerUser.adjustStatistic("LOCAL_KILLS", 1);
            ArenaUtils.addScore(attackerUser, ArenaUtils.ScoreAction.KILL_PLAYER, 0);
        }
        InfectionGame.checkWin(arena);
    }

    public static void checkWin(Arena arena) {
        if (arena.getArenaState() != IArenaState.IN_GAME) {
            return;
        }
        if (arena.aliveSurvivors() > 0 && arena.aliveInfected() > 0) {
            return;
        }
        Bukkit.getScheduler().runTask((Plugin)arena.getPlugin(), () -> {
            if (arena.getArenaState() == IArenaState.IN_GAME && !arena.isRoundEnding()) {
                arena.getPlugin().getArenaManager().stopGame(false, arena);
            }
        });
    }

    public static boolean isInfectedStar(ItemStack item) {
        return InfectionGame.hasMarker(item, STAR_MARKER) && item.getType() == Material.NETHER_STAR;
    }

    public static boolean isShopOpener(ItemStack item) {
        return InfectionGame.hasMarker(item, SHOP_MARKER);
    }

    public static ItemStack createStar() {
        ItemStack star = new ItemStack(Material.NETHER_STAR, 1);
        ItemMeta meta = star.getItemMeta();
        if (meta != null) {
            ComplementAccessor.getComplement().setDisplayName(meta, ChatColor.DARK_RED + "" + ChatColor.BOLD + "Infected");
            ArrayList<String> lore = new ArrayList<String>();
            lore.add(ChatColor.GRAY + "Hit a survivor to infect them");
            lore.add(STAR_MARKER);
            meta.setLore(lore);
            star.setItemMeta(meta);
        }
        return star;
    }

    public static ItemStack createShopOpener() {
        ItemStack item = new ItemStack(Material.NETHER_STAR, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            ComplementAccessor.getComplement().setDisplayName(meta, ChatColor.GREEN + "" + ChatColor.BOLD + "Item Shop");
            ArrayList<String> lore = new ArrayList<String>();
            lore.add(ChatColor.GRAY + "Right-click to spend gold");
            lore.add(SHOP_MARKER);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static void resetBody(Player player) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return;
        }
        try {
            if (player.getHealth() > 20.0) {
                player.setHealth(20.0);
            }
            player.setMaxHealth(20.0);
            player.setHealthScale(20.0);
            player.setHealthScaled(false);
            player.setWalkSpeed(0.2f);
        }
        catch (IllegalArgumentException ignored) {
            player.setMaxHealth(20.0);
            player.setHealthScale(20.0);
            player.setHealthScaled(false);
        }
    }

    public static int countGold(Player player) {
        int total = 0;
        ItemStack[] contents = player.getInventory().getContents();
        if (contents == null) {
            return 0;
        }
        for (ItemStack item : contents) {
            if (item == null || item.getType() != Material.GOLD_INGOT) continue;
            total += item.getAmount();
        }
        return total;
    }

    public static boolean takeGold(Player player, IUser user, int cost) {
        if (cost <= 0) {
            return true;
        }
        if (InfectionGame.countGold(player) < cost) {
            return false;
        }
        int left = cost;
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length && left > 0; ++slot) {
            ItemStack item = contents[slot];
            if (item == null || item.getType() != Material.GOLD_INGOT) continue;
            int take = Math.min(left, item.getAmount());
            left -= take;
            if (item.getAmount() - take <= 0) {
                contents[slot] = null;
                continue;
            }
            item.setAmount(item.getAmount() - take);
        }
        player.getInventory().setContents(contents);
        if (user != null) {
            user.setStatistic("LOCAL_GOLD", Math.max(0, user.getStatistic("LOCAL_GOLD") - cost));
        }
        return true;
    }

    private static void ensureLoadout(Arena arena) {
        for (Player player : arena.getPlayersLeft()) {
            IUser user;
            if (player.isDead() || (user = arena.getPlugin().getUserManager().getUser(player)).isSpectator() || arena.isDeathPlayer(player) || InfectionGame.holds(player, SHOP_MARKER)) continue;
            if (Role.isRole(Role.INFECTED, user, arena)) {
                InfectionGame.giveInfectedGear(arena, player);
                continue;
            }
            InfectionGame.giveSurvivorGear(arena, player);
        }
    }

    private static void giveInfectedGear(Arena arena, Player player) {
        IUser user = arena.getPlugin().getUserManager().getUser(player);
        ItemPosition.setItem(user, ItemPosition.SHOP, InfectionGame.createShopOpener());
    }

    private static void giveSurvivorGear(Arena arena, Player player) {
        InfectionGame.resetBody(player);
        IUser user = arena.getPlugin().getUserManager().getUser(player);
        ItemPosition.setItem(user, ItemPosition.SHOP, InfectionGame.createShopOpener());
    }

    private static void equipLeather(Player player) {
        player.getInventory().setArmorContents(new ItemStack[]{new ItemStack(Material.LEATHER_BOOTS), new ItemStack(Material.LEATHER_LEGGINGS), new ItemStack(Material.LEATHER_CHESTPLATE), new ItemStack(Material.LEATHER_HELMET)});
    }

    private static boolean holds(Player player, String marker) {
        ItemStack[] contents = player.getInventory().getContents();
        if (contents == null) {
            return false;
        }
        for (ItemStack item : contents) {
            if (!InfectionGame.hasMarker(item, marker)) continue;
            return true;
        }
        return false;
    }

    private static boolean hasMarker(ItemStack item, String marker) {
        if (item == null || !item.hasItemMeta() || !item.getItemMeta().hasLore()) {
            return false;
        }
        List lore = item.getItemMeta().getLore();
        return lore != null && lore.contains(marker);
    }

    private static void clearRoundHurt(Arena arena) {
        if (arena.getArenaState() != IArenaState.IN_GAME) {
            return;
        }
        for (Player player : arena.getPlayersLeft()) {
            GameMode mode;
            if (!player.isOnline() || player.isDead()) continue;
            player.setFlying(false);
            player.setAllowFlight(false);
            player.setNoDamageTicks(0);
            player.setLastDamage(0.0);
            player.setMaximumNoDamageTicks(20);
            if (player.hasPotionEffect(PotionEffectType.DAMAGE_RESISTANCE)) {
                player.removePotionEffect(PotionEffectType.DAMAGE_RESISTANCE);
            }
            if ((mode = player.getGameMode()) == GameMode.ADVENTURE || mode == GameMode.SURVIVAL) continue;
            player.setGameMode(GameMode.ADVENTURE);
        }
    }

    private static void releaseHurtWindow(Arena arena, Player victim) {
        Bukkit.getScheduler().runTask((Plugin)arena.getPlugin(), () -> {
            if (!victim.isOnline() || victim.isDead()) {
                return;
            }
            victim.setNoDamageTicks(0);
            victim.setLastDamage(0.0);
        });
    }

    private static void floorHit(EntityDamageByEntityEvent event) {
        double base = Math.max(0.5, event.getDamage());
        event.setDamage(EntityDamageEvent.DamageModifier.BASE, base);
        for (EntityDamageEvent.DamageModifier modifier : EntityDamageEvent.DamageModifier.values()) {
            if (modifier == EntityDamageEvent.DamageModifier.BASE || !event.isApplicable(modifier)) continue;
            event.setDamage(modifier, 0.0);
        }
    }

    private static boolean canFight(Arena arena, Player attacker, Player victim) {
        if (arena.getArenaState() != IArenaState.IN_GAME || attacker.equals(victim)) {
            return false;
        }
        if (!attacker.isOnline() || !victim.isOnline() || attacker.isDead() || victim.isDead()) {
            return false;
        }
        return arena.getPlayersLeft().contains(attacker) && arena.getPlayersLeft().contains(victim);
    }

    private static void addBonus(Arena arena, EntityDamageByEntityEvent event) {
        double bonus = arena.getPlugin().getConfig().getDouble("Infection.Bonus-Damage", 0.5);
        if (bonus == 0.0) {
            return;
        }
        double before = event.getFinalDamage();
        event.setDamage(event.getDamage() + bonus);
        double gap = before + bonus - event.getFinalDamage();
        if (gap > 0.001 && event.isApplicable(EntityDamageEvent.DamageModifier.ARMOR)) {
            event.setDamage(EntityDamageEvent.DamageModifier.ARMOR, event.getDamage(EntityDamageEvent.DamageModifier.ARMOR) + gap);
        }
    }

    private static int gameSeconds(Arena arena) {
        return arena.getElapsedTime();
    }

    private static double shopScale(Arena arena) {
        double match = arena.getPlugin().getConfig().getDouble("Infection.Shop-Scale", 1.0);
        if (match <= 0.0) {
            return 1.0;
        }
        if (match > 1.0) {
            match = 1.0;
        }
        Main plugin = arena.getPlugin();
        double startHealth = plugin.getConfig().getDouble("Infection.Starting-Health", 40.0);
        double startDefense = plugin.getConfig().getDouble("Infection.Starting-Defense", 0.2);
        double base = InfectionGame.toughness(startHealth, startDefense);
        double now = InfectionGame.toughness(InfectionGame.maxHealth(arena), InfectionGame.defense(arena));
        double factor = now / base;
        return 1.0 + (factor - 1.0) * match;
    }

    private static double toughness(double health, double defense) {
        double resist = defense;
        if (resist < 0.0) {
            resist = 0.0;
        }
        if (resist > 0.95) {
            resist = 0.95;
        }
        double pool = health < 1.0 ? 1.0 : health;
        return pool / (1.0 - resist);
    }

    private static void matchHealthBar(Player player) {
        player.setHealthScale(20.0);
        player.setHealthScaled(true);
    }

    private static double maxHealth(Arena arena) {
        Main plugin = arena.getPlugin();
        double start = plugin.getConfig().getDouble("Infection.Starting-Health", 40.0);
        double per = plugin.getConfig().getDouble("Infection.Health-Per-Interval", 4.0);
        double cap = plugin.getConfig().getDouble("Infection.Max-Health", 100.0);
        return Math.min(cap, start + (double)arena.getInfectionTier() * per);
    }

    private static double defense(Arena arena) {
        Main plugin = arena.getPlugin();
        double start = plugin.getConfig().getDouble("Infection.Starting-Defense", 0.2);
        double per = plugin.getConfig().getDouble("Infection.Defense-Per-Interval", 0.08);
        double cap = plugin.getConfig().getDouble("Infection.Max-Defense", 0.7);
        return Math.max(0.0, Math.min(cap, start + (double)arena.getInfectionTier() * per));
    }

    private static float walkSpeed(Arena arena) {
        double multiplier = arena.getPlugin().getConfig().getDouble("Infection.Speed", 1.35);
        float speed = (float)(0.2 * multiplier);
        if (speed < 0.05f) {
            return 0.05f;
        }
        return Math.min(speed, 1.0f);
    }

    private static final class InfectedRespawn {
        private final int gold;
        private final UUID attacker;

        private InfectedRespawn(int gold, UUID attacker) {
            this.gold = gold;
            this.attacker = attacker;
        }
    }
}

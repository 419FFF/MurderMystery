package plugily.projects.murdermystery.arena;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Network parties and private games from slopCore. slopCore decides everything; this only calls its
 * NetworkAPI, by reflection so this plugin still builds and runs without it. When slopCore is missing,
 * every method answers as if nobody is in a party.
 */
public final class SlopParties {
    private SlopParties() {
    }

    /**
     * Call where a player is added to a game. True means it has been dealt with (the whole party was
     * added, or the player was told why not), so the caller should stop.
     */
    public static boolean handleJoin(Player player, Object game, int teamSize, int maxPlayers,
                                     IntSupplier playersInside, Predicate<Player> inAnyGame, Predicate<Player> join) {
        Object result = call("handlePartyJoin",
                new Class<?>[]{Player.class, Object.class, int.class, int.class, IntSupplier.class, Predicate.class, Predicate.class},
                player, game, teamSize, maxPlayers, playersInside, inAnyGame, join);
        return Boolean.TRUE.equals(result);
    }

    /** The players to put in a game, leader first, or null if the player has been told they can't. */
    @SuppressWarnings("unchecked")
    public static List<Player> check(Player player, int teamSize, int maxPlayers, int playersInside, Predicate<Player> inAnyGame) {
        if (api() == null) {
            return Collections.singletonList(player);
        }
        return (List<Player>) call("checkPartyJoin",
                new Class<?>[]{Player.class, int.class, int.class, int.class, Predicate.class},
                player, teamSize, maxPlayers, playersInside, inAnyGame);
    }

    /** Whether the player and their party would be let into this game. Silent, for matchmaking. */
    public static boolean fits(Player player, Object game, int teamSize, int maxPlayers, int playersInside) {
        Object result = call("partyFits", new Class<?>[]{Player.class, Object.class, int.class, int.class, int.class},
                player, game, teamSize, maxPlayers, playersInside);
        return !Boolean.FALSE.equals(result);
    }

    public static boolean isPrivateParty(Player player) {
        return Boolean.TRUE.equals(call("isPrivateParty", new Class<?>[]{Player.class}, player));
    }

    public static void reserve(Object game, Collection<Player> party, IntSupplier playersInside) {
        call("reservePrivateGame", new Class<?>[]{Object.class, Collection.class, IntSupplier.class}, game, party, playersInside);
    }

    public static boolean isPrivateGame(Object game) {
        return Boolean.TRUE.equals(call("isPrivateGame", new Class<?>[]{Object.class}, game));
    }

    /** The player count needed to start: the configured one, or fewer for a small private game. */
    public static int minPlayers(Object game, int configured) {
        Object result = call("minPlayersToStart", new Class<?>[]{Object.class, int.class}, game, configured);
        return result instanceof Integer ? (Integer) result : configured;
    }

    /** Groups of party members that should each get a team to themselves. */
    @SuppressWarnings("unchecked")
    public static List<List<UUID>> teams(Object game, Collection<UUID> players, int teamSize, int teams) {
        Object result = call("partyTeams", new Class<?>[]{Object.class, Collection.class, int.class, int.class},
                game, players, teamSize, teams);
        return result == null ? Collections.<List<UUID>>emptyList() : (List<List<UUID>>) result;
    }

    @SuppressWarnings("unchecked")
    public static List<UUID> members(Player player) {
        Object result = call("getPartyMembers", new Class<?>[]{Player.class}, player);
        return result == null ? Collections.<UUID>emptyList() : (List<UUID>) result;
    }

    public static UUID leader(Player player) {
        return (UUID) call("getPartyLeader", new Class<?>[]{Player.class}, player);
    }

    public static boolean available() {
        return api() != null;
    }

    private static Object api() {
        Plugin core = Bukkit.getServer() == null ? null : Bukkit.getPluginManager().getPlugin("slopCore");
        if (core == null || !core.isEnabled()) {
            return null;
        }
        try {
            Class<?> type = core.getClass().getClassLoader().loadClass("com.slop.core.api.NetworkAPI");
            return type.getMethod("get").invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    private static Object call(String name, Class<?>[] types, Object... args) {
        Object api = api();
        if (api == null) {
            return null;
        }
        try {
            Method method = api.getClass().getMethod(name, types);
            return method.invoke(api, args);
        } catch (NoSuchMethodException e) {
            return null; // an older slopCore without party support
        } catch (ReflectiveOperationException e) {
            Bukkit.getLogger().log(Level.WARNING, "slopCore party call " + name + " failed", e);
            return null;
        }
    }
}

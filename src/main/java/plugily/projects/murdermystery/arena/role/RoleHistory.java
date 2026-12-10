package plugily.projects.murdermystery.arena.role;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Remembers the special role (murderer or detective) every player had in their last
 * round, so nobody gets the same special role twice in a row.
 * <p>
 * Playing a round without a special role clears the entry. The history is shared by all
 * arenas, so switching arenas does not reset it.
 */
public final class RoleHistory {

  private static final Map<UUID, Role> LAST_ROLE = new HashMap<>();

  private RoleHistory() {
  }

  /**
   * @param player player to check
   * @param role   role about to be assigned
   * @return true when the player had exactly this role in their previous round
   */
  public static boolean repeats(UUID player, Role role) {
    return LAST_ROLE.get(player) == role;
  }

  /**
   * Stores the role a player got this round.
   *
   * @param player player to store
   * @param role   special role, or null when the player had no special role
   */
  public static void record(UUID player, Role role) {
    if(role == null) {
      LAST_ROLE.remove(player);
    } else {
      LAST_ROLE.put(player, role);
    }
  }
}

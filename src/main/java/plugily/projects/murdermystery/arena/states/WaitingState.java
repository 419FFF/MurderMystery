package plugily.projects.murdermystery.arena.states;

import plugily.projects.minigamesbox.classic.arena.PluginArena;
import plugily.projects.minigamesbox.classic.arena.states.PluginWaitingState;
import plugily.projects.murdermystery.arena.Arena;
import plugily.projects.murdermystery.arena.ArenaUtils;

/**
 * Waiting lobby state. Arena values are loaded by {@link plugily.projects.murdermystery.arena.ArenaRegistry}
 * when the arena is registered or reloaded, so no file access is needed here.
 */
public class WaitingState extends PluginWaitingState {

  @Override
  public void handleCall(PluginArena arena) {
    super.handleCall(arena);
    Arena pluginArena = (Arena) getPlugin().getArenaRegistry().getArena(arena.getId());
    if(pluginArena == null) {
      return;
    }
    //players are only waiting here, melee pvp is enabled when the round starts
    ArenaUtils.setArenaPvp(pluginArena, false);
    // a new round may be started again, see ArenaManager#stopGame
    pluginArena.setRoundEnding(false);
  }
}

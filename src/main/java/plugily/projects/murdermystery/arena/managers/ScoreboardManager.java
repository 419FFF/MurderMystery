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

package plugily.projects.murdermystery.arena.managers;

import org.bukkit.entity.Player;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.api.user.IUser;
import plugily.projects.minigamesbox.classic.arena.PluginArena;
import plugily.projects.minigamesbox.classic.arena.managers.PluginScoreboardManager;
import plugily.projects.minigamesbox.classic.handlers.language.MessageBuilder;
import plugily.projects.murdermystery.arena.Arena;
import plugily.projects.murdermystery.arena.role.Role;

import java.util.ArrayList;
import java.util.List;

/**
 * @author Tigerpanzer_02
 * <p>Created at 19.12.2021
 */
public class ScoreboardManager extends PluginScoreboardManager {

  private final PluginArena arena;

  public ScoreboardManager(PluginArena arena) {
    super(arena);
    this.arena = arena;
  }

  @Override
  public List<String> getScoreboardLines(Player player) {
    List<String> lines;
    if(arena.getArenaState() == IArenaState.IN_GAME) {
      IUser user = arena.getPlugin().getUserManager().getUser(player);
      boolean infection = arena instanceof Arena && ((Arena) arena).isInfection();
      String suffix = "";
      if(infection) {
        suffix = Role.isRole(Role.INFECTED, user, arena) ? "-Infected" : "-Survivor";
      } else if(Role.isRole(Role.MURDERER, user)) {
        suffix = "-Murderer";
      }
      lines = arena.getPlugin().getLanguageManager().getLanguageList("Scoreboard.Content." + arena.getArenaState().getFormattedName() + suffix);
      if(infection) {
        if(lines == null || lines.isEmpty() || missingLanguage(lines)) {
          lines = infectionFallback(suffix);
        }
        lines = withoutRoundTimer(lines);
      }
    } else {
      lines = super.getScoreboardLines(player);
    }
    return lines;
  }

  private List<String> withoutRoundTimer(List<String> lines) {
    List<String> kept = new ArrayList<>();
    for(String line : lines) {
      if(line != null && line.contains("%arena_time%")) {
        continue;
      }
      kept.add(line);
    }
    return kept;
  }

  private boolean missingLanguage(List<String> lines) {
    for(String line : lines) {
      if(line != null && line.contains("ERR_MESSAGE_")) {
        return true;
      }
    }
    return false;
  }

  private List<String> infectionFallback(String suffix) {
    List<String> lines = new ArrayList<>();
    if("-Infected".equals(suffix)) {
      lines.add("");
      lines.add("Role | %arena_player_role%");
      lines.add("Survivors | %arena_survivor_size%");
      lines.add("Infected | %arena_infected_size%");
      lines.add("Kills | %user_statistic_local_kills%");
    } else if("-Survivor".equals(suffix)) {
      lines.add("");
      lines.add("Role | %arena_player_role%");
      lines.add("Survivors | %arena_survivor_size%");
      lines.add("Infected | %arena_infected_size%");
      lines.add("Gold | %user_statistic_local_gold%");
    }
    return lines;
  }
}

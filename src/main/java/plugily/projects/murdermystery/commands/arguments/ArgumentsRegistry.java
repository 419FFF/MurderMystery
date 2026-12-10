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

package plugily.projects.murdermystery.commands.arguments;

import plugily.projects.minigamesbox.classic.commands.arguments.PluginArgumentsRegistry;
import plugily.projects.minigamesbox.classic.commands.arguments.data.CommandArgument;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.commands.arguments.admin.RolePassArgument;
import plugily.projects.murdermystery.commands.arguments.admin.arena.GracefulReloadArgument;
import plugily.projects.murdermystery.commands.arguments.admin.arena.SetLobbyArgument;
import plugily.projects.murdermystery.commands.arguments.admin.arena.SetupArenaArgument;
import plugily.projects.murdermystery.commands.arguments.admin.arena.SpecialBlockRemoverArgument;
import plugily.projects.murdermystery.commands.arguments.game.AchievementsArgument;
import plugily.projects.murdermystery.commands.arguments.game.ArenaSelectorArgument;
import plugily.projects.murdermystery.commands.arguments.game.PlayAgainArgument;
import plugily.projects.murdermystery.commands.arguments.game.RoleSelectorArgument;

import java.util.List;

/**
 * @author Plajer
 * <p>
 * Created at 11.01.2019
 */
public class ArgumentsRegistry extends PluginArgumentsRegistry {

  public ArgumentsRegistry(Main plugin) {
    super(plugin);

    // Remove the MiniGamesBox arena selector, the MurderMystery map selector replaces it
    List<CommandArgument> mainArguments = getMappedArguments().get(plugin.getPluginNamePrefixLong());
    if(mainArguments != null) {
      mainArguments.removeIf(argument -> argument.getArgumentName().equalsIgnoreCase("arenas"));
    }
    // Remove the MiniGamesBox reload (it stops every arena), the graceful reload replaces it
    for(String command : new String[]{plugin.getPluginNamePrefixLong(), plugin.getCommandAdminPrefixLong()}) {
      List<CommandArgument> arguments = getMappedArguments().get(command);
      if(arguments != null) {
        arguments.removeIf(argument -> argument.getArgumentName().equalsIgnoreCase("reload"));
      }
    }

    //register basic arugments
    new ArenaSelectorArgument(this);
    new AchievementsArgument(this);
    new PlayAgainArgument(this);
    new RoleSelectorArgument(this);

    //register admin related arguments
    new SetupArenaArgument(this);
    new SetLobbyArgument(this);
    new GracefulReloadArgument(this);
    new SpecialBlockRemoverArgument(this);
    new RolePassArgument(this);
  }

}

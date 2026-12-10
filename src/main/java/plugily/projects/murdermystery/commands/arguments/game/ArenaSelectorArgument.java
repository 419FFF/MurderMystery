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

package plugily.projects.murdermystery.commands.arguments.game;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import plugily.projects.minigamesbox.classic.commands.arguments.data.CommandArgument;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabelData;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabeledCommandArgument;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.commands.arguments.ArgumentsRegistry;

/**
 * Opens the MurderMystery arena selector (BedWars1058 style map selector).
 * Replaces the simple MiniGamesBox selector so fixed slots, groups and the
 * configurable state items are used.
 *
 * @author Plugily Projects
 */
public class ArenaSelectorArgument {

  public ArenaSelectorArgument(ArgumentsRegistry registry) {
    Main plugin = (Main) registry.getPlugin();
    register(registry, plugin, "arenas");
    register(registry, plugin, "gui");
  }

  private void register(ArgumentsRegistry registry, Main plugin, String name) {
    registry.mapArgument(plugin.getPluginNamePrefixLong(), new LabeledCommandArgument(name,
        plugin.getPluginNamePrefixLong() + ".arenas", CommandArgument.ExecutorType.PLAYER,
        new LabelData("/" + plugin.getPluginNamePrefix() + " " + name + " &6[group]",
            "/" + plugin.getPluginNamePrefix() + " " + name + " ",
            "&7Overview over all arenas in one GUI\n&7Select one to join or spectate\n&6Permission: &7"
                + plugin.getPluginNamePrefixLong() + ".arenas")) {
      @Override
      public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        plugin.getArenaSelectorGUI().open(player, args.length > 1 ? args[1] : "default");
      }
    });
  }
}

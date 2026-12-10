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

package plugily.projects.murdermystery.commands.arguments.admin.arena;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import plugily.projects.minigamesbox.classic.commands.arguments.data.CommandArgument;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabelData;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabeledCommandArgument;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.commands.arguments.ArgumentsRegistry;

import java.util.Locale;

/**
 * BedWars1058 style setup command. Opens the arena setup GUI in the arena world.
 *
 * @author Plugily Projects
 */
public class SetupArenaArgument {

  public SetupArenaArgument(ArgumentsRegistry registry) {
    Main plugin = (Main) registry.getPlugin();
    registry.mapArgument(plugin.getCommandAdminPrefixLong(), new LabeledCommandArgument("setuparena",
        plugin.getPluginNamePrefixLong() + ".admin.setup", CommandArgument.ExecutorType.PLAYER,
        new LabelData("/" + plugin.getCommandAdminPrefix() + " setuparena &6<arena>",
            "/" + plugin.getCommandAdminPrefixLong() + " setuparena ",
            "&7Creates/loads the arena world and opens the setup GUI\n&6Permission: &7" + plugin.getPluginNamePrefixLong() + ".admin.setup")) {
      @Override
      public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        if(args.length < 2) {
          player.sendMessage(ChatColor.GOLD + "[MM] " + ChatColor.GRAY + "Usage: " + ChatColor.YELLOW + "/"
              + plugin.getCommandAdminPrefix() + " setuparena <arena>");
          player.sendMessage(ChatColor.GRAY + "Use " + ChatColor.YELLOW + "/" + plugin.getCommandAdminPrefix()
              + " setuparena exit" + ChatColor.GRAY + " to leave the setup.");
          if(!plugin.getArenaWorldManager().getMaps().isEmpty()) {
            player.sendMessage(ChatColor.GRAY + "Available maps: " + ChatColor.YELLOW
                + String.join(", ", plugin.getArenaWorldManager().getMaps()));
          }
          return;
        }
        if(args[1].equalsIgnoreCase("exit") || args[1].equalsIgnoreCase("leave")) {
          plugin.getArenaSetupManager().endSetup(player, true);
          return;
        }
        if(args[1].contains("+")) {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Arena names must not contain '+'.");
          return;
        }
        if(!args[1].equals(args[1].toLowerCase(Locale.ENGLISH))) {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Arena names must be lower case: "
              + ChatColor.GREEN + args[1].toLowerCase(Locale.ENGLISH));
          return;
        }
        if(plugin.getArenaRegistry().getArena(player) != null) {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Leave your current game before editing an arena.");
          return;
        }
        plugin.getArenaSetupManager().openSetup(player, args[1].toLowerCase(Locale.ENGLISH));
      }
    });
  }
}

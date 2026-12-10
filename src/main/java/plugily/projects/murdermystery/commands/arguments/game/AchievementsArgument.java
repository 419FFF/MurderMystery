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

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import plugily.projects.minigamesbox.classic.commands.arguments.data.CommandArgument;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabelData;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabeledCommandArgument;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.commands.arguments.ArgumentsRegistry;

/**
 * Shows how many MurderMystery achievements a player unlocked. The full GUI is
 * provided by slopCore's {@code /achievements} command when it is installed.
 *
 * @author Plugily Projects
 */
public class AchievementsArgument {

  public AchievementsArgument(ArgumentsRegistry registry) {
    Main plugin = (Main) registry.getPlugin();
    registry.mapArgument(plugin.getPluginNamePrefixLong(), new LabeledCommandArgument("achievements",
        plugin.getPluginNamePrefixLong() + ".achievements", CommandArgument.ExecutorType.PLAYER,
        new LabelData("/" + plugin.getPluginNamePrefix() + " achievements &6[player]",
            "/" + plugin.getPluginNamePrefix() + " achievements ",
            "&7Shows your MurderMystery achievement progress\n&6Permission: &7"
                + plugin.getPluginNamePrefixLong() + ".achievements")) {
      @Override
      public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        Player target = player;
        if(args.length > 1) {
          target = Bukkit.getPlayer(args[1]);
          if(target == null) {
            player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Player " + args[1] + " is not online.");
            return;
          }
        }
        plugin.getAchievementManager().sendSummary(player, target);
      }
    });
  }
}

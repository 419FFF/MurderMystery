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
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import plugily.projects.minigamesbox.classic.commands.arguments.data.CommandArgument;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabelData;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabeledCommandArgument;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.commands.arguments.ArgumentsRegistry;

/**
 * Sets the shared lobby, mirroring BedWars1058's {@code /bw setLobby}.
 * <p>
 * The lobby is stored in {@code lobby.yml} and every arena sends players there when
 * they leave or when a game ends. Running the command again replaces the location.
 *
 * @author Plugily Projects
 */
public class SetLobbyArgument {

  public SetLobbyArgument(ArgumentsRegistry registry) {
    Main plugin = (Main) registry.getPlugin();
    boolean set = plugin.getLobbyManager() != null && plugin.getLobbyManager().isSet();
    registry.mapArgument(plugin.getCommandAdminPrefixLong(), new LabeledCommandArgument("setlobby",
        plugin.getPluginNamePrefixLong() + ".admin.setup", CommandArgument.ExecutorType.PLAYER,
        new LabelData("/" + plugin.getCommandAdminPrefix() + " setlobby " + (set ? "&a(set)" : "&c(not set)"),
            "/" + plugin.getCommandAdminPrefixLong() + " setlobby",
            "&7Sets the main lobby. Every arena sends players here\n&7when they leave or when a game ends.\n"
                + "&7Run it again to replace the lobby location.\n&6Permission: &7"
                + plugin.getPluginNamePrefixLong() + ".admin.setup")) {
      @Override
      public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        if(plugin.getArenaRegistry().getArena(player) != null) {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Leave your game before setting the lobby.");
          return;
        }
        if(plugin.getArenaSetupManager().isInSetup(player)) {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY
              + "You cannot set the lobby while editing an arena. Use /" + plugin.getCommandAdminPrefix() + " setuparena exit first.");
          return;
        }
        Location location = player.getLocation();
        if(plugin.getArenaWorldManager().isArenaWorld(location.getWorld().getName())) {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY
              + "The lobby cannot be inside an arena world. Arena maps are reset after every game and players must be outside them.");
          return;
        }
        if(!plugin.getLobbyManager().setLobbyLocation(location)) {
          player.sendMessage(ChatColor.RED + "[MM] " + ChatColor.GRAY + "Could not save the lobby location.");
          return;
        }
        player.sendMessage(ChatColor.GOLD + " ▪ " + ChatColor.GRAY + "Lobby location set! "
            + ChatColor.GRAY + "All arenas will send players here when they leave.");
        player.sendMessage(ChatColor.GRAY + "Run " + ChatColor.YELLOW + "/" + plugin.getCommandAdminPrefix()
            + " setlobby" + ChatColor.GRAY + " again to replace it.");
      }
    });
  }
}

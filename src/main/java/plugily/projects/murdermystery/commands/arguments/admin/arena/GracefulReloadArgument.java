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
import org.bukkit.configuration.ConfigurationSection;
import plugily.projects.minigamesbox.api.arena.IArenaState;
import plugily.projects.minigamesbox.classic.commands.arguments.data.CommandArgument;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabelData;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabeledCommandArgument;
import plugily.projects.minigamesbox.classic.utils.configuration.ConfigUtils;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.Arena;
import plugily.projects.murdermystery.commands.arguments.ArgumentsRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

/**
 * Reloads the plugin settings without stopping any running game.
 * <p>
 * The built in reload command stops every arena and kicks players out of their game. This
 * one reloads config.yml, the language file, the lobby, the arena world settings, the
 * achievements, the weather handler and the arena selector right away. Arenas that are
 * empty and waiting are reloaded from arenas.yml (new arenas are registered), while arenas
 * that have players or a running round are left alone and picked up by the next reload.
 *
 * @author Plugily Projects
 */
public class GracefulReloadArgument {

  public GracefulReloadArgument(ArgumentsRegistry registry) {
    Main plugin = (Main) registry.getPlugin();
    String permission = plugin.getPluginNamePrefixLong() + ".admin.reload";
    // Replaces the MiniGamesBox reload (it stops every arena), available as /mm reload and /mma reload
    for(String command : new String[]{plugin.getPluginNamePrefixLong(), plugin.getCommandAdminPrefixLong()}) {
      String shown = command.equals(plugin.getCommandAdminPrefixLong()) ? plugin.getCommandAdminPrefix() : plugin.getPluginNamePrefix();
      registry.mapArgument(command, new LabeledCommandArgument("reload",
          permission, CommandArgument.ExecutorType.BOTH,
          new LabelData("/" + shown + " reload",
              "/" + shown + " reload",
              "&7Reloads the configuration and idle arenas without\n&7stopping running games or kicking players.\n"
                  + "&6Permission: &7" + permission)) {
        @Override
        public void execute(CommandSender sender, String[] args) {
          reload(plugin, sender);
        }
      });
    }
  }

  private void reload(Main plugin, CommandSender sender) {
    try {
      plugin.reloadConfig();
      plugin.getLanguageManager().reloadLanguage();
      if(plugin.getArenaWorldManager() != null) {
        plugin.getArenaWorldManager().init();
      }
      if(plugin.getLobbyManager() != null) {
        plugin.getLobbyManager().reload();
      }
      if(plugin.getAchievementManager() != null) {
        plugin.getAchievementManager().reloadSettings();
      }
      if(plugin.getWeatherHandler() != null) {
        plugin.getWeatherHandler().reloadSettings();
      }
      if(plugin.getArenaSelectorGUI() != null) {
        plugin.getArenaSelectorGUI().reload();
      }

      int reloaded = 0;
      List<String> deferred = new ArrayList<>();
      ConfigurationSection instances = ConfigUtils.getConfig(plugin, "arenas").getConfigurationSection("instances");
      if(instances != null) {
        for(String id : new ArrayList<>(instances.getKeys(false))) {
          if(id.equalsIgnoreCase("default")) {
            continue;
          }
          Arena arena = plugin.getArenaRegistry().getArena(id);
          if(arena != null && (arena.getArenaState() != IArenaState.WAITING_FOR_PLAYERS || !arena.getPlayers().isEmpty())) {
            deferred.add(id);
            continue;
          }
          plugin.getArenaRegistry().reloadArena(id);
          reloaded++;
        }
      }

      sender.sendMessage(ChatColor.GOLD + "[MM] " + ChatColor.GREEN + "Configuration reloaded. "
          + ChatColor.GRAY + reloaded + " idle arena(s) reloaded.");
      if(!deferred.isEmpty()) {
        sender.sendMessage(ChatColor.GOLD + "[MM] " + ChatColor.GRAY + "Left running because they are in use ("
            + deferred.size() + "): " + ChatColor.YELLOW + String.join(", ", deferred));
        sender.sendMessage(ChatColor.GOLD + "[MM] " + ChatColor.GRAY
            + "Run this command again once they are empty to apply their arena changes.");
      }
    } catch(Exception exception) {
      plugin.getLogger().log(Level.SEVERE, "Graceful reload failed", exception);
      sender.sendMessage(ChatColor.RED + "[MM] Graceful reload failed, see the console. Running games were not touched.");
    }
  }
}

package plugily.projects.murdermystery.commands.arguments.game;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import plugily.projects.minigamesbox.classic.commands.arguments.data.CommandArgument;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabelData;
import plugily.projects.minigamesbox.classic.commands.arguments.data.LabeledCommandArgument;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.commands.arguments.ArgumentsRegistry;

/**
 * Queues an eliminated player for another game of the same mode, see
 * {@link plugily.projects.murdermystery.arena.PlayAgainManager}.
 */
public class PlayAgainArgument {

  public PlayAgainArgument(ArgumentsRegistry registry) {
    Main plugin = (Main) registry.getPlugin();
    String permission = plugin.getPluginNamePrefixLong() + ".playagain";
    registry.mapArgument(plugin.getPluginNamePrefixLong(), new LabeledCommandArgument("playagain",
        permission, CommandArgument.ExecutorType.PLAYER,
        new LabelData("/" + plugin.getPluginNamePrefix() + " playagain",
            "/" + plugin.getPluginNamePrefix() + " playagain",
            "&7After you were eliminated: queue for another game\n&7of the same mode. Use it again to cancel.\n&6Permission: &7" + permission)) {
      @Override
      public void execute(CommandSender sender, String[] args) {
        plugin.getPlayAgainManager().request((Player) sender);
      }
    });
  }
}

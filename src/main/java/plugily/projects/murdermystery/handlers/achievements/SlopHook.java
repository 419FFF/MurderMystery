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

package plugily.projects.murdermystery.handlers.achievements;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.logging.Level;

/**
 * Calls the slopCore achievement API without compiling against its Java 17
 * classes. MurderMystery is a Java 8 / Spigot 1.8.8 plugin, so the network API
 * is accessed reflectively like the BedWars achievements addon does.
 * <p>
 * When slopCore is not installed every method silently does nothing and
 * {@link AchievementManager} falls back to its local store.
 *
 * @author Plugily Projects
 */
public final class SlopHook {

  private final Plugin plugin;
  private Object api;
  private Method unlockMethod;
  private Method progressMethod;
  private Method getProgressMethod;
  private Method hasMethod;
  private Method registerMethod;
  private Method noteStartMethod;
  private Method noteWinMethod;

  public SlopHook(Plugin plugin) {
    this.plugin = plugin;
    try {
      Class<?> apiClass = Class.forName("com.slop.core.api.NetworkAPI");
      api = apiClass.getMethod("get").invoke(null);
      unlockMethod = apiClass.getMethod("unlockAchievement", Player.class, String.class);
      progressMethod = apiClass.getMethod("addProgress", Player.class, String.class, int.class);
      getProgressMethod = apiClass.getMethod("getProgress", Player.class, String.class);
      hasMethod = apiClass.getMethod("hasAchievement", Player.class, String.class);
      registerMethod = apiClass.getMethod("registerAchievement", String.class, String.class, String.class,
          int.class, String.class, boolean.class);
      noteStartMethod = apiClass.getMethod("noteMinigameStart", Player.class);
      noteWinMethod = apiClass.getMethod("noteMinigameWin", Player.class);
      plugin.getLogger().info("Hooked into slopCore achievements.");
      warnAboutGamemode();
    } catch(Throwable throwable) {
      // slopCore is optional; achievements are kept in the local data file
      api = null;
      plugin.getLogger().info("slopCore not found, MurderMystery achievements are stored locally.");
    }
  }

  public boolean isAvailable() {
    return api != null;
  }

  /**
   * slopCore only groups its chest by its own gamemode list. MurderMystery ids use
   * the {@code mm.} prefix which is shown by the {@code all} gamemode, so warn when
   * the backend is pinned to another gamemode.
   */
  private void warnAboutGamemode() {
    try {
      Plugin slop = Bukkit.getPluginManager().getPlugin("slopCore");
      if(slop == null) {
        return;
      }
      File file = new File(slop.getDataFolder(), "config.yml");
      if(!file.isFile()) {
        return;
      }
      String gamemode = YamlConfiguration.loadConfiguration(file).getString("gamemode", "all");
      if(gamemode != null && !gamemode.equalsIgnoreCase("all")) {
        plugin.getLogger().warning("slopCore gamemode is '" + gamemode
            + "'. MurderMystery achievements are listed in the 'all' group; set gamemode: all to see them in /achievements.");
      }
    } catch(Throwable throwable) {
      plugin.getLogger().log(Level.FINE, "Could not read the slopCore config", throwable);
    }
  }

  /**
   * Registers every definition in slopCore so the /achievements chest can show it.
   *
   * @param definitions achievement definitions
   */
  public void register(Collection<AchievementDefinition> definitions) {
    if(!isAvailable()) {
      return;
    }
    for(AchievementDefinition definition : definitions) {
      try {
        registerMethod.invoke(api, definition.getId(), definition.getName(), definition.getDescription(),
            definition.getPoints(), definition.getIcon().name(), definition.isSecret());
      } catch(Throwable throwable) {
        plugin.getLogger().log(Level.FINE, "Could not register achievement " + definition.getId() + " in slopCore", throwable);
      }
    }
  }

  /**
   * @return true when slopCore stored this achievement as a new unlock
   */
  public boolean unlock(Player player, String id) {
    if(!isAvailable()) {
      return false;
    }
    try {
      Object result = unlockMethod.invoke(api, player, id);
      return result instanceof Boolean && (Boolean) result;
    } catch(Throwable throwable) {
      plugin.getLogger().log(Level.FINE, "Could not unlock achievement " + id + " in slopCore", throwable);
      return false;
    }
  }

  /**
   * @return stored total after adding the amount
   */
  public int addProgress(Player player, String id, int amount) {
    if(!isAvailable()) {
      return 0;
    }
    try {
      Object result = progressMethod.invoke(api, player, id, amount);
      return result instanceof Integer ? (Integer) result : 0;
    } catch(Throwable throwable) {
      plugin.getLogger().log(Level.FINE, "Could not add slopCore progress " + id, throwable);
      return 0;
    }
  }

  public int getProgress(Player player, String id) {
    if(!isAvailable()) {
      return 0;
    }
    try {
      Object result = getProgressMethod.invoke(api, player, id);
      return result instanceof Integer ? (Integer) result : 0;
    } catch(Throwable throwable) {
      return 0;
    }
  }

  public boolean has(Player player, String id) {
    if(!isAvailable()) {
      return false;
    }
    try {
      Object result = hasMethod.invoke(api, player, id);
      return result instanceof Boolean && (Boolean) result;
    } catch(Throwable throwable) {
      return false;
    }
  }

  /**
   * Reports a minigame start (Start the games! and the Allrounder counter).
   */
  public void noteStart(Player player) {
    invokePlayer(noteStartMethod, player);
  }

  /**
   * Reports a minigame win (Allrounder tiers).
   */
  public void noteWin(Player player) {
    invokePlayer(noteWinMethod, player);
  }

  private void invokePlayer(Method method, Player player) {
    if(!isAvailable() || method == null) {
      return;
    }
    try {
      method.invoke(api, player);
    } catch(Throwable throwable) {
      plugin.getLogger().log(Level.FINE, "Could not report a minigame event to slopCore", throwable);
    }
  }
}

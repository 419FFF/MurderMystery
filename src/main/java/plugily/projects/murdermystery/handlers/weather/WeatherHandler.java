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

package plugily.projects.murdermystery.handlers.weather;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import plugily.projects.murdermystery.Main;

/**
 * Keeps MurderMystery worlds clear of rain and thunder.
 * <p>
 * Some plugins and NMS calls change the weather even when the
 * {@code doWeatherCycle} gamerule is disabled. The weather change events are
 * cancelled the moment rain or thunder starts, and a task clears any weather that
 * was forced without firing an event (for example copied map worlds that were
 * saved while raining).
 *
 * @author Plugily Projects
 */
public class WeatherHandler implements Listener {

  private final Main plugin;
  private boolean clearRain;
  private boolean allWorlds;

  public WeatherHandler(Main plugin) {
    this.plugin = plugin;
    reloadSettings();
    plugin.getServer().getPluginManager().registerEvents(this, plugin);
    plugin.getServer().getScheduler().runTaskTimer(plugin, this::clearHandledWorlds, 10L, 10L);
  }

  /**
   * Re-reads the weather settings from config.yml.
   */
  public void reloadSettings() {
    clearRain = plugin.getConfig().getBoolean("Weather.Clear-Rain", true);
    allWorlds = plugin.getConfig().getBoolean("Weather.All-Worlds", false);
  }

  public boolean isEnabled() {
    return clearRain;
  }

  /**
   * @param world world to check
   * @return true when MurderMystery keeps this world clear
   */
  public boolean isHandledWorld(World world) {
    if(!clearRain || world == null) {
      return false;
    }
    if(allWorlds) {
      return true;
    }
    // The main (lobby) world is always kept clear
    if(!Bukkit.getWorlds().isEmpty() && world.equals(Bukkit.getWorlds().get(0))) {
      return true;
    }
    if(plugin.getArenaWorldManager() != null && plugin.getArenaWorldManager().isArenaWorld(world.getName())) {
      return true;
    }
    return plugin.getLobbyManager() != null
        && world.getName().equalsIgnoreCase(plugin.getLobbyManager().getWorldName());
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
  public void onWeatherChange(WeatherChangeEvent event) {
    if(event.toWeatherState() && isHandledWorld(event.getWorld())) {
      event.setCancelled(true);
      clearWorld(event.getWorld());
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
  public void onThunderChange(ThunderChangeEvent event) {
    if(event.toThunderState() && isHandledWorld(event.getWorld())) {
      event.setCancelled(true);
      clearWorld(event.getWorld());
    }
  }

  /**
   * Removes rain and thunder from a world.
   *
   * @param world world to clear
   */
  public void clearWorld(World world) {
    if(world == null) {
      return;
    }
    boolean changed = false;
    if(world.hasStorm()) {
      world.setStorm(false);
      changed = true;
    }
    if(world.isThundering()) {
      world.setThundering(false);
      changed = true;
    }
    if(changed) {
      // A zero duration lets the vanilla weather cycle start rain again right away
      world.setWeatherDuration(1000000);
      world.setThunderDuration(1000000);
    }
  }

  private void clearHandledWorlds() {
    if(!clearRain) {
      return;
    }
    for(World world : Bukkit.getWorlds()) {
      if((world.hasStorm() || world.isThundering()) && isHandledWorld(world)) {
        clearWorld(world);
      }
    }
  }
}

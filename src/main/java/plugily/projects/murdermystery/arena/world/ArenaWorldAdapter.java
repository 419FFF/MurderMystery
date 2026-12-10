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

package plugily.projects.murdermystery.arena.world;

import org.bukkit.World;

import java.util.List;

/**
 * Loads arena maps from an external source (world folder, slime world, ...).
 * <p>
 * Every adapter is responsible for turning a stored map name into a world that
 * can be used by an arena. The arena itself always refers to the returned world
 * name, which allows using the same template for multiple arenas.
 *
 * @author Plugily Projects
 */
public interface ArenaWorldAdapter {

  /**
   * @return human readable adapter name used in console messages
   */
  String getName();

  /**
   * @param mapName name of the stored map/template
   * @return true if this adapter is able to load the given map
   */
  boolean exists(String mapName);

  /**
   * Loads the given map. If {@code runtimeName} differs from {@code mapName} the
   * map is cloned/copied so the template is never modified.
   *
   * @param mapName     stored map/template name
   * @param runtimeName wanted world name of the running arena
   * @return loaded world, never null
   * @throws ArenaWorldException if the world could not be loaded
   */
  World load(String mapName, String runtimeName);

  /**
   * @return all maps known by this adapter, used for command tab completion
   */
  List<String> getMaps();
}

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

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Loads arena maps from Slime World Manager (SWM), Advanced Slime World Manager
 * (ASWM) and SlimePaper.
 * <p>
 * The slime API is accessed through reflection on purpose. Slime plugins are soft
 * dependencies and their API changed a few times over the years, this way the
 * MurderMystery jar works with every SWM 2.x/ASWM version used on 1.8 servers
 * without shipping or linking their classes.
 * <p>
 * The adapter always loads the map in read only mode and clones it to the arena
 * runtime world name when possible. A read only source world can never be modified,
 * so unloading and loading it again always restores the original map.
 *
 * @author Plugily Projects
 */
public class SlimeWorldAdapter implements ArenaWorldAdapter {

  private static final String[] SLIME_PLUGIN_NAMES = {"SlimeWorldManager", "AdvancedSlimeWorldManager", "SlimePaper"};
  private static final String PROPERTY_MAP_CLASS = "com.grinderwolf.swm.api.world.properties.SlimePropertyMap";

  private final Plugin slimePlugin;
  private final Object slimeLoader;
  private final Method generateWorldMethod;
  private final Method worldExistsMethod;
  private final Method listWorldsMethod;
  private final Constructor<?> propertyMapConstructor;
  private final List<Method> loadWorldMethods = new ArrayList<>();
  private final Logger logger;

  private SlimeWorldAdapter(Plugin slimePlugin, Logger logger) {
    this.slimePlugin = slimePlugin;
    this.logger = logger;
    this.slimeLoader = invokeGetLoader();
    this.generateWorldMethod = findMethod(slimePlugin.getClass(), "generateWorld", 1);
    this.worldExistsMethod = slimeLoader == null ? null : findMethod(slimeLoader.getClass(), "worldExists", 1);
    this.listWorldsMethod = slimeLoader == null ? null : findMethod(slimeLoader.getClass(), "listWorlds", 0);
    this.propertyMapConstructor = findPropertyMapConstructor();
    collectLoadMethods();
    if(loadWorldMethods.isEmpty() || generateWorldMethod == null || propertyMapConstructor == null) {
      throw new ArenaWorldException("Unsupported " + slimePlugin.getName() + " version");
    }
  }

  /**
   * Detects an installed slime plugin.
   *
   * @param logger logger used for warnings
   * @return adapter or null if no supported slime plugin is installed
   */
  public static SlimeWorldAdapter create(Logger logger) {
    for(String pluginName : SLIME_PLUGIN_NAMES) {
      Plugin plugin = Bukkit.getPluginManager().getPlugin(pluginName);
      if(plugin == null) {
        continue;
      }
      try {
        SlimeWorldAdapter adapter = new SlimeWorldAdapter(plugin, logger);
        logger.info("[Arena Worlds] Detected " + plugin.getName() + " - slime maps are supported!");
        return adapter;
      } catch(Exception exception) {
        logger.log(Level.WARNING, "[Arena Worlds] " + plugin.getName() + " is installed but not supported: " + exception.getMessage());
      }
    }
    return null;
  }

  @Override
  public String getName() {
    return slimePlugin.getName();
  }

  @Override
  public boolean exists(String mapName) {
    if(mapName == null || mapName.isEmpty() || slimeLoader == null) {
      return false;
    }
    if(worldExistsMethod != null) {
      try {
        return Boolean.TRUE.equals(worldExistsMethod.invoke(slimeLoader, mapName));
      } catch(Exception exception) {
        logger.log(Level.FINE, "[Arena Worlds] Could not check slime world " + mapName, exception);
      }
    }
    return getMaps().contains(mapName);
  }

  @Override
  public World load(String mapName, String runtimeName) {
    String worldName = runtimeName;
    Object slimeWorld;
    try {
      slimeWorld = loadSlimeWorld(mapName);
    } catch(Exception exception) {
      throw new ArenaWorldException("Could not load slime world '" + mapName + "'", exception);
    }

    if(!mapName.equals(runtimeName)) {
      Object clone = cloneWorld(slimeWorld, runtimeName);
      if(clone == null) {
        logger.warning("[Arena Worlds] " + getName() + " cannot clone slime worlds, arena world '" + runtimeName
            + "' will use the source map '" + mapName + "' directly. Only one arena can use it at the same time.");
        worldName = mapName;
      } else {
        slimeWorld = clone;
        worldName = runtimeName;
      }
    }

    try {
      generateWorldMethod.invoke(slimePlugin, slimeWorld);
    } catch(Exception exception) {
      throw new ArenaWorldException("Could not generate slime world '" + worldName + "'", exception);
    }

    World world = Bukkit.getWorld(worldName);
    if(world == null) {
      throw new ArenaWorldException("Slime world '" + worldName + "' was generated but Bukkit did not register it");
    }
    return world;
  }

  @Override
  public List<String> getMaps() {
    if(listWorldsMethod == null) {
      return Collections.emptyList();
    }
    try {
      Object result = listWorldsMethod.invoke(slimeLoader);
      if(result instanceof List) {
        List<String> maps = new ArrayList<>();
        for(Object entry : (List<?>) result) {
          maps.add(String.valueOf(entry));
        }
        return maps;
      }
    } catch(Exception exception) {
      logger.log(Level.FINE, "[Arena Worlds] Could not list slime worlds", exception);
    }
    return Collections.emptyList();
  }

  private Object loadSlimeWorld(String mapName) throws Exception {
    Object propertyMap = propertyMapConstructor.newInstance();
    Exception lastException = null;
    for(Method method : loadWorldMethods) {
      Class<?>[] types = method.getParameterTypes();
      try {
        if(types[0] == String.class && types.length == 3) {
          // SlimePaper/ASWM: loadWorld(String worldName, String loaderName, SlimePropertyMap)
          return method.invoke(slimePlugin, mapName, "file", propertyMap);
        }
        if(types[0] == String.class && types.length == 4) {
          // loadWorld(String worldName, String loaderName, boolean readOnly, SlimePropertyMap)
          return method.invoke(slimePlugin, mapName, "file", true, propertyMap);
        }
        if(types.length == 4) {
          // SWM/ASWM: loadWorld(SlimeLoader loader, String worldName, boolean readOnly, SlimePropertyMap)
          return method.invoke(slimePlugin, slimeLoader, mapName, true, propertyMap);
        }
        if(types.length == 3) {
          // loadWorld(SlimeLoader loader, String worldName, SlimePropertyMap)
          return method.invoke(slimePlugin, slimeLoader, mapName, propertyMap);
        }
      } catch(Exception exception) {
        lastException = exception;
      }
    }
    throw lastException == null ? new ArenaWorldException("No compatible loadWorld method found") : lastException;
  }

  /**
   * Clones the loaded slime world to the wanted runtime name.
   *
   * @param slimeWorld  loaded slime world
   * @param runtimeName new world name
   * @return cloned slime world or null if the installed version does not support cloning
   */
  private Object cloneWorld(Object slimeWorld, String runtimeName) {
    for(Method method : slimeWorld.getClass().getMethods()) {
      if(!method.getName().equals("clone")) {
        continue;
      }
      Class<?>[] types = method.getParameterTypes();
      try {
        if(types.length == 1 && types[0] == String.class) {
          return method.invoke(slimeWorld, runtimeName);
        }
        if(types.length == 2 && types[0] == String.class && slimeLoader != null && types[1].isInstance(slimeLoader)) {
          return method.invoke(slimeWorld, runtimeName, slimeLoader);
        }
      } catch(Exception exception) {
        logger.log(Level.FINE, "[Arena Worlds] Could not clone slime world", exception);
      }
    }
    return null;
  }

  private Object invokeGetLoader() {
    Method method = findMethod(slimePlugin.getClass(), "getLoader", 1);
    if(method == null) {
      return null;
    }
    try {
      return method.invoke(slimePlugin, "file");
    } catch(Exception exception) {
      logger.log(Level.WARNING, "[Arena Worlds] Could not get the SWM 'file' loader", exception);
      return null;
    }
  }

  private void collectLoadMethods() {
    for(Method method : slimePlugin.getClass().getMethods()) {
      if(!method.getName().equals("loadWorld")) {
        continue;
      }
      Class<?>[] types = method.getParameterTypes();
      if(types.length == 3 || types.length == 4) {
        loadWorldMethods.add(method);
      }
    }
  }

  private Constructor<?> findPropertyMapConstructor() {
    try {
      Class<?> type = Class.forName(PROPERTY_MAP_CLASS);
      return type.getDeclaredConstructor();
    } catch(Exception exception) {
      return null;
    }
  }

  private Method findMethod(Class<?> type, String name, int parameters) {
    for(Method method : type.getMethods()) {
      if(method.getName().equals(name) && method.getParameterCount() == parameters) {
        return method;
      }
    }
    return null;
  }
}


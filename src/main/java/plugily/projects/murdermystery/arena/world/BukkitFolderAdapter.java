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
import org.bukkit.WorldCreator;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Copies arena maps from world folders placed inside the server directory.
 * <p>
 * This is the fallback adapter and works on every server software. A map called
 * {@code murder_mansion} is copied to the runtime world name before it gets loaded,
 * so the original folder stays untouched and can be reused by other arenas.
 *
 * @author Plugily Projects
 */
public class BukkitFolderAdapter implements ArenaWorldAdapter {

  private static final String[] IGNORED_FILES = {"session.lock", "uid.dat"};

  private final File worldContainer;

  public BukkitFolderAdapter() {
    this.worldContainer = Bukkit.getWorldContainer();
  }

  @Override
  public String getName() {
    return "World Folder";
  }

  @Override
  public boolean exists(String mapName) {
    return mapName != null && !mapName.isEmpty() && getMapFolder(mapName).isDirectory();
  }

  @Override
  public World load(String mapName, String runtimeName) {
    File mapFolder = getMapFolder(mapName);
    if(!mapFolder.isDirectory()) {
      throw new ArenaWorldException("Map folder '" + mapName + "' does not exist");
    }

    World loaded = Bukkit.getWorld(runtimeName);
    if(loaded != null) {
      return loaded;
    }

    if(!mapName.equals(runtimeName)) {
      copyFolder(mapFolder, getMapFolder(runtimeName));
    }

    World world = Bukkit.createWorld(new WorldCreator(runtimeName));
    if(world == null) {
      throw new ArenaWorldException("Could not create world '" + runtimeName + "' from map '" + mapName + "'");
    }
    return world;
  }

  @Override
  public List<String> getMaps() {
    List<String> maps = new ArrayList<>();
    File[] files = worldContainer.listFiles();
    if(files == null) {
      return maps;
    }
    for(File file : files) {
      if(file.isDirectory() && new File(file, "level.dat").isFile()) {
        maps.add(file.getName());
      }
    }
    return maps;
  }

  private File getMapFolder(String name) {
    return new File(worldContainer, name);
  }

  /**
   * Recursively copies a folder. Lock and unique id files are skipped because the
   * copied world has to generate its own ones.
   *
   * @param source source folder
   * @param target target folder
   */
  private void copyFolder(File source, File target) {
    if(!target.exists() && !target.mkdirs()) {
      throw new ArenaWorldException("Could not create folder '" + target.getAbsolutePath() + "'");
    }
    File[] files = source.listFiles();
    if(files == null) {
      return;
    }
    for(File file : files) {
      if(isIgnored(file.getName())) {
        continue;
      }
      File copy = new File(target, file.getName());
      if(file.isDirectory()) {
        copyFolder(file, copy);
      } else {
        copyFile(file, copy);
      }
    }
  }

  private boolean isIgnored(String name) {
    for(String ignored : IGNORED_FILES) {
      if(ignored.equalsIgnoreCase(name)) {
        return true;
      }
    }
    return false;
  }

  private void copyFile(File source, File target) {
    try(InputStream input = new FileInputStream(source); OutputStream output = new FileOutputStream(target)) {
      byte[] buffer = new byte[8192];
      int read;
      while((read = input.read(buffer)) != -1) {
        output.write(buffer, 0, read);
      }
    } catch(IOException exception) {
      throw new ArenaWorldException("Could not copy '" + source.getName() + "'", exception);
    }
  }
}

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

import org.bukkit.Material;

/**
 * One achievement entry. The values are registered in slopCore so its
 * {@code /achievements} chest can display the MurderMystery achievements.
 * <p>
 * Point values follow the slopCore reference: easy 5, medium 15, hard 30 and
 * 5/10/20/35/50 for tiered steps.
 *
 * @author Plugily Projects
 */
public class AchievementDefinition {

  private final String id;
  private final String name;
  private final String description;
  private final int points;
  private final Material icon;
  private final boolean secret;

  public AchievementDefinition(String id, String name, String description, int points, Material icon, boolean secret) {
    this.id = id;
    this.name = name;
    this.description = description;
    this.points = points;
    this.icon = icon;
    this.secret = secret;
  }

  public String getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getDescription() {
    return description;
  }

  public int getPoints() {
    return points;
  }

  public Material getIcon() {
    return icon;
  }

  public boolean isSecret() {
    return secret;
  }
}

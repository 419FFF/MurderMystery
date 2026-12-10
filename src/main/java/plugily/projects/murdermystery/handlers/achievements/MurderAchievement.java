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
 * MurderMystery achievements from the SLOP achievement reference document.
 * <p>
 * Tiered achievements are not part of this enum because one tier chain has
 * several ids; they are created by {@link AchievementManager}.
 *
 * @author Plugily Projects
 */
public enum MurderAchievement {

  // Easy (5 points)
  LEARN_TO_SWIM("mm.swim", "Learn To Swim", "Die by drowning.", 5, Material.WATER_BUCKET, false),
  OOH_SHINY("mm.gold", "Ooh, Shiny!", "Obtain gold.", 5, Material.GOLD_INGOT, false),
  HES_DEAD_JIM("mm.dead-detective", "He's Dead, Jim", "Pick up the dead Detective's bow.", 5, Material.BOW, false),
  HOARDER("mm.hoarder", "Hoarder", "Obtain 10 gold in one round.", 5, Material.GOLD_INGOT, false),

  // Medium (15 points)
  JOB_WELL_DONE("mm.detective-kill", "A Job Well Done", "As the Detective, kill the murderer.", 15, Material.IRON_SWORD, false),
  VIGILANTE("mm.vigilante", "Vigilante", "As an Innocent, kill the murderer.", 15, Material.IRON_SWORD, false),
  WASNT_ME("mm.wasnt-me", "Wasn't Me, I Swear!", "Get killed by the Detective right after murdering someone.", 15, Material.IRON_SWORD, false),
  HUMILIATED("mm.humiliated", "Humiliated", "Kill the Detective as the Murderer with a bow.", 15, Material.BOW, false),
  CANT_TOUCH_THIS("mm.cant-touch-this", "Can't Touch This", "Win a game by surviving until the time runs out.", 15, Material.WATCH, false),
  QUICK_SERVICE("mm.quick-service", "Quick Service", "Kill the Murderer within 30 seconds of the game starting.", 15, Material.FEATHER, false),
  CHOSEN_ONE("mm.chosen-one", "The Chosen One", "Be the Murderer or Detective two games in a row.", 15, Material.NETHER_STAR, false),
  LUCKY_GUESS("mm.lucky-guess", "Lucky Guess", "Kill the Murderer before anyone has died.", 15, Material.BOW, false),

  // Hard (30 points)
  CAUGHT_IN_THE_ACT("mm.caught-in-the-act", "Caught In The Act", "Kill the Murderer within 5 seconds of them killing someone.", 30, Material.DIAMOND_SWORD, false),
  TOOK_YOU_LONG_ENOUGH("mm.took-you-long-enough", "Took You Long Enough", "Kill the Murderer as the last player alive, as the original Detective.", 30, Material.BOW, false),
  ON_POINT("mm.on-point", "On Point!", "As the Murderer, hit a knife throw from over 30 blocks away.", 30, Material.IRON_SWORD, false),
  BULLSEYE("mm.bullseye", "Bullseye!", "As a Detective or Innocent, hit a bow shot on the Murderer from over 30 blocks away.", 30, Material.BOW, false),
  ALMOST_CAUGHT("mm.almost-caught", "Almost Caught", "Narrowly dodge an attack from another player as the Murderer.", 30, Material.FEATHER, false),
  FLASHBACK("mm.flashback", "My Life Flashed Before My Eyes", "Narrowly dodge a knife throw or bow shot from the Murderer.", 30, Material.FEATHER, false),
  RUN_FORREST("mm.run-forrest", "Run Forrest, Run!", "Run away from the Murderer and win the game after being very close to them.", 30, Material.FEATHER, false),
  FRIENDS("mm.friends", "You Killed My Friends...", "Kill the Murderer as the last player alive.", 30, Material.IRON_SWORD, false),
  MAGNATE("mm.magnate", "Magnate", "Obtain 1,000 gold in total.", 30, Material.GOLD_BLOCK, false),

  // Secret (hidden until unlocked)
  SLEEPING_WITH_THE_FISHES("mm.fishes", "Sleeping with the Fishes", "Die by drowning 5 times.", 30, Material.RAW_FISH, true);

  private final String id;
  private final String name;
  private final String description;
  private final int points;
  private final Material icon;
  private final boolean secret;

  MurderAchievement(String id, String name, String description, int points, Material icon, boolean secret) {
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

  public AchievementDefinition toDefinition() {
    return new AchievementDefinition(id, name, description, points, icon, secret);
  }
}

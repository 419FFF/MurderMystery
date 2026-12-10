/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.FileConfiguration
 */
package plugily.projects.murdermystery.arena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import plugily.projects.murdermystery.Main;
import plugily.projects.murdermystery.arena.ArenaGameMode;
import plugily.projects.minigamesbox.classic.utils.configuration.ConfigUtils;

public class ArenaModeSplitter {
    private static final String[] SINGLE_LOCATIONS = new String[]{"lobbylocation", "startlocation", "spectatorlocation", "endlocation"};
    private static final String[] LOCATION_LISTS = new String[]{"playerspawnpoints", "goldspawnpoints", "mystery-cauldrons", "confessionals", "signs"};
    private final Main plugin;

    public ArenaModeSplitter(Main plugin) {
        this.plugin = plugin;
    }

    public List<String> splitMissingModes() {
        ArrayList<String> created = new ArrayList<String>();
        FileConfiguration config = ConfigUtils.getConfig(this.plugin, "arenas");
        ConfigurationSection instances = config.getConfigurationSection("instances");
        if (instances == null) {
            return created;
        }
        ArrayList<String> ids = new ArrayList<String>(instances.getKeys(false));
        LinkedHashMap<String, EnumMap<ArenaGameMode, String>> families = new LinkedHashMap<String, EnumMap<ArenaGameMode, String>>();
        boolean changed = false;
        for (String string : ids) {
            String base;
            ConfigurationSection section;
            if (string == null || string.equalsIgnoreCase("default") || (section = instances.getConfigurationSection(string)) == null || !section.getBoolean("isdone", false)) continue;
            ArenaGameMode mode = this.resolveMode(section, string);
            if (!section.contains("gamemode")) {
                section.set("gamemode", (Object)mode.getId());
                changed = true;
            }
            if ((base = ArenaGameMode.baseId(string).toLowerCase(Locale.ENGLISH)).isEmpty()) continue;
            EnumMap<ArenaGameMode, String> family = (EnumMap<ArenaGameMode, String>)families.get(base);
            if (family == null) {
                family = new EnumMap<ArenaGameMode, String>(ArenaGameMode.class);
                families.put(base, family);
            }
            if (family.containsKey((Object)mode)) continue;
            family.put(mode, string);
        }
        for (Map.Entry<String, EnumMap<ArenaGameMode, String>> entry : families.entrySet()) {
            EnumMap<ArenaGameMode, String> family = entry.getValue();
            if (family.size() >= ArenaGameMode.values().length) continue;
            String sourceId = (String)family.values().iterator().next();
            for (ArenaGameMode mode : ArenaGameMode.values()) {
                String newId;
                if (family.containsKey((Object)mode) || !this.copyArena(instances, sourceId, newId = this.uniqueId(instances, (String)entry.getKey(), mode), mode)) continue;
                created.add(newId);
                family.put(mode, newId);
                changed = true;
            }
        }
        if (changed) {
            ConfigUtils.saveConfig(this.plugin, config, "arenas");
        }
        for (String string : created) {
            this.loadClone(instances, string);
        }
        return created;
    }

    private ArenaGameMode resolveMode(ConfigurationSection section, String id) {
        ArenaGameMode configured = ArenaGameMode.fromId(section.getString("gamemode"));
        if (configured != null) {
            return configured;
        }
        ArenaGameMode fromName = ArenaGameMode.fromId(this.suffixMode(id));
        return fromName == null ? ArenaGameMode.CLASSIC : fromName;
    }

    private String suffixMode(String id) {
        String lower = id.toLowerCase(Locale.ENGLISH);
        if (lower.endsWith("_" + ArenaGameMode.INFECTION.getId())) {
            return ArenaGameMode.INFECTION.getId();
        }
        if (lower.endsWith("_" + ArenaGameMode.CLASSIC.getId())) {
            return ArenaGameMode.CLASSIC.getId();
        }
        return null;
    }

    private String uniqueId(ConfigurationSection instances, String base, ArenaGameMode mode) {
        String candidate = base + "_" + mode.getId();
        int number = 2;
        while (this.hasId(instances, candidate)) {
            candidate = base + "_" + mode.getId() + number;
            ++number;
        }
        return candidate;
    }

    private boolean hasId(ConfigurationSection instances, String id) {
        for (String key : instances.getKeys(false)) {
            if (!key.equalsIgnoreCase(id)) continue;
            return true;
        }
        return false;
    }

    private boolean copyArena(ConfigurationSection instances, String sourceId, String newId, ArenaGameMode mode) {
        ConfigurationSection source = instances.getConfigurationSection(sourceId);
        if (source == null) {
            return false;
        }
        ConfigurationSection target = instances.createSection(newId);
        for (String key : source.getKeys(true)) {
            if (source.isConfigurationSection(key)) continue;
            target.set(key, source.get(key));
        }
        String sourceWorld = this.firstNotEmpty(source.getString("world"), sourceId);
        String template = this.firstNotEmpty(source.getString("use-map"), source.getString("mapname"), sourceWorld);
        String newWorld = this.uniqueWorld(instances, sourceWorld + "_" + mode.getId(), newId);
        target.set("gamemode", (Object)mode.getId());
        target.set("world", (Object)newWorld);
        target.set("use-map", (Object)template);
        target.set("cloned-from", (Object)sourceId);
        target.set("isdone", (Object)true);
        LinkedHashSet<String> fromWorlds = new LinkedHashSet<String>();
        fromWorlds.add(sourceWorld);
        fromWorlds.add(sourceId);
        fromWorlds.add(template);
        fromWorlds.add(source.getString("mapname"));
        this.rewriteLocations(target, fromWorlds, newWorld);
        this.plugin.getLogger().info("[GameModes] Arena '" + sourceId + "' only had mode " + this.resolveMode(source, sourceId).getId() + ". Created '" + newId + "' (" + mode.getId() + ") on world '" + newWorld + "' from map '" + template + "'.");
        return true;
    }

    private void loadClone(ConfigurationSection instances, String id) {
        ConfigurationSection section = instances.getConfigurationSection(id);
        if (section == null || this.plugin.getArenaWorldManager() == null) {
            return;
        }
        String world = section.getString("world", id);
        String template = section.getString("use-map", world);
        this.plugin.getArenaWorldManager().loadArenaWorld(id, world, template, true);
    }

    private String uniqueWorld(ConfigurationSection instances, String preferred, String fallback) {
        String base;
        String candidate = this.sanitize(preferred);
        if (candidate.isEmpty()) {
            candidate = this.sanitize(fallback);
        }
        LinkedHashSet<String> used = new LinkedHashSet<String>();
        for (String id : instances.getKeys(false)) {
            ConfigurationSection section = instances.getConfigurationSection(id);
            if (section == null) continue;
            used.add(this.sanitize(section.getString("world", "")).toLowerCase(Locale.ENGLISH));
        }
        if (!used.contains(candidate.toLowerCase(Locale.ENGLISH))) {
            return candidate;
        }
        String alternate = this.sanitize(fallback);
        if (!alternate.isEmpty() && !used.contains(alternate.toLowerCase(Locale.ENGLISH))) {
            return alternate;
        }
        int number = 2;
        String string = base = candidate.isEmpty() ? "arena" : candidate;
        while (used.contains((base + number).toLowerCase(Locale.ENGLISH))) {
            ++number;
        }
        return base + number;
    }

    private void rewriteLocations(ConfigurationSection section, Collection<String> fromWorlds, String toWorld) {
        for (String key : SINGLE_LOCATIONS) {
            section.set(key, (Object)this.rewrite(section.getString(key), fromWorlds, toWorld));
        }
        for (String key : LOCATION_LISTS) {
            ArrayList<String> updated = new ArrayList<String>();
            for (String line : section.getStringList(key)) {
                updated.add(this.rewrite(line, fromWorlds, toWorld));
            }
            section.set(key, updated);
        }
    }

    private String rewrite(String serialized, Collection<String> fromWorlds, String toWorld) {
        if (serialized == null || !serialized.contains(",") || toWorld == null || toWorld.isEmpty()) {
            return serialized;
        }
        String world = serialized.split(",")[0];
        if (world.equalsIgnoreCase(toWorld)) {
            return serialized;
        }
        for (String candidate : fromWorlds) {
            if (candidate == null || candidate.isEmpty() || !candidate.equalsIgnoreCase(world)) continue;
            return toWorld + serialized.substring(world.length());
        }
        return serialized;
    }

    private String firstNotEmpty(String ... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value == null || value.trim().isEmpty()) continue;
            return value.trim();
        }
        return "";
    }

    private String sanitize(String name) {
        return name == null ? "" : name.trim().replace(' ', '_');
    }
}

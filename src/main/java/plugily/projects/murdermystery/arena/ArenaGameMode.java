/*
 * Decompiled with CFR 0.152.
 */
package plugily.projects.murdermystery.arena;

import java.util.Locale;

public enum ArenaGameMode {
    CLASSIC,
    INFECTION;


    public static ArenaGameMode fromId(String raw) {
        if (raw == null) {
            return null;
        }
        String id = raw.trim().toLowerCase(Locale.ENGLISH);
        if (id.equals("infection") || id.equals("infected")) {
            return INFECTION;
        }
        if (id.equals("classic") || id.equals("murder") || id.equals("murder_mystery")) {
            return CLASSIC;
        }
        return null;
    }

    public static ArenaGameMode parse(String raw) {
        ArenaGameMode mode = ArenaGameMode.fromId(raw);
        return mode == null ? CLASSIC : mode;
    }

    public String getId() {
        return this.name().toLowerCase(Locale.ENGLISH);
    }

    public String getDisplayName() {
        return this == INFECTION ? "Infection" : "Classic";
    }

    public static String baseId(String arenaId) {
        if (arenaId == null || arenaId.isEmpty()) {
            return "";
        }
        String lower = arenaId.toLowerCase(Locale.ENGLISH);
        String classicSuffix = "_" + CLASSIC.getId();
        String infectionSuffix = "_" + INFECTION.getId();
        if (lower.endsWith(infectionSuffix) && arenaId.length() > infectionSuffix.length()) {
            return arenaId.substring(0, arenaId.length() - infectionSuffix.length());
        }
        if (lower.endsWith(classicSuffix) && arenaId.length() > classicSuffix.length()) {
            return arenaId.substring(0, arenaId.length() - classicSuffix.length());
        }
        return arenaId;
    }
}

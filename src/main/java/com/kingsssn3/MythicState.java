package com.kingsssn3;

import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class MythicState {
    public int tier;
    public int bestHit;
    public int bestFallKill;
    public final Set<String> goals = new LinkedHashSet<>();
    public final Set<String> mobsKilled = new LinkedHashSet<>();
    public final Map<UUID, String> kills = new LinkedHashMap<>();

    public static MythicState read(KingsSSN3 plugin, ItemMeta meta) {
        MythicState s = new MythicState();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        s.tier = pdc.getOrDefault(plugin.key("tier"), PersistentDataType.INTEGER, 0);
        s.bestHit = pdc.getOrDefault(plugin.key("best_hit"), PersistentDataType.INTEGER, 0);
        s.bestFallKill = pdc.getOrDefault(plugin.key("best_fall_kill"), PersistentDataType.INTEGER, 0);
        for (String g : pdc.getOrDefault(plugin.key("goals"), PersistentDataType.STRING, "").split(",")) {
            if (!g.isBlank()) s.goals.add(g);
        }
        for (String m : pdc.getOrDefault(plugin.key("mobs_killed"), PersistentDataType.STRING, "").split(",")) {
            if (!m.isBlank()) s.mobsKilled.add(m);
        }
        String raw = pdc.getOrDefault(plugin.key("kills"), PersistentDataType.STRING, "");
        for (String part : raw.split(";")) {
            int i = part.indexOf(':');
            if (i < 0) continue;
            try {
                s.kills.put(UUID.fromString(part.substring(0, i)), part.substring(i + 1));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return s;
    }

    public void write(KingsSSN3 plugin, ItemMeta meta) {
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(plugin.key("tier"), PersistentDataType.INTEGER, tier);
        pdc.set(plugin.key("best_hit"), PersistentDataType.INTEGER, bestHit);
        pdc.set(plugin.key("best_fall_kill"), PersistentDataType.INTEGER, bestFallKill);
        pdc.set(plugin.key("goals"), PersistentDataType.STRING, String.join(",", goals));
        pdc.set(plugin.key("mobs_killed"), PersistentDataType.STRING, String.join(",", mobsKilled));
        StringBuilder sb = new StringBuilder();
        kills.forEach((id, name) -> sb.append(id).append(':').append(name).append(';'));
        pdc.set(plugin.key("kills"), PersistentDataType.STRING, sb.toString());
    }
}

package com.kingsssn3;

import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Trust {
    private final KingsSSN3 plugin;
    private final File file;
    private final Map<UUID, Set<UUID>> trusted = new HashMap<>();

    public Trust(KingsSSN3 plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "trusts.yml");
        load();
    }

    public void load() {
        trusted.clear();
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String owner : yml.getKeys(false)) {
            UUID id = uuid(owner);
            if (id == null) continue;
            Set<UUID> set = new LinkedHashSet<>();
            for (String t : yml.getStringList(owner)) {
                UUID other = uuid(t);
                if (other != null) set.add(other);
            }
            if (!set.isEmpty()) trusted.put(id, set);
        }
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        trusted.forEach((owner, set) -> yml.set(owner.toString(), set.stream().map(UUID::toString).toList()));
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save trusts.yml: " + e.getMessage());
        }
    }

    public boolean add(Player owner, UUID other) {
        boolean added = trusted.computeIfAbsent(owner.getUniqueId(), k -> new LinkedHashSet<>()).add(other);
        if (added) save();
        return added;
    }

    public boolean remove(Player owner, UUID other) {
        Set<UUID> set = trusted.get(owner.getUniqueId());
        if (set == null || !set.remove(other)) return false;
        if (set.isEmpty()) trusted.remove(owner.getUniqueId());
        save();
        return true;
    }

    public Set<UUID> of(UUID owner) {
        return trusted.getOrDefault(owner, Set.of());
    }

    public boolean trusts(Player owner, Entity other) {
        return owner != null && other instanceof Player && of(owner.getUniqueId()).contains(other.getUniqueId());
    }

    public boolean isTarget(Player caster, Entity en) {
        if (!(en instanceof LivingEntity) || en instanceof ArmorStand || en.equals(caster) || en.isDead()) return false;
        if (en instanceof Player p && (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE)) return false;
        return !trusts(caster, en);
    }

    private static UUID uuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

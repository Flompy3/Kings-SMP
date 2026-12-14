package com.kingsssn3;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class RitualEdits {
    private final KingsSSN3 plugin;
    private final File file;
    private YamlConfiguration yml;

    public RitualEdits(KingsSSN3 plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ritual-edits.yml");
        load();
    }

    public void load() {
        yml = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save ritual-edits.yml: " + e.getMessage());
        }
    }

    public Integer minutes(String id) {
        return yml.contains(id + ".minutes") ? yml.getInt(id + ".minutes") : null;
    }

    public void setMinutes(String id, int minutes) {
        yml.set(id + ".minutes", minutes);
        save();
    }

    public List<String> ingredients(String id) {
        return yml.contains(id + ".ingredients") ? yml.getStringList(id + ".ingredients") : null;
    }

    public void setIngredients(String id, List<String> tokens) {
        yml.set(id + ".ingredients", tokens);
        save();
    }

    public List<ItemStack> contents(String id) {
        if (!yml.contains(id + ".contents")) return null;
        List<ItemStack> out = new ArrayList<>();
        for (Object o : yml.getList(id + ".contents", List.of())) if (o instanceof ItemStack i) out.add(i);
        return out;
    }

    public void setContents(String id, List<ItemStack> items) {
        yml.set(id + ".contents", items);
        save();
    }

    public int heartAmount() {
        return Math.max(1, yml.getInt("hearts.amount", 3));
    }

    public void setHeartAmount(int amount) {
        yml.set("hearts.amount", Math.max(1, amount));
        save();
    }

    public Integer rocketInt(String key) {
        return yml.contains("jumbo-rocket." + key) ? yml.getInt("jumbo-rocket." + key) : null;
    }

    public Boolean rocketCraftable() {
        return yml.contains("jumbo-rocket.craftable") ? yml.getBoolean("jumbo-rocket.craftable") : null;
    }

    public Boolean rocketBool(String key) {
        return yml.contains("jumbo-rocket." + key) ? yml.getBoolean("jumbo-rocket." + key) : null;
    }

    public void setRocket(String key, Object value) {
        yml.set("jumbo-rocket." + key, value);
        save();
    }

    public Boolean bool(String path) {
        return yml.contains(path) ? yml.getBoolean(path) : null;
    }

    public void set(String path, Object value) {
        yml.set(path, value);
        save();
    }

    public void clear(String id) {
        yml.set(id, null);
        save();
    }
}

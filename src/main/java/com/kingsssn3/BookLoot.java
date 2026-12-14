package com.kingsssn3;

import org.bukkit.block.data.type.Vault;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public final class BookLoot implements Listener {
    private final KingsSSN3 plugin;

    public BookLoot(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    public static CustomEnchants.Kind kind(String name) {
        if (name == null) return null;
        try {
            return CustomEnchants.Kind.valueOf(name.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_'));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private boolean roll(double chance) {
        return chance > 0 && ThreadLocalRandom.current().nextDouble() < chance;
    }

    private static String table(org.bukkit.loot.LootTable t) {
        if (t == null) return "";
        String k = t.getKey().getKey();
        return t.getKey().getNamespace().equals("minecraft") ? k : t.getKey().toString();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChest(LootGenerateEvent e) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("enchants.loot.enabled", true)) return;
        if (e.getInventoryHolder() == null) return;
        ConfigurationSection sec = cfg.getConfigurationSection("enchants.loot.chests");
        if (sec == null) return;
        String table = table(e.getLootTable());
        List<ItemStack> extra = new ArrayList<>();
        for (String name : sec.getKeys(false)) {
            CustomEnchants.Kind k = kind(name);
            ConfigurationSection one = sec.getConfigurationSection(name);
            if (k == null || one == null) continue;
            if (!one.getStringList("tables").contains(table)) continue;
            if (!roll(one.getDouble("chance", 0))) continue;
            int level = Math.max(1, Math.min(k.max, one.getInt("level", 1)));
            extra.add(plugin.enchants().book(k, level));
        }
        if (extra.isEmpty()) return;
        List<ItemStack> loot = new ArrayList<>(e.getLoot());
        loot.addAll(extra);
        e.setLoot(loot);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVault(BlockDispenseLootEvent e) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("enchants.loot.enabled", true)) return;
        if (!(e.getBlock().getBlockData() instanceof Vault v)) return;
        ConfigurationSection sec = cfg.getConfigurationSection(v.isOminous() ? "enchants.loot.ominous-vault" : "enchants.loot.vault");
        if (sec == null) return;
        List<ItemStack> extra = new ArrayList<>();
        for (String name : sec.getKeys(false)) {
            CustomEnchants.Kind k = kind(name);
            if (k == null || !roll(sec.getDouble(name, 0))) continue;
            extra.add(plugin.enchants().book(k, 1));
        }
        if (extra.isEmpty()) return;
        List<ItemStack> loot = new ArrayList<>(e.getDispensedLoot());
        loot.addAll(extra);
        e.setDispensedLoot(loot);
    }
}

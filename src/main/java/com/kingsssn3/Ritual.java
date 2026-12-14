package com.kingsssn3;

import org.bukkit.Location;
import org.bukkit.boss.BossBar;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

public final class Ritual {
    public final RitualRecipe recipe;
    public final UUID starter;
    public final Location spot;
    public final long totalSeconds;
    public final BossBar bar;
    public final List<ItemStack> taken;
    public final boolean admin;
    public final Location table;
    public long remaining;
    public int shown;
    public org.bukkit.entity.ItemDisplay item;
    public org.bukkit.entity.TextDisplay timer;
    public org.bukkit.Color color = org.bukkit.Color.WHITE;

    public Ritual(RitualRecipe recipe, UUID starter, Location spot, Location table, long totalSeconds, BossBar bar, List<ItemStack> taken, boolean admin) {
        this.recipe = recipe;
        this.starter = starter;
        this.spot = spot;
        this.table = table;
        this.totalSeconds = totalSeconds;
        this.remaining = totalSeconds;
        this.bar = bar;
        this.taken = taken;
        this.admin = admin;
    }

    public Location anchor() {
        Location base = table != null ? table : spot;
        return new Location(base.getWorld(), base.getBlockX() + 0.5, base.getBlockY() + 1.6, base.getBlockZ() + 0.5);
    }

    public boolean revealed() {
        return shown >= 3;
    }

    public long elapsedSeconds() {
        return totalSeconds - remaining;
    }

    public double elapsedFraction() {
        return 1.0 - (double) remaining / totalSeconds;
    }
}

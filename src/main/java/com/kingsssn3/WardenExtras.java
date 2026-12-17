package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.type.SculkShrieker;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class WardenExtras implements Listener {
    private final KingsSSN3 plugin;

    public WardenExtras(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    private boolean isWardenWeapon(ItemStack item) {
        Weapon w = plugin.weaponOf(item);
        return w != null && plugin.getConfig().getStringList("abilities.sculk-bloom.weapons").contains(w.id());
    }

    private boolean wields(Player p) {
        return isWardenWeapon(p.getInventory().getItemInMainHand()) || isWardenWeapon(p.getInventory().getItemInOffHand());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDarkness(EntityPotionEffectEvent e) {
        if (!plugin.getConfig().getBoolean("abilities.darkness-immunity.enabled", true)) return;
        if (!(((org.bukkit.event.entity.EntityEvent) e).getEntity() instanceof Player p) || e.getNewEffect() == null) return;
        if (e.getNewEffect().getType().equals(PotionEffectType.DARKNESS) && wields(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent e) {
        clearLater(e.getPlayer());
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        clearLater(e.getPlayer());
    }

    private void clearLater(Player p) {
        if (!plugin.getConfig().getBoolean("abilities.darkness-immunity.enabled", true)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && wields(p)) p.removePotionEffect(PotionEffectType.DARKNESS);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("abilities.sculk-bloom.enabled", true)) return;
        LivingEntity victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || victim instanceof ArmorStand) return;
        if (!isWardenWeapon(killer.getInventory().getItemInMainHand())) return;
        Location origin = victim.getLocation();
        if (WorldGuardHook.denied(plugin, origin)) return;
        bloom(origin, Math.max(1, cfg.getInt("abilities.sculk-bloom.radius", 4)),
                cfg.getDouble("abilities.sculk-bloom.sensor-chance", 0.5),
                cfg.getDouble("abilities.sculk-bloom.shrieker-chance", 0.25),
                cfg.getBoolean("abilities.sculk-bloom.shrieker-can-summon", true));
    }

    private void bloom(Location origin, int radius, double sensorChance, double shriekerChance, boolean summon) {
        World world = origin.getWorld();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Block centre = origin.getBlock();
        List<Block> found = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > radius + 0.5) continue;
                if (dist > 1 && rng.nextDouble() > 1 - dist / (radius + 1)) continue;
                for (int dy = 2; dy >= -3; dy--) {
                    Block b = centre.getRelative(dx, dy, dz);
                    if (convertible(b) && b.getRelative(BlockFace.UP).isPassable()) {
                        found.add(b);
                        break;
                    }
                }
            }
        }
        if (found.isEmpty()) return;
        found.sort(Comparator.comparingDouble(b -> b.getLocation().distanceSquared(origin)));
        world.playSound(origin, Sound.BLOCK_SCULK_CATALYST_BLOOM, 1f, 1f);
        world.spawnParticle(Particle.SCULK_SOUL, origin.clone().add(0, 0.5, 0), 6, 0.3, 0.3, 0.3, 0.05);
        new BukkitRunnable() {
            private int next;

            @Override
            public void run() {
                for (int done = 0; done < 4 && next < found.size(); next++) {
                    Block b = found.get(next);
                    if (!convertible(b)) continue;
                    b.setType(Material.SCULK);
                    world.playSound(b.getLocation(), Sound.BLOCK_SCULK_SPREAD, 0.6f, 1f);
                    world.spawnParticle(Particle.SCULK_CHARGE_POP, b.getLocation().add(0.5, 1.05, 0.5), 2, 0.25, 0, 0.25, 0);
                    done++;
                }
                if (next < found.size()) return;
                cancel();
                List<Block> tops = new ArrayList<>(found);
                Collections.shuffle(tops);
                if (rng.nextDouble() < sensorChance) placeOn(tops, Material.SCULK_SENSOR, summon);
                if (rng.nextDouble() < shriekerChance) placeOn(tops, Material.SCULK_SHRIEKER, summon);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private static boolean convertible(Block b) {
        Material m = b.getType();
        if (!m.isSolid() || !m.isOccluding() || m == Material.SCULK || m == Material.SCULK_CATALYST) return false;
        if (m.getHardness() < 0) return false;
        return !(b.getState() instanceof TileState);
    }

    private static void placeOn(List<Block> tops, Material type, boolean summon) {
        for (Block base : tops) {
            if (base.getType() != Material.SCULK) continue;
            Block above = base.getRelative(BlockFace.UP);
            if (!above.getType().isAir()) continue;
            above.setType(type);
            if (above.getBlockData() instanceof SculkShrieker shrieker) {
                shrieker.setCanSummon(summon);
                above.setBlockData(shrieker);
            }
            above.getWorld().playSound(above.getLocation(), Sound.BLOCK_SCULK_CATALYST_BLOOM, 1f, 1.2f);
            return;
        }
    }
}

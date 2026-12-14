package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class RitualBooks implements Listener {
    private static final double HEIGHT = 1.35;
    private static final float SCALE = 0.5f;
    private static final int STEP_TICKS = 20;
    private static final int CHECK_TICKS = 4;

    private final KingsSSN3 plugin;
    private final RitualMenu menu;
    private final Set<ItemDisplay> books = new HashSet<>();
    private final Map<UUID, Set<UUID>> seen = new HashMap<>();
    private BukkitTask task;
    private int step;
    private int ticks;

    public RitualBooks(KingsSSN3 plugin, RitualMenu menu) {
        this.plugin = plugin;
        this.menu = menu;
    }

    private NamespacedKey key() {
        return plugin.key("ritual_book");
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("ritual-book.enabled", true);
    }

    private static String tag(Location table) {
        return table.getWorld().getName() + "," + table.getBlockX() + "," + table.getBlockY() + "," + table.getBlockZ();
    }

    private String tagOf(Entity e) {
        return e.getPersistentDataContainer().get(key(), PersistentDataType.STRING);
    }

    private Block tableOf(Entity e) {
        String t = tagOf(e);
        if (t == null) return null;
        String[] parts = t.split(",");
        if (parts.length < 4) return null;
        World w = Bukkit.getWorld(parts[0]);
        if (w == null) return null;
        try {
            return w.getBlockAt(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private List<Entity> partsAt(Location table) {
        String t = tag(table);
        Location c = table.clone().add(0.5, HEIGHT, 0.5);
        List<Entity> out = new ArrayList<>();
        for (Entity e : c.getWorld().getNearbyEntities(c, 1, 1.5, 1)) {
            if (t.equals(tagOf(e))) out.add(e);
        }
        return out;
    }

    private ItemStack bookItem() {
        Material m = Material.matchMaterial(plugin.getConfig().getString("ritual-book.item", "ENCHANTED_BOOK"));
        return new ItemStack(m == null || !m.isItem() || m.isAir() ? Material.ENCHANTED_BOOK : m);
    }

    private Transformation pose(int phase) {
        float yaw = (float) Math.toRadians(phase * 90.0);
        float bob = (float) (Math.sin(phase * Math.PI / 2) * 0.06);
        Quaternionf left = new Quaternionf().rotateY(yaw).rotateX((float) Math.toRadians(-18));
        return new Transformation(new Vector3f(0, bob, 0), left, new Vector3f(SCALE, SCALE, SCALE), new Quaternionf());
    }

    public void spawn(Location table) {
        if (!enabled()) return;
        Block b = table.getBlock();
        if (b.getType() != Material.CRAFTING_TABLE) return;
        Location base = b.getLocation();
        if (!partsAt(base).isEmpty()) return;
        String t = tag(base);
        World w = base.getWorld();
        ItemDisplay d = w.spawn(base.clone().add(0.5, HEIGHT, 0.5), ItemDisplay.class, it -> {
            it.setItemStack(bookItem());
            it.setVisibleByDefault(false);
            it.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            it.setBillboard(Display.Billboard.FIXED);
            it.setBrightness(new Display.Brightness(12, 12));
            it.setTransformation(pose(step));
            it.getPersistentDataContainer().set(key(), PersistentDataType.STRING, t);
        });
        w.spawn(base.clone().add(0.5, HEIGHT - 0.3, 0.5), Interaction.class, it -> {
            it.setInteractionWidth(0.6f);
            it.setInteractionHeight(0.6f);
            it.setResponsive(true);
            it.getPersistentDataContainer().set(key(), PersistentDataType.STRING, t);
        });
        books.add(d);
    }

    public void remove(Location table) {
        for (Entity e : partsAt(table.getBlock().getLocation())) {
            books.remove(e);
            e.remove();
        }
    }

    private void track(Entity e) {
        if (!(e instanceof ItemDisplay d) || tagOf(d) == null) return;
        books.add(d);
    }

    public void start() {
        for (World w : Bukkit.getWorlds()) {
            for (ItemDisplay d : w.getEntitiesByClass(ItemDisplay.class)) track(d);
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, CHECK_TICKS, CHECK_TICKS);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
        books.clear();
        seen.clear();
    }

    private double showDistance() {
        return Math.max(1, plugin.getConfig().getDouble("ritual-book.show-distance", 8));
    }

    private Set<String> tablesInUse() {
        Set<String> out = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Location t = RitualMenu.viewingTable(p);
            if (t != null && t.getWorld() != null) out.add(tag(t.getBlock().getLocation()));
        }
        return out;
    }

    private void tick() {
        ticks++;
        boolean animate = ticks % (STEP_TICKS / CHECK_TICKS) == 0;
        if (animate) step = (step + 1) % 4;
        boolean on = enabled();
        double range = showDistance();
        double rangeSq = range * range;
        Set<String> inUse = tablesInUse();
        for (ItemDisplay d : new ArrayList<>(books)) {
            if (!d.isValid()) {
                books.remove(d);
                seen.remove(d.getUniqueId());
                continue;
            }
            Block table = tableOf(d);
            if (!on || table == null || table.getType() != Material.CRAFTING_TABLE) {
                for (Entity e : partsAt(d.getLocation().clone().subtract(0.5, HEIGHT, 0.5))) e.remove();
                d.remove();
                books.remove(d);
                seen.remove(d.getUniqueId());
                continue;
            }
            if (d.isVisibleByDefault()) d.setVisibleByDefault(false);
            if (d.getItemStack() == null || d.getItemStack().getType().isAir()) d.setItemStack(bookItem());
            boolean busy = plugin.rituals().isRitualTable(table) || inUse.contains(tagOf(d));
            Set<UUID> viewers = seen.computeIfAbsent(d.getUniqueId(), k -> new HashSet<>());
            Set<UUID> near = new HashSet<>();
            if (!busy) {
                for (Player p : d.getWorld().getPlayers()) {
                    if (p.getLocation().distanceSquared(d.getLocation()) <= rangeSq) near.add(p.getUniqueId());
                }
            }
            for (UUID id : new ArrayList<>(viewers)) {
                if (near.contains(id)) continue;
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.hideEntity(plugin, d);
                viewers.remove(id);
            }
            for (UUID id : near) {
                if (viewers.add(id)) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) p.showEntity(plugin, d);
                }
            }
            if (near.isEmpty() || !animate) continue;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(STEP_TICKS);
            d.setTransformation(pose(step));
            Location at = d.getLocation().add(0, 0.2, 0);
            for (UUID id : near) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.spawnParticle(Particle.ENCHANT, at, 6, 0.25, 0.2, 0.25, 0.4);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        for (Set<UUID> viewers : seen.values()) viewers.remove(id);
    }

    public boolean visibleTo(Player p, Block table) {
        if (plugin.rituals().isRitualTable(table) || tablesInUse().contains(tag(table.getLocation()))) return false;
        Location c = table.getLocation().add(0.5, HEIGHT, 0.5);
        return p.getWorld() == c.getWorld() && p.getLocation().distanceSquared(c) <= showDistance() * showDistance();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e.getBlockPlaced().getType() == Material.CRAFTING_TABLE) spawn(e.getBlockPlaced().getLocation());
    }

    @EventHandler
    public void onLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) track(en);
    }

    @EventHandler(ignoreCancelled = true)
    public void onUse(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Interaction ix) || tagOf(ix) == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Block table = tableOf(ix);
        if (!enabled() || table == null || table.getType() != Material.CRAFTING_TABLE) return;
        if (!visibleTo(p, table)) return;
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.1f);
        menu.open(p, table.getLocation());
    }

    @EventHandler
    public void onHit(EntityDamageByEntityEvent e) {
        if (e.getEntity() instanceof Interaction ix && tagOf(ix) != null) e.setCancelled(true);
    }
}

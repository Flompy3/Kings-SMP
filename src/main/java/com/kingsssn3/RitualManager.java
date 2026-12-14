package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RitualManager {
    private final KingsSSN3 plugin;
    private final Map<String, Ritual> active = new HashMap<>();
    private final Set<String> crafted = new HashSet<>();
    private final Set<String> released = new HashSet<>();
    private final File dataFile;
    private BukkitTask task;

    public RitualManager(KingsSSN3 plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        crafted.addAll(yml.getStringList("crafted"));
        released.addAll(yml.getStringList("released"));
    }

    public void start() {
        loadActive();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        visualTask = Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 1L, 1L);
    }

    public void shutdown() {
        if (task != null) task.cancel();
        if (visualTask != null) visualTask.cancel();
        saveActive();
        for (Ritual r : active.values()) {
            r.bar.removeAll();
            clearVisuals(r);
        }
        active.clear();
        save();
    }

    private File activeFile() {
        return new File(plugin.getDataFolder(), "active-rituals.yml");
    }

    private void saveActive() {
        YamlConfiguration yml = new YamlConfiguration();
        int i = 0;
        for (Ritual r : active.values()) {
            String path = "ritual" + i++ + ".";
            yml.set(path + "id", r.recipe.id());
            yml.set(path + "starter", r.starter.toString());
            yml.set(path + "world", r.spot.getWorld().getName());
            yml.set(path + "x", r.spot.getX());
            yml.set(path + "y", r.spot.getY());
            yml.set(path + "z", r.spot.getZ());
            yml.set(path + "table", r.table != null);
            yml.set(path + "total", r.totalSeconds);
            yml.set(path + "remaining", r.remaining);
            yml.set(path + "shown", r.shown);
            yml.set(path + "admin", r.admin);
            yml.set(path + "taken", r.taken);
        }
        try {
            yml.save(activeFile());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save active-rituals.yml: " + e.getMessage());
        }
    }

    private void loadActive() {
        File file = activeFile();
        if (!file.isFile()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String key : yml.getKeys(false)) {
            org.bukkit.configuration.ConfigurationSection s = yml.getConfigurationSection(key);
            if (s == null) continue;
            String id = s.getString("id", "");
            RitualRecipe recipe = id.equals("hearts") ? plugin.heartRecipe() : plugin.recipes().get(id);
            World world = Bukkit.getWorld(s.getString("world", ""));
            if (recipe == null || world == null || active.containsKey(id)) {
                plugin.getLogger().warning("Could not restore ritual '" + id + "' (unknown ritual, missing world or duplicate).");
                continue;
            }
            java.util.UUID starter;
            try {
                starter = java.util.UUID.fromString(s.getString("starter", ""));
            } catch (IllegalArgumentException e) {
                continue;
            }
            Location spot = new Location(world, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"));
            Location table = s.getBoolean("table") ? spot.getBlock().getLocation() : null;
            List<ItemStack> taken = new ArrayList<>();
            for (Object o : s.getList("taken", List.of())) if (o instanceof ItemStack is) taken.add(is);
            BossBar bar = Bukkit.createBossBar(recipe.displayName(), BarColor.PURPLE, BarStyle.SOLID);
            Ritual r = new Ritual(recipe, starter, spot, table, Math.max(1, s.getLong("total", 1)), bar, taken, s.getBoolean("admin"));
            r.remaining = Math.max(1, s.getLong("remaining", 1));
            r.shown = Math.max(0, Math.min(3, s.getInt("shown")));
            r.color = firstColor(recipe.displayName());
            active.put(id, r);
            for (Player o : Bukkit.getOnlinePlayers()) bar.addPlayer(o);
            updateBar(r);
            plugin.getLogger().info("Restored ritual '" + id + "' with " + clock(r.remaining) + " left.");
        }
        saveActive();
    }

    private BukkitTask visualTask;
    private long frame;

    private void animate() {
        frame++;
        for (Ritual r : active.values()) {
            Location at = r.anchor();
            if (at.getWorld() == null || !at.isChunkLoaded()) {
                clearVisuals(r);
                continue;
            }
            if (r.item == null || !r.item.isValid()) {
                ItemStack shown = r.recipe.result().get();
                r.item = at.getWorld().spawn(at, ItemDisplay.class, d -> {
                    d.setItemStack(shown);
                    d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GROUND);
                    d.setPersistent(false);
                    d.setInterpolationDuration(2);
                });
            }
            if (r.timer == null || !r.timer.isValid()) {
                r.timer = at.getWorld().spawn(at.clone().add(0, 0.9, 0), TextDisplay.class, d -> {
                    d.setBillboard(Display.Billboard.CENTER);
                    d.setPersistent(false);
                    d.text(timerText(r));
                });
            }
            if (frame % 2 == 0) {
                float angle = (float) Math.toRadians(frame * 4.0);
                float bob = (float) (Math.sin(frame / 10.0) * 0.1);
                r.item.setInterpolationDelay(0);
                r.item.setTransformation(new Transformation(new Vector3f(0, bob, 0), new AxisAngle4f(angle, 0, 1, 0),
                        new Vector3f(1, 1, 1), new AxisAngle4f()));
                Particle.DustOptions dust = new Particle.DustOptions(r.color, 1.0f);
                Location centre = at.clone().add(0, 0.15, 0);
                for (int arm = 0; arm < 3; arm++) {
                    double a = Math.toRadians(frame * 9.0) + arm * Math.PI * 2 / 3;
                    at.getWorld().spawnParticle(Particle.DUST, centre.clone().add(Math.cos(a) * 0.8, 0, Math.sin(a) * 0.8), 1, 0, 0, 0, 0, dust);
                }
            }
            if (frame % 20 == 0) r.timer.text(timerText(r));
        }
    }

    private static net.kyori.adventure.text.Component timerText(Ritual r) {
        return net.kyori.adventure.text.Component.text(clock(Math.max(0, r.remaining)))
                .decorate(net.kyori.adventure.text.format.TextDecoration.BOLD);
    }

    private static void clearVisuals(Ritual r) {
        if (r.item != null) r.item.remove();
        if (r.timer != null) r.timer.remove();
        r.item = null;
        r.timer = null;
    }

    private static org.bukkit.Color firstColor(String legacy) {
        net.kyori.adventure.text.format.TextColor c = colorOf(
                net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(legacy));
        return c == null ? org.bukkit.Color.WHITE : org.bukkit.Color.fromRGB(c.value());
    }

    private static net.kyori.adventure.text.format.TextColor colorOf(net.kyori.adventure.text.Component c) {
        if (c.color() != null) return c.color();
        for (net.kyori.adventure.text.Component child : c.children()) {
            net.kyori.adventure.text.format.TextColor found = colorOf(child);
            if (found != null) return found;
        }
        return null;
    }

    public boolean isCrafted(String id) { return crafted.contains(id); }
    public Ritual activeFor(String id) { return active.get(id); }
    public Map<String, Ritual> active() { return active; }

    public void markCrafted(String id) { crafted.add(id); save(); }
    public void reset(String id) { crafted.remove(id); save(); }

    public boolean isReleased(String id) { return released.contains(id); }
    public boolean release(String id) { boolean added = released.add(id); save(); return added; }
    public boolean unrelease(String id) { boolean removed = released.remove(id); save(); return removed; }

    public String status(RitualRecipe r) {
        if (!isReleased(r.id())) return "&8Not released";
        if (active.containsKey(r.id())) return "&eRitual in progress";
        if (r.once() && isCrafted(r.id())) return "&cClaimed";
        return "&aAvailable";
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        yml.set("crafted", new ArrayList<>(crafted));
        yml.set("released", new ArrayList<>(released));
        try {
            yml.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save data.yml: " + e.getMessage());
        }
    }

    public String begin(Player p, RitualRecipe r) {
        return begin(p, r, null);
    }

    public String begin(Player p, RitualRecipe r, Location table) {
        String problem = problem(p, r);
        if (problem != null) return problem;
        Location usable = usableTable(table);
        if (table != null && usable == null) return "That crafting table can't be used for a ritual right now.";
        List<ItemStack> taken = new ArrayList<>();
        for (RitualRecipe.Ingredient ing : r.ingredients()) take(p, ing, taken);
        launch(r, p, usable != null ? usable : p.getLocation().clone(), usable, r.seconds(), taken, false);
        return null;
    }

    private Location usableTable(Location table) {
        if (table == null || table.getWorld() == null) return null;
        Block b = table.getBlock();
        if (b.getType() != Material.CRAFTING_TABLE || isRitualTable(b)) return null;
        return b.getLocation();
    }

    public boolean isRitualTable(Block b) {
        for (Ritual r : active.values()) {
            if (r.table != null && r.table.getWorld() == b.getWorld() && r.table.getBlockX() == b.getX()
                    && r.table.getBlockY() == b.getY() && r.table.getBlockZ() == b.getZ()) return true;
        }
        return false;
    }

    public String problem(Player p, RitualRecipe r) {
        if (!isReleased(r.id())) return "That ritual has not been released yet.";
        if (r.once() && isCrafted(r.id())) return "That ritual has already been completed.";
        if (active.containsKey(r.id())) return "That ritual is already underway.";
        for (Ritual a : active.values()) if (!a.admin && a.starter.equals(p.getUniqueId())) return "You are already performing a ritual.";
        World world = p.getWorld();
        if (r.dimension() != null && world.getEnvironment() != r.dimension()) {
            return "This ritual must be performed in " + RitualRecipe.dimensionName(r.dimension()) + ".";
        }
        int limit = plugin.getConfig().getInt("ritual.max-distance-from-spawn", 2000);
        if (limit > 0 && world.getEnvironment() == World.Environment.NORMAL) {
            Location spawn = world.getSpawnLocation();
            double dx = p.getLocation().getX() - spawn.getX();
            double dz = p.getLocation().getZ() - spawn.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > limit) return "Rituals must be performed within " + limit + " blocks of spawn.";
        }
        for (RitualRecipe.Ingredient ing : r.ingredients()) {
            if (count(p, ing) < ing.amount()) return "Missing: " + ing.describe();
        }
        return null;
    }

    public String adminStart(Player p, RitualRecipe r, long secs) {
        if (active.containsKey(r.id())) return "That ritual is already underway.";
        Location table = usableTable(p.getTargetBlockExact(6) == null ? null : p.getTargetBlockExact(6).getLocation());
        launch(r, p, table != null ? table : p.getLocation().getBlock().getLocation(), table, Math.max(1, secs), new ArrayList<>(), true);
        return null;
    }

    private void launch(RitualRecipe r, Player p, Location spot, Location table, long secs, List<ItemStack> taken, boolean admin) {
        BossBar bar = Bukkit.createBossBar(r.displayName(), BarColor.PURPLE, BarStyle.SOLID);
        Ritual ritual = new Ritual(r, p.getUniqueId(), spot, table, secs, bar, taken, admin);
        ritual.color = firstColor(r.displayName());
        active.put(r.id(), ritual);
        saveActive();
        for (Player o : Bukkit.getOnlinePlayers()) bar.addPlayer(o);
        updateBar(ritual);
        announce(ritual);
        for (Player o : Bukkit.getOnlinePlayers()) o.playSound(o.getLocation(), Sound.EVENT_RAID_HORN, 0.8f, 1f);
        spot.getWorld().strikeLightningEffect(spot.clone().add(0.5, 1, 0.5));
    }

    private static final int[] REVEAL_ORDER = {1, 0, 2};

    private static boolean isShown(Ritual r, int axis) {
        for (int i = 0; i < Math.min(r.shown, REVEAL_ORDER.length); i++) if (REVEAL_ORDER[i] == axis) return true;
        return false;
    }

    private static int axis(Location l, int axis) {
        return axis == 0 ? l.getBlockX() : axis == 1 ? l.getBlockY() : l.getBlockZ();
    }

    private static String tag(RitualRecipe recipe) {
        return Weapon.color("&7<") + recipe.displayName().replace("§l", "").replace("§L", "") + Weapon.color("&7> ");
    }

    private void say(RitualRecipe recipe, String text) {
        Bukkit.broadcastMessage(tag(recipe) + Weapon.color(text));
    }

    private void announce(Ritual r) {
        List<String> parts = new ArrayList<>();
        for (int a = 0; a < 3; a++) {
            String n = String.valueOf(axis(r.spot, a));
            parts.add(isShown(r, a) ? "&a" + n : "&a&k" + n + "&r&a");
        }
        say(r.recipe, "&aA mythic ritual has started. The coordinates will slowly reveal themselves: " + String.join(", ", parts));
    }

    public boolean reveal(Ritual r) {
        if (r.revealed()) return false;
        r.shown = 3;
        saveActive();
        announce(r);
        updateBar(r);
        return true;
    }

    private static String coords(Location l) {
        return l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ();
    }

    private static String clock(long secs) {
        return String.format("%d:%02d", secs / 60, secs % 60);
    }

    private void updateBar(Ritual r) {
        List<String> parts = new ArrayList<>();
        for (int a = 0; a < 3; a++) parts.add(isShown(r, a) ? String.valueOf(axis(r.spot, a)) : "?");
        String where = String.join(" ", parts);
        r.bar.setProgress(Math.max(0, Math.min(1, 1.0 - r.elapsedFraction())));
        r.bar.setTitle(r.recipe.displayName() + Weapon.color("&r Ritual  " + clock(Math.max(0, r.remaining)) + "  |  " + where));
    }

    private void tick() {
        long every = Math.max(1, plugin.getConfig().getLong("ritual.reveal-every-seconds", 60));
        for (Ritual r : new ArrayList<>(active.values())) {
            r.remaining--;
            int due = (int) Math.min(3, r.elapsedSeconds() / every);
            if (due > r.shown && r.remaining > 0) {
                r.shown = due;
                saveActive();
                announce(r);
            }
            updateBar(r);
            for (Player o : Bukkit.getOnlinePlayers()) if (!r.bar.getPlayers().contains(o)) r.bar.addPlayer(o);
            if (r.remaining <= 0) complete(r);
        }
        if (!active.isEmpty() && ++saveCounter % 15 == 0) saveActive();
    }

    private long saveCounter;

    private void complete(Ritual r) {
        active.remove(r.recipe.id());
        saveActive();
        r.bar.removeAll();
        clearVisuals(r);
        if (r.recipe.once() && !r.admin) markCrafted(r.recipe.id());
        ItemStack result = r.recipe.result().get();
        Location base = r.table != null ? r.table : r.spot;
        Location drop = new Location(base.getWorld(), base.getBlockX() + 0.5, base.getBlockY() + 1.2, base.getBlockZ() + 0.5);
        var item = drop.getWorld().dropItem(drop, result);
        item.setVelocity(new org.bukkit.util.Vector());
        item.setUnlimitedLifetime(true);
        drop.getWorld().strikeLightningEffect(drop);
        say(r.recipe, "&aThe mythic ritual has completed! It dropped at " + coords(base) + ".");
        for (Player o : Bukkit.getOnlinePlayers()) o.playSound(o.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
    }

    public void give(Player p, Weapon w) {
        giveItem(p, w.createItem(plugin));
    }

    public void giveItem(Player p, ItemStack item) {
        p.getInventory().addItem(item).values().forEach(i -> {
            var drop = p.getWorld().dropItem(p.getLocation(), i);
            drop.setUnlimitedLifetime(true);
        });
    }

    public void fail(Ritual r, String reason, boolean dropIngredients) {
        active.remove(r.recipe.id());
        saveActive();
        r.bar.removeAll();
        clearVisuals(r);
        Player p = Bukkit.getPlayer(r.starter);
        for (ItemStack i : r.taken) {
            if (dropIngredients || p == null) {
                r.spot.getWorld().dropItemNaturally(r.spot, i);
            } else {
                p.getInventory().addItem(i).values().forEach(x -> p.getWorld().dropItemNaturally(p.getLocation(), x));
            }
        }
        say(r.recipe, "&cThe mythic ritual has failed: " + reason + ".");
    }

    public Ritual ritualOf(Player p) {
        for (Ritual r : active.values()) if (!r.admin && r.starter.equals(p.getUniqueId())) return r;
        return null;
    }

    private boolean matches(ItemStack i, RitualRecipe.Ingredient ing) {
        if (i == null || i.getType().isAir()) return false;
        return switch (ing.kind()) {
            case HEART -> plugin.hearts().isHeart(i);
            case MALK -> plugin.buckets().typeOf(i) == Buckets.Type.MALK;
            case ANY_SHERD -> plain(i) && Tag.ITEMS_DECORATED_POT_SHERDS.isTagged(i.getType());
            case ITEM -> plain(i) && i.getType() == ing.material();
        };
    }

    private boolean plain(ItemStack i) {
        return i.getEnchantments().isEmpty() && plugin.weaponOf(i) == null
                && !plugin.hearts().isHeart(i) && plugin.buckets().typeOf(i) == null;
    }

    private int units(ItemStack i, RitualRecipe.Ingredient ing) {
        return ing.kind() == RitualRecipe.Kind.MALK ? 1 : i.getAmount();
    }

    public int count(Player p, RitualRecipe.Ingredient ing) {
        int n = 0;
        for (ItemStack i : p.getInventory().getStorageContents()) if (matches(i, ing)) n += units(i, ing);
        return n;
    }

    private void take(Player p, RitualRecipe.Ingredient ing, List<ItemStack> taken) {
        ItemStack[] contents = p.getInventory().getStorageContents();
        int left = ing.amount();
        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack i = contents[slot];
            if (!matches(i, ing)) continue;
            if (ing.kind() == RitualRecipe.Kind.MALK) {
                taken.add(i.clone());
                p.getInventory().setItem(slot, null);
                left--;
                continue;
            }
            int t = Math.min(left, i.getAmount());
            ItemStack part = i.clone();
            part.setAmount(t);
            taken.add(part);
            i.setAmount(i.getAmount() - t);
            p.getInventory().setItem(slot, i.getAmount() <= 0 ? null : i);
            left -= t;
        }
    }
}

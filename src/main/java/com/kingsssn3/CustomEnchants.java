package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.inventory.ItemRarity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class CustomEnchants implements Listener {
    public enum Kind {
        PHOTOSYNTHESIS("Photosynthesis", 1),
        TRISHOT("Trishot", 1),
        GRAVITY("Gravity", 3),
        TNT_SHOT("TNT Shot", 1);

        public final String title;
        public final int max;

        Kind(String title, int max) {
            this.title = title;
            this.max = max;
        }

        public boolean appliesTo(Material m) {
            if (m == Material.ENCHANTED_BOOK) return true;
            String n = m.name();
            return switch (this) {
                case PHOTOSYNTHESIS -> n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS");
                case TRISHOT -> m == Material.BOW;
                case GRAVITY -> m == Material.CROSSBOW;
                case TNT_SHOT -> m == Material.BOW || m == Material.CROSSBOW;
            };
        }

        public List<Enchantment> conflicts() {
            return switch (this) {
                case GRAVITY -> List.of(Enchantment.MULTISHOT, Enchantment.QUICK_CHARGE);
                case TNT_SHOT -> List.of(Enchantment.QUICK_CHARGE);
                default -> List.of();
            };
        }

        public String label(int level) {
            return max == 1 ? title : title + " " + roman(level);
        }
    }

    private final KingsSSN3 plugin;
    private BukkitTask sunTask;

    public CustomEnchants(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        sunTask = Bukkit.getScheduler().runTaskTimer(plugin, this::photosynthesis, 60L, 60L);
    }

    public void stop() {
        if (sunTask != null) sunTask.cancel();
        sunTask = null;
    }

    private NamespacedKey key(Kind k) {
        return plugin.key("ench_" + k.name().toLowerCase());
    }

    private NamespacedKey linesKey() {
        return plugin.key("ench_lines");
    }

    private NamespacedKey rarityKey() {
        return plugin.key("ench_rarity");
    }

    private NamespacedKey gravityKey() {
        return plugin.key("gravity_arrow");
    }

    public int level(ItemStack item, Kind k) {
        if (item == null || !item.hasItemMeta()) return 0;
        return item.getItemMeta().getPersistentDataContainer().getOrDefault(key(k), PersistentDataType.INTEGER, 0);
    }

    public Map<Kind, Integer> all(ItemStack item) {
        Map<Kind, Integer> out = new EnumMap<>(Kind.class);
        for (Kind k : Kind.values()) {
            int l = level(item, k);
            if (l > 0) out.put(k, l);
        }
        return out;
    }

    public ItemStack apply(ItemStack item, Map<Kind, Integer> levels) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        int old = pdc.getOrDefault(linesKey(), PersistentDataType.INTEGER, 0);
        for (int i = 0; i < old && !lore.isEmpty(); i++) lore.remove(0);
        List<String> lines = new ArrayList<>();
        for (Kind k : Kind.values()) {
            int l = Math.min(k.max, levels.getOrDefault(k, 0));
            if (l > 0) {
                pdc.set(key(k), PersistentDataType.INTEGER, l);
                lines.add(Weapon.color("&7" + k.label(l)));
            } else {
                pdc.remove(key(k));
            }
        }
        lore.addAll(0, lines);
        if (lines.isEmpty()) pdc.remove(linesKey());
        else pdc.set(linesKey(), PersistentDataType.INTEGER, lines.size());
        meta.setLore(lore.isEmpty() ? null : lore);
        meta.setEnchantmentGlintOverride(lines.isEmpty() ? null : true);
        if (!lines.isEmpty() && !meta.hasRarity() && item.getType() != Material.ENCHANTED_BOOK) {
            meta.setRarity(ItemRarity.RARE);
            pdc.set(rarityKey(), PersistentDataType.BYTE, (byte) 1);
        } else if (lines.isEmpty() && pdc.has(rarityKey(), PersistentDataType.BYTE)) {
            meta.setRarity(null);
            pdc.remove(rarityKey());
        }
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack book(Kind k, int level) {
        Map<Kind, Integer> one = new EnumMap<>(Kind.class);
        one.put(k, level);
        return apply(new ItemStack(Material.ENCHANTED_BOOK), one);
    }

    public List<ItemStack> allBooks() {
        List<ItemStack> out = new ArrayList<>();
        for (Kind k : Kind.values()) for (int l = 1; l <= k.max; l++) out.add(book(k, l));
        return out;
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent e) {
        ItemStack first = e.getInventory().getFirstItem();
        ItemStack second = e.getInventory().getSecondItem();
        if (first == null || first.getType().isAir()) return;
        ItemStack vanilla = e.getResult();
        if (vanilla != null && !vanilla.getType().isAir()) {
            for (Kind k : all(first).keySet()) {
                for (Enchantment c : k.conflicts()) {
                    if (vanilla.containsEnchantment(c)) {
                        e.setResult(null);
                        return;
                    }
                }
            }
        }
        if (second == null || second.getType().isAir()) return;
        Map<Kind, Integer> incoming = all(second);
        if (incoming.isEmpty()) return;
        ItemStack base = vanilla != null && !vanilla.getType().isAir() ? vanilla.clone() : first.clone();
        Map<Kind, Integer> merged = all(first);
        boolean changed = false;
        int cost = 0;
        for (Map.Entry<Kind, Integer> en : incoming.entrySet()) {
            Kind k = en.getKey();
            if (!k.appliesTo(base.getType())) continue;
            if (k.conflicts().stream().anyMatch(base::containsEnchantment)) continue;
            int have = merged.getOrDefault(k, 0);
            int add = en.getValue();
            int result = have == add ? Math.min(k.max, have + 1) : Math.max(have, add);
            if (result == have) continue;
            merged.put(k, result);
            cost += 3 * result;
            changed = true;
        }
        if (!changed) return;
        apply(base, merged);
        AnvilView view = e.getView();
        String rename = view.getRenameText();
        if (rename != null && !rename.isBlank()) {
            ItemMeta meta = base.getItemMeta();
            meta.setDisplayName(rename);
            base.setItemMeta(meta);
        }
        e.setResult(base);
        view.setRepairCost(Math.max(view.getRepairCost(), cost));
    }

    @EventHandler
    public void onGrindstone(PrepareGrindstoneEvent e) {
        ItemStack result = e.getResult();
        if (result == null || all(result).isEmpty()) return;
        ItemStack clean = apply(result.clone(), new EnumMap<>(Kind.class));
        e.setResult(clean.getType() == Material.ENCHANTED_BOOK ? new ItemStack(Material.BOOK) : clean);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p) || !(e.getProjectile() instanceof AbstractArrow arrow)) return;
        ItemStack bow = e.getBow();
        if (bow == null || WorldGuardHook.denied(plugin, p.getLocation())) return;
        boolean tnt = level(bow, Kind.TNT_SHOT) > 0;
        int gravity = bow.getType() == Material.CROSSBOW ? level(bow, Kind.GRAVITY) : 0;
        boolean trishot = bow.getType() == Material.BOW && level(bow, Kind.TRISHOT) > 0;
        if (!tnt && gravity == 0 && !trishot) return;
        Vector velocity = arrow.getVelocity();
        if (gravity > 0) arrow.getPersistentDataContainer().set(gravityKey(), PersistentDataType.INTEGER, gravity);
        if (trishot) {
            double spread = plugin.getConfig().getDouble("enchants.trishot.spread-degrees", 10);
            for (double angle : new double[]{-spread, spread}) {
                Vector side = velocity.clone().rotateAroundY(Math.toRadians(angle));
                if (tnt) {
                    fireball(p, side);
                    continue;
                }
                Arrow copy = p.launchProjectile(Arrow.class, side);
                copy.setCritical(arrow.isCritical());
                copy.setDamage(arrow.getDamage());
                copy.setFireTicks(arrow.getFireTicks());
                copy.setPierceLevel(arrow.getPierceLevel());
                copy.setPickupStatus(AbstractArrow.PickupStatus.CREATIVE_ONLY);
            }
        }
        if (tnt) e.setProjectile(fireball(p, velocity));
    }

    private LargeFireball fireball(Player p, Vector velocity) {
        FileConfiguration cfg = plugin.getConfig();
        double speed = cfg.getDouble("enchants.tnt-shot.speed", 0.6);
        LargeFireball ball = p.launchProjectile(LargeFireball.class, velocity.clone().multiply(speed));
        ball.setYield((float) cfg.getDouble("enchants.tnt-shot.power", 2.0));
        ball.setIsIncendiary(false);
        ball.setAcceleration(velocity.clone().normalize().multiply(0.1 * speed));
        ball.setVelocity(velocity.clone().multiply(speed));
        return ball;
    }

    @EventHandler
    public void onGravityHit(ProjectileHitEvent e) {
        Projectile proj = e.getEntity();
        Integer level = proj.getPersistentDataContainer().get(gravityKey(), PersistentDataType.INTEGER);
        if (level == null) return;
        proj.getPersistentDataContainer().remove(gravityKey());
        if (!(proj.getShooter() instanceof Player shooter) || !shooter.isOnline()) return;
        if (shooter.getGameMode() == GameMode.SPECTATOR) return;
        Location impact = proj.getLocation();
        World world = impact.getWorld();
        if (shooter.getWorld() != world || WorldGuardHook.denied(plugin, impact)) return;
        Entity mover;
        Location destination;
        if (e.getHitEntity() instanceof LivingEntity hit && !hit.equals(shooter)) {
            if (!plugin.trust().isTarget(shooter, hit)) return;
            mover = hit;
            destination = shooter.getLocation();
        } else if (e.getHitBlock() != null) {
            mover = shooter;
            destination = impact;
        } else {
            return;
        }
        double strength = plugin.getConfig().getDouble("enchants.gravity.strength-per-level", 0.4) * level;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!mover.isValid() || mover.getWorld() != destination.getWorld()) return;
            Vector to = destination.toVector().subtract(mover.getLocation().toVector());
            Vector flat = to.clone().setY(0);
            flat = flat.lengthSquared() < 1e-4 ? new Vector() : flat.normalize().multiply(strength);
            mover.setVelocity(flat.setY(0.35 + Math.max(0, to.getY()) * 0.1));
            world.spawnParticle(Particle.ENCHANT, mover.getLocation().add(0, 1, 0), 80, 1.6, 0.6, 1.6, 1);
        });
    }

    private void photosynthesis() {
        int repair = plugin.getConfig().getInt("enchants.photosynthesis.repair", 3);
        for (Player p : Bukkit.getOnlinePlayers()) {
            World w = p.getWorld();
            if (w.getEnvironment() != World.Environment.NORMAL || !w.isDayTime() || w.hasStorm()) continue;
            if (p.getEyeLocation().getBlock().getLightFromSky() < 15) continue;
            for (ItemStack armor : p.getInventory().getArmorContents()) {
                if (level(armor, Kind.PHOTOSYNTHESIS) <= 0) continue;
                if (!(armor.getItemMeta() instanceof Damageable d) || d.getDamage() <= 0) continue;
                d.setDamage(Math.max(0, d.getDamage() - repair));
                armor.setItemMeta(d);
            }
        }
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }
}

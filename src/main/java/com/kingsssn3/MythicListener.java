package com.kingsssn3;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameRules;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.advancement.Advancement;
import org.bukkit.block.data.BlockData;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Warden;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.enchantments.Enchantment;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class MythicListener implements Listener {
    private static final String THROW_META = "mythic_throw";
    private static final String FIRE_META = "mythic_fire";
    private static final double SMASH_FALL = 1.5;
    private static final long KILL_CREDIT_MS = 10_000;
    private static final Map<String, String> ADVANCEMENT_GOALS = Map.of(
            "hot-tourist-destination", "nether/explore_nether",
            "mob-kabob", "adventure/spear_many_mobs");

    private record LastHit(UUID attacker, double fall, long time) {}
    private record BlitzStack(int count, long time) {}

    private final KingsSSN3 plugin;
    private final Map<UUID, Integer> power = new HashMap<>();
    private final Map<UUID, Long> lastUse = new HashMap<>();
    private final Map<UUID, Long> lungeUse = new HashMap<>();
    private final Map<UUID, UUID> lastTarget = new HashMap<>();
    private final Set<UUID> chainArmed = new HashSet<>();
    private final Map<UUID, Long> bloodthirstyUntil = new HashMap<>();
    private final Map<UUID, LastHit> lastHit = new HashMap<>();
    private final Map<UUID, BlitzStack> blitz = new HashMap<>();
    private int abilityDepth;
    private final Set<UUID> tossing = new HashSet<>();
    private final Set<UUID> hud = new HashSet<>();
    private final Map<UUID, Double> charge = new HashMap<>();

    public MythicListener(KingsSSN3 plugin) {
        this.plugin = plugin;
        if (plugin.getConfig().getBoolean("abilities.locator.force-gamerule", true)) {
            for (World world : Bukkit.getWorlds()) {
                if (world.getEnvironment() == World.Environment.NETHER) world.setGameRule(GameRules.LOCATOR_BAR, true);
            }
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickPassives, 20L, 10L);
    }

    private boolean target(Player caster, Entity en) {
        return plugin.trust().isTarget(caster, en) && !WorldGuardHook.denied(plugin, en.getLocation());
    }

    private void updateLocator(Player p) {
        AttributeInstance range = p.getAttribute(Attribute.WAYPOINT_RECEIVE_RANGE);
        if (range == null) return;
        boolean sees = !plugin.getConfig().getBoolean("abilities.locator.hide-for-others", true)
                || (p.getWorld().getEnvironment() == World.Environment.NETHER && carriesLocator(p));
        NamespacedKey key = plugin.key("locator_hidden");
        AttributeModifier current = null;
        for (AttributeModifier m : range.getModifiers()) if (key.equals(m.getKey())) current = m;
        if (sees && current != null) range.removeModifier(current);
        if (!sees && current == null) {
            range.addModifier(new AttributeModifier(key, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
        }
    }

    private boolean carriesLocator(Player p) {
        for (ItemStack i : p.getInventory().getContents()) {
            Weapon w = plugin.weaponOf(i);
            if (w != null && w.unlocked(Weapon.Ability.LOCATOR, MythicState.read(plugin, i.getItemMeta()))) return true;
        }
        return false;
    }

    private void clearLocator(Player p) {
        AttributeInstance range = p.getAttribute(Attribute.WAYPOINT_RECEIVE_RANGE);
        if (range == null) return;
        NamespacedKey key = plugin.key("locator_hidden");
        for (AttributeModifier m : new ArrayList<>(range.getModifiers())) if (key.equals(m.getKey())) range.removeModifier(m);
    }

    private void tickPassives() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            updateLocator(p);
            updateHud(p);
            ItemStack held = p.getInventory().getItemInMainHand();
            Weapon w = plugin.weaponOf(held);
            if (w == null) continue;
            ItemMeta meta = held.getItemMeta();
            MythicState st = MythicState.read(plugin, meta);
            List<String> gained = syncPlayerGoals(p, w, st);
            if (gained.isEmpty() && outdated(meta, w, st)) {
                save(p, held, meta, w, st);
            }
            if (!gained.isEmpty()) {
                save(p, held, meta, w, st);
                String prefix = plugin.getConfig().getString("messages.prefix", "");
                for (String g : gained) p.sendMessage(Weapon.color(prefix + "&aGoal reached: &f" + Weapon.goalText(g)));
                if (w.canUpgrade(plugin, st)) actionBar(p, "&eUpgrade available - sneak + right-click");
            }
            if (w.unlocked(Weapon.Ability.AGILITY, st)) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 30, 1, true, false, true));
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        for (Ritual r : plugin.rituals().active().values()) r.bar.addPlayer(e.getPlayer());
        clearDrain(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        power.remove(id);
        charge.remove(id);
        lastUse.remove(id);
        lungeUse.remove(id);
        lastTarget.remove(id);
        chainArmed.remove(id);
        bloodthirstyUntil.remove(id);
        lastHit.remove(id);
        blitz.remove(id);
        clearLocator(e.getPlayer());
        hud.remove(id);
    }

    public void clearAllDrain() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            clearDrain(p);
            clearLocator(p);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player dead = e.getEntity();
        power.remove(dead.getUniqueId());
        charge.remove(dead.getUniqueId());
        updateHud(dead);
        blitz.remove(dead.getUniqueId());
        clearDrain(dead);

        LastHit hit = lastHit.remove(dead.getUniqueId());
        Player killer = dead.getKiller();
        if (killer != null && !killer.equals(dead) && !plugin.trust().trusts(dead, killer)) {
            creditKill(killer, dead, hit);
        }
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null || e.getEntity() instanceof Player) return;
        if (e.getEntity() instanceof Warden) awardGoal(killer, "warden-kill", "Warden slain");

        ItemStack held = killer.getInventory().getItemInMainHand();
        Weapon w = plugin.weaponOf(held);
        if (w == null) return;
        String type = e.getEntityType().name();
        boolean wanted = w.upgrades().stream().anyMatch(u -> u.mobKills().contains(type));
        if (!wanted) return;
        ItemMeta meta = held.getItemMeta();
        MythicState st = MythicState.read(plugin, meta);
        if (!st.mobsKilled.add(type)) return;
        save(killer, held, meta, w, st);
        killer.sendMessage(Weapon.color(plugin.getConfig().getString("messages.prefix", "") + "&aTarget slain: &f"
                + e.getEntity().getName()));
        if (w.canUpgrade(plugin, st)) actionBar(killer, "&eUpgrade available - sneak + right-click");
    }

    @EventHandler
    public void onDespawn(ItemDespawnEvent e) {
        if (plugin.weaponOf(e.getEntity().getItemStack()) != null) {
            e.setCancelled(true);
            e.getEntity().setTicksLived(1);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Item item && plugin.weaponOf(item.getItemStack()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemBurn(EntityCombustEvent e) {
        if (e.getEntity() instanceof Item item && plugin.weaponOf(item.getItemStack()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onWardenHurt(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Warden) || !(e.getEntity() instanceof Player victim)) return;
        if (victim.getHealth() - e.getFinalDamage() > 0) return;
        if (victim.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING) return;
        awardGoal(victim, "warden-death", "Died to a warden");
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent e) {
        NamespacedKey key = e.getAdvancement().getKey();
        ADVANCEMENT_GOALS.forEach((goal, adv) -> {
            if (key.equals(NamespacedKey.minecraft(adv))) awardGoal(e.getPlayer(), goal, "Advancement complete");
        });
        Weapon w = plugin.weaponOf(e.getPlayer().getInventory().getItemInMainHand());
        if (w == null) return;
        Set<String> custom = new HashSet<>();
        for (Weapon.Upgrade u : w.upgrades()) {
            for (String goal : u.goals()) {
                if (goal.startsWith("advancement:") && key.equals(advancementKey(goal))) custom.add(goal);
            }
        }
        for (String goal : custom) awardGoal(e.getPlayer(), goal, "Advancement complete");
    }

    private List<String> syncPlayerGoals(Player p, Weapon w, MythicState st) {
        Weapon.Upgrade next = w.nextUpgrade(st);
        List<String> gained = new ArrayList<>();
        if (next == null) return gained;
        for (String goal : next.goals()) {
            if (st.goals.contains(goal)) continue;
            boolean met;
            NamespacedKey trim = trimGoal(goal);
            if (trim != null) {
                met = wearsTrim(p, trim);
            } else {
                NamespacedKey ak = advancementKey(goal);
                Advancement a = ak == null ? null : Bukkit.getAdvancement(ak);
                met = a != null && p.getAdvancementProgress(a).isDone();
            }
            if (met && st.goals.add(goal)) gained.add(goal);
        }
        return gained;
    }

    @EventHandler(ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (abilityDepth > 0) return;
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity victim)) return;
        ItemStack held = p.getInventory().getItemInMainHand();
        Weapon w = plugin.weaponOf(held);
        if (w == null) return;
        if (!target(p, victim) || WorldGuardHook.denied(plugin, p.getLocation())) return;
        charge(p, e.getFinalDamage() * chargePerDamage("damage-dealt-per-power", 20));

        double fall = p.getFallDistance();
        if (victim instanceof Player) {
            lastHit.put(victim.getUniqueId(), new LastHit(p.getUniqueId(), fall, System.currentTimeMillis()));
            lastTarget.put(p.getUniqueId(), victim.getUniqueId());
        }
        if (chainArmed.remove(p.getUniqueId())) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && victim.isValid()) chainLightning(p, victim);
            });
        }

        ItemMeta meta = held.getItemMeta();
        MythicState st = MythicState.read(plugin, meta);
        if (w.unlocked(Weapon.Ability.AFLOAT, st)) {
            victim.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION,
                    plugin.getConfig().getInt("abilities.afloat.ticks", 60), 0));
        }
        if (w.lifesteal() > 0) {
            AttributeInstance mine = p.getAttribute(Attribute.MAX_HEALTH);
            if (mine != null) p.setHealth(Math.min(mine.getValue(), p.getHealth() + e.getFinalDamage() * w.lifesteal()));
        }
        if (w.unlocked(Weapon.Ability.VENOM, st)) venomHit(victim);
        if (victim instanceof Player vp && w.unlocked(Weapon.Ability.BLOODTHIRSTY, st)
                && bloodthirstyUntil.getOrDefault(p.getUniqueId(), 0L) > System.currentTimeMillis()) {
            bloodthirstyHit(p, vp);
        }
        int damage = (int) Math.round(e.getFinalDamage());
        if (damage > st.bestHit && damage >= Weapon.overkillDamage(plugin) / 2) {
            st.bestHit = damage;
            save(p, held, meta, w, st);
        }
        if (fall > SMASH_FALL && w.unlocked(Weapon.Ability.BLITZ, st)) blitzSmash(p);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        ItemStack held = p.getInventory().getItemInMainHand();
        Weapon w = plugin.weaponOf(held);
        if (w == null) return;
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && !p.isSneaking() && e.getClickedBlock() != null
                && e.getClickedBlock().getType().isInteractable()) {
            return;
        }

        MythicState st = MythicState.read(plugin, held.getItemMeta());
        if (p.isSneaking()) {
            if (!w.canUpgrade(plugin, st)) return;
            e.setCancelled(true);
            tryUpgrade(p, held, w);
        }
    }

    private boolean vanillaUse(Weapon w) {
        return plugin.getConfig().getBoolean("weapons." + w.id() + ".vanilla-use", false);
    }

    private void usePrimary(Player p, Weapon w, MythicState st) {
        long now = System.currentTimeMillis();
        long cd = plugin.getConfig().getLong("power.cooldown-ticks", 20) * 50;
        if (now - lastUse.getOrDefault(p.getUniqueId(), -100000L) < cd) return;
        Weapon.Ability primary = w.primary(st);
        if (primary == Weapon.Ability.NONE) {
            actionBar(p, w.primaryLater() ? "&7No F ability unlocked yet" : "&7This weapon has no F ability");
            return;
        }
        if (primary.passive) return;
        int have = power.getOrDefault(p.getUniqueId(), 0);
        if (have < w.powerCost()) {
            actionBar(p, "&cNot enough power (" + have + "/" + w.powerCost() + ")");
            return;
        }
        if (!activate(p, w, primary)) return;
        lastUse.put(p.getUniqueId(), now);
        power.put(p.getUniqueId(), have - w.powerCost());
        updateHud(p);
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        ItemStack held = p.getInventory().getItemInMainHand();
        Weapon w = plugin.weaponOf(held);
        if (w == null) return;
        MythicState st = MythicState.read(plugin, held.getItemMeta());
        Weapon.Ability secondary = null;
        for (Weapon.Ability a : List.of(Weapon.Ability.CHAIN_LIGHTNING, Weapon.Ability.PEEKABOO,
                Weapon.Ability.SONIC_BOOM, Weapon.Ability.SWORD_THROW, Weapon.Ability.VINES)) {
            if (w.unlocked(a, st)) {
                secondary = a;
                break;
            }
        }
        e.setCancelled(true);
        if (WorldGuardHook.denied(plugin, p.getLocation())) {
            actionBar(p, "&cAbilities are disabled here");
            return;
        }
        if (!p.isSneaking()) {
            usePrimary(p, w, st);
            return;
        }
        if (secondary == null) {
            actionBar(p, w.secondaryLater() ? "&7No Shift + F ability unlocked yet" : "&7This weapon has no Shift + F ability");
            return;
        }

        FileConfiguration cfg = plugin.getConfig();
        String key = secondary.name().toLowerCase().replace('_', '-');
        int cost = cfg.getInt("abilities." + key + ".cost", secondary == Weapon.Ability.CHAIN_LIGHTNING ? 1 : 3);
        int have = power.getOrDefault(p.getUniqueId(), 0);
        if (secondary == Weapon.Ability.CHAIN_LIGHTNING && chainArmed.contains(p.getUniqueId())) {
            actionBar(p, "&eChain lightning already armed");
            return;
        }
        if (have < cost) {
            actionBar(p, "&cNot enough power (" + have + "/" + cost + ")");
            return;
        }
        boolean used = switch (secondary) {
            case CHAIN_LIGHTNING -> {
                chainArmed.add(p.getUniqueId());
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.4f, 1.6f);
                actionBar(p, "&bChain lightning armed - your next hit strikes");
                yield true;
            }
            case PEEKABOO -> peekaboo(p);
            case SONIC_BOOM -> {
                sonicBoom(p);
                yield true;
            }
            case SWORD_THROW -> {
                swordThrow(p);
                yield true;
            }
            case VINES -> vines(p);
            default -> false;
        };
        if (used) {
            power.put(p.getUniqueId(), have - cost);
            updateHud(p);
        }
    }

    private boolean vines(Player p) {
        FileConfiguration cfg = plugin.getConfig();
        double range = cfg.getDouble("abilities.vines.range", 100);
        LivingEntity target = aimedTarget(p, range, cfg.getDouble("abilities.vines.aim-width", 0.5));
        if (target == null) {
            actionBar(p, "&cNo target in range");
            return false;
        }
        World world = p.getWorld();
        float width = (float) cfg.getDouble("abilities.vines.width", 0.4);
        double speed = cfg.getDouble("abilities.vines.drag-speed", 2.0);
        double stopAt = cfg.getDouble("abilities.vines.stop-distance", 2.0);
        int maxTicks = cfg.getInt("abilities.vines.max-drag-ticks", 60);
        double viewRange = cfg.getDouble("abilities.vines.view-distance", 96);
        ItemStack vineItem = new ItemStack(Material.PAPER);
        ItemMeta vineMeta = vineItem.getItemMeta();
        NamespacedKey beamModel = ModelMigration.model(cfg.getString("abilities.vines.beam-model", "kingsssn3:vine_beam"));
        if (beamModel != null) vineMeta.setItemModel(beamModel);
        vineItem.setItemMeta(vineMeta);
        Map<java.util.UUID, ItemDisplay[]> beams = new HashMap<>();
        world.playSound(p.getLocation(), Sound.ENTITY_WITCH_THROW, 1f, 1f);
        actionBar(p, "&aVines");
        new BukkitRunnable() {
            private int tick;
            private Vector lastFrom = vineFrom(p);
            private Vector lastEye = p.getEyeLocation().toVector();

            private void stop() {
                for (ItemDisplay[] pair : beams.values()) {
                    pair[0].remove();
                    pair[1].remove();
                }
                beams.clear();
                cancel();
            }

            @Override
            public void run() {
                boolean alive = p.isOnline() && !p.isDead() && target.isValid() && !target.isDead()
                        && target.getWorld().equals(world) && p.getWorld().equals(world);
                if (!alive || tick++ >= maxTicks) {
                    stop();
                    return;
                }
                Vector toCaster = p.getLocation().toVector().subtract(target.getLocation().toVector());
                double dist = toCaster.length();
                if (dist <= stopAt) {
                    target.setVelocity(new Vector(0, Math.min(0, target.getVelocity().getY()), 0));
                    stop();
                    return;
                }
                Vector pull = toCaster.multiply(1 / dist).multiply(speed);
                target.setVelocity(pull);
                target.setFallDistance(0f);
                Vector from = vineFrom(p);
                Vector eye = p.getEyeLocation().toVector();
                Vector aheadFrom = from.clone().add(from.clone().subtract(lastFrom));
                Vector aheadEye = eye.clone().add(eye.clone().subtract(lastEye));
                lastFrom = from;
                lastEye = eye;
                Vector to = target.getLocation().toVector().add(new Vector(0, target.getHeight() * 0.5, 0)).add(pull);
                boolean firstShown = tick % 2 == 0;
                double viewSq = viewRange * viewRange;
                java.util.Set<java.util.UUID> present = new java.util.HashSet<>();
                for (Player viewer : world.getPlayers()) {
                    if (viewer.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
                    if (viewer.getLocation().toVector().distanceSquared(aheadFrom) > viewSq) continue;
                    present.add(viewer.getUniqueId());
                    Vector viewerEye = viewer.equals(p) ? aheadEye : viewer.getEyeLocation().toVector();
                    ItemDisplay[] pair = beams.computeIfAbsent(viewer.getUniqueId(), id -> new ItemDisplay[]{
                            spawnVine(viewer, aheadFrom, to, viewerEye, vineItem, width, true),
                            spawnVine(viewer, aheadFrom, to, viewerEye, vineItem, width, false)});
                    ItemDisplay shown = firstShown ? pair[0] : pair[1];
                    ItemDisplay spare = firstShown ? pair[1] : pair[0];
                    if (shown.getItemStack().isEmpty()) shown.setItemStack(vineItem);
                    shown.teleport(aheadFrom.toLocation(world));
                    shown.setInterpolationDelay(0);
                    shown.setInterpolationDuration(1);
                    shown.setTransformation(vineShape(aheadFrom, to, viewerEye, width, true));
                    spare.setItemStack(null);
                    spare.teleport(aheadFrom.toLocation(world));
                    spare.setInterpolationDelay(0);
                    spare.setInterpolationDuration(0);
                    spare.setTransformation(vineShape(aheadFrom, to, viewerEye, width, false));
                }
                beams.entrySet().removeIf(en -> {
                    if (present.contains(en.getKey())) return false;
                    en.getValue()[0].remove();
                    en.getValue()[1].remove();
                    return true;
                });
            }
        }.runTaskTimer(plugin, 0L, 1L);
        return true;
    }

    private static Vector vineFrom(Player p) {
        return p.getLocation().toVector().add(new Vector(0, p.getHeight() - 0.55, 0));
    }

    private ItemDisplay spawnVine(Player viewer, Vector from, Vector to, Vector eye, ItemStack item, float width, boolean visible) {
        ItemDisplay d = viewer.getWorld().spawn(from.toLocation(viewer.getWorld()), ItemDisplay.class, it -> {
            it.setPersistent(false);
            it.setVisibleByDefault(false);
            it.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            it.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            it.setTeleportDuration(1);
            it.setInterpolationDuration(0);
            it.setTransformation(vineShape(from, to, eye, width, false));
            if (visible) it.setItemStack(item);
        });
        viewer.showEntity(plugin, d);
        return d;
    }

    private static Transformation vineShape(Vector from, Vector to, Vector eye, float width, boolean slid) {
        Vector dir = to.clone().subtract(from);
        float length = (float) dir.length();
        Vector3f z = length < 1e-4f ? new Vector3f(0, 0, 1)
                : new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ()).div(length);
        Vector toEye = eye.clone().subtract(from.clone().add(dir.clone().multiply(0.5)));
        Vector3f y = new Vector3f((float) toEye.getX(), (float) toEye.getY(), (float) toEye.getZ());
        y.sub(new Vector3f(z).mul(y.dot(z)));
        if (y.lengthSquared() < 1e-6f) y.set(0, 1, 0).sub(new Vector3f(z).mul(z.y));
        if (y.lengthSquared() < 1e-6f) y.set(1, 0, 0).sub(new Vector3f(z).mul(z.x));
        y.normalize();
        Vector3f x = new Vector3f(y).cross(z);
        Quaternionf facing = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(x, y, z));
        Vector3f shift = new Vector3f(z).mul(length / 2f - (slid ? 0.2f : 0f));
        Quaternionf cross = new Quaternionf().rotationZ((float) Math.toRadians(45)).rotateY((float) Math.PI);
        return new Transformation(shift, facing, new Vector3f(width, width, length), cross);
    }

    private boolean peekaboo(Player p) {
        FileConfiguration cfg = plugin.getConfig();
        double range = cfg.getDouble("abilities.peekaboo.range", 128);
        Player target = null;
        var hit = p.getWorld().rayTraceEntities(p.getEyeLocation(), p.getEyeLocation().getDirection(), range, 1.5,
                en -> en instanceof Player && target(p, en));
        if (hit != null && hit.getHitEntity() instanceof Player seen) target = seen;
        if (target == null && lastTarget.get(p.getUniqueId()) != null) target = Bukkit.getPlayer(lastTarget.get(p.getUniqueId()));
        if (target == null || !target.isOnline() || target.isDead() || !target(p, target) || !target.getWorld().equals(p.getWorld())
                || target.getLocation().distance(p.getLocation()) > range) {
            actionBar(p, "&cNo player in range to teleport above");
            return false;
        }
        Location dest = target.getLocation().add(0, cfg.getDouble("abilities.peekaboo.height", 4), 0);
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.5);
        p.teleport(dest);
        p.getWorld().spawnParticle(Particle.PORTAL, dest.clone().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.5);
        p.getWorld().playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.6f);
        actionBar(p, "&5Peekaboo!");
        return true;
    }

    private void swordThrow(Player p) {
        FileConfiguration cfg = plugin.getConfig();
        double range = cfg.getDouble("abilities.sword-throw.range", 30);
        double speed = cfg.getDouble("abilities.sword-throw.speed", 1.5);
        double damage = cfg.getDouble("abilities.sword-throw.damage", 7);
        World world = p.getWorld();
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Vector side = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 1e-4) side = new Vector(1, 0, 0);
        side.normalize();
        Vector3f axis = new Vector3f((float) side.getX(), (float) side.getY(), (float) side.getZ());
        Quaternionf base = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), axis);
        Location start = p.getEyeLocation();
        start.setYaw(0);
        start.setPitch(0);
        ItemStack blade = p.getInventory().getItemInMainHand().clone();
        ItemDisplay sword = world.spawn(start.clone(), ItemDisplay.class, d -> {
            d.setItemStack(blade);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
            d.setPersistent(false);
        });
        world.playSound(start, Sound.ITEM_TRIDENT_THROW, 1f, 0.7f);
        actionBar(p, "&cSword Throw");
        Set<UUID> struck = new HashSet<>();
        new BukkitRunnable() {
            private final Location pos = start.clone();
            private double travelled;
            private float spin;

            @Override
            public void run() {
                if (!p.isOnline() || !p.getWorld().equals(world) || travelled >= range) {
                    finish();
                    return;
                }
                double step = Math.min(speed, range - travelled);
                RayTraceResult wall = world.rayTraceBlocks(pos, dir, step, FluidCollisionMode.NEVER, true);
                double reach = wall == null ? step : wall.getHitPosition().distance(pos.toVector());
                Location end = pos.clone().add(dir.clone().multiply(reach));
                for (Entity en : world.getNearbyEntities(pos.clone().add(dir.clone().multiply(reach / 2)), reach / 2 + 1.2, reach / 2 + 1.2, reach / 2 + 1.2)) {
                    if (!(en instanceof LivingEntity le) || !target(p, en) || struck.contains(en.getUniqueId())) continue;
                    if (le.getBoundingBox().expand(0.6).rayTrace(pos.toVector(), dir, reach) != null && struck.add(le.getUniqueId())) {
                        le.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
                        abilityDamage(le, damage, p);
                        world.spawnParticle(Particle.FLAME, le.getLocation().add(0, 1, 0), 25, 0.3, 0.5, 0.3, 0.05);
                    }
                }
                for (double d = 0; d < reach; d += 0.5) {
                    world.spawnParticle(Particle.FLAME, pos.clone().add(dir.clone().multiply(d)), 1, 0.05, 0.05, 0.05, 0.01);
                }
                pos.setX(end.getX());
                pos.setY(end.getY());
                pos.setZ(end.getZ());
                travelled += step;
                spin += (float) Math.toRadians(45);
                Quaternionf rot = new Quaternionf().rotateAxis(spin, axis).mul(base);
                sword.setInterpolationDelay(0);
                sword.setTransformation(new Transformation(new Vector3f(), rot, new Vector3f(1f, 1f, 1f), new Quaternionf()));
                sword.teleport(pos);
                if (wall != null) {
                    world.playSound(pos, Sound.ITEM_TRIDENT_HIT_GROUND, 1f, 0.8f);
                    finish();
                }
            }

            private void finish() {
                sword.remove();
                cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void sonicBoom(Player p) {
        FileConfiguration cfg = plugin.getConfig();
        double radius = cfg.getDouble("abilities.sonic-boom.radius", 8);
        double damage = cfg.getDouble("abilities.sonic-boom.damage", 7);
        Location centre = p.getLocation().add(0, 1, 0);
        for (Entity en : p.getNearbyEntities(radius, radius, radius)) {
            if (!(en instanceof LivingEntity le) || en instanceof Warden || !target(p, en)) continue;
            if (le.getLocation().distance(p.getLocation()) > radius) continue;
            abilityDamage(le, damage, p);
            Vector away = le.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
            if (away.lengthSquared() > 0) away.normalize().multiply(0.8);
            le.setVelocity(away.setY(0.3));
        }
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            Location at = centre.clone().add(Math.cos(a) * radius * 0.6, 0, Math.sin(a) * radius * 0.6);
            p.getWorld().spawnParticle(Particle.SONIC_BOOM, at, 1);
        }
        p.getWorld().playSound(centre, Sound.ENTITY_WARDEN_SONIC_BOOM, 1f, 1f);
        actionBar(p, "&3Sonic Boom");
    }

    private void chainLightning(Player p, LivingEntity first) {
        FileConfiguration cfg = plugin.getConfig();
        int jumps = cfg.getInt("abilities.chain-lightning.jumps", 4);
        double radius = cfg.getDouble("abilities.chain-lightning.radius", 6);
        double damage = cfg.getDouble("abilities.chain-lightning.damage", 6);
        Set<UUID> struck = new HashSet<>();
        struck.add(first.getUniqueId());
        first.getWorld().strikeLightningEffect(first.getLocation());
        abilityDamage(first, damage, p);
        LivingEntity from = first;
        for (int i = 0; i < jumps; i++) {
            LivingEntity next = null;
            double best = Double.MAX_VALUE;
            for (Entity en : from.getNearbyEntities(radius, radius, radius)) {
                if (!(en instanceof LivingEntity le) || !target(p, en) || struck.contains(en.getUniqueId())) continue;
                double d = en.getLocation().distanceSquared(from.getLocation());
                if (d < best) {
                    best = d;
                    next = le;
                }
            }
            if (next == null) break;
            struck.add(next.getUniqueId());
            next.getWorld().strikeLightningEffect(next.getLocation());
            abilityDamage(next, damage, p);
            from = next;
        }
    }

    private boolean whispered(Entity en) {
        if (!(en instanceof Player p)) return false;
        for (ItemStack i : p.getInventory().getContents()) {
            Weapon w = plugin.weaponOf(i);
            if (w != null && w.unlocked(Weapon.Ability.WARDEN_WHISPERER, MythicState.read(plugin, i.getItemMeta()))) return true;
        }
        Weapon cursor = plugin.weaponOf(p.getItemOnCursor());
        return cursor != null && cursor.unlocked(Weapon.Ability.WARDEN_WHISPERER, MythicState.read(plugin, p.getItemOnCursor().getItemMeta()));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onWardenTarget(EntityTargetLivingEntityEvent e) {
        if (!(e.getEntity() instanceof Warden warden) || !whispered(e.getTarget())) return;
        warden.clearAnger(e.getTarget());
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onWardenAnger(io.papermc.paper.event.entity.WardenAngerChangeEvent e) {
        if (whispered(e.getTarget())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onWardenAttack(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Warden warden) || !whispered(e.getEntity())) return;
        warden.clearAnger(e.getEntity());
        e.setCancelled(true);
    }

    @EventHandler
    public void onHeldChange(PlayerItemHeldEvent e) {
        lungeUse.remove(e.getPlayer().getUniqueId());
        Bukkit.getScheduler().runTask(plugin, () -> updateHud(e.getPlayer()));
    }

    private void awardGoal(Player p, String goal, String label) {
        ItemStack held = p.getInventory().getItemInMainHand();
        Weapon w = plugin.weaponOf(held);
        if (w == null || w.upgrades().stream().noneMatch(u -> u.goals().contains(goal))) return;
        ItemMeta meta = held.getItemMeta();
        MythicState st = MythicState.read(plugin, meta);
        if (!st.goals.add(goal)) return;
        save(p, held, meta, w, st);
        p.sendMessage(Weapon.color(plugin.getConfig().getString("messages.prefix", "") + "&aGoal reached: &f" + label));
        if (w.canUpgrade(plugin, st)) actionBar(p, "&eUpgrade available - sneak + right-click");
    }

    private boolean activate(Player p, Weapon w, Weapon.Ability primary) {
        Location loc = p.getLocation();
        FileConfiguration cfg = plugin.getConfig();
        switch (primary) {
            case SENSOR -> {
                double radius = cfg.getDouble("abilities.sensor.radius", 32);
                int ticks = cfg.getInt("abilities.sensor.glow-ticks", 200);
                for (Entity en : p.getNearbyEntities(radius, radius, radius)) {
                    if (en instanceof Player enemy && target(p, enemy)) {
                        enemy.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, ticks, 0, false, false, false));
                    }
                }
                p.getWorld().spawnParticle(Particle.SCULK_SOUL, loc.clone().add(0, 1, 0), 30, 0.6, 0.8, 0.6, 0.02);
                p.getWorld().playSound(loc, Sound.BLOCK_SCULK_SENSOR_CLICKING, 1f, 0.8f);
            }
            case SPITFIRE -> {
                Snowball s = p.launchProjectile(Snowball.class, p.getEyeLocation().getDirection().multiply(1.4));
                s.setItem(new ItemStack(Material.MAGMA_BLOCK));
                s.setGravity(false);
                s.setMetadata(FIRE_META, new FixedMetadataValue(plugin, cfg.getDouble("abilities.spitfire.damage", 6)));
                LivingEntity target = homingTarget(p, cfg.getDouble("abilities.spitfire.range", 30));
                p.getWorld().playSound(loc, Sound.ITEM_FIRECHARGE_USE, 1f, 1f);
                new BukkitRunnable() {
                    int ticks = 0;

                    @Override
                    public void run() {
                        if (!s.isValid() || ++ticks > 80) {
                            if (s.isValid()) s.remove();
                            cancel();
                            return;
                        }
                        s.getWorld().spawnParticle(Particle.FLAME, s.getLocation(), 3, 0.05, 0.05, 0.05, 0.01);
                        if (target != null && target.isValid()) {
                            Vector want = target.getEyeLocation().toVector().subtract(s.getLocation().toVector()).normalize();
                            Vector cur = s.getVelocity().clone().normalize();
                            s.setVelocity(cur.multiply(0.65).add(want.multiply(0.35)).normalize().multiply(1.4));
                        }
                    }
                }.runTaskTimer(plugin, 1L, 1L);
            }
            case HAMMER_TOSS -> {
                if (!hammerToss(p)) return false;
            }
            case BLOODTHIRSTY -> {
                long window = cfg.getLong("abilities.bloodthirsty.window-ticks", 200) * 50;
                bloodthirstyUntil.put(p.getUniqueId(), System.currentTimeMillis() + window);
                p.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, loc.clone().add(0, 1.5, 0), 12, 0.5, 0.5, 0.5, 0);
                p.getWorld().playSound(loc, Sound.ENTITY_WITHER_AMBIENT, 0.6f, 1.4f);
                actionBar(p, "&cBloodthirsty - your hits steal health");
            }
            case THROW -> {
                Snowball s = p.launchProjectile(Snowball.class, p.getEyeLocation().getDirection().multiply(2.2));
                ItemStack shown = plugin.weaponOf(p.getInventory().getItemInMainHand()) != null
                        ? p.getInventory().getItemInMainHand().clone() : null;
                if (shown != null) s.setItem(shown);
                s.setMetadata(THROW_META, new FixedMetadataValue(plugin, cfg.getDouble("abilities.throw.damage", 12)));
                p.getWorld().playSound(loc, Sound.ITEM_TRIDENT_THROW, 1f, 0.8f);
            }
            case SURGE -> {
                double radius = cfg.getDouble("abilities.surge.radius", 4);
                int stun = cfg.getInt("abilities.surge.stun-ticks", 40);
                Vector v = p.getVelocity();
                p.setVelocity(new Vector(v.getX(), cfg.getDouble("abilities.surge.lift", 1.1), v.getZ()));
                p.getWorld().spawnParticle(Particle.CLOUD, loc, 40, 1.2, 0.1, 1.2, 0.08);
                p.getWorld().playSound(loc, Sound.ENTITY_BREEZE_WIND_BURST, 1f, 1f);
                for (Entity en : p.getNearbyEntities(radius, 2, radius)) {
                    if (!(en instanceof LivingEntity le) || !target(p, en)) continue;
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, stun, 6));
                    le.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, stun, 128));
                    le.getWorld().spawnParticle(Particle.CRIT, le.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.1);
                }
            }
            default -> { }
        }
        return true;
    }

    private LivingEntity aimedTarget(Player p, double range, double width) {
        Location eye = p.getEyeLocation();
        RayTraceResult hit = p.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true, width,
                en -> target(p, en));
        return hit != null && hit.getHitEntity() instanceof LivingEntity le ? le : null;
    }

    private LivingEntity homingTarget(Player p, double range) {
        Vector look = p.getEyeLocation().getDirection();
        LivingEntity best = null;
        double bestDot = 0.82;
        for (Entity en : p.getNearbyEntities(range, range, range)) {
            if (!(en instanceof LivingEntity le) || !target(p, en)) continue;
            Vector to = le.getEyeLocation().toVector().subtract(p.getEyeLocation().toVector()).normalize();
            double dot = look.dot(to);
            if (dot > bestDot) {
                bestDot = dot;
                best = le;
            }
        }
        return best;
    }

    private void bloodthirstyHit(Player wielder, Player victim) {
        FileConfiguration cfg = plugin.getConfig();
        double step = cfg.getDouble("abilities.bloodthirsty.hearts-per-hit", 1) * 2;
        double cap = cfg.getDouble("abilities.bloodthirsty.max-hearts", 3) * 2;
        long ticks = cfg.getLong("abilities.bloodthirsty.steal-ticks", 1200);
        AttributeInstance victimMax = victim.getAttribute(Attribute.MAX_HEALTH);
        if (victimMax == null) return;
        double room = Math.min(cap + shifted(victim), victimMax.getBaseValue() - 2 + shifted(victim));
        double gain = Math.min(step, Math.min(room, cap - shifted(wielder)));
        if (gain <= 0) return;
        shiftMaxHealth(victim, -gain, 0);
        shiftMaxHealth(wielder, gain, 0);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            shiftMaxHealth(victim, gain, -1);
            shiftMaxHealth(wielder, -gain, 1);
        }, ticks);
        wielder.getWorld().spawnParticle(Particle.HEART, wielder.getLocation().add(0, 1.5, 0), 4, 0.4, 0.4, 0.4, 0);
        victim.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, victim.getLocation().add(0, 1.5, 0), 6, 0.4, 0.4, 0.4, 0);
    }

    private double shifted(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return 0;
        NamespacedKey key = plugin.key("bloodthirsty");
        for (AttributeModifier m : max.getModifiers()) {
            if (key.equals(m.getKey())) return m.getAmount();
        }
        return 0;
    }

    private void shiftMaxHealth(Player p, double delta, int clampSign) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        double now = shifted(p) + delta;
        if (clampSign < 0) now = Math.min(0, now);
        if (clampSign > 0) now = Math.max(0, now);
        clearDrain(p);
        if (Math.abs(now) > 1e-6) {
            max.addModifier(new AttributeModifier(plugin.key("bloodthirsty"), now, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        }
        if (!p.isDead() && p.getHealth() > max.getValue()) p.setHealth(max.getValue());
    }

    private void venomHit(LivingEntity victim) {
        FileConfiguration cfg = plugin.getConfig();
        if (Math.random() >= cfg.getDouble("abilities.venom.chance", 0.25)) return;
        PotionEffectType[] pool = {PotionEffectType.POISON, PotionEffectType.WITHER, PotionEffectType.SLOWNESS,
                PotionEffectType.WEAKNESS, PotionEffectType.BLINDNESS, PotionEffectType.NAUSEA,
                PotionEffectType.HUNGER, PotionEffectType.MINING_FATIGUE};
        PotionEffectType pick = pool[(int) (Math.random() * pool.length)];
        victim.addPotionEffect(new PotionEffect(pick, cfg.getInt("abilities.venom.ticks", 100), 0));
    }

    private void clearDrain(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        NamespacedKey key = plugin.key("bloodthirsty");
        for (AttributeModifier m : new ArrayList<>(max.getModifiers())) {
            if (key.equals(m.getKey())) max.removeModifier(m);
        }
    }

    private void blitzSmash(Player p) {
        FileConfiguration cfg = plugin.getConfig();
        long now = System.currentTimeMillis();
        long window = cfg.getLong("abilities.blitz.window-ticks", 100) * 50;
        BlitzStack old = blitz.get(p.getUniqueId());
        int count = old != null && now - old.time() <= window ? old.count() + 1 : 1;
        count = Math.min(count, cfg.getInt("abilities.blitz.max-stacks", 5));
        blitz.put(p.getUniqueId(), new BlitzStack(count, now));

        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() > 0) dir.normalize();
        double up = cfg.getDouble("abilities.blitz.bounce", 0.5) + cfg.getDouble("abilities.blitz.per-stack", 0.12) * count;
        double fwd = cfg.getDouble("abilities.blitz.forward", 0.15) * count;
        Vector launch = dir.multiply(fwd).setY(up);
        Bukkit.getScheduler().runTask(plugin, () -> p.setVelocity(launch));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 1f, 0.8f + 0.1f * count);
        actionBar(p, "&6Blitz x" + count);
    }

    public static NamespacedKey trimGoal(String goal) {
        if (goal == null || !goal.endsWith("-trim")) return null;
        NamespacedKey key = NamespacedKey.fromString(goal.substring(0, goal.length() - 5).replace('-', '_').toLowerCase());
        if (key == null) return null;
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN).get(key) != null ? key : null;
    }

    public static NamespacedKey advancementKey(String goal) {
        if (goal == null) return null;
        String adv = ADVANCEMENT_GOALS.get(goal);
        if (adv != null) return NamespacedKey.minecraft(adv);
        if (!goal.startsWith("advancement:")) return null;
        return NamespacedKey.fromString(goal.substring(12).trim().toLowerCase());
    }

    public static String advancementName(String goal) {
        NamespacedKey key = advancementKey(goal);
        if (key == null) return goal;
        Advancement a = Bukkit.getAdvancement(key);
        if (a != null && a.getDisplay() != null) {
            String title = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(
                    net.kyori.adventure.translation.GlobalTranslator.render(a.getDisplay().title(), java.util.Locale.US));
            if (!title.isBlank() && !title.startsWith("advancements.")) return title;
        }
        String path = key.getKey();
        return Weapon.capitalize(path.substring(path.lastIndexOf('/') + 1));
    }

    public static boolean knownGoal(String goal) {
        if (goal.startsWith("advancement:")) {
            NamespacedKey key = advancementKey(goal);
            return key != null && Bukkit.getAdvancement(key) != null;
        }
        return trimGoal(goal) != null || ADVANCEMENT_GOALS.containsKey(goal)
                || goal.equals("warden-kill") || goal.equals("warden-death");
    }

    private boolean wearsTrim(Player p, NamespacedKey pattern) {
        for (ItemStack piece : p.getInventory().getArmorContents()) {
            if (piece != null && piece.getItemMeta() instanceof ArmorMeta am && am.hasTrim()
                    && pattern.equals(RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN)
                    .getKey(am.getTrim().getPattern()))) {
                return true;
            }
        }
        return false;
    }

    private void tryUpgrade(Player p, ItemStack held, Weapon w) {
        ItemMeta meta = held.getItemMeta();
        MythicState st = MythicState.read(plugin, meta);
        Weapon.Upgrade next = w.nextUpgrade(st);
        if (next == null) {
            actionBar(p, w.upgrades().isEmpty() ? "&7This weapon has no upgrades" : "&aFully upgraded");
            return;
        }
        if (!syncPlayerGoals(p, w, st).isEmpty()) save(p, held, meta, w, st);
        if (!w.canUpgrade(plugin, st)) {
            actionBar(p, "&cUpgrade requirements not met - check the item lore");
            return;
        }
        st.tier++;
        save(p, held, meta, w, st);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        p.sendMessage(Weapon.color(plugin.getConfig().getString("messages.prefix", "&8[&5Ritual&8] &r")
                + "&a" + w.displayName() + " &aupgraded to tier " + st.tier + "."
                + (next.unlock() != null ? " Unlocked &f" + Weapon.pretty(next.unlock()) + "&a." : "")));
    }

    private void creditKill(Player killer, Player victim, LastHit hit) {
        ItemStack held = killer.getInventory().getItemInMainHand();
        Weapon w = plugin.weaponOf(held);
        if (w == null || w.upgrades().isEmpty()) return;
        ItemMeta meta = held.getItemMeta();
        MythicState st = MythicState.read(plugin, meta);
        boolean changed = false;
        if (st.kills.putIfAbsent(victim.getUniqueId(), victim.getName()) == null) {
            killer.sendMessage(Weapon.color(plugin.getConfig().getString("messages.prefix", "") + "&aUnique kill recorded: &f" + victim.getName()));
            changed = true;
        }
        if (hit != null && hit.attacker().equals(killer.getUniqueId())
                && System.currentTimeMillis() - hit.time() <= KILL_CREDIT_MS && (int) hit.fall() > st.bestFallKill) {
            st.bestFallKill = (int) hit.fall();
            changed = true;
        }
        if (changed) {
            save(killer, held, meta, w, st);
            if (w.canUpgrade(plugin, st)) actionBar(killer, "&eUpgrade available - sneak + right-click");
        }
    }

    private void save(Player p, ItemStack held, ItemMeta meta, Weapon w, MythicState st) {
        syncPlayerGoals(p, w, st);
        rewrite(held, meta, w, st);
        p.getInventory().setItemInMainHand(held);
    }

    private void rewrite(ItemStack item, ItemMeta meta, Weapon w, MythicState st) {
        st.write(plugin, meta);
        int lungeLevel = plugin.getConfig().getInt("abilities.agility.lunge-level", 3);
        if (w.unlocked(Weapon.Ability.AGILITY, st) && meta.getEnchantLevel(Enchantment.LUNGE) < lungeLevel) {
            meta.addEnchant(Enchantment.LUNGE, lungeLevel, true);
        }
        List<String> lore = w.buildLore(plugin, st, meta.getEnchants());
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(plugin.key("lore_hash"), PersistentDataType.INTEGER, lore.hashCode());
        item.setItemMeta(meta);
    }

    private boolean outdated(ItemMeta meta, Weapon w, MythicState st) {
        boolean needLunge = w.unlocked(Weapon.Ability.AGILITY, st)
                && meta.getEnchantLevel(Enchantment.LUNGE) < plugin.getConfig().getInt("abilities.agility.lunge-level", 3);
        return needLunge || !meta.hasItemFlag(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS)
                || meta.getPersistentDataContainer().getOrDefault(plugin.key("lore_hash"), PersistentDataType.INTEGER, 0)
                != w.buildLore(plugin, st, meta.getEnchants()).hashCode();
    }

    @EventHandler
    public void onProjectile(ProjectileHitEvent e) {
        Projectile proj = e.getEntity();
        FileConfiguration cfg = plugin.getConfig();
        if (proj.hasMetadata(THROW_META) && e.getHitEntity() instanceof LivingEntity target
                && proj.getShooter() instanceof Player thrower && target(thrower, target)) {
            abilityDamage(target, proj.getMetadata(THROW_META).get(0).asDouble(), thrower);
            target.addPotionEffect(new PotionEffect(PotionEffectType.POISON, cfg.getInt("abilities.throw.poison-ticks", 100), 0));
            target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.2);
            target.getWorld().spawnParticle(Particle.ITEM_SLIME, target.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0);
            return;
        }
        if (proj.hasMetadata(FIRE_META) && e.getHitEntity() instanceof LivingEntity burned
                && proj.getShooter() instanceof Player flinger && target(flinger, burned)) {
            abilityDamage(burned, proj.getMetadata(FIRE_META).get(0).asDouble(), flinger);
            burned.setFireTicks(cfg.getInt("abilities.spitfire.fire-ticks", 100));
            burned.getWorld().spawnParticle(Particle.FLAME, burned.getLocation().add(0, 1, 0), 25, 0.3, 0.5, 0.3, 0.05);
        }
    }

    private boolean hammerToss(Player p) {
        if (!tossing.add(p.getUniqueId())) {
            actionBar(p, "&5Your hammer is already thrown");
            return false;
        }
        FileConfiguration cfg = plugin.getConfig();
        double range = cfg.getDouble("abilities.hammer-toss.range", 15);
        double speed = cfg.getDouble("abilities.hammer-toss.speed", 1.5);
        int hover = cfg.getInt("abilities.hammer-toss.hover-ticks", 10);
        double pullSpeed = cfg.getDouble("abilities.hammer-toss.pull-speed", 4);
        double damage = cfg.getDouble("abilities.hammer-toss.damage", 6);
        World world = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        ItemStack shown = p.getInventory().getItemInMainHand().clone();
        ItemDisplay display = world.spawn(eye.clone(), ItemDisplay.class, d -> {
            d.setItemStack(shown);
            d.setTeleportDuration(1);
            d.setPersistent(false);
        });
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(0x9B, 0x3B, 0xE8), 1.0f);
        world.playSound(eye, Sound.ITEM_TRIDENT_THROW, 1f, 0.6f);
        new BukkitRunnable() {
            private Location pos = eye.clone();
            private double travelled;
            private int phase;
            private int timer;
            private float spin;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || !p.getWorld().equals(world) || !display.isValid()) {
                    finish();
                    return;
                }
                spin += 36f;
                if (phase == 0) {
                    double step = Math.min(speed, range - travelled);
                    RayTraceResult hit = world.rayTrace(pos, dir, step, FluidCollisionMode.NEVER, true, 0.3,
                            e -> target(p, e));
                    Location next;
                    if (hit != null) {
                        next = hit.getHitPosition().toLocation(world);
                        if (hit.getHitBlock() != null) next.subtract(dir.clone().multiply(0.4));
                        if (hit.getHitEntity() instanceof LivingEntity le) abilityDamage(le, damage, p);
                        phase = 1;
                    } else {
                        next = pos.clone().add(dir.clone().multiply(step));
                        travelled += step;
                        if (travelled >= range - 1e-6) phase = 1;
                    }
                    for (double d = 0; d < pos.distance(next); d += 0.35) {
                        world.spawnParticle(Particle.DUST, pos.clone().add(dir.clone().multiply(d)), 1, 0.03, 0.03, 0.03, 0, dust);
                    }
                    pos = next;
                    moveDisplay();
                } else if (phase == 1) {
                    moveDisplay();
                    if (++timer >= hover) {
                        phase = 2;
                        timer = 0;
                        world.spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.6);
                        world.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.4f);
                    }
                } else {
                    moveDisplay();
                    Vector to = pos.toVector().subtract(p.getLocation().toVector().add(new Vector(0, 1, 0)));
                    if (to.length() < 1.2 || ++timer > 40) {
                        p.setVelocity(new Vector(0, 0, 0));
                        p.setFallDistance(0);
                        world.spawnParticle(Particle.PORTAL, pos, 50, 0.5, 0.5, 0.5, 0.8);
                        world.spawnParticle(Particle.DUST, pos, 20, 0.5, 0.5, 0.5, 0, dust);
                        world.playSound(pos, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.8f);
                        finish();
                        return;
                    }
                    p.setVelocity(to.clone().normalize().multiply(Math.min(pullSpeed, Math.max(0.6, to.length() * 0.5))));
                    p.setFallDistance(0);
                    world.spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 4, 0.2, 0.4, 0.2, 0, dust);
                }
            }

            private void moveDisplay() {
                Location l = pos.clone();
                l.setYaw(spin);
                l.setPitch(0);
                display.teleport(l);
            }

            private void finish() {
                display.remove();
                tossing.remove(p.getUniqueId());
                cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    private void abilityDamage(LivingEntity target, double amount, Player source) {
        if (WorldGuardHook.denied(plugin, target.getLocation()) || WorldGuardHook.denied(plugin, source.getLocation())) return;
        abilityDepth++;
        try {
            target.damage(amount, source);
        } finally {
            abilityDepth--;
        }
    }

    private void charge(Player p, double amount) {
        if (amount <= 0) return;
        int max = plugin.getConfig().getInt("power.max", 3);
        int now = power.getOrDefault(p.getUniqueId(), 0);
        if (now >= max) {
            charge.remove(p.getUniqueId());
            return;
        }
        double bar = charge.getOrDefault(p.getUniqueId(), 0.0) + amount;
        while (bar >= 1.0 && now < max) {
            bar -= 1.0;
            now++;
        }
        if (now >= max) bar = 0;
        power.put(p.getUniqueId(), now);
        charge.put(p.getUniqueId(), bar);
        updateHud(p);
    }

    private double chargePerDamage(String key, double fallback) {
        double per = plugin.getConfig().getDouble("power." + key, fallback);
        return per <= 0 ? 0 : 1.0 / per;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurtCharge(EntityDamageByEntityEvent e) {
        if (abilityDepth > 0 || !(e.getEntity() instanceof Player victim)) return;
        if (!(e.getDamager() instanceof LivingEntity) && !(e.getDamager() instanceof org.bukkit.entity.Projectile)) return;
        charge(victim, e.getFinalDamage() * chargePerDamage("damage-taken-per-power", 20));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKillCharge(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null || e.getEntity() instanceof Player) return;
        charge(killer, plugin.getConfig().getDouble("power.per-mob-kill", 0.25));
    }

    private void actionBar(Player p, String msg) {
        p.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(Weapon.color(msg)));
    }

    private void updateHud(Player p) {
        if (!p.isOnline()) return;
        boolean show = plugin.getConfig().getBoolean("power.xp-bar", true) && !p.isDead()
                && plugin.weaponOf(p.getInventory().getItemInMainHand()) != null;
        if (show) {
            int max = plugin.getConfig().getInt("power.max", 3);
            int now = power.getOrDefault(p.getUniqueId(), 0);
            float bar = now >= max ? 1f : (float) Math.max(0, Math.min(1, charge.getOrDefault(p.getUniqueId(), 0.0)));
            p.sendExperienceChange(bar, now);
            hud.add(p.getUniqueId());
        } else if (hud.remove(p.getUniqueId())) {
            p.sendExperienceChange(p.getExp(), p.getLevel());
        }
    }

    public int getPower(Player p) {
        return power.getOrDefault(p.getUniqueId(), 0);
    }

    public void setPower(Player p, int amount) {
        int max = plugin.getConfig().getInt("power.max", 3);
        power.put(p.getUniqueId(), Math.max(0, Math.min(max, amount)));
        updateHud(p);
    }

    public String setTier(Player p, int tier) {
        ItemStack held = p.getInventory().getItemInMainHand();
        Weapon w = plugin.weaponOf(held);
        if (w == null) return "Hold a mythic weapon first.";
        ItemMeta meta = held.getItemMeta();
        MythicState st = MythicState.read(plugin, meta);
        st.tier = Math.max(0, Math.min(w.upgrades().size(), tier));
        save(p, held, meta, w, st);
        return null;
    }

    @EventHandler
    public void onRemoved(EntityRemoveFromWorldEvent e) {
        if (!(e.getEntity() instanceof Item item)) return;
        Weapon w = plugin.weaponOf(item.getItemStack());
        if (w == null) return;
        World world = item.getWorld();
        if (item.getLocation().getY() >= world.getMinHeight()) return;
        if (!plugin.getConfig().getBoolean("void-loss.reopen-ritual", true)) return;
        if (!plugin.rituals().isCrafted(w.id())) return;
        plugin.rituals().reset(w.id());
        plugin.broadcast(w.displayName() + " &rwas destroyed in the void. It can now be recrafted.");
        String subtitle = Weapon.color("&7has been destroyed and can now be recrafted");
        for (Player o : Bukkit.getOnlinePlayers()) {
            o.sendTitle(w.displayName(), subtitle, 10, 80, 20);
            o.playSound(o.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.5f, 1.2f);
        }
    }
}

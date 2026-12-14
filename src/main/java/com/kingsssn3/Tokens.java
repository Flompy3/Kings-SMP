package com.kingsssn3;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class Tokens implements Listener {
    public enum Type {
        SELECTOR("&e&lSelector", "&7Right-Click to select a mythical!",
                "12919c67317c7678438ff520c98dde0e3b4d68769c8938a5a3de2968edfc7314"),
        RANDOMIZER("&e&lRandomizer", "&7Right-click to get a random mythic weapon",
                "8eea7fbfe4d7eddcf07119f92233d33a74094af3cd93b8dbf216d89a456f9a3d");

        final String name;
        final String lore;
        final String texture;

        Type(String name, String lore, String texture) {
            this.name = name;
            this.lore = lore;
            this.texture = texture;
        }

        String path() {
            return "tokens." + name().toLowerCase();
        }
    }

    private static final class Picker implements InventoryHolder {
        private final Map<Integer, String> slots = new HashMap<>();
        private Inventory inventory;
        private boolean chosen;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final KingsSSN3 plugin;

    public Tokens(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    private NamespacedKey key() {
        return plugin.key("token");
    }

    public Type typeOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String raw = item.getItemMeta().getPersistentDataContainer().get(key(), PersistentDataType.STRING);
        if (raw == null) return null;
        try {
            return Type.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public ItemStack create(Type type) {
        FileConfiguration cfg = plugin.getConfig();
        ItemStack item = new ItemStack(Material.CLAY_BALL);
        String texture = cfg.getString(type.path() + ".texture", type.texture);
        try {
            PlayerProfile profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(("kingsssn3:" + type.name()).getBytes()), "kings_token");
            PlayerTextures textures = profile.getTextures();
            textures.setSkin(URI.create("https://textures.minecraft.net/texture/" + texture).toURL());
            profile.setTextures(textures);
            item.setData(DataComponentTypes.PROFILE, ResolvableProfile.resolvableProfile(profile));
        } catch (java.net.MalformedURLException | IllegalArgumentException e) {
            plugin.getLogger().warning("Bad texture for " + type.path() + ": " + e.getMessage());
        }
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Weapon.color(cfg.getString(type.path() + ".name", type.name)));
        String lore = cfg.getString(type.path() + ".lore", type.lore);
        if (type == Type.SELECTOR && "&7Right-click to choose a mythic weapon".equals(lore)) lore = type.lore;
        meta.setLore(List.of(Weapon.color(lore)));
        meta.setItemModel(NamespacedKey.minecraft("player_head"));
        meta.getPersistentDataContainer().set(key(), PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Type type = typeOf(e.getItem());
        if (type == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (plugin.weapons().isEmpty()) {
            p.sendMessage(Weapon.color("&cNo mythic weapons are configured."));
            return;
        }
        EquipmentSlot hand = e.getHand() == null ? EquipmentSlot.HAND : e.getHand();
        if (type == Type.SELECTOR && hand != EquipmentSlot.HAND) return;
        ItemStack stack = p.getInventory().getItem(hand);
        if (typeOf(stack) != type) return;
        stack.setAmount(stack.getAmount() - 1);
        p.getInventory().setItem(hand, stack.getAmount() <= 0 ? null : stack);
        if (type == Type.SELECTOR) openPicker(p);
        else spin(p);
    }

    public boolean giveSelector(org.bukkit.command.CommandSender sender, String[] args) {
        if (args.length < 1) {
            sender.sendMessage(Weapon.color("&cUsage: /giveselector <player>"));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(Weapon.color("&cPlayer not found or not online."));
            return true;
        }
        plugin.rituals().giveItem(target, create(Type.SELECTOR));
        return true;
    }

    private void openPicker(Player p) {
        Picker holder = new Picker();
        int size = Math.max(18, (int) Math.ceil(plugin.weapons().size() / 9.0) * 9);
        Inventory inv = Bukkit.createInventory(holder, Math.min(54, size), Weapon.color("&e&lChoose a Mythic"));
        holder.inventory = inv;
        int slot = 0;
        for (Weapon w : plugin.weapons().values()) {
            if (slot >= inv.getSize()) break;
            inv.setItem(slot, w.createItem(plugin));
            holder.slots.put(slot, w.id());
            slot++;
        }
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Picker holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || holder.chosen) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        String id = holder.slots.get(e.getRawSlot());
        Weapon w = id == null ? null : plugin.weapons().get(id);
        if (w == null) return;
        holder.chosen = true;
        plugin.rituals().giveItem(p, w.createItem(plugin));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Picker) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Picker holder) || holder.chosen) return;
        holder.chosen = true;
        if (e.getPlayer() instanceof Player p) plugin.rituals().giveItem(p, create(Type.SELECTOR));
    }

    private void spin(Player p) {
        List<Weapon> pool = new ArrayList<>(plugin.weapons().values());
        Weapon winner = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        double radius = 2.0;
        List<ItemDisplay> shown = new ArrayList<>();
        for (Weapon w : pool) {
            shown.add(p.getWorld().spawn(p.getLocation(), ItemDisplay.class, d -> {
                d.setItemStack(w.createItem(plugin));
                d.setPersistent(false);
                d.setTeleportDuration(2);
            }));
        }
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1f);
        new BukkitRunnable() {
            private int tick;
            private Location last = p.getLocation();

            @Override
            public void run() {
                if (p.isOnline()) last = p.getLocation();
                if (tick++ < 35 && p.isOnline()) {
                    double base = Math.toRadians(tick * 10.0);
                    for (int i = 0; i < shown.size(); i++) {
                        double a = base + Math.PI * 2 * i / shown.size();
                        Location at = last.clone().add(Math.cos(a) * radius, 1.0, Math.sin(a) * radius);
                        at.setYaw((float) Math.toDegrees(a));
                        at.setPitch(0);
                        shown.get(i).teleport(at);
                    }
                    return;
                }
                cancel();
                for (ItemDisplay d : shown) shrink(d);
                ItemStack prize = winner.createItem(plugin);
                if (p.isOnline()) {
                    plugin.rituals().giveItem(p, prize);
                    p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1f);
                    p.getWorld().playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                } else {
                    last.getWorld().dropItemNaturally(last, prize);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void shrink(ItemDisplay d) {
        if (!d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(10);
        Transformation t = d.getTransformation();
        d.setTransformation(new Transformation(t.getTranslation(), t.getLeftRotation(), new Vector3f(0, 0, 0), t.getRightRotation()));
        Bukkit.getScheduler().runTaskLater(plugin, d::remove, 12L);
    }
}

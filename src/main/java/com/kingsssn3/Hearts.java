package com.kingsssn3;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Crafter;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public final class Hearts implements Listener, CommandExecutor, TabCompleter {
    private static final List<String> DEFAULT_LORE = List.of(
            "&fA valued reward", "", "&cVital Boost", "&fGrants &c1&f permanent heart on use. Consumable");
    private final KingsSSN3 plugin;

    public Hearts(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    private NamespacedKey key() {
        return plugin.key("heart");
    }

    private NamespacedKey extraKey() {
        return plugin.key("extra_hearts");
    }

    private NamespacedKey migratedKey() {
        return plugin.key("hearts_migrated");
    }

    public boolean isHeart(ItemStack i) {
        return i != null && i.hasItemMeta()
                && i.getItemMeta().getPersistentDataContainer().has(key(), PersistentDataType.BYTE);
    }

    public ItemStack create(int amount) {
        FileConfiguration cfg = plugin.getConfig();
        ItemStack item = new ItemStack(Material.valueOf(cfg.getString("hearts.material", "POPPED_CHORUS_FRUIT").toUpperCase()), amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Weapon.color(cfg.getString("hearts.name", "&cHeart")));
        List<String> lore = cfg.isList("hearts.lore") && !cfg.getStringList("hearts.lore").isEmpty()
                ? cfg.getStringList("hearts.lore") : DEFAULT_LORE;
        meta.setLore(lore.stream().map(Weapon::color).toList());
        String model = cfg.getString("hearts.item-model", "");
        NamespacedKey mk = model.isBlank() ? null : NamespacedKey.fromString(model);
        if (mk != null) meta.setItemModel(mk);
        meta.getPersistentDataContainer().set(key(), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public int count(Player p) {
        int n = 0;
        for (ItemStack i : p.getInventory().getStorageContents()) if (isHeart(i)) n += i.getAmount();
        return n;
    }

    public void take(Player p, int amount) {
        ItemStack[] contents = p.getInventory().getStorageContents();
        int left = amount;
        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack i = contents[slot];
            if (!isHeart(i)) continue;
            int t = Math.min(left, i.getAmount());
            i.setAmount(i.getAmount() - t);
            p.getInventory().setItem(slot, i.getAmount() <= 0 ? null : i);
            left -= t;
        }
    }

    public int extra(Player p) {
        Integer v = p.getPersistentDataContainer().get(extraKey(), PersistentDataType.INTEGER);
        return v == null ? 0 : Math.max(0, v);
    }

    public void setExtra(Player p, int extra) {
        p.getPersistentDataContainer().set(extraKey(), PersistentDataType.INTEGER, Math.max(0, extra));
        apply(p);
    }

    public void apply(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        max.removeModifier(extraKey());
        int extra = extra(p);
        if (extra > 0) {
            max.addModifier(new AttributeModifier(extraKey(), extra * 2.0,
                    AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        }
        if (p.getHealth() > max.getValue()) p.setHealth(max.getValue());
    }

    private void migrate(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (pdc.has(migratedKey(), PersistentDataType.BYTE)) return;
        pdc.set(migratedKey(), PersistentDataType.BYTE, (byte) 1);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        double base = max.getBaseValue();
        double def = max.getDefaultValue();
        if (base <= def) return;
        int gained = (int) Math.floor((base - def) / 2.0);
        max.setBaseValue(def);
        if (gained > 0) {
            setExtra(p, extra(p) + gained);
            plugin.getLogger().info("Moved " + gained + " heart(s) for " + p.getName() + " to the new heart storage.");
        }
    }

    private int maxExtra() {
        return Math.max(0, plugin.getConfig().getInt("hearts.max-extra", 10));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        migrate(e.getPlayer());
        apply(e.getPlayer());
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        if (!isHeart(item)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        int extra = extra(p);
        if (extra >= maxExtra()) {
            p.sendMessage(Weapon.color("&cYou already have the maximum amount of hearts"));
            return;
        }
        item.setAmount(item.getAmount() - 1);
        p.getInventory().setItem(e.getHand() == null ? EquipmentSlot.HAND : e.getHand(),
                item.getAmount() <= 0 ? null : item);
        setExtra(p, extra + 1);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double cap = max == null ? 20.0 : max.getValue();
        p.setHealth(Math.min(cap, p.getHealth() + 2.0));
        p.playSound(p, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2.1, 0), 5, 0.4, 0.2, 0.4, 0);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(Weapon.color("&cOnly players can use this command."));
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("withdraw")) {
            args = java.util.Arrays.copyOfRange(args, 1, args.length);
        }
        int amount = 1;
        if (args.length >= 1) {
            try {
                amount = Integer.parseInt(args[0]);
            } catch (NumberFormatException ex) {
                p.sendMessage(Weapon.color("&cInvalid number."));
                return true;
            }
        }
        if (amount < 1) {
            p.sendMessage(Weapon.color("&cInvalid number."));
            return true;
        }
        int extra = extra(p);
        if (extra < amount) {
            p.sendMessage(Weapon.color("&cYou only have " + extra + " heart" + (extra == 1 ? "" : "s") + " to withdraw"));
            return true;
        }
        setExtra(p, extra - amount);
        int left = amount;
        while (left > 0) {
            int n = Math.min(64, left);
            for (ItemStack drop : p.getInventory().addItem(create(n)).values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), drop);
            }
            left -= n;
        }
        p.sendMessage(Weapon.color("&aWithdrew " + amount + " heart" + (amount == 1 ? "" : "s")));
        p.playSound(p, Sound.ENTITY_ITEM_PICKUP, 0.8f, 0.8f);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player p)) return List.of();
        boolean sub = alias.equalsIgnoreCase("hearts");
        if (sub && args.length == 1) return List.of("withdraw");
        if (args.length == (sub ? 2 : 1)) {
            int extra = extra(p);
            return extra > 0 ? List.of("1", String.valueOf(extra)) : List.of();
        }
        return List.of();
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        for (ItemStack i : e.getInventory().getMatrix()) {
            if (isHeart(i)) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent e) {
        if (!(e.getBlock().getState() instanceof Crafter crafter)) return;
        for (ItemStack i : crafter.getInventory().getContents()) {
            if (isHeart(i)) {
                e.setCancelled(true);
                return;
            }
        }
    }
}

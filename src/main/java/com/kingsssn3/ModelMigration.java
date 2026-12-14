package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ModelMigration implements Listener {
    private static final String OLD = "mythicrituals";
    private static final String NEW = "kingsssn3";
    private final KingsSSN3 plugin;

    public ModelMigration(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    public static NamespacedKey model(String name) {
        if (name == null || name.isBlank()) return null;
        NamespacedKey key = NamespacedKey.fromString(name.trim());
        if (key == null) return null;
        return OLD.equals(key.getNamespace()) ? new NamespacedKey(NEW, key.getKey()) : key;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) fix(p.getInventory());
        }, 40L, 40L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        fix(e.getPlayer().getInventory());
        fix(e.getPlayer().getEnderChest());
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent e) {
        fix(e.getInventory());
    }

    private void fix(Inventory inv) {
        ItemStack[] items = inv.getContents();
        for (int i = 0; i < items.length; i++) {
            ItemStack fixed = fixed(items[i]);
            if (fixed != null) inv.setItem(i, fixed);
        }
    }

    private static ItemStack fixed(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (!meta.hasItemModel()) return null;
        NamespacedKey model = meta.getItemModel();
        if (model == null || !OLD.equals(model.getNamespace())) return null;
        meta.setItemModel(new NamespacedKey(NEW, model.getKey()));
        ItemStack copy = item.clone();
        copy.setItemMeta(meta);
        return copy;
    }
}

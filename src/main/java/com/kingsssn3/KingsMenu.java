package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class KingsMenu implements Listener {
    private static final int SIZE = 54;
    private static final int CLOSE_SLOT = 49;
    private final KingsSSN3 plugin;

    public KingsMenu(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    private static final class Holder implements InventoryHolder {
        private final Map<Integer, Supplier<ItemStack>> entries = new HashMap<>();
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void open(Player p) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, SIZE, Weapon.color("&5Kings & Queens SMP"));
        holder.inventory = inv;

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < SIZE; i++) inv.setItem(i, filler);

        inv.setItem(4, button(Material.NETHERITE_SWORD, "&5&lMythic Weapons"));
        int slot = 10;
        for (Weapon w : plugin.weapons().values()) {
            if (slot > 16) break;
            Supplier<ItemStack> make = () -> w.createItem(plugin);
            holder.entries.put(slot, make);
            inv.setItem(slot, make.get());
            slot++;
        }

        inv.setItem(19, button(Material.CHEST, "&6&lItems"));
        List<Supplier<ItemStack>> items = List.of(
                () -> plugin.hearts().create(1),
                () -> plugin.buckets().create(Buckets.Type.MALK),
                () -> plugin.buckets().create(Buckets.Type.GREED),
                () -> plugin.rocket().create(),
                () -> plugin.tokens().create(Tokens.Type.SELECTOR),
                () -> plugin.tokens().create(Tokens.Type.RANDOMIZER));
        int itemSlot = 20;
        for (Supplier<ItemStack> make : items) {
            holder.entries.put(itemSlot, make);
            inv.setItem(itemSlot, make.get());
            itemSlot++;
        }

        inv.setItem(28, button(Material.ENCHANTING_TABLE, "&b&lEnchantments"));
        int bookSlot = 29;
        for (ItemStack book : plugin.enchants().allBooks()) {
            if (bookSlot > 35) break;
            ItemStack copy = book.clone();
            holder.entries.put(bookSlot, copy::clone);
            inv.setItem(bookSlot, copy);
            bookSlot++;
        }

        inv.setItem(CLOSE_SLOT, button(Material.BARRIER, "&cClose"));
        p.openInventory(inv);
    }

    private ItemStack button(Material m, String name) {
        ItemStack item = new ItemStack(m);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Weapon.color(name));
        meta.setHideTooltip(m == Material.GRAY_STAINED_GLASS_PANE);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getRawSlot();
        if (slot == CLOSE_SLOT) {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            return;
        }
        Supplier<ItemStack> make = holder.entries.get(slot);
        if (make == null) return;
        if (!p.hasPermission("kingsssn3.admin")) {
            p.sendMessage(Weapon.color(plugin.getConfig().getString("messages.prefix", "") + "&7Only admins can take items from this menu."));
            return;
        }
        ItemStack give = make.get();
        p.getInventory().addItem(give).values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.2f);
        ItemMeta gm = give.getItemMeta();
        String shown = gm != null && gm.hasDisplayName() ? gm.getDisplayName() : "an item";
        p.sendMessage(Weapon.color(plugin.getConfig().getString("messages.prefix", "") + "&aGave you " + shown + "&a."));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }
}

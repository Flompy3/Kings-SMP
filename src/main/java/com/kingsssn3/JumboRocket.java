package com.kingsssn3;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Crafter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.UUID;

public final class JumboRocket implements Listener {
    private static final int BAR_WIDTH = 13;
    private static final float EMPTY = 100f;
    private static final float PREVIEW = 200f;
    private final KingsSSN3 plugin;

    public JumboRocket(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    public void start() {
        registerRecipe();
        startTicking();
    }

    public boolean craftable() {
        Boolean edited = plugin.edits().rocketCraftable();
        return edited != null ? edited : plugin.getConfig().getBoolean("jumbo-rocket.craftable", true);
    }

    public int charges() { return maxCharges(); }
    public int refuelSeconds() { return (int) (refuelMillis() / 1000L); }

    public void registerRecipe() {
        NamespacedKey key = recipeKey();
        if (Bukkit.getRecipe(key) != null) Bukkit.removeRecipe(key, true);
        if (craftable()) {
            ShapedRecipe r = new ShapedRecipe(key, create());
            r.shape("RR ", "RGF", " FT");
            r.setIngredient('R', Material.REDSTONE_BLOCK);
            r.setIngredient('G', Material.ENCHANTED_GOLDEN_APPLE);
            r.setIngredient('F', Material.FIRE_CHARGE);
            r.setIngredient('T', Material.TNT);
            Bukkit.addRecipe(r, true);
            for (Player p : Bukkit.getOnlinePlayers()) showInBook(p);
        }
    }

    public boolean inRecipeBook() {
        Boolean edited = plugin.edits().rocketBool("recipe-book");
        return edited != null ? edited : plugin.getConfig().getBoolean("jumbo-rocket.recipe-book", true);
    }

    public void refreshRecipeBook() {
        for (Player p : Bukkit.getOnlinePlayers()) showInBook(p);
    }

    private void showInBook(Player p) {
        if (Bukkit.getRecipe(recipeKey()) != null && inRecipeBook()) p.discoverRecipe(recipeKey());
        else p.undiscoverRecipe(recipeKey());
    }

    public void stop() {
        Bukkit.removeRecipe(recipeKey());
    }

    private NamespacedKey recipeKey() { return plugin.key("jumbo_rocket_recipe"); }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        showInBook(e.getPlayer());
    }

    private void startTicking() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 10L);
    }

    private NamespacedKey markKey() { return plugin.key("jumbo_rocket"); }
    private NamespacedKey chargesKey() { return plugin.key("rocket_charges"); }
    private NamespacedKey startKey() { return plugin.key("rocket_charge_start"); }
    private NamespacedKey idKey() { return plugin.key("rocket_id"); }

    private int maxCharges() {
        Integer edited = plugin.edits().rocketInt("max-charges");
        return Math.max(1, edited != null ? edited : plugin.getConfig().getInt("jumbo-rocket.max-charges", 1));
    }

    private long refuelMillis() {
        Integer edited = plugin.edits().rocketInt("refuel-seconds");
        return Math.max(1, edited != null ? edited : plugin.getConfig().getLong("jumbo-rocket.refuel-seconds", 15)) * 1000L;
    }

    public boolean isRocket(ItemStack i) {
        return i != null && i.hasItemMeta() && i.getItemMeta().getPersistentDataContainer().has(markKey(), PersistentDataType.BYTE);
    }

    public ItemStack create() {
        ItemStack item = new ItemStack(Material.POPPED_CHORUS_FRUIT);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Weapon.color("&#E996F8Jumbo Rocket"));
        long secs = refuelMillis() / 1000L;
        meta.setLore(List.of(
                Weapon.color("&7A self refueling elytra rocket"),
                "",
                Weapon.color("&#E996F8Refueling Rocket Rides - Tier " + plugin.getConfig().getInt("jumbo-rocket.flight-duration", 3)),
                Weapon.color("&fUse while flying, refuels every &#E996F8" + secs + "&f seconds"),
                ""));
        meta.setItemModel(NamespacedKey.fromString("kingsssn3:jumbo_rocket"));
        meta.setMaxStackSize(maxCharges());
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(markKey(), PersistentDataType.BYTE, (byte) 1);
        pdc.set(idKey(), PersistentDataType.STRING, UUID.randomUUID().toString());
        item.setItemMeta(meta);
        return withCharges(item, maxCharges(), 0L, System.currentTimeMillis());
    }

    private ItemStack withCharges(ItemStack item, int charges, long start, long now) {
        ItemStack out = item.clone();
        ItemMeta meta = out.getItemMeta();
        meta.setMaxStackSize(maxCharges());
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(chargesKey(), PersistentDataType.INTEGER, charges);
        pdc.set(startKey(), PersistentDataType.LONG, start);
        if (!pdc.has(idKey(), PersistentDataType.STRING)) pdc.set(idKey(), PersistentDataType.STRING, UUID.randomUUID().toString());
        out.setItemMeta(meta);
        out.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFloat(bar(charges, start, now)).build());
        out.setAmount(Math.max(1, charges));
        return out;
    }

    private float bar(int charges, long start, long now) {
        if (charges > 0) return Math.round((float) BAR_WIDTH * charges / maxCharges());
        double progress = Math.max(0, Math.min(1, (double) (now - start) / refuelMillis()));
        return EMPTY + (float) Math.floor(BAR_WIDTH * progress);
    }

    private ItemStack refresh(ItemStack item, long now) {
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        int max = maxCharges();
        int charges = Math.min(max, pdc.getOrDefault(chargesKey(), PersistentDataType.INTEGER, max));
        long start = pdc.getOrDefault(startKey(), PersistentDataType.LONG, 0L);
        if (charges < max) {
            long gained = (now - start) / refuelMillis();
            if (gained > 0) {
                charges = (int) Math.min(max, charges + gained);
                start = charges >= max ? 0L : start + gained * refuelMillis();
            }
        }
        ItemStack updated = withCharges(item, charges, start, now);
        return updated.equals(item) ? null : updated;
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();
            for (int slot = 0; slot < 41; slot++) {
                ItemStack item = inv.getItem(slot);
                if (!isRocket(item)) continue;
                ItemStack updated = refresh(item, now);
                if (updated != null) inv.setItem(slot, updated);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        if (!isRocket(item)) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!p.isGliding()) return;
        long now = System.currentTimeMillis();
        ItemStack current = refresh(item, now);
        if (current == null) current = item;
        PersistentDataContainer pdc = current.getItemMeta().getPersistentDataContainer();
        int max = maxCharges();
        int charges = pdc.getOrDefault(chargesKey(), PersistentDataType.INTEGER, max);
        long start = pdc.getOrDefault(startKey(), PersistentDataType.LONG, 0L);
        if (charges <= 0) return;
        ItemStack boost = new ItemStack(Material.FIREWORK_ROCKET);
        FireworkMeta fm = (FireworkMeta) boost.getItemMeta();
        fm.setPower(Math.max(0, Math.min(127, plugin.getConfig().getInt("jumbo-rocket.flight-duration", 3))));
        boost.setItemMeta(fm);
        if (p.fireworkBoost(boost) == null) return;
        long nextStart = charges >= max ? now : start;
        ItemStack updated = withCharges(current, charges - 1, nextStart, now);
        EquipmentSlot hand = e.getHand() == null ? EquipmentSlot.HAND : e.getHand();
        p.getInventory().setItem(hand, updated);
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        for (ItemStack i : e.getInventory().getMatrix()) {
            if (isRocket(i)) {
                e.getInventory().setResult(null);
                return;
            }
        }
        if (e.getRecipe() instanceof ShapedRecipe shaped && shaped.getKey().equals(recipeKey())) {
            ItemStack preview = create();
            preview.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFloat(PREVIEW).build());
            e.getInventory().setResult(preview);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent e) {
        if (!(e.getBlock().getState() instanceof Crafter crafter)) return;
        for (ItemStack i : crafter.getInventory().getContents()) {
            if (isRocket(i)) {
                e.setCancelled(true);
                return;
            }
        }
    }
}

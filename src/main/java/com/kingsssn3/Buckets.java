package com.kingsssn3;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.FoodProperties;
import io.papermc.paper.datacomponent.item.consumable.ConsumeEffect;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Crafter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.UUID;

public final class Buckets implements Listener {
    public enum Type {
        MALK("carrot_soup", "&#E996F8Bucket of Malk", List.of(
                "&7A bottomless bucket of golden carrot soup",
                "",
                "&#E996F8Infinitely Edible - 2 Charges",
                "&fRestores the same as a &f&lGolden Carrot",
                "&fGains a charge every &#E996F8&l20&f seconds"),
                2, 20_000L, 6, 14.4f, false, List.of()),
        GREED("gapple_soup", "&#E996F8Bucket of Infinite Greed", List.of(
                "&7A bottomless bucket of golden apple soup",
                "",
                "&#E996F8Infinitely Edible - 2 Charges",
                "&fRestores the same as a &f&lGolden Apple, effects included",
                "&fGains a charge every &#E996F8&l6&f seconds"),
                2, 6_000L, 4, 9.6f, true, List.of(
                        new PotionEffect(PotionEffectType.REGENERATION, 100, 1),
                        new PotionEffect(PotionEffectType.ABSORPTION, 2400, 0)));

        public final String id;
        public final String name;
        public final List<String> lore;
        public final int maxCharges;
        public final long chargeMillis;
        public final int nutrition;
        public final float saturation;
        public final boolean alwaysEat;
        public final List<PotionEffect> effects;

        Type(String id, String name, List<String> lore, int maxCharges, long chargeMillis,
             int nutrition, float saturation, boolean alwaysEat, List<PotionEffect> effects) {
            this.id = id;
            this.name = name;
            this.lore = lore;
            this.maxCharges = maxCharges;
            this.chargeMillis = chargeMillis;
            this.nutrition = nutrition;
            this.saturation = saturation;
            this.alwaysEat = alwaysEat;
            this.effects = effects;
        }
    }

    private static final int BAR_WIDTH = 13;

    private final KingsSSN3 plugin;
    private final NamespacedKey malkRecipe;

    public Buckets(KingsSSN3 plugin) {
        this.plugin = plugin;
        this.malkRecipe = plugin.key("bucket_of_malk");
    }

    public void start() {
        registerRecipe();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public boolean malkCraftable() {
        Boolean edited = plugin.edits().bool("bucket-of-malk.craftable");
        return edited != null ? edited : plugin.getConfig().getBoolean("bucket-of-malk.craftable", true);
    }

    public boolean malkInRecipeBook() {
        Boolean edited = plugin.edits().bool("bucket-of-malk.recipe-book");
        return edited != null ? edited : plugin.getConfig().getBoolean("bucket-of-malk.recipe-book", true);
    }

    public void registerRecipe() {
        if (Bukkit.getRecipe(malkRecipe) != null) Bukkit.removeRecipe(malkRecipe, true);
        if (malkCraftable()) {
            ShapedRecipe r = new ShapedRecipe(malkRecipe, create(Type.MALK));
            r.shape(" C ", "CEC", " M ");
            r.setIngredient('C', Material.GOLDEN_CARROT);
            r.setIngredient('E', Material.ENCHANTED_GOLDEN_APPLE);
            r.setIngredient('M', Material.MILK_BUCKET);
            Bukkit.addRecipe(r, true);
        }
        refreshRecipeBook();
    }

    public void refreshRecipeBook() {
        for (org.bukkit.entity.Player p : Bukkit.getOnlinePlayers()) showInBook(p);
    }

    private void showInBook(org.bukkit.entity.Player p) {
        if (Bukkit.getRecipe(malkRecipe) != null && malkInRecipeBook()) p.discoverRecipe(malkRecipe);
        else p.undiscoverRecipe(malkRecipe);
    }

    @org.bukkit.event.EventHandler
    public void onJoinBook(org.bukkit.event.player.PlayerJoinEvent e) {
        showInBook(e.getPlayer());
    }

    public void stop() {
        Bukkit.removeRecipe(malkRecipe);
    }

    private NamespacedKey typeKey() { return plugin.key("bucket_type"); }
    private NamespacedKey chargesKey() { return plugin.key("bucket_charges"); }
    private NamespacedKey startKey() { return plugin.key("bucket_charge_start"); }
    private NamespacedKey idKey() { return plugin.key("bucket_id"); }

    public Type typeOf(ItemStack i) {
        if (i == null || !i.hasItemMeta()) return null;
        String t = i.getItemMeta().getPersistentDataContainer().get(typeKey(), PersistentDataType.STRING);
        if (t == null) return null;
        for (Type type : Type.values()) if (type.id.equals(t)) return type;
        return null;
    }

    public ItemStack create(Type type) {
        ItemStack item = new ItemStack(Material.POPPED_CHORUS_FRUIT, type.maxCharges);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Weapon.color(type.name));
        meta.setLore(type.lore.stream().map(Weapon::color).toList());
        meta.setItemModel(NamespacedKey.fromString("kingsssn3:" + type.id));
        meta.setMaxStackSize(type.maxCharges);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(typeKey(), PersistentDataType.STRING, type.id);
        pdc.set(chargesKey(), PersistentDataType.INTEGER, type.maxCharges);
        pdc.set(startKey(), PersistentDataType.LONG, 0L);
        item.setItemMeta(meta);
        setEdible(item, type, type.maxCharges);
        return item;
    }

    private void setEdible(ItemStack item, Type type, int charges) {
        item.setData(DataComponentTypes.FOOD, FoodProperties.food()
                .nutrition(type.nutrition).saturation(type.saturation).canAlwaysEat(type.alwaysEat).build());
        if (charges > 0) {
            Consumable.Builder c = Consumable.consumable()
                    .consumeSeconds(1.6f).animation(ItemUseAnimation.EAT).hasConsumeParticles(true);
            if (!type.effects.isEmpty()) c.addEffect(ConsumeEffect.applyStatusEffects(type.effects, 1.0f));
            item.setData(DataComponentTypes.CONSUMABLE, c.build());
        } else {
            item.unsetData(DataComponentTypes.CONSUMABLE);
        }
        float bar = Math.round((float) BAR_WIDTH * Math.max(0, charges) / type.maxCharges);
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFloat(bar).build());
    }

    private ItemStack withCharges(ItemStack item, Type type, int charges, long start) {
        ItemStack out = item.clone();
        ItemMeta meta = out.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(chargesKey(), PersistentDataType.INTEGER, charges);
        pdc.set(startKey(), PersistentDataType.LONG, start);
        if (!pdc.has(idKey(), PersistentDataType.STRING)) pdc.set(idKey(), PersistentDataType.STRING, UUID.randomUUID().toString());
        out.setItemMeta(meta);
        setEdible(out, type, charges);
        out.setAmount(Math.max(1, charges));
        return out;
    }

    private ItemStack refresh(ItemStack item, Type type, long now) {
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        int charges = pdc.getOrDefault(chargesKey(), PersistentDataType.INTEGER, type.maxCharges);
        long start = pdc.getOrDefault(startKey(), PersistentDataType.LONG, 0L);
        boolean hasId = pdc.has(idKey(), PersistentDataType.STRING) && item.hasData(DataComponentTypes.CUSTOM_MODEL_DATA);
        if (charges >= type.maxCharges) return hasId ? null : withCharges(item, type, charges, start);
        long gained = (now - start) / type.chargeMillis;
        if (gained <= 0) return hasId ? null : withCharges(item, type, charges, start);
        int next = (int) Math.min(type.maxCharges, charges + gained);
        long nextStart = next >= type.maxCharges ? 0L : start + gained * type.chargeMillis;
        return withCharges(item, type, next, nextStart);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();
            for (int slot = 0; slot < 36; slot++) refreshSlot(inv, slot, inv.getItem(slot), now);
            ItemStack off = inv.getItemInOffHand();
            Type t = typeOf(off);
            if (t != null) {
                ItemStack updated = refresh(off, t, now);
                if (updated != null) inv.setItemInOffHand(updated);
            }
        }
    }

    private void refreshSlot(PlayerInventory inv, int slot, ItemStack item, long now) {
        Type t = typeOf(item);
        if (t == null) return;
        ItemStack updated = refresh(item, t, now);
        if (updated != null) inv.setItem(slot, updated);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEat(PlayerItemConsumeEvent e) {
        ItemStack item = e.getItem();
        Type type = typeOf(item);
        if (type == null) return;
        long now = System.currentTimeMillis();
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        int charges = pdc.getOrDefault(chargesKey(), PersistentDataType.INTEGER, type.maxCharges);
        long start = pdc.getOrDefault(startKey(), PersistentDataType.LONG, 0L);
        if (charges <= 0) {
            e.setCancelled(true);
            return;
        }
        long nextStart = charges >= type.maxCharges ? now : start;
        ItemStack updated = withCharges(item, type, charges - 1, nextStart);
        String id = pdc.get(idKey(), PersistentDataType.STRING);
        Player p = e.getPlayer();
        int slot = e.getHand() == EquipmentSlot.OFF_HAND ? 40 : p.getInventory().getHeldItemSlot();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            ItemStack cur = p.getInventory().getItem(slot);
            if (cur == null || cur.getType() == Material.AIR || sameBucket(cur, id)) {
                p.getInventory().setItem(slot, updated);
            } else {
                p.getInventory().addItem(updated).values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
            }
        });
    }

    private boolean sameBucket(ItemStack i, String id) {
        if (typeOf(i) == null) return false;
        String other = i.getItemMeta().getPersistentDataContainer().get(idKey(), PersistentDataType.STRING);
        return id == null ? other == null : id.equals(other);
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent e) {
        for (ItemStack i : e.getInventory().getMatrix()) {
            if (typeOf(i) != null) {
                e.getInventory().setResult(null);
                return;
            }
        }
        Recipe recipe = e.getRecipe();
        if (recipe instanceof ShapedRecipe shaped && shaped.getKey().equals(malkRecipe)) {
            e.getInventory().setResult(withCharges(create(Type.MALK), Type.MALK, Type.MALK.maxCharges, 0L));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent e) {
        if (!(e.getBlock().getState() instanceof Crafter crafter)) return;
        for (ItemStack i : crafter.getInventory().getContents()) {
            if (typeOf(i) != null) {
                e.setCancelled(true);
                return;
            }
        }
    }
}

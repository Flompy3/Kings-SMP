package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AdminMenu implements Listener {
    private static final int SIZE = 54;
    private static final int EDIT_AREA = 27;
    private static final String HEARTS = "hearts";

    private enum View { LIST, MANAGE, RECIPE, CONTENTS, ROCKET, MALK, GREED }

    private final KingsSSN3 plugin;

    public AdminMenu(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    private static final class Holder implements InventoryHolder {
        private final View view;
        private final String id;
        private final Map<Integer, String> targets = new HashMap<>();
        private Inventory inventory;

        Holder(View view, String id) {
            this.view = view;
            this.id = id;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private Inventory create(Holder h, String title) {
        Inventory inv = Bukkit.createInventory(h, SIZE, Weapon.color(title));
        h.inventory = inv;
        return inv;
    }

    private RitualRecipe recipe(String id) {
        return HEARTS.equals(id) ? plugin.heartRecipe() : plugin.recipes().get(id);
    }

    public void open(Player p) {
        Holder h = new Holder(View.LIST, null);
        Inventory inv = create(h, "&5Ritual Admin");
        ItemStack filler = filler();
        for (int i = 45; i < SIZE; i++) inv.setItem(i, filler);
        List<String> ids = new ArrayList<>();
        ids.add(HEARTS);
        ids.addAll(plugin.recipeIds());
        int slot = 0;
        for (String id : ids) {
            if (slot >= 45) break;
            RitualRecipe r = recipe(id);
            if (r == null) continue;
            List<String> lore = new ArrayList<>();
            lore.add(HEARTS.equals(id) ? (plugin.rituals().activeFor(id) != null ? "&eRitual in progress" : "&7Admin only")
                    : plugin.rituals().status(r));
            lore.add("&7Time: &f" + minutes(r) + " min");
            lore.add("&7Dimension: &f" + RitualRecipe.dimensionName(r.dimension()));
            lore.add("");
            lore.add("&eClick to manage");
            inv.setItem(slot, relabel(icon(r), r.displayName(), lore));
            h.targets.put(slot, id);
            slot++;
        }
        inv.setItem(47, button(Material.LIME_DYE, "&aRelease all", List.of("&7Players can start every ritual")));
        inv.setItem(49, button(Material.BARRIER, "&cClose", List.of()));
        inv.setItem(51, button(Material.GRAY_DYE, "&7Unrelease all", List.of("&7No ritual can be started by players")));
        JumboRocket rocket = plugin.rocket();
        ItemStack rocketIcon = rocket.create();
        inv.setItem(45, relabel(rocketIcon, "&#E996F8Jumbo Rocket", List.of(
                rocket.craftable() ? "&aCraftable" : "&cNot craftable",
                "&7Charges: &f" + rocket.charges(), "&7Refuel: &f" + rocket.refuelSeconds() + " s", "", "&eClick to manage")));
        Buckets buckets = plugin.buckets();
        ItemStack malkIcon = buckets.create(Buckets.Type.MALK);
        inv.setItem(46, relabel(malkIcon, "&6Bucket of Malk", List.of(
                buckets.malkCraftable() ? "&aCraftable" : "&cNot craftable",
                buckets.malkInRecipeBook() ? "&7In recipe book" : "&7Hidden from recipe book", "", "&eClick to manage")));
        p.openInventory(inv);
    }

    private void malkPage(Player p) {
        Buckets buckets = plugin.buckets();
        Holder h = new Holder(View.MALK, null);
        Inventory inv = create(h, "&6Bucket of Malk");
        ItemStack filler = filler();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, filler);
        inv.setItem(4, buckets.create(Buckets.Type.MALK));
        boolean on = buckets.malkCraftable();
        inv.setItem(19, button(on ? Material.LIME_DYE : Material.GRAY_DYE, on ? "&aCraftable" : "&7Not craftable",
                List.of(on ? "&7Click to turn the crafting recipe off" : "&7Click to turn the crafting recipe on")));
        inv.setItem(21, button(Material.CHEST, "&dGive me one", List.of("&7Puts a Bucket of Malk in your inventory")));
        boolean book = buckets.malkInRecipeBook();
        inv.setItem(23, button(book ? Material.KNOWLEDGE_BOOK : Material.BOOK, book ? "&aIn recipe book: ON" : "&7In recipe book: OFF",
                List.of(book ? "&7Click to hide it from the recipe book" : "&7Click to show it in the recipe book",
                        "&7Crafting by hand works either way")));
        inv.setItem(25, button(Material.CRAFTING_TABLE, "&6Recipe", List.of(
                "&7- | Golden Carrot | -",
                "&7Golden Carrot | Enchanted Golden Apple | Golden Carrot",
                "&7- | Milk Bucket | -")));
        inv.setItem(43, button(Material.TNT, "&cUndo GUI edits", List.of("&7Settings go back to config.yml")));
        inv.setItem(49, button(Material.ARROW, "&7Back", List.of()));
        p.openInventory(inv);
    }

    private void malkClick(Player p, int slot) {
        Buckets buckets = plugin.buckets();
        switch (slot) {
            case 19 -> {
                plugin.edits().set("bucket-of-malk.craftable", !buckets.malkCraftable());
                buckets.registerRecipe();
            }
            case 21 -> plugin.rituals().giveItem(p, buckets.create(Buckets.Type.MALK));
            case 23 -> {
                plugin.edits().set("bucket-of-malk.recipe-book", !buckets.malkInRecipeBook());
                buckets.refreshRecipeBook();
            }
            case 43 -> {
                plugin.edits().clear("bucket-of-malk");
                buckets.registerRecipe();
            }
            case 49 -> {
                open(p);
                return;
            }
            default -> {
                return;
            }
        }
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
        malkPage(p);
    }

    private void rocketPage(Player p) {
        JumboRocket rocket = plugin.rocket();
        Holder h = new Holder(View.ROCKET, null);
        Inventory inv = create(h, "&5Jumbo Rocket");
        ItemStack filler = filler();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, filler);
        inv.setItem(4, rocket.create());
        boolean on = rocket.craftable();
        inv.setItem(19, button(on ? Material.LIME_DYE : Material.GRAY_DYE, on ? "&aCraftable" : "&7Not craftable",
                List.of(on ? "&7Click to turn the crafting recipe off" : "&7Click to turn the crafting recipe on")));
        inv.setItem(21, button(Material.CHEST, "&dGive me one", List.of("&7Puts a Jumbo Rocket in your inventory")));
        inv.setItem(23, button(Material.FIREWORK_ROCKET, "&eCharges: &f" + rocket.charges(),
                List.of("&7Left-click: +1", "&7Right-click: -1")));
        inv.setItem(25, button(Material.CLOCK, "&eRefuel: &f" + rocket.refuelSeconds() + " s",
                List.of("&7Left-click: +1 s", "&7Right-click: -1 s", "&7Shift + click: 5 s")));
        boolean book = rocket.inRecipeBook();
        inv.setItem(29, button(book ? Material.KNOWLEDGE_BOOK : Material.BOOK, book ? "&aIn recipe book: ON" : "&7In recipe book: OFF",
                List.of(book ? "&7Click to hide it from the recipe book" : "&7Click to show it in the recipe book",
                        "&7Crafting by hand works either way")));
        inv.setItem(31, button(Material.CRAFTING_TABLE, "&6Recipe", List.of(
                "&7Redstone Block | Redstone Block | -",
                "&7Redstone Block | Enchanted Golden Apple | Fire Charge",
                "&7- | Fire Charge | TNT")));
        inv.setItem(43, button(Material.TNT, "&cUndo GUI edits", List.of("&7Settings go back to config.yml")));
        inv.setItem(49, button(Material.ARROW, "&7Back", List.of()));
        p.openInventory(inv);
    }

    private void rocketClick(Player p, int slot, ClickType click) {
        JumboRocket rocket = plugin.rocket();
        switch (slot) {
            case 19 -> {
                plugin.edits().setRocket("craftable", !rocket.craftable());
                rocket.registerRecipe();
            }
            case 21 -> {
                plugin.rituals().giveItem(p, rocket.create());
            }
            case 29 -> {
                plugin.edits().setRocket("recipe-book", !rocket.inRecipeBook());
                rocket.refreshRecipeBook();
            }
            case 23 -> plugin.edits().setRocket("max-charges", Math.max(1, rocket.charges() + (click.isRightClick() ? -1 : 1)));
            case 25 -> {
                int step = click.isShiftClick() ? 5 : 1;
                plugin.edits().setRocket("refuel-seconds", Math.max(1, rocket.refuelSeconds() + (click.isRightClick() ? -step : step)));
            }
            case 43 -> {
                plugin.edits().clear("jumbo-rocket");
                rocket.registerRecipe();
                rocket.refreshRecipeBook();
            }
            case 49 -> {
                open(p);
                return;
            }
            default -> {
                return;
            }
        }
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
        rocketPage(p);
    }

    private void manage(Player p, String id) {
        RitualRecipe r = recipe(id);
        if (r == null) { open(p); return; }
        boolean hearts = HEARTS.equals(id);
        Holder h = new Holder(View.MANAGE, id);
        Inventory inv = create(h, "&5Manage Ritual");
        ItemStack filler = filler();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, filler);
        Ritual active = plugin.rituals().activeFor(id);

        List<String> info = new ArrayList<>();
        info.add("&7Id: &f" + id);
        info.add("&7Time: &f" + minutes(r) + " min");
        info.add("&7Dimension: &f" + RitualRecipe.dimensionName(r.dimension()));
        if (!r.ingredients().isEmpty()) {
            info.add("&7Ingredients:");
            for (RitualRecipe.Ingredient ing : r.ingredients()) info.add("&8- &f" + ing.describe());
        }
        inv.setItem(4, relabel(icon(r), r.displayName(), info));

        if (!hearts) {
            boolean released = plugin.rituals().isReleased(id);
            inv.setItem(19, button(released ? Material.LIME_DYE : Material.GRAY_DYE,
                    released ? "&aReleased" : "&7Not released",
                    List.of(released ? "&7Click to unrelease" : "&7Click to release (announced in chat)")));
        }
        inv.setItem(21, button(Material.BEACON, "&dStart ritual here",
                List.of("&7Starts where you stand, takes no items,", "&7nobody has to stay next to it.",
                        "&7The result drops on the spot.", active != null ? "&cAlready running" : "")));
        inv.setItem(23, button(Material.CLOCK, "&eTime: &f" + minutes(r) + " min",
                List.of("&7Left-click: +1 min", "&7Right-click: -1 min", "&7Shift + click: 5 min")));
        if (hearts) {
            int n = plugin.edits().heartAmount();
            inv.setItem(25, button(Material.RED_DYE, "&cHearts: &f" + n,
                    List.of("&7Left-click: +1", "&7Right-click: -1", "&7Shift + click: 5")));
        } else {
            inv.setItem(25, button(Material.CRAFTING_TABLE, "&6Edit recipe",
                    List.of("&7Change the ingredients players need")));
        }
        if (isShulker(r)) {
            inv.setItem(31, button(Material.SHULKER_BOX, "&bEdit contents", List.of("&7Change what is inside the box")));
        }
        if (active != null) {
            inv.setItem(37, button(Material.COMPASS, active.revealed() ? "&7Coordinates revealed" : "&bReveal coordinates",
                    List.of(active.revealed() ? "&7Already announced" : "&7Announce the full coordinates now")));
            inv.setItem(39, button(Material.BARRIER, "&cCancel ritual", List.of("&7Stops it; taken items are given back")));
        }
        if (!hearts && plugin.rituals().isCrafted(id)) {
            inv.setItem(41, button(Material.RECOVERY_COMPASS, "&aAllow crafting again",
                    List.of("&7It has been claimed; click to reopen it")));
        }
        inv.setItem(43, button(Material.TNT, "&cUndo GUI edits",
                List.of("&7Time, recipe and contents go back", "&7to config.yml")));
        inv.setItem(49, button(Material.ARROW, "&7Back", List.of()));
        p.openInventory(inv);
    }

    private void editor(Player p, String id, View view) {
        RitualRecipe r = recipe(id);
        if (r == null) { open(p); return; }
        Holder h = new Holder(view, id);
        Inventory inv = create(h, view == View.RECIPE ? "&6Edit Recipe" : "&bEdit Contents");
        ItemStack filler = filler();
        for (int i = EDIT_AREA; i < SIZE; i++) inv.setItem(i, filler);
        List<ItemStack> start = view == View.RECIPE ? ingredientItems(r) : contentItems(r);
        for (int i = 0; i < start.size() && i < EDIT_AREA; i++) inv.setItem(i, start.get(i));
        List<String> help = new ArrayList<>(List.of(
                "&7Shift-click an item in your inventory", "&7to add a copy (yours is kept).",
                "&7Click a slot with an item on your cursor", "&7to put a copy there.",
                "&7Left-click an item: +1, right-click: -1", "&7Shift-click an item here: remove it"));
        if (view == View.RECIPE) {
            help.add("");
            help.add("&7Any pottery sherd counts as \"any sherd\".");
            help.add("&7Heart items and Buckets of Malk work.");
            help.add("&7The ritual book shows up to 6 ingredients.");
        }
        inv.setItem(49, button(Material.PAPER, "&fHow to edit", help));
        inv.setItem(45, button(Material.ARROW, "&7Back without saving", List.of()));
        inv.setItem(53, button(Material.LIME_CONCRETE, "&aSave", List.of()));
        p.openInventory(inv);
    }

    private List<ItemStack> ingredientItems(RitualRecipe r) {
        List<ItemStack> out = new ArrayList<>();
        for (RitualRecipe.Ingredient ing : r.ingredients()) {
            ItemStack base = switch (ing.kind()) {
                case ITEM -> new ItemStack(ing.material());
                case ANY_SHERD -> relabel(new ItemStack(Material.ANGLER_POTTERY_SHERD), "&fAny pottery sherd", List.of());
                case HEART -> plugin.hearts().create(1);
                case MALK -> plugin.buckets().create(Buckets.Type.MALK);
            };
            int left = ing.amount();
            int max = ing.kind() == RitualRecipe.Kind.MALK ? 1 : Math.max(1, base.getMaxStackSize());
            while (left > 0) {
                ItemStack part = base.clone();
                part.setAmount(Math.min(left, max));
                out.add(part);
                left -= part.getAmount();
            }
        }
        return out;
    }

    private List<ItemStack> contentItems(RitualRecipe r) {
        List<ItemStack> out = new ArrayList<>();
        ItemStack result = r.result().get();
        if (result.getItemMeta() instanceof BlockStateMeta meta && meta.getBlockState() instanceof org.bukkit.block.ShulkerBox box) {
            for (ItemStack i : box.getInventory().getContents()) if (i != null && !i.getType().isAir()) out.add(i.clone());
        }
        return out;
    }

    private boolean isShulker(RitualRecipe r) {
        return r.weapon() == null && !HEARTS.equals(r.id()) && Tag.SHULKER_BOXES.isTagged(r.result().get().getType());
    }

    private static long minutes(RitualRecipe r) {
        return Math.max(1, r.seconds() / 60);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (!p.hasPermission("kingsssn3.admin")) { e.setCancelled(true); p.closeInventory(); return; }
        boolean top = e.getRawSlot() >= 0 && e.getRawSlot() < SIZE;
        boolean editor = h.view == View.RECIPE || h.view == View.CONTENTS;
        if (!editor) {
            e.setCancelled(true);
            if (top) click(p, h, e.getRawSlot(), e.getClick());
            return;
        }
        Inventory inv = e.getView().getTopInventory();
        if (!top) {
            if (e.isShiftClick()) {
                e.setCancelled(true);
                ItemStack cur = e.getCurrentItem();
                if (cur == null || cur.getType().isAir()) return;
                for (int i = 0; i < EDIT_AREA; i++) {
                    if (inv.getItem(i) == null) { inv.setItem(i, cur.clone()); return; }
                }
                p.sendMessage(Weapon.color("&cThe edit area is full."));
            }
            return;
        }
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot >= EDIT_AREA) {
            if (slot == 45) manage(p, h.id);
            if (slot == 53) save(p, h, inv);
            return;
        }
        ItemStack cursor = e.getCursor();
        ItemStack here = inv.getItem(slot);
        if (cursor != null && !cursor.getType().isAir()) {
            inv.setItem(slot, cursor.clone());
            return;
        }
        if (here == null) return;
        if (e.isShiftClick()) {
            inv.setItem(slot, null);
        } else if (e.isLeftClick()) {
            if (here.getAmount() < here.getMaxStackSize()) here.setAmount(here.getAmount() + 1);
        } else if (e.isRightClick()) {
            if (here.getAmount() <= 1) inv.setItem(slot, null);
            else here.setAmount(here.getAmount() - 1);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder)) return;
        for (int s : e.getRawSlots()) if (s < SIZE) { e.setCancelled(true); return; }
    }

    private void click(Player p, Holder h, int slot, ClickType click) {
        if (h.view == View.LIST) {
            if (slot == 49) { p.closeInventory(); return; }
            if (slot == 45) { rocketPage(p); return; }
            if (slot == 46) { malkPage(p); return; }
            if (slot == 47 || slot == 51) {
                boolean release = slot == 47;
                int n = 0;
                for (String id : plugin.recipeIds()) {
                    if (release ? plugin.rituals().release(id) : plugin.rituals().unrelease(id)) n++;
                }
                if (release && n > 0) plugin.broadcast("All ritual recipes have been released!");
                p.sendMessage(Weapon.color("&a" + n + " ritual(s) " + (release ? "released." : "unreleased.")));
                open(p);
                return;
            }
            String id = h.targets.get(slot);
            if (id != null) manage(p, id);
            return;
        }
        if (h.view == View.MALK) {
            malkClick(p, slot);
            return;
        }
        if (h.view == View.ROCKET) {
            rocketClick(p, slot, click);
            return;
        }
        String id = h.id;
        RitualRecipe r = recipe(id);
        if (r == null) { open(p); return; }
        boolean hearts = HEARTS.equals(id);
        Ritual active = plugin.rituals().activeFor(id);
        switch (slot) {
            case 19 -> {
                if (hearts) return;
                if (plugin.rituals().isReleased(id)) {
                    plugin.rituals().unrelease(id);
                } else {
                    plugin.rituals().release(id);
                    plugin.broadcast("The recipe for " + r.displayName() + " &rhas been released!");
                }
            }
            case 21 -> {
                p.closeInventory();
                String err = plugin.rituals().adminStart(p, r, r.seconds());
                if (err != null) p.sendMessage(Weapon.color("&c" + err));
                return;
            }
            case 23 -> {
                int step = click.isShiftClick() ? 5 : 1;
                long now = minutes(r);
                long next = click.isRightClick() ? Math.max(1, now - step) : now + step;
                plugin.edits().setMinutes(id, (int) next);
                plugin.reloadRituals();
            }
            case 25 -> {
                if (hearts) {
                    int step = click.isShiftClick() ? 5 : 1;
                    int now = plugin.edits().heartAmount();
                    plugin.edits().setHeartAmount(click.isRightClick() ? Math.max(1, now - step) : now + step);
                } else {
                    editor(p, id, View.RECIPE);
                    return;
                }
            }
            case 31 -> {
                if (isShulker(r)) { editor(p, id, View.CONTENTS); return; }
            }
            case 37 -> {
                if (active != null) plugin.rituals().reveal(active);
            }
            case 39 -> {
                if (active != null) plugin.rituals().fail(active, "cancelled by an admin", false);
            }
            case 41 -> {
                if (!hearts && plugin.rituals().isCrafted(id)) {
                    plugin.rituals().reset(id);
                    p.sendMessage(Weapon.color("&a" + r.displayName() + " &acan be crafted again."));
                }
            }
            case 43 -> {
                int amount = plugin.edits().heartAmount();
                plugin.edits().clear(id);
                if (hearts) plugin.edits().setHeartAmount(amount);
                plugin.reloadRituals();
                p.sendMessage(Weapon.color("&aGUI edits for " + r.displayName() + " &aremoved."));
            }
            case 49 -> {
                open(p);
                return;
            }
            default -> {
                return;
            }
        }
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
        manage(p, id);
    }

    private void save(Player p, Holder h, Inventory inv) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < EDIT_AREA; i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && !it.getType().isAir()) items.add(it.clone());
        }
        if (h.view == View.CONTENTS) {
            plugin.edits().setContents(h.id, items);
        } else {
            Map<String, Integer> tokens = new LinkedHashMap<>();
            for (ItemStack it : items) tokens.merge(token(it), it.getAmount(), Integer::sum);
            List<String> out = new ArrayList<>();
            tokens.forEach((k, v) -> out.add(k + ":" + v));
            plugin.edits().setIngredients(h.id, out);
        }
        plugin.reloadRituals();
        p.sendMessage(Weapon.color("&aSaved."));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.4f);
        manage(p, h.id);
    }

    private String token(ItemStack it) {
        if (plugin.hearts().isHeart(it)) return "HEART";
        if (plugin.buckets().typeOf(it) == Buckets.Type.MALK) return "BUCKET_OF_MALK";
        if (Tag.ITEMS_DECORATED_POT_SHERDS.isTagged(it.getType())) return "ANY_SHERD";
        return it.getType().name();
    }

    private ItemStack icon(RitualRecipe r) {
        if (HEARTS.equals(r.id())) return plugin.hearts().create(1);
        ItemStack i = r.icon();
        i.setAmount(1);
        return i;
    }

    private ItemStack relabel(ItemStack item, String name, List<String> lore) {
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(Weapon.color(name));
        meta.setLore(lore.stream().map(Weapon::color).toList());
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack button(Material m, String name, List<String> lore) {
        return relabel(new ItemStack(m), name, lore);
    }

    private ItemStack filler() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        meta.setHideTooltip(true);
        item.setItemMeta(meta);
        return item;
    }
}

package com.kingsssn3;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class RitualMenu implements Listener {
    private static final Key GUI = Key.key("kingsssn3", "gui");
    private static final int SIZE = 54;
    private static final int PER_PAGE = 3;
    private static final int UP = 8, DOWN = 53;
    private static final int[] PROCEED = {17, 26};
    private static final int[] CANCEL = {35, 44};
    private static final String NARROW = "!2\"4'2(4)4*4,2.2:2;2<5>5@7I4[4]4`3f5i2k5l3t4{4|2}4~7";
    private final KingsSSN3 plugin;

    public RitualMenu(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    private static final class Holder implements InventoryHolder {
        private final List<RitualRecipe> list = new ArrayList<>();
        private int page;
        private String selected;
        private org.bukkit.Location table;
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        RitualRecipe at(int row) {
            int index = page * PER_PAGE + row / 2;
            return row < 6 && index < list.size() ? list.get(index) : null;
        }

        int pages() {
            return Math.max(1, (list.size() + PER_PAGE - 1) / PER_PAGE);
        }
    }

    public static org.bukkit.Location viewingTable(Player p) {
        return p.getOpenInventory().getTopInventory().getHolder() instanceof Holder h ? h.table : null;
    }

    public void open(Player p) {
        open(p, null);
    }

    public void open(Player p, org.bukkit.Location table) {
        Holder h = new Holder();
        h.table = table;
        boolean admin = p.hasPermission("kingsssn3.admin");
        for (RitualRecipe r : plugin.recipes().values()) {
            if (admin || plugin.rituals().isReleased(r.id())) h.list.add(r);
        }
        show(p, h);
    }

    private void show(Player p, Holder h) {
        h.page = Math.max(0, Math.min(h.page, h.pages() - 1));
        Inventory inv = Bukkit.createInventory(h, SIZE, title(p, h));
        h.inventory = inv;
        for (int row = 0; row < 6; row += 2) {
            RitualRecipe r = h.at(row);
            if (r != null) fill(p, inv, row * 9, r);
        }
        String pageLine = "&7Page " + (h.page + 1) + "/" + h.pages();
        if (h.page > 0) inv.setItem(UP, blank("&fScroll up", pageLine));
        if (h.page + 1 < h.pages()) inv.setItem(DOWN, blank("&fScroll down", pageLine));
        RitualRecipe chosen = selected(h);
        String proceedLine;
        if (chosen == null) {
            proceedLine = h.list.isEmpty() ? "&7No rituals are available right now" : "&7Select a ritual first";
        } else {
            String problem = plugin.rituals().problem(p, chosen);
            proceedLine = problem == null ? "&aBegin the " + chosen.displayName() + " &aritual here" : "&c" + problem;
        }
        ItemStack proceed = blank("&fProceed", proceedLine);
        for (int s : PROCEED) inv.setItem(s, proceed);
        ItemStack cancel = blank("&fCancel");
        for (int s : CANCEL) inv.setItem(s, cancel);
        p.openInventory(inv);
    }

    private void fill(Player p, Inventory inv, int base, RitualRecipe r) {
        List<String> info = new ArrayList<>();
        info.add("&7Ritual: &f" + Math.max(1, r.seconds() / 60) + " minutes");
        if (r.once()) info.add("&5Can only be crafted once");
        info.add(plugin.rituals().status(r));
        info.add("&eClick to select");
        ItemStack badge = blank(r.name(), info.toArray(new String[0]));
        for (int s : new int[]{0, 1, 2, 9, 10, 11, 12}) inv.setItem(base + s, badge);
        inv.setItem(base + 3, r.icon());
        int i = 0;
        for (RitualRecipe.Ingredient ing : r.ingredients()) {
            if (i >= 6) break;
            inv.setItem(base + (i < 3 ? 4 + i : 13 + (i - 3)), ingredientIcon(p, ing));
            i++;
        }
        World.Environment here = p.getWorld().getEnvironment();
        boolean ok = r.dimension() == null || r.dimension() == here;
        ItemStack dim = blank((ok ? "&a" : "&c") + "Ritual dimension: " + RitualRecipe.dimensionName(r.dimension()));
        inv.setItem(base + 7, dim);
        inv.setItem(base + 16, dim);
    }

    private ItemStack ingredientIcon(Player p, RitualRecipe.Ingredient ing) {
        ItemStack item = switch (ing.kind()) {
            case HEART -> plugin.hearts().create(1);
            case MALK -> plugin.buckets().create(Buckets.Type.MALK);
            case ANY_SHERD, ITEM -> new ItemStack(ing.material());
        };
        ItemMeta meta = item.getItemMeta();
        if (ing.kind() == RitualRecipe.Kind.ANY_SHERD) meta.setDisplayName(Weapon.color("&fAny Pottery Sherd"));
        if (ing.kind() != RitualRecipe.Kind.MALK) meta.setMaxStackSize(99);
        int have = Math.min(plugin.rituals().count(p, ing), ing.amount());
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add(Weapon.color((have >= ing.amount() ? "&a" : "&c") + "You have " + have + "/" + ing.amount()));
        meta.setLore(lore);
        item.setItemMeta(meta);
        if (ing.kind() != RitualRecipe.Kind.MALK) item.setAmount(Math.max(1, Math.min(99, ing.amount())));
        return item;
    }

    private RitualRecipe selected(Holder h) {
        if (h.selected == null) return null;
        for (RitualRecipe r : h.list) if (r.id().equals(h.selected)) return r;
        return null;
    }

    private ItemStack blank(String name, String... lore) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString("kingsssn3:blank"));
        meta.setDisplayName(Weapon.color(name));
        List<String> l = new ArrayList<>();
        for (String s : lore) l.add(Weapon.color(s));
        meta.setLore(l);
        item.setItemMeta(meta);
        return item;
    }

    private Component title(Player p, Holder h) {
        Title t = new Title(8);
        t.glyph('', 0, 176);
        for (int i = 0; i < PER_PAGE; i++) {
            RitualRecipe r = h.at(i * 2);
            if (r == null) continue;
            boolean sel = r.id().equals(h.selected);
            t.glyph((char) ('' + 2 * i + (sel ? 1 : 0)), 3, 148);
            int dim = r.dimension() == null ? 3 : switch (r.dimension()) {
                case NETHER -> 1;
                case THE_END -> 2;
                default -> 0;
            };
            t.glyph((char) ('' + i * 4 + dim), 134, 16);
            List<List<Run>> lines = wrap(runs(Weapon.color(r.name())), 50);
            int[] tops = switch (Math.min(3, lines.size())) {
                case 1 -> new int[]{2};
                case 2 -> new int[]{1, 3};
                default -> new int[]{0, 2, 4};
            };
            for (int l = 0; l < Math.min(3, lines.size()); l++) {
                List<Run> line = lines.get(l);
                int w = width(plain(line)) - 1;
                t.text(line, Key.key("kingsssn3", "gui_t" + (i * 5 + tops[l])), 33 - (w + 1) / 2);
            }
        }
        RitualRecipe chosen = selected(h);
        boolean ready = chosen != null && plugin.rituals().problem(p, chosen) == null;
        t.glyph(h.page > 0 ? '' : '', 151, 18);
        t.glyph(ready ? '' : '', 151, 18);
        t.glyph('', 151, 18);
        t.glyph(h.page + 1 < h.pages() ? '' : '', 151, 18);
        return t.build();
    }

    private record Run(String text, TextColor color) {}

    private static List<Run> runs(String legacy) {
        List<Run> out = new ArrayList<>();
        TextColor color = NamedTextColor.WHITE;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < legacy.length(); i++) {
            char c = legacy.charAt(i);
            if (c != '§' || i + 1 >= legacy.length()) {
                sb.append(c);
                continue;
            }
            char code = Character.toLowerCase(legacy.charAt(i + 1));
            TextColor next = null;
            int skip = 1;
            if (code == 'x' && i + 13 < legacy.length()) {
                StringBuilder hex = new StringBuilder();
                for (int k = 0; k < 6; k++) hex.append(legacy.charAt(i + 3 + k * 2));
                next = TextColor.fromHexString("#" + hex);
                skip = 13;
            } else {
                org.bukkit.ChatColor cc = org.bukkit.ChatColor.getByChar(code);
                if (cc != null && cc.isColor()) next = TextColor.color(cc.asBungee().getColor().getRGB() & 0xFFFFFF);
            }
            if (next != null) {
                if (sb.length() > 0) out.add(new Run(sb.toString(), color));
                sb.setLength(0);
                color = next;
            }
            i += skip;
        }
        if (sb.length() > 0) out.add(new Run(sb.toString(), color));
        return out;
    }

    private static String plain(List<Run> runs) {
        StringBuilder sb = new StringBuilder();
        for (Run r : runs) sb.append(r.text());
        return sb.toString();
    }

    private static List<List<Run>> wrap(List<Run> runs, int maxWidth) {
        List<Run> chars = new ArrayList<>();
        for (Run r : runs) for (char c : r.text().toCharArray()) chars.add(new Run(String.valueOf(c), r.color()));
        String text = plain(runs);
        List<List<Run>> lines = new ArrayList<>();
        int lineStart = -1;
        int lineEnd = -1;
        int i = 0;
        while (i < text.length()) {
            while (i < text.length() && text.charAt(i) == ' ') i++;
            if (i >= text.length()) break;
            int j = i;
            while (j < text.length() && text.charAt(j) != ' ') j++;
            if (lineStart < 0) {
                lineStart = i;
                lineEnd = j;
            } else if (width(text.substring(lineStart, j)) - 1 > maxWidth) {
                lines.add(merge(chars.subList(lineStart, lineEnd)));
                lineStart = i;
                lineEnd = j;
            } else {
                lineEnd = j;
            }
            i = j;
        }
        if (lineStart >= 0) lines.add(merge(chars.subList(lineStart, lineEnd)));
        return lines;
    }

    private static List<Run> merge(List<Run> chars) {
        List<Run> out = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        TextColor color = null;
        for (Run c : chars) {
            if (color != null && !color.equals(c.color())) {
                out.add(new Run(sb.toString(), color));
                sb.setLength(0);
            }
            color = c.color();
            sb.append(c.text());
        }
        if (sb.length() > 0) out.add(new Run(sb.toString(), color));
        return out;
    }

    private static int width(String s) {
        int w = 0;
        for (char c : s.toCharArray()) {
            if (c == ' ') {
                w += 4;
                continue;
            }
            int idx = NARROW.indexOf(c);
            w += idx >= 0 && idx % 2 == 0 ? NARROW.charAt(idx + 1) - '0' : 6;
        }
        return w;
    }

    private static final class Title {
        private final List<Component> parts = new ArrayList<>();
        private final StringBuilder glyphs = new StringBuilder();
        private int x;

        Title(int startX) {
            this.x = startX;
        }

        void moveTo(int target) {
            int dx = target - x;
            while (dx != 0) {
                int step = Math.min(8, 31 - Integer.numberOfLeadingZeros(Math.abs(dx)));
                glyphs.append((char) ((dx < 0 ? '' : '') + step));
                dx -= Integer.signum(dx) * (1 << step);
            }
            x = target;
        }

        void glyph(char c, int at, int width) {
            moveTo(at);
            glyphs.append(c);
            x += width + 1;
        }

        void text(List<Run> runs, Key font, int at) {
            moveTo(at);
            flush();
            for (Run r : runs) {
                TextComponent part = Component.text(r.text()).font(font).color(r.color());
                parts.add(part);
                x += width(r.text());
            }
        }

        private void flush() {
            if (glyphs.length() == 0) return;
            parts.add(Component.text(glyphs.toString()).font(GUI).color(NamedTextColor.WHITE));
            glyphs.setLength(0);
        }

        Component build() {
            flush();
            return Component.textOfChildren(parts.toArray(new Component[0]));
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        int slot = e.getRawSlot();
        int col = slot % 9;
        if (col < 8) {
            RitualRecipe r = h.at(slot / 9);
            if (r == null || r.id().equals(h.selected)) return;
            h.selected = r.id();
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
            Bukkit.getScheduler().runTask(plugin, () -> show(p, h));
        } else if (slot == UP && h.page > 0) {
            h.page--;
            Bukkit.getScheduler().runTask(plugin, () -> show(p, h));
        } else if (slot == DOWN && h.page + 1 < h.pages()) {
            h.page++;
            Bukkit.getScheduler().runTask(plugin, () -> show(p, h));
        } else if (slot == CANCEL[0] || slot == CANCEL[1]) {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
        } else if (slot == PROCEED[0] || slot == PROCEED[1]) {
            RitualRecipe r = selected(h);
            if (r == null) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                p.closeInventory();
                String err = plugin.rituals().begin(p, r, h.table);
                if (err != null) p.sendMessage(Weapon.color(plugin.getConfig().getString("messages.prefix", "") + "&c" + err));
            });
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onTable(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        if (!plugin.getConfig().getBoolean("ritual.menu-on-crafting-table", true)) return;
        Player p = e.getPlayer();
        Block b = e.getClickedBlock();
        if (b == null || b.getType() != Material.CRAFTING_TABLE || !p.isSneaking()) return;
        if (plugin.weaponOf(p.getInventory().getItemInMainHand()) != null) return;
        e.setCancelled(true);
        if (plugin.books() != null) plugin.books().spawn(b.getLocation());
        open(p, b.getLocation());
    }
}

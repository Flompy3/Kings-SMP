package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class RitualCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of("menu", "rituals", "start", "list", "trust", "untrust", "trusted",
            "release", "unrelease", "cancel", "reset", "give", "power", "tier", "reload", "begin", "reveal", "admin", "check");
    private static final List<String> RITUAL_ARG = List.of("start", "release", "unrelease", "cancel", "reset", "give", "begin", "reveal");
    private static final List<String> GIVE_EXTRAS = List.of("jumbo_rocket", "selector", "randomizer", "book");
    private static final String USAGE = "Usage: /kings <menu|rituals|start|list|trust|untrust|trusted|release|unrelease|cancel|reset|give|power|tier|reload|begin|reveal|admin|check>";
    private final KingsSSN3 plugin;
    private final KingsMenu menu;
    private final RitualMenu rituals;

    public RitualCommand(KingsSSN3 plugin, KingsMenu menu, RitualMenu rituals) {
        this.plugin = plugin;
        this.menu = menu;
        this.rituals = rituals;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String sub = a.length == 0 ? (s instanceof Player ? "menu" : "list") : a[0].toLowerCase();
        boolean admin = s.hasPermission("kingsssn3.admin");
        switch (sub) {
            case "menu" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
                menu.open(p);
            }
            case "rituals" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
                rituals.open(p);
            }
            case "list" -> list(s);
            case "trust", "untrust", "trusted" -> trust(s, sub, a);
            case "check" -> {
                if (!admin) { s.sendMessage(Weapon.color("&cNo permission.")); return true; }
                check(s);
            }
            case "admin" -> {
                if (!admin) { s.sendMessage(Weapon.color("&cNo permission.")); return true; }
                if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
                plugin.adminMenu().open(p);
            }
            case "start" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
                RitualRecipe r = recipe(s, a);
                if (r == null) return true;
                String err = plugin.rituals().begin(p, r);
                if (err != null) s.sendMessage(Weapon.color("&c" + err));
            }
            case "release", "unrelease", "cancel", "reset", "give", "power", "tier", "reload", "begin", "reveal" -> {
                if (!admin) { s.sendMessage(Weapon.color("&cNo permission.")); return true; }
                admin(s, sub, a);
            }
            default -> s.sendMessage(USAGE);
        }
        return true;
    }

    private void admin(CommandSender s, String sub, String[] a) {
        switch (sub) {
            case "reload" -> {
                plugin.reload();
                s.sendMessage(Weapon.color("&aConfig reloaded."));
                return;
            }
            case "power" -> {
                if (a.length < 3) { s.sendMessage("Usage: /kings power <player> <amount>"); return; }
                Player t = Bukkit.getPlayer(a[1]);
                Integer n = number(a[2]);
                if (t == null || n == null) { s.sendMessage(Weapon.color("&cUsage: /kings power <player> <amount>")); return; }
                plugin.listener().setPower(t, n);
                s.sendMessage(Weapon.color("&a" + t.getName() + " now has " + plugin.listener().getPower(t) + " Power."));
                return;
            }
            case "tier" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Players only."); return; }
                Integer n = a.length > 1 ? number(a[1]) : null;
                if (n == null) { s.sendMessage("Usage: /kings tier <level> (0 = no upgrades)"); return; }
                String err = plugin.listener().setTier(p, n);
                s.sendMessage(Weapon.color(err == null ? "&aSet the held weapon's upgrade level." : "&c" + err));
                return;
            }
            default -> { }
        }
        if ((sub.equals("release") || sub.equals("unrelease")) && a.length > 1 && a[1].equalsIgnoreCase("all")) {
            int n = 0;
            for (RitualRecipe r : plugin.recipes().values()) {
                if (sub.equals("release") ? plugin.rituals().release(r.id()) : plugin.rituals().unrelease(r.id())) n++;
            }
            if (sub.equals("release") && n > 0) plugin.broadcast("All ritual recipes have been released!");
            s.sendMessage(Weapon.color("&a" + n + " ritual(s) " + (sub.equals("release") ? "released." : "unreleased.")));
            return;
        }
        if (sub.equals("give") && a.length > 1 && a[1].equalsIgnoreCase("book")) {
            CustomEnchants.Kind k = a.length > 2 ? BookLoot.kind(a[2]) : null;
            if (k == null) {
                s.sendMessage(Weapon.color("&cUsage: /kings give book <photosynthesis|trishot|gravity|tnt_shot> [level] [player]"));
                return;
            }
            int level = 1;
            int next = 3;
            if (a.length > 3 && a[3].matches("\\d+")) {
                level = Integer.parseInt(a[3]);
                next = 4;
            }
            if (level < 1 || level > k.max) {
                s.sendMessage(Weapon.color("&c" + k.title + " only goes up to level " + k.max + "."));
                return;
            }
            Player t = a.length > next ? Bukkit.getPlayer(a[next]) : (s instanceof Player p ? p : null);
            if (t == null) { s.sendMessage(Weapon.color("&cPlayer not found.")); return; }
            plugin.rituals().giveItem(t, plugin.enchants().book(k, level));
            s.sendMessage(Weapon.color("&aGave a " + k.label(level) + " book to " + t.getName() + "&a."));
            return;
        }
        if (sub.equals("give") && a.length > 1 && GIVE_EXTRAS.contains(a[1].toLowerCase())) {
            Player t = a.length > 2 ? Bukkit.getPlayer(a[2]) : (s instanceof Player p ? p : null);
            if (t == null) { s.sendMessage(Weapon.color("&cPlayer not found.")); return; }
            String what = a[1].toLowerCase();
            switch (what) {
                case "selector" -> plugin.rituals().giveItem(t, plugin.tokens().create(Tokens.Type.SELECTOR));
                case "randomizer" -> plugin.rituals().giveItem(t, plugin.tokens().create(Tokens.Type.RANDOMIZER));
                default -> plugin.rituals().giveItem(t, plugin.rocket().create());
            }
            s.sendMessage(Weapon.color("&aGave a " + what.replace('_', ' ') + " to " + t.getName() + "&a."));
            return;
        }
        if (sub.equals("begin")) {
            begin(s, a);
            return;
        }
        if (sub.equals("reveal")) {
            Ritual active = a.length > 1 ? plugin.rituals().activeFor(a[1].toLowerCase()) : null;
            if (active == null) { s.sendMessage(Weapon.color("&cNo active ritual with that id. Usage: /kings reveal <ritual|hearts>")); return; }
            if (!plugin.rituals().reveal(active)) s.sendMessage(Weapon.color("&7Those coordinates are already revealed."));
            return;
        }
        RitualRecipe r = recipe(s, a);
        if (r == null) return;
        switch (sub) {
            case "release" -> {
                if (plugin.rituals().release(r.id())) plugin.broadcast("The recipe for " + r.displayName() + " &rhas been released!");
                else s.sendMessage(Weapon.color("&7" + r.displayName() + " &7is already released."));
            }
            case "unrelease" -> {
                if (plugin.rituals().unrelease(r.id())) s.sendMessage(Weapon.color("&a" + r.displayName() + " &ais no longer released."));
                else s.sendMessage(Weapon.color("&7" + r.displayName() + " &7was not released."));
            }
            case "cancel" -> {
                Ritual active = plugin.rituals().activeFor(r.id());
                if (active == null) s.sendMessage(Weapon.color("&cNo active ritual for that recipe."));
                else plugin.rituals().fail(active, "cancelled by an admin", false);
            }
            case "reset" -> {
                plugin.rituals().reset(r.id());
                s.sendMessage(Weapon.color("&a" + r.displayName() + " &acan be crafted again."));
            }
            case "give" -> {
                Player t = a.length > 2 ? Bukkit.getPlayer(a[2]) : (s instanceof Player p ? p : null);
                if (t == null) { s.sendMessage(Weapon.color("&cPlayer not found.")); return; }
                plugin.rituals().giveItem(t, r.result().get());
                s.sendMessage(Weapon.color("&aGave " + r.displayName() + " &ato " + t.getName() + "&a. Its ritual status is unchanged."));
            }
            default -> { }
        }
    }

    private void begin(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only. The ritual starts where you stand."); return; }
        if (a.length < 2) { s.sendMessage(Weapon.color("&cUsage: /kings begin hearts <amount> [minutes] or /kings begin <ritual> [minutes]")); return; }
        String id = a[1].toLowerCase();
        RitualRecipe r;
        Integer minutes;
        if (id.equals("hearts")) {
            Integer amount = a.length > 2 ? number(a[2]) : null;
            if (amount == null || amount < 1) { s.sendMessage(Weapon.color("&cUsage: /kings begin hearts <amount> [minutes]")); return; }
            plugin.edits().setHeartAmount(amount);
            r = plugin.heartRecipe();
            minutes = a.length > 3 ? number(a[3]) : (int) (r.seconds() / 60);
        } else {
            r = plugin.recipes().get(id);
            if (r == null) { s.sendMessage(Weapon.color("&cUnknown ritual. Options: hearts, " + String.join(", ", plugin.recipeIds()))); return; }
            minutes = a.length > 2 ? number(a[2]) : (int) Math.max(1, r.seconds() / 60);
        }
        if (minutes == null || minutes < 1) { s.sendMessage(Weapon.color("&cMinutes must be a whole number of at least 1.")); return; }
        String err = plugin.rituals().adminStart(p, r, minutes * 60L);
        if (err != null) s.sendMessage(Weapon.color("&c" + err));
    }

    private void trust(CommandSender s, String sub, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return; }
        String prefix = plugin.getConfig().getString("messages.prefix", "");
        if (sub.equals("trusted")) {
            List<String> names = new ArrayList<>();
            for (java.util.UUID id : plugin.trust().of(p.getUniqueId())) {
                String n = Bukkit.getOfflinePlayer(id).getName();
                names.add(n == null ? id.toString() : n);
            }
            p.sendMessage(Weapon.color(prefix + (names.isEmpty() ? "&7You trust nobody." : "&7You trust: &f" + String.join(", ", names))));
            return;
        }
        if (a.length < 2) { p.sendMessage(Weapon.color("&cUsage: /kings " + sub + " <player>")); return; }
        org.bukkit.OfflinePlayer other = Bukkit.getPlayerExact(a[1]);
        if (other == null) other = Bukkit.getOfflinePlayerIfCached(a[1]);
        if (other == null) { p.sendMessage(Weapon.color("&cPlayer not found.")); return; }
        if (other.getUniqueId().equals(p.getUniqueId())) { p.sendMessage(Weapon.color("&cYou cannot trust yourself.")); return; }
        String name = other.getName() == null ? a[1] : other.getName();
        if (sub.equals("trust")) {
            p.sendMessage(Weapon.color(prefix + (plugin.trust().add(p, other.getUniqueId())
                    ? "&aYou now trust " + name + ". Your abilities will not affect them."
                    : "&e" + name + " is already trusted.")));
        } else {
            p.sendMessage(Weapon.color(prefix + (plugin.trust().remove(p, other.getUniqueId())
                    ? "&cYou no longer trust " + name + "."
                    : "&e" + name + " is not trusted.")));
        }
    }

    private void check(CommandSender s) {
        s.sendMessage(Weapon.color("&5&lMythic holders"));
        for (Weapon w : plugin.weapons().values()) {
            List<String> holders = new ArrayList<>();
            for (Player o : Bukkit.getOnlinePlayers()) {
                int n = 0;
                for (org.bukkit.inventory.ItemStack i : o.getInventory().getContents()) {
                    Weapon found = plugin.weaponOf(i);
                    if (found != null && found.id().equals(w.id())) n++;
                }
                if (n > 0) holders.add(o.getName() + (n > 1 ? " &c(x" + n + ")&f" : ""));
            }
            s.sendMessage(Weapon.color(" " + w.displayName() + "&7: &f" + (holders.isEmpty() ? "&8nobody online" : String.join(", ", holders))));
        }
    }

    private static Integer number(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private RitualRecipe recipe(CommandSender s, String[] a) {
        RitualRecipe r = a.length > 1 ? plugin.recipes().get(a[1].toLowerCase()) : null;
        if (r == null) s.sendMessage(Weapon.color("&cUnknown ritual. Options: " + String.join(", ", plugin.recipeIds())));
        return r;
    }

    private void list(CommandSender s) {
        s.sendMessage(Weapon.color("&5&lRituals"));
        for (RitualRecipe r : plugin.recipes().values()) {
            String status = plugin.rituals().status(r);
            s.sendMessage(Weapon.color(" " + r.displayName() + " &7(" + r.id() + ", " + RitualRecipe.dimensionName(r.dimension())
                    + ", " + Math.max(1, r.seconds() / 60) + " min) - " + status));
            if (status.equals("&aAvailable")) {
                List<String> parts = new ArrayList<>();
                for (RitualRecipe.Ingredient ing : r.ingredients()) parts.add(ing.describe());
                s.sendMessage(Weapon.color("   &8Needs: &7" + String.join(", ", parts)));
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) return SUBS.stream().filter(x -> x.startsWith(a[0].toLowerCase())).toList();
        String sub = a[0].toLowerCase();
        if (a.length == 2 && RITUAL_ARG.contains(sub)) {
            Stream<String> ids = plugin.recipeIds().stream();
            if (sub.equals("release") || sub.equals("unrelease")) ids = Stream.concat(Stream.of("all"), ids);
            if (sub.equals("give")) ids = Stream.concat(ids, GIVE_EXTRAS.stream());
            if (sub.equals("begin") || sub.equals("reveal")) ids = Stream.concat(Stream.of("hearts"), ids);
            return ids.filter(x -> x.startsWith(a[1].toLowerCase())).toList();
        }
        if (a.length == 2 && sub.equals("untrust") && s instanceof Player self) {
            return plugin.trust().of(self.getUniqueId()).stream().map(id -> Bukkit.getOfflinePlayer(id).getName())
                    .filter(n -> n != null && n.toLowerCase().startsWith(a[1].toLowerCase())).toList();
        }
        if (a.length == 2 && (sub.equals("power") || sub.equals("trust"))) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(x -> x.toLowerCase().startsWith(a[1].toLowerCase())).toList();
        }
        if (sub.equals("give") && a.length >= 3 && a[1].equalsIgnoreCase("book")) {
            String typed = a[a.length - 1].toLowerCase();
            if (a.length == 3) {
                return java.util.Arrays.stream(CustomEnchants.Kind.values()).map(k -> k.name().toLowerCase())
                        .filter(x -> x.startsWith(typed)).toList();
            }
            CustomEnchants.Kind k = BookLoot.kind(a[2]);
            if (a.length == 4 && k != null && k.max > 1) {
                List<String> out = new java.util.ArrayList<>();
                for (int i = 1; i <= k.max; i++) out.add(String.valueOf(i));
                Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                return out.stream().filter(x -> x.toLowerCase().startsWith(typed)).toList();
            }
            if (a.length <= 5) {
                return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(x -> x.toLowerCase().startsWith(typed)).toList();
            }
            return List.of();
        }
        if (a.length == 3 && sub.equals("give")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(x -> x.toLowerCase().startsWith(a[2].toLowerCase())).toList();
        }
        return List.of();
    }
}

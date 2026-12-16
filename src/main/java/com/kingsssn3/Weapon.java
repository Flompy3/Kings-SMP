package com.kingsssn3;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record Weapon(String id, String name, Material material, Ability ability, int powerCost,
                     List<String> lore, Map<Material, Integer> ingredients, String itemModel,
                     List<Upgrade> upgrades, Double attackDamage, Double attackSpeed, String accent,
                     List<Ability> extras, Map<Enchantment, Integer> enchants, double lifesteal, int hearts) {

    public enum Ability {
        THROW("Throw", "Throws the spear dealing great damage to targets"),
        SURGE("Surge", "Lunge upwards, stunning nearby enemies"),
        SENSOR("Sensor", "Grow a temporary sculk sensor"),
        SPITFIRE("Spitfire", "Shoots a homing orb of fire at your target"),
        HAMMER_TOSS("Hammer Toss", "Throw and teleport to your hammer"),
        BLOODTHIRSTY("Bloodthirsty", "Temporarily steal permanent health from hit players"),

        BLITZ("Blitz", "Gain stronger momentum with each mace smash", true),
        AGILITY("Agility", "Gain speed 2 and a Lunge ability", true),
        CHAIN_LIGHTNING("Shockwave", "Next mace attack will cause chain lightning", true),
        WARDEN_WHISPERER("Warden Whisperer", "Wardens are turned passive", true),
        AFLOAT("Afloat", "Your enemies will float away", true),
        PEEKABOO("Peekaboo", "Teleport above anyone you wish", true),
        LOCATOR("Locator Bar", "While in the Nether, other players show up on your locator bar", true),
        SWORD_THROW("Sword Throw", "Throws the sword, piercing the enemies, removing fire resistance", true),
        VINES("Vines", "Shoot vines that pull in your target", true),
        VENOM("Venom", "Some hits inflict a random negative effect", true),
        SONIC_BOOM("Sonic Boom", "Releases a circular sonic boom", true),
        NONE("None", "", true);

        public final String title;
        public final String description;
        public final boolean passive;

        Ability(String title, String description) {
            this(title, description, false);
        }

        Ability(String title, String description, boolean passive) {
            this.title = title;
            this.description = description;
            this.passive = passive;
        }
    }

    public record Upgrade(int uniqueKills, boolean overkill, int fallKill, Set<String> goals,
                          Set<String> mobKills, Ability unlock) {}

    public static String goalText(String goal) {
        return switch (goal) {
            case "mob-kabob" -> "Mob Kabob Advancement";
            case "warden-death" -> "Die to a Warden while holding";
            case "warden-kill" -> "Kill a Warden";
            case "hot-tourist-destination" -> "Hot Tourist Destination Advancement";
            default -> goal.startsWith("advancement:") ? MythicListener.advancementName(goal) + " Advancement"
                    : goal.endsWith("-trim") ? "Wear the " + capitalize(goal.substring(0, goal.length() - 5)) + " trim" : goal;
        };
    }

    static String capitalize(String words) {
        StringBuilder out = new StringBuilder();
        for (String w : words.split("[-_]")) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase());
        }
        return out.toString();
    }

    public ItemStack createItem(KingsSSN3 plugin) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color(name));
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ENCHANTS);
        NamespacedKey model = ModelMigration.model(itemModel);
        if (model != null) meta.setItemModel(model);
        if (attackDamage != null) {
            meta.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(plugin.key("attack_damage"),
                    attackDamage - 1.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        }
        if (attackSpeed != null) {
            meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(plugin.key("attack_speed"),
                    attackSpeed - 4.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
        }
        enchants.forEach((e, level) -> meta.addEnchant(e, level, true));
        meta.getPersistentDataContainer().set(plugin.weaponKey(), PersistentDataType.STRING, id);
        meta.setLore(buildLore(plugin, new MythicState(), meta.getEnchants()));
        item.setItemMeta(meta);
        return item;
    }

    public String displayName() {
        return color(name);
    }

    public Upgrade nextUpgrade(MythicState s) {
        return s.tier < upgrades.size() ? upgrades.get(s.tier) : null;
    }

    public boolean unlocked(Ability a, MythicState s) {
        if (ability == a || extras.contains(a)) return true;
        for (int i = 0; i < Math.min(s.tier, upgrades.size()); i++) {
            if (upgrades.get(i).unlock() == a) return true;
        }
        return false;
    }

    public Ability primary(MythicState s) {
        if (ability != Ability.NONE) return ability;
        Ability found = Ability.NONE;
        for (int i = 0; i < Math.min(s.tier, upgrades.size()); i++) {
            Ability a = upgrades.get(i).unlock();
            if (a != null && !a.passive) found = a;
        }
        return found;
    }

    public boolean primaryLater() {
        return upgrades.stream().anyMatch(u -> u.unlock() != null && !u.unlock().passive);
    }

    public boolean secondaryLater() {
        return upgrades.stream().anyMatch(u -> SECONDARY.contains(u.unlock()));
    }

    public boolean canUpgrade(KingsSSN3 plugin, MythicState s) {
        Upgrade u = nextUpgrade(s);
        if (u == null) return false;
        if (s.kills.size() < u.uniqueKills()) return false;
        if (u.overkill() && s.bestHit < overkillDamage(plugin)) return false;
        if (u.fallKill() > 0 && s.bestFallKill < u.fallKill()) return false;
        if (!s.goals.containsAll(u.goals())) return false;
        return s.mobsKilled.containsAll(u.mobKills());
    }

    private static String mobName(String entityType) {
        StringBuilder sb = new StringBuilder();
        for (String part : entityType.toLowerCase().split("_")) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    public static int overkillDamage(KingsSSN3 plugin) {
        return plugin.getConfig().getInt("upgrades.overkill-damage", 100);
    }

    public List<String> buildLore(KingsSSN3 plugin, MythicState s, Map<Enchantment, Integer> applied) {
        List<String> out = new ArrayList<>();
        for (String line : lore) out.add(color(line));
        for (Ability x : extras) {
            out.add("");
            addAbility(out, x, 0, null);
        }
        boolean keys = plugin.getConfig().getBoolean("lore.show-keybinds", true);
        if (ability != Ability.NONE) {
            out.add("");
            addAbility(out, ability, powerCost, keys && !ability.passive ? "F" : null);
        }
        for (int i = 0; i < Math.min(s.tier, upgrades.size()); i++) {
            Ability a = upgrades.get(i).unlock();
            if (a == null) continue;
            out.add("");
            addAbility(out, a, ability == Ability.NONE && a == primary(s) ? powerCost : plugin.getConfig().getInt("abilities." + a.name().toLowerCase().replace('_', '-') + ".cost", 0),
                    !keys ? null : SECONDARY.contains(a) ? "Shift + F" : a == primary(s) ? "F" : null);
        }
        if (upgrades.isEmpty()) {
            addEnchants(out, applied, unlocked(Ability.AGILITY, s));
            return out;
        }

        Upgrade u = nextUpgrade(s);
        if (u != null) {
            out.add("");
            out.add(color("&#808080Requirements to Upgrade:"));
            if (u.uniqueKills() > 0) {
                out.add(color(req(s.kills.size() >= u.uniqueKills(),
                        u.uniqueKills() + " Unique Player Kill" + (u.uniqueKills() == 1 ? "" : "s"))));
            }
            if (u.overkill()) {
                out.add(color(req(s.bestHit >= overkillDamage(plugin), "Over-Overkill Advancement")));
            }
            if (u.fallKill() > 0) {
                out.add(color(req(s.bestFallKill >= u.fallKill(), "Kill a player with a " + u.fallKill() + " block fall")));
            }
            for (String g : u.goals()) {
                out.add(color(req(s.goals.contains(g), goalText(g))));
            }
            for (String mob : u.mobKills()) {
                out.add(color(req(s.mobsKilled.contains(mob), "Kill a " + mobName(mob))));
            }
            if (canUpgrade(plugin, s)) {
                out.add("");
                out.add(color("&7Upgrade available: &f[Sneak + right-click]"));
            }
        }
        if (u != null && s.kills.isEmpty()) {
            addEnchants(out, applied, unlocked(Ability.AGILITY, s));
            return out;
        }
        out.add("");
        if (u == null) {
            out.add(color("&7Unique Kills: &c" + s.kills.size()));
        } else {
            out.add(color("&7Unique Kills:"));
            for (String victim : s.kills.values()) out.add(color("&c- " + victim));
        }
        addEnchants(out, applied, unlocked(Ability.AGILITY, s));
        return out;
    }

    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    private static void addEnchants(List<String> out, Map<Enchantment, Integer> applied, boolean hideLunge) {
        if (applied == null) return;
        applied.entrySet().stream()
                .filter(e -> !(hideLunge && e.getKey().equals(Enchantment.LUNGE)))
                .sorted(java.util.Comparator.comparing(e -> e.getKey().getKey().getKey()))
                .forEach(e -> {
                    Enchantment en = e.getKey();
                    int level = e.getValue();
                    StringBuilder name = new StringBuilder();
                    for (String part : en.getKey().getKey().split("_")) {
                        if (name.length() > 0) name.append(' ');
                        name.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
                    }
                    if (level != 1 || en.getMaxLevel() != 1) {
                        name.append(' ').append(level >= 1 && level < ROMAN.length ? ROMAN[level] : String.valueOf(level));
                    }
                    out.add(color((en.isCursed() ? "&c" : "&7") + name));
                });
    }

    public static final java.util.Set<Ability> SECONDARY = java.util.EnumSet.of(Ability.CHAIN_LIGHTNING, Ability.PEEKABOO,
            Ability.SONIC_BOOM, Ability.SWORD_THROW, Ability.VINES);

    private void addAbility(List<String> out, Ability a, int cost, String key) {
        String head = accent + a.title;
        if (key != null) head += " &8[" + key + "]";
        if (cost > 0) head += " &#808080- Costs: &c" + cost + " Power";
        out.add(color(head));
        for (String line : a.description.split("\n")) out.add(color("&f" + line));
    }

    private static String req(boolean met, String text) {
        return (met ? "&a- " : "&c- ") + text;
    }

    public static String pretty(Ability a) {
        return a.title;
    }

    private static final java.util.regex.Pattern HEX = java.util.regex.Pattern.compile("&#([0-9A-Fa-f]{6})");

    public static String color(String s) {
        java.util.regex.Matcher m = HEX.matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(
                    net.md_5.bungee.api.ChatColor.of("#" + m.group(1)).toString()));
        }
        m.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }
}

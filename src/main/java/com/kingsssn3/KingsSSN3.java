package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class KingsSSN3 extends JavaPlugin {
    private static final String DATA_NAMESPACE = "mythicrituals";
    private final Map<String, Weapon> weapons = new LinkedHashMap<>();
    private final Map<String, RitualRecipe> recipes = new LinkedHashMap<>();
    private NamespacedKey weaponKey;
    private RitualManager rituals;
    private MythicListener listener;
    private Hearts hearts;
    private RitualBooks books;
    private Buckets buckets;
    private JumboRocket rocket;
    private RitualEdits edits;
    private AdminMenu adminMenu;
    private Trust trust;
    private CustomEnchants enchants;
    private Tokens tokens;

    @Override
    public void onLoad() {
        WorldGuardHook.register(this);
    }

    @Override
    public void onEnable() {
        migrateOldData();
        updateConfigFile();
        saveDefaultConfig();
        weaponKey = key("mythic_id");
        trust = new Trust(this);
        WorldGuardHook.connect(this);
        edits = new RitualEdits(this);
        loadWeapons();
        loadRituals();
        rituals = new RitualManager(this);
        rituals.start();
        listener = new MythicListener(this);
        Bukkit.getPluginManager().registerEvents(listener, this);
        hearts = new Hearts(this);
        Bukkit.getPluginManager().registerEvents(hearts, this);
        buckets = new Buckets(this);
        Bukkit.getPluginManager().registerEvents(buckets, this);
        buckets.start();
        rocket = new JumboRocket(this);
        Bukkit.getPluginManager().registerEvents(rocket, this);
        rocket.start();
        Bukkit.getPluginManager().registerEvents(new Heads(this), this);
        Bukkit.getPluginManager().registerEvents(new RitualTableGuard(this), this);
        Bukkit.getPluginManager().registerEvents(new WardenExtras(this), this);
        enchants = new CustomEnchants(this);
        Bukkit.getPluginManager().registerEvents(enchants, this);
        enchants.start();
        Bukkit.getPluginManager().registerEvents(new BookLoot(this), this);
        ModelMigration migration = new ModelMigration(this);
        Bukkit.getPluginManager().registerEvents(migration, this);
        migration.start();
        tokens = new Tokens(this);
        Bukkit.getPluginManager().registerEvents(tokens, this);
        KingsMenu menu = new KingsMenu(this);
        Bukkit.getPluginManager().registerEvents(menu, this);
        RitualMenu ritualMenu = new RitualMenu(this);
        Bukkit.getPluginManager().registerEvents(ritualMenu, this);
        books = new RitualBooks(this, ritualMenu);
        Bukkit.getPluginManager().registerEvents(books, this);
        books.start();
        adminMenu = new AdminMenu(this);
        Bukkit.getPluginManager().registerEvents(adminMenu, this);
        RitualCommand cmd = new RitualCommand(this, menu, ritualMenu);
        getCommand("kings").setExecutor(cmd);
        getCommand("kings").setTabCompleter(cmd);
        getCommand("withdraw").setExecutor(hearts);
        getCommand("withdraw").setTabCompleter(hearts);
        getCommand("giveselector").setExecutor((sender, command, label, args) -> tokens.giveSelector(sender, args));
    }

    @Override
    public void onDisable() {
        if (rituals != null) rituals.shutdown();
        if (listener != null) listener.clearAllDrain();
        if (buckets != null) buckets.stop();
        if (rocket != null) rocket.stop();
        if (enchants != null) enchants.stop();
        if (books != null) books.stop();
    }

    public void reload() {
        reloadConfig();
        trust.load();
        edits.load();
        loadWeapons();
        loadRituals();
        if (rocket != null) rocket.registerRecipe();
        if (buckets != null) buckets.registerRecipe();
    }

    private void loadWeapons() {
        weapons.clear();
        ConfigurationSection sec = getConfig().getConfigurationSection("weapons");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection w = sec.getConfigurationSection(id);
            try {
                Material mat = Material.valueOf(w.getString("material", "NETHERITE_SWORD").toUpperCase());
                String abilityName = w.getString("ability", "NONE");
                if (abilityName.isBlank()) abilityName = "NONE";
                Weapon.Ability ability = Weapon.Ability.valueOf(abilityName.toUpperCase());
                Map<Material, Integer> ing = new LinkedHashMap<>();
                for (String s : w.getStringList("ingredients")) {
                    String[] parts = s.split(":");
                    ing.merge(Material.valueOf(parts[0].toUpperCase()), parts.length > 1 ? Integer.parseInt(parts[1]) : 1, Integer::sum);
                }
                List<Weapon.Ability> extras = new ArrayList<>();
                for (String x : w.getStringList("extras")) extras.add(Weapon.Ability.valueOf(x.toUpperCase()));
                Map<Enchantment, Integer> enchants = new LinkedHashMap<>();
                ConfigurationSection es = w.getConfigurationSection("enchants");
                if (es != null) {
                    for (String k : es.getKeys(false)) {
                        Enchantment en = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(k.toLowerCase()));
                        if (en == null) throw new IllegalArgumentException("unknown enchantment " + k);
                        enchants.put(en, es.getInt(k, 1));
                    }
                }
                List<Weapon.Upgrade> upgrades = new ArrayList<>();
                ConfigurationSection us = w.getConfigurationSection("upgrades");
                if (us != null) {
                    for (String k : us.getKeys(false).stream().sorted(Comparator.comparingInt(Integer::parseInt)).toList()) {
                        ConfigurationSection u = us.getConfigurationSection(k);
                        String unlock = u.getString("unlock", "");
                        for (String goal : u.getStringList("goals")) {
                            if (!MythicListener.knownGoal(goal)) getLogger().warning("Weapon '" + id + "' upgrade " + k
                                    + " has unknown goal '" + goal + "', so it can never be completed. Use an armor trim like rib-trim,"
                                    + " an advancement like advancement:story/enter_the_end, or hot-tourist-destination, mob-kabob, warden-kill, warden-death.");
                        }
                        upgrades.add(new Weapon.Upgrade(u.getInt("unique-kills", 0), u.getBoolean("overkill", false),
                                u.getInt("fall-kill", 0), new java.util.LinkedHashSet<>(u.getStringList("goals")),
                                new java.util.LinkedHashSet<>(u.getStringList("mob-kills").stream().map(String::toUpperCase).toList()),
                                unlock.isBlank() ? null : Weapon.Ability.valueOf(unlock.toUpperCase())));
                    }
                }
                weapons.put(id, new Weapon(id, w.getString("name", id), mat, ability, w.getInt("power-cost", 1),
                        new ArrayList<>(w.getStringList("lore")), ing, w.getString("item-model"), upgrades,
                        w.contains("attack-damage") ? w.getDouble("attack-damage") : null,
                        w.contains("attack-speed") ? w.getDouble("attack-speed") : null,
                        w.getString("color", "&7"), extras, enchants, w.getDouble("lifesteal", 0), w.getInt("hearts", 0)));
            } catch (IllegalArgumentException e) {
                getLogger().warning("Skipping weapon '" + id + "': invalid config (" + e.getMessage() + ")");
            }
        }
    }

    private void loadRituals() {
        recipes.clear();
        long defaultSecs = getConfig().getLong("ritual.duration-minutes", 30) * 60;
        for (Weapon w : weapons.values()) {
            ConfigurationSection s = getConfig().getConfigurationSection("weapons." + w.id());
            List<RitualRecipe.Ingredient> ing = new ArrayList<>();
            w.ingredients().forEach((m, n) -> ing.add(new RitualRecipe.Ingredient(RitualRecipe.Kind.ITEM, m, n)));
            if (w.hearts() > 0) ing.add(new RitualRecipe.Ingredient(RitualRecipe.Kind.HEART, null, w.hearts()));
            try {
                recipes.put(w.id(), new RitualRecipe(w.id(), w.name(), w, () -> w.createItem(this), edited(w.id(), ing),
                        seconds(w.id(), s.contains("ritual-minutes") ? s.getLong("ritual-minutes") * 60 : defaultSecs),
                        true, dimension(s.getString("dimension", ""))));
            } catch (IllegalArgumentException e) {
                getLogger().warning("Skipping ritual for '" + w.id() + "': invalid dimension (" + e.getMessage() + ")");
            }
        }
        ConfigurationSection sec = getConfig().getConfigurationSection("rituals");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection r = sec.getConfigurationSection(id);
            try {
                List<RitualRecipe.Ingredient> ing = new ArrayList<>();
                for (String t : r.getStringList("ingredients")) ing.add(RitualRecipe.Ingredient.parse(t));
                java.util.function.Supplier<ItemStack> result = result(r);
                recipes.put(id, new RitualRecipe(id, r.getString("name", id), null, result, edited(id, ing),
                        seconds(id, r.contains("ritual-minutes") ? r.getLong("ritual-minutes") * 60 : defaultSecs),
                        r.getBoolean("once", true), dimension(r.getString("dimension", ""))));
            } catch (IllegalArgumentException e) {
                getLogger().warning("Skipping ritual '" + id + "': invalid config (" + e.getMessage() + ")");
            }
        }
    }

    private long seconds(String id, long fallback) {
        Integer m = edits.minutes(id);
        return m == null ? fallback : Math.max(1, m) * 60L;
    }

    private List<RitualRecipe.Ingredient> edited(String id, List<RitualRecipe.Ingredient> fallback) {
        List<String> tokens = edits.ingredients(id);
        if (tokens == null) return fallback;
        List<RitualRecipe.Ingredient> out = new ArrayList<>();
        for (String t : tokens) {
            try {
                out.add(RitualRecipe.Ingredient.parse(t));
            } catch (IllegalArgumentException e) {
                getLogger().warning("Ignoring edited ingredient '" + t + "' for " + id + ": " + e.getMessage());
            }
        }
        return out;
    }

    public void reloadRituals() {
        loadRituals();
    }

    public RitualRecipe heartRecipe() {
        int amount = edits.heartAmount();
        Integer m = edits.minutes("hearts");
        long secs = (m == null ? getConfig().getInt("heart-ritual.minutes", 15) : Math.max(1, m)) * 60L;
        String name = getConfig().getString("heart-ritual.name", "&c{amount} Heart(s)")
                .replace("{amount}", String.valueOf(amount)).replace("(s)", amount == 1 ? "" : "s");
        return new RitualRecipe("hearts", name, null, () -> hearts.create(amount), List.of(), secs, false, null);
    }

    public RitualEdits edits() { return edits; }
    public AdminMenu adminMenu() { return adminMenu; }

    private static org.bukkit.World.Environment dimension(String name) {
        if (name == null || name.isBlank() || name.equalsIgnoreCase("ANY")) return null;
        return org.bukkit.World.Environment.valueOf(name.toUpperCase());
    }

    private java.util.function.Supplier<ItemStack> result(ConfigurationSection r) {
        String key = r.getString("result", "").toUpperCase();
        if (key.equals("BUCKET_OF_INFINITE_GREED")) return () -> buckets.create(Buckets.Type.GREED);
        if (key.equals("BUCKET_OF_MALK")) return () -> buckets.create(Buckets.Type.MALK);
        Material mat = Material.valueOf(key);
        List<ItemStack> override = edits.contents(r.getName());
        List<ItemStack> contents = override != null ? override : new ArrayList<>();
        if (override == null) for (String t : r.getStringList("contents")) {
            String[] parts = t.split(":");
            ItemStack c = new ItemStack(Material.valueOf(parts[0].trim().toUpperCase()),
                    parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 1);
            if (parts.length > 2) extras(c, parts[2].trim().toLowerCase(), r.getName());
            contents.add(c);
        }
        int amount = Math.max(1, r.getInt("amount", 1));
        return () -> {
            ItemStack item = new ItemStack(mat, amount);
            if (!contents.isEmpty() && item.getItemMeta() instanceof org.bukkit.inventory.meta.BlockStateMeta meta
                    && meta.getBlockState() instanceof org.bukkit.block.ShulkerBox box) {
                for (ItemStack c : contents) box.getInventory().addItem(c.clone());
                meta.setBlockState(box);
                item.setItemMeta(meta);
            }
            return item;
        };
    }

    private void extras(ItemStack item, String spec, String id) {
        org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
        if (meta instanceof org.bukkit.inventory.meta.PotionMeta pm) {
            String[] custom = spec.split("/");
            if (custom.length == 3) {
                org.bukkit.potion.PotionEffectType effect = Registry.EFFECT.get(NamespacedKey.minecraft(custom[0]));
                if (effect == null) throw new IllegalArgumentException("unknown effect " + custom[0] + " in " + id);
                pm.addCustomEffect(new org.bukkit.potion.PotionEffect(effect, Integer.parseInt(custom[2]) * 20,
                        Integer.parseInt(custom[1]) - 1), true);
                pm.setColor(effect.getColor());
                String kind = switch (item.getType()) {
                    case SPLASH_POTION -> "Splash Potion";
                    case LINGERING_POTION -> "Lingering Potion";
                    default -> "Potion";
                };
                pm.setItemName(kind + " of " + Character.toUpperCase(custom[0].charAt(0)) + custom[0].substring(1).replace('_', ' '));
            } else {
                org.bukkit.potion.PotionType type = Registry.POTION.get(NamespacedKey.minecraft(spec));
                if (type == null) throw new IllegalArgumentException("unknown potion " + spec + " in " + id);
                pm.setBasePotionType(type);
            }
        } else {
            for (String part : spec.split("\\+")) {
                String[] kv = part.split("=");
                Enchantment en = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(kv[0].trim()));
                if (en == null) throw new IllegalArgumentException("unknown enchantment " + kv[0] + " in " + id);
                meta.addEnchant(en, kv.length > 1 ? Integer.parseInt(kv[1].trim()) : en.getMaxLevel(), true);
            }
        }
        item.setItemMeta(meta);
    }

    public Map<String, Weapon> weapons() { return weapons; }
    public Map<String, RitualRecipe> recipes() { return recipes; }
    public MythicListener listener() { return listener; }
    public RitualManager rituals() { return rituals; }
    public Hearts hearts() { return hearts; }
    public RitualBooks books() { return books; }
    public Buckets buckets() { return buckets; }
    public JumboRocket rocket() { return rocket; }
    public Trust trust() { return trust; }
    public CustomEnchants enchants() { return enchants; }
    public Tokens tokens() { return tokens; }
    public NamespacedKey weaponKey() { return weaponKey; }
    public NamespacedKey key(String name) { return NamespacedKey.fromString(DATA_NAMESPACE + ":" + name); }

    private void updateConfigFile() {
        java.io.File file = new java.io.File(getDataFolder(), "config.yml");
        if (!file.isFile()) return;
        int current = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file).getInt("config-version", 1);
        int latest;
        try (java.io.InputStreamReader in = new java.io.InputStreamReader(getResource("config.yml"), java.nio.charset.StandardCharsets.UTF_8)) {
            latest = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(in).getInt("config-version", 1);
        } catch (java.io.IOException | NullPointerException e) {
            return;
        }
        if (current >= latest) return;
        java.io.File backup = new java.io.File(getDataFolder(), "config-old-v" + current + ".yml");
        try {
            java.nio.file.Files.move(file.toPath(), backup.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            getLogger().warning("config.yml was version " + current + ", the plugin needs version " + latest
                    + ". The old file was saved as " + backup.getName() + " and a fresh config.yml was written.");
        } catch (java.io.IOException e) {
            getLogger().warning("Could not replace the outdated config.yml: " + e.getMessage());
        }
    }

    private void migrateOldData() {
        java.io.File newData = new java.io.File(getDataFolder(), "data.yml");
        if (newData.exists()) return;
        for (String oldName : List.of("KingsAndQueensSMP", "MythicRituals")) {
            java.io.File oldData = new java.io.File(new java.io.File(getDataFolder().getParentFile(), oldName), "data.yml");
            if (!oldData.isFile()) continue;
            try {
                java.nio.file.Files.createDirectories(getDataFolder().toPath());
                java.nio.file.Files.copy(oldData.toPath(), newData.toPath());
                getLogger().info("Copied data.yml from plugins/" + oldName);
            } catch (java.io.IOException e) {
                getLogger().warning("Could not copy data.yml from plugins/" + oldName + ": " + e.getMessage());
            }
            return;
        }
    }

    public Weapon weaponOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(weaponKey, PersistentDataType.STRING);
        return id == null ? null : weapons.get(id);
    }

    public void broadcast(String msg) {
        Bukkit.broadcastMessage(Weapon.color(getConfig().getString("messages.prefix", "&8[&5Ritual&8] &r") + msg));
    }

    public List<String> weaponIds() { return new ArrayList<>(weapons.keySet()); }
    public List<String> recipeIds() { return new ArrayList<>(recipes.keySet()); }
}

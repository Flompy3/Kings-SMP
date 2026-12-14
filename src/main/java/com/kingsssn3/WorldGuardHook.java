package com.kingsssn3;

import org.bukkit.Bukkit;
import org.bukkit.Location;

import java.lang.reflect.Method;
import java.util.Collection;

public final class WorldGuardHook {
    public static final String FLAG_NAME = "kingsssn3-abilities";
    private static Object flag;
    private static Method adapt;
    private static Object regionContainer;
    private static Method createQuery;
    private static Method getApplicableRegions;
    private static Method getRegions;
    private static Method getFlag;
    private static Class<?> flagClass;

    private WorldGuardHook() {
    }

    public static void register(KingsSSN3 plugin) {
        if (Bukkit.getPluginManager().getPlugin("WorldGuard") == null) return;
        try {
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object wg = wgClass.getMethod("getInstance").invoke(null);
            Object registry = wgClass.getMethod("getFlagRegistry").invoke(wg);
            flagClass = Class.forName("com.sk89q.worldguard.protection.flags.Flag");
            Class<?> stateFlag = Class.forName("com.sk89q.worldguard.protection.flags.StateFlag");
            Object created = stateFlag.getConstructor(String.class, boolean.class).newInstance(FLAG_NAME, true);
            try {
                registry.getClass().getMethod("register", flagClass).invoke(registry, created);
                flag = created;
            } catch (java.lang.reflect.InvocationTargetException conflict) {
                Object existing = registry.getClass().getMethod("get", String.class).invoke(registry, FLAG_NAME);
                flag = stateFlag.isInstance(existing) ? existing : null;
            }
            if (flag == null) {
                plugin.getLogger().warning("WorldGuard flag " + FLAG_NAME + " is taken by another plugin with a different type.");
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            flag = null;
            plugin.getLogger().warning("Could not register the WorldGuard flag: " + e);
        }
    }

    public static void connect(KingsSSN3 plugin) {
        if (flag == null) return;
        try {
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object wg = wgClass.getMethod("getInstance").invoke(null);
            Object platform = wgClass.getMethod("getPlatform").invoke(wg);
            regionContainer = platform.getClass().getMethod("getRegionContainer").invoke(platform);
            createQuery = regionContainer.getClass().getMethod("createQuery");
            Class<?> adapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            adapt = adapter.getMethod("adapt", Location.class);
            Class<?> weLocation = Class.forName("com.sk89q.worldedit.util.Location");
            Class<?> query = Class.forName("com.sk89q.worldguard.protection.regions.RegionQuery");
            getApplicableRegions = query.getMethod("getApplicableRegions", weLocation);
            Class<?> set = Class.forName("com.sk89q.worldguard.protection.ApplicableRegionSet");
            getRegions = set.getMethod("getRegions");
            Class<?> region = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion");
            getFlag = region.getMethod("getFlag", flagClass);
            plugin.getLogger().info("WorldGuard flag " + FLAG_NAME + " is active.");
        } catch (ReflectiveOperationException | LinkageError e) {
            flag = null;
            plugin.getLogger().warning("Could not connect to WorldGuard: " + e);
        }
    }

    public static boolean denied(KingsSSN3 plugin, Location loc) {
        if (flag == null || loc == null || loc.getWorld() == null) return false;
        if (!plugin.getConfig().getBoolean("worldguard.enabled", true)) return false;
        try {
            Object query = createQuery.invoke(regionContainer);
            Object set = getApplicableRegions.invoke(query, adapt.invoke(null, loc));
            for (Object region : (Collection<?>) getRegions.invoke(set)) {
                Object state = getFlag.invoke(region, flag);
                if (state instanceof Enum<?> en && en.name().equals("DENY")) return true;
            }
        } catch (ReflectiveOperationException | ClassCastException e) {
            return false;
        }
        return false;
    }
}

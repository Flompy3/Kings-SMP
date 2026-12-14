package com.kingsssn3;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.Supplier;

public record RitualRecipe(String id, String name, Weapon weapon, Supplier<ItemStack> result,
                           List<Ingredient> ingredients, long seconds, boolean once, World.Environment dimension) {

    public enum Kind { ITEM, ANY_SHERD, HEART, MALK }

    public record Ingredient(Kind kind, Material material, int amount) {
        public static Ingredient parse(String token) {
            String[] parts = token.split(":");
            String key = parts[0].trim().toUpperCase();
            int amount = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : 1;
            return switch (key) {
                case "ANY_SHERD" -> new Ingredient(Kind.ANY_SHERD, Material.ANGLER_POTTERY_SHERD, amount);
                case "HEART" -> new Ingredient(Kind.HEART, null, amount);
                case "BUCKET_OF_MALK" -> new Ingredient(Kind.MALK, null, amount);
                default -> new Ingredient(Kind.ITEM, Material.valueOf(key), amount);
            };
        }

        public String describe() {
            return amount + "x " + switch (kind) {
                case ITEM -> material.name().toLowerCase().replace('_', ' ');
                case ANY_SHERD -> "pottery sherd (any)";
                case HEART -> "heart";
                case MALK -> "Bucket of Malk";
            };
        }
    }

    public String displayName() {
        return Weapon.color(name);
    }

    public ItemStack icon() {
        return result.get();
    }

    public static String dimensionName(World.Environment env) {
        if (env == null) return "Any dimension";
        return switch (env) {
            case NETHER -> "The Nether";
            case THE_END -> "The End";
            default -> "The Overworld";
        };
    }
}

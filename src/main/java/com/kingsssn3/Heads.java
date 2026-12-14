package com.kingsssn3;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;

public final class Heads implements Listener {
    private final KingsSSN3 plugin;

    public Heads(KingsSSN3 plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("heads.enabled", true)) return;
        Player dead = e.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || killer.equals(dead) || plugin.trust().trusts(dead, killer)) return;
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(dead);
        meta.setDisplayName(Weapon.color(cfg.getString("heads.name", "&f{victim}'s Head").replace("{victim}", dead.getName())));
        meta.setLore(List.of(Weapon.color(cfg.getString("heads.lore", "&6Killed by &e{killer}")
                .replace("{killer}", killer.getName()).replace("{victim}", dead.getName()))));
        head.setItemMeta(meta);
        if (cfg.getBoolean("heads.give-to-killer", false)) {
            killer.getInventory().addItem(head).values().forEach(left -> killer.getWorld().dropItemNaturally(killer.getLocation(), left));
        } else {
            dead.getWorld().dropItemNaturally(dead.getLocation(), head);
        }
    }
}

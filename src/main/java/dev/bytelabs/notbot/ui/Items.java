package dev.bytelabs.notbot.ui;

import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;

public final class Items {

    private Items() {
    }

    public static ItemStack head(PlayerProfile profile) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        item.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(profile));
        return item;
    }

    public static ItemStack named(Material material, Component name, List<Component> lore) {
        return named(new ItemStack(material), name, lore);
    }

    public static ItemStack named(ItemStack base, Component name, List<Component> lore) {
        ItemStack item = base.clone();
        item.editMeta(meta -> {
            meta.displayName(name);
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.values());
        });
        return item;
    }
}

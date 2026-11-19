package de.gambling.core.util;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/** Kleiner Item-Builder. */
public final class Items {
    private Items() {}

    public static ItemStack of(Material mat, String name, String... lore) {
        return of(mat, 1, name, lore);
    }

    public static ItemStack of(Material mat, int amount, String name, String... lore) {
        ItemStack it = new ItemStack(mat, Math.max(1, Math.min(64, amount)));
        it.editMeta(meta -> {
            meta.displayName(Msg.item(name));
            if (lore.length > 0) {
                List<Component> l = new ArrayList<>();
                for (String s : lore) l.add(Msg.item("<gray>" + s));
                meta.lore(l);
            }
            meta.addItemFlags(ItemFlag.values());
        });
        return it;
    }

    public static ItemStack tagged(ItemStack it, String tag) {
        it.editMeta(meta -> meta.getPersistentDataContainer().set(Keys.ITEM, PersistentDataType.STRING, tag));
        return it;
    }

    public static String tag(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(Keys.ITEM, PersistentDataType.STRING);
    }

    public static ItemStack glow(ItemStack it) {
        it.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        return it;
    }

    public static ItemStack filler() {
        return of(Material.BLACK_STAINED_GLASS_PANE, " ");
    }
}

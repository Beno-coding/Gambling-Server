package de.gambling.core.attack;

import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

public final class PlayerReset {
    private PlayerReset() {}

    /** Leert Inventar, Effekte usw. – Leben/Hunger voll. */
    public static void clear(Player p) {
        p.getInventory().clear();
        p.getEnderChest().clear();
        p.setItemOnCursor(null);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setLevel(0);
        p.setExp(0);
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max != null ? max.getValue() : 20);
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setFireTicks(0);
        p.setFallDistance(0);
    }
}

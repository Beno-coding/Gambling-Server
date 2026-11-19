package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Speichert den Survival-Zustand (Inventar, XP, Leben, Position ...) eines Spielers,
 * wenn er die Gambling-Attack-Welt verlässt, und stellt ihn beim Betreten wieder her.
 * So bleiben Lobby/Casino und Survival sauber getrennt.
 */
public final class AttackStateStore {

    private final GamblingCore plugin;
    private final File dir;

    public AttackStateStore(GamblingCore plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "attack-states");
        dir.mkdirs();
    }

    private File file(Player p) {
        return new File(dir, p.getUniqueId() + ".yml");
    }

    public void save(Player p, Location lastLocation) {
        YamlConfiguration y = new YamlConfiguration();
        y.set("name", p.getName());
        y.set("location", lastLocation);
        y.set("inventory", encode(p.getInventory().getContents()));
        y.set("enderchest", encode(p.getEnderChest().getContents()));
        y.set("level", p.getLevel());
        y.set("exp", (double) p.getExp());
        y.set("health", p.getHealth());
        y.set("food", p.getFoodLevel());
        y.set("saturation", (double) p.getSaturation());
        y.set("gamemode", p.getGameMode() == GameMode.ADVENTURE ? GameMode.SURVIVAL.name() : p.getGameMode().name());
        y.set("effects", new ArrayList<>(p.getActivePotionEffects()));
        y.set("fire", p.getFireTicks());
        try {
            y.save(file(p));
        } catch (IOException e) {
            plugin.getLogger().severe("Konnte Attack-Zustand von " + p.getName() + " nicht speichern: " + e.getMessage());
        }
    }

    public boolean has(Player p) {
        return file(p).exists();
    }

    public Location lastLocation(Player p) {
        if (!has(p)) return null;
        Location l = YamlConfiguration.loadConfiguration(file(p)).getLocation("location");
        return (l == null || l.getWorld() == null) ? null : l;
    }

    /** Setzt Inventar etc. aus der Datei (oder ein leeres Survival-Profil). */
    @SuppressWarnings("unchecked")
    public void restore(Player p) {
        PlayerReset.clear(p);
        if (!has(p)) {
            p.setGameMode(GameMode.SURVIVAL);
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file(p));
        p.getInventory().setContents(decode(y.getString("inventory"), p.getInventory().getSize()));
        p.getEnderChest().setContents(decode(y.getString("enderchest"), p.getEnderChest().getSize()));
        p.setLevel(y.getInt("level"));
        p.setExp((float) Math.max(0, Math.min(0.9999, y.getDouble("exp"))));
        double max = p.getAttribute(Attribute.MAX_HEALTH) != null ? p.getAttribute(Attribute.MAX_HEALTH).getValue() : 20;
        p.setHealth(Math.max(1, Math.min(max, y.getDouble("health", 20))));
        p.setFoodLevel(y.getInt("food", 20));
        p.setSaturation((float) y.getDouble("saturation", 5));
        try {
            p.setGameMode(GameMode.valueOf(y.getString("gamemode", "SURVIVAL")));
        } catch (IllegalArgumentException e) {
            p.setGameMode(GameMode.SURVIVAL);
        }
        List<?> effects = y.getList("effects");
        if (effects != null) for (Object o : effects) if (o instanceof PotionEffect pe) p.addPotionEffect(pe);
        p.setFireTicks(y.getInt("fire"));
    }

    public void flush() {
        // Dateien werden sofort geschrieben – nichts zu tun.
    }

    private static String encode(ItemStack[] items) {
        ItemStack[] copy = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) copy[i] = items[i] == null ? ItemStack.empty() : items[i];
        return Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(copy));
    }

    private static ItemStack[] decode(String s, int size) {
        ItemStack[] out = new ItemStack[size];
        if (s == null || s.isEmpty()) return out;
        ItemStack[] in = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(s));
        for (int i = 0; i < Math.min(size, in.length); i++) out[i] = (in[i] == null || in[i].isEmpty()) ? null : in[i];
        return out;
    }
}

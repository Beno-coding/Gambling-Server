package de.gambling.core.world;

import de.gambling.core.util.Keys;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;

/** Hilfsklasse zum Bauen per Code (Blöcke ohne Physik, Hologramme, Klickflächen). */
public final class Canvas {

    final World w;

    public Canvas(World w) {
        this.w = w;
    }

    public void set(int x, int y, int z, Material m) {
        org.bukkit.block.Block b = w.getBlockAt(x, y, z);
        // Luft auf Luft setzen ist teuer und sinnlos -> überspringen (Arenen leeren geht so viel schneller)
        if (m == Material.AIR && b.getType().isAir()) return;
        b.setType(m, false);
    }

    public void set(int x, int y, int z, String blockData) {
        set(x, y, z, Bukkit.createBlockData(blockData));
    }

    public void set(int x, int y, int z, BlockData data) {
        w.getBlockAt(x, y, z).setBlockData(data, false);
    }

    public Material get(int x, int y, int z) {
        return w.getBlockAt(x, y, z).getType();
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, m);
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, String data) {
        BlockData d = Bukkit.createBlockData(data);
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, d);
    }

    /** Entfernt alle früher gebauten Entities in dieser Welt. */
    public void clearBuildEntities() {
        for (Entity e : w.getEntities()) {
            if (e.getScoreboardTags().contains(Keys.BUILD_TAG)) e.remove();
        }
    }

    public TextDisplay hologram(double x, double y, double z, Component text, float scale) {
        return w.spawn(new Location(w, x, y, z), TextDisplay.class, td -> {
            td.text(text);
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setTransformation(new org.bukkit.util.Transformation(
                    new org.joml.Vector3f(), new org.joml.Quaternionf(),
                    new org.joml.Vector3f(scale, scale, scale), new org.joml.Quaternionf()));
            td.setPersistent(true);
            td.addScoreboardTag(Keys.BUILD_TAG);
        });
    }

    /** Unsichtbare Klickfläche, die ein Casino-Spiel öffnet. */
    public Interaction clickArea(double x, double y, double z, float width, float height, String game) {
        return w.spawn(new Location(w, x, y, z), Interaction.class, i -> {
            i.setInteractionWidth(width);
            i.setInteractionHeight(height);
            i.setResponsive(true);
            i.setPersistent(true);
            i.addScoreboardTag(Keys.BUILD_TAG);
            i.getPersistentDataContainer().set(Keys.GAME, PersistentDataType.STRING, game);
        });
    }

    /** Kreis-Test (für runde Plattformen). */
    public static boolean inCircle(int dx, int dz, double r) {
        return dx * dx + dz * dz <= r * r + r * 0.8;
    }

    /** Deterministisches "Zufalls"-Rauschen für natürliche Formen. */
    public static int hash(int x, int z) {
        int h = x * 73856093 ^ z * 19349663;
        h ^= (h >>> 13);
        h *= 0x5bd1e995;
        return (h ^ (h >>> 15)) & 0x7fffffff;
    }
}

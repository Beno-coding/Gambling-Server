package de.gambling.core.casino.table;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Hilfen für Display-Entities auf den Spieltischen (nicht persistent – verschwinden beim Neustart). */
public final class Fx {
    public static final String TAG = "gc_table";

    private Fx() {}

    /** Liegendes Item (Gesicht nach oben, Oberkante zeigt nach Norden), um yawDeg im Uhrzeigersinn gedreht. */
    public static Quaternionf flat(float yawDeg) {
        return new Quaternionf().rotateY((float) Math.toRadians(-yawDeg)).rotateX((float) Math.toRadians(-90));
    }

    /** Karte schräg aufgestellt (tilt Grad aus der Waagerechten), Bildseite zeigt in Blickrichtung yaw+180. */
    public static Quaternionf tilted(float yawDeg, float tiltDeg) {
        return new Quaternionf().rotateY((float) Math.toRadians(-yawDeg)).rotateX((float) Math.toRadians(-90 + tiltDeg));
    }

    public static Transformation transform(Quaternionf rot, float scale) {
        return new Transformation(new Vector3f(), rot, new Vector3f(scale, scale, scale), new Quaternionf());
    }

    public static ItemDisplay item(Location loc, ItemStack item, Quaternionf rot, float scale) {
        return loc.getWorld().spawn(loc, ItemDisplay.class, d -> {
            d.setItemStack(item);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(transform(rot, scale));
            d.setPersistent(false);
            d.setTeleportDuration(6);
            d.setInterpolationDuration(4);
            d.setBrightness(new Display.Brightness(15, 15));
            d.addScoreboardTag(TAG);
        });
    }

    public static TextDisplay text(Location loc, Component text, float scale) {
        return loc.getWorld().spawn(loc, TextDisplay.class, t -> {
            t.text(text);
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(120, 0, 0, 0));
            t.setShadowed(true);
            t.setPersistent(false);
            t.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            t.addScoreboardTag(TAG);
        });
    }
}

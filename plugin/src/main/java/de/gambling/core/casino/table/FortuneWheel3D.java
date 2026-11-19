package de.gambling.core.casino.table;

import de.gambling.core.casino.logic.FortuneWheel;
import de.gambling.core.pack.PackItems;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.joml.Quaternionf;

/**
 * Großes Glücksrad an der Wand (Front nach Süden). Segment i liegt bei i*360/26 im Uhrzeigersinn, 0 oben.
 * Der Zeiger steht oben.
 */
public final class FortuneWheel3D {

    static final float SCALE = 4.2f;

    private final Plugin plugin;
    private final Location center;
    private ItemDisplay wheel, pointer;
    private float angle; // Drehung im Uhrzeigersinn (vom Betrachter aus)
    private boolean spinning;

    public FortuneWheel3D(Plugin plugin, Location center) {
        this.plugin = plugin;
        this.center = center;
    }

    private static Quaternionf rot(float cwDeg) {
        return new Quaternionf().rotateZ((float) Math.toRadians(-cwDeg));
    }

    public void spawn() {
        remove();
        wheel = Fx.item(center.clone(), PackItems.model("gc_fortune_wheel", "<gold>Glücksrad"), rot(angle), SCALE);
        pointer = Fx.item(center.clone().add(0, SCALE / 2 * 0.98, 0.08), PackItems.model("gc_fortune_pointer", "<red>Zeiger"), new Quaternionf(), 0.7f);
    }

    public void remove() {
        if (wheel != null) wheel.remove();
        if (pointer != null) pointer.remove();
    }

    public boolean spinning() { return spinning; }

    public boolean near(Location l, double d) {
        return l.getWorld().equals(center.getWorld()) && l.distanceSquared(center) <= d * d;
    }

    /** Dreht im Uhrzeigersinn, bis Segment target oben unter dem Zeiger steht (~7 s). */
    public void spin(int target, Runnable done) {
        if (wheel == null || !wheel.isValid()) spawn();
        spinning = true;
        float seg = 360f / FortuneWheel.SEGMENTS.length;
        float start = angle;
        // Segment target liegt bei target*seg + angle; soll auf 0 (mod 360)
        float need = ((-(target * seg) - start) % 360 + 360) % 360;
        float delta = need + 360 * 3;
        int ticks = 140;
        int[] lastSeg = {-1};

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                double p = Math.min(1, t / (double) ticks);
                double eased = 1 - Math.pow(1 - p, 3);
                angle = (float) (start + delta * eased);
                if (t % 2 == 0 || t >= ticks) {
                    wheel.setInterpolationDelay(0);
                    wheel.setInterpolationDuration(2);
                    wheel.setTransformation(Fx.transform(rot(angle), SCALE));
                }
                // Klackern, wenn ein Stift den Zeiger passiert
                int s = (int) Math.floor(((angle % 360) + 360) % 360 / seg);
                if (s != lastSeg[0]) {
                    lastSeg[0] = s;
                    center.getWorld().playSound(center, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.7f, 1.4f + (float) (1 - p) * 0.4f);
                }
                if (t >= ticks) {
                    cancel();
                    angle = ((start + delta) % 360 + 360) % 360;
                    spinning = false;
                    done.run();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}

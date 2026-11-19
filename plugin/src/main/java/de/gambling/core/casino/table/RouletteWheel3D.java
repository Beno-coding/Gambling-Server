package de.gambling.core.casino.table;

import de.gambling.core.casino.logic.Roulette;
import de.gambling.core.pack.PackItems;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Das echte Roulette-Rad auf dem Tisch. Fach i der Textur liegt bei i*360/37 Grad (im Uhrzeigersinn, 0 = Norden).
 * Die Kugel landet immer im Süden (zum Spieler hin); das Rad wird so gedreht, dass dort das Gewinnerfach steht.
 */
public final class RouletteWheel3D {

    static final float SCALE = 2.2f;
    /** Radius der Zahlenfelder in Blöcken (Textur: 0.88*0.86 des halben Durchmessers). */
    static final double POCKET_R = SCALE / 2 * 0.98 * 0.88 * 0.86;
    static final double TRACK_R = SCALE / 2 * 0.98 * 0.94;

    private final Plugin plugin;
    private final Location center;
    private ItemDisplay wheel, ball;
    private float angle; // aktuelle Drehung im Uhrzeigersinn (Grad)
    private boolean spinning;

    public RouletteWheel3D(Plugin plugin, Location center) {
        this.plugin = plugin;
        this.center = center;
    }

    public void spawn() {
        remove();
        wheel = Fx.item(center.clone(), PackItems.wheel(), Fx.flat(angle), SCALE);
        wheel.setInterpolationDuration(3);
        ball = Fx.item(ballPos(180, POCKET_R), PackItems.ball(), Fx.flat(0), 0.18f);
        ball.setTeleportDuration(2);
    }

    public void remove() {
        if (wheel != null) wheel.remove();
        if (ball != null) ball.remove();
    }

    public boolean spinning() { return spinning; }

    public boolean near(Location l, double dist) {
        return l.getWorld().equals(center.getWorld()) && l.distanceSquared(center) <= dist * dist;
    }

    private Location ballPos(double compassDeg, double r) {
        double a = Math.toRadians(compassDeg);
        return center.clone().add(Math.sin(a) * r, 0.03, -Math.cos(a) * r);
    }

    /** Dreht das Rad und lässt die Kugel im Fach mit Index wheelIndex landen (≈ 6 Sekunden). */
    public void spin(int wheelIndex, Runnable done) {
        if (wheel == null || !wheel.isValid()) spawn();
        spinning = true;
        float seg = 360f / Roulette.WHEEL.length;
        // Endwinkel: Fach wheelIndex soll im Süden (180°) stehen
        float target = 180f - wheelIndex * seg;
        float start = angle;
        float delta = (((target - start) % 360) + 360) % 360 + 360 * 4;
        int ticks = 120;
        World w = center.getWorld();

        new BukkitRunnable() {
            int t = 0;
            double ballAngle = 0;

            @Override
            public void run() {
                t++;
                double p = Math.min(1, t / (double) ticks);
                double eased = 1 - Math.pow(1 - p, 3);
                angle = (float) (start + delta * eased);
                if (t % 2 == 0 || t >= ticks) {
                    wheel.setInterpolationDelay(0);
                    wheel.setInterpolationDuration(2);
                    wheel.setTransformation(Fx.transform(Fx.flat(angle), SCALE));
                }
                // Kugel: läuft gegen den Uhrzeigersinn außen, wird langsamer, fällt dann ins Fach
                double ballSpeed = 22 * (1 - eased) + 0.5;
                if (p < 0.8) {
                    ballAngle -= ballSpeed;
                    ball.teleport(ballPos(ballAngle, TRACK_R));
                    if (t % 6 == 0) w.playSound(center, Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 0.6f, 1.6f);
                } else {
                    // ins Ziel gleiten (Süden, Fachradius)
                    double q = (p - 0.8) / 0.2;
                    double cur = ((ballAngle % 360) + 360) % 360;
                    double diff = ((180 - cur + 540) % 360) - 180;
                    ball.teleport(ballPos(cur + diff * Math.min(1, q * 1.2), TRACK_R + (POCKET_R - TRACK_R) * q));
                    if (q >= 1) ballAngle = 180;
                }
                if (t >= ticks) {
                    cancel();
                    angle = ((target % 360) + 360) % 360;
                    ball.teleport(ballPos(180, POCKET_R));
                    w.playSound(center, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 1f, 0.8f);
                    spinning = false;
                    done.run();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}

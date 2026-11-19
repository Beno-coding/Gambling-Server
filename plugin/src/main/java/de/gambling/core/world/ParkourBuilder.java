package de.gambling.core.world;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static de.gambling.core.util.Msg.mm;

/**
 * Schwebender Parkour-Kurs in der Lobby-Welt (weit westlich der Insel).
 * Deterministisch aus einem Seed: Start, ~40 Sprünge, alle 10 Sprünge ein Checkpoint, Ziel.
 */
public final class ParkourBuilder {

    public static final int VERSION = 1;
    public static final int SX = -200, SY = 100, SZ = 0;
    private static final Material[] JUMP = {Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE,
            Material.MAGENTA_CONCRETE, Material.ORANGE_CONCRETE, Material.CYAN_CONCRETE, Material.PINK_CONCRETE};

    /** Positionen: [0] = Start-Platte, dann Checkpoints, [last] = Ziel-Platte (Block-Koordinaten der Platte). */
    public record Course(Location start, List<Location> checkpoints, Location finish, Location spawn) {}

    /** Sprungfolge: {x, y, z, checkpoint?}. Gleiche Werte für layout() und build(). */
    static List<int[]> jumps() {
        Random r = new Random(4711);
        List<int[]> jumps = new ArrayList<>();
        int x = SX, y = SY, z = SZ - 3, dirX = 0;
        for (int i = 1; i <= 40; i++) {
            int dy = r.nextInt(10) < 3 ? 1 : (r.nextInt(10) < 3 ? -1 : 0);
            if (y + dy < SY - 6 || y + dy > SY + 14) dy = 0;
            int gap = dy == 1 ? 2 + r.nextInt(2) : 2 + r.nextInt(3); // 2–3 hoch, 2–4 flach/runter
            if (r.nextInt(4) == 0) dirX = r.nextInt(3) - 1;
            int dx = dirX * (r.nextInt(2) + 1);
            // schaffbar halten: Gesamtweite <= 4 (hoch <= 3)
            if (gap >= 4) dx = 0;
            if (gap == 3) dx = Integer.signum(dx);
            if (dy == 1 && gap == 3) dx = 0;
            z -= gap;
            x += dx;
            y += dy;
            boolean cp = i % 10 == 0 && i < 40;
            jumps.add(new int[]{x, y, z, cp ? 1 : 0});
            if (cp) z -= 2;
        }
        return jumps;
    }

    public static Course layout(World w) {
        List<Location> cps = new ArrayList<>();
        List<int[]> jumps = jumps();
        for (int[] j : jumps) if (j[3] == 1) cps.add(new Location(w, j[0], j[1] + 1, j[2]));
        int[] last = jumps.get(jumps.size() - 1);
        Location finish = new Location(w, last[0], last[1] + 1, last[2] - 4);
        Location start = new Location(w, SX, SY + 1, SZ);
        Location spawn = new Location(w, SX + 0.5, SY + 1, SZ + 3.5, 180f, 0f);
        return new Course(start, cps, finish, spawn);
    }

    public static Course build(World w) {
        Canvas c = new Canvas(w);
        // alte Reste im Bereich entfernen
        c.fill(SX - 30, SY - 10, SZ - 220, SX + 30, SY + 25, SZ + 8, Material.AIR);
        for (var e : w.getNearbyEntities(new Location(w, SX, SY, SZ - 100), 40, 30, 130))
            if (e.getScoreboardTags().contains(de.gambling.core.util.Keys.BUILD_TAG)) e.remove();

        Course course = layout(w);
        // Startplattform 7x7
        c.fill(SX - 3, SY, SZ - 2, SX + 3, SY, SZ + 4, Material.POLISHED_DEEPSLATE);
        c.fill(SX - 3, SY, SZ - 2, SX + 3, SY, SZ - 2, Material.GOLD_BLOCK);
        c.set(SX, SY + 1, SZ, Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
        for (int[] o : new int[][]{{-3, 4}, {3, 4}}) {
            c.fill(SX + o[0], SY + 1, SZ + o[1], SX + o[0], SY + 2, SZ + o[1], Material.POLISHED_BLACKSTONE_WALL);
            c.set(SX + o[0], SY + 3, SZ + o[1], "minecraft:lantern[hanging=false]");
        }
        // Rückweg-Portal zur Lobby hinter dem Start
        for (int dx = -2; dx <= 2; dx++)
            for (int dy = 0; dy <= 5; dy++)
                if (Math.abs(dx) == 2 || dy == 0 || dy == 5) c.set(SX + dx, SY + dy, SZ + 5, Material.POLISHED_DEEPSLATE);
        c.fill(SX - 1, SY + 1, SZ + 5, SX + 1, SY + 4, SZ + 5, "minecraft:nether_portal[axis=x]");

        // Sprünge
        int n = 0;
        for (int[] j : jumps()) {
            n++;
            int x = j[0], y = j[1], z = j[2];
            if (j[3] == 1) {
                c.fill(x - 1, y, z - 1, x + 1, y, z + 1, Material.GOLD_BLOCK);
                c.set(x, y + 1, z, Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
                c.hologram(x + 0.5, y + 2.2, z + 0.5, mm("<gold><b>Checkpoint " + (n / 10) + "</b>"), 0.8f);
            } else {
                c.set(x, y, z, JUMP[n % JUMP.length]);
            }
        }
        // Ziel
        Location f = course.finish();
        int fx = f.getBlockX(), fy = f.getBlockY() - 1, fz = f.getBlockZ();
        c.fill(fx - 2, fy, fz - 2, fx + 2, fy, fz + 2, Material.EMERALD_BLOCK);
        c.set(fx, fy + 1, fz, Material.HEAVY_WEIGHTED_PRESSURE_PLATE);
        c.hologram(fx + 0.5, fy + 2.8, fz + 0.5, mm("<green><b>ZIEL!</b>"), 1.4f);
        c.hologram(SX + 0.5, SY + 3.4, SZ + 0.6, mm("<aqua><b>PARKOUR</b>\n<gray>Tritt auf die Platte zum Starten\n<yellow>Belohnung: Coins für den ersten Lauf am Tag"), 1.1f);
        return course;
    }
}

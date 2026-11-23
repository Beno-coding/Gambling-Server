package de.gambling.core.lobby;

import de.gambling.core.util.Msg;
import de.gambling.core.world.Canvas;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Eigene Gunfight-Map "Oase" (Wüstenstadt): Verteidiger-Spawn im Norden, Angreifer-Spawn im Süden,
 * Bomben-Plätze A (West) und B (Ost), Markt in der Mitte, Teleporter zwischen A- und B-Vorplatz.
 * Jedes Zeichen = 3x3 Blöcke. # Wand, . Boden, A/B Bomben-Platz, a/d Spawn, c Kiste, T/U Teleporter.
 */
final class GfMap {

    static final String NAME = "Oase";
    static final int CELL = 3, FLOOR = 64, WALL = 6;
    static final String[] GRID = {
            "########################################",
            "###############dddddddddd###############",
            "###############dddddddddd###############",
            "###############dddddddddd###############",
            "#####.....c........................#####",
            "#####........................c.....#####",
            "###..........######..######..........###",
            "###.c........######..######.c........###",
            "###..AAAAAAc.######..######..BBBBBBc.###",
            "###..AAAAAA..####......####..BBBBBB..###",
            "###..AAAcAA............####..BBBcBB..###",
            "###..AAAAAA............####..BBBBBB..###",
            "###..........####.c....####..........###",
            "###...####..#####..........#..####...###",
            "###...##.....####....c..........##...###",
            "###...##.....####......####.....##...###",
            "###...##.....####......####.....##...###",
            "###...##.....######..######.....##...###",
            "###...###..########..########..###...###",
            "##..........#######..#######..........##",
            "##.....c....#######..#######....c.....##",
            "##.T........#######..#######........U.##",
            "##..........#######..#######..........##",
            "######......c.....................######",
            "######.....................c......######",
            "##############aaaaaaaaaaaa##############",
            "##############aacaaaaaacaa##############",
            "##############aaaaaaaaaaaa##############",
            "##############aaaaaaaaaaaa##############",
            "########################################"
    };
    static final int W = GRID[0].length(), H = GRID.length;

    static char at(int cx, int cz) {
        if (cx < 0 || cz < 0 || cx >= W || cz >= H) return '#';
        return GRID[cz].charAt(cx);
    }

    /** Zelle an einer Blockposition. */
    static char cellOf(double x, double z) {
        return at((int) Math.floor((x + W * CELL / 2.0) / CELL), (int) Math.floor((z + H * CELL / 2.0) / CELL));
    }

    /** Callout-Bereiche (Zellen x1,z1,x2,z2), spezifische zuerst. */
    private static final Object[][] ZONES = {
            {"Verteidiger-Spawn", 15, 1, 24, 3}, {"Angreifer-Spawn", 14, 25, 25, 28},
            {"Mitte-Tür", 19, 6, 20, 8}, {"A-Fenster", 13, 10, 16, 11}, {"B-Tür", 23, 13, 26, 14},
            {"Platz A", 3, 6, 12, 12}, {"Platz B", 27, 6, 36, 12}, {"Markt", 17, 9, 22, 16},
            {"A-Halle", 8, 13, 12, 18}, {"A-Gasse", 3, 13, 5, 18}, {"A-Vorplatz", 2, 19, 11, 22},
            {"B-Garten", 27, 13, 31, 18}, {"B-Gasse", 34, 13, 36, 18}, {"B-Vorplatz", 28, 19, 37, 22},
            {"Mitte unten", 19, 17, 20, 22}, {"Angreifer-Gang", 6, 23, 33, 24}, {"Verteidiger-Gang", 5, 4, 34, 5},
    };

    static String zone(double x, double z) {
        int cx = (int) Math.floor((x + W * CELL / 2.0) / CELL), cz = (int) Math.floor((z + H * CELL / 2.0) / CELL);
        for (Object[] zn : ZONES)
            if (cx >= (int) zn[1] && cx <= (int) zn[3] && cz >= (int) zn[2] && cz <= (int) zn[4]) return (String) zn[0];
        return "Unterwegs";
    }

    static double bx(int cx) { return cx * CELL - W * CELL / 2.0; }

    static double bz(int cz) { return cz * CELL - H * CELL / 2.0; }

    /** Mitte einer Zelle (auf dem Boden). */
    static Location center(World w, int cx, int cz) {
        return new Location(w, bx(cx) + 1.5, FLOOR + 1, bz(cz) + 1.5);
    }

    static List<int[]> cells(char ch) {
        List<int[]> l = new ArrayList<>();
        for (int z = 0; z < H; z++) for (int x = 0; x < W; x++) if (at(x, z) == ch) l.add(new int[]{x, z});
        return l;
    }

    static double[] siteCenter(char site) {
        double sx = 0, sz = 0;
        List<int[]> c = cells(site);
        for (int[] p : c) { sx += bx(p[0]) + 1.5; sz += bz(p[1]) + 1.5; }
        return new double[]{sx / c.size(), sz / c.size()};
    }

    private static Material wallMat(int x, int y, int z) {
        if (y == FLOOR + WALL) return Material.CUT_SANDSTONE;
        int h = Math.abs(Canvas.hash(x * 3 + y, z * 7 - y));
        if (y == FLOOR + 3 && h % 2 == 0) return Material.CUT_RED_SANDSTONE;
        return switch (h % 9) {
            case 0 -> Material.CHISELED_SANDSTONE;
            case 1, 2 -> Material.SMOOTH_SANDSTONE;
            case 3 -> Material.CUT_SANDSTONE;
            default -> Material.SANDSTONE;
        };
    }

    static void build(World w) {
        Canvas c = new Canvas(w);
        int x0 = (int) bx(0), z0 = (int) bz(0);
        c.fill(x0 - 4, FLOOR - 3, z0 - 4, x0 + W * CELL + 4, FLOOR + WALL + 4, z0 + H * CELL + 4, Material.AIR);
        for (int cz = 0; cz < H; cz++)
            for (int cx = 0; cx < W; cx++) {
                char ch = at(cx, cz);
                int bx = (int) bx(cx), bz = (int) bz(cz);
                for (int dx = 0; dx < CELL; dx++)
                    for (int dz = 0; dz < CELL; dz++) {
                        int x = bx + dx, z = bz + dz;
                        c.set(x, FLOOR - 1, z, Material.SANDSTONE);
                        if (ch == '#') {
                            // Außenseiten der Wände mit Muster, innen schlichter Sandstein
                            boolean edge = false;
                            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}})
                                if (at(cx + o[0], cz + o[1]) != '#') edge = true;
                            int top = FLOOR + WALL;
                            for (int y = FLOOR; y <= top; y++) c.set(x, y, z, edge ? wallMat(x, y, z) : (y == top ? Material.SMOOTH_SANDSTONE : Material.SANDSTONE));
                            continue;
                        }
                        Material floor = switch (ch) {
                            case 'A', 'B' -> (dx + dz) % 2 == 0 ? Material.ORANGE_TERRACOTTA : Material.YELLOW_TERRACOTTA;
                            case 'a' -> Material.RED_SANDSTONE;
                            case 'd' -> Material.SMOOTH_QUARTZ;
                            case 'T', 'U' -> dx == 1 && dz == 1 ? Material.LODESTONE : Material.POLISHED_BLACKSTONE_BRICKS;
                            default -> Math.abs(Canvas.hash(x, z)) % 7 == 0 ? Material.SAND : Math.abs(Canvas.hash(x, z)) % 5 == 0 ? Material.CUT_SANDSTONE : Material.SMOOTH_SANDSTONE;
                        };
                        c.set(x, FLOOR, z, floor);
                        if (ch == 'c' && dx < 2 && dz < 2) {
                            c.set(x, FLOOR + 1, z, (dx + dz) % 2 == 0 ? Material.BARREL : Material.STRIPPED_SPRUCE_WOOD);
                            c.set(x, FLOOR + 2, z, dx == 0 && dz == 0 ? Material.STRIPPED_SPRUCE_WOOD : Material.BARREL);
                        }
                    }
            }
        // Dach-Barriere: niemand klettert über die Wände
        for (int x = x0 - 2; x <= x0 + W * CELL + 2; x++)
            for (int z = z0 - 2; z <= z0 + H * CELL + 2; z++) c.set(x, FLOOR + WALL + 3, z, Material.BARRIER);
        // Laternen auf den Wandkanten
        for (int cz = 0; cz < H; cz += 3)
            for (int cx = 0; cx < W; cx += 4)
                if (at(cx, cz) == '#' && (at(cx + 1, cz) != '#' || at(cx, cz + 1) != '#'))
                    c.set((int) bx(cx) + 1, FLOOR + WALL + 1, (int) bz(cz) + 1, Material.LANTERN);
        // Beschriftungen
        for (char s : new char[]{'A', 'B'}) {
            double[] m = siteCenter(s);
            holo(c, m[0], FLOOR + 5.5, m[1], "<gold><b>" + s + "</b>\n<gray>Bomben-Platz", 3.0f);
        }
        label(c, 19.5, 12.5, "<yellow>Markt");
        label(c, 10, 15.5, "<yellow>A-Halle");
        label(c, 4, 15, "<yellow>A-Gasse");
        label(c, 29, 15.5, "<yellow>B-Garten");
        label(c, 35, 15, "<yellow>B-Gasse");
        for (int[] t : cells('T')) holo(c, bx(t[0]) + 1.5, FLOOR + 2.6, bz(t[1]) + 1.5, "<light_purple><b>Teleporter</b>\n<gray>→ B-Vorplatz", 1.0f);
        for (int[] t : cells('U')) holo(c, bx(t[0]) + 1.5, FLOOR + 2.6, bz(t[1]) + 1.5, "<light_purple><b>Teleporter</b>\n<gray>→ A-Vorplatz", 1.0f);
    }

    private static void label(Canvas c, double cx, double cz, String text) {
        holo(c, bx(0) + cx * CELL, FLOOR + 4.2, bz(0) + cz * CELL, text, 1.2f);
    }

    private static void holo(Canvas c, double x, double y, double z, String text, float scale) {
        var td = c.hologram(x, y, z, Msg.mm(text), scale);
        td.setPersistent(false);
    }
}

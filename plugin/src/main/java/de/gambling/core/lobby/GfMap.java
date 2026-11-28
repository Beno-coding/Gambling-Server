package de.gambling.core.lobby;

import de.gambling.core.util.Msg;
import de.gambling.core.world.Canvas;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Gunfight-Maps (eigene Entwürfe), aus einem Raster gebaut. Jedes Zeichen = 3x3 Blöcke:
 * # Wand, . Boden, A/B/C Bomben-Platz, a/d Spawn Angreifer/Verteidiger, c Deckung (Kiste/Container/Säule),
 * T/U Teleporter, ~ Wasser, = Brücke, p Säule (bricht Sichtlinien), h Podest (1 Block höher).
 * Oase: Wüstenstadt mit Teleportern • Hafen: Container und Kanal • Tempel: Dschungel-Ruine mit 3 Plätzen.
 */
final class GfMap {

    static final int CELL = 3, FLOOR = 64, WALL = 6, W = 40, H = 30;

    /** Aussehen einer Map. */
    record Palette(Material[] floor, Material[] wall, Material wallAccent, Material wallTop, Material base,
                   Material site1, Material site2, Material att, Material def, Material crate1, Material crate2, Material lantern, Material deco) {}

    record Def(String name, String desc, String[] grid, Palette pal, Object[][] zones, Object[][] labels) {}

    static final List<Def> MAPS = List.of(
            new Def("Oase", "Wüstenstadt, Teleporter zwischen A und B", new String[]{
                    "########################################",
                    "###############dddddddddd###############",
                    "########.......dddddddddd.......########",
                    "########..c..p.dddddddddd....c..########",
                    "########.....p####p.######......########",
                    "#########...######..########.p.#########",
                    "##..........h.####..######............##",
                    "##.h.......c..#####....###.h..p....c..##",
                    "##..AAAAAAA...#####....###...BBBBBBB..##",
                    "##..AcAAAAA...#######..###...BBBcBBB..##",
                    "##..AAAAcAA...##.......h##...BBBBBBB..##",
                    "##..AAAAAAA...##...p....##...BBBBBBB..##",
                    "##....p...........c...p.##....c..p..h.##",
                    "##......................##............##",
                    "###...####..####.....c.....##..###...###",
                    "###...##.....###h...............##...###",
                    "###...##..p..###........###..p..##...###",
                    "###...##.....######..######.....##...###",
                    "###..###.....####....######.....###..###",
                    "###..###..#######..#########..#####..###",
                    "##..........#####.p#########..........##",
                    "##.....c....#####..#########....c.....##",
                    "##.T.p......#####...########......p.U.##",
                    "##..........#####...########..........##",
                    "######......c.###......###........######",
                    "######.....................c......######",
                    "##############aaaaaaaaaaaa##############",
                    "##############aacaaaaaacaa##############",
                    "##############aaaaaaaaaaaa##############",
                    "########################################"
            }, new Palette(new Material[]{Material.SMOOTH_SANDSTONE, Material.SAND, Material.CUT_SANDSTONE},
                    new Material[]{Material.SANDSTONE, Material.SMOOTH_SANDSTONE, Material.CHISELED_SANDSTONE, Material.CUT_SANDSTONE},
                    Material.CUT_RED_SANDSTONE, Material.CUT_SANDSTONE, Material.SANDSTONE,
                    Material.ORANGE_TERRACOTTA, Material.YELLOW_TERRACOTTA, Material.RED_SANDSTONE, Material.SMOOTH_QUARTZ,
                    Material.BARREL, Material.STRIPPED_SPRUCE_WOOD, Material.LANTERN, null),
                    new Object[][]{
                            {"Verteidiger-Spawn", 15, 1, 24, 3}, {"Angreifer-Spawn", 14, 25, 25, 28},
                            {"Mitte-Tür", 19, 6, 20, 8}, {"A-Fenster", 13, 10, 16, 11}, {"B-Tür", 23, 13, 26, 14},
                            {"Platz A", 3, 6, 12, 12}, {"Platz B", 27, 6, 36, 12}, {"Markt", 17, 9, 22, 16},
                            {"A-Halle", 8, 13, 12, 18}, {"A-Gasse", 3, 13, 5, 18}, {"A-Vorplatz", 2, 19, 11, 22},
                            {"B-Garten", 27, 13, 31, 18}, {"B-Gasse", 34, 13, 36, 18}, {"B-Vorplatz", 28, 19, 37, 22},
                            {"Mitte unten", 19, 17, 20, 22}, {"Angreifer-Gang", 6, 23, 33, 24}, {"Verteidiger-Gang", 5, 4, 34, 5}},
                    new Object[][]{{19.5, 12.5, "Markt"}, {10.0, 15.5, "A-Halle"}, {4.0, 15.0, "A-Gasse"}, {29.0, 15.5, "B-Garten"}, {35.0, 15.0, "B-Gasse"}}),
            new Def("Hafen", "Container, Kanal mit drei Brücken, Lagerhallen", new String[]{
                    "########################################",
                    "##############dddddddddddd##############",
                    "##############dddddddddddd##############",
                    "#############.dddddddddddd.#############",
                    "####.....c....###..#######p.........####",
                    "####.......p.####..########.p.c.....####",
                    "##............###..#######............##",
                    "##...c....pc..###pp#######..c.......c.##",
                    "##..AAAAAAA...##....p...##...BBBBBBB..##",
                    "##h.AAAAAAA...##......c.##...BBBBBBB.h##",
                    "##..AAAAAcA...##.c......##...BBBBcBB..##",
                    "##..AAAAAAA...##h......h##...BBBBBBB..##",
                    "##....p.......##........##.......p....##",
                    "##.....p..c...##...c....##....cp......##",
                    "#~~~p===~~~~~~~~~~=pp=~~~~~~~~~~p=p~~~~#",
                    "#~~~~===~~p~~~~~~~==p=~~~~~~~~p~===~~~~#",
                    "##....p......###........###......p....##",
                    "###.........######....######.......c.###",
                    "###c......c.######.c..######.c.......###",
                    "###.h.........##........##.........h.###",
                    "###.....c.....##..####p.##.......c...###",
                    "###.........####..####..####.........###",
                    "####...c....p......p.......p........####",
                    "####.............p.............c....####",
                    "##############aaaaaaaaaaaa##############",
                    "##############aacaaaaaacaa##############",
                    "##############aaaaaaaaaaaa##############",
                    "##############aaaaaaaaaaaa##############",
                    "########################################",
                    "########################################"
            }, new Palette(new Material[]{Material.SMOOTH_STONE, Material.POLISHED_ANDESITE, Material.STONE},
                    new Material[]{Material.BRICKS, Material.BRICKS, Material.STONE_BRICKS, Material.POLISHED_ANDESITE},
                    Material.DARK_OAK_PLANKS, Material.SMOOTH_STONE, Material.STONE,
                    Material.YELLOW_CONCRETE, Material.BLACK_CONCRETE, Material.RED_CONCRETE, Material.LIGHT_BLUE_CONCRETE,
                    Material.ORANGE_CONCRETE, Material.CYAN_CONCRETE, Material.LANTERN, null),
                    new Object[][]{
                            {"Verteidiger-Spawn", 14, 1, 25, 3}, {"Angreifer-Spawn", 14, 24, 25, 27},
                            {"Platz A", 2, 6, 13, 12}, {"Platz B", 26, 6, 37, 12}, {"Kranplatz", 16, 6, 23, 12},
                            {"West-Brücke", 5, 13, 7, 16}, {"Mittel-Brücke", 18, 13, 21, 16}, {"Ost-Brücke", 32, 13, 34, 16},
                            {"Kanal", 1, 14, 38, 15}, {"Nordkai", 2, 13, 37, 13}, {"Südkai", 2, 16, 37, 16},
                            {"A-Lager", 3, 17, 12, 21}, {"B-Lager", 27, 17, 36, 21}, {"Mittelgasse", 18, 17, 21, 22},
                            {"Angreifer-Gang", 4, 22, 35, 23}, {"Verteidiger-Gang", 4, 4, 35, 5}},
                    new Object[][]{{19.5, 10.0, "Kranplatz"}, {7.5, 19.0, "A-Lager"}, {31.5, 19.0, "B-Lager"}, {19.5, 19.5, "Mittelgasse"}}),
            new Def("Tempel", "Dschungel-Ruine mit drei Bomben-Plätzen A, B und C", new String[]{
                    "########################################",
                    "###############dddddddddd###############",
                    "###############dddddddddd###############",
                    "##############.dddddddddd.##############",
                    "###............##########....c.......###",
                    "###.......c...############...........###",
                    "####...##########################...####",
                    "##.........####..........####.........##",
                    "##...c.....####.cBBBBBBc.####.c.......##",
                    "##.AAAAAA....p...BBBBBB...p....CCCCCC.##",
                    "##.AAApAA.......pBBBBBB...p....CCpCCC.##",
                    "##.AAAAAAc.####....c.....####..CCCcCC.##",
                    "##hAAAAAA..#####....h.p.#####..CCCCCCh##",
                    "##.....c...#####..c.....#####.......c.##",
                    "####...#########.p...c..########...#####",
                    "####...#########........########...#####",
                    "####...#####...............h####...#####",
                    "######...###..c....c..p.....##...#######",
                    "######...........p.......c.......#######",
                    "######...###h......p........##...#######",
                    "###.p...........########p......c.....###",
                    "###.....c......p########...........p.###",
                    "###############aaaaaaaaaa###############",
                    "###############aacaaaacaa###############",
                    "###############aaaaaaaaaa###############",
                    "###############aaaaaaaaaa###############",
                    "###############aaaaaaaaaa###############",
                    "########################################",
                    "########################################",
                    "########################################"
            }, new Palette(new Material[]{Material.MOSSY_COBBLESTONE, Material.STONE_BRICKS, Material.COBBLESTONE},
                    new Material[]{Material.MOSSY_STONE_BRICKS, Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_COBBLESTONE},
                    Material.CHISELED_STONE_BRICKS, Material.MOSS_BLOCK, Material.STONE,
                    Material.SMOOTH_SANDSTONE, Material.CHISELED_SANDSTONE, Material.RED_NETHER_BRICKS, Material.PRISMARINE_BRICKS,
                    Material.CHISELED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.SOUL_LANTERN, Material.AZALEA_LEAVES),
                    new Object[][]{
                            {"Verteidiger-Spawn", 15, 1, 24, 3}, {"Angreifer-Spawn", 15, 22, 24, 26},
                            {"Platz A", 2, 7, 10, 13}, {"Platz B", 15, 7, 24, 11}, {"Platz C", 29, 7, 37, 13},
                            {"Säulengang A", 11, 9, 14, 10}, {"Säulengang C", 25, 9, 28, 10}, {"Innenhof", 16, 12, 23, 15},
                            {"A-Treppe", 4, 14, 6, 19}, {"C-Treppe", 32, 14, 34, 19}, {"Garten", 7, 16, 31, 19},
                            {"Angreifer-Gang", 3, 20, 36, 21}, {"Tempelhalle", 3, 4, 36, 6}},
                    new Object[][]{{19.5, 13.5, "Innenhof"}, {19.5, 17.5, "Garten"}, {5.0, 16.5, "A-Treppe"}, {33.0, 16.5, "C-Treppe"}})
    );

    private static Def current = MAPS.get(0);

    static Def current() { return current; }

    static String name() { return current.name(); }

    static Def find(String name) {
        for (Def d : MAPS) if (d.name().equalsIgnoreCase(name)) return d;
        return null;
    }

    static void select(Def d) { current = d; }

    static char at(int cx, int cz) {
        if (cx < 0 || cz < 0 || cx >= W || cz >= H) return '#';
        return current.grid()[cz].charAt(cx);
    }

    /** Zelle an einer Blockposition. */
    static char cellOf(double x, double z) {
        return at((int) Math.floor((x + W * CELL / 2.0) / CELL), (int) Math.floor((z + H * CELL / 2.0) / CELL));
    }

    static boolean isSite(char c) { return c == 'A' || c == 'B' || c == 'C'; }

    static String zone(double x, double z) {
        int cx = (int) Math.floor((x + W * CELL / 2.0) / CELL), cz = (int) Math.floor((z + H * CELL / 2.0) / CELL);
        for (Object[] zn : current.zones())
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

    /** Positionen für Ziel-Puppen im Testmodus: Plätze, Mitte, Verteidiger-Bereich. */
    static List<Location> dummySpots(World w) {
        List<Location> l = new ArrayList<>();
        for (char s : new char[]{'A', 'B', 'C'}) {
            List<int[]> c = cells(s);
            if (c.isEmpty()) continue;
            int[] a = c.get(c.size() / 3), b = c.get(2 * c.size() / 3);
            l.add(center(w, a[0], a[1]));
            l.add(center(w, b[0], b[1]));
        }
        for (int[] p : new int[][]{{19, 12}, {20, 4}, {9, 20}, {30, 20}})
            if (at(p[0], p[1]) == '.') l.add(center(w, p[0], p[1]));
        return l;
    }

    private static Material wallMat(Palette p, int x, int y, int z) {
        if (y == FLOOR + WALL) return p.wallTop();
        int h = Math.abs(Canvas.hash(x * 3 + y, z * 7 - y));
        if (y == FLOOR + 3 && h % 2 == 0) return p.wallAccent();
        Material[] m = p.wall();
        return m[h % m.length];
    }

    static void build(World w) {
        Canvas c = new Canvas(w);
        Palette p = current.pal();
        c.clearBuildEntities();
        int x0 = (int) bx(0), z0 = (int) bz(0);
        c.fill(x0 - 4, FLOOR - 3, z0 - 4, x0 + W * CELL + 4, FLOOR + WALL + 4, z0 + H * CELL + 4, Material.AIR);
        for (int cz = 0; cz < H; cz++)
            for (int cx = 0; cx < W; cx++) {
                char ch = at(cx, cz);
                int bx = (int) bx(cx), bz = (int) bz(cz);
                for (int dx = 0; dx < CELL; dx++)
                    for (int dz = 0; dz < CELL; dz++) {
                        int x = bx + dx, z = bz + dz;
                        c.set(x, FLOOR - 2, z, p.base());
                        c.set(x, FLOOR - 1, z, p.base());
                        if (ch == '#') {
                            boolean edge = false;
                            for (int[] o : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}})
                                if (at(cx + o[0], cz + o[1]) != '#') edge = true;
                            int top = FLOOR + WALL;
                            for (int y = FLOOR; y <= top; y++) c.set(x, y, z, edge ? wallMat(p, x, y, z) : (y == top ? p.wallTop() : p.base()));
                            if (edge && p.deco() != null && Math.abs(Canvas.hash(x * 5, z * 3)) % 4 == 0) c.set(x, top + 1, z, p.deco());
                            continue;
                        }
                        if (ch == '~') {
                            c.set(x, FLOOR - 1, z, Material.WATER);
                            c.set(x, FLOOR, z, Material.WATER);
                            continue;
                        }
                        Material[] fl = p.floor();
                        int hh = Math.abs(Canvas.hash(x, z));
                        Material floor = switch (ch) {
                            case 'A', 'B', 'C' -> (dx + dz) % 2 == 0 ? p.site1() : p.site2();
                            case 'a' -> p.att();
                            case 'd' -> p.def();
                            case 'T', 'U' -> dx == 1 && dz == 1 ? Material.LODESTONE : Material.POLISHED_BLACKSTONE_BRICKS;
                            case '=' -> Material.SPRUCE_PLANKS;
                            default -> hh % 7 == 0 ? fl[1] : hh % 5 == 0 ? fl[2] : fl[0];
                        };
                        c.set(x, FLOOR, z, floor);
                        if (ch == '=') c.set(x, FLOOR - 1, z, Material.WATER);
                        if (ch == 'h') c.set(x, FLOOR + 1, z, dx == 1 && dz == 1 ? p.wallAccent() : fl[0]);
                        if (ch == 'p' && dx < 2 && dz < 2)
                            for (int y = FLOOR + 1; y <= FLOOR + WALL; y++) c.set(x, y, z, y == FLOOR + WALL ? p.wallTop() : wallMat(p, x, y, z));
                        if (ch == 'c' && dx < 2 && dz < 2) {
                            c.set(x, FLOOR + 1, z, (dx + dz) % 2 == 0 ? p.crate1() : p.crate2());
                            c.set(x, FLOOR + 2, z, dx == 0 && dz == 0 ? p.crate2() : p.crate1());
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
                    c.set((int) bx(cx) + 1, FLOOR + WALL + 1, (int) bz(cz) + 1, p.lantern());
        // Beschriftungen
        for (char s : new char[]{'A', 'B', 'C'}) {
            if (cells(s).isEmpty()) continue;
            double[] m = siteCenter(s);
            holo(c, m[0], FLOOR + 5.5, m[1], "<gold><b>" + s + "</b>\n<gray>Bomben-Platz", 3.0f);
        }
        for (Object[] lb : current.labels()) label(c, ((Number) lb[0]).doubleValue(), ((Number) lb[1]).doubleValue(), "<yellow>" + lb[2]);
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

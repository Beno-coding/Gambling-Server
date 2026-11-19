package de.gambling.core.world;

import de.gambling.core.util.Keys;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

import static de.gambling.core.util.Msg.mm;

/**
 * Baut das Casino: eine große Halle mit Spieltischen, Dealern (Villager) und einer Reihe Slot-Maschinen.
 * Eingang/Ausgang (Portal zur Lobby) im Süden.
 */
public final class CasinoBuilder {

    public static final int FLOOR = 64;
    /** Bei Änderungen am Bau erhöhen -> bestehende Casinos werden beim Start neu gebaut. */
    public static final int VERSION = 10;
    public static final int POKER_X = 18, POKER_Z = 7;
    public static final int WHEEL_X = 0;
    public static final int Z_HALF = 20;
    public static final int ROULETTE_X = -18, ROULETTE_Z = -9;
    public static final int BJ_X = 18, BJ_Z = -9;
    public static final int BAC_X = -18, BAC_Z = 7;
    public static final int SLOT_Z = -18;
    /** Slot-Automaten (x, z) – Front zeigt nach Süden. Reihe an der Nordwand + Insel in der Mitte. */
    public static final int[][] SLOTS = {{-9, SLOT_Z}, {-6, SLOT_Z}, {-3, SLOT_Z}, {3, SLOT_Z}, {6, SLOT_Z}, {9, SLOT_Z},
            {-10, -5}, {-7, -5}, {7, -5}, {10, -5}};
    static final int X = 30, Z = 20, H = 10;

    public static Location spawn(World w) {
        return new Location(w, 0.5, FLOOR + 1, 16.5, 180f, 0f);
    }

    public static List<Portal> portals(String world) {
        return List.of(new Portal(world, -2, FLOOR + 1, Z, 2, FLOOR + 5, Z, Portal.Destination.LOBBY));
    }

    public static void build(World w) {
        Canvas c = new Canvas(w);
        c.clearBuildEntities();

        // Hülle (alter, höherer Bau wird mit entfernt)
        c.fill(-X, FLOOR, -Z, X, FLOOR + 14, Z, Material.AIR);

        // ---------------------------------------------------------- Boden: dunkelroter Casino-Teppich
        for (int x = -X; x <= X; x++) {
            for (int z = -Z; z <= Z; z++) {
                int ax = Math.abs(x), az = Math.abs(z);
                Material m = Material.RED_TERRACOTTA;
                if (((x + 100) % 6 == 0 && (z + 100) % 6 == 0)) m = Material.ORANGE_TERRACOTTA;          // Teppich-Punkte
                else if (((x + z + 200) % 6 == 0) || ((x - z + 200) % 6 == 0)) m = Material.BROWN_TERRACOTTA; // Rautengitter
                if (ax <= 2) m = Material.DARK_OAK_PLANKS;                                                  // Laufsteg
                if (ax == 3) m = Material.POLISHED_BLACKSTONE;
                if (ax == X || az == Z) m = Material.DARK_OAK_PLANKS;
                c.set(x, FLOOR, z, m);
                c.set(x, FLOOR - 1, z, Material.STONE);
            }
        }
        for (int z = -Z + 1; z <= Z - 1; z++) c.fill(-1, FLOOR + 1, z, 1, FLOOR + 1, z, Material.RED_CARPET);

        // Tisch-Inseln: Parkett mit schwarzer Einfassung
        for (int[] t : new int[][]{{ROULETTE_X, ROULETTE_Z}, {BJ_X, BJ_Z}, {BAC_X, BAC_Z}, {18, 7}}) {
            for (int x = t[0] - 6; x <= t[0] + 6; x++)
                for (int z = t[1] - 4; z <= t[1] + 4; z++) {
                    boolean edge = Math.abs(x - t[0]) == 6 || Math.abs(z - t[1]) == 4;
                    c.set(x, FLOOR, z, edge ? Material.POLISHED_BLACKSTONE_BRICKS : Material.DARK_OAK_PLANKS);
                }
            hangingLamp(c, t[0], t[1] - 1);
            hangingLamp(c, t[0], t[1] + 2);
            for (int[] o : new int[][]{{-6, -4}, {6, -4}, {-6, 4}, {6, 4}}) c.set(t[0] + o[0], FLOOR + 1, t[1] + o[1], Material.POTTED_AZALEA_BUSH);
        }

        // ---------------------------------------------------------- Wände: Holzvertäfelung, Goldleiste, rote Bespannung
        for (int y = FLOOR + 1; y < FLOOR + H; y++) {
            for (int x = -X; x <= X; x++) {
                c.set(x, y, -Z, wall(x, y));
                c.set(x, y, Z, wall(x, y));
            }
            for (int z = -Z; z <= Z; z++) {
                c.set(-X, y, z, wall(z, y));
                c.set(X, y, z, wall(z, y));
            }
        }
        // ---------------------------------------------------------- Kassettendecke mit warmem Licht
        for (int x = -X; x <= X; x++) {
            for (int z = -Z; z <= Z; z++) {
                Material m = Material.DARK_OAK_PLANKS;
                if ((x + 100) % 10 == 0 || (z + 100) % 10 == 0) m = Material.STRIPPED_DARK_OAK_WOOD;
                if ((x + 100) % 5 == 0 && (z + 100) % 5 == 0 && (x + 100) % 10 != 0 && (z + 100) % 10 != 0) m = Material.OCHRE_FROGLIGHT;
                c.set(x, FLOOR + H, z, m);
                c.set(x, FLOOR + H + 1, z, Material.BLACK_CONCRETE);
            }
        }
        chandelier(c, 0, 2);
        chandelier(c, 0, -10);

        // ---------------------------------------------------------- Eingang
        for (int x = -3; x <= 3; x++)
            for (int y = FLOOR; y <= FLOOR + 6; y++)
                if (x == -3 || x == 3 || y == FLOOR + 6) c.set(x, y, Z, Material.GOLD_BLOCK);
        c.fill(-2, FLOOR + 1, Z, 2, FLOOR + 5, Z, "minecraft:nether_portal[axis=x]");
        c.fill(-2, FLOOR + 1, Z + 1, 2, FLOOR + 5, Z + 1, Material.BLACK_CONCRETE);
        c.hologram(0.5, FLOOR + 7.2, Z - 0.6, mm("<yellow>⬅ Zurück zur Lobby"), 1.0f);
        // Absperrkordeln am Eingang
        for (int z = Z - 5; z <= Z - 1; z += 2) {
            c.set(-3, FLOOR + 1, z, "minecraft:polished_blackstone_wall");
            c.set(3, FLOOR + 1, z, "minecraft:polished_blackstone_wall");
            c.set(-3, FLOOR + 2, z, Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
            c.set(3, FLOOR + 2, z, Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
        }

        // ---------------------------------------------------------- Spieltische
        table(c, ROULETTE_X, ROULETTE_Z, Material.GREEN_WOOL, Material.DARK_OAK_PLANKS);
        dealer(w, ROULETTE_X, ROULETTE_Z - 3, "roulette", "<red><b>Croupier</b>", Villager.Profession.CLERIC);
        for (int sx = ROULETTE_X - 2; sx <= ROULETTE_X + 2; sx += 2) c.set(sx, FLOOR + 1, ROULETTE_Z + 3, "minecraft:spruce_stairs[facing=south]");
        c.clickArea(ROULETTE_X + 0.5, FLOOR + 1, ROULETTE_Z + 0.5, 5f, 1.3f, "roulette");
        c.hologram(ROULETTE_X + 0.5, FLOOR + 4.3, ROULETTE_Z + 0.5, mm("<red><b>ROULETTE</b>\n<gray>Klick auf den Tisch"), 1.1f);

        table(c, BJ_X, BJ_Z, Material.GREEN_WOOL, Material.DARK_OAK_PLANKS);
        c.set(BJ_X + 2, FLOOR + 2, BJ_Z - 1, Material.DARK_OAK_TRAPDOOR); // Kartenschuh
        for (int sx = BJ_X - 2; sx <= BJ_X + 2; sx += 2) c.set(sx, FLOOR + 1, BJ_Z + 3, "minecraft:spruce_stairs[facing=south]");
        dealer(w, BJ_X, BJ_Z - 3, "blackjack", "<white><b>Dealer</b>", Villager.Profession.LIBRARIAN);
        c.clickArea(BJ_X + 0.5, FLOOR + 1, BJ_Z + 0.5, 5f, 1.3f, "blackjack");
        c.hologram(BJ_X + 0.5, FLOOR + 4.3, BJ_Z + 0.5, mm("<white><b>BLACKJACK</b>\n<gray>Klick auf den Tisch zum Hinsetzen"), 1.1f);

        table(c, BAC_X, BAC_Z, Material.GREEN_WOOL, Material.STRIPPED_DARK_OAK_WOOD);
        c.set(BAC_X + 2, FLOOR + 2, BAC_Z - 1, Material.DARK_OAK_TRAPDOOR); // Kartenschuh
        for (int sx = BAC_X - 2; sx <= BAC_X + 2; sx += 2) c.set(sx, FLOOR + 1, BAC_Z + 3, "minecraft:spruce_stairs[facing=south]");
        dealer(w, BAC_X, BAC_Z - 3, "baccarat", "<aqua><b>Croupier</b>", Villager.Profession.CARTOGRAPHER);
        c.clickArea(BAC_X + 0.5, FLOOR + 1, BAC_Z + 0.5, 5f, 1.3f, "baccarat");
        c.hologram(BAC_X + 0.5, FLOOR + 4.3, BAC_Z + 0.5, mm("<aqua><b>BACCARAT</b>\n<gray>Klick auf den Tisch zum Hinsetzen"), 1.1f);

        // Pokertisch (9x5, 6 Plätze)
        for (int x = POKER_X - 4; x <= POKER_X + 4; x++)
            for (int z = POKER_Z - 2; z <= POKER_Z + 2; z++) {
                boolean edge = Math.abs(x - POKER_X) == 4 || Math.abs(z - POKER_Z) == 2;
                c.set(x, FLOOR + 1, z, edge ? Material.DARK_OAK_PLANKS : Material.GREEN_WOOL);
            }
        for (int dx = -3; dx <= 3; dx += 3) {
            c.set(POKER_X + dx, FLOOR + 1, POKER_Z + 3, "minecraft:spruce_stairs[facing=south]");
            c.set(POKER_X + dx, FLOOR + 1, POKER_Z - 3, "minecraft:spruce_stairs[facing=north]");
            c.clickArea(POKER_X + dx + 0.5, FLOOR + 1, POKER_Z + 0.5, 3f, 1.3f, "poker");
        }
        dealer(w, POKER_X + 5, POKER_Z, "poker", "<dark_aqua><b>Poker-Dealer</b>", Villager.Profession.CARTOGRAPHER);
        c.hologram(POKER_X + 0.5, FLOOR + 4.6, POKER_Z + 0.5, mm("<dark_aqua><b>POKER</b>\n<gray>Texas Hold'em gegen Freunde • Klick zum Hinsetzen"), 1.1f);

        // ---------------------------------------------------------- Slot-Automaten
        for (int[] sl : SLOTS) {
            int x = sl[0], z = sl[1];
            c.set(x, FLOOR + 1, z, Material.RED_CONCRETE);
            c.set(x, FLOOR + 2, z, Material.BLACK_CONCRETE);   // Walzen-Fenster (Walzen = Displays davor)
            c.set(x, FLOOR + 3, z, Material.GOLD_BLOCK);
            c.set(x, FLOOR + 4, z, Material.PEARLESCENT_FROGLIGHT);
            c.set(x + 1, FLOOR + 2, z, "minecraft:lever[face=wall,facing=east]");
            c.set(x, FLOOR + 1, z + 1, "minecraft:spruce_stairs[facing=south]");
            c.clickArea(x + 0.5, FLOOR + 1, z + 0.5, 1.05f, 3f, "slots");
        }
        c.hologram(-5.5, FLOOR + 5.0, SLOT_Z + 1.0, mm("<light_purple><b>SLOTS</b>\n<gray>Klick = drehen • Shift-Klick = Einsatz"), 1.1f);
        c.hologram(6.5, FLOOR + 5.0, SLOT_Z + 1.0, mm("<light_purple><b>SLOTS</b>\n<gray>Klick = drehen • Shift-Klick = Einsatz"), 1.1f);

        // ---------------------------------------------------------- Glücksrad an der Nordwand (Rad = Display, TableManager)
        c.fill(WHEEL_X - 1, FLOOR + 1, -Z + 1, WHEEL_X + 1, FLOOR + 1, -Z + 1, Material.POLISHED_BLACKSTONE_BRICKS);
        c.fill(WHEEL_X - 1, FLOOR + 2, -Z + 1, WHEEL_X + 1, FLOOR + 2, -Z + 1, "minecraft:polished_blackstone_brick_slab[type=bottom]");
        c.set(WHEEL_X, FLOOR + 2, -Z + 1, Material.GOLD_BLOCK);
        c.clickArea(WHEEL_X + 0.5, FLOOR + 1, -Z + 2.0, 3f, 2.5f, "wheel");
        c.hologram(WHEEL_X + 0.5, FLOOR + 3.0, -Z + 2.2, mm("<gold><b>GLÜCKSRAD</b>\n<gray>Klick zum Setzen – bis 24x"), 0.9f);

        // ---------------------------------------------------------- Bar (Südwesten)
        int bz = 15;
        for (int x = -27; x <= -19; x++) {
            c.set(x, FLOOR + 1, bz, Material.POLISHED_DEEPSLATE);
            c.set(x, FLOOR + 2, bz, "minecraft:dark_oak_slab[type=bottom]");
            if (x % 2 != 0) c.set(x, FLOOR + 1, bz - 2, "minecraft:spruce_stairs[facing=north]");
            c.set(x, FLOOR + 1, Z - 1, Material.BARREL);
            c.set(x, FLOOR + 2, Z - 1, (x % 3 == 0) ? Material.BREWING_STAND : (x % 3 == 1) ? Material.DECORATED_POT : Material.POTTED_RED_TULIP);
            c.set(x, FLOOR + 3, Z - 1, Material.DARK_OAK_SLAB);
        }
        c.set(-28, FLOOR + 1, bz, Material.POLISHED_DEEPSLATE);
        dealer(w, -23, 17, "bar", "<gold><b>Barkeeper</b>", Villager.Profession.BUTCHER);
        c.hologram(-22.5, FLOOR + 4.4, bz + 0.5, mm("<gold><b>BAR</b>\n<gray>Ein Drink aufs Haus"), 1.1f);

        // ---------------------------------------------------------- Bank / Kasse (Südosten) mit Gitter
        for (int x = 19; x <= 27; x++) {
            c.set(x, FLOOR + 1, bz, Material.POLISHED_ANDESITE);
            c.set(x, FLOOR + 2, bz, (x % 2 == 0) ? "minecraft:iron_bars[east=true,west=true]" : "minecraft:polished_andesite_slab[type=bottom]");
            c.set(x, FLOOR + 3, bz, "minecraft:iron_bars[east=true,west=true]");
            c.set(x, FLOOR + 4, bz, Material.STRIPPED_DARK_OAK_WOOD);
            c.set(x, FLOOR + 1, Z - 1, Material.CHEST);
        }
        dealer(w, 23, 17, "bank", "<green><b>Bankier</b>", Villager.Profession.LIBRARIAN);
        c.clickArea(23.5, FLOOR + 1, bz + 0.5, 3f, 2.5f, "bank");
        c.hologram(23.5, FLOOR + 5.4, bz + 0.5, mm("<green><b>BANK</b>\n<gray>Kontostand & Tagesbonus"), 1.1f);

        // ---------------------------------------------------------- Lounge-Sofas an den Seitenwänden
        for (int side : new int[]{-1, 1}) {
            int wx = side * (X - 1);
            for (int z = -2; z <= 2; z++) {
                c.set(wx, FLOOR + 1, z, "minecraft:red_nether_brick_stairs[facing=" + (side < 0 ? "west" : "east") + "]");
            }
            c.set(wx, FLOOR + 1, -3, "minecraft:dark_oak_slab[type=top]");
            c.set(wx, FLOOR + 1, 3, "minecraft:dark_oak_slab[type=top]");
            c.set(wx - side * 2, FLOOR + 1, 0, "minecraft:dark_oak_fence");
            c.set(wx - side * 2, FLOOR + 2, 0, Material.DARK_OAK_PRESSURE_PLATE);
            c.set(wx, FLOOR + 1, -4, Material.POTTED_FLOWERING_AZALEA_BUSH);
            c.set(wx, FLOOR + 1, 4, Material.POTTED_FLOWERING_AZALEA_BUSH);
        }

        // Pflanzen in den Ecken
        for (int[] o : new int[][]{{-X + 1, -Z + 1}, {X - 1, -Z + 1}}) {
            c.set(o[0], FLOOR + 1, o[1], Material.MOSS_BLOCK);
            c.set(o[0], FLOOR + 2, o[1], Material.FLOWERING_AZALEA);
        }

        try {
            raceTrack(c, w);
        } catch (RuntimeException e) {
            org.bukkit.Bukkit.getLogger().severe("[GamblingCore] Rennbahn konnte nicht gebaut werden: " + e.getMessage());
        }
        w.setSpawnLocation(spawn(w));
    }

    /** Pferderennbahn östlich der Halle: Durchgang, Tribüne, 6 Bahnen, Start & Ziel. */
    private static void raceTrack(Canvas c, World w) {
        int x0 = 31, x1 = 106, zTrackN = -17, zTrackS = -29;
        // Durchgang in der Ostwand
        c.fill(X, FLOOR + 1, -15, X, FLOOR + 3, -14, Material.AIR);
        c.fill(X, FLOOR + 4, -16, X, FLOOR + 4, -13, Material.GOLD_BLOCK);
        c.hologram(X - 0.5, FLOOR + 5.2, -13.5, mm("<gold><b>♞ PFERDERENNBAHN</b>\n<gray>hier entlang →"), 1.0f);
        // Gang
        c.fill(x0, FLOOR, -16, 35, FLOOR, -13, Material.DARK_OAK_PLANKS);
        c.fill(x0, FLOOR + 1, -17, 35, FLOOR + 4, -17, Material.RED_NETHER_BRICKS);
        c.fill(x0, FLOOR + 1, -12, 35, FLOOR + 4, -12, Material.RED_NETHER_BRICKS);
        c.fill(x0, FLOOR + 5, -17, 35, FLOOR + 5, -12, Material.DARK_OAK_PLANKS);
        c.fill(x0, FLOOR + 1, -16, 35, FLOOR + 4, -13, Material.AIR);
        for (int x = x0; x <= 35; x += 2) c.set(x, FLOOR + 4, -14, "minecraft:lantern[hanging=true]");
        // Tribüne (3 Sitzreihen) entlang der Bahn
        for (int x = 36; x <= x1; x++) {
            c.set(x, FLOOR, -16, Material.DARK_OAK_PLANKS);
            c.set(x, FLOOR + 1, -16, "minecraft:dark_oak_fence[east=true,west=true]");
            for (int r = 0; r < 3; r++) {
                int z = -15 + r, y = FLOOR + r;
                c.fill(x, FLOOR - 1, z, x, y, z, Material.DARK_OAK_PLANKS);
                if (x % 2 == 0) c.set(x, y + 1, z, "minecraft:spruce_stairs[facing=north]");
            }
            c.fill(x, FLOOR + 1, -11, x, FLOOR + 6, -11, (x % 8 == 0) ? Material.STRIPPED_DARK_OAK_LOG : Material.RED_NETHER_BRICKS);
            c.set(x, FLOOR + 7, -11, Material.DARK_OAK_SLAB);
            c.fill(x, FLOOR + 7, -16, x, FLOOR + 7, -12, "minecraft:dark_oak_slab[type=bottom]");
            if (x % 8 == 4) c.set(x, FLOOR + 6, -14, "minecraft:lantern[hanging=true]");
        }
        // Bahn
        for (int x = 36; x <= x1; x++) {
            for (int z = zTrackS; z <= zTrackN; z++) {
                c.set(x, FLOOR, z, Material.COARSE_DIRT);
                c.set(x, FLOOR - 1, z, Material.DIRT);
                c.set(x, FLOOR + 1, z, Material.AIR);
                if ((z & 1) != 0 && z != zTrackN && z != zTrackS) c.set(x, FLOOR + 1, z, Material.WHITE_CARPET);
            }
            c.set(x, FLOOR, zTrackS - 1, Material.GRASS_BLOCK);
            c.set(x, FLOOR + 1, zTrackS - 1, "minecraft:birch_fence[east=true,west=true]");
            for (int z = zTrackS - 6; z < zTrackS - 1; z++) c.set(x, FLOOR, z, Material.GRASS_BLOCK);
            if (x % 10 == 0) {
                c.fill(x, FLOOR + 1, zTrackS - 3, x, FLOOR + 6, zTrackS - 3, "minecraft:dark_oak_fence");
                c.set(x, FLOOR + 7, zTrackS - 3, Material.PEARLESCENT_FROGLIGHT);
            }
        }
        // Startboxen und Ziel
        for (int z = zTrackS; z <= zTrackN; z++) {
            c.set(39, FLOOR + 1, z, "minecraft:iron_bars[east=true,west=true]");
            c.set(39, FLOOR + 2, z, "minecraft:iron_bars[east=true,west=true]");
            c.set(100, FLOOR, z, ((z & 1) == 0) ? Material.WHITE_CONCRETE : Material.BLACK_CONCRETE);
            c.set(101, FLOOR, z, ((z & 1) == 0) ? Material.BLACK_CONCRETE : Material.WHITE_CONCRETE);
        }
        c.fill(39, FLOOR + 3, zTrackS, 39, FLOOR + 3, zTrackN, Material.RED_CONCRETE);
        c.fill(100, FLOOR + 1, zTrackS - 1, 100, FLOOR + 6, zTrackS - 1, Material.WHITE_CONCRETE);
        c.fill(100, FLOOR + 6, zTrackS - 1, 100, FLOOR + 6, zTrackN, Material.RED_CONCRETE);
        c.hologram(100.5, FLOOR + 8, -23, mm("<white><b>ZIEL</b>"), 2.0f);
        c.hologram(39.5, FLOOR + 5, -23, mm("<red><b>START</b>"), 1.6f);
        // Buchmacher
        c.fill(34, FLOOR + 1, -14, 34, FLOOR + 1, -14, Material.POLISHED_ANDESITE);
        dealer(w, 33, -14, "race", "<gold><b>Buchmacher</b>", Villager.Profession.CARTOGRAPHER);
        c.clickArea(34.5, FLOOR + 1, -13.5, 1.5f, 2f, "race");
    }

    private static Material wall(int pos, int y) {
        int rel = y - FLOOR;
        if ((pos + 100) % 6 == 0) return rel == 5 ? Material.OCHRE_FROGLIGHT : Material.STRIPPED_DARK_OAK_LOG;
        if (rel <= 2) return Material.DARK_OAK_PLANKS;
        if (rel == 3) return Material.GOLD_BLOCK;
        if (rel == H - 1) return Material.DARK_OAK_PLANKS;
        return Material.RED_NETHER_BRICKS;
    }

    private static void hangingLamp(Canvas c, int x, int z) {
        c.fill(x, FLOOR + 6, z, x, FLOOR + H - 1, z, "minecraft:iron_chain[axis=y]");
        c.set(x, FLOOR + 5, z, "minecraft:lantern[hanging=true]");
    }

    private static void table(Canvas c, int cx, int cz, Material top, Material rim) {
        for (int x = cx - 3; x <= cx + 3; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                boolean edge = Math.abs(x - cx) == 3 || Math.abs(z - cz) == 2;
                c.set(x, FLOOR + 1, z, edge ? rim : top);
            }
        }
    }

    private static void rouletteWheel(Canvas c, int cx, int cz) {
        int i = 0;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                c.set(cx + dx, FLOOR + 1, cz + dz, (i++ % 2 == 0) ? Material.RED_CONCRETE : Material.BLACK_CONCRETE);
            }
        c.set(cx, FLOOR + 1, cz, Material.GOLD_BLOCK);
        c.set(cx, FLOOR + 2, cz, Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
    }

    private static void cardsOnTable(Canvas c, int cx, int cz) {
        for (int dx = -2; dx <= 2; dx += 2) c.set(cx + dx, FLOOR + 2, cz + 1, Material.WHITE_CARPET);
        c.set(cx, FLOOR + 2, cz - 1, Material.WHITE_CARPET);
    }

    private static void dealer(World w, int x, int z, String game, String name, Villager.Profession prof) {
        // Blickrichtung zum Tisch: Süden, beim Poker-Dealer (Ostende) nach Westen
        float yaw = game.equals("poker") ? 90f : 0f;
        Location loc = new Location(w, x + 0.5, FLOOR + 1, z + 0.5, yaw, 0f);
        w.spawn(loc, Villager.class, v -> {
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setPersistent(true);
            v.setRemoveWhenFarAway(false);
            v.setCollidable(false);
            v.setProfession(prof);
            v.setVillagerLevel(5);
            v.customName(mm(name));
            v.setCustomNameVisible(true);
            v.addScoreboardTag(Keys.BUILD_TAG);
            v.getPersistentDataContainer().set(Keys.GAME, PersistentDataType.STRING, game);
        });
    }

    private static void chandelier(Canvas c, int x, int z) {
        c.fill(x, FLOOR + H - 2, z, x, FLOOR + H - 1, z, "minecraft:iron_chain[axis=y]");
        c.fill(x - 1, FLOOR + H - 3, z - 1, x + 1, FLOOR + H - 3, z + 1, Material.GOLD_BLOCK);
        c.set(x, FLOOR + H - 4, z, Material.PEARLESCENT_FROGLIGHT);
        for (int[] o : new int[][]{{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) c.set(x + o[0], FLOOR + H - 4, z + o[1], "minecraft:lantern[hanging=true]");
        for (int[] o : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) {
            c.set(x + o[0], FLOOR + H - 3, z + o[1], "minecraft:end_rod[facing=down]");
        }
    }
}

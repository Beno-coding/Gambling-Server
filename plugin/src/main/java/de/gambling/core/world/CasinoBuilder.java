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
    public static final int VERSION = 4;
    public static final int ROULETTE_X = -18, ROULETTE_Z = -9;
    public static final int BJ_X = 18, BJ_Z = -9;
    public static final int BAC_X = -18, BAC_Z = 7;
    public static final int[] SLOT_XS = {-9, -6, -3, 0, 3, 6, 9};
    public static final int SLOT_Z = -18;
    static final int X = 30, Z = 20, H = 13;

    public static Location spawn(World w) {
        return new Location(w, 0.5, FLOOR + 1, 16.5, 180f, 0f);
    }

    public static List<Portal> portals(String world) {
        return List.of(new Portal(world, -2, FLOOR + 1, Z, 2, FLOOR + 5, Z, Portal.Destination.LOBBY));
    }

    public static void build(World w) {
        Canvas c = new Canvas(w);
        c.clearBuildEntities();

        // Hülle
        c.fill(-X, FLOOR, -Z, X, FLOOR + H, Z, Material.AIR);
        // Boden: rot mit goldenem Rautenmuster, Teppich-Gang in der Mitte
        for (int x = -X; x <= X; x++) {
            for (int z = -Z; z <= Z; z++) {
                Material m = ((Math.abs(x) + Math.abs(z)) % 6 == 0) ? Material.YELLOW_TERRACOTTA : Material.RED_TERRACOTTA;
                if (Math.abs(x) <= 1) m = Material.GOLD_BLOCK;
                c.set(x, FLOOR, z, m);
                c.set(x, FLOOR - 1, z, Material.STONE);
            }
        }
        for (int z = -Z + 3; z <= Z - 1; z++) c.set(0, FLOOR + 1, z, Material.RED_CARPET);

        // Wände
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
        // Decke mit Lichtraster
        for (int x = -X; x <= X; x++) {
            for (int z = -Z; z <= Z; z++) {
                boolean light = (x % 5 == 0) && (z % 5 == 0);
                c.set(x, FLOOR + H, z, light ? Material.SEA_LANTERN : Material.BLACK_CONCRETE);
            }
        }
        // Kronleuchter
        for (int[] o : new int[][]{{0, 0}, {-15, 0}, {15, 0}}) chandelier(c, o[0], o[1]);

        // Ausgang (Portal zur Lobby) in der Südwand
        for (int x = -3; x <= 3; x++)
            for (int y = FLOOR; y <= FLOOR + 6; y++)
                if (x == -3 || x == 3 || y == FLOOR + 6) c.set(x, y, Z, Material.GOLD_BLOCK);
        c.fill(-2, FLOOR + 1, Z, 2, FLOOR + 5, Z, "minecraft:nether_portal[axis=x]");
        c.fill(-2, FLOOR + 1, Z + 1, 2, FLOOR + 5, Z + 1, Material.BLACK_CONCRETE);
        c.hologram(0.5, FLOOR + 7.2, Z - 0.6, mm("<yellow>⬅ Zurück zur Lobby"), 1.0f);

        // --- Spieltische ---
        table(c, -18, -9, Material.GREEN_CONCRETE, Material.DARK_OAK_PLANKS);
        // Das echte Rad liegt als Display-Entity auf dem Tisch (TableManager)
        dealer(w, -18, -12, "roulette", "<red><b>Roulette</b>", Villager.Profession.CLERIC);
        c.clickArea(-17.5, FLOOR + 1, -8.5, 5f, 1.3f, "roulette");
        c.hologram(-17.5, FLOOR + 4.6, -8.5, mm("<red><b>ROULETTE</b>\n<gray>Rot, Schwarz, Zahlen – bis 36x"), 1.2f);

        table(c, 18, -9, Material.GREEN_CONCRETE, Material.SPRUCE_PLANKS);
        c.set(20, FLOOR + 2, -10, Material.DARK_OAK_TRAPDOOR); // Kartenschuh
        for (int sx = 16; sx <= 20; sx += 2) c.set(sx, FLOOR + 1, -6, "minecraft:spruce_stairs[facing=south]"); // Hocker
        dealer(w, 18, -12, "blackjack", "<dark_gray><b>Blackjack</b>", Villager.Profession.LIBRARIAN);
        c.clickArea(18.5, FLOOR + 1, -8.5, 5f, 1.3f, "blackjack");
        c.hologram(18.5, FLOOR + 4.6, -8.5, mm("<white><b>BLACKJACK</b>\n<gray>Klick auf den Tisch zum Hinsetzen"), 1.2f);

        table(c, -18, 7, Material.BLUE_CONCRETE, Material.GOLD_BLOCK);
        c.set(-16, FLOOR + 2, 6, Material.DARK_OAK_TRAPDOOR); // Kartenschuh
        for (int sx = -20; sx <= -16; sx += 2) c.set(sx, FLOOR + 1, 10, "minecraft:spruce_stairs[facing=south]"); // Hocker
        dealer(w, -18, 4, "baccarat", "<blue><b>Baccarat</b>", Villager.Profession.CARTOGRAPHER);
        c.clickArea(-17.5, FLOOR + 1, 7.5, 5f, 1.3f, "baccarat");
        c.hologram(-17.5, FLOOR + 4.6, 7.5, mm("<aqua><b>BACCARAT</b>\n<gray>Klick auf den Tisch zum Hinsetzen"), 1.2f);

        table(c, 18, 7, Material.PURPLE_CONCRETE, Material.DARK_OAK_PLANKS);
        c.set(18, FLOOR + 2, 7, Material.GOLD_BLOCK);
        dealer(w, 18, 4, "coinflip", "<gold><b>Münzwurf</b>", Villager.Profession.WEAPONSMITH);
        c.clickArea(18.5, FLOOR + 1, 7.5, 5f, 1.3f, "coinflip");
        c.hologram(18.5, FLOOR + 4.6, 7.5, mm("<gold><b>MÜNZWURF</b>\n<gray>Kopf oder Zahl – 50/50"), 1.2f);

        // Slot-Maschinen an der Nordwand
        for (int x : SLOT_XS) {
            int z = SLOT_Z;
            c.set(x, FLOOR + 1, z, Material.RED_CONCRETE);
            c.set(x, FLOOR + 2, z, Material.BLACK_CONCRETE);   // Walzen-Fenster (Walzen = Displays davor)
            c.set(x, FLOOR + 3, z, Material.GOLD_BLOCK);
            c.set(x, FLOOR + 4, z, Material.SEA_LANTERN);
            c.set(x + 1, FLOOR + 2, z, "minecraft:lever[face=wall,facing=east]");
            c.set(x, FLOOR + 1, z + 1, Material.RED_CARPET);
            c.clickArea(x + 0.5, FLOOR + 1, z + 0.5, 1.05f, 3f, "slots");
        }
        c.hologram(0.5, FLOOR + 6.2, -Z + 2.5, mm("<light_purple><b>SLOTS</b>\n<gray>Klick = drehen • Shift-Klick = Einsatz"), 1.3f);

        // Bank / Kasse neben dem Eingang
        c.fill(8, FLOOR + 1, 14, 12, FLOOR + 1, 14, Material.POLISHED_ANDESITE);
        c.fill(8, FLOOR + 2, 14, 12, FLOOR + 2, 14, "minecraft:polished_andesite_slab[type=bottom]");
        dealer(w, 10, 12, "bank", "<green><b>Bank</b>", Villager.Profession.LIBRARIAN);
        c.hologram(10.5, FLOOR + 4.4, 14.5, mm("<green><b>BANK</b>\n<gray>Kontostand & Tagesbonus"), 1.1f);
        // Bar links vom Eingang
        c.fill(-12, FLOOR + 1, 14, -8, FLOOR + 1, 14, Material.DARK_OAK_PLANKS);
        c.fill(-12, FLOOR + 2, 14, -8, FLOOR + 2, 14, "minecraft:dark_oak_slab[type=bottom]");
        for (int x = -12; x <= -8; x += 2) c.set(x, FLOOR + 1, 12, "minecraft:spruce_stairs[facing=south]");
        c.hologram(-9.5, FLOOR + 4.4, 14.5, mm("<gold><b>BAR</b>\n<gray>Gratis-Getränke (bald)"), 1.1f);

        // Pflanzen an den Säulen
        for (int x = -24; x <= 24; x += 12) {
            c.set(x, FLOOR + 1, -Z + 1, Material.POTTED_BAMBOO);
            c.set(x, FLOOR + 1, Z - 1, Material.POTTED_BAMBOO);
        }

        w.setSpawnLocation(spawn(w));
    }

    private static Material wall(int pos, int y) {
        if (pos % 6 == 0) return Material.QUARTZ_PILLAR;
        int rel = y - FLOOR;
        if (rel == 1) return Material.DARK_OAK_PLANKS;
        if (rel == 5) return Material.GOLD_BLOCK;
        if (rel == H - 1) return Material.CHISELED_QUARTZ_BLOCK;
        return Material.RED_NETHER_BRICKS;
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
        // Blickrichtung zum Tisch (Süden, wenn der Dealer nördlich steht und umgekehrt)
        float yaw = 0f; // Süden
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
        c.fill(x, FLOOR + H - 3, z, x, FLOOR + H - 1, z, "minecraft:iron_chain[axis=y]");
        c.fill(x - 1, FLOOR + H - 4, z - 1, x + 1, FLOOR + H - 4, z + 1, Material.GLOWSTONE);
        c.set(x, FLOOR + H - 5, z, Material.GLOWSTONE);
        for (int[] o : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) c.set(x + o[0], FLOOR + H - 4, z + o[1], "minecraft:lantern[hanging=true]");
    }
}

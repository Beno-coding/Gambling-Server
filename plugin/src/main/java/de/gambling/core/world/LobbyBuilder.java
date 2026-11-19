package de.gambling.core.world;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.List;

import static de.gambling.core.util.Msg.mm;

/**
 * Baut die Lobby: eine schwebende, runde Insel mit Brunnen, Kirschbäumen und Portalen.
 *  Norden  -> Casino
 *  Osten   -> Gambling-Attack
 *  Westen  -> (bald) Minigames
 *  Süden   -> Spawn
 */
public final class LobbyBuilder {

    public static final int FLOOR = 100;
    public static final int RADIUS = 23;
    /** Bei Änderungen erhöhen -> bestehende Lobbys werden beim Start neu gebaut. */
    public static final int VERSION = 4;

    public static Location spawn(World w) {
        return new Location(w, 0.5, FLOOR + 1, 14.5, 180f, 0f);
    }

    public static List<Portal> portals(String world) {
        return List.of(
                new Portal(world, -2, FLOOR + 1, -19, 2, FLOOR + 6, -19, Portal.Destination.CASINO),
                new Portal(world, 19, FLOOR + 1, -2, 19, FLOOR + 6, 2, Portal.Destination.ATTACK),
                new Portal(world, -19, FLOOR + 1, -2, -19, FLOOR + 6, 2, Portal.Destination.PARKOUR)
        );
    }

    public static void build(World w) {
        Canvas c = new Canvas(w);
        c.clearBuildEntities();

        // Luftraum frei machen
        c.fill(-RADIUS - 2, FLOOR + 1, -RADIUS - 2, RADIUS + 2, FLOOR + 14, RADIUS + 2, Material.AIR);

        // --- Insel-Unterseite ---
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > RADIUS + 0.5) continue;
                // Tiefe wird zur Mitte hin größer -> Kegelform mit etwas Rauschen
                int depth = (int) Math.round((1 - d / (RADIUS + 0.5)) * 18) + (Canvas.hash(x, z) % 3);
                for (int dy = 1; dy <= depth; dy++) {
                    int y = FLOOR - dy;
                    Material m;
                    if (dy <= 2) m = Material.DIRT;
                    else if (dy < depth - 2) m = (Canvas.hash(x + dy, z) % 7 == 0) ? Material.ANDESITE : Material.STONE;
                    else m = (Canvas.hash(x, z + dy) % 4 == 0) ? Material.COBBLED_DEEPSLATE : Material.DEEPSLATE;
                    c.set(x, y, z, m);
                }
            }
        }

        // --- Boden ---
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > RADIUS + 0.5) continue;
                Material m = Material.SMOOTH_QUARTZ;
                if (d > RADIUS - 1.5) m = Material.POLISHED_BLACKSTONE_BRICKS;
                else if (Math.abs(d - 8) < 0.5 || Math.abs(d - 15) < 0.5) m = Material.CHISELED_QUARTZ_BLOCK;
                else if ((x + z) % 2 == 0 && d > 15) m = Material.QUARTZ_BRICKS;
                // Wege
                if (Math.abs(x) <= 1 && z < -4) m = Material.GOLD_BLOCK;                 // zum Casino
                if (Math.abs(z) <= 1 && x > 4) m = Material.MOSS_BLOCK;                  // zur Attack-Welt
                if (Math.abs(z) <= 1 && x < -4) m = Material.POLISHED_ANDESITE;          // Minigames (bald)
                if (Math.abs(x) <= 1 && z > 4) m = Material.DEEPSLATE_TILES;             // Spawn
                if (d > RADIUS - 1.5) m = Material.POLISHED_BLACKSTONE_BRICKS;
                c.set(x, FLOOR, z, m);
            }
        }
        // Rand-Mäuerchen
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > RADIUS - 0.5 && d <= RADIUS + 0.5) c.set(x, FLOOR + 1, z, "minecraft:polished_blackstone_brick_slab[type=bottom]");
            }
        }

        // --- Innenring um den Brunnen: Schachbrett aus Quarz und Diorit ---
        for (int x = -7; x <= 7; x++)
            for (int z = -7; z <= 7; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 4.6 && d < 7.5 && Math.abs(x) > 1 && Math.abs(z) > 1)
                    c.set(x, FLOOR, z, ((x + z) & 1) == 0 ? Material.POLISHED_DIORITE : Material.SMOOTH_QUARTZ);
            }

        // --- Blumenbeete (Ring zwischen r=10.5 und 12.5, Wege frei) ---
        String[] flowers = {"minecraft:poppy", "minecraft:dandelion", "minecraft:azure_bluet", "minecraft:cornflower",
                "minecraft:allium", "minecraft:oxeye_daisy", "minecraft:pink_petals[flower_amount=4,facing=north]", "minecraft:lily_of_the_valley"};
        for (int x = -13; x <= 13; x++)
            for (int z = -13; z <= 13; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d < 10.5 || d > 12.5 || Math.abs(x) <= 2 || Math.abs(z) <= 2) continue;
                boolean rim = d > 12.0 || d < 11.0;
                c.set(x, FLOOR, z, rim ? Material.MOSS_BLOCK : Material.ROOTED_DIRT);
                if (rim) c.set(x, FLOOR + 1, z, Material.MOSS_CARPET);
                else c.set(x, FLOOR + 1, z, flowers[Canvas.hash(x, z) % flowers.length]);
            }

        // --- Bänke an den Wegen (Blick zum Brunnen) ---
        for (int[] b : new int[][]{{3, 9, 0}, {-3, 9, 0}, {3, -9, 1}, {-3, -9, 1}, {9, 3, 2}, {9, -3, 2}, {-9, 3, 3}, {-9, -3, 3}}) {
            String facing = switch (b[2]) {
                case 0 -> "south"; // Bank im Süden, Rücken nach Süden
                case 1 -> "north";
                case 2 -> "east";
                default -> "west";
            };
            c.set(b[0], FLOOR + 1, b[1], "minecraft:dark_oak_stairs[facing=" + facing + "]");
        }

        // --- Brunnen ---
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d <= 3.4) {
                    c.set(x, FLOOR - 1, z, Material.PRISMARINE_BRICKS);
                    c.set(x, FLOOR, z, Material.WATER);
                } else if (d <= 4.6) {
                    c.set(x, FLOOR, z, Material.QUARTZ_BRICKS);
                    c.set(x, FLOOR + 1, z, Material.QUARTZ_SLAB);
                }
            }
        }
        c.set(0, FLOOR - 1, 0, Material.SEA_LANTERN);
        c.fill(0, FLOOR, 0, 0, FLOOR + 3, 0, "minecraft:quartz_pillar[axis=y]");
        c.set(0, FLOOR + 4, 0, Material.GOLD_BLOCK);
        c.set(0, FLOOR + 5, 0, Material.SEA_LANTERN);
        for (int[] o : new int[][]{{2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) c.set(o[0], FLOOR - 1, o[1], Material.SEA_LANTERN);

        // --- Laternen auf den Diagonalen ---
        for (int[] o : new int[][]{{9, 9}, {-9, 9}, {9, -9}, {-9, -9}}) {
            c.fill(o[0], FLOOR + 1, o[1], o[0], FLOOR + 3, o[1], Material.POLISHED_BLACKSTONE_WALL);
            c.set(o[0], FLOOR + 4, o[1], "minecraft:lantern[hanging=false]");
        }

        // --- Kirschbäume ---
        for (int[] o : new int[][]{{14, 14}, {-14, 14}, {14, -14}, {-14, -14}}) cherryTree(c, o[0], FLOOR + 1, o[1]);

        // --- Portale ---
        // Casino (Norden): Goldrahmen, Portal in x-Achse
        frame(c, -3, 3, FLOOR, FLOOR + 7, -19, true, Material.GOLD_BLOCK);
        c.fill(-2, FLOOR + 1, -19, 2, FLOOR + 6, -19, "minecraft:nether_portal[axis=x]");
        // Gambling-Attack (Osten): Moosrahmen, Portal in z-Achse
        frame(c, -3, 3, FLOOR, FLOOR + 7, 19, false, Material.MOSSY_STONE_BRICKS);
        c.fill(19, FLOOR + 1, -2, 19, FLOOR + 6, 2, "minecraft:nether_portal[axis=z]");
        for (int z = -3; z <= 3; z += 6) c.set(19, FLOOR + 8, z, "minecraft:azalea_leaves[persistent=true]");
        // Minigames (Westen): noch geschlossen
        frame(c, -3, 3, FLOOR, FLOOR + 7, -19, false, Material.POLISHED_DEEPSLATE);
        c.fill(-19, FLOOR + 1, -2, -19, FLOOR + 6, 2, "minecraft:nether_portal[axis=z]");

        // --- Hologramme ---
        c.hologram(0.5, FLOOR + 7.2, 0.5, mm("<gradient:gold:yellow><b>GAMBLING SERVER</b></gradient>\n<gray>Willkommen! Wähle ein Portal.\n<dark_gray>Kompass = Navigator"), 1.6f);
        c.hologram(0.5, FLOOR + 8.6, -18.5, mm("<gold><b>CASINO</b>\n<yellow>Roulette • Blackjack • Baccarat • Slots"), 1.4f);
        c.hologram(19.5, FLOOR + 8.6, 0.5, mm("<green><b>GAMBLING-ATTACK</b>\n<gray>Survival mit Freunden"), 1.4f);
        c.hologram(-18.5, FLOOR + 8.6, 0.5, mm("<aqua><b>PARKOUR</b>\n<gray>Springen, Bestzeit, Coins"), 1.4f);
        c.hologram(0.5, FLOOR + 3.2, 17.5, mm("<yellow>/money <dark_gray>• <yellow>/daily <dark_gray>• <yellow>/pay <dark_gray>• <yellow>/baltop"), 0.9f);

        w.setSpawnLocation(spawn(w));
    }

    /** Portalrahmen: alongX=true -> Rahmen liegt in der x-Ebene bei fester z-Koordinate (pos). */
    private static void frame(Canvas c, int from, int to, int yBottom, int yTop, int pos, boolean alongX, Material m) {
        for (int i = from; i <= to; i++) {
            for (int y = yBottom; y <= yTop; y++) {
                boolean edge = i == from || i == to || y == yBottom || y == yTop;
                if (!edge) continue;
                if (alongX) c.set(i, y, pos, m);
                else c.set(pos, y, i, m);
            }
        }
    }

    private static void cherryTree(Canvas c, int x, int y, int z) {
        c.fill(x, y, z, x, y + 4, z, "minecraft:cherry_log[axis=y]");
        for (int dx = -2; dx <= 2; dx++)
            for (int dy = 3; dy <= 6; dy++)
                for (int dz = -2; dz <= 2; dz++) {
                    double d = Math.sqrt(dx * dx + (dy - 4.5) * (dy - 4.5) * 1.6 + dz * dz);
                    if (d <= 2.6 && c.get(x + dx, y + dy, z + dz) == Material.AIR)
                        c.set(x + dx, y + dy, z + dz, "minecraft:cherry_leaves[persistent=true]");
                }
        c.set(x, y - 1, z, Material.MOSS_BLOCK);
    }
}

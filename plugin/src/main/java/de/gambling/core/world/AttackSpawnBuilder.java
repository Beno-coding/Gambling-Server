package de.gambling.core.world;

import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;

import static de.gambling.core.util.Msg.mm;

/** Baut den Spawn-Platz der Gambling-Attack-Welt (mit Portal zurück in die Lobby). */
public final class AttackSpawnBuilder {

    static final int R = 8;

    /** Baut an (cx, cz) und liefert die Spawn-Location. */
    public static Location build(World w, int cx, int cz) {
        Canvas c = new Canvas(w);
        // Alte Hologramme nur in der Nähe entfernen
        w.getNearbyEntities(new Location(w, cx, 100, cz), 20, 200, 20).forEach(e -> {
            if (e.getScoreboardTags().contains(de.gambling.core.util.Keys.BUILD_TAG)) e.remove();
        });

        int ground = w.getHighestBlockYAt(cx, cz, HeightMap.OCEAN_FLOOR);
        int y = Math.max(ground, w.getSeaLevel()) + 1;

        for (int x = -R; x <= R; x++) {
            for (int z = -R; z <= R; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > R + 0.5) continue;
                int bx = cx + x, bz = cz + z;
                // Fundament bis auf festen Boden
                for (int fy = y - 1; fy > y - 40; fy--) {
                    Material m = c.get(bx, fy, bz);
                    if (m.isSolid() && m != Material.ICE) break;
                    c.set(bx, fy, bz, Material.STONE_BRICKS);
                }
                Material top = (Canvas.hash(bx, bz) % 5 == 0) ? Material.MOSSY_STONE_BRICKS : Material.STONE_BRICKS;
                if (d > R - 1) top = Material.POLISHED_ANDESITE;
                if (Math.abs(x) <= 1 || Math.abs(z) <= 1) top = Material.MOSS_BLOCK;
                c.set(bx, y, bz, top);
                for (int ay = y + 1; ay <= y + 8; ay++) c.set(bx, ay, bz, Material.AIR);
            }
        }
        // Laternen
        for (int[] o : new int[][]{{5, 5}, {-5, 5}, {5, -5}, {-5, -5}}) {
            c.fill(cx + o[0], y + 1, cz + o[1], cx + o[0], y + 2, cz + o[1], Material.MOSSY_COBBLESTONE_WALL);
            c.set(cx + o[0], y + 3, cz + o[1], "minecraft:lantern[hanging=false]");
        }
        // Lobby-Portal am Nordrand
        int pz = cz - R + 1;
        for (int x = -2; x <= 2; x++)
            for (int py = y; py <= y + 5; py++)
                if (x == -2 || x == 2 || py == y || py == y + 5) c.set(cx + x, py, pz, Material.GOLD_BLOCK);
        c.fill(cx - 1, y + 1, pz, cx + 1, y + 4, pz, "minecraft:nether_portal[axis=x]");

        c.hologram(cx + 0.5, y + 6.6, pz + 0.5, mm("<gold><b>LOBBY</b>\n<gray>Zurück zum Casino & Hub"), 1.2f);
        c.hologram(cx + 0.5, y + 3.2, cz + 0.5, mm("<green><b>GAMBLING-ATTACK</b>\n<gray>Baue, farme, verkaufe mit <yellow>/sell</yellow>\n<gray>und verzocke alles im Casino!"), 1.2f);

        Location spawn = new Location(w, cx + 0.5, y + 1, cz + 2.5, 180f, 0f);
        w.setSpawnLocation(spawn);
        return spawn;
    }

    public static Portal portal(World w, Location spawn) {
        int cx = spawn.getBlockX(), cz = spawn.getBlockZ() - 2;
        int y = spawn.getBlockY() - 1;
        int pz = cz - R + 1;
        return new Portal(w.getName(), cx - 1, y + 1, pz, cx + 1, y + 4, pz, Portal.Destination.LOBBY);
    }
}

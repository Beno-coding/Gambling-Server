package de.gambling.core.world;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator;

import java.util.Random;

/** Leere Welt – alles wird vom Plugin gebaut. */
public final class VoidGenerator extends ChunkGenerator {

    private final int spawnY;

    public VoidGenerator(int spawnY) {
        this.spawnY = spawnY;
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, 0.5, spawnY, 0.5);
    }
}

package de.gambling.core.world;

import org.bukkit.Location;

/** Ein begehbarer Bereich, der den Spieler an ein Ziel teleportiert. */
public record Portal(String world, int x1, int y1, int z1, int x2, int y2, int z2, Destination target) {

    public enum Destination { LOBBY, CASINO, ATTACK, PARKOUR }

    public boolean contains(Location l) {
        if (!l.getWorld().getName().equals(world)) return false;
        int x = l.getBlockX(), y = l.getBlockY(), z = l.getBlockZ();
        return x >= Math.min(x1, x2) && x <= Math.max(x1, x2)
                && y >= Math.min(y1, y2) && y <= Math.max(y1, y2)
                && z >= Math.min(z1, z2) && z <= Math.max(z1, z2);
    }
}

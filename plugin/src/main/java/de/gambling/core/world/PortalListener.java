package de.gambling.core.world;

import de.gambling.core.GamblingCore;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Begehbare Portale zwischen den Bereichen. */
public final class PortalListener implements Listener {

    private final GamblingCore plugin;
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public PortalListener(GamblingCore plugin) {
        this.plugin = plugin;
    }

    private Portal at(Location l) {
        for (Portal p : plugin.worlds().portals()) if (p.contains(l)) return p;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location to = e.getTo();
        Location from = e.getFrom();
        if (to.getBlockX() == from.getBlockX() && to.getBlockY() == from.getBlockY() && to.getBlockZ() == from.getBlockZ()) return;
        Portal portal = at(to);
        if (portal == null) return;
        Player p = e.getPlayer();
        long now = System.currentTimeMillis();
        Long last = cooldown.get(p.getUniqueId());
        if (last != null && now - last < 2500) return;
        cooldown.put(p.getUniqueId(), now);

        boolean ok = switch (portal.target()) {
            case LOBBY -> plugin.travel().toLobby(p);
            case CASINO -> plugin.travel().toCasino(p);
            case ATTACK -> plugin.travel().toAttack(p);
            case PARKOUR -> plugin.travel().toParkour(p);
        };
        if (!ok) {
            // zurückschubsen, damit man nicht im Portal hängt
            p.setVelocity(from.toVector().subtract(to.toVector()).normalize().multiply(0.6).setY(0.3));
        }
    }

    /** Vanilla-Netherportal-Logik in unseren Portalen abschalten. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPortal(PlayerPortalEvent e) {
        if (near(e.getFrom())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityPortal(EntityPortalEvent e) {
        if (near(e.getFrom())) e.setCancelled(true);
    }

    private boolean near(Location l) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (at(l.clone().add(dx, 0, dz)) != null) return true;
        return false;
    }
}

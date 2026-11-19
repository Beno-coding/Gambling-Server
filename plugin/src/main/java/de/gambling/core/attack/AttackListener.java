package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;

/** Gambling-Attack: Spawnschutz und Kampf-Erkennung. */
public final class AttackListener implements Listener {

    private final GamblingCore plugin;

    public AttackListener(GamblingCore plugin) {
        this.plugin = plugin;
    }

    private boolean inSpawn(Location l) {
        if (!l.getWorld().equals(plugin.worlds().attack())) return false;
        Location s = plugin.worlds().attackSpawn();
        double r = plugin.getConfig().getDouble("attack.spawn-protection-radius", 24);
        double dx = l.getX() - s.getX(), dz = l.getZ() - s.getZ();
        return dx * dx + dz * dz <= r * r;
    }

    private boolean deny(Player p, Location l) {
        if (inSpawn(l) && plugin.market() != null && plugin.market().canBuild(p, l)) return false;
        return inSpawn(l) && !p.hasPermission("gambling.build");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketFillEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf((Block b) -> inSpawn(b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent e) {
        e.blockList().removeIf((Block b) -> inSpawn(b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent e) {
        if (!plugin.worlds().isAttack(e.getEntity().getWorld())) return;
        if (e.getEntity() instanceof Player victim) {
            plugin.travel().markCombat(victim);
            // Spawn: kein PvP
            Player attacker = e.getDamager() instanceof Player a ? a
                    : (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s) ? s : null;
            if (attacker != null && inSpawn(victim.getLocation())) {
                e.setCancelled(true);
                return;
            }
            if (attacker != null) plugin.travel().markCombat(attacker);
        }
    }
}

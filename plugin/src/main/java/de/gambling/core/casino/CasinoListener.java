package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Keys;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Klick auf Dealer oder Spielautomat öffnet das passende Spiel. */
public final class CasinoListener implements Listener {

    private final GamblingCore plugin;
    private final Map<UUID, Long> debounce = new HashMap<>();

    public CasinoListener(GamblingCore plugin) {
        this.plugin = plugin;
    }

    private String game(Entity e) {
        return e.getPersistentDataContainer().get(Keys.GAME, PersistentDataType.STRING);
    }

    private void open(Player p, String game) {
        long now = System.currentTimeMillis();
        Long last = debounce.get(p.getUniqueId());
        if (last != null && now - last < 300) return;
        debounce.put(p.getUniqueId(), now);
        if (game.equals("blackjack") && plugin.tables().blackjack() != null) {
            plugin.tables().blackjack().join(p);
            return;
        }
        if (plugin.tables().seated(p)) return;
        GamesMenu.open(plugin, p, game);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent e) {
        String g = game(e.getRightClicked());
        if (g == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        open(e.getPlayer(), g);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractAt(PlayerInteractAtEntityEvent e) {
        if (game(e.getRightClicked()) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        String g = game(e.getAttacked());
        if (g == null) return;
        e.setCancelled(true);
        open(e.getPlayer(), g);
    }
}

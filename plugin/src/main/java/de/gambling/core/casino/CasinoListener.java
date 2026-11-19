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
    private final Map<UUID, Long> drinks = new HashMap<>();

    public CasinoListener(GamblingCore plugin) {
        this.plugin = plugin;
    }

    private String game(Entity e) {
        return e.getPersistentDataContainer().get(Keys.GAME, PersistentDataType.STRING);
    }

    private void open(Player p, String game, Entity clicked) {
        if (game.equals("slots") && plugin.tables().slots() != null && !p.isSneaking()) {
            var m = plugin.tables().slots().at(clicked.getLocation());
            if (m != null) {
                long now = System.currentTimeMillis();
                Long last = debounce.get(p.getUniqueId());
                if (last != null && now - last < 300) return;
                debounce.put(p.getUniqueId(), now);
                m.spin(p);
                return;
            }
        }
        if (game.equals("bar")) {
            long now = System.currentTimeMillis();
            Long last = drinks.get(p.getUniqueId());
            if (last != null && now - last < 60_000) {
                de.gambling.core.util.Msg.send(p, "<gold>Barkeeper:</gold> Langsam, langsam! Komm gleich wieder.");
                return;
            }
            drinks.put(p.getUniqueId(), now);
            String[] names = {"Golden Ace", "Lucky Seven", "Jackpot Spritz", "Royal Flush", "High Roller"};
            String drink = names[de.gambling.core.casino.CasinoGui.RNG.nextInt(names.length)];
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 20 * 60, 0, false, false, true));
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.LUCK, 20 * 60, 0, false, false, true));
            p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_GENERIC_DRINK, 1f, 1f);
            de.gambling.core.util.Msg.send(p, "<gold>Barkeeper:</gold> Ein <yellow>" + drink + "</yellow> aufs Haus – viel Glück am Tisch! <dark_gray>(Speed 1 Min.)");
            return;
        }
        if (game.equals("slots") && p.isSneaking()) {
            new de.gambling.core.casino.table.BetGui(plugin, p, "slots", "<b>Slots – Einsatz</b>", () -> {}).open(p);
            return;
        }
        open(p, game);
    }

    private void open(Player p, String game) {
        long now = System.currentTimeMillis();
        Long last = debounce.get(p.getUniqueId());
        if (last != null && now - last < 300) return;
        debounce.put(p.getUniqueId(), now);
        if (game.equals("spleef")) {
            plugin.spleef().join(p);
            return;
        }
        if (game.equals("poker") && plugin.tables().poker() != null) {
            plugin.tables().poker().join(p);
            return;
        }
        var table = plugin.tables().table(game);
        if (table != null) {
            table.join(p);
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
        open(e.getPlayer(), g, e.getRightClicked());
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
        open(e.getPlayer(), g, e.getAttacked());
    }

    /** Hebel am Slot-Automaten. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onLever(org.bukkit.event.player.PlayerInteractEvent e) {
        var b = e.getClickedBlock();
        if (b == null || b.getType() != org.bukkit.Material.LEVER || !b.getWorld().equals(plugin.worlds().casino())) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        var m = plugin.tables().slots() == null ? null : plugin.tables().slots().at(b.getLocation().add(-0.5, 0, 0.5));
        if (m == null) return;
        e.setCancelled(true);
        if (e.getPlayer().isSneaking()) open(e.getPlayer(), "slots", e.getPlayer());
        else m.spin(e.getPlayer());
    }
}

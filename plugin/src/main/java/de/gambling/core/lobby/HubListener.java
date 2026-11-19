package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.GamesMenu;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import de.gambling.core.world.WorldManager;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Lobby & Casino: Join immer in die Lobby, Schutz (kein Schaden, kein Bauen), Hotbar-Items,
 * und die Trennung des Inventars zwischen Hub und Gambling-Attack.
 */
public final class HubListener implements Listener {

    private static final Set<UUID> BUILD_MODE = new HashSet<>();

    private final GamblingCore plugin;
    private final WorldManager worlds;

    public HubListener(GamblingCore plugin) {
        this.plugin = plugin;
        this.worlds = plugin.worlds();
        // Kontostand-Item und Actionbar aktuell halten
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : plugin.getServer().getOnlinePlayers()) {
                if (worlds.isHub(p.getWorld()) && !isBuilder(p)) HubKit.updateWallet(p);
            }
        }, 40L, 40L);
    }

    public static boolean toggleBuild(Player p) {
        if (!BUILD_MODE.remove(p.getUniqueId())) {
            BUILD_MODE.add(p.getUniqueId());
            return true;
        }
        return false;
    }

    public static boolean isBuilder(Player p) {
        return BUILD_MODE.contains(p.getUniqueId());
    }

    private boolean protectedHere(Player p) {
        return worlds.isHub(p.getWorld()) && !isBuilder(p);
    }

    /** Spieler betritt Lobby/Casino: Hub-Zustand herstellen. */
    public void applyHub(Player p) {
        if (isBuilder(p)) {
            p.setGameMode(GameMode.CREATIVE);
            return;
        }
        de.gambling.core.attack.PlayerReset.clear(p);
        p.setGameMode(GameMode.ADVENTURE);
        HubKit.give(p);
    }

    // ------------------------------------------------------------------ Join / Quit

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        boolean first = !plugin.economy().hasAccount(p.getUniqueId());
        plugin.economy().ensure(p.getUniqueId(), p.getName());
        e.joinMessage(Msg.mm("<dark_gray>[<green>+</green>] <gray>" + p.getName()));

        if (worlds.isAttack(p.getWorld())) {
            // Teleport-Event speichert den Survival-Zustand
            p.teleport(worlds.lobbySpawn(), PlayerTeleportEvent.TeleportCause.PLUGIN);
        } else {
            p.teleport(worlds.lobbySpawn(), PlayerTeleportEvent.TeleportCause.PLUGIN);
            applyHub(p);
        }
        if (first) {
            Msg.send(p, "<gold>Willkommen!</gold> Du startest mit " + Msg.money(plugin.economy().balance(p.getUniqueId())) + ".");
            Msg.send(p, "Nutze den <gold>Kompass</gold> oder die Portale, um ins <gold>Casino</gold> oder in die <green>Gambling-Attack</green> Welt zu kommen.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        e.quitMessage(Msg.mm("<dark_gray>[<red>-</red>] <gray>" + e.getPlayer().getName()));
        BUILD_MODE.remove(e.getPlayer().getUniqueId());
    }

    // ------------------------------------------------------------------ Weltwechsel

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        World from = e.getFrom().getWorld(), to = e.getTo().getWorld();
        if (from == null || to == null || from.equals(to)) return;
        Player p = e.getPlayer();
        boolean fromAttack = worlds.isAttack(from), toAttack = worlds.isAttack(to);
        boolean fromHub = worlds.isHub(from), toHub = worlds.isHub(to);

        if (fromAttack && toHub) {
            plugin.attackStates().save(p, e.getFrom());
            applyHub(p);
        } else if (fromHub && toAttack) {
            BUILD_MODE.remove(p.getUniqueId());
            plugin.attackStates().restore(p);
        } else if (toHub) {
            applyHub(p);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        if (worlds.isHub(e.getPlayer().getWorld())) {
            e.setRespawnLocation(worlds.lobbySpawn());
            plugin.getServer().getScheduler().runTask(plugin, () -> applyHub(e.getPlayer()));
        }
    }

    // ------------------------------------------------------------------ Hotbar-Items

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!worlds.isHub(p.getWorld())) return;
        if (e.getHand() != EquipmentSlot.HAND) {
            if (protectedHere(p)) e.setCancelled(true);
            return;
        }
        String tag = Items.tag(e.getItem());
        if (tag != null && (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK)) {
            e.setCancelled(true);
            switch (tag) {
                case HubKit.NAVIGATOR -> new NavigatorGui(plugin, p).open(p);
                case HubKit.GAMES -> GamesMenu.openChecked(plugin, p);
                case HubKit.WALLET -> p.performCommand("money");
                default -> {
                    if (!plugin.parkour().handleItem(p, tag)) plugin.tables().handleItem(p, tag);
                }
            }
            return;
        }
        if (protectedHere(p)) {
            // Türen, Kisten, Trampeln usw. verhindern
            if (e.getAction() == Action.PHYSICAL || e.getAction() == Action.RIGHT_CLICK_BLOCK) e.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ Schutz

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (plugin.spleef() != null && plugin.spleef().allowBreak(e.getPlayer(), e.getBlock())) {
            e.setDropItems(false);
            return;
        }
        if (protectedHere(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (protectedHere(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (worlds.isHub(e.getEntity().getWorld())) {
            if (e.getEntity() instanceof Player || e.getEntity().getScoreboardTags().contains(de.gambling.core.util.Keys.BUILD_TAG)) {
                e.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        if (worlds.isHub(e.getEntity().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (protectedHere(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && protectedHere(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (protectedHere(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInvClick(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p && protectedHere(p)) {
            if (e.getClickedInventory() == p.getInventory() || e.isShiftClick() || e.getHotbarButton() >= 0) e.setCancelled(true);
        }
    }

    @EventHandler
    public void onFall(PlayerMoveEvent e) {
        if (e.getTo().getY() < 20 && worlds.isHub(e.getTo().getWorld())) {
            e.getPlayer().teleport(e.getTo().getWorld().equals(worlds.casino()) ? worlds.casinoSpawn() : worlds.lobbySpawn());
        }
    }

    @EventHandler
    public void onWeather(WeatherChangeEvent e) {
        if (worlds.isHub(e.getWorld()) && e.toWeatherState()) e.setCancelled(true);
    }

    @EventHandler
    public void onSpawn(CreatureSpawnEvent e) {
        if (worlds.isHub(e.getLocation().getWorld()) && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM
                && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.SPAWNER_EGG) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPortal(PlayerPortalEvent e) {
        if (worlds.isHub(e.getFrom().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onEntityPortal(EntityPortalEvent e) {
        if (worlds.isHub(e.getFrom().getWorld())) e.setCancelled(true);
    }
}

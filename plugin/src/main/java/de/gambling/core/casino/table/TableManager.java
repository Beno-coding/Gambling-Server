package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.world.CasinoBuilder;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Verwaltet die physischen Spieltische im Casino. */
public final class TableManager implements Listener {

    private final GamblingCore plugin;
    private BlackjackTable blackjack;
    private BaccaratTable baccarat;
    private PokerTable poker;
    private RouletteWheel3D wheel;
    private SlotMachines slots;
    private de.gambling.core.casino.SharedRoulette roulette;
    private FortuneWheel3D fortune;
    private de.gambling.core.casino.RaceTrack race;

    public TableManager(GamblingCore plugin) {
        this.plugin = plugin;
    }

    public void start() {
        World casino = plugin.worlds().casino();
        // Reste vom letzten Lauf entfernen
        for (Entity e : casino.getEntities()) if (e.getScoreboardTags().contains(Fx.TAG)) e.remove();
        blackjack = new BlackjackTable(plugin, casino, CasinoBuilder.BJ_X, CasinoBuilder.FLOOR + 1, CasinoBuilder.BJ_Z);
        poker = new PokerTable(plugin, casino, CasinoBuilder.POKER_X, CasinoBuilder.FLOOR + 1, CasinoBuilder.POKER_Z);
        baccarat = new BaccaratTable(plugin, casino, CasinoBuilder.BAC_X, CasinoBuilder.FLOOR + 1, CasinoBuilder.BAC_Z);
        wheel = new RouletteWheel3D(plugin, new Location(casino, CasinoBuilder.ROULETTE_X + 0.5, CasinoBuilder.FLOOR + 2.02, CasinoBuilder.ROULETTE_Z + 0.5));
        // Tisch-Displays sind nicht persistent -> Casino-Halle dauerhaft geladen halten,
        // sonst würden Rad, Walzen & Karten beim Entladen des Chunks verschwinden.
        for (int x = -32 >> 4; x <= 110 >> 4; x++)
            for (int z = -22 >> 4; z <= 22 >> 4; z++) casino.getChunkAt(x, z).setForceLoaded(true);
        wheel.spawn();
        roulette = new de.gambling.core.casino.SharedRoulette(plugin, wheel,
                new Location(casino, CasinoBuilder.ROULETTE_X + 0.5, CasinoBuilder.FLOOR + 2, CasinoBuilder.ROULETTE_Z + 0.5));
        slots = new SlotMachines(plugin);
        slots.start(casino);
        fortune = new FortuneWheel3D(plugin, new Location(casino, CasinoBuilder.WHEEL_X + 0.5, CasinoBuilder.FLOOR + 6.2, -CasinoBuilder.Z_HALF + 1.08));
        fortune.spawn();
        race = new de.gambling.core.casino.RaceTrack(plugin, casino, CasinoBuilder.FLOOR);
        race.start();
        plugin.jackpot().showAt(new Location(casino, 0.5, CasinoBuilder.FLOOR + 5.2, 7.5));
    }

    public void stop() {
        if (blackjack != null) blackjack.cleanup();
        if (baccarat != null) baccarat.cleanup();
        if (poker != null) poker.cleanup();
        if (roulette != null) roulette.stop();
        if (wheel != null) wheel.remove();
        if (slots != null) slots.stop();
        if (fortune != null) fortune.remove();
        if (race != null) race.stop();
    }

    public BlackjackTable blackjack() { return blackjack; }
    public BaccaratTable baccarat() { return baccarat; }
    public PokerTable poker() { return poker; }

    /** Tisch für ein Spiel (oder null, wenn es keinen physischen Tisch gibt). */
    public CardTable table(String game) {
        return switch (game) {
            case "blackjack" -> blackjack;
            case "baccarat" -> baccarat;
            default -> null;
        };
    }

    private CardTable tableOf(Player p) {
        if (blackjack != null && blackjack.isAt(p)) return blackjack;
        if (baccarat != null && baccarat.isAt(p)) return baccarat;
        return null;
    }
    public RouletteWheel3D wheel() { return wheel; }
    public SlotMachines slots() { return slots; }
    public de.gambling.core.casino.SharedRoulette roulette() { return roulette; }
    public FortuneWheel3D fortune() { return fortune; }
    public de.gambling.core.casino.RaceTrack race() { return race; }

    /** Hotbar-Item eines Tisches benutzt. */
    public boolean handleItem(Player p, String tag) {
        if (tag.equals(de.gambling.core.casino.CrashGame.IT_CASHOUT)) {
            plugin.crash().useItem(p);
            return true;
        }
        if (poker != null && poker.isAt(p)) return poker.handle(p, tag);
        CardTable t = tableOf(p);
        return t != null && t.handle(p, tag);
    }

    public boolean seated(Player p) {
        return tableOf(p) != null || (poker != null && poker.isAt(p));
    }

    @EventHandler
    public void onDismount(EntityDismountEvent e) {
        if (e.getEntity() instanceof Player p && seated(p)) {
            CardTable t = tableOf(p);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (t != null) t.leave(p, true);
                else if (poker.isAt(p)) poker.leave(p, true);
            });
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTeleport(PlayerTeleportEvent e) {
        if (!seated(e.getPlayer())) return;
        if (!e.getTo().getWorld().equals(e.getFrom().getWorld()) || e.getTo().distanceSquared(e.getFrom()) > 16) {
            leaveAny(e.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (seated(e.getPlayer())) leaveAny(e.getPlayer());
    }

    private void leaveAny(Player p) {
        CardTable t = tableOf(p);
        if (t != null) t.leave(p, false);
        else if (poker != null && poker.isAt(p)) poker.leave(p, false);
    }
}

package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.Roulette;
import de.gambling.core.casino.table.Fx;
import de.gambling.core.casino.table.RouletteWheel3D;
import de.gambling.core.util.Msg;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.inventory.InventoryType;

import java.util.*;

/**
 * Gemeinsames Roulette am echten Rad: Alle am Tisch setzen in einem Wettfenster (15 s ab der ersten Wette,
 * mehrere Wetten pro Person erlaubt), dann dreht sich das Rad EINMAL für alle.
 */
public final class SharedRoulette {

    private static final int BET_SECONDS = 15;

    private record Entry(UUID player, Roulette.Bet bet, long stake) {}

    private final GamblingCore plugin;
    private final RouletteWheel3D wheel;
    private final Location center;
    private final List<Entry> bets = new ArrayList<>();
    private boolean betting, spinning;
    private int timer;
    private TextDisplay label;

    public SharedRoulette(GamblingCore plugin, RouletteWheel3D wheel, Location center) {
        this.plugin = plugin;
        this.wheel = wheel;
        this.center = center;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        updateLabel();
    }

    public boolean spinning() { return spinning; }

    /** Einsatz ist bereits abgebucht. false = gerade keine Wetten möglich (Geld wird dann zurückgebucht). */
    public boolean place(Player p, Roulette.Bet bet, long stake) {
        if (spinning) {
            plugin.economy().deposit(p.getUniqueId(), stake);
            Msg.send(p, "<red>Rien ne va plus – das Rad dreht sich. Nächste Runde!");
            return false;
        }
        bets.add(new Entry(p.getUniqueId(), bet, stake));
        if (!betting) {
            betting = true;
            timer = BET_SECONDS;
        }
        nearbyMsg("<yellow>" + p.getName() + "</yellow> setzt " + Msg.money(stake) + " auf <white>" + bet.label() + "</white>. <gray>(Rad dreht in " + timer + "s)");
        updateLabel();
        return true;
    }

    public long totalOf(UUID id) {
        long s = 0;
        for (Entry e : bets) if (e.player().equals(id)) s += e.stake();
        return s;
    }

    public int secondsLeft() { return betting ? timer : -1; }

    private void tick() {
        if (!betting || spinning) return;
        timer--;
        updateLabel();
        if (timer == 5) for (Player p : bettors()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.8f, 1.2f);
        if (timer <= 0) spin();
    }

    private Set<Player> bettors() {
        Set<Player> out = new LinkedHashSet<>();
        for (Entry e : bets) {
            Player p = plugin.getServer().getPlayer(e.player());
            if (p != null) out.add(p);
        }
        return out;
    }

    private void spin() {
        betting = false;
        spinning = true;
        int target = Roulette.spinIndex(CasinoGui.RNG);
        List<Entry> round = new ArrayList<>(bets);
        bets.clear();
        for (Player p : bettors(round)) {
            // Zuschauen statt Menü
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof RouletteGui) p.closeInventory();
            p.showTitle(Title.title(Msg.mm("<gold>Rien ne va plus!"), Msg.mm("<gray>Das Rad dreht sich ...")));
        }
        nearbyMsg("<gold>Rien ne va plus!</gold> <gray>" + round.size() + " Wetten im Spiel.");
        updateLabel();
        wheel.spin(target, () -> settle(Roulette.WHEEL[target], round));
    }

    private Set<Player> bettors(List<Entry> list) {
        Set<Player> out = new LinkedHashSet<>();
        for (Entry e : list) {
            Player p = plugin.getServer().getPlayer(e.player());
            if (p != null) out.add(p);
        }
        return out;
    }

    private void settle(int n, List<Entry> round) {
        spinning = false;
        RouletteGui.addHistory(n);
        String col = switch (Roulette.color(n)) {
            case RED -> "<red><b>" + n + " Rot</b>";
            case BLACK -> "<dark_gray><b>" + n + " Schwarz</b>";
            case GREEN -> "<green><b>0 Grün</b>";
        };
        nearbyMsg("Die Kugel fällt auf " + col);
        Map<UUID, long[]> sums = new LinkedHashMap<>(); // {einsatz, auszahlung}
        for (Entry e : round) {
            long pay = Roulette.payout(e.bet(), n, e.stake());
            if (pay > 0) plugin.economy().deposit(e.player(), pay);
            plugin.economy().recordCasino(e.player(), pay - e.stake());
            long[] s = sums.computeIfAbsent(e.player(), k -> new long[2]);
            s[0] += e.stake();
            s[1] += pay;
        }
        for (var e : sums.entrySet()) {
            long net = e.getValue()[1] - e.getValue()[0];
            Player p = plugin.getServer().getPlayer(e.getKey());
            if (p == null) continue;
            p.showTitle(Title.title(Msg.mm(col), Msg.mm(net > 0 ? "<green>+" + Msg.money(net) : net == 0 ? "<yellow>±0" : "<red>-" + Msg.coins(-net) + " ⛃")));
            Msg.send(p, "Roulette " + col + " – " + (net > 0 ? "<green><b>Gewonnen!</b></green> +" + Msg.money(net) : net == 0 ? "<yellow>Einsatz zurück" : "<red>Verloren</red> " + Msg.money(-net)));
            p.playSound(p.getLocation(), net > 0 ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_VILLAGER_NO, 1f, 1.1f);
            if (net >= 5000)
                plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<gold><b>BIG WIN!</b></gold> <yellow>" + p.getName() + "</yellow> gewinnt " + Msg.money(net) + " am Roulette!"));
            // Menü wieder öffnen, wenn man noch am Tisch steht
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && p.getWorld().equals(center.getWorld()) && p.getLocation().distanceSquared(center) < 10 * 10
                        && p.getOpenInventory().getType() == InventoryType.CRAFTING) new RouletteGui(plugin, p).open(p);
            }, 50L);
        }
        updateLabel();
    }

    private void nearbyMsg(String mini) {
        for (Player p : center.getWorld().getPlayers())
            if (p.getLocation().distanceSquared(center) < 14 * 14) Msg.send(p, "<red>[Roulette]</red> " + mini);
    }

    private void updateLabel() {
        String txt = spinning ? "<red><b>ROULETTE</b>\n<gold>Rien ne va plus!"
                : betting ? "<red><b>ROULETTE</b>\n<yellow>Wetten: " + timer + "s\n<gray>" + bets.size() + " Einsätze • " + bettors().size() + " Spieler"
                : "<red><b>ROULETTE</b>\n<gray>Klick auf den Tisch – alle setzen zusammen";
        if (label == null || !label.isValid()) label = Fx.text(center.clone().add(0, 2.4, 0), Msg.mm(txt), 0.7f);
        else label.text(Msg.mm(txt));
    }

    /** Beim Stoppen: offene Wetten erstatten. */
    public void stop() {
        for (Entry e : bets) plugin.economy().deposit(e.player(), e.stake());
        bets.clear();
        if (label != null) label.remove();
    }
}

package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.casino.logic.BaccaratRound;
import de.gambling.core.casino.logic.Card;
import de.gambling.core.lobby.HubKit;
import de.gambling.core.pack.PackItems;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.PlayerInventory;

import java.util.*;

/**
 * Baccarat am Tisch – alle setzen gemeinsam (Spieler / Unentschieden / Bank), dann wird EINMAL für alle ausgeteilt.
 * Karten liegen in der Tischmitte: oben die Bank, unten die Spieler-Hand.
 */
public final class BaccaratTable extends CardTable {

    public static final String IT_PLAYER = "bc_player", IT_TIE = "bc_tie", IT_BANKER = "bc_banker", IT_BET = "bc_bet";
    private static final int BET_SECONDS = 15;

    enum Phase { IDLE, BETTING, DEALING, SETTLE }

    private record Bet(BaccaratRound.Side side, long stake) {}

    private Phase phase = Phase.IDLE;
    private int timer;
    private final Map<UUID, Bet> bets = new LinkedHashMap<>();
    private final List<ItemDisplay> cards = new ArrayList<>();
    private TextDisplay centerLabel;

    public BaccaratTable(GamblingCore plugin, World world, int cx, int topY, int cz) {
        super(plugin, world, cx, topY, cz, "Baccarat", 8);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    @Override
    protected void idleHotbar(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        long bet = BetGui.lastBet(plugin, p);
        Bet placed = bets.get(p.getUniqueId());
        inv.setItem(0, Items.tagged(PackItems.chip(CasinoGui.chipFor(bet), "<gold><b>Einsatz: " + Msg.money(bet) + "</b> <gray>(Klick: ändern)"), IT_BET));
        if (placed != null) {
            inv.setItem(4, Items.of(Material.LIME_STAINED_GLASS_PANE, "<green><b>Gesetzt:</b> " + sideName(placed.side()) + " <gray>" + Msg.money(placed.stake())));
        } else if (phase == Phase.IDLE || phase == Phase.BETTING) {
            inv.setItem(2, Items.tagged(Items.of(Material.BLUE_WOOL, "<aqua><b>Auf Spieler</b> <gray>(2x)"), IT_PLAYER));
            inv.setItem(4, Items.tagged(Items.of(Material.LIME_WOOL, "<green><b>Unentschieden</b> <gray>(9x)"), IT_TIE));
            inv.setItem(6, Items.tagged(Items.of(Material.RED_WOOL, "<red><b>Auf Bank</b> <gray>(1,95x)"), IT_BANKER));
        } else {
            inv.setItem(4, Items.of(Material.CLOCK, "<gray>Karten werden ausgeteilt ..."));
        }
        inv.setItem(7, Items.tagged(Items.of(Material.OAK_DOOR, "<red><b>Aufstehen</b>"), "table_leave"));
        HubKit.updateWallet(p);
        inv.setHeldItemSlot(placed == null ? 2 : 4);
    }

    private static String sideName(BaccaratRound.Side s) {
        return switch (s) {
            case PLAYER -> "<aqua>Spieler</aqua>";
            case BANKER -> "<red>Bank</red>";
            case TIE -> "<green>Unentschieden</green>";
        };
    }

    private void refreshHotbars() {
        for (Seat s : seats) if (s.player != null) idleHotbar(s.player);
    }

    @Override
    protected boolean onItem(Seat s, String tag) {
        switch (tag) {
            case IT_PLAYER -> bet(s, BaccaratRound.Side.PLAYER);
            case IT_TIE -> bet(s, BaccaratRound.Side.TIE);
            case IT_BANKER -> bet(s, BaccaratRound.Side.BANKER);
            case IT_BET -> new BetGui(plugin, s.player, "baccarat", "<b>Baccarat – Einsatz</b>", () -> {
                if (s.player != null && seatOf(s.player) == s) idleHotbar(s.player);
            }).open(s.player);
            default -> { return false; }
        }
        return true;
    }

    @Override
    protected void abortRound(Seat s) {
        // Vor dem Austeilen aufgestanden -> Einsatz zurück
        if (s.player == null || phase != Phase.IDLE && phase != Phase.BETTING) return;
        Bet b = bets.remove(s.player.getUniqueId());
        if (b != null) plugin.economy().deposit(s.player.getUniqueId(), b.stake());
    }

    private void bet(Seat s, BaccaratRound.Side side) {
        Player p = s.player;
        if (phase != Phase.IDLE && phase != Phase.BETTING) { Msg.send(p, "<red>Die Karten liegen schon – nächste Runde!"); return; }
        if (bets.containsKey(p.getUniqueId())) return;
        long stake = BetGui.lastBet(plugin, p);
        if (!takeBet(s, stake)) return;
        bets.put(p.getUniqueId(), new Bet(side, stake));
        placeChips(s, stake);
        label(s, "<white><b>" + p.getName() + "</b>\n" + sideName(side) + " <gold>" + Msg.coins(stake) + " ⛃");
        if (phase == Phase.IDLE) {
            phase = Phase.BETTING;
            timer = BET_SECONDS;
        }
        tableMsg("<yellow>" + p.getName() + "</yellow> setzt " + Msg.money(stake) + " auf " + sideName(side) + ".");
        boolean all = true;
        for (Seat x : seats) if (x.player != null && !bets.containsKey(x.player.getUniqueId())) all = false;
        if (all) timer = Math.min(timer, 2);
        refreshHotbars();
        updateCenter(null, 0, 0);
    }

    private void tick() {
        if (phase != Phase.BETTING) return;
        timer--;
        updateCenter(null, 0, 0);
        if (timer <= 0) deal();
    }

    private Location cardLoc(boolean banker, int i) {
        return new Location(world, cx + 0.5 - 0.5 + i * 0.36, topY + 1.02 + i * 0.002, banker ? cz - 0.5 : cz + 0.9);
    }

    private void deal() {
        if (bets.isEmpty()) { phase = Phase.IDLE; return; }
        phase = Phase.DEALING;
        refreshHotbars();
        for (ItemDisplay d : cards) d.remove();
        cards.clear();
        shoe.maybeReshuffle();
        BaccaratRound round = new BaccaratRound(shoe);
        Map<UUID, Bet> roundBets = new LinkedHashMap<>(bets);
        tableMsg("<white><b>Karten werden ausgeteilt!</b>");

        List<Runnable> steps = new ArrayList<>();
        int[][] order = {{0, 0}, {1, 0}, {0, 1}, {1, 1}, {0, 2}, {1, 2}};
        int[] shown = {0, 0};
        for (int[] o : order) {
            List<Card> hand = o[0] == 0 ? round.player() : round.banker();
            if (o[1] >= hand.size()) continue;
            steps.add(() -> {
                ItemDisplay d = Fx.item(shoeLoc(), PackItems.card(hand.get(o[1])), Fx.flat(0), 0.62f);
                cards.add(d);
                Location t = cardLoc(o[0] == 1, o[1]);
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (d.isValid()) d.teleport(t); }, 2L);
                world.playSound(t, Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
                shown[o[0]]++;
                updateCenter(round, shown[0], shown[1]);
            });
        }
        run(steps, 12, () -> settle(round, roundBets));
    }

    private void settle(BaccaratRound round, Map<UUID, Bet> roundBets) {
        phase = Phase.SETTLE;
        bets.clear();
        String head = switch (round.result()) {
            case PLAYER -> "<aqua><b>Spieler gewinnt</b>";
            case BANKER -> "<red><b>Bank gewinnt</b>";
            case TIE -> "<green><b>Unentschieden</b>";
        };
        tableMsg(head + " <gray>(" + round.playerTotal() + " : " + round.bankerTotal() + ")");
        for (var e : roundBets.entrySet()) {
            Bet b = e.getValue();
            long pay = round.payout(b.side(), b.stake());
            Player p = plugin.getServer().getPlayer(e.getKey());
            Seat s = p == null ? null : seatOf(p);
            if (p != null && s != null) payout(s, p, "Baccarat", head, pay, b.stake(), "(" + round.playerTotal() + " : " + round.bankerTotal() + ")");
            else {
                if (pay > 0) plugin.economy().deposit(e.getKey(), pay);
                plugin.economy().recordCasino(e.getKey(), pay - b.stake());
                if (p != null) Msg.send(p, "Baccarat: " + head + " – " + (pay > 0 ? "<green>+" + Msg.money(pay - b.stake()) : "<red>verloren"));
            }
        }
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (ItemDisplay d : cards) d.remove();
            cards.clear();
            for (Seat s : seats) {
                for (ItemDisplay d : s.chips) d.remove();
                s.chips.clear();
                if (s.label != null) s.label.remove();
                s.label = null;
            }
            phase = Phase.IDLE;
            refreshHotbars();
            updateCenter(null, 0, 0);
        }, 20L * 6);
    }

    private void updateCenter(BaccaratRound r, int shownP, int shownB) {
        String txt;
        if (r != null) {
            txt = "<red>Bank: <white>" + BaccaratRound.total(r.banker().subList(0, shownB))
                    + "\n<aqua>Spieler: <white>" + BaccaratRound.total(r.player().subList(0, shownP));
        } else if (phase == Phase.BETTING) {
            txt = "<aqua><b>BACCARAT</b>\n<yellow>Einsätze: " + timer + "s\n<gray>" + bets.size() + " Wetten";
        } else {
            txt = "<aqua><b>BACCARAT</b>\n<gray>Alle setzen zusammen – Spieler, Bank oder Unentschieden";
        }
        if (centerLabel == null || !centerLabel.isValid())
            centerLabel = Fx.text(new Location(world, cx + 0.5, topY + 2.3, cz + 0.5), Msg.mm(txt), 0.65f);
        else centerLabel.text(Msg.mm(txt));
    }

    private void tableMsg(String mini) {
        Set<Player> to = new HashSet<>();
        for (Seat s : seats) if (s.player != null) to.add(s.player);
        for (Player p : world.getPlayers()) if (p.getLocation().distanceSquared(new Location(world, cx, topY, cz)) < 12 * 12) to.add(p);
        for (Player p : to) Msg.send(p, "<aqua>[Baccarat]</aqua> " + mini);
    }

    @Override
    public void join(Player p) {
        super.join(p);
        if (isAt(p)) updateCenter(null, 0, 0);
    }

    @Override
    public void cleanup() {
        if (phase != Phase.SETTLE)
            for (var e : bets.entrySet()) plugin.economy().deposit(e.getKey(), e.getValue().stake());
        bets.clear();
        super.cleanup();
        for (ItemDisplay d : cards) d.remove();
        if (centerLabel != null) centerLabel.remove();
    }
}

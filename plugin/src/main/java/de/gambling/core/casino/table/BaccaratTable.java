package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.casino.logic.BaccaratRound;
import de.gambling.core.casino.logic.Card;
import de.gambling.core.lobby.HubKit;
import de.gambling.core.pack.PackItems;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.List;

/**
 * Physischer Baccarat-Tisch. Obere Reihe = Bank, untere Reihe = Spieler.
 * Man setzt per Hotbar auf Spieler, Unentschieden oder Bank – die Karten werden sofort ausgeteilt.
 */
public final class BaccaratTable extends CardTable {

    public static final String IT_PLAYER = "bc_player", IT_TIE = "bc_tie", IT_BANKER = "bc_banker", IT_BET = "bc_bet";

    public BaccaratTable(GamblingCore plugin, World world, int cx, int topY, int cz) {
        super(plugin, world, cx, topY, cz, "Baccarat", 8);
    }

    @Override
    protected void idleHotbar(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        long bet = BetGui.lastBet(plugin, p);
        inv.setItem(0, Items.tagged(PackItems.chip(CasinoGui.chipFor(bet), "<gold><b>Einsatz: " + Msg.money(bet) + "</b> <gray>(Klick: ändern)"), IT_BET));
        inv.setItem(2, Items.tagged(Items.of(Material.BLUE_WOOL, "<aqua><b>Auf Spieler</b> <gray>(2x)"), IT_PLAYER));
        inv.setItem(4, Items.tagged(Items.of(Material.LIME_WOOL, "<green><b>Unentschieden</b> <gray>(9x)"), IT_TIE));
        inv.setItem(6, Items.tagged(Items.of(Material.RED_WOOL, "<red><b>Auf Bank</b> <gray>(1,95x)"), IT_BANKER));
        inv.setItem(7, Items.tagged(Items.of(Material.OAK_DOOR, "<red><b>Aufstehen</b>"), "table_leave"));
        HubKit.updateWallet(p);
        inv.setHeldItemSlot(2);
    }

    @Override
    protected boolean onItem(Seat s, String tag) {
        switch (tag) {
            case IT_PLAYER -> play(s, BaccaratRound.Side.PLAYER);
            case IT_TIE -> play(s, BaccaratRound.Side.TIE);
            case IT_BANKER -> play(s, BaccaratRound.Side.BANKER);
            case IT_BET -> new BetGui(plugin, s.player, "baccarat", "<b>Baccarat – Einsatz</b>", () -> {
                if (seatOf(s.player) == s) idleHotbar(s.player);
            }).open(s.player);
            default -> { return false; }
        }
        return true;
    }

    @Override
    protected void abortRound(Seat s) {
        // Laufende Runde sofort abrechnen (Ergebnis steht ja schon fest)
        if (s.busy && s.round instanceof BaccaratRound round && s.settled != round) settle(s, s.player, round);
    }

    private void settle(Seat s, Player p, BaccaratRound round) {
        s.settled = round;
        s.busy = false;
        BaccaratRound.Side side = (BaccaratRound.Side) s.choice;
        String head = switch (round.result()) {
            case PLAYER -> "<aqua><b>Spieler gewinnt</b>";
            case BANKER -> "<red><b>Bank gewinnt</b>";
            case TIE -> "<green><b>Unentschieden</b>";
        };
        payout(s, p, "Baccarat", head, round.payout(side, s.stake), s.stake, "(" + round.playerTotal() + " : " + round.bankerTotal() + ")");
    }

    private void play(Seat s, BaccaratRound.Side side) {
        if (s.busy) return;
        long stake = BetGui.lastBet(plugin, s.player);
        if (!takeBet(s, stake)) return;
        clear(s);
        s.busy = true;
        shoe.maybeReshuffle();
        BaccaratRound round = new BaccaratRound(shoe);
        s.round = round;
        s.stake = stake;
        s.choice = side;
        Player p = s.player;
        p.getInventory().clear();
        placeChips(s, stake);
        final String sideName = switch (side) {
            case PLAYER -> "<aqua>Spieler";
            case BANKER -> "<red>Bank";
            case TIE -> "<green>Unentschieden";
        };

        List<Runnable> steps = new ArrayList<>();
        // Reihenfolge: Spieler, Bank, Spieler, Bank, (3. Spieler), (3. Bank)
        int[][] order = {{0, 0}, {1, 0}, {0, 1}, {1, 1}, {0, 2}, {1, 2}};
        int[] shownP = {0}, shownB = {0};
        for (int[] o : order) {
            List<Card> hand = o[0] == 0 ? round.player() : round.banker();
            if (o[1] >= hand.size()) continue;
            steps.add(() -> {
                if (s.settled == round) return;
                throwCard(s, o[0] == 1, o[1], PackItems.card(hand.get(o[1])));
                if (o[0] == 0) shownP[0]++; else shownB[0]++;
                label(s, "<red>Bank: <white>" + BaccaratRound.total(round.banker().subList(0, shownB[0]))
                        + "\n<aqua>Spieler: <white>" + BaccaratRound.total(round.player().subList(0, shownP[0]))
                        + "\n<gray>Wette: " + sideName + " <gray>• " + Msg.money(stake));
            });
        }
        run(steps, 12, () -> {
            if (s.settled == round) return;
            settle(s, p, round);
            if (seatOf(p) == s) idleHotbar(p);
        });
    }
}

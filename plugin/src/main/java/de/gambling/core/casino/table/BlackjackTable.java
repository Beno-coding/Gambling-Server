package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.casino.logic.BlackjackRound;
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

/** Physischer Blackjack-Tisch: Karten auf dem Filz, Hotbar-Steuerung. */
public final class BlackjackTable extends CardTable {

    public static final String IT_HIT = "bj_hit", IT_STAND = "bj_stand", IT_DOUBLE = "bj_double",
            IT_DEAL = "bj_deal", IT_BET = "bj_bet";

    public BlackjackTable(GamblingCore plugin, World world, int cx, int topY, int cz) {
        super(plugin, world, cx, topY, cz, "Blackjack", 6);
    }

    private static BlackjackRound r(Seat s) {
        return (BlackjackRound) s.round;
    }

    @Override
    protected void idleHotbar(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        long bet = BetGui.lastBet(plugin, p);
        inv.setItem(2, Items.tagged(PackItems.chip(CasinoGui.chipFor(bet), "<gold><b>Einsatz: " + Msg.money(bet) + "</b> <gray>(Klick: ändern)"), IT_BET));
        inv.setItem(4, Items.tagged(Items.glow(Items.of(Material.EMERALD, "<green><b>Austeilen</b> <gray>(Rechtsklick)")), IT_DEAL));
        inv.setItem(6, Items.tagged(Items.of(Material.OAK_DOOR, "<red><b>Aufstehen</b>"), "table_leave"));
        HubKit.updateWallet(p);
        inv.setHeldItemSlot(4);
    }

    private void playHotbar(Player p, BlackjackRound r) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(2, Items.tagged(Items.of(Material.LIME_DYE, "<green><b>Karte</b> <gray>(Hit)"), IT_HIT));
        inv.setItem(4, Items.tagged(Items.of(Material.RED_DYE, "<red><b>Halten</b> <gray>(Stand)"), IT_STAND));
        if (r.canDouble()) inv.setItem(6, Items.tagged(Items.of(Material.GOLD_INGOT, "<gold><b>Verdoppeln</b>"), IT_DOUBLE));
        HubKit.updateWallet(p);
        inv.setHeldItemSlot(4);
    }

    @Override
    protected boolean onItem(Seat s, String tag) {
        switch (tag) {
            case IT_DEAL -> deal(s);
            case IT_BET -> new BetGui(plugin, s.player, "blackjack", "<b>Blackjack – Einsatz</b>", () -> {
                if (seatOf(s.player) == s) idleHotbar(s.player);
            }).open(s.player);
            case IT_HIT -> hit(s);
            case IT_STAND -> stand(s);
            case IT_DOUBLE -> doubleDown(s);
            default -> { return false; }
        }
        return true;
    }

    @Override
    protected void abortRound(Seat s) {
        if (s.round != null && r(s).state() == BlackjackRound.State.PLAYER_TURN) {
            r(s).stand();
            finish(s);
        }
    }

    private void deal(Seat s) {
        if (s.busy) return;
        long stake = BetGui.lastBet(plugin, s.player);
        if (!takeBet(s, stake)) return;
        clear(s);
        shoe.maybeReshuffle();
        BlackjackRound round = new BlackjackRound(shoe, stake);
        s.round = round;
        s.busy = true;
        s.shown = 1;
        s.player.getInventory().clear();
        placeChips(s, stake);

        List<Runnable> steps = new ArrayList<>();
        steps.add(() -> throwCard(s, false, 0, PackItems.card(round.player().cards().get(0))));
        steps.add(() -> throwCard(s, true, 0, PackItems.card(round.dealer().cards().get(0))));
        steps.add(() -> throwCard(s, false, 1, PackItems.card(round.player().cards().get(1))));
        steps.add(() -> throwCard(s, true, 1, PackItems.cardBack()));
        run(steps, 8, () -> {
            s.busy = false;
            if (round.state() == BlackjackRound.State.FINISHED) revealAndFinish(s);
            else {
                playHotbar(s.player, round);
                updateLabel(s);
            }
        });
    }

    private void hit(Seat s) {
        if (s.busy || s.round == null || r(s).state() != BlackjackRound.State.PLAYER_TURN) return;
        BlackjackRound round = r(s);
        round.hit();
        int i = round.player().size() - 1;
        throwCard(s, false, i, PackItems.card(round.player().cards().get(i)));
        updateLabel(s);
        if (round.state() == BlackjackRound.State.FINISHED) {
            s.player.getInventory().clear();
            revealAndFinish(s);
        } else playHotbar(s.player, round);
    }

    private void stand(Seat s) {
        if (s.busy || s.round == null || r(s).state() != BlackjackRound.State.PLAYER_TURN) return;
        r(s).stand();
        s.player.getInventory().clear();
        revealAndFinish(s);
    }

    private void doubleDown(Seat s) {
        if (s.busy || s.round == null || !r(s).canDouble()) return;
        BlackjackRound round = r(s);
        if (!takeBet(s, round.bet())) return;
        round.doubleDown();
        placeChips(s, round.bet());
        int i = round.player().size() - 1;
        throwCard(s, false, i, PackItems.card(round.player().cards().get(i)));
        s.player.getInventory().clear();
        revealAndFinish(s);
    }

    private void revealAndFinish(Seat s) {
        s.busy = true;
        BlackjackRound round = r(s);
        List<Runnable> steps = new ArrayList<>();
        steps.add(() -> {
            s.shown = 2;
            if (s.topCards.size() > 1) flip(s.topCards.get(1), PackItems.card(round.dealer().cards().get(1)));
            updateLabel(s);
        });
        for (int i = s.topCards.size(); i < round.dealer().size(); i++) {
            final int idx = i;
            steps.add(() -> {
                throwCard(s, true, idx, PackItems.card(round.dealer().cards().get(idx)));
                s.shown = idx + 1;
                updateLabel(s);
            });
        }
        run(steps, 14, () -> finish(s));
    }

    private void finish(Seat s) {
        if (s.round == null || s.settled == s.round) return;
        BlackjackRound round = r(s);
        s.settled = round;
        s.busy = false;
        s.shown = round.dealer().size();
        updateLabel(s);
        String head = switch (round.outcome()) {
            case BLACKJACK -> "<gold><b>BLACKJACK!</b>";
            case WIN -> "<green><b>Gewonnen!</b>";
            case PUSH -> "<yellow><b>Push</b>";
            case LOSE -> "<red><b>Verloren</b>";
        };
        payout(s, s.player, "Blackjack", head, round.payout(), round.bet(),
                "(" + round.player().value() + " : " + round.dealer().value() + ")");
        if (s.player != null && s.player.isOnline() && seatOf(s.player) == s) idleHotbar(s.player);
    }

    private void updateLabel(Seat s) {
        BlackjackRound round = r(s);
        if (round == null) return;
        String dealer;
        if (s.shown >= round.dealer().size()) dealer = String.valueOf(round.dealer().value());
        else {
            int v = round.dealer().cards().get(0).blackjackValue();
            dealer = (v == 1 ? 11 : v) + " <gray>+ ?";
        }
        label(s, "<gold>Dealer: <white>" + dealer + "\n<aqua>" + (s.player != null ? s.player.getName() : "") + ": <white>"
                + round.player().value() + "\n<gray>Einsatz " + Msg.money(round.bet()));
    }
}

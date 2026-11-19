package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.BlackjackRound;
import de.gambling.core.casino.logic.Card;
import de.gambling.core.casino.logic.Shoe;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;

public final class BlackjackGui extends CasinoGui {

    private final Shoe shoe = new Shoe(6, CasinoGui.RNG);
    private BlackjackRound round;
    private boolean settled = true;
    /** Wie viele Dealer-Karten offen gezeigt werden (für die Aufdeck-Animation). */
    private int dealerShown = 1;

    public BlackjackGui(GamblingCore plugin, Player player) {
        super(plugin, player, 6, "<dark_gray><b>Blackjack</b>");
        set(0, Items.of(Material.VILLAGER_SPAWN_EGG, "<gold><b>Dealer</b>", "Steht auf 17"));
        set(18, Items.of(Material.PLAYER_HEAD, "<aqua><b>Du</b>"));
        backButton(36);
        set(37, Items.of(Material.BOOK, "<yellow>Regeln",
                "Komm näher an 21 als der Dealer.",
                "Bube/Dame/König = 10, Ass = 1 oder 11",
                "Blackjack zahlt <gold>3:2</gold>, Sieg <gold>1:1</gold>",
                "Dealer zieht bis 17"));
        redraw();
    }

    private void redraw() {
        for (int i = 1; i < 9; i++) clearSlot(i);
        for (int i = 19; i < 27; i++) clearSlot(i);
        for (int s : new int[]{9, 27, 38, 40, 42, 44}) clearSlot(s);

        if (round != null) {
            List<Card> d = round.dealer().cards();
            for (int i = 0; i < d.size() && i < 8; i++) set(1 + i, i < dealerShown ? CardItems.card(d.get(i)) : CardItems.hidden());
            List<Card> p = round.player().cards();
            for (int i = 0; i < p.size() && i < 8; i++) set(19 + i, CardItems.card(p.get(i)));
            int dealerVisible = dealerShown >= d.size() ? round.dealer().value() : d.get(0).blackjackValue() == 1 ? 11 : d.get(0).blackjackValue();
            set(9, Items.of(Material.OAK_SIGN, "<gold>Dealer: <white>" + dealerVisible + (dealerShown < d.size() ? " <gray>+ ?" : "")));
            set(27, Items.of(Material.OAK_SIGN, "<aqua>Du: <white>" + round.player().value() + (round.player().soft() ? " <gray>(soft)" : "")));
        }

        if (round != null && round.state() == BlackjackRound.State.PLAYER_TURN) {
            set(38, Items.of(Material.LIME_DYE, "<green><b>Karte</b> <gray>(Hit)"), e -> hit());
            set(40, Items.of(Material.RED_DYE, "<red><b>Halten</b> <gray>(Stand)"), e -> stand());
            if (round.canDouble()) set(42, Items.of(Material.GOLD_INGOT, "<gold><b>Verdoppeln</b> <gray>(Double)",
                    "Einsatz x2, genau eine Karte"), e -> doubleDown());
        } else if (!busy) {
            set(44, Items.glow(Items.of(Material.EMERALD, "<green><b>Austeilen</b>", "Einsatz: " + Msg.money(bet))), e -> deal());
        }
        drawBetPanel();
        fill(Items.filler());
    }

    private void deal() {
        if (busy || (round != null && round.state() == BlackjackRound.State.PLAYER_TURN)) return;
        long stake = bet;
        if (!takeBet(stake)) return;
        shoe.maybeReshuffle();
        round = new BlackjackRound(shoe, stake);
        settled = false;
        dealerShown = 1;
        busy = true;
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
        if (round.state() == BlackjackRound.State.FINISHED) revealAndSettle();
        else redraw();
    }

    private void hit() {
        if (round == null || round.state() != BlackjackRound.State.PLAYER_TURN) return;
        round.hit();
        player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.2f);
        if (round.state() == BlackjackRound.State.FINISHED) revealAndSettle();
        else redraw();
    }

    private void stand() {
        if (round == null || round.state() != BlackjackRound.State.PLAYER_TURN) return;
        round.stand();
        revealAndSettle();
    }

    private void doubleDown() {
        if (round == null || !round.canDouble()) return;
        if (!takeBet(round.bet())) return;
        round.doubleDown();
        revealAndSettle();
    }

    /** Deckt die Dealer-Karten nacheinander auf und zahlt aus. */
    private void revealAndSettle() {
        redraw();
        new BukkitRunnable() {
            @Override
            public void run() {
                if (dealerShown < round.dealer().size()) {
                    dealerShown++;
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.9f);
                    redraw();
                    return;
                }
                cancel();
                finish();
            }
        }.runTaskTimer(plugin, 10L, 12L);
    }

    private void finish() {
        if (settled) return;
        settled = true;
        busy = false;
        String outcome = switch (round.outcome()) {
            case BLACKJACK -> "<gold><b>BLACKJACK!</b>";
            case WIN -> "<green>Du gewinnst";
            case PUSH -> "<yellow>Push";
            case LOSE -> "<red>Dealer gewinnt";
        };
        Msg.send(player, outcome + " <gray>(Du " + round.player().value() + " : " + round.dealer().value() + " Dealer)");
        settle("Blackjack", round.payout(), round.bet());
        redraw();
    }

    @Override
    public void onClose(Player p) {
        // Wer mitten in der Runde schließt, hält automatisch.
        if (round != null && round.state() == BlackjackRound.State.PLAYER_TURN) {
            round.stand();
            dealerShown = round.dealer().size();
            finish();
        }
    }
}

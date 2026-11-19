package de.gambling.core.casino.logic;

import java.util.ArrayList;
import java.util.List;

/**
 * Blackjack mit mehreren Spielern gegen EINEN gemeinsamen Dealer.
 * Ablauf: Austeilen (jeder 2 Karten, Dealer 2) -> Spieler nacheinander -> Dealer zieht bis 17 -> Abrechnung.
 * Regeln wie {@link BlackjackRound}: Dealer steht auf 17, Blackjack 3:2, Double auf den ersten zwei Karten.
 */
public final class MultiBlackjack {

    public enum Outcome { BLACKJACK, WIN, PUSH, LOSE }

    public static final class Hand {
        public final String id;
        public final BlackjackHand cards = new BlackjackHand();
        public long bet;
        public boolean done;
        public boolean doubled;
        public Outcome outcome;

        Hand(String id, long bet) {
            this.id = id;
            this.bet = bet;
        }

        /** Gesamtauszahlung inkl. Einsatz. */
        public long payout() {
            if (outcome == null) return 0;
            return switch (outcome) {
                case BLACKJACK -> bet + (bet * 3) / 2;
                case WIN -> bet * 2;
                case PUSH -> bet;
                case LOSE -> 0;
            };
        }
    }

    private final Shoe shoe;
    private final List<Hand> hands = new ArrayList<>();
    private final BlackjackHand dealer = new BlackjackHand();
    private int turn = -1;
    private boolean dealerDone;

    public MultiBlackjack(Shoe shoe) {
        this.shoe = shoe;
    }

    public Hand addPlayer(String id, long bet) {
        if (turn >= 0) throw new IllegalStateException("Runde läuft schon");
        Hand h = new Hand(id, bet);
        hands.add(h);
        return h;
    }

    public List<Hand> hands() { return hands; }
    public BlackjackHand dealer() { return dealer; }
    public boolean dealerDone() { return dealerDone; }

    public Hand hand(String id) {
        for (Hand h : hands) if (h.id.equals(id)) return h;
        return null;
    }

    /** Teilt aus. Hat der Dealer Blackjack, ist die Runde sofort vorbei. */
    public void deal() {
        if (hands.isEmpty()) throw new IllegalStateException("keine Spieler");
        for (int r = 0; r < 2; r++) {
            for (Hand h : hands) h.cards.add(shoe.draw());
            dealer.add(shoe.draw());
        }
        for (Hand h : hands) if (h.cards.blackjack()) h.done = true;
        if (dealer.blackjack()) {
            for (Hand h : hands) h.done = true;
            finishDealer();
            return;
        }
        turn = -1;
        nextTurn();
    }

    /** Wer ist dran (null = Spieler fertig, Dealer ist dran bzw. Runde vorbei). */
    public Hand current() {
        return turn >= 0 && turn < hands.size() ? hands.get(turn) : null;
    }

    private void nextTurn() {
        do {
            turn++;
        } while (turn < hands.size() && hands.get(turn).done);
        if (turn >= hands.size()) finishDealer();
    }

    private Hand require(String id) {
        Hand h = current();
        if (h == null || !h.id.equals(id)) throw new IllegalStateException("nicht am Zug");
        return h;
    }

    public void hit(String id) {
        Hand h = require(id);
        h.cards.add(shoe.draw());
        if (h.cards.value() >= 21) {
            h.done = true;
            nextTurn();
        }
    }

    public void stand(String id) {
        Hand h = require(id);
        h.done = true;
        nextTurn();
    }

    public boolean canDouble(String id) {
        Hand h = current();
        return h != null && h.id.equals(id) && h.cards.size() == 2 && !h.doubled;
    }

    /** Verdoppeln – Aufrufer hat den zusätzlichen Einsatz bereits abgebucht. */
    public void doubleDown(String id) {
        Hand h = require(id);
        if (h.cards.size() != 2) throw new IllegalStateException("nur mit 2 Karten");
        h.bet *= 2;
        h.doubled = true;
        h.cards.add(shoe.draw());
        h.done = true;
        nextTurn();
    }

    /** Spieler verlässt den Tisch mitten in der Runde: hält automatisch. */
    public void forceStand(String id) {
        Hand h = hand(id);
        if (h == null || h.done || dealerDone) return;
        h.done = true;
        if (current() == h) nextTurn();
    }

    private void finishDealer() {
        turn = hands.size();
        boolean anyAlive = false;
        for (Hand h : hands) if (!h.cards.bust() && !h.cards.blackjack()) anyAlive = true;
        if (anyAlive && !dealer.blackjack()) while (dealer.value() < 17) dealer.add(shoe.draw());
        for (Hand h : hands) h.outcome = outcome(h.cards, dealer);
        dealerDone = true;
    }

    static Outcome outcome(BlackjackHand p, BlackjackHand d) {
        if (p.blackjack() && d.blackjack()) return Outcome.PUSH;
        if (p.blackjack()) return Outcome.BLACKJACK;
        if (d.blackjack()) return Outcome.LOSE;
        if (p.bust()) return Outcome.LOSE;
        if (d.bust() || p.value() > d.value()) return Outcome.WIN;
        if (p.value() == d.value()) return Outcome.PUSH;
        return Outcome.LOSE;
    }
}

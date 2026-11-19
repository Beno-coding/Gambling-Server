package de.gambling.core.casino.logic;

/**
 * Eine Runde Blackjack gegen den Dealer.
 * Regeln: Dealer steht auf allen 17 (auch soft), Blackjack zahlt 3:2, Double auf den ersten zwei Karten.
 */
public final class BlackjackRound {

    public enum State { PLAYER_TURN, FINISHED }
    public enum Outcome { BLACKJACK, WIN, PUSH, LOSE }

    private final Shoe shoe;
    private final BlackjackHand player = new BlackjackHand();
    private final BlackjackHand dealer = new BlackjackHand();
    private long bet;
    private State state = State.PLAYER_TURN;
    private Outcome outcome;

    public BlackjackRound(Shoe shoe, long bet) {
        this.shoe = shoe;
        this.bet = bet;
        player.add(shoe.draw());
        dealer.add(shoe.draw());
        player.add(shoe.draw());
        dealer.add(shoe.draw());
        if (player.blackjack() || dealer.blackjack()) finish();
    }

    public void hit() {
        requireTurn();
        player.add(shoe.draw());
        if (player.bust()) finish();
        else if (player.value() == 21) stand();
    }

    public void stand() {
        requireTurn();
        finish();
    }

    public boolean canDouble() {
        return state == State.PLAYER_TURN && player.size() == 2;
    }

    /** Verdoppelt den Einsatz (Aufrufer muss den zusätzlichen Einsatz bereits abgebucht haben). */
    public void doubleDown() {
        if (!canDouble()) throw new IllegalStateException("Double nicht möglich");
        bet *= 2;
        player.add(shoe.draw());
        finish();
    }

    private void requireTurn() {
        if (state != State.PLAYER_TURN) throw new IllegalStateException("Runde vorbei");
    }

    private void finish() {
        state = State.FINISHED;
        if (player.blackjack() && dealer.blackjack()) { outcome = Outcome.PUSH; return; }
        if (player.blackjack()) { outcome = Outcome.BLACKJACK; return; }
        if (dealer.blackjack()) { outcome = Outcome.LOSE; return; }
        if (player.bust()) { outcome = Outcome.LOSE; return; }
        while (dealer.value() < 17) dealer.add(shoe.draw());
        if (dealer.bust() || player.value() > dealer.value()) outcome = Outcome.WIN;
        else if (player.value() == dealer.value()) outcome = Outcome.PUSH;
        else outcome = Outcome.LOSE;
    }

    /** Gesamtauszahlung (inkl. Einsatz) für den Spieler. */
    public long payout() {
        if (outcome == null) return 0;
        return switch (outcome) {
            case BLACKJACK -> bet + (bet * 3) / 2;
            case WIN -> bet * 2;
            case PUSH -> bet;
            case LOSE -> 0;
        };
    }

    public State state() { return state; }
    public Outcome outcome() { return outcome; }
    public BlackjackHand player() { return player; }
    public BlackjackHand dealer() { return dealer; }
    public long bet() { return bet; }
}

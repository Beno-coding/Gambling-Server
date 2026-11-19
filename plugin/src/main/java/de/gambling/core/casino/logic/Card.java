package de.gambling.core.casino.logic;

/** Spielkarte. rank: 1=Ass .. 11=Bube, 12=Dame, 13=König; suit 0-3 (♠ ♥ ♦ ♣). */
public record Card(int rank, int suit) {

    private static final String[] SUITS = {"♠", "♥", "♦", "♣"};
    private static final String[] RANKS = {"?", "A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "B", "D", "K"};

    public Card {
        if (rank < 1 || rank > 13 || suit < 0 || suit > 3) throw new IllegalArgumentException("Karte ungültig");
    }

    public boolean red() { return suit == 1 || suit == 2; }

    /** Blackjack-Wert (Ass zählt hier 1, Hand entscheidet über 11). */
    public int blackjackValue() { return Math.min(rank, 10); }

    /** Baccarat-Wert: Ass=1, 2-9 Nennwert, 10/Bilder=0. */
    public int baccaratValue() { return rank >= 10 ? 0 : rank; }

    public String label() { return RANKS[rank] + SUITS[suit]; }

    @Override
    public String toString() { return label(); }
}

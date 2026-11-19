package de.gambling.core.casino.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/** Kartenschuh aus mehreren Decks, mischt automatisch neu, wenn er zu leer wird. */
public final class Shoe {
    private final int decks;
    private final Random random;
    private final Deque<Card> cards = new ArrayDeque<>();

    public Shoe(int decks, Random random) {
        this.decks = decks;
        this.random = random;
        shuffle();
    }

    /** Für Tests: feste Kartenreihenfolge (erste Karte wird zuerst gezogen). */
    public static Shoe stacked(List<Card> order) {
        Shoe s = new Shoe(1, new Random(0));
        s.cards.clear();
        s.cards.addAll(order);
        return s;
    }

    public void shuffle() {
        List<Card> l = new ArrayList<>(decks * 52);
        for (int d = 0; d < decks; d++)
            for (int s = 0; s < 4; s++)
                for (int r = 1; r <= 13; r++) l.add(new Card(r, s));
        Collections.shuffle(l, random);
        cards.clear();
        cards.addAll(l);
    }

    public Card draw() {
        if (cards.isEmpty()) shuffle();
        return cards.poll();
    }

    public int remaining() { return cards.size(); }

    /** Vor einer neuen Runde: bei weniger als 25% neu mischen. */
    public void maybeReshuffle() {
        if (decks > 1 && cards.size() < decks * 13) shuffle();
    }
}

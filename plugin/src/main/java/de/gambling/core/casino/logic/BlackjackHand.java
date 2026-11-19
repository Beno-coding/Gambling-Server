package de.gambling.core.casino.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BlackjackHand {
    private final List<Card> cards = new ArrayList<>();

    public void add(Card c) { cards.add(c); }
    public List<Card> cards() { return Collections.unmodifiableList(cards); }
    public int size() { return cards.size(); }

    public int value() {
        int sum = 0;
        boolean ace = false;
        for (Card c : cards) {
            sum += c.blackjackValue();
            if (c.rank() == 1) ace = true;
        }
        return (ace && sum + 10 <= 21) ? sum + 10 : sum;
    }

    public boolean soft() {
        int sum = 0;
        boolean ace = false;
        for (Card c : cards) {
            sum += c.blackjackValue();
            if (c.rank() == 1) ace = true;
        }
        return ace && sum + 10 <= 21;
    }

    public boolean blackjack() { return cards.size() == 2 && value() == 21; }
    public boolean bust() { return value() > 21; }
}

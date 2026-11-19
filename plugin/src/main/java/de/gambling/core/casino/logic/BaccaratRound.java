package de.gambling.core.casino.logic;

import java.util.ArrayList;
import java.util.List;

/** Punto Banco nach Standard-Tableau. */
public final class BaccaratRound {

    public enum Side { PLAYER, BANKER, TIE }

    private final List<Card> player = new ArrayList<>();
    private final List<Card> banker = new ArrayList<>();
    private final Side result;

    public BaccaratRound(Shoe shoe) {
        player.add(shoe.draw());
        banker.add(shoe.draw());
        player.add(shoe.draw());
        banker.add(shoe.draw());

        int p = total(player), b = total(banker);
        if (p < 8 && b < 8) {
            Card p3 = null;
            if (p <= 5) {
                p3 = shoe.draw();
                player.add(p3);
            }
            if (p3 == null) {
                if (b <= 5) banker.add(shoe.draw());
            } else if (bankerDraws(b, p3.baccaratValue())) {
                banker.add(shoe.draw());
            }
        }
        p = total(player);
        b = total(banker);
        result = p > b ? Side.PLAYER : b > p ? Side.BANKER : Side.TIE;
    }

    static boolean bankerDraws(int b, int p3) {
        return switch (b) {
            case 0, 1, 2 -> true;
            case 3 -> p3 != 8;
            case 4 -> p3 >= 2 && p3 <= 7;
            case 5 -> p3 >= 4 && p3 <= 7;
            case 6 -> p3 == 6 || p3 == 7;
            default -> false;
        };
    }

    public static int total(List<Card> cards) {
        int s = 0;
        for (Card c : cards) s += c.baccaratValue();
        return s % 10;
    }

    /** Gesamtauszahlung (inkl. Einsatz). Banker zahlt 5% Kommission, Tie 8:1, bei Tie werden Spieler/Bank-Wetten erstattet. */
    public long payout(Side bet, long amount) {
        if (result == Side.TIE) return bet == Side.TIE ? amount * 9 : amount;
        if (bet != result) return 0;
        return bet == Side.BANKER ? amount + (amount * 95) / 100 : amount * 2;
    }

    public List<Card> player() { return player; }
    public List<Card> banker() { return banker; }
    public int playerTotal() { return total(player); }
    public int bankerTotal() { return total(banker); }
    public Side result() { return result; }
}

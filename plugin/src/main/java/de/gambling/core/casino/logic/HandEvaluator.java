package de.gambling.core.casino.logic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Bewertet Poker-Hände (beste 5 aus 5–7 Karten). Höherer Score = bessere Hand.
 * Score = Kategorie << 20 | Tiebreaker (5 x 4 Bit).
 */
public final class HandEvaluator {

    public static final String[] NAMES = {"Höchste Karte", "Ein Paar", "Zwei Paare", "Drilling", "Straße",
            "Flush", "Full House", "Vierling", "Straight Flush"};

    private HandEvaluator() {}

    public static int category(long score) {
        return (int) (score >> 20);
    }

    public static String name(long score) {
        int c = category(score);
        if (c == 8 && (score & 0xF0000) >> 16 == 14) return "Royal Flush";
        return NAMES[c];
    }

    public static long best(List<Card> cards) {
        if (cards.size() < 5) throw new IllegalArgumentException("mind. 5 Karten");
        long best = -1;
        int n = cards.size();
        Card[] five = new Card[5];
        for (int a = 0; a < n; a++)
            for (int b = a + 1; b < n; b++)
                for (int c = b + 1; c < n; c++)
                    for (int d = c + 1; d < n; d++)
                        for (int e = d + 1; e < n; e++) {
                            five[0] = cards.get(a); five[1] = cards.get(b); five[2] = cards.get(c);
                            five[3] = cards.get(d); five[4] = cards.get(e);
                            best = Math.max(best, eval5(five));
                        }
        return best;
    }

    static int hi(Card c) {
        return c.rank() == 1 ? 14 : c.rank();
    }

    static long eval5(Card[] c) {
        int[] r = new int[5];
        boolean flush = true;
        for (int i = 0; i < 5; i++) {
            r[i] = hi(c[i]);
            if (c[i].suit() != c[0].suit()) flush = false;
        }
        Arrays.sort(r);
        // Straße (inkl. A-2-3-4-5)
        boolean straight = true;
        for (int i = 1; i < 5; i++) if (r[i] != r[i - 1] + 1) straight = false;
        int top = r[4];
        if (!straight && r[0] == 2 && r[1] == 3 && r[2] == 4 && r[3] == 5 && r[4] == 14) {
            straight = true;
            top = 5;
        }
        if (straight && flush) return score(8, top);
        if (straight) return score(4, top);

        int[] count = new int[15];
        for (int x : r) count[x]++;
        // Ränge nach (Anzahl desc, Rang desc)
        List<int[]> groups = new ArrayList<>();
        for (int v = 14; v >= 2; v--) if (count[v] > 0) groups.add(new int[]{count[v], v});
        groups.sort((x, y) -> x[0] != y[0] ? y[0] - x[0] : y[1] - x[1]);
        int[] tb = new int[groups.size()];
        for (int i = 0; i < tb.length; i++) tb[i] = groups.get(i)[1];
        int g0 = groups.get(0)[0], g1 = groups.size() > 1 ? groups.get(1)[0] : 0;

        if (g0 == 4) return score(7, tb);
        if (g0 == 3 && g1 == 2) return score(6, tb);
        if (flush) {
            int[] desc = {r[4], r[3], r[2], r[1], r[0]};
            return score(5, desc);
        }
        if (g0 == 3) return score(3, tb);
        if (g0 == 2 && g1 == 2) return score(2, tb);
        if (g0 == 2) return score(1, tb);
        return score(0, tb);
    }

    private static long score(int cat, int... ranks) {
        long s = (long) cat << 20;
        for (int i = 0; i < 5; i++) s |= (long) (i < ranks.length ? ranks[i] : 0) << (16 - 4 * i);
        return s;
    }
}

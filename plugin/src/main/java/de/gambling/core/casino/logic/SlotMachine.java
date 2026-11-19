package de.gambling.core.casino.logic;

import java.util.Random;

/**
 * 3-Walzen-Slot. Drei gleiche -> großer Gewinn, zwei gleiche -> kleiner Gewinn.
 * Theoretische Auszahlungsquote ~94,6% (siehe Test).
 */
public final class SlotMachine {

    public enum Symbol {
        COAL(30, 5, 0), IRON(25, 8, 1), GOLD(20, 15, 1), EMERALD(12, 40, 1.5), DIAMOND(8, 100, 3), STAR(5, 500, 5);

        public final int weight;
        public final double triple;
        public final double pair;

        Symbol(int weight, double triple, double pair) {
            this.weight = weight;
            this.triple = triple;
            this.pair = pair;
        }
    }

    private static final int TOTAL;
    static {
        int t = 0;
        for (Symbol s : Symbol.values()) t += s.weight;
        TOTAL = t;
    }

    public static Symbol roll(Random r) {
        int x = r.nextInt(TOTAL);
        for (Symbol s : Symbol.values()) {
            x -= s.weight;
            if (x < 0) return s;
        }
        return Symbol.COAL;
    }

    public static double multiplier(Symbol a, Symbol b, Symbol c) {
        if (a == b && b == c) return a.triple;
        if (a == b || a == c) return a.pair;
        if (b == c) return b.pair;
        return 0;
    }

    public static long payout(Symbol a, Symbol b, Symbol c, long bet) {
        return (long) Math.floor(bet * multiplier(a, b, c));
    }

    public static double theoreticalRtp() {
        double rtp = 0;
        for (Symbol s : Symbol.values()) {
            double p = (double) s.weight / TOTAL;
            rtp += p * p * p * s.triple + 3 * p * p * (1 - p) * s.pair;
        }
        return rtp;
    }
}

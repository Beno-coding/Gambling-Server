package de.gambling.core.casino.logic;

import java.util.Random;
import java.util.Set;

/** Europäisches Roulette (eine Null). */
public final class Roulette {

    public static final int[] WHEEL = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5,
            24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
    private static final Set<Integer> RED = Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);

    public enum Color { RED, BLACK, GREEN }

    public enum BetType {
        RED("Rot", 2), BLACK("Schwarz", 2), EVEN("Gerade", 2), ODD("Ungerade", 2),
        LOW("1-18", 2), HIGH("19-36", 2),
        DOZEN1("1-12", 3), DOZEN2("13-24", 3), DOZEN3("25-36", 3),
        COLUMN1("1. Reihe", 3), COLUMN2("2. Reihe", 3), COLUMN3("3. Reihe", 3),
        STRAIGHT("Zahl", 36);

        public final String label;
        /** Gesamtauszahlung als Vielfaches des Einsatzes. */
        public final int multiplier;

        BetType(String label, int multiplier) {
            this.label = label;
            this.multiplier = multiplier;
        }
    }

    public record Bet(BetType type, int number) {
        public static Bet of(BetType t) { return new Bet(t, -1); }
        public static Bet number(int n) {
            if (n < 0 || n > 36) throw new IllegalArgumentException("0-36");
            return new Bet(BetType.STRAIGHT, n);
        }
        public String label() { return type == BetType.STRAIGHT ? "Zahl " + number : type.label; }
    }

    public static Color color(int n) {
        if (n == 0) return Color.GREEN;
        return RED.contains(n) ? Color.RED : Color.BLACK;
    }

    public static boolean wins(Bet bet, int n) {
        if (bet.type() == BetType.STRAIGHT) return bet.number() == n;
        if (n == 0) return false;
        return switch (bet.type()) {
            case RED -> color(n) == Color.RED;
            case BLACK -> color(n) == Color.BLACK;
            case EVEN -> n % 2 == 0;
            case ODD -> n % 2 == 1;
            case LOW -> n <= 18;
            case HIGH -> n >= 19;
            case DOZEN1 -> n <= 12;
            case DOZEN2 -> n >= 13 && n <= 24;
            case DOZEN3 -> n >= 25;
            case COLUMN1 -> n % 3 == 1;
            case COLUMN2 -> n % 3 == 2;
            case COLUMN3 -> n % 3 == 0;
            case STRAIGHT -> false;
        };
    }

    public static long payout(Bet bet, int n, long amount) {
        return wins(bet, n) ? amount * bet.type().multiplier : 0;
    }

    /** Index auf dem Rad (für die Animation). */
    public static int spinIndex(Random r) {
        return r.nextInt(WHEEL.length);
    }
}

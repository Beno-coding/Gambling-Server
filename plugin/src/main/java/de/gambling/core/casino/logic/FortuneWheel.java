package de.gambling.core.casino.logic;

import java.util.Random;

/**
 * Glücksrad mit 26 Feldern. Wert = Gesamtauszahlung (2 = doppelt zurück), 0 = Haus gewinnt alles.
 * Jede Wette hat dieselbe Quote: Anzahl * Wert = 24 -> 24/26 ≈ 92,3 %.
 */
public final class FortuneWheel {

    public static final int[] SEGMENTS = {24, 2, 4, 2, 8, 2, 4, 2, 12, 2, 0, 2, 4, 2, 8, 2, 4, 2, 12, 2, 0, 2, 4, 2, 8, 4};
    public static final int[] BET_VALUES = {2, 4, 8, 12, 24};

    private FortuneWheel() {}

    public static int spin(Random r) {
        return r.nextInt(SEGMENTS.length);
    }

    public static long payout(int betValue, int segmentIndex, long stake) {
        return SEGMENTS[segmentIndex] == betValue ? stake * betValue : 0;
    }

    public static int count(int value) {
        int n = 0;
        for (int s : SEGMENTS) if (s == value) n++;
        return n;
    }
}

package de.gambling.core.casino.logic;

import java.util.Random;

/**
 * Crash: Der Multiplikator steigt exponentiell, bis er am zufälligen Crash-Punkt explodiert.
 * P(Crash-Punkt >= m) = RTP / m  ->  jede Ausstiegsstrategie hat dieselbe Quote (RTP).
 */
public final class Crash {

    public static final double RTP = 0.96;
    public static final double MAX = 100.0;
    /** Wachstum pro Sekunde: 2x nach ~7 s, 10x nach ~23 s. */
    public static final double SPEED = 0.10;

    private Crash() {}

    public static double crashPoint(Random r) {
        double u = r.nextDouble();
        double m = RTP / (1 - u);
        if (m < 1.0) return 1.0;
        return Math.min(MAX, Math.floor(m * 100) / 100.0);
    }

    public static double multiplierAt(double seconds) {
        return Math.floor(Math.exp(SPEED * seconds) * 100) / 100.0;
    }

    public static long payout(long stake, double cashOutAt) {
        return (long) Math.floor(stake * cashOutAt);
    }
}

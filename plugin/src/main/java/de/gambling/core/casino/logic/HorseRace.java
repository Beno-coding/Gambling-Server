package de.gambling.core.casino.logic;

import java.util.*;

/**
 * Pferderennen-Logik: jedes Rennen bekommt jedes Pferd eine Siegwahrscheinlichkeit ("Form").
 * Quote = RTP / Wahrscheinlichkeit (abgerundet auf 0,1). Der Sieger wird nach diesen Wahrscheinlichkeiten gezogen,
 * die restliche Reihenfolge ebenfalls gewichtet.
 */
public final class HorseRace {

    public static final double RTP = 0.92;
    public static final String[] NAMES = {"Blitz", "Goldmähne", "Donner", "Glückspilz", "Schattenfell", "Jackpot"};

    private final double[] prob;
    private final double[] odds;

    public HorseRace(Random r, int horses) {
        prob = new double[horses];
        double sum = 0;
        for (int i = 0; i < horses; i++) {
            prob[i] = 0.4 + r.nextDouble() * 1.6; // Form 0,4–2,0
            sum += prob[i];
        }
        odds = new double[horses];
        for (int i = 0; i < horses; i++) {
            prob[i] /= sum;
            odds[i] = Math.max(1.1, Math.floor(RTP / prob[i] * 10) / 10.0);
        }
    }

    public double odds(int horse) { return odds[horse]; }
    public double probability(int horse) { return prob[horse]; }
    public int horses() { return prob.length; }

    /** Zieleinlauf: Index 0 = Sieger. */
    public int[] run(Random r) {
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < prob.length; i++) left.add(i);
        int[] order = new int[prob.length];
        for (int place = 0; place < order.length; place++) {
            double total = 0;
            for (int h : left) total += prob[h];
            double x = r.nextDouble() * total;
            int pick = left.get(left.size() - 1);
            for (int h : left) {
                x -= prob[h];
                if (x < 0) { pick = h; break; }
            }
            order[place] = pick;
            left.remove((Integer) pick);
        }
        return order;
    }

    public long payout(int betHorse, int winner, long stake) {
        return betHorse == winner ? (long) Math.floor(stake * odds[betHorse]) : 0;
    }
}

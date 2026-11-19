package de.gambling.core.casino.logic;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class LogicTest {

    static Card c(int rank) { return new Card(rank, 0); }

    @Test
    void handValues() {
        BlackjackHand h = new BlackjackHand();
        h.add(c(1)); h.add(c(13));
        assertEquals(21, h.value());
        assertTrue(h.blackjack());
        h.add(c(5));
        assertEquals(16, h.value());
        assertFalse(h.soft());
        BlackjackHand aa = new BlackjackHand();
        aa.add(c(1)); aa.add(c(1));
        assertEquals(12, aa.value());
        assertTrue(aa.soft());
    }

    @Test
    void blackjackPaysThreeToTwo() {
        // Reihenfolge: Spieler, Dealer, Spieler, Dealer
        Shoe s = Shoe.stacked(List.of(c(1), c(9), c(13), c(8)));
        BlackjackRound r = new BlackjackRound(s, 100);
        assertEquals(BlackjackRound.State.FINISHED, r.state());
        assertEquals(BlackjackRound.Outcome.BLACKJACK, r.outcome());
        assertEquals(250, r.payout());
    }

    @Test
    void dealerDrawsTo17AndBusts() {
        // Spieler 10+8=18, Dealer 10+6=16, zieht 10 -> 26 bust
        Shoe s = Shoe.stacked(List.of(c(10), c(10), c(8), c(6), c(12)));
        BlackjackRound r = new BlackjackRound(s, 100);
        r.stand();
        assertEquals(BlackjackRound.Outcome.WIN, r.outcome());
        assertEquals(200, r.payout());
        assertTrue(r.dealer().bust());
    }

    @Test
    void playerBustLoses() {
        Shoe s = Shoe.stacked(List.of(c(10), c(10), c(6), c(7), c(9)));
        BlackjackRound r = new BlackjackRound(s, 100);
        r.hit();
        assertEquals(BlackjackRound.Outcome.LOSE, r.outcome());
        assertEquals(0, r.payout());
        assertEquals(2, r.dealer().size(), "Dealer zieht nicht, wenn Spieler überkauft");
    }

    @Test
    void doubleDown() {
        Shoe s = Shoe.stacked(List.of(c(5), c(10), c(6), c(7), c(10), c(10)));
        BlackjackRound r = new BlackjackRound(s, 100);
        assertTrue(r.canDouble());
        r.doubleDown(); // Spieler 21, Dealer 17 + ... 17 steht
        assertEquals(200, r.bet());
        assertEquals(BlackjackRound.Outcome.WIN, r.outcome());
        assertEquals(400, r.payout());
    }

    @Test
    void pushOnEqual() {
        Shoe s = Shoe.stacked(List.of(c(10), c(10), c(8), c(8)));
        BlackjackRound r = new BlackjackRound(s, 100);
        r.stand();
        assertEquals(BlackjackRound.Outcome.PUSH, r.outcome());
        assertEquals(100, r.payout());
    }

    @Test
    void baccaratNatural() {
        // Spieler 4+5=9 natural, Bank 10+3=3
        Shoe s = Shoe.stacked(List.of(c(4), c(10), c(5), c(3)));
        BaccaratRound r = new BaccaratRound(s);
        assertEquals(BaccaratRound.Side.PLAYER, r.result());
        assertEquals(2, r.player().size());
        assertEquals(2, r.banker().size());
        assertEquals(200, r.payout(BaccaratRound.Side.PLAYER, 100));
        assertEquals(0, r.payout(BaccaratRound.Side.BANKER, 100));
    }

    @Test
    void baccaratTableau() {
        // Spieler 2+3=5 zieht (8) -> 3; Bank 1+2=3, p3=8 -> Bank steht -> 3:3 Tie
        Shoe s = Shoe.stacked(List.of(c(2), c(1), c(3), c(2), c(8)));
        BaccaratRound r = new BaccaratRound(s);
        assertEquals(3, r.player().size());
        assertEquals(2, r.banker().size());
        assertEquals(BaccaratRound.Side.TIE, r.result());
        assertEquals(900, r.payout(BaccaratRound.Side.TIE, 100));
        assertEquals(100, r.payout(BaccaratRound.Side.BANKER, 100));
    }

    @Test
    void baccaratBankerCommission() {
        // Spieler 10+6=6 steht, Bank 4+3=7 steht -> Bank gewinnt
        Shoe s = Shoe.stacked(List.of(c(10), c(4), c(6), c(3)));
        BaccaratRound r = new BaccaratRound(s);
        assertEquals(BaccaratRound.Side.BANKER, r.result());
        assertEquals(195, r.payout(BaccaratRound.Side.BANKER, 100));
    }

    @Test
    void roulette() {
        assertEquals(37, Roulette.WHEEL.length);
        assertEquals(Roulette.Color.GREEN, Roulette.color(0));
        assertEquals(Roulette.Color.RED, Roulette.color(32));
        assertEquals(Roulette.Color.BLACK, Roulette.color(15));
        assertEquals(200, Roulette.payout(Roulette.Bet.of(Roulette.BetType.RED), 1, 100));
        assertEquals(0, Roulette.payout(Roulette.Bet.of(Roulette.BetType.RED), 0, 100));
        assertEquals(3600, Roulette.payout(Roulette.Bet.number(17), 17, 100));
        assertEquals(300, Roulette.payout(Roulette.Bet.of(Roulette.BetType.COLUMN3), 36, 100));
        // Hausvorteil: jede Wette hat erwarteten Rückfluss 36/37
        for (Roulette.BetType t : Roulette.BetType.values()) {
            Roulette.Bet b = t == Roulette.BetType.STRAIGHT ? Roulette.Bet.number(7) : Roulette.Bet.of(t);
            long sum = 0;
            for (int n = 0; n <= 36; n++) sum += Roulette.payout(b, n, 1);
            assertEquals(36, sum, t.name());
        }
    }

    @Test
    void slotsRtpReasonable() {
        double rtp = SlotMachine.theoreticalRtp();
        assertTrue(rtp > 0.90 && rtp < 0.98, "RTP=" + rtp);
        // Simulation stimmt grob mit Theorie überein
        Random r = new Random(42);
        long in = 0, out = 0;
        for (int i = 0; i < 300_000; i++) {
            in += 100;
            out += SlotMachine.payout(SlotMachine.roll(r), SlotMachine.roll(r), SlotMachine.roll(r), 100);
        }
        assertEquals(rtp, (double) out / in, 0.03);
    }

    @Test
    void shoeHas52PerDeck() {
        Shoe s = new Shoe(6, new Random(1));
        assertEquals(312, s.remaining());
    }

    @Test
    void fortuneWheelEqualEdge() {
        assertEquals(26, FortuneWheel.SEGMENTS.length);
        for (int v : FortuneWheel.BET_VALUES) {
            assertEquals(24, FortuneWheel.count(v) * v, "Feld " + v);
            long sum = 0;
            for (int i = 0; i < 26; i++) sum += FortuneWheel.payout(v, i, 1);
            assertEquals(24, sum);
        }
        assertEquals(2, FortuneWheel.count(0));
    }

    @Test
    void crashDistribution() {
        Random r = new Random(7);
        int n = 400_000;
        int above2 = 0, above10 = 0, instant = 0;
        for (int i = 0; i < n; i++) {
            double m = Crash.crashPoint(r);
            assertTrue(m >= 1.0 && m <= Crash.MAX);
            if (m >= 2) above2++;
            if (m >= 10) above10++;
            if (m == 1.0) instant++;
        }
        assertEquals(0.48, above2 / (double) n, 0.01);
        assertEquals(0.096, above10 / (double) n, 0.005);
        assertEquals(1 - 0.96 / 1.01, instant / (double) n, 0.003); // 1,00x inkl. abgerundeter Werte bis 1,0099
        assertEquals(1.0, Crash.multiplierAt(0), 1e-9);
        assertTrue(Crash.multiplierAt(7) >= 2.0 && Crash.multiplierAt(7) < 2.1);
    }

    @Test
    void horseRaceFairOdds() {
        Random r = new Random(11);
        HorseRace race = new HorseRace(r, 6);
        double ps = 0;
        for (int i = 0; i < 6; i++) {
            ps += race.probability(i);
            // erwartete Rückzahlung pro Pferd <= RTP (abgerundete Quoten), aber nicht absurd niedrig
            double ev = race.probability(i) * race.odds(i);
            assertTrue(ev <= HorseRace.RTP + 1e-9 || race.odds(i) == 1.1, "EV " + ev);
            assertTrue(ev > 0.85, "EV " + ev);
        }
        assertEquals(1.0, ps, 1e-9);
        int[] wins = new int[6];
        int n = 100_000;
        for (int k = 0; k < n; k++) {
            int[] order = race.run(r);
            assertEquals(6, java.util.Arrays.stream(order).distinct().count());
            wins[order[0]]++;
        }
        for (int i = 0; i < 6; i++) assertEquals(race.probability(i), wins[i] / (double) n, 0.01);
    }
}

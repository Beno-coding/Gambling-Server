package de.gambling.core.casino.logic;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PokerTest {

    /** "As" "Td" "7h" ... */
    static Card c(String s) {
        String r = s.substring(0, s.length() - 1);
        int rank = switch (r) {
            case "A" -> 1; case "K" -> 13; case "Q" -> 12; case "J" -> 11; case "T" -> 10;
            default -> Integer.parseInt(r);
        };
        int suit = "shdc".indexOf(s.charAt(s.length() - 1));
        return new Card(rank, suit);
    }

    static List<Card> cards(String... s) {
        List<Card> l = new ArrayList<>();
        for (String x : s) l.add(c(x));
        return l;
    }

    static long score(String... s) {
        return HandEvaluator.best(cards(s));
    }

    @Test
    void categories() {
        assertEquals("Royal Flush", HandEvaluator.name(score("As", "Ks", "Qs", "Js", "Ts", "2d", "3c")));
        assertEquals("Straight Flush", HandEvaluator.name(score("9h", "8h", "7h", "6h", "5h", "Ad", "Kc")));
        assertEquals("Vierling", HandEvaluator.name(score("7s", "7h", "7d", "7c", "2s", "3d", "9c")));
        assertEquals("Full House", HandEvaluator.name(score("Ks", "Kh", "Kd", "2c", "2s", "3d", "9c")));
        assertEquals("Flush", HandEvaluator.name(score("2h", "9h", "Jh", "4h", "6h", "Ad", "Kc")));
        assertEquals("Straße", HandEvaluator.name(score("As", "2h", "3d", "4c", "5s", "9d", "Kc")));
        assertEquals("Drilling", HandEvaluator.name(score("Qs", "Qh", "Qd", "4c", "5s", "9d", "Kc")));
        assertEquals("Zwei Paare", HandEvaluator.name(score("Qs", "Qh", "4d", "4c", "5s", "9d", "Kc")));
        assertEquals("Ein Paar", HandEvaluator.name(score("Qs", "Qh", "2d", "4c", "5s", "9d", "Kc")));
        assertEquals("Höchste Karte", HandEvaluator.name(score("As", "Qh", "2d", "4c", "5s", "9d", "Kc")));
    }

    @Test
    void comparisons() {
        // Wheel ist die niedrigste Straße
        assertTrue(score("6s", "2h", "3d", "4c", "5s") > score("As", "2h", "3d", "4c", "5s"));
        // Kicker zählt
        assertTrue(score("As", "Ah", "Kd", "4c", "5s") > score("As", "Ah", "Qd", "4c", "5s"));
        // Zwei Paare: höheres Paar zuerst
        assertTrue(score("Ks", "Kh", "2d", "2c", "5s") > score("Qs", "Qh", "Jd", "Jc", "As"));
        // Full House: Drilling entscheidet
        assertTrue(score("3s", "3h", "3d", "2c", "2s") > score("2s", "2h", "2d", "Ac", "As"));
        // gleiche Hand = gleicher Score
        assertEquals(score("As", "Kh", "Qd", "Jc", "9s"), score("Ad", "Ks", "Qh", "Jd", "9c"));
    }

    static List<PokerEngine.Player> players(long... stacks) {
        List<PokerEngine.Player> l = new ArrayList<>();
        for (int i = 0; i < stacks.length; i++) l.add(new PokerEngine.Player("P" + i, stacks[i]));
        return l;
    }

    @Test
    void headsUpFoldPreflop() {
        var ps = players(1000, 1000);
        PokerEngine e = new PokerEngine(ps, 0, 10, 20, new Shoe(1, new Random(1)));
        e.start();
        // Heads-up: Button (P0) ist Small Blind und handelt zuerst
        assertEquals("P0", e.current().id);
        assertTrue(e.act("P0", PokerEngine.Action.FOLD, 0));
        assertTrue(e.finished());
        assertEquals(990, ps.get(0).stack);
        assertEquals(1010, ps.get(1).stack);
    }

    @Test
    void checkDownToShowdownConservesChips() {
        var ps = players(1000, 1000, 1000);
        PokerEngine e = new PokerEngine(ps, 0, 10, 20, new Shoe(1, new Random(5)));
        e.start();
        int guard = 0;
        while (!e.finished() && guard++ < 50) {
            var p = e.current();
            e.act(p.id, e.canCheck(p) ? PokerEngine.Action.CHECK : PokerEngine.Action.CALL, 0);
        }
        assertTrue(e.finished());
        assertEquals(5, e.board().size());
        assertEquals(3000, ps.stream().mapToLong(p -> p.stack).sum());
        assertEquals(60, ps.stream().mapToLong(p -> p.won).sum());
    }

    @Test
    void bigBlindGetsOption() {
        var ps = players(1000, 1000, 1000);
        PokerEngine e = new PokerEngine(ps, 0, 10, 20, new Shoe(1, new Random(2)));
        e.start();
        // UTG = P0 (Button bei 3 Spielern: SB=P1, BB=P2, erster = P0)
        assertEquals("P0", e.current().id);
        e.act("P0", PokerEngine.Action.CALL, 0);
        e.act("P1", PokerEngine.Action.CALL, 0);
        assertEquals("P2", e.current().id, "Big Blind darf noch erhöhen");
        assertEquals(PokerEngine.Street.PREFLOP, e.street());
        e.act("P2", PokerEngine.Action.CHECK, 0);
        assertEquals(PokerEngine.Street.FLOP, e.street());
        assertEquals("P1", e.current().id, "nach dem Flop beginnt links vom Button");
    }

    @Test
    void sidePots() {
        // P0 all-in 100, P1 all-in 300, P2 deckt alles
        var ps = players(100, 300, 1000);
        PokerEngine e = new PokerEngine(ps, 2, 10, 20, Shoe.stacked(cards(
                // Löcher: Reihenfolge ab links vom Button (P0, P1, P2), zwei Runden
                "As", "Ks", "2c", "Ah", "Kh", "7d",
                // Board
                "Ad", "Kd", "3s", "8h", "9c")));
        e.start();
        // Button = P2, SB = P0, BB = P1, erster = P2
        assertEquals("P2", e.current().id);
        assertTrue(e.act("P2", PokerEngine.Action.RAISE, 300));
        assertTrue(e.act("P0", PokerEngine.Action.ALLIN, 0));
        assertTrue(e.act("P1", PokerEngine.Action.ALLIN, 0));
        assertTrue(e.finished());
        // P0: AA + A = Drilling Asse (bestes), P1: KK+K = Drilling Könige, P2: 2,7 + Board = Paar
        assertEquals(300, ps.get(0).won, "Hauptpot 3x100");
        assertEquals(400, ps.get(1).won, "Sidepot 2x200");
        assertEquals(700, ps.get(2).stack, "P2 hat 300 eingesetzt und nichts gewonnen");
        assertEquals(1400, ps.stream().mapToLong(p -> p.stack).sum());
    }

    @Test
    void illegalActionsRejected() {
        var ps = players(1000, 1000);
        PokerEngine e = new PokerEngine(ps, 0, 10, 20, new Shoe(1, new Random(3)));
        e.start();
        assertFalse(e.act("P1", PokerEngine.Action.CHECK, 0), "nicht am Zug");
        assertFalse(e.act("P0", PokerEngine.Action.CHECK, 0), "SB muss callen");
        assertFalse(e.act("P0", PokerEngine.Action.RAISE, 25), "zu kleiner Raise");
        assertTrue(e.act("P0", PokerEngine.Action.RAISE, 40));
    }

    @Test
    void randomSimulationConservesChips() {
        Random r = new Random(42);
        for (int hand = 0; hand < 3000; hand++) {
            int n = 2 + r.nextInt(5);
            long[] stacks = new long[n];
            long sum = 0;
            for (int i = 0; i < n; i++) { stacks[i] = 20 + r.nextInt(2000); sum += stacks[i]; }
            var ps = players(stacks);
            PokerEngine e = new PokerEngine(ps, r.nextInt(n), 10, 20, new Shoe(1, r));
            e.start();
            int guard = 0;
            while (!e.finished()) {
                assertTrue(guard++ < 500, "Endlosschleife");
                var p = e.current();
                int a = r.nextInt(10);
                boolean ok;
                if (a == 0) ok = e.act(p.id, PokerEngine.Action.FOLD, 0);
                else if (a <= 5) ok = e.act(p.id, e.canCheck(p) ? PokerEngine.Action.CHECK : PokerEngine.Action.CALL, 0);
                else if (a <= 8) {
                    long to = Math.min(e.maxRaiseTo(p), e.minRaiseTo() + r.nextInt(200));
                    ok = e.act(p.id, PokerEngine.Action.RAISE, to);
                } else ok = e.act(p.id, PokerEngine.Action.ALLIN, 0);
                if (!ok) assertTrue(e.act(p.id, PokerEngine.Action.FOLD, 0));
            }
            long after = 0;
            for (var p : ps) {
                assertTrue(p.stack >= 0);
                after += p.stack;
            }
            assertEquals(sum, after, "Chips verschwunden in Hand " + hand);
        }
    }
}

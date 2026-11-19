package de.gambling.core.casino.logic;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MultiBlackjackTest {

    static Card c(int rank) { return new Card(rank, 0); }

    @Test
    void twoPlayersSharedDealer() {
        // Austeilreihenfolge: A, B, Dealer, A, B, Dealer, dann Nachziehen
        Shoe s = Shoe.stacked(List.of(c(10), c(5), c(10), c(8), c(6), c(6), /* B zieht */ c(9), /* Dealer zieht */ c(10)));
        MultiBlackjack g = new MultiBlackjack(s);
        g.addPlayer("A", 100);
        g.addPlayer("B", 50);
        g.deal();
        assertEquals("A", g.current().id);
        g.stand("A");                        // A: 18
        assertEquals("B", g.current().id);
        g.hit("B");                          // B: 5+6+9 = 20
        g.stand("B");
        assertNull(g.current());
        assertTrue(g.dealerDone());
        assertEquals(26, g.dealer().value(), "Dealer 16 zieht 10 -> bust");
        assertEquals(200, g.hand("A").payout());
        assertEquals(100, g.hand("B").payout());
    }

    @Test
    void bustedPlayerSkipsAndDealerStillPlaysForOthers() {
        Shoe s = Shoe.stacked(List.of(c(10), c(10), c(10), c(6), c(9), c(7), /* A zieht */ c(10)));
        MultiBlackjack g = new MultiBlackjack(s);
        g.addPlayer("A", 100);
        g.addPlayer("B", 100);
        g.deal();
        g.hit("A");                          // A: 16 + 10 = 26 bust -> automatisch weiter
        assertEquals("B", g.current().id);
        g.stand("B");                        // B: 19, Dealer 17 steht
        assertEquals(MultiBlackjack.Outcome.LOSE, g.hand("A").outcome);
        assertEquals(MultiBlackjack.Outcome.WIN, g.hand("B").outcome);
    }

    @Test
    void dealerBlackjackEndsRoundImmediately() {
        Shoe s = Shoe.stacked(List.of(c(1), c(1), c(13), c(10))); // A: A,K  Dealer: A,10
        MultiBlackjack g = new MultiBlackjack(s);
        g.addPlayer("A", 100);
        g.deal();
        assertTrue(g.dealerDone());
        assertNull(g.current());
        // A: A+K = Blackjack, Dealer: A+10 = Blackjack -> Push
        assertEquals(MultiBlackjack.Outcome.PUSH, g.hand("A").outcome);
        assertEquals(100, g.hand("A").payout());
    }

    @Test
    void doubleAndForceStand() {
        Shoe s = Shoe.stacked(List.of(c(5), c(10), c(10), c(6), c(7), c(7), /* A double */ c(10))); // A 11, B 17, Dealer 17
        MultiBlackjack g = new MultiBlackjack(s);
        g.addPlayer("A", 100);
        g.addPlayer("B", 100);
        g.deal();
        assertTrue(g.canDouble("A"));
        g.doubleDown("A");                   // A: 5+6+10 = 21, Einsatz 200
        assertEquals(200, g.hand("A").bet);
        g.forceStand("B");                   // B geht (17)
        assertTrue(g.dealerDone());          // Dealer 17 steht
        assertEquals(400, g.hand("A").payout());
        assertEquals(100, g.hand("B").payout(), "17 gegen 17 = Push");
    }

    @Test
    void notYourTurnRejected() {
        MultiBlackjack g = new MultiBlackjack(new Shoe(6, new Random(3)));
        g.addPlayer("A", 10);
        g.addPlayer("B", 10);
        g.deal();
        if (g.current() != null && g.current().id.equals("A")) assertThrows(IllegalStateException.class, () -> g.hit("B"));
    }

    @Test
    void randomRoundsAlwaysFinish() {
        Random r = new Random(9);
        for (int k = 0; k < 2000; k++) {
            MultiBlackjack g = new MultiBlackjack(new Shoe(6, r));
            int n = 1 + r.nextInt(3);
            for (int i = 0; i < n; i++) g.addPlayer("P" + i, 10);
            g.deal();
            int guard = 0;
            while (g.current() != null) {
                assertTrue(guard++ < 50);
                var h = g.current();
                if (r.nextBoolean()) g.hit(h.id); else g.stand(h.id);
            }
            assertTrue(g.dealerDone());
            for (var h : g.hands()) assertNotNull(h.outcome);
        }
    }
}

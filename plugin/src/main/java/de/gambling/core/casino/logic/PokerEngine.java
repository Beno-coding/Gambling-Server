package de.gambling.core.casino.logic;

import java.util.*;

/**
 * Texas Hold'em No-Limit für 2–6 Spieler – reine Logik ohne Minecraft.
 * Setzrunden, Blinds, All-in und Side-Pots. Die Oberfläche fragt den Zustand ab und ruft {@link #act} auf.
 */
public final class PokerEngine {

    public enum Street { PREFLOP, FLOP, TURN, RIVER, SHOWDOWN }
    public enum Action { FOLD, CHECK, CALL, RAISE, ALLIN }

    public static final class Player {
        public final String id;
        public long stack;
        public final List<Card> hole = new ArrayList<>(2);
        public long bet;        // in dieser Setzrunde
        public long total;      // in dieser Hand insgesamt
        public boolean folded, allIn, acted;
        public String lastAction = "";
        public long won;        // Gewinn aus dieser Hand (nach dem Ende)
        public long handScore = -1;

        public Player(String id, long stack) {
            this.id = id;
            this.stack = stack;
        }

        public boolean active() { return !folded && !allIn; }
    }

    private final List<Player> players;
    private final Shoe deck;
    private final long smallBlind, bigBlind;
    private final int button;
    private final List<Card> board = new ArrayList<>();
    private final List<String> log = new ArrayList<>();
    private Street street = Street.PREFLOP;
    private int toAct = -1;
    private long currentBet, minRaise;
    private boolean finished;

    /** players in Sitzreihenfolge; button = Index des Dealers. */
    public PokerEngine(List<Player> players, int button, long smallBlind, long bigBlind, Shoe deck) {
        if (players.size() < 2) throw new IllegalArgumentException("mind. 2 Spieler");
        this.players = players;
        this.button = button % players.size();
        this.smallBlind = smallBlind;
        this.bigBlind = bigBlind;
        this.deck = deck;
    }

    public void start() {
        int n = players.size();
        int sb = n == 2 ? button : (button + 1) % n;
        int bb = (sb + 1) % n;
        post(players.get(sb), smallBlind, "Small Blind");
        post(players.get(bb), bigBlind, "Big Blind");
        currentBet = bigBlind;
        minRaise = bigBlind;
        for (int r = 0; r < 2; r++)
            for (int i = 1; i <= n; i++) players.get((button + i) % n).hole.add(deck.draw());
        toAct = nextActive(bb);
        if (toAct < 0 || onlyOneCanAct()) runOutAndShowdown();
    }

    private void post(Player p, long amount, String what) {
        long a = Math.min(amount, p.stack);
        p.stack -= a;
        p.bet += a;
        p.total += a;
        if (p.stack == 0) p.allIn = true;
        p.lastAction = what + " " + a;
        log.add(p.id + ": " + what + " " + a);
    }

    // ------------------------------------------------------------------ Abfragen

    public List<Player> players() { return players; }
    public List<Card> board() { return board; }
    public Street street() { return street; }
    public boolean finished() { return finished; }
    public long currentBet() { return currentBet; }
    public long bigBlind() { return bigBlind; }
    public int button() { return button; }
    public List<String> log() { return log; }

    public Player current() {
        return finished || toAct < 0 ? null : players.get(toAct);
    }

    public long pot() {
        long s = 0;
        for (Player p : players) s += p.total;
        return s;
    }

    public long toCall(Player p) {
        return Math.min(currentBet - p.bet, p.stack);
    }

    public boolean canCheck(Player p) {
        return p.bet >= currentBet;
    }

    /** Kleinster erlaubter "Erhöhen auf"-Betrag. */
    public long minRaiseTo() {
        return currentBet + minRaise;
    }

    /** Größter möglicher Gesamteinsatz dieser Runde (All-in). */
    public long maxRaiseTo(Player p) {
        return p.bet + p.stack;
    }

    public Player find(String id) {
        for (Player p : players) if (p.id.equals(id)) return p;
        return null;
    }

    /** Spieler verlässt den Tisch mitten in der Hand: zählt als Fold (auch außerhalb seines Zuges). */
    public void forceFold(String id) {
        Player p = find(id);
        if (p == null || p.folded || finished) return;
        if (current() == p) {
            act(id, Action.FOLD, 0);
            return;
        }
        p.folded = true;
        p.lastAction = "Fold";
        log.add(p.id + ": Fold (aufgestanden)");
        if (notFolded() == 1) advance();
        else if (current() == null || !current().active()) advance();
    }

    // ------------------------------------------------------------------ Aktionen

    /**
     * Führt eine Aktion des aktuellen Spielers aus. Bei RAISE ist amount der neue Gesamteinsatz dieser Runde.
     * @return false, wenn die Aktion nicht erlaubt ist
     */
    public boolean act(String id, Action action, long amount) {
        Player p = current();
        if (p == null || !p.id.equals(id)) return false;
        switch (action) {
            case FOLD -> {
                p.folded = true;
                p.lastAction = "Fold";
            }
            case CHECK -> {
                if (!canCheck(p)) return false;
                p.lastAction = "Check";
            }
            case CALL -> {
                long c = toCall(p);
                if (c <= 0) {
                    p.lastAction = "Check";
                } else {
                    pay(p, c);
                    p.lastAction = p.allIn ? "All-in " + p.bet : "Call " + p.bet;
                }
            }
            case RAISE, ALLIN -> {
                long to = action == Action.ALLIN ? maxRaiseTo(p) : amount;
                if (to > maxRaiseTo(p)) return false;
                if (to <= currentBet) {
                    // "Raise" kleiner als der aktuelle Einsatz ist nur als All-in-Call erlaubt
                    if (to != maxRaiseTo(p)) return false;
                    pay(p, to - p.bet);
                    p.lastAction = "All-in " + p.bet;
                    break;
                }
                if (to < minRaiseTo() && to != maxRaiseTo(p)) return false;
                long raiseBy = to - currentBet;
                pay(p, to - p.bet);
                if (raiseBy >= minRaise) minRaise = raiseBy;
                currentBet = to;
                for (Player o : players) if (o != p) o.acted = false;
                p.lastAction = (p.allIn ? "All-in " : "Erhöht auf ") + to;
            }
        }
        p.acted = true;
        log.add(p.id + ": " + p.lastAction);
        advance();
        return true;
    }

    private void pay(Player p, long amount) {
        long a = Math.min(amount, p.stack);
        p.stack -= a;
        p.bet += a;
        p.total += a;
        if (p.stack == 0) p.allIn = true;
    }

    // ------------------------------------------------------------------ Ablauf

    private int notFolded() {
        int n = 0;
        for (Player p : players) if (!p.folded) n++;
        return n;
    }

    private boolean roundComplete() {
        for (Player p : players) {
            if (!p.active()) continue;
            if (!p.acted || p.bet < currentBet) return false;
        }
        return true;
    }

    /** Höchstens ein Spieler kann noch setzen und muss nichts mehr callen -> Board durchlaufen lassen. */
    private boolean onlyOneCanAct() {
        int canAct = 0;
        for (Player p : players) if (p.active()) canAct++;
        if (canAct == 0) return true;
        if (canAct == 1) {
            for (Player p : players) if (p.active() && p.bet < currentBet) return false;
            return true;
        }
        return false;
    }

    private int nextActive(int from) {
        int n = players.size();
        for (int i = 1; i <= n; i++) {
            int idx = (from + i) % n;
            if (players.get(idx).active()) return idx;
        }
        return -1;
    }

    private void advance() {
        if (notFolded() == 1) {
            Player w = null;
            for (Player p : players) if (!p.folded) w = p;
            w.won = pot();
            w.stack += w.won;
            log.add(w.id + " gewinnt " + w.won + " (alle anderen gepasst)");
            street = Street.SHOWDOWN;
            finished = true;
            toAct = -1;
            return;
        }
        if (roundComplete()) {
            if (onlyOneCanAct() || street == Street.RIVER) {
                runOutAndShowdown();
                return;
            }
            nextStreet();
            return;
        }
        toAct = nextActive(toAct);
    }

    private void nextStreet() {
        for (Player p : players) {
            p.bet = 0;
            p.acted = false;
        }
        currentBet = 0;
        minRaise = bigBlind;
        switch (street) {
            case PREFLOP -> { street = Street.FLOP; for (int i = 0; i < 3; i++) board.add(deck.draw()); }
            case FLOP -> { street = Street.TURN; board.add(deck.draw()); }
            case TURN -> { street = Street.RIVER; board.add(deck.draw()); }
            default -> {}
        }
        toAct = nextActive(button);
        if (toAct < 0 || onlyOneCanAct()) runOutAndShowdown();
    }

    private void runOutAndShowdown() {
        while (board.size() < 5) board.add(deck.draw());
        street = Street.SHOWDOWN;
        toAct = -1;
        for (Player p : players) {
            if (p.folded) continue;
            List<Card> all = new ArrayList<>(p.hole);
            all.addAll(board);
            p.handScore = HandEvaluator.best(all);
        }
        distribute();
        finished = true;
    }

    /** Verteilt Haupt- und Side-Pots. */
    void distribute() {
        TreeSet<Long> levels = new TreeSet<>();
        for (Player p : players) if (!p.folded && p.total > 0) levels.add(p.total);
        long prev = 0, distributed = 0, totalPot = pot();
        List<Player> lastEligible = null;
        for (long level : levels) {
            long amount = 0;
            for (Player p : players) amount += Math.min(p.total, level) - Math.min(p.total, prev);
            List<Player> eligible = new ArrayList<>();
            for (Player p : players) if (!p.folded && p.total >= level) eligible.add(p);
            award(eligible, amount);
            distributed += amount;
            lastEligible = eligible;
            prev = level;
        }
        long rest = totalPot - distributed;
        if (rest > 0 && lastEligible != null) award(lastEligible, rest);
    }

    private void award(List<Player> eligible, long amount) {
        if (amount <= 0 || eligible.isEmpty()) return;
        long best = -1;
        for (Player p : eligible) best = Math.max(best, p.handScore);
        List<Player> winners = new ArrayList<>();
        // Reihenfolge ab Links vom Button (für den Rest-Chip)
        int n = players.size();
        for (int i = 1; i <= n; i++) {
            Player p = players.get((button + i) % n);
            if (eligible.contains(p) && p.handScore == best) winners.add(p);
        }
        long share = amount / winners.size(), rest = amount % winners.size();
        for (int i = 0; i < winners.size(); i++) {
            Player w = winners.get(i);
            long a = share + (i == 0 ? rest : 0);
            w.stack += a;
            w.won += a;
            log.add(w.id + " gewinnt " + a + " mit " + HandEvaluator.name(w.handScore));
        }
    }
}

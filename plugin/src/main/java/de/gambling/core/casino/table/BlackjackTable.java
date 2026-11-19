package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.casino.logic.Card;
import de.gambling.core.casino.logic.MultiBlackjack;
import de.gambling.core.lobby.HubKit;
import de.gambling.core.pack.PackItems;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.PlayerInventory;

import java.util.*;

/**
 * Blackjack am Tisch – alle spielen GEMEINSAM gegen einen Dealer (wie im echten Casino):
 * Wettphase (15 s ab dem ersten Einsatz) -> Austeilen -> Spieler reihum (25 s pro Zug) -> Dealer -> Abrechnung.
 */
public final class BlackjackTable extends CardTable {

    public static final String IT_HIT = "bj_hit", IT_STAND = "bj_stand", IT_DOUBLE = "bj_double",
            IT_DEAL = "bj_deal", IT_BET = "bj_bet";
    private static final int BET_SECONDS = 15, TURN_SECONDS = 25;

    enum Phase { IDLE, BETTING, DEALING, PLAYING, DEALER, SETTLE }

    private Phase phase = Phase.IDLE;
    private int timer;
    private MultiBlackjack game;
    /** Spieler-ID -> Platz in dieser Runde (bleibt auch, wenn jemand aufsteht). */
    private final Map<String, Seat> roundSeats = new LinkedHashMap<>();
    private final Map<String, Long> pendingBets = new LinkedHashMap<>();
    private final List<ItemDisplay> dealerCards = new ArrayList<>();
    private TextDisplay dealerLabel;
    private String turnOf;

    public BlackjackTable(GamblingCore plugin, World world, int cx, int topY, int cz) {
        super(plugin, world, cx, topY, cz, "Blackjack", 6);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private static String id(Player p) {
        return p.getUniqueId().toString();
    }

    // ------------------------------------------------------------------ Hotbar

    @Override
    protected void idleHotbar(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        long bet = BetGui.lastBet(plugin, p);
        boolean placed = pendingBets.containsKey(id(p));
        boolean canBet = phase == Phase.IDLE || phase == Phase.BETTING;
        inv.setItem(2, Items.tagged(PackItems.chip(CasinoGui.chipFor(bet), "<gold><b>Einsatz: " + Msg.money(bet) + "</b> <gray>(Klick: ändern)"), IT_BET));
        if (placed) inv.setItem(4, Items.of(Material.LIME_STAINED_GLASS_PANE, "<green><b>Gesetzt!</b> <gray>Warte auf die Karten ..."));
        else if (canBet) inv.setItem(4, Items.tagged(Items.glow(Items.of(Material.EMERALD, "<green><b>Setzen</b> <gray>(Rechtsklick)",
                "Du spielst in der nächsten Runde mit")), IT_DEAL));
        else inv.setItem(4, Items.of(Material.CLOCK, "<gray>Runde läuft – du bist in der nächsten dabei"));
        inv.setItem(6, Items.tagged(Items.of(Material.OAK_DOOR, "<red><b>Aufstehen</b>"), "table_leave"));
        HubKit.updateWallet(p);
        inv.setHeldItemSlot(4);
    }

    private void playHotbar(Player p, MultiBlackjack.Hand h) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(2, Items.tagged(Items.of(Material.LIME_DYE, "<green><b>Karte</b> <gray>(Hit)"), IT_HIT));
        inv.setItem(4, Items.tagged(Items.of(Material.RED_DYE, "<red><b>Halten</b> <gray>(Stand)"), IT_STAND));
        if (game.canDouble(h.id)) inv.setItem(6, Items.tagged(Items.of(Material.GOLD_INGOT, "<gold><b>Verdoppeln</b>"), IT_DOUBLE));
        HubKit.updateWallet(p);
        inv.setHeldItemSlot(4);
    }

    private void waitHotbar(Player p, String who) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(4, Items.of(Material.CLOCK, "<gray>Warte – <yellow>" + who + "</yellow> ist dran"));
        inv.setItem(6, Items.tagged(Items.of(Material.OAK_DOOR, "<red><b>Aufstehen</b>"), "table_leave"));
        HubKit.updateWallet(p);
    }

    private void refreshHotbars() {
        for (Seat s : seats) {
            if (s.player == null) continue;
            Player p = s.player;
            MultiBlackjack.Hand h = game != null ? game.hand(id(p)) : null;
            if (phase == Phase.PLAYING && h != null && game.current() == h) playHotbar(p, h);
            else if (phase == Phase.PLAYING || phase == Phase.DEALER || phase == Phase.DEALING) {
                MultiBlackjack.Hand cur = game == null ? null : game.current();
                waitHotbar(p, cur == null ? "Dealer" : name(cur.id));
            } else idleHotbar(p);
        }
    }

    private String name(String id) {
        return plugin.economy().name(UUID.fromString(id));
    }

    @Override
    protected boolean onItem(Seat s, String tag) {
        Player p = s.player;
        switch (tag) {
            case IT_DEAL -> placeBet(s);
            case IT_BET -> new BetGui(plugin, p, "blackjack", "<b>Blackjack – Einsatz</b>", () -> {
                if (seatOf(p) == s && !pendingBets.containsKey(id(p))) idleHotbar(p);
            }).open(p);
            case IT_HIT -> act(p, "hit");
            case IT_STAND -> act(p, "stand");
            case IT_DOUBLE -> act(p, "double");
            default -> { return false; }
        }
        return true;
    }

    @Override
    protected void abortRound(Seat s) {
        if (s.player == null) return;
        String id = id(s.player);
        // Gesetzt, aber Runde noch nicht begonnen -> Einsatz zurück
        Long pending = pendingBets.remove(id);
        if (pending != null && game == null) plugin.economy().deposit(s.player.getUniqueId(), pending);
        if (game != null && !game.dealerDone()) {
            game.forceStand(id);
            afterAction();
        }
    }

    // ------------------------------------------------------------------ Wettphase

    private void placeBet(Seat s) {
        Player p = s.player;
        if (phase != Phase.IDLE && phase != Phase.BETTING) {
            Msg.send(p, "<red>Die Runde läuft schon – du bist in der nächsten dabei.");
            return;
        }
        if (pendingBets.containsKey(id(p))) return;
        long stake = BetGui.lastBet(plugin, p);
        if (!takeBet(s, stake)) return;
        pendingBets.put(id(p), stake);
        placeChips(s, stake);
        if (phase == Phase.IDLE) {
            phase = Phase.BETTING;
            timer = BET_SECONDS;
        }
        tableMsg("<yellow>" + p.getName() + "</yellow> setzt " + Msg.money(stake) + ".");
        // Wenn alle am Tisch gesetzt haben, sofort los
        boolean all = true;
        for (Seat x : seats) if (x.player != null && !pendingBets.containsKey(id(x.player))) all = false;
        if (all) timer = Math.min(timer, 2);
        refreshHotbars();
        updateDealerLabel();
    }

    private void tick() {
        switch (phase) {
            case BETTING -> {
                timer--;
                updateDealerLabel();
                if (timer <= 0) startRound();
            }
            case PLAYING -> {
                MultiBlackjack.Hand cur = game.current();
                if (cur == null) return;
                if (!cur.id.equals(turnOf)) {
                    turnOf = cur.id;
                    timer = TURN_SECONDS;
                }
                Player p = plugin.getServer().getPlayer(UUID.fromString(cur.id));
                if (p != null) {
                    p.sendActionBar(Msg.mm("<gold>Du bist dran! <gray>" + timer + "s"));
                    if (timer == 8) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1f);
                }
                if (--timer <= 0) {
                    tableMsg("<gray>Zeit abgelaufen – <yellow>" + name(cur.id) + "</yellow> hält.");
                    game.stand(cur.id);
                    afterAction();
                }
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ Runde

    private void startRound() {
        // Spieler, die inzwischen aufgestanden sind, fallen raus (Einsatz wurde beim Aufstehen erstattet)
        roundSeats.clear();
        shoe.maybeReshuffle();
        game = new MultiBlackjack(shoe);
        for (Seat s : seats) {
            if (s.player == null) continue;
            Long stake = pendingBets.get(id(s.player));
            if (stake == null) continue;
            game.addPlayer(id(s.player), stake);
            roundSeats.put(id(s.player), s);
        }
        pendingBets.clear();
        if (roundSeats.isEmpty()) {
            game = null;
            phase = Phase.IDLE;
            return;
        }
        phase = Phase.DEALING;
        clearDealer();
        for (Seat s : roundSeats.values()) {
            for (ItemDisplay d : s.bottomCards) d.remove();
            s.bottomCards.clear();
        }
        game.deal();
        refreshHotbars();
        tableMsg("<white><b>Karten werden ausgeteilt!</b>");

        // Animation: Spieler, Spieler..., Dealer offen, Spieler..., Dealer verdeckt
        List<Runnable> steps = new ArrayList<>();
        List<MultiBlackjack.Hand> hands = game.hands();
        for (int r = 0; r < 2; r++) {
            final int card = r;
            for (MultiBlackjack.Hand h : hands) {
                Seat s = roundSeats.get(h.id);
                steps.add(() -> throwCard(s, false, card, PackItems.card(h.cards.cards().get(card))));
            }
            steps.add(() -> dealerCard(card, card == 1 && !game.dealerDone() ? PackItems.cardBack() : PackItems.card(game.dealer().cards().get(card))));
        }
        run(steps, 7, () -> {
            for (MultiBlackjack.Hand h : hands) updateSeatLabel(h);
            if (game.dealerDone()) revealDealer();
            else {
                phase = Phase.PLAYING;
                turnOf = null;
                announceTurn();
                refreshHotbars();
                updateDealerLabel();
            }
        });
    }

    private void act(Player p, String what) {
        if (phase != Phase.PLAYING || game == null) return;
        MultiBlackjack.Hand h = game.current();
        if (h == null || !h.id.equals(id(p))) {
            Msg.send(p, "<red>Du bist gerade nicht dran.");
            return;
        }
        Seat s = roundSeats.get(h.id);
        switch (what) {
            case "hit" -> {
                game.hit(h.id);
                int i = h.cards.size() - 1;
                throwCard(s, false, i, PackItems.card(h.cards.cards().get(i)));
                if (h.cards.bust()) tableMsg("<yellow>" + p.getName() + "</yellow> <red>überkauft (" + h.cards.value() + ")!");
            }
            case "stand" -> {
                game.stand(h.id);
                tableMsg("<yellow>" + p.getName() + "</yellow> hält bei " + h.cards.value() + ".");
            }
            case "double" -> {
                if (!game.canDouble(h.id)) return;
                if (!takeBet(s, h.bet)) return;
                game.doubleDown(h.id);
                placeChips(s, h.bet);
                throwCard(s, false, 2, PackItems.card(h.cards.cards().get(2)));
                tableMsg("<yellow>" + p.getName() + "</yellow> verdoppelt auf " + Msg.money(h.bet) + " – " + h.cards.value() + ".");
            }
            default -> {}
        }
        updateSeatLabel(h);
        afterAction();
    }

    private void afterAction() {
        if (game == null) return;
        if (game.dealerDone() && phase == Phase.PLAYING) {
            phase = Phase.DEALER;
            refreshHotbars();
            plugin.getServer().getScheduler().runTaskLater(plugin, this::revealDealer, 10L);
            return;
        }
        if (phase == Phase.PLAYING) {
            announceTurn();
            refreshHotbars();
        }
    }

    private void announceTurn() {
        MultiBlackjack.Hand cur = game.current();
        if (cur == null) return;
        Seat s = roundSeats.get(cur.id);
        if (s != null) dealerLook(s);
        Player p = plugin.getServer().getPlayer(UUID.fromString(cur.id));
        if (p != null) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);
            p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm(""), Msg.mm("<gold>Du bist dran! <gray>(" + cur.cards.value() + ")")));
        }
        for (MultiBlackjack.Hand h : game.hands()) updateSeatLabel(h);
    }

    /** Dealer deckt auf und zieht – einmal für alle. */
    private void revealDealer() {
        phase = Phase.DEALER;
        List<Runnable> steps = new ArrayList<>();
        steps.add(() -> {
            if (dealerCards.size() > 1) flip(dealerCards.get(1), PackItems.card(game.dealer().cards().get(1)));
            updateDealerLabel();
        });
        for (int i = 2; i < game.dealer().size(); i++) {
            final int idx = i;
            steps.add(() -> {
                dealerCard(idx, PackItems.card(game.dealer().cards().get(idx)));
                updateDealerLabel();
            });
        }
        run(steps, 14, this::settle);
    }

    private void settle() {
        phase = Phase.SETTLE;
        updateDealerLabel();
        for (MultiBlackjack.Hand h : game.hands()) {
            Seat s = roundSeats.get(h.id);
            Player p = plugin.getServer().getPlayer(UUID.fromString(h.id));
            String head = switch (h.outcome) {
                case BLACKJACK -> "<gold><b>BLACKJACK!</b>";
                case WIN -> "<green><b>Gewonnen!</b>";
                case PUSH -> "<yellow><b>Push</b>";
                case LOSE -> "<red><b>Verloren</b>";
            };
            if (p != null) payout(s, p, "Blackjack", head, h.payout(), h.bet, "(" + h.cards.value() + " : " + game.dealer().value() + ")");
            else if (h.payout() > 0) plugin.economy().deposit(UUID.fromString(h.id), h.payout());
            updateSeatLabel(h);
        }
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (Seat s : roundSeats.values()) {
                for (ItemDisplay d : s.bottomCards) d.remove();
                s.bottomCards.clear();
                for (ItemDisplay d : s.chips) d.remove();
                s.chips.clear();
                if (s.label != null) s.label.remove();
                s.label = null;
            }
            clearDealer();
            roundSeats.clear();
            game = null;
            phase = Phase.IDLE;
            refreshHotbars();
            updateDealerLabel();
        }, 20L * 6);
    }

    // ------------------------------------------------------------------ Darstellung

    private Location dealerCardLoc(int i) {
        return new Location(world, cx + 0.5 - 0.9 + i * 0.42, topY + 1.02 + i * 0.002, cz - 0.9);
    }

    private void dealerCard(int i, org.bukkit.inventory.ItemStack face) {
        ItemDisplay d = Fx.item(shoeLoc(), face, Fx.flat(0), 0.75f);
        dealerCards.add(d);
        Location t = dealerCardLoc(i);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (d.isValid()) d.teleport(t); }, 2L);
        world.playSound(t, Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
    }

    private void clearDealer() {
        for (ItemDisplay d : dealerCards) d.remove();
        dealerCards.clear();
    }

    private void updateSeatLabel(MultiBlackjack.Hand h) {
        Seat s = roundSeats.get(h.id);
        if (s == null) return;
        boolean turn = game != null && game.current() == h && phase == Phase.PLAYING;
        String status = h.outcome != null ? switch (h.outcome) {
            case BLACKJACK -> "<gold>Blackjack!";
            case WIN -> "<green>Gewonnen";
            case PUSH -> "<yellow>Push";
            case LOSE -> "<red>Verloren";
        } : h.cards.bust() ? "<red>Überkauft" : h.done ? "<gray>hält" : turn ? "<yellow>ist dran ..." : "<gray>wartet";
        StringBuilder ct = new StringBuilder();
        for (Card c : h.cards.cards()) ct.append(c.red() ? "<red>" : "<white>").append(c.label()).append(" ");
        label(s, (turn ? "<yellow><b>▶ " : "<white><b>") + name(h.id) + "</b>\n" + ct.toString().trim() + " <dark_gray>= <aqua>" + h.cards.value()
                + (h.cards.soft() ? " <gray>(soft)" : "") + " <dark_gray>• <gold>" + Msg.coins(h.bet) + " ⛃\n" + status);
    }

    private void updateDealerLabel() {
        String txt = switch (phase) {
            case IDLE -> "<white><b>BLACKJACK</b>\n<gray>Setzen mit dem Smaragd – alle spielen zusammen";
            case BETTING -> "<white><b>BLACKJACK</b>\n<yellow>Einsätze: " + timer + "s\n<gray>" + pendingBets.size() + " Spieler dabei";
            case DEALING -> "<white><b>Dealer</b>\n<gray>teilt aus ...";
            default -> {
                if (game == null) yield "<white><b>Dealer</b>";
                int shown = phase == Phase.PLAYING ? 1 : game.dealer().size();
                Card up = game.dealer().cards().get(0);
                String v = shown >= game.dealer().size() || phase != Phase.PLAYING ? String.valueOf(game.dealer().value())
                        : (up.blackjackValue() == 1 ? 11 : up.blackjackValue()) + " <gray>+ ?";
                yield "<white><b>Dealer</b>\n<gold>" + v + (game.dealer().bust() && phase != Phase.PLAYING ? " <red>überkauft!" : "");
            }
        };
        if (dealerLabel == null || !dealerLabel.isValid())
            dealerLabel = Fx.text(new Location(world, cx + 0.5, topY + 2.3, cz - 1.4), Msg.mm(txt), 0.65f);
        else dealerLabel.text(Msg.mm(txt));
    }

    private void tableMsg(String mini) {
        Set<Player> to = new HashSet<>();
        for (Seat s : seats) if (s.player != null) to.add(s.player);
        for (Player p : world.getPlayers()) if (p.getLocation().distanceSquared(new Location(world, cx, topY, cz)) < 12 * 12) to.add(p);
        for (Player p : to) Msg.send(p, "<white>[Blackjack]</white> " + mini);
    }

    @Override
    public void join(Player p) {
        super.join(p);
        if (isAt(p)) {
            updateDealerLabel();
            Msg.send(p, "<gray>Alle am Tisch spielen gemeinsam gegen den Dealer. Klick den <green>Smaragd</green> zum Setzen.");
        }
    }

    @Override
    public void cleanup() {
        // offene Einsätze erstatten
        for (var e : pendingBets.entrySet()) plugin.economy().deposit(UUID.fromString(e.getKey()), e.getValue());
        pendingBets.clear();
        if (game != null && !game.dealerDone()) {
            for (MultiBlackjack.Hand h : game.hands()) plugin.economy().deposit(UUID.fromString(h.id), h.bet);
            game = null;
        }
        super.cleanup();
        clearDealer();
        if (dealerLabel != null) dealerLabel.remove();
    }
}

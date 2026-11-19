package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.casino.logic.Card;
import de.gambling.core.casino.logic.HandEvaluator;
import de.gambling.core.casino.logic.PokerEngine;
import de.gambling.core.casino.logic.Shoe;
import de.gambling.core.gui.Gui;
import de.gambling.core.lobby.HubKit;
import de.gambling.core.pack.PackItems;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.PlayerInventory;

import java.time.Duration;
import java.util.*;

/**
 * Texas Hold'em für bis zu 6 Freunde an einem physischen Tisch.
 * Gemeinschaftskarten liegen in der Mitte, jeder sieht vor den Plätzen verdeckte Karten,
 * die eigene Hand steht in der Hotbar. Gespielt wird mit Chips, die man beim Hinsetzen kauft.
 */
public final class PokerTable {

    public static final String IT_FOLD = "pk_fold", IT_CALL = "pk_call", IT_RAISE = "pk_raise", IT_ALLIN = "pk_allin",
            IT_REBUY = "pk_rebuy", IT_LEAVE = "table_leave";
    private static final int TURN_SECONDS = 30;

    private final GamblingCore plugin;
    private final World world;
    private final int cx, cz, topY;
    private final Seat[] seats = new Seat[6];
    private final Shoe shoe = new Shoe(1, CasinoGui.RNG);

    private PokerEngine engine;
    private Seat[] handSeats; // Plätze in der Reihenfolge der Engine-Spieler
    private int button = -1;
    private int countdown = -1;
    private int turnLeft;
    private String turnOf;
    private boolean showdown;

    private final List<ItemDisplay> board = new ArrayList<>(), potChips = new ArrayList<>();
    private ItemDisplay buttonMarker;
    private TextDisplay potLabel;

    public PokerTable(GamblingCore plugin, World world, int cx, int topY, int cz) {
        this.plugin = plugin;
        this.world = world;
        this.cx = cx;
        this.cz = cz;
        this.topY = topY;
        int[] xs = {-3, 0, 3};
        for (int i = 0; i < 3; i++) seats[i] = new Seat(i, cx + xs[i], true);
        for (int i = 0; i < 3; i++) seats[3 + i] = new Seat(3 + i, cx + xs[2 - i], false);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    long sb() { return plugin.getConfig().getLong("poker.small-blind", 10); }
    long bb() { return plugin.getConfig().getLong("poker.big-blind", 20); }

    // ------------------------------------------------------------------ Plätze

    public boolean isAt(Player p) { return seatOf(p) != null; }

    Seat seatOf(Player p) {
        for (Seat s : seats) if (p.equals(s.player)) return s;
        return null;
    }

    public void join(Player p) {
        if (isAt(p)) return;
        Seat free = null;
        double best = Double.MAX_VALUE;
        for (Seat s : seats) {
            if (s.player != null) continue;
            double d = p.getLocation().distanceSquared(s.standLoc());
            if (d < best) { best = d; free = s; }
        }
        if (free == null) {
            Msg.send(p, "<red>Der Pokertisch ist voll (6 Plätze).");
            return;
        }
        Seat target = free;
        new BuyInGui(p, amount -> sit(p, target, amount)).open(p);
    }

    private void sit(Player p, Seat s, long amount) {
        if (s.player != null || isAt(p)) {
            Msg.send(p, "<red>Der Platz ist inzwischen besetzt.");
            return;
        }
        if (!plugin.economy().withdraw(p.getUniqueId(), amount)) {
            Msg.send(p, "<red>Nicht genug Coins.");
            return;
        }
        p.teleport(s.standLoc());
        s.player = p;
        s.stack = amount;
        s.chair = world.spawn(s.standLoc(), ArmorStand.class, a -> {
            a.setInvisible(true);
            a.setSmall(true);
            a.setGravity(false);
            a.setInvulnerable(true);
            a.setPersistent(false);
            a.addScoreboardTag(Fx.TAG);
        });
        s.chair.addPassenger(p);
        hotbar(s);
        updateSeatLabel(s);
        tableMsg("<yellow>" + p.getName() + "</yellow> setzt sich mit " + Msg.money(amount) + " an den Pokertisch.");
        Msg.send(p, "Blinds " + Msg.coins(sb()) + "/" + Msg.coins(bb()) + ". Gespielt wird, sobald 2 Spieler sitzen. Aufstehen mit <yellow>Shift</yellow>.");
    }

    public void leave(Player p, boolean msg) {
        Seat s = seatOf(p);
        if (s == null) return;
        if (engine != null && !engine.finished()) {
            PokerEngine.Player ep = engine.find(p.getUniqueId().toString());
            if (ep != null && !ep.folded) {
                engine.forceFold(ep.id);
                tableMsg("<yellow>" + p.getName() + "</yellow> steht auf und passt.");
            }
            if (ep != null) {
                s.stack = ep.stack;
                ep.stack = 0;
            }
        }
        if (s.stack > 0) plugin.economy().deposit(p.getUniqueId(), s.stack);
        if (msg) Msg.send(p, "Du stehst auf und nimmst " + Msg.money(s.stack) + " mit.");
        s.stack = 0;
        s.player = null;
        if (s.chair != null) {
            s.chair.eject();
            s.chair.remove();
            s.chair = null;
        }
        s.clearCards();
        if (s.label != null) s.label.remove();
        s.label = null;
        if (p.isOnline() && plugin.worlds().isHub(p.getWorld())) HubKit.give(p);
        if (engine != null) afterAction();
    }

    public void cleanup() {
        // Laufende Hand rückabwickeln: Einsätze zurück
        if (engine != null && !engine.finished()) {
            for (int i = 0; i < handSeats.length; i++) {
                PokerEngine.Player ep = engine.players().get(i);
                Seat s = handSeats[i];
                if (s.player != null && s.player.getUniqueId().toString().equals(ep.id)) s.stack = ep.stack + ep.total;
            }
        }
        engine = null;
        for (Seat s : seats) if (s.player != null) leave(s.player, false);
        clearTable();
    }

    // ------------------------------------------------------------------ Hotbar

    private void hotbar(Seat s) {
        Player p = s.player;
        if (p == null) return;
        PlayerInventory inv = p.getInventory();
        inv.clear();
        PokerEngine.Player ep = engine != null && !engine.finished() ? engine.find(p.getUniqueId().toString()) : null;
        if (ep != null && ep.hole.size() == 2) {
            // Karten NICHT in die Hand (die anderen würden sie sehen) – nur als Text
            Card a = ep.hole.get(0), b = ep.hole.get(1);
            inv.setItem(0, Items.of(Material.BOOK, "<white><b>Deine Hand:</b> " + (a.red() ? "<red>" : "<white>") + a.label()
                    + " " + (b.red() ? "<red>" : "<white>") + b.label(), "Deine Karten liegen aufgestellt vor dir –", "nur du siehst die Vorderseite."));
        }
        if (ep != null && engine.current() == ep) {
            boolean check = engine.canCheck(ep);
            inv.setItem(3, Items.tagged(Items.of(Material.RED_DYE, "<red><b>Fold</b> <gray>(aussteigen)"), IT_FOLD));
            inv.setItem(4, Items.tagged(Items.glow(Items.of(Material.LIME_DYE, check ? "<green><b>Check</b>" : "<green><b>Call " + Msg.money(engine.toCall(ep)) + "</b>")), IT_CALL));
            if (engine.maxRaiseTo(ep) > engine.currentBet())
                inv.setItem(5, Items.tagged(Items.of(Material.GOLD_INGOT, engine.currentBet() == 0 ? "<gold><b>Bet</b> <gray>(Betrag wählen)" : "<gold><b>Raise</b> <gray>(Betrag wählen)"), IT_RAISE));
            inv.setItem(6, Items.tagged(Items.of(Material.TNT, "<dark_red><b>ALL-IN</b> " + Msg.money(ep.stack)), IT_ALLIN));
            inv.setHeldItemSlot(4);
        } else if (engine == null || engine.finished() || ep == null) {
            inv.setItem(5, Items.tagged(PackItems.chip(1000, "<gold><b>Chips nachkaufen</b>"), IT_REBUY));
        }
        inv.setItem(7, Items.tagged(Items.of(Material.OAK_DOOR, "<red><b>Aufstehen</b>"), IT_LEAVE));
    }

    public boolean handle(Player p, String tag) {
        Seat s = seatOf(p);
        if (s == null) return false;
        String id = p.getUniqueId().toString();
        switch (tag) {
            case IT_LEAVE -> leave(p, true);
            case IT_REBUY -> {
                if (engine != null && !engine.finished() && engine.find(id) != null) {
                    Msg.send(p, "<red>Nachkaufen geht nur zwischen den Händen.");
                    return true;
                }
                new BuyInGui(p, amount -> {
                    if (seatOf(p) != s) return;
                    if (!plugin.economy().withdraw(p.getUniqueId(), amount)) { Msg.send(p, "<red>Nicht genug Coins."); return; }
                    s.stack += amount;
                    updateSeatLabel(s);
                    Msg.send(p, "Nachgekauft: " + Msg.money(amount) + ". Stack: " + Msg.money(s.stack));
                }).open(p);
            }
            case IT_FOLD -> act(p, PokerEngine.Action.FOLD, 0);
            case IT_CALL -> {
                PokerEngine.Player ep = engine == null ? null : engine.find(id);
                if (ep != null) act(p, engine.canCheck(ep) ? PokerEngine.Action.CHECK : PokerEngine.Action.CALL, 0);
            }
            case IT_ALLIN -> act(p, PokerEngine.Action.ALLIN, 0);
            case IT_RAISE -> {
                PokerEngine.Player ep = engine == null ? null : engine.find(id);
                if (ep != null && engine.current() == ep) new RaiseGui(p, ep).open(p);
            }
            default -> { return false; }
        }
        return true;
    }

    private void act(Player p, PokerEngine.Action a, long amount) {
        if (engine == null || engine.finished()) return;
        String id = p.getUniqueId().toString();
        if (!engine.act(id, a, amount)) {
            Msg.send(p, "<red>Das geht gerade nicht.");
            return;
        }
        PokerEngine.Player ep = engine.find(id);
        world.playSound(seatOf(p).chipLoc(), a == PokerEngine.Action.FOLD ? Sound.ITEM_BOOK_PAGE_TURN : Sound.BLOCK_CHAIN_PLACE, 1f, 1.4f);
        tableMsg("<yellow>" + p.getName() + "</yellow>: <white>" + ep.lastAction.replaceAll("(\\d+)", "$1 ⛃"));
        afterAction();
    }

    // ------------------------------------------------------------------ Ablauf

    private void tick() {
        // Zug-Timer
        if (engine != null && !engine.finished() && !showdown) {
            PokerEngine.Player cur = engine.current();
            if (cur != null) {
                if (!cur.id.equals(turnOf)) {
                    turnOf = cur.id;
                    turnLeft = TURN_SECONDS;
                }
                Seat s = seatById(cur.id);
                if (s != null && s.player != null) {
                    s.player.sendActionBar(Msg.mm("<gold>Du bist dran! <gray>" + turnLeft + "s"));
                    if (turnLeft == 10) s.player.playSound(s.player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1f);
                }
                if (--turnLeft <= 0) {
                    PokerEngine.Action auto = engine.canCheck(cur) ? PokerEngine.Action.CHECK : PokerEngine.Action.FOLD;
                    engine.act(cur.id, auto, 0);
                    tableMsg("<gray>Zeit abgelaufen – automatisch " + (auto == PokerEngine.Action.CHECK ? "Check" : "Fold") + ".");
                    afterAction();
                }
            }
            return;
        }
        if (engine != null || showdown) return;
        int ready = 0;
        for (Seat s : seats) if (s.player != null && s.stack >= bb()) ready++;
        if (ready < 2) {
            countdown = -1;
            return;
        }
        if (countdown < 0) {
            countdown = 5;
            tableMsg("<gray>Neue Hand in " + countdown + " Sekunden ...");
        } else if (--countdown <= 0) {
            countdown = -1;
            startHand();
        }
    }

    private Seat seatById(String id) {
        if (handSeats == null) return null;
        for (int i = 0; i < handSeats.length; i++)
            if (engine.players().get(i).id.equals(id)) return handSeats[i];
        return null;
    }

    private void startHand() {
        clearTable();
        List<Seat> in = new ArrayList<>();
        for (Seat s : seats) if (s.player != null && s.stack >= bb()) in.add(s);
        if (in.size() < 2) return;
        // Button wandert zum nächsten besetzten Platz
        int start = (button + 1) % 6;
        for (int i = 0; i < 6; i++) {
            Seat s = seats[(start + i) % 6];
            if (in.contains(s)) { button = s.index; break; }
        }
        handSeats = in.toArray(new Seat[0]);
        int btnIdx = 0;
        List<PokerEngine.Player> eps = new ArrayList<>();
        for (int i = 0; i < handSeats.length; i++) {
            Seat s = handSeats[i];
            if (s.index == button) btnIdx = i;
            eps.add(new PokerEngine.Player(s.player.getUniqueId().toString(), s.stack));
            s.stack = 0; // Chips liegen jetzt in der Hand
            s.clearCards();
        }
        shoe.shuffle();
        engine = new PokerEngine(eps, btnIdx, sb(), bb(), shoe);
        engine.start();
        turnOf = null;
        showdown = false;

        Seat btn = seats[button];
        buttonMarker = Fx.item(btn.buttonLoc(), PackItems.chip(10, "D"), Fx.flat(0), 0.22f);
        tableMsg("<gold><b>Neue Hand!</b></gold> Dealer: <yellow>" + btn.player.getName() + "</yellow>");
        // Verdeckte Karten an alle austeilen (Animation)
        List<Runnable> steps = new ArrayList<>();
        for (int r = 0; r < 2; r++)
            for (Seat s : handSeats) {
                final int card = r;
                steps.add(() -> {
                    // Öffentlich: Rückseite (für alle außer dem Besitzer)
                    ItemDisplay d = Fx.item(dealerLoc(), PackItems.cardBack(), Fx.flat(s.south ? 0 : 180), 0.6f);
                    s.holeCards.add(d);
                    Location t = s.holeLoc(card);
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (d.isValid()) d.teleport(t); }, 2L);
                    // Privat: aufgestellte Bildseite nur für den Besitzer
                    Player owner = s.player;
                    PokerEngine.Player ep = owner == null ? null : engine.find(owner.getUniqueId().toString());
                    if (owner != null && ep != null && ep.hole.size() > card) {
                        owner.hideEntity(plugin, d);
                        ItemDisplay f = Fx.item(dealerLoc(), PackItems.card(ep.hole.get(card)), Fx.tilted(s.south ? 0 : 180, 40), 0.7f);
                        f.setVisibleByDefault(false);
                        owner.showEntity(plugin, f);
                        s.privateCards.add(f);
                        Location ft = t.clone().add(0, 0.12, 0);
                        plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (f.isValid()) f.teleport(ft); }, 2L);
                    }
                    world.playSound(t, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
                });
            }
        new org.bukkit.scheduler.BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                if (i < steps.size()) { steps.get(i++).run(); return; }
                cancel();
                afterAction();
            }
        }.runTaskTimer(plugin, 2L, 4L);
    }

    /** Darstellung nach jeder Aktion aktualisieren. */
    private void afterAction() {
        if (engine == null) return;
        // Gemeinschaftskarten nachlegen
        List<Card> b = engine.board();
        for (int i = board.size(); i < b.size(); i++) {
            ItemDisplay d = Fx.item(dealerLoc(), PackItems.card(b.get(i)), Fx.flat(0), 0.85f);
            board.add(d);
            Location t = new Location(world, cx + 0.5 + (i - 2) * 0.64, topY + 1.02, cz + 0.5);
            int delay = 2 + (i >= 3 ? 0 : i * 4);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (d.isValid()) d.teleport(t); }, delay);
            world.playSound(t, Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
        }
        // Plätze
        for (int i = 0; handSeats != null && i < handSeats.length; i++) {
            Seat s = handSeats[i];
            PokerEngine.Player ep = engine.players().get(i);
            if (ep.folded) s.clearCards();
            s.setBet(ep.bet);
            updateSeatLabel(s);
            if (s.player != null && s.player.getUniqueId().toString().equals(ep.id)) hotbar(s);
        }
        updatePot();
        if (engine.finished()) finishHand();
    }

    private void finishHand() {
        if (showdown) return;
        showdown = true;
        PokerEngine e = engine;
        int notFolded = 0;
        for (var p : e.players()) if (!p.folded) notFolded++;
        // Karten aufdecken
        if (notFolded > 1) {
            for (int i = 0; i < handSeats.length; i++) {
                PokerEngine.Player ep = e.players().get(i);
                Seat s = handSeats[i];
                if (ep.folded) continue;
                for (ItemDisplay f : s.privateCards) f.remove();
                s.privateCards.clear();
                for (int k = 0; k < s.holeCards.size() && k < ep.hole.size(); k++) {
                    ItemDisplay back = s.holeCards.get(k);
                    back.setItemStack(PackItems.card(ep.hole.get(k)));
                    back.setTransformation(Fx.transform(Fx.tilted(s.south ? 0 : 180, 25), 0.7f));
                    if (s.player != null) s.player.showEntity(plugin, back);
                }
            }
        }
        // Gewinner melden
        for (int i = 0; i < handSeats.length; i++) {
            PokerEngine.Player ep = e.players().get(i);
            Seat s = handSeats[i];
            String name = s.player != null && s.player.getUniqueId().toString().equals(ep.id) ? s.player.getName() : "?";
            if (ep.won > 0) {
                String how = ep.handScore >= 0 && notFolded > 1 ? " mit <aqua>" + HandEvaluator.name(ep.handScore) + "</aqua>" : "";
                tableMsg("<green><b>" + name + "</b></green> gewinnt " + Msg.money(ep.won) + how + "!");
                if (s.player != null) {
                    s.player.showTitle(Title.title(Msg.mm("<green><b>Pott gewonnen!</b>"), Msg.mm("<gold>+" + Msg.money(ep.won)),
                            Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1800), Duration.ofMillis(400))));
                    s.player.playSound(s.player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
                }
            }
            long net = ep.stack - (ep.stack + ep.total - ep.won);
            if (s.player != null && s.player.getUniqueId().toString().equals(ep.id)) {
                plugin.economy().recordCasino(s.player.getUniqueId(), ep.won - ep.total);
                s.stack += ep.stack;
            }
            ep.stack = 0;
        }
        for (Seat s : handSeats) { s.setBet(0); updateSeatLabel(s); }
        updatePot();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            engine = null;
            handSeats = null;
            showdown = false;
            clearTable();
            for (Seat s : seats) {
                if (s.player == null) continue;
                s.clearCards();
                if (s.stack < bb()) Msg.send(s.player, "<yellow>Deine Chips sind alle! <gray>Nachkaufen (Hotbar) oder aufstehen.");
                hotbar(s);
                updateSeatLabel(s);
            }
        }, 20L * 6);
    }

    // ------------------------------------------------------------------ Darstellung

    Location dealerLoc() {
        return new Location(world, cx + 3.6, topY + 1.1, cz + 0.5);
    }

    private void updatePot() {
        long pot = engine == null ? 0 : engine.pot();
        for (ItemDisplay d : potChips) d.remove();
        potChips.clear();
        if (pot > 0 && !showdown) {
            Location base = new Location(world, cx + 2.7, topY + 1.02, cz + 0.5);
            int n = 0;
            long rest = pot;
            for (int i = PackItems.CHIP_VALUES.length - 1; i >= 0 && n < 10; i--)
                while (rest >= PackItems.CHIP_VALUES[i] && n < 10) {
                    rest -= PackItems.CHIP_VALUES[i];
                    potChips.add(Fx.item(base.clone().add(0, n * 0.035, 0), PackItems.chip(PackItems.CHIP_VALUES[i], ""), Fx.flat(n * 31), 0.32f));
                    n++;
                }
        }
        String street = engine == null ? "" : switch (engine.street()) {
            case PREFLOP -> "Preflop";
            case FLOP -> "Flop";
            case TURN -> "Turn";
            case RIVER -> "River";
            case SHOWDOWN -> "Showdown";
        };
        StringBuilder boardTxt = new StringBuilder();
        if (engine != null) for (Card c : engine.board()) boardTxt.append(c.red() ? "<red>" : "<white>").append(c.label()).append(" ");
        String txt = pot > 0 ? "<gold><b>Pott: " + Msg.coins(pot) + " ⛃</b>\n<gray>" + street
                + (boardTxt.length() > 0 ? "\n<b>" + boardTxt.toString().trim() + "</b>" : "") : "<gold><b>POKER</b>\n<gray>Texas Hold'em • Blinds " + sb() + "/" + bb();
        if (potLabel == null || !potLabel.isValid()) potLabel = Fx.text(new Location(world, cx + 0.5, topY + 2.1, cz + 0.5), Msg.mm(txt), 0.8f);
        else potLabel.text(Msg.mm(txt));
    }

    private void updateSeatLabel(Seat s) {
        if (s.player == null) {
            if (s.label != null) s.label.remove();
            s.label = null;
            return;
        }
        PokerEngine.Player ep = engine != null && handSeats != null ? engine.find(s.player.getUniqueId().toString()) : null;
        long stack = ep != null && !showdown ? ep.stack : s.stack;
        boolean turn = ep != null && engine.current() == ep;
        String action = ep == null ? "" : "\n<gray>" + ep.lastAction.replaceAll("(\\d+)", "$1 ⛃");
        String txt = (turn ? "<yellow><b>▶ " : "<white><b>") + s.player.getName() + "</b>\n<gold>" + Msg.coins(stack) + " ⛃" + action;
        Location l = s.labelLoc();
        if (s.label == null || !s.label.isValid()) s.label = Fx.text(l, Msg.mm(txt), 0.5f);
        else s.label.text(Msg.mm(txt));
    }

    private void clearTable() {
        for (ItemDisplay d : board) d.remove();
        board.clear();
        for (ItemDisplay d : potChips) d.remove();
        potChips.clear();
        if (buttonMarker != null) buttonMarker.remove();
        buttonMarker = null;
        updatePot();
    }

    private void tableMsg(String mini) {
        for (Seat s : seats) if (s.player != null) Msg.send(s.player, "<dark_aqua>[Poker]</dark_aqua> " + mini);
    }

    // ------------------------------------------------------------------ Platz

    final class Seat {
        final int index, x;
        final boolean south;
        Player player;
        Entity chair;
        long stack;
        final List<ItemDisplay> holeCards = new ArrayList<>(), betChips = new ArrayList<>(), privateCards = new ArrayList<>();
        long shownBet = -1;
        TextDisplay label;

        Seat(int index, int x, boolean south) {
            this.index = index;
            this.x = x;
            this.south = south;
        }

        Location standLoc() {
            return south ? new Location(world, x + 0.5, topY, cz + 3.5, 180f, 30f) : new Location(world, x + 0.5, topY, cz - 2.5, 0f, 30f);
        }

        Location holeLoc(int i) {
            return new Location(world, x + 0.25 + i * 0.42, topY + 1.02 + i * 0.002, south ? cz + 1.95 : cz - 0.95);
        }

        Location chipLoc() {
            return new Location(world, x + 0.5, topY + 1.02, south ? cz + 1.3 : cz - 0.3);
        }

        Location buttonLoc() {
            return new Location(world, x + 1.2, topY + 1.02, south ? cz + 1.7 : cz - 0.7);
        }

        Location labelLoc() {
            return new Location(world, x + 0.5, topY + 2.1, south ? cz + 2.4 : cz - 1.4);
        }

        void setBet(long bet) {
            if (bet == shownBet) return;
            shownBet = bet;
            for (ItemDisplay d : betChips) d.remove();
            betChips.clear();
            long rest = bet;
            int n = 0;
            for (int i = PackItems.CHIP_VALUES.length - 1; i >= 0 && n < 6; i--)
                while (rest >= PackItems.CHIP_VALUES[i] && n < 6) {
                    rest -= PackItems.CHIP_VALUES[i];
                    betChips.add(Fx.item(chipLoc().add(0, n * 0.035, 0), PackItems.chip(PackItems.CHIP_VALUES[i], ""), Fx.flat(n * 29), 0.3f));
                    n++;
                }
        }

        void clearCards() {
            for (ItemDisplay d : holeCards) d.remove();
            holeCards.clear();
            for (ItemDisplay d : privateCards) d.remove();
            privateCards.clear();
            setBet(0);
        }
    }

    // ------------------------------------------------------------------ Menüs

    private final class BuyInGui extends Gui {
        private final java.util.function.LongConsumer done;
        private boolean chosen;

        BuyInGui(Player p, java.util.function.LongConsumer done) {
            super(3, PackItems.title(p, "menu", "<b>Poker – Chips kaufen</b>"));
            this.done = done;
            long bal = plugin.economy().balance(p.getUniqueId());
            long[] opts = {bb() * 20, bb() * 50, bb() * 100, bb() * 250, bb() * 500};
            int slot = 11;
            for (long o : opts) {
                boolean afford = bal >= o;
                set(slot++, PackItems.chip(CasinoGui.chipFor(o), (afford ? "<gold><b>" : "<gray><st>") + Msg.coins(o) + " ⛃",
                        afford ? "<green>Klick zum Kaufen" : "<red>Zu wenig Coins"), e -> {
                    if (!afford) return;
                    chosen = true;
                    p.closeInventory();
                    done.accept(o);
                });
            }
            set(4, Items.of(Material.BOOK, "<yellow>Texas Hold'em", "Blinds " + sb() + "/" + bb(),
                    "Du kaufst Chips für den Tisch.", "Beim Aufstehen bekommst du sie zurück."));
            fill(PackItems.filler(p));
        }
    }

    private final class RaiseGui extends Gui {
        RaiseGui(Player p, PokerEngine.Player ep) {
            super(3, PackItems.title(p, "menu", "<b>Erhöhen</b>"));
            long min = Math.min(engine.minRaiseTo(), engine.maxRaiseTo(ep));
            long max = engine.maxRaiseTo(ep);
            long pot = engine.pot();
            long[] opts = {min, Math.min(max, min + bb() * 2), Math.min(max, engine.currentBet() + pot / 2), Math.min(max, engine.currentBet() + pot), max};
            String[] names = {"Minimum", "+2 Big Blinds", "½ Pott", "Pott", "ALL-IN"};
            int slot = 11;
            Set<Long> seen = new HashSet<>();
            for (int i = 0; i < opts.length; i++) {
                long to = opts[i];
                if (to < min || !seen.add(to)) { slot++; continue; }
                set(slot++, PackItems.chip(CasinoGui.chipFor(to), "<gold><b>" + names[i] + "</b>", "Auf " + Msg.money(to) + " erhöhen"), e -> {
                    p.closeInventory();
                    act(p, to == max ? PokerEngine.Action.ALLIN : PokerEngine.Action.RAISE, to);
                });
            }
            fill(PackItems.filler(p));
        }
    }
}

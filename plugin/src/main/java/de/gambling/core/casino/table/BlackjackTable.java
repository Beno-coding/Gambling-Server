package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.casino.logic.BlackjackRound;
import de.gambling.core.casino.logic.Card;
import de.gambling.core.casino.logic.Shoe;
import de.gambling.core.lobby.HubKit;
import de.gambling.core.pack.PackItems;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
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
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Physischer Blackjack-Tisch mit 3 Plätzen. Man setzt sich hin, Karten werden als Display-Entities
 * auf den Filz geworfen, gespielt wird über die Hotbar.
 */
public final class BlackjackTable {

    public static final String IT_HIT = "bj_hit", IT_STAND = "bj_stand", IT_DOUBLE = "bj_double",
            IT_DEAL = "bj_deal", IT_BET = "bj_bet", IT_LEAVE = "bj_leave";

    private final GamblingCore plugin;
    private final World world;
    /** Tischmitte (Block-Koordinaten der Tischplatte). */
    private final int cx, cz, topY;
    private final Seat[] seats = new Seat[3];
    private final Shoe shoe = new Shoe(6, CasinoGui.RNG);

    public BlackjackTable(GamblingCore plugin, World world, int cx, int topY, int cz) {
        this.plugin = plugin;
        this.world = world;
        this.cx = cx;
        this.cz = cz;
        this.topY = topY;
        for (int i = 0; i < 3; i++) seats[i] = new Seat(i, cx - 2 + i * 2);
    }

    Location shoeLoc() {
        return new Location(world, cx + 2.6, topY + 1.05, cz - 1.3);
    }

    public boolean isAt(Player p) {
        return seatOf(p) != null;
    }

    Seat seatOf(Player p) {
        for (Seat s : seats) if (p.equals(s.player)) return s;
        return null;
    }

    public void cleanup() {
        for (Seat s : seats) if (s.player != null) leave(s.player, false);
    }

    // ------------------------------------------------------------------ Hinsetzen / Aufstehen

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
            Msg.send(p, "<red>Alle Plätze am Blackjack-Tisch sind besetzt.");
            return;
        }
        Seat s = free;
        p.teleport(s.standLoc());
        s.player = p;
        // kleiner unsichtbarer Armor Stand auf dem Hocker (Treppenstufe, 0,5 hoch) = Sitzhöhe
        s.chair = world.spawn(s.standLoc(), ArmorStand.class, a -> {
            a.setInvisible(true);
            a.setMarker(false);
            a.setSmall(true);
            a.setGravity(false);
            a.setInvulnerable(true);
            a.setPersistent(false);
            a.addScoreboardTag(Fx.TAG);
        });
        s.chair.addPassenger(p);
        idleHotbar(p);
        Msg.send(p, "Du sitzt am <white><b>Blackjack</b></white>-Tisch. <gray>Hotbar: <green>Austeilen</green>, Einsatz, Aufstehen <dark_gray>(oder Shift)");
        world.playSound(s.standLoc(), Sound.BLOCK_WOOL_PLACE, 1f, 1f);
    }

    public void leave(Player p, boolean msg) {
        Seat s = seatOf(p);
        if (s == null) return;
        if (s.round != null && s.round.state() == BlackjackRound.State.PLAYER_TURN) {
            s.round.stand();
            finish(s);
        }
        s.player = null;
        if (s.chair != null) {
            s.chair.eject();
            s.chair.remove();
            s.chair = null;
        }
        clearCards(s);
        if (p.isOnline() && plugin.worlds().isHub(p.getWorld())) HubKit.give(p);
        if (msg) Msg.send(p, "Du bist aufgestanden.");
    }

    // ------------------------------------------------------------------ Hotbar

    private void idleHotbar(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        long bet = BetGui.lastBet(plugin, p);
        inv.setItem(2, Items.tagged(PackItems.chip(CasinoGui.chipFor(bet), "<gold><b>Einsatz: " + Msg.money(bet) + "</b> <gray>(Klick: ändern)"), IT_BET));
        inv.setItem(4, Items.tagged(Items.glow(Items.of(Material.EMERALD, "<green><b>Austeilen</b> <gray>(Rechtsklick)")), IT_DEAL));
        inv.setItem(6, Items.tagged(Items.of(Material.OAK_DOOR, "<red><b>Aufstehen</b>"), IT_LEAVE));
        HubKit.updateWallet(p);
        inv.setHeldItemSlot(4);
    }

    private void playHotbar(Player p, BlackjackRound r) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(2, Items.tagged(Items.of(Material.LIME_DYE, "<green><b>Karte</b> <gray>(Hit)"), IT_HIT));
        inv.setItem(4, Items.tagged(Items.of(Material.RED_DYE, "<red><b>Halten</b> <gray>(Stand)"), IT_STAND));
        if (r.canDouble()) inv.setItem(6, Items.tagged(Items.of(Material.GOLD_INGOT, "<gold><b>Verdoppeln</b>"), IT_DOUBLE));
        HubKit.updateWallet(p);
        inv.setHeldItemSlot(4);
    }

    /** Hotbar-Klick. true = gehört zu diesem Tisch. */
    public boolean handle(Player p, String tag) {
        Seat s = seatOf(p);
        if (s == null) return false;
        switch (tag) {
            case IT_DEAL -> deal(s);
            case IT_BET -> new BetGui(plugin, p, "blackjack", "<b>Blackjack – Einsatz</b>", () -> idleHotbar(p)).open(p);
            case IT_LEAVE -> leave(p, true);
            case IT_HIT -> hit(s);
            case IT_STAND -> stand(s);
            case IT_DOUBLE -> doubleDown(s);
            default -> { return false; }
        }
        return true;
    }

    // ------------------------------------------------------------------ Spielablauf

    private void deal(Seat s) {
        if (s.busy) return;
        Player p = s.player;
        long stake = BetGui.lastBet(plugin, p);
        if (!plugin.economy().withdraw(p.getUniqueId(), stake)) {
            Msg.send(p, "<red>Nicht genug Coins für " + Msg.money(stake) + ".");
            return;
        }
        clearCards(s);
        shoe.maybeReshuffle();
        s.round = new BlackjackRound(shoe, stake);
        s.busy = true;
        s.dealerShown = 1;
        p.getInventory().clear();
        placeChips(s, stake);

        // Austeilen: Spieler, Dealer, Spieler, Dealer (verdeckt)
        List<Runnable> steps = new ArrayList<>();
        steps.add(() -> throwCard(s, true, 0));
        steps.add(() -> throwCard(s, false, 0));
        steps.add(() -> throwCard(s, true, 1));
        steps.add(() -> throwCard(s, false, 1));
        run(steps, 8, () -> {
            s.busy = false;
            if (s.round.state() == BlackjackRound.State.FINISHED) revealAndFinish(s);
            else {
                playHotbar(p, s.round);
                updateLabels(s);
            }
        });
    }

    private void hit(Seat s) {
        if (s.busy || s.round == null || s.round.state() != BlackjackRound.State.PLAYER_TURN) return;
        s.round.hit();
        throwCard(s, true, s.round.player().size() - 1);
        updateLabels(s);
        if (s.round.state() == BlackjackRound.State.FINISHED) {
            s.player.getInventory().clear();
            revealAndFinish(s);
        } else playHotbar(s.player, s.round);
    }

    private void stand(Seat s) {
        if (s.busy || s.round == null || s.round.state() != BlackjackRound.State.PLAYER_TURN) return;
        s.round.stand();
        s.player.getInventory().clear();
        revealAndFinish(s);
    }

    private void doubleDown(Seat s) {
        if (s.busy || s.round == null || !s.round.canDouble()) return;
        if (!plugin.economy().withdraw(s.player.getUniqueId(), s.round.bet())) {
            Msg.send(s.player, "<red>Nicht genug Coins zum Verdoppeln.");
            return;
        }
        s.round.doubleDown();
        placeChips(s, s.round.bet());
        throwCard(s, true, s.round.player().size() - 1);
        s.player.getInventory().clear();
        revealAndFinish(s);
    }

    private void revealAndFinish(Seat s) {
        s.busy = true;
        List<Runnable> steps = new ArrayList<>();
        // verdeckte Karte umdrehen
        steps.add(() -> {
            s.dealerShown = 2;
            if (s.dealerCards.size() > 1) flip(s.dealerCards.get(1), s.round.dealer().cards().get(1));
            updateLabels(s);
        });
        for (int i = s.dealerCards.size(); i < s.round.dealer().size(); i++) {
            final int idx = i;
            steps.add(() -> {
                throwCard(s, false, idx);
                s.dealerShown = idx + 1;
                updateLabels(s);
            });
        }
        run(steps, 14, () -> finish(s));
    }

    private void finish(Seat s) {
        if (s.round == null || s.settled(s.round)) return;
        s.settledRound = s.round;
        s.busy = false;
        s.dealerShown = s.round.dealer().size();
        updateLabels(s);
        Player p = s.player;
        if (p == null) return;
        long payout = s.round.payout();
        if (payout > 0) plugin.economy().deposit(p.getUniqueId(), payout);
        long net = payout - s.round.bet();
        plugin.economy().recordCasino(p.getUniqueId(), net);
        String head = switch (s.round.outcome()) {
            case BLACKJACK -> "<gold><b>BLACKJACK!</b>";
            case WIN -> "<green><b>Gewonnen!</b>";
            case PUSH -> "<yellow><b>Push</b>";
            case LOSE -> "<red><b>Verloren</b>";
        };
        p.showTitle(net_title(head, net));
        Msg.send(p, "Blackjack " + head + " <gray>(" + s.round.player().value() + " : " + s.round.dealer().value() + ") "
                + (net > 0 ? "<green>+" + Msg.money(net) : net < 0 ? "<red>-" + Msg.coins(-net) + " ⛃" : "<yellow>Einsatz zurück"));
        p.playSound(p.getLocation(), net > 0 ? Sound.ENTITY_PLAYER_LEVELUP : net == 0 ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        if (net > 0) {
            world.spawnParticle(org.bukkit.Particle.HAPPY_VILLAGER, s.cardLoc(true, 1).add(0, 0.3, 0), 15, 0.4, 0.1, 0.3);
            if (net >= Math.max(5000, s.round.bet() * 10)) {
                plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<gold><b>BIG WIN!</b></gold> <yellow>" + p.getName() + "</yellow> gewinnt " + Msg.money(net) + " am Blackjack-Tisch!"));
            }
        }
        if (p.isOnline() && seatOf(p) == s) idleHotbar(p);
    }

    private static net.kyori.adventure.title.Title net_title(String head, long diff) {
        return net.kyori.adventure.title.Title.title(Msg.mm(head),
                Msg.mm(diff > 0 ? "<green>+" + Msg.money(diff) : diff < 0 ? "<red>-" + Msg.coins(-diff) + " ⛃" : "<yellow>±0"),
                net.kyori.adventure.title.Title.Times.times(java.time.Duration.ofMillis(150), java.time.Duration.ofMillis(1500), java.time.Duration.ofMillis(400)));
    }

    // ------------------------------------------------------------------ Darstellung

    private void throwCard(Seat s, boolean player, int index) {
        List<Card> hand = player ? s.round.player().cards() : s.round.dealer().cards();
        if (index >= hand.size()) return;
        boolean hidden = !player && index == 1 && s.round.state() == BlackjackRound.State.PLAYER_TURN;
        ItemDisplay d = Fx.item(shoeLoc(), hidden ? PackItems.cardBack() : PackItems.card(hand.get(index)),
                Fx.flat(0), 0.62f);
        (player ? s.playerCards : s.dealerCards).add(d);
        Location target = s.cardLoc(player, index);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (d.isValid()) d.teleport(target);
        }, 2L);
        world.playSound(target, Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.1f + index * 0.05f);
    }

    private void flip(ItemDisplay d, Card c) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(4);
        d.setTransformation(Fx.transform(new org.joml.Quaternionf().rotateX((float) Math.toRadians(-90)).rotateY((float) Math.PI / 2), 0.62f));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            d.setItemStack(PackItems.card(c));
            d.setInterpolationDelay(0);
            d.setTransformation(Fx.transform(Fx.flat(0), 0.62f));
        }, 4L);
        world.playSound(d.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.8f);
    }

    private void placeChips(Seat s, long amount) {
        for (ItemDisplay c : s.chips) c.remove();
        s.chips.clear();
        long rest = amount;
        int n = 0;
        for (int i = PackItems.CHIP_VALUES.length - 1; i >= 0 && n < 8; i--) {
            long v = PackItems.CHIP_VALUES[i];
            while (rest >= v && n < 8) {
                rest -= v;
                Location l = s.chipLoc().add(0, n * 0.035, 0);
                s.chips.add(Fx.item(l, PackItems.chip(v, ""), Fx.flat(n * 23), 0.32f));
                n++;
            }
        }
        if (n == 0) s.chips.add(Fx.item(s.chipLoc(), PackItems.chip(10, ""), Fx.flat(0), 0.32f));
        world.playSound(s.chipLoc(), Sound.BLOCK_CHAIN_PLACE, 1f, 1.6f);
    }

    private void updateLabels(Seat s) {
        if (s.round == null) return;
        String dealer;
        if (s.dealerShown >= s.round.dealer().size()) dealer = String.valueOf(s.round.dealer().value());
        else {
            int v = s.round.dealer().cards().get(0).blackjackValue();
            dealer = (v == 1 ? 11 : v) + " <gray>+ ?";
        }
        String text = "<gold>Dealer: <white>" + dealer + "\n<aqua>" + (s.player != null ? s.player.getName() : "") + ": <white>"
                + s.round.player().value() + "\n<gray>Einsatz " + Msg.money(s.round.bet());
        if (s.label == null || !s.label.isValid()) {
            s.label = Fx.text(new Location(world, s.x + 0.5, topY + 1.9, cz - 0.2), Msg.mm(text), 0.6f);
        } else s.label.text(Msg.mm(text));
    }

    private void clearCards(Seat s) {
        for (ItemDisplay d : s.playerCards) d.remove();
        for (ItemDisplay d : s.dealerCards) d.remove();
        for (ItemDisplay d : s.chips) d.remove();
        s.playerCards.clear();
        s.dealerCards.clear();
        s.chips.clear();
        if (s.label != null) s.label.remove();
        s.label = null;
    }

    private void run(List<Runnable> steps, long gap, Runnable after) {
        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                if (i < steps.size()) {
                    steps.get(i++).run();
                    return;
                }
                cancel();
                after.run();
            }
        }.runTaskTimer(plugin, 2L, gap);
    }

    // ------------------------------------------------------------------ Platz

    final class Seat {
        final int index;
        final int x;
        Player player;
        Entity chair;
        BlackjackRound round, settledRound;
        boolean busy;
        int dealerShown = 1;
        final List<ItemDisplay> playerCards = new ArrayList<>(), dealerCards = new ArrayList<>(), chips = new ArrayList<>();
        TextDisplay label;

        Seat(int index, int x) {
            this.index = index;
            this.x = x;
        }

        boolean settled(BlackjackRound r) {
            return settledRound == r;
        }

        /** Wo der Spieler sitzt: südlich vor dem Tisch, Blick nach Norden. */
        Location standLoc() {
            return new Location(world, x + 0.5, topY, cz + 3.5, 180f, 25f);
        }

        Location cardLoc(boolean player, int i) {
            double z = player ? cz + 1.2 : cz - 0.9;
            return new Location(world, x + 0.2 + i * 0.32, topY + 1.02 + i * 0.002, z);
        }

        Location chipLoc() {
            return new Location(world, x + 0.5, topY + 1.02, cz + 1.9);
        }
    }
}

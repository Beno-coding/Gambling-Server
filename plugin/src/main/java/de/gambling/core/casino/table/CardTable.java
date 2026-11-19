package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.casino.logic.Shoe;
import de.gambling.core.lobby.HubKit;
import de.gambling.core.pack.PackItems;
import de.gambling.core.util.Msg;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Gemeinsame Basis für physische Kartentische: 3 Hocker an der Südseite, Karten fliegen vom Schuh
 * auf den Filz (obere Reihe = Dealer/Bank, untere Reihe = Spieler), Chip-Stapel, Anzeige über dem Platz.
 */
public abstract class CardTable {

    protected final GamblingCore plugin;
    protected final World world;
    protected final int cx, cz, topY;
    protected final Seat[] seats = new Seat[3];
    protected final Shoe shoe;
    private final String name;

    protected CardTable(GamblingCore plugin, World world, int cx, int topY, int cz, String name, int decks) {
        this.plugin = plugin;
        this.world = world;
        this.cx = cx;
        this.cz = cz;
        this.topY = topY;
        this.name = name;
        this.shoe = new Shoe(decks, CasinoGui.RNG);
        for (int i = 0; i < 3; i++) seats[i] = new Seat(cx - 2 + i * 2);
    }

    // ------------------------------------------------------------------ Hooks

    /** Hotbar, solange keine Runde läuft. */
    protected abstract void idleHotbar(Player p);

    /** Hotbar-Item benutzt. true = verarbeitet. */
    protected abstract boolean onItem(Seat s, String tag);

    /** Laufende Runde beim Aufstehen sauber beenden. */
    protected abstract void abortRound(Seat s);

    // ------------------------------------------------------------------ Plätze

    public boolean isAt(Player p) {
        return seatOf(p) != null;
    }

    protected Seat seatOf(Player p) {
        for (Seat s : seats) if (p.equals(s.player)) return s;
        return null;
    }

    public void cleanup() {
        for (Seat s : seats) if (s.player != null) leave(s.player, false);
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
            Msg.send(p, "<red>Alle Plätze am " + name + "-Tisch sind besetzt.");
            return;
        }
        Seat s = free;
        p.teleport(s.standLoc());
        s.player = p;
        // kleiner unsichtbarer Armor Stand auf dem Hocker (Treppenstufe) = Sitzhöhe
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
        Msg.send(p, "Du sitzt am <white><b>" + name + "</b></white>-Tisch. <gray>Steuerung über die Hotbar, aufstehen mit <yellow>Shift</yellow>.");
        world.playSound(s.standLoc(), Sound.BLOCK_WOOL_PLACE, 1f, 1f);
    }

    public void leave(Player p, boolean msg) {
        Seat s = seatOf(p);
        if (s == null) return;
        abortRound(s);
        s.player = null;
        if (s.chair != null) {
            s.chair.eject();
            s.chair.remove();
            s.chair = null;
        }
        clear(s);
        if (p.isOnline() && plugin.worlds().isHub(p.getWorld())) HubKit.give(p);
        if (msg) Msg.send(p, "Du bist aufgestanden.");
    }

    public boolean handle(Player p, String tag) {
        Seat s = seatOf(p);
        if (s == null) return false;
        if (tag.equals("table_leave")) {
            leave(p, true);
            return true;
        }
        return onItem(s, tag);
    }

    // ------------------------------------------------------------------ Geld

    protected boolean takeBet(Seat s, long amount) {
        if (!plugin.economy().withdraw(s.player.getUniqueId(), amount)) {
            Msg.send(s.player, "<red>Nicht genug Coins für " + Msg.money(amount) + ".");
            s.player.playSound(s.player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return false;
        }
        plugin.jackpot().onBet(s.player, amount);
        return true;
    }

    /** Auszahlung + Titel + Chat + Effekte. */
    protected void payout(Seat s, Player p, String game, String head, long payout, long stake, String detail) {
        if (p == null) return;
        if (payout > 0) plugin.economy().deposit(p.getUniqueId(), payout);
        long net = payout - stake;
        plugin.economy().recordCasino(p.getUniqueId(), net);
        String diff = net > 0 ? "<green>+" + Msg.money(net) : net < 0 ? "<red>-" + Msg.coins(-net) + " ⛃" : "<yellow>Einsatz zurück";
        p.showTitle(Title.title(Msg.mm(head), Msg.mm(diff),
                Title.Times.times(Duration.ofMillis(150), Duration.ofMillis(1600), Duration.ofMillis(400))));
        Msg.send(p, game + " " + head + " <gray>" + detail + " " + diff);
        p.playSound(p.getLocation(), net > 0 ? Sound.ENTITY_PLAYER_LEVELUP : net == 0 ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.ENTITY_VILLAGER_NO, 1f, 1f);
        if (net > 0 && s.player == p) {
            world.spawnParticle(Particle.HAPPY_VILLAGER, s.chipLoc().add(0, 0.3, 0), 15, 0.4, 0.1, 0.3);
            // Gewinn-Chips vom Dealer zum Spieler schieben
            pushChips(s, net);
            if (net >= Math.max(5000, stake * 10)) {
                plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<gold><b>BIG WIN!</b></gold> <yellow>" + p.getName()
                        + "</yellow> gewinnt " + Msg.money(net) + " am " + game + "-Tisch!"));
            }
        } else if (net < 0 && s.player == p) {
            // Chips wandern zum Dealer
            for (ItemDisplay c : s.chips) c.teleport(c.getLocation().add(0, 0, -2.2));
        }
    }

    // ------------------------------------------------------------------ Darstellung

    protected Location shoeLoc() {
        return new Location(world, cx + 2.6, topY + 1.05, cz - 1.3);
    }

    private org.bukkit.entity.Villager dealer;

    /** Der Dealer dreht sich zum Platz, an dem gerade gespielt wird, und schwenkt den Arm. */
    protected void dealerLook(Seat s) {
        if (dealer == null || !dealer.isValid()) {
            dealer = null;
            for (Entity e : world.getNearbyEntities(new Location(world, cx + 0.5, topY, cz - 2.5), 2, 2, 2)) {
                if (e instanceof org.bukkit.entity.Villager v) { dealer = v; break; }
            }
        }
        if (dealer == null) return;
        Location d = dealer.getLocation();
        Location t = s.standLoc().add(0, 1, 0);
        double dx = t.getX() - d.getX(), dz = t.getZ() - d.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        dealer.setRotation(yaw, 20f);
        dealer.swingMainHand();
    }

    /** Wirft eine Karte vom Schuh an die Position (top=true -> Dealer-/Bank-Reihe). */
    protected ItemDisplay throwCard(Seat s, boolean top, int index, ItemStack face) {
        dealerLook(s);
        ItemDisplay d = Fx.item(shoeLoc(), face, Fx.flat(0), 0.75f);
        (top ? s.topCards : s.bottomCards).add(d);
        Location target = s.cardLoc(top, index);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (d.isValid()) d.teleport(target);
        }, 2L);
        world.playSound(target, Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.1f + index * 0.05f);
        return d;
    }

    /** Karte umdrehen (kippt hoch, wechselt das Motiv, legt sich wieder hin). */
    protected void flip(ItemDisplay d, ItemStack face) {
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(4);
        d.setTransformation(Fx.transform(new org.joml.Quaternionf().rotateX((float) Math.toRadians(-90)).rotateY((float) Math.PI / 2), 0.75f));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            d.setItemStack(face);
            d.setInterpolationDelay(0);
            d.setTransformation(Fx.transform(Fx.flat(0), 0.75f));
        }, 4L);
        world.playSound(d.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.8f);
    }

    protected void placeChips(Seat s, long amount) {
        for (ItemDisplay c : s.chips) c.remove();
        s.chips.clear();
        stackChips(s.chips, s.chipLoc(), amount);
        world.playSound(s.chipLoc(), Sound.BLOCK_CHAIN_PLACE, 1f, 1.6f);
    }

    private void stackChips(List<ItemDisplay> out, Location base, long amount) {
        long rest = amount;
        int n = 0;
        for (int i = PackItems.CHIP_VALUES.length - 1; i >= 0 && n < 8; i--) {
            long v = PackItems.CHIP_VALUES[i];
            while (rest >= v && n < 8) {
                rest -= v;
                out.add(Fx.item(base.clone().add(0, n * 0.035, 0), PackItems.chip(v, ""), Fx.flat(n * 23), 0.32f));
                n++;
            }
        }
        if (n == 0) out.add(Fx.item(base, PackItems.chip(10, ""), Fx.flat(0), 0.32f));
    }

    private void pushChips(Seat s, long amount) {
        Location from = new Location(world, s.x + 0.5, topY + 1.02, cz - 1.6);
        List<ItemDisplay> win = new ArrayList<>();
        stackChips(win, from, amount);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (ItemDisplay d : win) if (d.isValid()) d.teleport(d.getLocation().add(0.35, 0, 3.5));
            world.playSound(s.chipLoc(), Sound.BLOCK_CHAIN_PLACE, 1f, 1.3f);
        }, 3L);
        s.chips.addAll(win);
    }

    protected void label(Seat s, String mini) {
        if (s.label == null || !s.label.isValid()) {
            s.label = Fx.text(new Location(world, s.x + 0.5, topY + 1.9, cz - 0.2), Msg.mm(mini), 0.6f);
        } else s.label.text(Msg.mm(mini));
    }

    protected void clear(Seat s) {
        for (ItemDisplay d : s.topCards) d.remove();
        for (ItemDisplay d : s.bottomCards) d.remove();
        for (ItemDisplay d : s.chips) d.remove();
        s.topCards.clear();
        s.bottomCards.clear();
        s.chips.clear();
        if (s.label != null) s.label.remove();
        s.label = null;
    }

    /** Führt Schritte mit Abstand (Ticks) aus, danach after. */
    protected void run(List<Runnable> steps, long gap, Runnable after) {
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

    public final class Seat {
        public final int x;
        public Player player;
        Entity chair;
        public boolean busy;
        /** Freie Ablage für das jeweilige Spiel. */
        public Object round;
        public Object settled;
        public long stake;
        public Object choice;
        public int shown;
        final List<ItemDisplay> topCards = new ArrayList<>(), bottomCards = new ArrayList<>(), chips = new ArrayList<>();
        TextDisplay label;

        Seat(int x) {
            this.x = x;
        }

        /** Wo der Spieler sitzt: südlich vor dem Tisch, Blick nach Norden. */
        public Location standLoc() {
            return new Location(world, x + 0.5, topY, cz + 3.5, 180f, 25f);
        }

        Location cardLoc(boolean top, int i) {
            double z = top ? cz - 0.9 : cz + 1.2;
            return new Location(world, x + 0.15 + i * 0.4, topY + 1.02 + i * 0.002, z);
        }

        Location chipLoc() {
            return new Location(world, x + 0.5, topY + 1.02, cz + 1.9);
        }
    }
}

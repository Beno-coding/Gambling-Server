package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.Crash;
import de.gambling.core.casino.table.Fx;
import de.gambling.core.lobby.HubKit;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;

import java.util.*;

/**
 * Crash für alle im Casino gleichzeitig: 10 s Wettphase, dann steigt der Multiplikator, bis er crasht.
 * Wer vorher aussteigt (Hotbar-Item oder /crash), bekommt Einsatz x Multiplikator.
 */
public final class CrashGame {

    public static final String IT_CASHOUT = "crash_out";
    enum State { BETTING, FLYING, CRASHED }

    private final GamblingCore plugin;
    private final World world;
    private final Location screen;
    private final BossBar bar = BossBar.bossBar(Msg.mm("Crash"), 0f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
    private final Map<UUID, Long> bets = new LinkedHashMap<>();
    private final Map<UUID, Double> cashed = new HashMap<>();
    private final Deque<Double> history = new ArrayDeque<>();
    private final Set<UUID> viewers = new HashSet<>();

    private State state = State.BETTING;
    private int ticks;
    private double crashAt, current = 1.0;
    private TextDisplay display;
    private ItemDisplay rocket;

    public CrashGame(GamblingCore plugin, World world, Location screen) {
        this.plugin = plugin;
        this.world = world;
        this.screen = screen;
        display = Fx.text(screen, Msg.mm(""), 1.8f);
        display.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
        newRound();
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 2L);
    }

    public boolean betting() { return state == State.BETTING; }
    public double current() { return current; }
    public boolean hasBet(Player p) { return bets.containsKey(p.getUniqueId()); }

    private void newRound() {
        state = State.BETTING;
        ticks = 0;
        current = 1.0;
        bets.clear();
        cashed.clear();
        crashAt = Crash.crashPoint(CasinoGui.RNG);
        if (rocket != null) rocket.remove();
        rocket = null;
    }

    public boolean placeBet(Player p, long stake) {
        if (state != State.BETTING) {
            Msg.send(p, "<red>Die Rakete fliegt schon – warte auf die nächste Runde.");
            return false;
        }
        if (bets.containsKey(p.getUniqueId())) {
            Msg.send(p, "<red>Du hast in dieser Runde schon gesetzt.");
            return false;
        }
        if (!plugin.economy().withdraw(p.getUniqueId(), stake)) {
            Msg.send(p, "<red>Nicht genug Coins.");
            return false;
        }
        plugin.jackpot().onBet(p, stake);
        bets.put(p.getUniqueId(), stake);
        Msg.send(p, "Crash: " + Msg.money(stake) + " gesetzt. <gray>Aussteigen mit dem <green>grünen Item</green> in der Hotbar oder <yellow>/crash</yellow>.");
        refreshItem(p);
        return true;
    }

    /** Das Crash-Item für die Hotbar – zeigt immer den aktuellen Zustand. */
    private ItemStack itemFor(Player p) {
        UUID id = p.getUniqueId();
        boolean bet = bets.containsKey(id), out = cashed.containsKey(id);
        return switch (state) {
            case BETTING -> bet
                    ? Items.tagged(Items.of(Material.FIREWORK_ROCKET, "<green><b>Crash: gesetzt</b> <gray>" + Msg.money(bets.get(id)) + " – Start in " + Math.max(0, 10 - ticks / 20) + "s"), IT_CASHOUT)
                    : Items.tagged(Items.glow(Items.of(Material.FIREWORK_ROCKET, "<light_purple><b>Crash: Setzen</b> <gray>(" + Msg.money(CasinoGui.lastBet(plugin, p)) + ")",
                    "Rechtsklick: mit deinem Einsatz mitfliegen", "Shift + Rechtsklick: Einsatz ändern")), IT_CASHOUT);
            case FLYING -> bet && !out
                    ? Items.tagged(Items.glow(Items.of(Material.LIME_DYE, "<green><b>AUSSTEIGEN bei " + fmt(current) + "x</b> <gold>(+" + Msg.coins(Crash.payout(bets.get(id), current) - bets.get(id)) + " ⛃)",
                    "Rechtsklick: Gewinn mitnehmen")), IT_CASHOUT)
                    : Items.tagged(Items.of(Material.FIREWORK_ROCKET, "<gray>Crash: Rakete fliegt (" + fmt(current) + "x) – nächste Runde gleich"), IT_CASHOUT);
            case CRASHED -> Items.tagged(Items.of(Material.FIREWORK_ROCKET, "<red>Crash: bei " + fmt(crashAt) + "x explodiert – gleich geht's weiter"), IT_CASHOUT);
        };
    }

    /** Hotbar-Klick auf das Crash-Item. */
    public void useItem(Player p) {
        if (!p.getWorld().equals(world)) return;
        if (p.isSneaking()) {
            new CrashGui(plugin, p).open(p);
            return;
        }
        if (state == State.FLYING && hasBet(p)) cashOut(p);
        else if (state == State.BETTING && !hasBet(p)) placeBet(p, CasinoGui.lastBet(plugin, p));
        else if (state == State.BETTING) Msg.send(p, "Du bist dabei – Start in " + Math.max(0, 10 - ticks / 20) + "s.");
        else Msg.send(p, "<gray>Warte auf die nächste Runde.");
    }

    private void updateItems() {
        for (Player p : world.getPlayers()) refreshItem(p);
    }

    public void cashOut(Player p) {
        Long stake = bets.get(p.getUniqueId());
        if (stake == null || cashed.containsKey(p.getUniqueId())) return;
        if (state != State.FLYING) {
            Msg.send(p, state == State.BETTING ? "<yellow>Die Rakete ist noch nicht gestartet." : "<red>Zu spät – gecrasht!");
            return;
        }
        double m = current;
        cashed.put(p.getUniqueId(), m);
        long pay = Crash.payout(stake, m);
        plugin.economy().deposit(p.getUniqueId(), pay);
        plugin.economy().recordCasino(p.getUniqueId(), pay - stake);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
        p.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<green><b>" + fmt(m) + "x</b>"), Msg.mm("<gold>+" + Msg.money(pay - stake))));
        broadcastCasino("<yellow>" + p.getName() + "</yellow> steigt bei <green>" + fmt(m) + "x</green> aus (+" + Msg.money(pay - stake) + ")");
        refreshItem(p);
    }

    static String fmt(double m) {
        return String.format(Locale.GERMANY, "%.2f", m);
    }

    private void broadcastCasino(String mini) {
        for (Player p : world.getPlayers()) Msg.send(p, "<light_purple>[Crash]</light_purple> " + mini);
    }

    private void tick() {
        ticks += 2;
        if (ticks % 10 == 0) updateItems();
        // Bossbar für alle im Casino
        Set<UUID> now = new HashSet<>();
        for (Player p : world.getPlayers()) {
            now.add(p.getUniqueId());
            if (viewers.add(p.getUniqueId())) p.showBossBar(bar);
        }
        for (Iterator<UUID> it = viewers.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            if (!now.contains(id)) {
                Player p = plugin.getServer().getPlayer(id);
                if (p != null) p.hideBossBar(bar);
                it.remove();
            }
        }
        if (now.isEmpty() && state == State.BETTING) {
            ticks = 0; // niemand da: Wettphase pausiert
            return;
        }

        switch (state) {
            case BETTING -> {
                int left = 10 - ticks / 20;
                bar.name(Msg.mm("<light_purple><b>✈ CRASH</b></light_purple> <gray>– Einsätze: <white>" + left + "s</white> <dark_gray>| /crash"));
                bar.progress(Math.max(0f, Math.min(1f, left / 10f)));
                bar.color(BossBar.Color.PURPLE);
                show("<light_purple><b>✈ CRASH</b>\n<white>Start in " + left + "s\n<gray>" + bets.size() + " Spieler dabei\n" + historyLine());
                if (ticks >= 200) {
                    if (bets.isEmpty()) {
                        ticks = 0; // ohne Einsätze nicht starten, Wettphase verlängern
                        return;
                    }
                    state = State.FLYING;
                    ticks = 0;
                    rocket = Fx.item(screen.clone().add(0, -2.2, 2.5), new ItemStack(Material.FIREWORK_ROCKET), new org.joml.Quaternionf(), 1.2f);
                    rocket.setTeleportDuration(2);
                    world.playSound(screen, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 2f, 1f);
                }
            }
            case FLYING -> {
                current = Crash.multiplierAt(ticks / 20.0);
                if (current >= crashAt) {
                    current = crashAt;
                    crash();
                    return;
                }
                bar.name(Msg.mm("<green><b>✈ " + fmt(current) + "x</b></green> <gray>– Aussteigen: grünes Item / /crash"));
                bar.progress((float) Math.min(1, Math.log(current) / Math.log(10)));
                bar.color(current < 2 ? BossBar.Color.GREEN : current < 5 ? BossBar.Color.YELLOW : BossBar.Color.RED);
                show("<green><b>✈ " + fmt(current) + "x</b>\n<gray>" + (bets.size() - cashed.size()) + " noch im Flug\n" + historyLine());
                if (rocket != null) rocket.teleport(screen.clone().add(0, -2.2 + Math.min(3.0, Math.log(current) * 1.6), 2.5));
                if (ticks % 10 == 0) world.playSound(screen, Sound.BLOCK_NOTE_BLOCK_BIT, 0.5f, (float) Math.min(2, 0.6 + current / 5));
            }
            case CRASHED -> {
                if (ticks >= 80) newRound();
            }
        }
    }

    private void crash() {
        state = State.CRASHED;
        updateItems();
        ticks = 0;
        history.addFirst(crashAt);
        while (history.size() > 8) history.removeLast();
        bar.name(Msg.mm("<red><b>✸ GECRASHT bei " + fmt(crashAt) + "x</b>"));
        bar.progress(1f);
        bar.color(BossBar.Color.RED);
        show("<red><b>✸ " + fmt(crashAt) + "x</b>\n<gray>Gecrasht!\n" + historyLine());
        if (rocket != null) {
            world.spawnParticle(Particle.EXPLOSION, rocket.getLocation(), 3, 0.3, 0.3, 0.3);
            world.spawnParticle(Particle.FIREWORK, rocket.getLocation(), 60, 0.4, 0.4, 0.4, 0.15);
            rocket.remove();
            rocket = null;
        }
        world.playSound(screen, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.3f);
        for (var e : bets.entrySet()) {
            if (cashed.containsKey(e.getKey())) continue;
            plugin.economy().recordCasino(e.getKey(), -e.getValue());
            Player p = plugin.getServer().getPlayer(e.getKey());
            if (p != null) {
                Msg.send(p, "<red>✸ Gecrasht bei " + fmt(crashAt) + "x – " + Msg.money(e.getValue()) + " verloren.");
                refreshItem(p);
            }
        }
    }

    private String historyLine() {
        StringBuilder sb = new StringBuilder("<dark_gray>");
        for (double h : history) sb.append(h < 2 ? "<red>" : h < 10 ? "<yellow>" : "<green>").append(fmt(h)).append("x ");
        return sb.toString().trim();
    }

    private void show(String mini) {
        if (display == null || !display.isValid()) {
            display = Fx.text(screen, Msg.mm(mini), 1.8f);
            display.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
        } else display.text(Msg.mm(mini));
    }

    public void stop() {
        // offene Einsätze zurückzahlen
        if (state != State.CRASHED) {
            for (var e : bets.entrySet()) if (!cashed.containsKey(e.getKey())) plugin.economy().deposit(e.getKey(), e.getValue());
        }
        bets.clear();
        for (UUID id : viewers) {
            Player p = plugin.getServer().getPlayer(id);
            if (p != null) p.hideBossBar(bar);
        }
        if (display != null) display.remove();
        if (rocket != null) rocket.remove();
    }

    /** Zum Wiederherstellen des Hotbar-Items, z.B. nachdem das Hub-Kit neu gegeben wurde. */
    public void refreshItem(Player p) {
        if (!p.getWorld().equals(world) || plugin.tables().seated(p) || de.gambling.core.lobby.HubListener.isBuilder(p)) return;
        if (p.getGameMode() != org.bukkit.GameMode.ADVENTURE) return;
        ItemStack now = itemFor(p), old = p.getInventory().getItem(2);
        if (old == null || !old.isSimilar(now)) p.getInventory().setItem(2, now);
    }
}

package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.HorseRace;
import de.gambling.core.casino.table.Fx;
import de.gambling.core.util.Items;
import de.gambling.core.util.Keys;
import de.gambling.core.util.Msg;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

/**
 * Pferderennbahn neben dem Casino: 6 echte Pferde laufen auf eigenen Bahnen um die Wette.
 * Wetten beim Buchmacher (Menü), Rennen startet 30 s nach der ersten Wette.
 */
public final class RaceTrack {

    public static final int X0 = 40, X1 = 100;       // Start- und Ziellinie (x)
    public static final int[] LANES = {-18, -20, -22, -24, -26, -28};
    public static final Horse.Color[] COLORS = {Horse.Color.WHITE, Horse.Color.CHESTNUT, Horse.Color.BLACK,
            Horse.Color.CREAMY, Horse.Color.DARK_BROWN, Horse.Color.GRAY};
    static final Material[] WOOL = {Material.WHITE_WOOL, Material.ORANGE_WOOL, Material.BLACK_WOOL, Material.YELLOW_WOOL,
            Material.BROWN_WOOL, Material.LIGHT_GRAY_WOOL};

    enum State { OPEN, COUNTDOWN, RACING, DONE }

    private final GamblingCore plugin;
    private final World world;
    private final int floor;
    private final List<Horse> horses = new ArrayList<>();
    private final Map<UUID, long[]> bets = new LinkedHashMap<>(); // {pferd, einsatz}
    private final BossBar bar = BossBar.bossBar(Msg.mm(""), 0f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    private final Set<UUID> viewers = new HashSet<>();
    private HorseRace race;
    private State state = State.OPEN;
    private int countdown;
    private TextDisplay board;

    public RaceTrack(GamblingCore plugin, World world, int floor) {
        this.plugin = plugin;
        this.world = world;
        this.floor = floor;
    }

    public void start() {
        newRace();
        board = Fx.text(new Location(world, 36.5, floor + 6, -14.5), Msg.mm(""), 1.2f);
        updateBoard();
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (state != State.DONE && state != State.RACING) refundAll();
        for (Horse h : horses) h.remove();
        if (board != null) board.remove();
        for (UUID id : viewers) { Player p = plugin.getServer().getPlayer(id); if (p != null) p.hideBossBar(bar); }
    }

    private void refundAll() {
        for (var e : bets.entrySet()) plugin.economy().deposit(e.getKey(), e.getValue()[1]);
        bets.clear();
    }

    private Location gate(int lane) {
        return new Location(world, X0 + 0.5, floor + 1, LANES[lane] + 0.5, -90f, 0f);
    }

    private void newRace() {
        race = new HorseRace(CasinoGui.RNG, LANES.length);
        bets.clear();
        state = State.OPEN;
        for (Horse h : horses) h.remove();
        horses.clear();
        for (int i = 0; i < LANES.length; i++) {
            final int lane = i;
            horses.add(world.spawn(gate(i), Horse.class, h -> {
                h.setAI(false);
                h.setInvulnerable(true);
                h.setSilent(true);
                h.setPersistent(false);
                h.setTamed(true);
                h.setAdult();
                h.setColor(COLORS[lane]);
                h.setStyle(Horse.Style.NONE);
                h.customName(Msg.mm("<white><b>" + HorseRace.NAMES[lane] + "</b> <gold>" + fmt(race.odds(lane)) + "x"));
                h.setCustomNameVisible(true);
                h.addScoreboardTag(Fx.TAG);
                h.getPersistentDataContainer().set(Keys.GAME, PersistentDataType.STRING, "race");
            }));
        }
        updateBoard();
    }

    static String fmt(double d) {
        return String.format(Locale.GERMANY, "%.1f", d);
    }

    public HorseRace race() { return race; }
    public boolean open() { return state == State.OPEN || state == State.COUNTDOWN; }

    public boolean bet(Player p, int horse, long stake) {
        if (!open()) { Msg.send(p, "<red>Das Rennen läuft schon – nächste Runde!"); return false; }
        if (bets.containsKey(p.getUniqueId())) { Msg.send(p, "<red>Du hast für dieses Rennen schon gewettet."); return false; }
        if (!plugin.economy().withdraw(p.getUniqueId(), stake)) { Msg.send(p, "<red>Nicht genug Coins."); return false; }
        plugin.jackpot().onBet(p, stake);
        bets.put(p.getUniqueId(), new long[]{horse, stake});
        Msg.send(p, "Wette: " + Msg.money(stake) + " auf <yellow>" + HorseRace.NAMES[horse] + "</yellow> (Quote " + fmt(race.odds(horse)) + "x)");
        if (state == State.OPEN) {
            state = State.COUNTDOWN;
            countdown = plugin.getConfig().getInt("race.countdown-seconds", 30);
            for (Player o : world.getPlayers()) Msg.send(o, "<gold>♞ Pferderennen</gold> startet in " + countdown + " Sekunden – Wetten beim Buchmacher!");
        }
        updateBoard();
        return true;
    }

    private void tick() {
        // Bossbar für alle an der Rennbahn (x > 30)
        for (Player p : world.getPlayers()) {
            boolean near = p.getLocation().getX() > 30;
            if (near && viewers.add(p.getUniqueId())) p.showBossBar(bar);
            if (!near && viewers.remove(p.getUniqueId())) p.hideBossBar(bar);
        }
        switch (state) {
            case OPEN -> {
                bar.name(Msg.mm("<gold>♞ Pferderennen</gold> <gray>– wette beim Buchmacher, dann geht's los"));
                bar.progress(1f);
            }
            case COUNTDOWN -> {
                countdown--;
                bar.name(Msg.mm("<gold>♞ Start in <white>" + countdown + "s</white></gold> <gray>– " + bets.size() + " Wetten"));
                bar.progress(Math.max(0f, countdown / 30f));
                if (countdown <= 0) runRace();
            }
            default -> {}
        }
    }

    private void runRace() {
        state = State.RACING;
        int[] order = race.run(CasinoGui.RNG);
        // Zielzeiten: Sieger 12 s, dahinter je 0,3–1 s Abstand
        double[] finish = new double[horses.size()];
        double t = 12.0;
        for (int place = 0; place < order.length; place++) {
            finish[order[place]] = t;
            t += 0.3 + CasinoGui.RNG.nextDouble() * 0.7;
        }
        double[] wobble = new double[horses.size()];
        for (int i = 0; i < wobble.length; i++) wobble[i] = 0.5 + CasinoGui.RNG.nextDouble() * 2;
        world.playSound(new Location(world, X0, floor + 2, -23), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 2f, 1f);
        world.playSound(new Location(world, X0, floor + 2, -23), Sound.ENTITY_HORSE_GALLOP, 2f, 1f);
        bar.color(BossBar.Color.GREEN);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                double sec = tick / 20.0;
                double lead = 0;
                int leader = 0;
                for (int i = 0; i < horses.size(); i++) {
                    double u = Math.min(1, sec / finish[i]);
                    // monoton steigend mit etwas Auf und Ab, endet exakt bei 1
                    double f = u + 0.06 * Math.sin(u * Math.PI * wobble[i]) * u * (1 - u) * 4;
                    f = Math.max(0, Math.min(1, f));
                    Location l = gate(i).add((X1 - X0) * f, 0, 0);
                    horses.get(i).teleport(l);
                    if (f > lead) { lead = f; leader = i; }
                }
                bar.name(Msg.mm("<green>♞ Es führt: <white><b>" + HorseRace.NAMES[leader] + "</b>"));
                bar.progress((float) Math.min(1, lead));
                if (tick % 10 == 0) world.playSound(new Location(world, X0 + (X1 - X0) * lead, floor + 2, -23), Sound.ENTITY_HORSE_GALLOP, 1f, 1f);
                if (sec >= finish[order[order.length - 1]] + 0.5) {
                    cancel();
                    finishRace(order);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void finishRace(int[] order) {
        state = State.DONE;
        int winner = order[0];
        Location wl = horses.get(winner).getLocation();
        world.spawnParticle(Particle.FIREWORK, wl.clone().add(0, 2, 0), 80, 0.5, 0.8, 0.5, 0.1);
        world.playSound(wl, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.5f, 1f);
        bar.name(Msg.mm("<gold><b>★ " + HorseRace.NAMES[winner] + " gewinnt!</b>"));
        bar.color(BossBar.Color.YELLOW);
        StringBuilder podium = new StringBuilder();
        for (int i = 0; i < 3; i++) podium.append(i + 1).append(". ").append(HorseRace.NAMES[order[i]]).append("  ");
        for (Player p : world.getPlayers()) {
            Msg.send(p, "<gold>♞ Zieleinlauf:</gold> <white>" + podium.toString().trim());
        }
        for (var e : bets.entrySet()) {
            int horse = (int) e.getValue()[0];
            long stake = e.getValue()[1];
            long pay = race.payout(horse, winner, stake);
            if (pay > 0) plugin.economy().deposit(e.getKey(), pay);
            plugin.economy().recordCasino(e.getKey(), pay - stake);
            Player p = plugin.getServer().getPlayer(e.getKey());
            if (p != null) {
                p.showTitle(Title.title(Msg.mm(pay > 0 ? "<green><b>Gewonnen!</b>" : "<red>Leider nicht"),
                        Msg.mm(pay > 0 ? "<gold>+" + Msg.money(pay - stake) : "<gray>" + HorseRace.NAMES[horse] + " war nicht vorne")));
                if (pay - stake >= 5000)
                    plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<gold><b>BIG WIN!</b></gold> <yellow>" + p.getName() + "</yellow> gewinnt "
                            + Msg.money(pay - stake) + " beim Pferderennen!"));
            }
        }
        bets.clear();
        plugin.getServer().getScheduler().runTaskLater(plugin, this::newRace, 20L * 8);
    }

    private void updateBoard() {
        if (board == null || !board.isValid()) return;
        StringBuilder sb = new StringBuilder("<gold><b>♞ PFERDERENNEN</b>\n");
        for (int i = 0; i < race.horses(); i++)
            sb.append("<white>").append(i + 1).append(". ").append(HorseRace.NAMES[i]).append(" <gold>").append(fmt(race.odds(i))).append("x\n");
        sb.append("<gray>Wetten beim Buchmacher");
        board.text(Msg.mm(sb.toString()));
    }

    /** Wettmenü (Buchmacher). */
    public final class RaceGui extends CasinoGui {
        public RaceGui(GamblingCore plugin, Player player) {
            super(plugin, player, "menu", "<b>Pferderennen – Wette</b>");
            for (int i = 0; i < race.horses(); i++) {
                final int h = i;
                set(19 + i + (i >= 3 ? 1 : 0), Items.of(WOOL[i], "<b>" + HorseRace.NAMES[i] + "</b>",
                        "<yellow>Quote " + fmt(race.odds(i)) + "x",
                        "Form: " + "★".repeat((int) Math.round(race.probability(i) * 6 * 2.5)),
                        "<dark_gray>Klick = Einsatz auf dieses Pferd"), e -> {
                    if (RaceTrack.this.bet(player, h, bet)) player.closeInventory();
                });
            }
            set(4, Items.of(Material.SADDLE, "<yellow>So geht's", "Setz auf ein Pferd. Gewinnt es,",
                    "bekommst du Einsatz × Quote.", "Das Rennen startet 30 s nach der ersten Wette."));
            backButton(36);
            drawBetPanel();
            fill(filler());
        }
    }
}

package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.table.Fx;
import de.gambling.core.util.Msg;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * Wöchentliche Lotterie: Lose kaufen (/lotto kaufen [anzahl]), Ziehung jeden Sonntag 20:00 (Europe/Berlin).
 * Jedes Los ist eine Gewinnchance; der Gewinner bekommt den ganzen Pott (90 % der Losverkäufe + Startgeld).
 */
public final class Lottery implements CommandExecutor, TabCompleter {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("EEEE, dd.MM. 'um' HH:mm 'Uhr'", Locale.GERMANY);

    private final GamblingCore plugin;
    private final File file;
    private final Map<UUID, Integer> tickets = new LinkedHashMap<>();
    private long pot;
    private long nextDraw;
    private String lastWinner = "-";
    private long lastWin;
    private boolean drawing;
    private TextDisplay display;

    public Lottery(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "lottery.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        pot = y.getLong("pot", seed());
        nextDraw = y.getLong("next-draw", 0);
        lastWinner = y.getString("last-winner", "-");
        lastWin = y.getLong("last-win", 0);
        var t = y.getConfigurationSection("tickets");
        if (t != null) for (String k : t.getKeys(false)) tickets.put(UUID.fromString(k), t.getInt(k));
        if (nextDraw == 0) nextDraw = computeNextDraw(ZonedDateTime.now(ZONE));
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::check, 200L, 200L);
    }

    long seed() { return plugin.getConfig().getLong("lottery.seed", 1000); }
    long price() { return plugin.getConfig().getLong("lottery.ticket-price", 100); }

    /** Nächster Ziehungstermin (Wochentag/Uhrzeit aus der Config) nach dem gegebenen Zeitpunkt. */
    long computeNextDraw(ZonedDateTime now) {
        DayOfWeek day = DayOfWeek.valueOf(plugin.getConfig().getString("lottery.draw-day", "SUNDAY"));
        int hour = plugin.getConfig().getInt("lottery.draw-hour", 20);
        ZonedDateTime d = now.with(TemporalAdjusters.nextOrSame(day)).withHour(hour).withMinute(0).withSecond(0).withNano(0);
        if (!d.isAfter(now)) d = d.plusWeeks(1);
        return d.toInstant().toEpochMilli();
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("pot", pot);
        y.set("next-draw", nextDraw);
        y.set("last-winner", lastWinner);
        y.set("last-win", lastWin);
        for (var e : tickets.entrySet()) y.set("tickets." + e.getKey(), e.getValue());
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("lottery.yml: " + e.getMessage());
        }
    }

    public int totalTickets() {
        int n = 0;
        for (int v : tickets.values()) n += v;
        return n;
    }

    private String when() {
        return FMT.format(Instant.ofEpochMilli(nextDraw).atZone(ZONE));
    }

    // ------------------------------------------------------------------ Anzeige

    public void showAt(Location l) {
        if (display != null) display.remove();
        display = Fx.text(l, Msg.mm(""), 1.1f);
        update();
    }

    private void update() {
        if (display == null || !display.isValid()) return;
        display.text(Msg.mm("<yellow><b>✪ WOCHEN-LOTTO</b>\n<gold><b>" + Msg.coins(pot) + " ⛃</b>\n<gray>"
                + totalTickets() + " Lose • Ziehung " + when() + "\n<white>/lotto kaufen [anzahl]"
                + (lastWin > 0 ? "\n<dark_gray>Letzter Gewinner: " + lastWinner + " (" + Msg.coins(lastWin) + ")" : "")));
    }

    // ------------------------------------------------------------------ Ziehung

    private void check() {
        update();
        if (!drawing && System.currentTimeMillis() >= nextDraw) draw();
    }

    public void draw() {
        if (drawing) return;
        if (tickets.isEmpty()) {
            nextDraw = computeNextDraw(ZonedDateTime.now(ZONE));
            plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<yellow>Lotto:</yellow> keine Lose verkauft – der Pott wandert in die nächste Woche (" + Msg.money(pot) + ")."));
            save();
            return;
        }
        drawing = true;
        // Gewinner gewichtet nach Losen ziehen
        int total = totalTickets();
        int pick = CasinoGui.RNG.nextInt(total);
        UUID winner = null;
        for (var e : tickets.entrySet()) {
            pick -= e.getValue();
            if (pick < 0) { winner = e.getKey(); break; }
        }
        final UUID w = winner;
        List<UUID> names = new ArrayList<>(tickets.keySet());
        plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<yellow><b>✪ Die Lotto-Ziehung beginnt!</b></yellow> Pott: " + Msg.money(pot) + " – " + total + " Lose"));
        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                i++;
                String shown = plugin.economy().name(i < 20 ? names.get(CasinoGui.RNG.nextInt(names.size())) : w);
                for (Player p : plugin.getServer().getOnlinePlayers()) {
                    p.showTitle(Title.title(Msg.mm("<yellow>" + shown), Msg.mm("<gray>Lotto-Ziehung ..."),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(i < 20 ? 400 : 3000), Duration.ofMillis(i < 20 ? 0 : 500))));
                    p.playSound(p.getLocation(), i < 20 ? Sound.BLOCK_NOTE_BLOCK_HAT : Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.5f);
                }
                if (i >= 20) {
                    cancel();
                    finish(w);
                }
            }
        }.runTaskTimer(plugin, 20L, 5L);
    }

    private void finish(UUID winner) {
        long win = pot;
        plugin.economy().deposit(winner, win);
        lastWinner = plugin.economy().name(winner);
        lastWin = win;
        int t = tickets.getOrDefault(winner, 0);
        plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<gold><b>✪ LOTTO-GEWINNER:</b></gold> <yellow>" + lastWinner
                + "</yellow> gewinnt " + Msg.money(win) + "! <gray>(mit " + t + " Los" + (t == 1 ? "" : "en") + ")"));
        tickets.clear();
        pot = seed();
        nextDraw = computeNextDraw(ZonedDateTime.now(ZONE));
        drawing = false;
        save();
        update();
    }

    // ------------------------------------------------------------------ /lotto

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        if (sub.equals("ziehen") && sender.hasPermission("gambling.admin")) {
            draw();
            return true;
        }
        if (!(sender instanceof Player p)) return true;
        switch (sub) {
            case "kaufen", "buy" -> {
                int n = 1;
                if (args.length > 1) {
                    try { n = Integer.parseInt(args[1]); } catch (NumberFormatException ignored) {}
                }
                int max = plugin.getConfig().getInt("lottery.max-tickets", 100);
                int have = tickets.getOrDefault(p.getUniqueId(), 0);
                n = Math.max(1, Math.min(n, max - have));
                if (have >= max) { Msg.send(p, "<red>Maximal " + max + " Lose pro Woche."); return true; }
                if (drawing) { Msg.send(p, "<red>Die Ziehung läuft gerade."); return true; }
                long cost = price() * n;
                if (!plugin.economy().withdraw(p.getUniqueId(), cost)) { Msg.send(p, "<red>" + n + " Lose kosten " + Msg.money(cost) + "."); return true; }
                tickets.merge(p.getUniqueId(), n, Integer::sum);
                pot += Math.round(cost * 0.9);
                plugin.jackpot().onBet(p, cost / 10); // 10 % -> Casino-Jackpot
                save();
                update();
                int mine = tickets.get(p.getUniqueId());
                Msg.send(p, "Du hast <yellow>" + n + "</yellow> Los" + (n == 1 ? "" : "e") + " gekauft (jetzt " + mine + "). Gewinnchance: <yellow>"
                        + String.format(Locale.GERMANY, "%.1f", 100.0 * mine / totalTickets()) + " %</yellow> – Pott " + Msg.money(pot));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_YES, 1f, 1.2f);
            }
            default -> {
                int mine = tickets.getOrDefault(p.getUniqueId(), 0);
                Msg.send(p, "<yellow><b>✪ Wochen-Lotto</b></yellow> – Pott " + Msg.money(pot) + ", " + totalTickets() + " Lose verkauft");
                Msg.send(p, "Ziehung: <white>" + when() + "</white>. Ein Los kostet " + Msg.money(price()) + ".");
                Msg.send(p, "Deine Lose: <yellow>" + mine + "</yellow>" + (mine > 0 ? " (Chance " + String.format(Locale.GERMANY, "%.1f", 100.0 * mine / totalTickets()) + " %)" : "")
                        + " – <yellow>/lotto kaufen [anzahl]");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 ? List.of("kaufen") : args.length == 2 ? List.of("1", "5", "10") : List.of();
    }
}

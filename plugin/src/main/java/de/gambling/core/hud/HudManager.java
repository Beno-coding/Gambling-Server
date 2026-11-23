package de.gambling.core.hud;

import de.gambling.core.GamblingCore;
import de.gambling.core.economy.Economy;
import de.gambling.core.util.Msg;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Sidebar-Scoreboard (flackerfrei über Score-Namen) und Tablist. */
public final class HudManager implements Listener, CommandExecutor {

    private static final int LINES = 15;

    private final GamblingCore plugin;
    private final Set<UUID> hidden = new HashSet<>();

    public HudManager(GamblingCore plugin) {
        this.plugin = plugin;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::updateAll, 20L, 20L);
    }

    public enum Area {
        LOBBY("<yellow>", "Lobby"), CASINO("<gold>", "Casino"), ATTACK("<green>", "Gambling-Attack"),
        NETHER("<red>", "Nether"), END("<light_purple>", "End"), TNT("<red>", "TNT-Wars"), BEDWARS("<aqua>", "Bedwars"), GUNFIGHT("<gold>", "Gunfight"), OTHER("<gray>", "?");

        final String color, label;

        Area(String color, String label) {
            this.color = color;
            this.label = label;
        }
    }

    public Area area(Player p) {
        World w = p.getWorld();
        var worlds = plugin.worlds();
        if (w.equals(worlds.lobby())) return Area.LOBBY;
        if (w.equals(worlds.casino())) return Area.CASINO;
        if (w.getName().equals(de.gambling.core.lobby.TntWars.WORLD)) return Area.TNT;
        if (w.getName().equals(de.gambling.core.lobby.Bedwars.WORLD)) return Area.BEDWARS;
        if (w.getName().equals(de.gambling.core.lobby.Gunfight.WORLD)) return Area.GUNFIGHT;
        if (worlds.isAttack(w)) {
            return switch (w.getEnvironment()) {
                case NETHER -> Area.NETHER;
                case THE_END -> Area.END;
                default -> Area.ATTACK;
            };
        }
        return Area.OTHER;
    }

    /** Erzeugt die Zeilen (oben nach unten). Package-private für Tests/Erweiterungen. */
    List<String> lines(Player p) {
        if (plugin.bedwars() != null) {
            List<String> bw = plugin.bedwars().sidebar(p);
            if (bw != null) return bw;
        }
        if (plugin.gunfight() != null) {
            List<String> gf = plugin.gunfight().sidebar(p);
            if (gf != null) return gf;
        }
        Economy eco = plugin.economy();
        UUID id = p.getUniqueId();
        Area a = area(p);
        long net = eco.casinoNet(id);
        long today = LocalDate.now(ZoneId.of("Europe/Berlin")).toEpochDay();
        Long last = eco.lastDaily(id);
        boolean dailyReady = last == null || last != today;
        String footer = plugin.getConfig().getString("hud.footer", "<dark_gray>/games • /daily • /money");
        return List.of(
                "<dark_gray>" + "─".repeat(14),
                "<gray>Bereich",
                " " + a.color + "<b>" + a.label + "</b>",
                " ",
                "<gray>Konto",
                " " + Msg.money(eco.balance(id)),
                "<gray>Casino-Bilanz",
                " " + (net >= 0 ? "<green>+" : "<red>") + Msg.coins(net),
                "<gray>Rang " + plugin.ranks().of(id).tag(),
                dailyReady ? "<green>✔ /daily bereit!" : "<dark_gray>/daily morgen wieder",
                footer
        );
    }

    private void setup(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o = sb.registerNewObjective("gc_hud", Criteria.DUMMY,
                Msg.mm("<gradient:gold:yellow><b>✦ GAMBLING ✦</b></gradient>"));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        o.numberFormat(NumberFormat.blank());
        p.setScoreboard(sb);
    }

    public void update(Player p) {
        // Tablist
        Area a = area(p);
        p.playerListName(Msg.mm(a.color + "● " + plugin.teams().tag(p.getUniqueId()) + "<" + plugin.ranks().of(p.getUniqueId()).color() + ">" + p.getName()));
        int online = Bukkit.getOnlinePlayers().size();
        p.sendPlayerListHeaderAndFooter(
                Msg.mm("\n<gradient:gold:yellow><b>GAMBLING SERVER</b></gradient>\n<gray>Lobby <dark_gray>• <gold>Casino <dark_gray>• <green>Gambling-Attack\n"),
                Msg.mm("\n<light_purple>★ Jackpot: <gold>" + Msg.coins(plugin.jackpot().pool()) + " ⛃\n<gray>Online: <white>" + online + "<gray>/<white>" + Bukkit.getMaxPlayers()
                        + " <dark_gray>| <gray>Ping: <white>" + p.getPing() + "ms\n<dark_gray>/hud blendet die Sidebar aus\n"));

        // Sidebar
        if (hidden.contains(p.getUniqueId())) return;
        Objective o = p.getScoreboard().getObjective("gc_hud");
        if (o == null) {
            setup(p);
            o = p.getScoreboard().getObjective("gc_hud");
        }
        List<String> l = lines(p);
        int n = Math.min(LINES, l.size());
        for (int i = 0; i < LINES; i++) {
            var score = o.getScore("line" + i);
            if (i >= n) {
                if (score.isScoreSet()) score.resetScore();
                continue;
            }
            if (!score.isScoreSet() || score.getScore() != n - i) score.setScore(n - i);
            Component c = Msg.mm(l.get(i));
            if (!c.equals(score.customName())) score.customName(c);
        }
    }

    private void updateAll() {
        for (Player p : Bukkit.getOnlinePlayers()) update(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (plugin.getConfig().getBoolean("hud.sidebar", true)) setup(e.getPlayer());
        else hidden.add(e.getPlayer().getUniqueId());
        plugin.getServer().getScheduler().runTask(plugin, () -> update(e.getPlayer()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        hidden.remove(e.getPlayer().getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (hidden.remove(p.getUniqueId())) {
            setup(p);
            update(p);
            Msg.send(p, "Sidebar <green>an");
        } else {
            hidden.add(p.getUniqueId());
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            Msg.send(p, "Sidebar <red>aus</red> <dark_gray>(/hud zum Einblenden)");
        }
        return true;
    }
}

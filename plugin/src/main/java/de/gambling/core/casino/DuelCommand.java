package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.*;

/**
 * Münzwurf-Duell zwischen zwei Spielern: /cf <spieler> <betrag>, /cf accept|deny <spieler>.
 * Der Gewinner bekommt beide Einsätze minus 2 % (wandert in den Jackpot).
 */
public final class DuelCommand implements CommandExecutor, TabCompleter {

    private record Challenge(UUID from, UUID to, long amount, long created) {}

    private final GamblingCore plugin;
    /** Ziel -> offene Herausforderungen (nach Herausforderer). */
    private final Map<UUID, Map<UUID, Challenge>> open = new HashMap<>();

    public DuelCommand(GamblingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (args.length >= 2 && (args[0].equalsIgnoreCase("accept") || args[0].equalsIgnoreCase("annehmen"))) {
            accept(p, args[1]);
            return true;
        }
        if (args.length >= 2 && (args[0].equalsIgnoreCase("deny") || args[0].equalsIgnoreCase("ablehnen"))) {
            Player from = Bukkit.getPlayerExact(args[1]);
            var m = open.get(p.getUniqueId());
            if (from != null && m != null && m.remove(from.getUniqueId()) != null) {
                Msg.send(p, "Duell abgelehnt.");
                Msg.send(from, "<yellow>" + p.getName() + "</yellow> hat dein Münzwurf-Duell abgelehnt.");
            }
            return true;
        }
        if (args.length < 2) {
            Msg.send(p, "<yellow>/cf <spieler> <betrag></yellow> – fordere jemanden zum Münzwurf heraus (Gewinner nimmt alles).");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || target.equals(p)) {
            Msg.send(p, "<red>Spieler nicht gefunden.");
            return true;
        }
        long amount;
        try {
            amount = Long.parseLong(args[1].replace(".", "").toLowerCase().replace("k", "000"));
        } catch (NumberFormatException e) {
            amount = -1;
        }
        long min = plugin.getConfig().getLong("casino.min-bet", 10), max = plugin.getConfig().getLong("casino.max-bet", 100000);
        if (amount < min || amount > max) {
            Msg.send(p, "<red>Einsatz zwischen " + Msg.money(min) + " und " + Msg.money(max) + ".");
            return true;
        }
        if (!plugin.economy().has(p.getUniqueId(), amount)) {
            Msg.send(p, "<red>So viel hast du nicht.");
            return true;
        }
        open.computeIfAbsent(target.getUniqueId(), k -> new HashMap<>())
                .put(p.getUniqueId(), new Challenge(p.getUniqueId(), target.getUniqueId(), amount, System.currentTimeMillis()));
        Msg.send(p, "Herausforderung an <yellow>" + target.getName() + "</yellow> über " + Msg.money(amount) + " gesendet (60 s).");
        target.sendMessage(Msg.mm(Msg.PREFIX + "<yellow>" + p.getName() + "</yellow> fordert dich zum <gold>Münzwurf</gold> um " + Msg.money(amount) + " heraus! ")
                .append(Msg.mm("<green><b>[Annehmen]</b>").clickEvent(ClickEvent.runCommand("/cf accept " + p.getName()))
                        .hoverEvent(HoverEvent.showText(Msg.mm("<gray>Klick zum Annehmen"))))
                .append(Msg.mm(" "))
                .append(Msg.mm("<red><b>[Ablehnen]</b>").clickEvent(ClickEvent.runCommand("/cf deny " + p.getName()))));
        target.playSound(target.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.2f);
        return true;
    }

    private void accept(Player p, String fromName) {
        Player from = Bukkit.getPlayerExact(fromName);
        var m = open.get(p.getUniqueId());
        Challenge c = (from == null || m == null) ? null : m.remove(from.getUniqueId());
        if (c == null || System.currentTimeMillis() - c.created() > 60_000) {
            Msg.send(p, "<red>Keine gültige Herausforderung von " + fromName + ".");
            return;
        }
        long a = c.amount();
        if (!plugin.economy().has(from.getUniqueId(), a)) {
            Msg.send(p, "<red>" + from.getName() + " hat nicht mehr genug Coins.");
            return;
        }
        if (!plugin.economy().withdraw(p.getUniqueId(), a)) {
            Msg.send(p, "<red>Du hast nicht genug Coins.");
            return;
        }
        plugin.economy().withdraw(from.getUniqueId(), a);
        boolean fromWins = CasinoGui.RNG.nextBoolean();
        Player winner = fromWins ? from : p, loser = fromWins ? p : from;
        long pot = a * 2;
        long fee = Math.round(pot * 0.02);
        plugin.jackpot().onBet(p, a);
        plugin.jackpot().onBet(from, a);

        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                i++;
                String face = i % 2 == 0 ? "<gold><b>KOPF</b>" : "<white><b>ZAHL</b>";
                for (Player x : List.of(p, from)) {
                    if (!x.isOnline()) continue;
                    x.showTitle(Title.title(Msg.mm(face), Msg.mm("<gray>" + from.getName() + " vs. " + p.getName()),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(400), Duration.ZERO)));
                    x.playSound(x.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 1.6f);
                }
                if (i >= 12) {
                    cancel();
                    plugin.economy().deposit(winner.getUniqueId(), pot - fee);
                    plugin.economy().recordCasino(winner.getUniqueId(), a - fee);
                    plugin.economy().recordCasino(loser.getUniqueId(), -a);
                    for (Player x : List.of(winner, loser)) {
                        if (!x.isOnline()) continue;
                        boolean won = x.equals(winner);
                        x.showTitle(Title.title(Msg.mm(won ? "<green><b>Gewonnen!</b>" : "<red><b>Verloren</b>"),
                                Msg.mm(won ? "<gold>+" + Msg.money(pot - fee - a) : "<gray>" + winner.getName() + " nimmt den Pott")));
                        x.playSound(x.getLocation(), won ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                    }
                    plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<yellow>" + winner.getName() + "</yellow> gewinnt das Münzwurf-Duell gegen <yellow>"
                            + loser.getName() + "</yellow> um " + Msg.money(pot) + "!"));
                }
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("accept", "deny")) if (s.startsWith(args[0].toLowerCase())) out.add(s);
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase().startsWith(args[0].toLowerCase()) && !p.equals(sender)) out.add(p.getName());
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("accept") || args[0].equalsIgnoreCase("deny"))) {
            var m = sender instanceof Player p ? open.get(p.getUniqueId()) : null;
            if (m != null) for (UUID id : m.keySet()) { Player x = Bukkit.getPlayer(id); if (x != null) out.add(x.getName()); }
        }
        return out;
    }
}

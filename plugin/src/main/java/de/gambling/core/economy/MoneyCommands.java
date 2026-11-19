package de.gambling.core.economy;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class MoneyCommands implements CommandExecutor, TabCompleter {

    private final GamblingCore plugin;

    public MoneyCommands(GamblingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Economy eco = plugin.economy();
        switch (command.getName()) {
            case "money" -> {
                if (args.length >= 1) {
                    UUID id = resolve(args[0]);
                    if (id == null) { Msg.send(sender, "<red>Spieler nicht gefunden."); return true; }
                    Msg.send(sender, "<yellow>" + eco.name(id) + "</yellow> hat " + Msg.money(eco.balance(id)) + ".");
                } else if (sender instanceof Player p) {
                    Msg.send(p, "Dein Kontostand: " + Msg.money(eco.balance(p.getUniqueId()))
                            + " <dark_gray>(Casino-Bilanz: " + signed(eco.casinoNet(p.getUniqueId())) + "<dark_gray>)");
                } else {
                    Msg.send(sender, "/money <spieler>");
                }
            }
            case "pay" -> {
                if (!(sender instanceof Player p)) { Msg.send(sender, "Nur für Spieler."); return true; }
                if (args.length < 2) { Msg.send(p, "<red>/pay <spieler> <betrag>"); return true; }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) { Msg.send(p, "<red>Der Spieler ist nicht online."); return true; }
                if (target.equals(p)) { Msg.send(p, "<red>Du kannst dir nicht selbst Geld schicken."); return true; }
                long amount = parse(args[1]);
                if (amount <= 0) { Msg.send(p, "<red>Ungültiger Betrag."); return true; }
                if (!eco.withdraw(p.getUniqueId(), amount)) { Msg.send(p, "<red>Du hast nicht genug Coins."); return true; }
                eco.ensure(target.getUniqueId(), target.getName());
                eco.deposit(target.getUniqueId(), amount);
                Msg.send(p, "Du hast <yellow>" + target.getName() + "</yellow> " + Msg.money(amount) + " überwiesen.");
                Msg.send(target, "<yellow>" + p.getName() + "</yellow> hat dir " + Msg.money(amount) + " überwiesen.");
            }
            case "baltop" -> {
                Msg.send(sender, "<gold><b>Reichste Spieler</b>");
                int i = 1;
                for (var e : eco.top(10)) {
                    sender.sendMessage(Msg.mm("  <yellow>#" + i++ + "</yellow> <white>" + eco.name(e.getKey()) + "</white> <dark_gray>-</dark_gray> " + Msg.money(e.getValue())));
                }
            }
            case "eco" -> {
                if (args.length < 3) { Msg.send(sender, "<red>/eco <give|take|set> <spieler> <betrag>"); return true; }
                UUID id = resolve(args[1]);
                if (id == null) { Msg.send(sender, "<red>Spieler nicht gefunden."); return true; }
                long amount = parse(args[2]);
                if (amount < 0) { Msg.send(sender, "<red>Ungültiger Betrag."); return true; }
                switch (args[0].toLowerCase()) {
                    case "give" -> eco.deposit(id, amount);
                    case "take" -> eco.set(id, eco.balance(id) - amount);
                    case "set" -> eco.set(id, amount);
                    default -> { Msg.send(sender, "<red>give, take oder set"); return true; }
                }
                Msg.send(sender, "Neuer Kontostand von <yellow>" + eco.name(id) + "</yellow>: " + Msg.money(eco.balance(id)));
            }
            default -> { return false; }
        }
        return true;
    }

    private UUID resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            plugin.economy().ensure(online.getUniqueId(), online.getName());
            return online.getUniqueId();
        }
        return plugin.economy().findByName(name);
    }

    static long parse(String s) {
        try {
            String t = s.toLowerCase().replace(".", "").replace("_", "");
            long mult = 1;
            if (t.endsWith("k")) { mult = 1_000; t = t.substring(0, t.length() - 1); }
            else if (t.endsWith("m")) { mult = 1_000_000; t = t.substring(0, t.length() - 1); }
            return Math.multiplyExact(Long.parseLong(t), mult);
        } catch (NumberFormatException | ArithmeticException e) {
            return -1;
        }
    }

    private static String signed(long v) {
        return (v >= 0 ? "<green>+" : "<red>") + Msg.coins(v);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (command.getName().equals("eco") && args.length == 1) {
            for (String s : List.of("give", "take", "set")) if (s.startsWith(args[0].toLowerCase())) out.add(s);
            return out;
        }
        int nameArg = command.getName().equals("eco") ? 2 : 1;
        if (args.length == nameArg) {
            for (Player p : Bukkit.getOnlinePlayers())
                if (p.getName().toLowerCase().startsWith(args[nameArg - 1].toLowerCase())) out.add(p.getName());
        }
        return out;
    }
}

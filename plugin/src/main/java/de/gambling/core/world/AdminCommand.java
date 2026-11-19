package de.gambling.core.world;

import de.gambling.core.GamblingCore;
import de.gambling.core.lobby.HubListener;
import de.gambling.core.util.Msg;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class AdminCommand implements CommandExecutor, TabCompleter {

    private final GamblingCore plugin;

    public AdminCommand(GamblingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            Msg.send(sender, "/gc rebuild <lobby|casino|attack> <dark_gray>- Bereich neu bauen");
            Msg.send(sender, "/gc build <dark_gray>- Baumodus in Lobby/Casino umschalten");
            Msg.send(sender, "/gc setattackspawn <dark_gray>- Attack-Spawn hierher verlegen");
            Msg.send(sender, "/gc reload <dark_gray>- config.yml neu laden");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "rebuild" -> {
                if (args.length < 2) { Msg.send(sender, "<red>/gc rebuild <lobby|casino|attack>"); return true; }
                try {
                    plugin.worlds().rebuild(args[1].toLowerCase());
                    Msg.send(sender, "<green>" + args[1] + " wurde neu gebaut.");
                } catch (IllegalArgumentException e) {
                    Msg.send(sender, "<red>Unbekannt: " + args[1]);
                }
            }
            case "build" -> {
                if (!(sender instanceof Player p)) return true;
                if (!plugin.worlds().isHub(p.getWorld())) { Msg.send(p, "<red>Nur in Lobby/Casino."); return true; }
                boolean on = HubListener.toggleBuild(p);
                if (on) {
                    p.getInventory().clear();
                    p.setGameMode(GameMode.CREATIVE);
                } else {
                    p.setGameMode(GameMode.ADVENTURE);
                    de.gambling.core.lobby.HubKit.give(p);
                }
                Msg.send(p, "Baumodus " + (on ? "<green>an" : "<red>aus"));
            }
            case "setattackspawn" -> {
                if (!(sender instanceof Player p)) return true;
                if (!plugin.worlds().isAttack(p.getWorld()) || !p.getWorld().equals(plugin.worlds().attack())) {
                    Msg.send(p, "<red>Stell dich in die Gambling-Attack Oberwelt.");
                    return true;
                }
                plugin.worlds().setAttackSpawn(p.getLocation());
                Msg.send(p, "<green>Neuer Spawn gebaut.");
            }
            case "reload" -> {
                plugin.reloadConfig();
                Msg.send(sender, "<green>Config neu geladen.");
            }
            default -> Msg.send(sender, "<red>Unbekannter Unterbefehl.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> opts = args.length == 1 ? List.of("rebuild", "build", "setattackspawn", "reload")
                : args.length == 2 && args[0].equalsIgnoreCase("rebuild") ? List.of("lobby", "casino", "attack", "parkour") : List.of();
        List<String> out = new ArrayList<>();
        for (String o : opts) if (o.startsWith(args[args.length - 1].toLowerCase())) out.add(o);
        return out;
    }
}

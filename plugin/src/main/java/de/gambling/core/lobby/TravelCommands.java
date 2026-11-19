package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class TravelCommands implements CommandExecutor {
    private final GamblingCore plugin;

    public TravelCommands(GamblingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Nur für Spieler.");
            return true;
        }
        switch (command.getName()) {
            case "lobby" -> plugin.travel().toLobby(p);
            case "casino" -> plugin.travel().toCasino(p);
            case "attack" -> plugin.travel().toAttack(p);
            default -> { return false; }
        }
        return true;
    }
}

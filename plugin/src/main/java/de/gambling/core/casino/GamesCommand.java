package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class GamesCommand implements CommandExecutor {
    private final GamblingCore plugin;

    public GamesCommand(GamblingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player p) GamesMenu.openChecked(plugin, p);
        return true;
    }
}

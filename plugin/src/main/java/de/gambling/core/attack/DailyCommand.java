package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import de.gambling.core.economy.Economy;
import de.gambling.core.util.Msg;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.LocalDate;
import java.time.ZoneId;

/** /daily – einmal pro Kalendertag (Europe/Berlin), mit Streak-Bonus. */
public final class DailyCommand implements CommandExecutor {

    private final GamblingCore plugin;

    public DailyCommand(GamblingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        claim(plugin, p);
        return true;
    }

    public static void claim(GamblingCore plugin, Player p) {
        Economy eco = plugin.economy();
        long today = LocalDate.now(ZoneId.of("Europe/Berlin")).toEpochDay();
        Long last = eco.lastDaily(p.getUniqueId());
        if (last != null && last == today) {
            Msg.send(p, "<red>Du hast deinen Tagesbonus heute schon abgeholt. Komm morgen wieder!");
            return;
        }
        int streak = (last != null && last == today - 1) ? eco.dailyStreak(p.getUniqueId()) + 1 : 1;
        int max = plugin.getConfig().getInt("economy.daily-streak-max", 7);
        long amount = plugin.getConfig().getLong("economy.daily-reward", 250)
                + plugin.getConfig().getLong("economy.daily-streak-bonus", 50) * (Math.min(streak, max) - 1);
        eco.deposit(p.getUniqueId(), amount);
        eco.setDaily(p.getUniqueId(), today, streak);
        Msg.send(p, "<green>Tagesbonus:</green> +" + Msg.money(amount) + " <dark_gray>(Streak: <yellow>" + streak + " Tag" + (streak == 1 ? "" : "e") + "</yellow>)");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
    }
}

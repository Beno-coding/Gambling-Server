package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.io.File;
import java.io.IOException;

/**
 * Progressiver Server-Jackpot: Ein kleiner Teil jedes Einsatzes wandert in den Pool.
 * Gewonnen wird er mit 3 Nethersternen am Slot-Automaten oder zufällig als "Mystery Jackpot".
 */
public final class Jackpot {

    private final GamblingCore plugin;
    private final File file;
    private long pool;
    private String lastWinner = "-";
    private long lastWin;
    private TextDisplay display;

    public Jackpot(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "jackpot.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        pool = y.getLong("pool", seed());
        lastWinner = y.getString("last-winner", "-");
        lastWin = y.getLong("last-win", 0);
    }

    private long seed() {
        return plugin.getConfig().getLong("jackpot.seed", 5000);
    }

    public long pool() { return pool; }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("pool", pool);
        y.set("last-winner", lastWinner);
        y.set("last-win", lastWin);
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("jackpot.yml: " + e.getMessage());
        }
    }

    /** Nach jedem erfolgreich abgebuchten Einsatz aufrufen. */
    public void onBet(Player p, long stake) {
        double pct = plugin.getConfig().getDouble("jackpot.percent", 1.0);
        pool += Math.max(1, Math.round(stake * pct / 100.0));
        double chance = plugin.getConfig().getDouble("jackpot.mystery-chance", 1.0 / 4000);
        // Größere Einsätze haben eine etwas höhere Chance (max. x5)
        double factor = Math.min(5, Math.max(0.2, stake / 500.0));
        if (CasinoGui.RNG.nextDouble() < chance * factor) win(p, "Mystery Jackpot");
    }

    public void win(Player p, String how) {
        long amount = pool;
        pool = seed();
        lastWinner = p.getName();
        lastWin = amount;
        plugin.economy().deposit(p.getUniqueId(), amount);
        plugin.economy().recordCasino(p.getUniqueId(), amount);
        save();
        plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<light_purple><b>★ JACKPOT ★</b></light_purple> <yellow>" + p.getName()
                + "</yellow> knackt den " + how + " und gewinnt " + Msg.money(amount) + "!"));
        for (Player o : plugin.getServer().getOnlinePlayers()) {
            o.showTitle(Title.title(Msg.mm("<light_purple><b>★ JACKPOT ★</b>"), Msg.mm("<yellow>" + p.getName() + " <gray>gewinnt " + Msg.money(amount))));
            o.playSound(o.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 120, 0.6, 1, 0.6);
    }

    /** Hologramm über dem Casino-Mittelgang. */
    public void showAt(Location l) {
        if (display != null) display.remove();
        display = de.gambling.core.casino.table.Fx.text(l, Msg.mm(""), 1.6f);
        update();
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::update, 40L, 40L);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::save, 20L * 60, 20L * 60);
    }

    private void update() {
        if (display == null || !display.isValid()) return;
        display.text(Msg.mm("<light_purple><b>★ JACKPOT ★</b>\n<gold><b>" + Msg.coins(pool) + " ⛃</b>\n"
                + "<gray>3× Netherstern am Automaten – oder Glück!"
                + (lastWin > 0 ? "\n<dark_gray>Zuletzt: " + lastWinner + " (" + Msg.coins(lastWin) + ")" : "")));
    }
}

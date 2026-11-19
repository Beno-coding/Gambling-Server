package de.gambling.core;

import org.bukkit.entity.Player;

import java.util.UUID;

/** Ränge nach Kontostand – wer verzockt, steigt auch wieder ab. Admins (OP) haben einen eigenen Rang. */
public final class Ranks {

    public record Rank(String name, String color, long min) {
        public String tag() {
            return "<" + color + ">" + name + "</" + color + ">";
        }
    }

    public static final Rank[] RANKS = {
            new Rank("Neuling", "gray", 0),
            new Rank("Spieler", "white", 2_500),
            new Rank("Zocker", "aqua", 10_000),
            new Rank("High Roller", "gold", 50_000),
            new Rank("Wal", "light_purple", 250_000),
            new Rank("Casino-Legende", "red", 1_000_000),
    };
    public static final Rank ADMIN = new Rank("Admin", "dark_red", -1);

    private final GamblingCore plugin;

    public Ranks(GamblingCore plugin) {
        this.plugin = plugin;
    }

    public static Rank forBalance(long balance) {
        Rank r = RANKS[0];
        for (Rank x : RANKS) if (balance >= x.min()) r = x;
        return r;
    }

    public Rank of(UUID id) {
        Player p = plugin.getServer().getPlayer(id);
        if (p != null && p.isOp() && plugin.getConfig().getBoolean("ranks.show-admin", true)) return ADMIN;
        return forBalance(plugin.economy().balance(id));
    }

    /** "<gray>[Neuling]</gray> " */
    public String prefix(UUID id) {
        Rank r = of(id);
        return "<dark_gray>[</dark_gray>" + r.tag() + "<dark_gray>]</dark_gray> ";
    }

    /** Nächster Rang (oder null). */
    public static Rank next(long balance) {
        for (Rank x : RANKS) if (x.min() > balance) return x;
        return null;
    }
}

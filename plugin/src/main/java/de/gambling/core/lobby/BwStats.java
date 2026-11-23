package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Dauerhafte Bedwars-Statistik (plugins/GamblingCore/bedwars-stats.yml). */
final class BwStats {

    private final GamblingCore plugin;
    private final File file;
    private final YamlConfiguration yml;

    BwStats(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bedwars-stats.yml");
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    void record(UUID id, String name, boolean won, int kills, int finals, int beds, int deaths, boolean finalDeath) {
        String k = id.toString() + ".";
        if (name != null) yml.set(k + "name", name);
        add(k + "games", 1);
        if (won) add(k + "wins", 1);
        add(k + "kills", kills);
        add(k + "finals", finals);
        add(k + "beds", beds);
        add(k + "deaths", deaths);
        if (finalDeath) add(k + "final-deaths", 1);
        // Siegesserie
        yml.set(k + "streak", won ? yml.getInt(k + "streak") + 1 : 0);
        yml.set(k + "best-streak", Math.max(yml.getInt(k + "best-streak"), yml.getInt(k + "streak")));
    }

    private void add(String path, int n) { yml.set(path, yml.getInt(path) + n); }

    void save() {
        try { yml.save(file); } catch (IOException e) { plugin.getLogger().warning("Bedwars-Statistik nicht gespeichert: " + e.getMessage()); }
    }

    int get(UUID id, String key) { return yml.getInt(id + "." + key); }

    void show(Player to, String name) {
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(name);
        UUID id = op != null ? op.getUniqueId() : null;
        if (id == null || !yml.contains(id.toString())) { Msg.send(to, "<gray>Noch keine Bedwars-Statistik für <white>" + name + "</white>."); return; }
        String k = id + ".";
        int kills = yml.getInt(k + "kills"), finals = yml.getInt(k + "finals"), deaths = yml.getInt(k + "deaths"), fd = yml.getInt(k + "final-deaths");
        int games = yml.getInt(k + "games"), wins = yml.getInt(k + "wins");
        Msg.send(to, "<aqua><b>Bedwars-Statistik</b></aqua> <white>" + yml.getString(k + "name", name));
        Msg.send(to, "<gray>Siege: <gold>" + wins + "</gold> / " + games + " Spiele <dark_gray>(" + (games == 0 ? 0 : wins * 100 / games) + " %)"
                + " <gray>• Serie: <white>" + yml.getInt(k + "streak") + " <gray>(Rekord " + yml.getInt(k + "best-streak") + ")");
        Msg.send(to, "<gray>Kills: <white>" + kills + " <gray>• Finale Kills: <white>" + finals + " <gray>• Betten: <white>" + yml.getInt(k + "beds"));
        Msg.send(to, "<gray>K/D: <white>" + ratio(kills, deaths) + " <gray>• Finale K/D: <white>" + ratio(finals, fd));
    }

    private static String ratio(int a, int b) {
        return b == 0 ? String.valueOf(a) : String.format(java.util.Locale.GERMANY, "%.2f", a / (double) b);
    }

    /** Für die Lobby-Bestenliste: [Name, Siege, finale Kills]. */
    List<String[]> topWins(int n) {
        List<String> ids = new ArrayList<>(yml.getKeys(false));
        ids.sort((a, b) -> yml.getInt(b + ".wins") != yml.getInt(a + ".wins")
                ? Integer.compare(yml.getInt(b + ".wins"), yml.getInt(a + ".wins"))
                : Integer.compare(yml.getInt(b + ".finals"), yml.getInt(a + ".finals")));
        List<String[]> out = new ArrayList<>();
        for (String id : ids.subList(0, Math.min(n, ids.size())))
            out.add(new String[]{yml.getString(id + ".name", "?"), String.valueOf(yml.getInt(id + ".wins")), String.valueOf(yml.getInt(id + ".finals"))});
        return out;
    }

    void top(Player to) {
        List<String> ids = new ArrayList<>(yml.getKeys(false));
        ids.sort((a, b) -> Integer.compare(yml.getInt(b + ".wins"), yml.getInt(a + ".wins")) != 0
                ? Integer.compare(yml.getInt(b + ".wins"), yml.getInt(a + ".wins"))
                : Integer.compare(yml.getInt(b + ".finals"), yml.getInt(a + ".finals")));
        Msg.send(to, "<aqua><b>Bedwars – Bestenliste</b></aqua> <gray>(nach Siegen)");
        if (ids.isEmpty()) { Msg.send(to, "<gray>Noch keine Runden gespielt."); return; }
        for (int i = 0; i < Math.min(10, ids.size()); i++) {
            ConfigurationSection s = yml.getConfigurationSection(ids.get(i));
            if (s == null) continue;
            Msg.send(to, "<yellow>" + (i + 1) + ".</yellow> <white>" + s.getString("name", "?") + " <gray>– <gold>" + s.getInt("wins") + " Siege</gold>, "
                    + s.getInt("finals") + " finale Kills, " + s.getInt("beds") + " Betten");
        }
    }
}

package de.gambling.core.economy;

import de.gambling.core.GamblingCore;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Einfache, eigene Economy (ganze Coins). Wird in plugins/GamblingCore/balances.yml gespeichert.
 * Alle Aufrufe passieren auf dem Main-Thread.
 */
public final class Economy {

    private final GamblingCore plugin;
    private final File file;
    private final Map<UUID, Long> balances = new ConcurrentHashMap<>();
    private final Map<UUID, String> names = new ConcurrentHashMap<>();
    /** Statistik: Gesamtgewinn/-verlust im Casino pro Spieler. */
    private final Map<UUID, Long> casinoNet = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastDaily = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> dailyStreak = new ConcurrentHashMap<>();
    private boolean dirty;

    public Economy(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "balances.yml");
    }

    public String currency() {
        return plugin.getConfig().getString("economy.currency-name", "Coins");
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("players");
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                balances.put(id, s.getLong(key + ".balance"));
                String n = s.getString(key + ".name");
                if (n != null) names.put(id, n);
                casinoNet.put(id, s.getLong(key + ".casino-net"));
                if (s.contains(key + ".last-daily")) lastDaily.put(id, s.getLong(key + ".last-daily"));
                dailyStreak.put(id, s.getInt(key + ".daily-streak"));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : balances.entrySet()) {
            String k = "players." + e.getKey();
            y.set(k + ".balance", e.getValue());
            y.set(k + ".name", names.get(e.getKey()));
            y.set(k + ".casino-net", casinoNet.getOrDefault(e.getKey(), 0L));
            if (lastDaily.containsKey(e.getKey())) y.set(k + ".last-daily", lastDaily.get(e.getKey()));
            y.set(k + ".daily-streak", dailyStreak.getOrDefault(e.getKey(), 0));
        }
        try {
            plugin.getDataFolder().mkdirs();
            File tmp = new File(file.getParentFile(), "balances.yml.tmp");
            y.save(tmp);
            if (!tmp.renameTo(file)) {
                y.save(file);
                tmp.delete();
            }
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Konnte balances.yml nicht speichern: " + ex.getMessage());
        }
    }

    public void saveIfDirty() {
        if (dirty) save();
    }

    /** Legt ein Konto an, falls noch keins existiert. */
    public void ensure(UUID id, String name) {
        if (name != null) names.put(id, name);
        if (!balances.containsKey(id)) {
            balances.put(id, plugin.getConfig().getLong("economy.start-balance", 1000));
        }
        dirty = true;
    }

    public boolean hasAccount(UUID id) {
        return balances.containsKey(id);
    }

    public long balance(UUID id) {
        return balances.getOrDefault(id, 0L);
    }

    public boolean has(UUID id, long amount) {
        return balance(id) >= amount;
    }

    public boolean withdraw(UUID id, long amount) {
        if (amount < 0) return false;
        long b = balance(id);
        if (b < amount) return false;
        balances.put(id, b - amount);
        dirty = true;
        return true;
    }

    public void deposit(UUID id, long amount) {
        if (amount < 0) throw new IllegalArgumentException("negativ");
        balances.merge(id, amount, Long::sum);
        dirty = true;
    }

    public void set(UUID id, long amount) {
        balances.put(id, Math.max(0, amount));
        dirty = true;
    }

    public String name(UUID id) {
        return names.getOrDefault(id, id.toString().substring(0, 8));
    }

    public UUID findByName(String name) {
        for (var e : names.entrySet()) if (e.getValue().equalsIgnoreCase(name)) return e.getKey();
        return null;
    }

    /** Casino-Statistik: positiver Wert = Gewinn für den Spieler. */
    public void recordCasino(UUID id, long net) {
        casinoNet.merge(id, net, Long::sum);
        dirty = true;
        var q = plugin.quests();
        if (q != null) {
            q.add(id, de.gambling.core.attack.Quests.Type.CASINO_PLAY, 1);
            if (net > 0) q.add(id, de.gambling.core.attack.Quests.Type.CASINO_WIN, 1);
        }
    }

    public long casinoNet(UUID id) {
        return casinoNet.getOrDefault(id, 0L);
    }

    public List<Map.Entry<UUID, Long>> top(int n) {
        List<Map.Entry<UUID, Long>> l = new ArrayList<>(balances.entrySet());
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return l.subList(0, Math.min(n, l.size()));
    }

    public Long lastDaily(UUID id) { return lastDaily.get(id); }
    public int dailyStreak(UUID id) { return dailyStreak.getOrDefault(id, 0); }
    public void setDaily(UUID id, long day, int streak) {
        lastDaily.put(id, day);
        dailyStreak.put(id, streak);
        dirty = true;
    }
}

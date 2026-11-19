package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Drei tägliche Aufgaben pro Spieler mit Coin-Belohnung. /quests zeigt den Fortschritt. */
public final class Quests implements Listener, CommandExecutor {

    public enum Type { STONE, LOGS, MOBS, FISH, CROPS, ORES, CASINO_PLAY, CASINO_WIN, SELL }

    public record Quest(String id, Type type, int goal, long reward, String text, Material icon) {}

    static final List<Quest> POOL = List.of(
            new Quest("stone64", Type.STONE, 64, 100, "Baue 64 Stein ab", Material.COBBLESTONE),
            new Quest("stone256", Type.STONE, 256, 250, "Baue 256 Stein ab", Material.STONE_PICKAXE),
            new Quest("logs32", Type.LOGS, 32, 120, "Fälle 32 Baumstämme", Material.OAK_LOG),
            new Quest("mobs10", Type.MOBS, 10, 150, "Besiege 10 Monster", Material.IRON_SWORD),
            new Quest("mobs25", Type.MOBS, 25, 300, "Besiege 25 Monster", Material.DIAMOND_SWORD),
            new Quest("fish5", Type.FISH, 5, 120, "Angle 5 Fische", Material.FISHING_ROD),
            new Quest("crops32", Type.CROPS, 32, 120, "Ernte 32 reife Pflanzen", Material.WHEAT),
            new Quest("ores10", Type.ORES, 10, 200, "Baue 10 Erze ab", Material.IRON_ORE),
            new Quest("play5", Type.CASINO_PLAY, 5, 100, "Spiele 5 Runden im Casino", Material.GOLD_NUGGET),
            new Quest("play15", Type.CASINO_PLAY, 15, 200, "Spiele 15 Runden im Casino", Material.GOLD_INGOT),
            new Quest("win3", Type.CASINO_WIN, 3, 150, "Gewinne 3 Casino-Runden", Material.EMERALD),
            new Quest("sell200", Type.SELL, 200, 100, "Verkaufe Items für 200 Coins (/sell)", Material.CHEST)
    );

    private final GamblingCore plugin;
    private final File file;
    private final Map<UUID, Long> day = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> progress = new HashMap<>();
    private final Map<UUID, Set<String>> done = new HashMap<>();
    private boolean dirty;

    public Quests(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "quests.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            UUID id = UUID.fromString(k);
            day.put(id, y.getLong(k + ".day"));
            Map<String, Integer> pr = new HashMap<>();
            var sec = y.getConfigurationSection(k + ".progress");
            if (sec != null) for (String q : sec.getKeys(false)) pr.put(q, sec.getInt(q));
            progress.put(id, pr);
            done.put(id, new HashSet<>(y.getStringList(k + ".done")));
        }
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> { if (dirty) save(); }, 600L, 600L);
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (UUID id : day.keySet()) {
            y.set(id + ".day", day.get(id));
            for (var e : progress.getOrDefault(id, Map.of()).entrySet()) y.set(id + ".progress." + e.getKey(), e.getValue());
            y.set(id + ".done", new ArrayList<>(done.getOrDefault(id, Set.of())));
        }
        try {
            y.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().warning("quests.yml: " + e.getMessage());
        }
    }

    static long today() {
        return LocalDate.now(ZoneId.of("Europe/Berlin")).toEpochDay();
    }

    /** Die 3 Quests eines Spielers für einen Tag (deterministisch). */
    public static List<Quest> questsFor(UUID id, long day) {
        List<Quest> pool = new ArrayList<>(POOL);
        Collections.shuffle(pool, new Random(day * 31 + id.getMostSignificantBits() ^ id.getLeastSignificantBits()));
        List<Quest> out = new ArrayList<>();
        Set<Type> types = new HashSet<>();
        for (Quest q : pool) {
            if (types.add(q.type())) out.add(q);
            if (out.size() == 3) break;
        }
        return out;
    }

    private void roll(UUID id) {
        long t = today();
        if (day.getOrDefault(id, -1L) != t) {
            day.put(id, t);
            progress.put(id, new HashMap<>());
            done.put(id, new HashSet<>());
            dirty = true;
        }
    }

    public void add(Player p, Type type, int amount) {
        if (amount <= 0) return;
        UUID id = p.getUniqueId();
        roll(id);
        for (Quest q : questsFor(id, today())) {
            if (q.type() != type || done.get(id).contains(q.id())) continue;
            int v = progress.get(id).merge(q.id(), amount, Integer::sum);
            dirty = true;
            if (v >= q.goal()) {
                done.get(id).add(q.id());
                plugin.economy().deposit(id, q.reward());
                Msg.send(p, "<green><b>Quest geschafft!</b></green> " + q.text() + " – +" + Msg.money(q.reward()));
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
                if (done.get(id).size() == 3) {
                    long bonus = plugin.getConfig().getLong("quests.all-done-bonus", 250);
                    plugin.economy().deposit(id, bonus);
                    Msg.send(p, "<gold><b>Alle Tagesquests erledigt!</b></gold> Bonus: +" + Msg.money(bonus));
                }
            }
        }
    }

    /** Für Casino-Hooks ohne Player-Objekt. */
    public void add(UUID id, Type type, int amount) {
        Player p = plugin.getServer().getPlayer(id);
        if (p != null) add(p, type, amount);
    }

    // ------------------------------------------------------------------ Events (nur Gambling-Attack)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!plugin.worlds().isAttack(e.getBlock().getWorld()) || e.getPlayer().getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        Material m = e.getBlock().getType();
        if (m == Material.STONE || m == Material.DEEPSLATE || m == Material.COBBLESTONE) add(e.getPlayer(), Type.STONE, 1);
        else if (Jobs.WOOD.containsKey(m)) add(e.getPlayer(), Type.LOGS, 1);
        else if (m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS) add(e.getPlayer(), Type.ORES, 1);
        else if (Jobs.FARM.containsKey(m) && (!(e.getBlock().getBlockData() instanceof Ageable a) || a.getAge() >= a.getMaximumAge()))
            add(e.getPlayer(), Type.CROPS, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        if (e.getEntity().getKiller() != null && e.getEntity() instanceof Monster) add(e.getEntity().getKiller(), Type.MOBS, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH) add(e.getPlayer(), Type.FISH, 1);
    }

    // ------------------------------------------------------------------ /quests

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        roll(p.getUniqueId());
        Gui g = new Gui(3, Msg.mm("<dark_gray>Tagesquests")) {};
        int slot = 11;
        for (Quest q : questsFor(p.getUniqueId(), today())) {
            int v = Math.min(q.goal(), progress.get(p.getUniqueId()).getOrDefault(q.id(), 0));
            boolean ok = done.get(p.getUniqueId()).contains(q.id());
            var it = Items.of(q.icon(), (ok ? "<green><b>✔ " : "<yellow><b>") + q.text(),
                    "Fortschritt: <white>" + v + "/" + q.goal(), bar(v, q.goal()), "Belohnung: " + Msg.money(q.reward()));
            if (ok) Items.glow(it);
            g.set(slot, it);
            slot += 2;
        }
        g.set(4, Items.of(Material.CLOCK, "<gold><b>Tagesquests</b>", "Jeden Tag 3 neue Aufgaben.",
                "Alle 3 geschafft = +" + plugin.getConfig().getLong("quests.all-done-bonus", 250) + " ⛃ Bonus"));
        g.fill(Items.filler());
        g.open(p);
        return true;
    }

    private static String bar(int v, int goal) {
        int n = (int) Math.round(20.0 * v / goal);
        return "<green>" + "|".repeat(n) + "<dark_gray>" + "|".repeat(20 - n);
    }
}

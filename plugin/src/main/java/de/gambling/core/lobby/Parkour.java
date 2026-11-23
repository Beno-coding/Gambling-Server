package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.table.Fx;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import de.gambling.core.world.ParkourBuilder;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/** Parkour in der Lobby: Startplatte, Checkpoints, Ziel, Stoppuhr, Bestzeiten, tägliche Belohnung. */
public final class Parkour implements Listener {

    public static final String IT_CHECKPOINT = "pk_checkpoint", IT_RESTART = "pk_restart", IT_LEAVE = "pk_leave";

    private final GamblingCore plugin;
    private final File file;
    private ParkourBuilder.Course course;
    private final Map<UUID, Long> started = new HashMap<>();
    private final Map<UUID, Integer> checkpoint = new HashMap<>();
    private final Map<UUID, Long> best = new HashMap<>();
    private final Map<UUID, Long> lastRewardDay = new HashMap<>();
    private TextDisplay board;

    public Parkour(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "parkour.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            UUID id = UUID.fromString(k);
            if (y.contains(k + ".best")) best.put(id, y.getLong(k + ".best"));
            if (y.contains(k + ".reward-day")) lastRewardDay.put(id, y.getLong(k + ".reward-day"));
        }
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickTimers, 2L, 2L);
    }

    public void setCourse(ParkourBuilder.Course c) {
        this.course = c;
        plugin.getLogger().info("Parkour: Start " + c.start().toVector() + ", Ziel " + c.finish().toVector() + ", " + c.checkpoints().size() + " Checkpoints");
        Location b = c.spawn().clone().add(4.5, 2.6, -1);
        if (board != null) board.remove();
        board = Fx.text(b, Msg.mm(""), 0.9f);
        updateBoard();
    }

    public Location spawn() {
        return course.spawn();
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : best.entrySet()) y.set(e.getKey() + ".best", e.getValue());
        for (var e : lastRewardDay.entrySet()) y.set(e.getKey() + ".reward-day", e.getValue());
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("parkour.yml: " + ex.getMessage());
        }
    }

    static String time(long ms) {
        return String.format(Locale.GERMANY, "%d:%02d,%02d", ms / 60000, (ms / 1000) % 60, (ms / 10) % 100);
    }

    /** Beste Zeiten (aufsteigend). */
    public List<Map.Entry<UUID, Long>> top(int n) {
        List<Map.Entry<UUID, Long>> l = new ArrayList<>(best.entrySet());
        l.sort(Map.Entry.comparingByValue());
        return l.subList(0, Math.min(n, l.size()));
    }

    public static String formatTime(long ms) { return time(ms); }

    private void updateBoard() {
        if (board == null || !board.isValid()) return;
        List<Map.Entry<UUID, Long>> l = new ArrayList<>(best.entrySet());
        l.sort(Map.Entry.comparingByValue());
        StringBuilder sb = new StringBuilder("<aqua><b>Bestzeiten</b>");
        int i = 1;
        for (var e : l.subList(0, Math.min(5, l.size()))) {
            sb.append("\n<yellow>#").append(i++).append(" <white>").append(plugin.economy().name(e.getKey()))
                    .append(" <gray>").append(time(e.getValue()));
        }
        if (l.isEmpty()) sb.append("\n<gray>Noch niemand im Ziel!");
        board.text(Msg.mm(sb.toString()));
    }

    public boolean inParkour(Location l) {
        return course != null && l.getWorld().equals(course.start().getWorld()) && l.getX() < ParkourBuilder.SX + 40 && l.getX() > ParkourBuilder.SX - 40;
    }

    private Location respawnPoint(Player p) {
        Integer cp = checkpoint.get(p.getUniqueId());
        if (cp == null || cp < 0) return course.spawn();
        Location l = course.checkpoints().get(cp).clone().add(0.5, 0, 0.5);
        l.setYaw(180f);
        return l;
    }

    // ------------------------------------------------------------------ Hotbar

    public void giveItems(Player p) {
        var inv = p.getInventory();
        inv.setItem(2, Items.tagged(Items.of(Material.LIGHT_WEIGHTED_PRESSURE_PLATE, "<gold><b>Zum Checkpoint</b>"), IT_CHECKPOINT));
        inv.setItem(4, Items.tagged(Items.of(Material.RECOVERY_COMPASS, "<yellow><b>Neustart</b>"), IT_RESTART));
        inv.setItem(6, Items.tagged(Items.of(Material.OAK_DOOR, "<red><b>Parkour verlassen</b>"), IT_LEAVE));
    }

    public boolean handleItem(Player p, String tag) {
        switch (tag) {
            case IT_CHECKPOINT -> p.teleport(respawnPoint(p));
            case IT_RESTART -> {
                started.remove(p.getUniqueId());
                checkpoint.remove(p.getUniqueId());
                p.teleport(course.spawn());
            }
            case IT_LEAVE -> {
                started.remove(p.getUniqueId());
                checkpoint.remove(p.getUniqueId());
                plugin.travel().toLobby(p);
            }
            default -> { return false; }
        }
        return true;
    }

    // ------------------------------------------------------------------ Ablauf

    private boolean on(Location player, Location plate) {
        return player.getBlockX() == plate.getBlockX() && player.getBlockY() == plate.getBlockY() && player.getBlockZ() == plate.getBlockZ();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (course == null) return;
        Location to = e.getTo();
        if (!inParkour(to)) return;
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        // Absturz
        if (to.getY() < ParkourBuilder.SY - 10) {
            p.teleport(respawnPoint(p));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.5f, 1.4f);
            return;
        }
        if (to.getBlockX() == e.getFrom().getBlockX() && to.getBlockY() == e.getFrom().getBlockY() && to.getBlockZ() == e.getFrom().getBlockZ()) return;

        if (on(to, course.start())) {
            started.put(id, System.currentTimeMillis());
            checkpoint.put(id, -1);
            giveItems(p);
            p.sendActionBar(Msg.mm("<green>Los geht's! Zeit läuft."));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
            return;
        }
        if (!started.containsKey(id)) return;
        for (int i = 0; i < course.checkpoints().size(); i++) {
            if (on(to, course.checkpoints().get(i)) && checkpoint.getOrDefault(id, -1) < i) {
                checkpoint.put(id, i);
                p.showTitle(Title.title(Msg.mm(""), Msg.mm("<gold>Checkpoint " + (i + 1) + " <gray>– " + time(System.currentTimeMillis() - started.get(id)))));
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
            }
        }
        if (on(to, course.finish())) finish(p);
    }

    private void finish(Player p) {
        UUID id = p.getUniqueId();
        Long s = started.remove(id);
        if (s == null) return;
        checkpoint.remove(id);
        long t = System.currentTimeMillis() - s;
        Long old = best.get(id);
        boolean record = old == null || t < old;
        if (record) best.put(id, t);
        long today = LocalDate.now(ZoneId.of("Europe/Berlin")).toEpochDay();
        long reward = 0;
        if (!Objects.equals(lastRewardDay.get(id), today)) {
            reward += plugin.getConfig().getLong("parkour.daily-reward", 200);
            lastRewardDay.put(id, today);
        }
        if (record && old != null) reward += plugin.getConfig().getLong("parkour.record-bonus", 100);
        if (reward > 0) plugin.economy().deposit(id, reward);
        save();
        updateBoard();
        p.showTitle(Title.title(Msg.mm("<green><b>ZIEL!</b>"), Msg.mm("<white>" + time(t) + (record ? " <gold>Neue Bestzeit!" : ""))));
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        Msg.send(p, "Parkour geschafft in <white>" + time(t) + "</white>" + (record ? " <gold>(Bestzeit!)" : "")
                + (reward > 0 ? " – Belohnung: +" + Msg.money(reward) : " <gray>(Belohnung gibt's einmal pro Tag)"));
        plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<yellow>" + p.getName() + "</yellow> hat den <aqua>Parkour</aqua> in " + time(t) + " geschafft!"));
    }

    private void tickTimers() {
        for (var e : started.entrySet()) {
            Player p = plugin.getServer().getPlayer(e.getKey());
            if (p != null) p.sendActionBar(Msg.mm("<aqua>⏱ " + time(System.currentTimeMillis() - e.getValue())
                    + (checkpoint.getOrDefault(e.getKey(), -1) >= 0 ? " <gray>| CP " + (checkpoint.get(e.getKey()) + 1) : "")));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(org.bukkit.event.player.PlayerTeleportEvent e) {
        if (course == null || !started.containsKey(e.getPlayer().getUniqueId())) return;
        if (!inParkour(e.getTo())) abort(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        started.remove(e.getPlayer().getUniqueId());
        checkpoint.remove(e.getPlayer().getUniqueId());
    }

    /** Spieler verlässt den Parkour-Bereich (Teleport) -> Lauf abbrechen. */
    public void abort(Player p) {
        started.remove(p.getUniqueId());
        checkpoint.remove(p.getUniqueId());
    }
}

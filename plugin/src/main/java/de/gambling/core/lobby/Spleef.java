package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.table.Fx;
import de.gambling.core.util.Keys;
import de.gambling.core.util.Msg;
import de.gambling.core.world.Canvas;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/**
 * Spleef in der Lobby-Welt (südlich des Parkours): Schneeboden wegschaufeln, wer fällt, ist raus.
 * Startgebühr landet im Pott, der Letzte auf dem Feld gewinnt Pott + Bonus.
 */
public final class Spleef implements CommandExecutor {

    public static final int VERSION = 1;
    public static final int CX = -200, CY = 100, CZ = 62, R = 11;

    enum State { WAITING, COUNTDOWN, RUNNING }

    private final GamblingCore plugin;
    private World w;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private State state = State.WAITING;
    private int timer;
    private long pot;
    private TextDisplay label;

    public Spleef(GamblingCore plugin) {
        this.plugin = plugin;
    }

    public void setup(World lobby) {
        this.w = lobby;
        java.io.File f = new java.io.File(plugin.getDataFolder(), "spleef.yml");
        var y = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(f);
        if (y.getInt("built-version", 0) < VERSION) {
            plugin.getLogger().info("Baue Spleef-Arena...");
            build();
            y.set("built-version", VERSION);
            try { y.save(f); } catch (java.io.IOException ignored) {}
        }
        for (int x = (CX - 20) >> 4; x <= (CX + 20) >> 4; x++)
            for (int z = (CZ - 20) >> 4; z <= (CZ + 20) >> 4; z++) w.getChunkAt(x, z).setForceLoaded(true);
        label = Fx.text(new Location(w, CX + 0.5, CY + 7, CZ - R - 3.5), Msg.mm(""), 1.2f);
        updateLabel();
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public Location spectator() {
        return new Location(w, CX + 0.5, CY + 4, CZ - R - 3.5, 0f, 30f);
    }

    // ------------------------------------------------------------------ Bau

    private void build() {
        Canvas c = new Canvas(w);
        c.fill(CX - R - 6, CY - 4, CZ - R - 8, CX + R + 6, CY + 10, CZ + R + 6, Material.AIR);
        for (int dx = -R - 5; dx <= R + 5; dx++)
            for (int dz = -R - 5; dz <= R + 5; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                int x = CX + dx, z = CZ + dz;
                if (d <= R + 0.5) c.set(x, CY, z, Material.SNOW_BLOCK);
                else if (d <= R + 1.5) {
                    c.set(x, CY, z, Material.PACKED_ICE);
                    c.fill(x, CY + 1, z, x, CY + 3, z, Material.LIGHT_BLUE_STAINED_GLASS);
                } else if (d <= R + 4.5) {
                    // Zuschauerring, erhöht
                    c.set(x, CY + 3, z, Material.POLISHED_DEEPSLATE);
                    if (d > R + 3.5) c.set(x, CY + 4, z, "minecraft:polished_blackstone_brick_slab[type=bottom]");
                }
            }
        // Brücke vom Parkour-Start (x=-205) nach Süden zum Zuschauerring
        c.fill(-206, CY, 0, -204, CY, 1, Material.POLISHED_DEEPSLATE);
        for (int z = 0; z <= CZ - R - 3; z++) {
            c.fill(-206, CY, z, -205, CY, z, Material.POLISHED_DEEPSLATE);
            if (z % 6 == 0) {
                c.set(-207, CY + 1, z, "minecraft:polished_blackstone_wall");
                c.set(-207, CY + 2, z, "minecraft:lantern[hanging=false]");
            }
        }
        c.fill(-206, CY + 1, CZ - R - 3, -205, CY + 3, CZ - R - 3, Material.AIR);
        for (int y = CY; y <= CY + 3; y++) c.fill(-206, y, CZ - R - 4 + (y - CY), -205, y, CZ - R - 4 + (y - CY), Material.POLISHED_DEEPSLATE);
        // Beitritts-Klickfläche am Zuschauerring
        w.spawn(new Location(w, CX + 0.5, CY + 4, CZ - R - 2.5), Interaction.class, i -> {
            i.setInteractionWidth(2f);
            i.setInteractionHeight(2f);
            i.setPersistent(true);
            i.addScoreboardTag(Keys.BUILD_TAG);
            i.getPersistentDataContainer().set(Keys.GAME, PersistentDataType.STRING, "spleef");
        });
        c.set(CX, CY + 3, CZ - R - 3, Material.GOLD_BLOCK);
    }

    private void resetFloor() {
        Canvas c = new Canvas(w);
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                if (Math.sqrt(dx * dx + dz * dz) <= R + 0.5) c.set(CX + dx, CY, CZ + dz, Material.SNOW_BLOCK);
    }

    private boolean inArenaFloor(Block b) {
        if (!b.getWorld().equals(w) || b.getY() != CY || b.getType() != Material.SNOW_BLOCK) return false;
        int dx = b.getX() - CX, dz = b.getZ() - CZ;
        return Math.sqrt(dx * dx + dz * dz) <= R + 0.5;
    }

    /** Für HubListener: darf dieser Block abgebaut werden? */
    public boolean allowBreak(Player p, Block b) {
        return state == State.RUNNING && alive.contains(p.getUniqueId()) && inArenaFloor(b);
    }

    // ------------------------------------------------------------------ Ablauf

    private long fee() { return plugin.getConfig().getLong("spleef.entry-fee", 50); }

    public void join(Player p) {
        if (state == State.RUNNING) { Msg.send(p, "<red>Runde läuft – schau zu, gleich geht's weiter."); return; }
        if (!queue.add(p.getUniqueId())) { Msg.send(p, "Du bist schon angemeldet. <gray>(/spleef leave)"); return; }
        Msg.send(p, "Für <aqua>Spleef</aqua> angemeldet! Startgebühr " + Msg.money(fee()) + " – der Letzte auf dem Feld gewinnt den Pott.");
        broadcastArena("<yellow>" + p.getName() + "</yellow> macht bei Spleef mit (" + queue.size() + " Spieler)");
        updateLabel();
    }

    private void tick() {
        // abgemeldete/offline Spieler entfernen
        queue.removeIf(id -> plugin.getServer().getPlayer(id) == null);
        switch (state) {
            case WAITING -> {
                if (queue.size() >= 2) {
                    state = State.COUNTDOWN;
                    timer = 15;
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < 2) { state = State.WAITING; updateLabel(); return; }
                if (timer == 15 || timer <= 5) broadcastArena("Spleef startet in <yellow>" + timer + "</yellow> Sekunden ...");
                if (--timer <= 0) start();
            }
            case RUNNING -> {
                timer++;
                // Sudden Death: nach 90 s brechen zufällige Blöcke weg
                if (timer > 90) {
                    for (int k = 0; k < 4; k++) {
                        int dx = CasinoRng.next(2 * R + 1) - R, dz = CasinoRng.next(2 * R + 1) - R;
                        Block b = w.getBlockAt(CX + dx, CY, CZ + dz);
                        if (inArenaFloor(b)) b.setType(Material.AIR);
                    }
                }
                check();
            }
        }
        updateLabel();
    }

    private void start() {
        resetFloor();
        alive.clear();
        pot = 0;
        List<Player> players = new ArrayList<>();
        for (UUID id : queue) {
            Player p = plugin.getServer().getPlayer(id);
            if (p == null) continue;
            if (!plugin.economy().withdraw(id, fee())) { Msg.send(p, "<red>Nicht genug Coins für die Startgebühr."); continue; }
            pot += fee();
            players.add(p);
        }
        queue.clear();
        if (players.size() < 2) {
            for (Player p : players) plugin.economy().deposit(p.getUniqueId(), fee());
            state = State.WAITING;
            return;
        }
        state = State.RUNNING;
        timer = 0;
        ItemStack shovel = new ItemStack(Material.DIAMOND_SHOVEL);
        shovel.editMeta(m -> {
            m.addEnchant(Enchantment.EFFICIENCY, 10, true);
            m.setUnbreakable(true);
            m.displayName(Msg.item("<aqua><b>Spleef-Schaufel</b>"));
        });
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            double a = 2 * Math.PI * i / players.size();
            Location l = new Location(w, CX + 0.5 + Math.sin(a) * (R - 3), CY + 1, CZ + 0.5 - Math.cos(a) * (R - 3));
            l.setDirection(new Location(w, CX + 0.5, CY + 1, CZ + 0.5).toVector().subtract(l.toVector()));
            p.teleport(l);
            p.getInventory().clear();
            p.getInventory().setItem(0, shovel.clone());
            p.getInventory().setHeldItemSlot(0);
            p.setGameMode(GameMode.SURVIVAL);
            alive.add(p.getUniqueId());
            p.showTitle(Title.title(Msg.mm("<aqua><b>SPLEEF!</b>"), Msg.mm("<gray>Grab den anderen den Boden weg")));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
        }
        broadcastArena("<aqua><b>Spleef läuft!</b></aqua> Pott: " + Msg.money(pot));
    }

    private void check() {
        for (Iterator<UUID> it = alive.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Player p = plugin.getServer().getPlayer(id);
            if (p == null || !p.getWorld().equals(w) || p.getLocation().getY() < CY - 2 || p.getLocation().distanceSquared(new Location(w, CX, CY, CZ)) > (R + 3) * (R + 3)) {
                it.remove();
                if (p != null) {
                    eliminate(p);
                    broadcastArena("<red>" + p.getName() + " ist raus!</red> <gray>(" + alive.size() + " übrig)");
                }
            }
        }
        if (alive.size() <= 1) finish();
    }

    private void eliminate(Player p) {
        p.setGameMode(GameMode.ADVENTURE);
        p.setFallDistance(0);
        p.teleport(spectator());
        HubKit.give(p);
    }

    private void finish() {
        state = State.WAITING;
        if (alive.isEmpty()) {
            broadcastArena("Keiner übrig – der Pott geht in den Casino-Jackpot.");
            return;
        }
        Player winner = plugin.getServer().getPlayer(alive.iterator().next());
        alive.clear();
        long bonus = plugin.getConfig().getLong("spleef.winner-bonus", 100);
        if (winner != null) {
            plugin.economy().deposit(winner.getUniqueId(), pot + bonus);
            winner.showTitle(Title.title(Msg.mm("<gold><b>GEWONNEN!</b>"), Msg.mm("<yellow>+" + Msg.money(pot + bonus))));
            winner.playSound(winner.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<yellow>" + winner.getName() + "</yellow> gewinnt <aqua>Spleef</aqua> und kassiert " + Msg.money(pot + bonus) + "!"));
            eliminate(winner);
        }
        resetFloor();
        updateLabel();
    }

    /** Spieler verlässt die Lobby/den Server während des Spiels. */
    public void leave(Player p) {
        queue.remove(p.getUniqueId());
        if (alive.remove(p.getUniqueId()) && p.isOnline()) eliminate(p);
    }

    public boolean playing(Player p) {
        return alive.contains(p.getUniqueId());
    }

    private void broadcastArena(String mini) {
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(new Location(w, CX, CY, CZ)) < 45 * 45 || queue.contains(p.getUniqueId()))
                Msg.send(p, "<aqua>[Spleef]</aqua> " + mini);
        }
    }

    private void updateLabel() {
        if (label == null || !label.isValid()) return;
        String s = switch (state) {
            case WAITING -> "<gray>Warte auf Spieler (" + queue.size() + "/2)";
            case COUNTDOWN -> "<yellow>Start in " + timer + "s – " + queue.size() + " Spieler";
            case RUNNING -> "<green>Läuft – " + alive.size() + " übrig • Pott " + Msg.coins(pot) + " ⛃" + (timer > 90 ? "\n<red>Sudden Death!" : "");
        };
        label.text(Msg.mm("<aqua><b>SPLEEF</b>\n" + s + "\n<white>Klick auf das Gold / <yellow>/spleef join"));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "join", "beitreten" -> join(p);
            case "leave", "verlassen" -> {
                if (queue.remove(p.getUniqueId())) Msg.send(p, "Abgemeldet.");
                else if (alive.contains(p.getUniqueId())) { alive.remove(p.getUniqueId()); eliminate(p); Msg.send(p, "Du hast aufgegeben."); }
            }
            default -> {
                if (!p.getWorld().equals(w) || p.getLocation().distanceSquared(spectator()) > 40 * 40) plugin.travel().go(p, spectator());
                Msg.send(p, "<aqua>Spleef:</aqua> <yellow>/spleef join</yellow> zum Mitmachen (Startgebühr " + Msg.money(fee()) + "), <yellow>/spleef leave</yellow> zum Abmelden.");
            }
        }
        return true;
    }

    /** Kleiner Helfer, damit der Zufall aus dem Casino genutzt wird. */
    private static final class CasinoRng {
        static int next(int bound) {
            return de.gambling.core.casino.CasinoGui.RNG.nextInt(bound);
        }
    }
}

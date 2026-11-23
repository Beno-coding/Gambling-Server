package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import de.gambling.core.world.Canvas;
import de.gambling.core.world.VoidGenerator;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;

/**
 * Bedwars (eigene Welt). Es werden genau so viele Team-Inseln gebaut, wie es Teams gibt (Solo/Duo/3er/4er).
 * Bett schützen, gegnerische Betten zerstören, mit Eisen/Gold/Diamant/Smaragd im Shop einkaufen und
 * mit Diamanten Team-Verbesserungen und Fallen kaufen. Ohne Bett gibt es keinen Respawn.
 * Zeitplan: Diamant II/III, Smaragd II/III, Betten weg, Showdown, Spielende.
 */
public final class Bedwars implements Listener, CommandExecutor, TabCompleter {

    public static final String WORLD = "bedwars";
    static final int FLOOR = 64;

    // ------------------------------------------------------------------ Modi / Teams

    public enum Mode {
        SOLO(1, "Solo", Material.RED_BED), DUO(2, "Duo", Material.BLUE_BED), TRIO(3, "3er-Teams", Material.LIME_BED), SQUAD(4, "4er-Teams", Material.YELLOW_BED);
        final int size;
        final String label;
        final Material icon;
        Mode(int size, String label, Material icon) { this.size = size; this.label = label; this.icon = icon; }
        boolean big() { return size >= 3; }
    }

    enum TeamColor {
        ROT("Rot", "red", "RED", Color.RED),
        BLAU("Blau", "blue", "BLUE", Color.BLUE),
        GRUEN("Grün", "green", "LIME", Color.LIME),
        GELB("Gelb", "yellow", "YELLOW", Color.YELLOW),
        AQUA("Türkis", "aqua", "CYAN", Color.AQUA),
        WEISS("Weiß", "white", "WHITE", Color.WHITE),
        PINK("Pink", "light_purple", "PINK", Color.FUCHSIA),
        GRAU("Grau", "gray", "GRAY", Color.GRAY);

        final String label, mm;
        final Material wool, concrete, bed, terracotta, glass;
        final Color armor;

        TeamColor(String label, String mm, String dye, Color armor) {
            this.label = label;
            this.mm = mm;
            this.wool = Material.valueOf(dye + "_WOOL");
            this.concrete = Material.valueOf(dye + "_CONCRETE");
            this.bed = Material.valueOf(dye + "_BED");
            this.terracotta = Material.valueOf(dye + "_TERRACOTTA");
            this.glass = Material.valueOf(dye + "_STAINED_GLASS");
            this.armor = armor;
        }
    }

    enum Trap {
        BLIND("Blendfalle", Material.TRIPWIRE_HOOK, "Eindringlinge: 8 s Blindheit + Langsamkeit"),
        COUNTER("Konterfalle", Material.FEATHER, "Dein Team: 15 s Tempo II + Sprungkraft II"),
        ALARM("Alarmfalle", Material.REDSTONE_TORCH, "Macht Unsichtbare sichtbar und warnt dein Team"),
        FATIGUE("Müdigkeitsfalle", Material.IRON_PICKAXE, "Eindringlinge: 10 s Abbaulähmung");
        final String label, desc;
        final Material icon;
        Trap(String label, Material icon, String desc) { this.label = label; this.icon = icon; this.desc = desc; }
    }

    final class BTeam {
        final TeamColor color;
        final List<UUID> members = new ArrayList<>();
        boolean bed = true;
        Location spawn, gen, center;
        Block chest, enderChest;
        Block bedFoot, bedHead;
        // Team-Verbesserungen
        int sharp, prot, haste, forge;
        boolean heal;
        final Deque<Trap> traps = new ArrayDeque<>();
        int trapCooldown;
        int ironAcc, goldAcc, emAcc;

        BTeam(TeamColor c) { this.color = c; }

        String tag() { return "<" + color.mm + ">" + color.label + "</" + color.mm + ">"; }

        int alive() {
            int n = 0;
            for (UUID id : members) if (!eliminated.contains(id) && Bukkit.getPlayer(id) != null) n++;
            return n;
        }

        boolean aliveMembers() {
            if (alive() > 0) return true;
            for (UUID id : members) if (offline.containsKey(id)) return true; // darf noch zurückkommen
            return false;
        }
    }

    /** Pro Spieler: dauerhafte Ausrüstung + Statistik dieser Runde. */
    static final class PState {
        int pick, axe, armor;
        boolean shears;
        int kills, finals, beds, deaths;
        UUID lastHit;
        long lastHitAt;
        long milkUntil;
        Inventory ender;
        boolean voidDeath, invisible;
    }

    enum State { WAITING, COUNTDOWN, RUNNING, ENDING }

    private record Ev(int at, String name) {}

    private static final List<Ev> EVENTS = List.of(
            new Ev(360, "Diamant II"), new Ev(720, "Smaragd II"), new Ev(1080, "Diamant III"), new Ev(1440, "Smaragd III"),
            new Ev(1800, "Betten weg"), new Ev(2400, "Showdown"), new Ev(3000, "Spielende"));
    private static final int[] DIA_INTERVAL = {30, 23, 15}, EM_INTERVAL = {65, 50, 35};
    static final Material IRON = Material.IRON_INGOT, GOLD = Material.GOLD_INGOT, DIA = Material.DIAMOND, EM = Material.EMERALD;

    final GamblingCore plugin;
    World w;
    private final Map<UUID, Mode> queue = new LinkedHashMap<>();
    final List<BTeam> teams = new ArrayList<>();
    final Map<UUID, BTeam> teamOf = new HashMap<>();
    final Set<UUID> eliminated = new HashSet<>();
    final Map<UUID, PState> pstate = new HashMap<>();
    private final Set<Long> placed = new HashSet<>();
    private final List<Location> diamondGens = new ArrayList<>(), emeraldGens = new ArrayList<>();
    private final List<TextDisplay> diaHolos = new ArrayList<>();
    private TextDisplay emHolo;
    private final List<ItemDisplay> spinners = new ArrayList<>();
    private final Map<UUID, BTeam> mobOwner = new HashMap<>();
    private final Map<UUID, Integer> mobLife = new HashMap<>();
    private final Map<UUID, UUID> mobSummoner = new HashMap<>();
    private final BossBar bar = BossBar.bossBar(Msg.mm(""), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    State state = State.WAITING;
    Mode mode = Mode.SOLO;
    private int timer, gameSeconds, diaTimer, emTimer, fastTicks;
    private boolean testMode;
    private double radius;
    final BwShop shop;
    final BwStats stats;

    public Bedwars(GamblingCore plugin) {
        this.plugin = plugin;
        this.shop = new BwShop(this);
        this.stats = new BwStats(plugin);
    }

    public void setup() {
        w = Bukkit.getWorld(WORLD);
        if (w == null) w = new WorldCreator(WORLD).generator(new VoidGenerator(FLOOR + 1)).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, false);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setDifficulty(Difficulty.NORMAL);
        w.setTime(6000);
        w.setStorm(false);
        w.setSpawnLocation(new Location(w, 0.5, FLOOR + 25, 0.5));
        for (int x = -5; x <= 4; x++) for (int z = -5; z <= 4; z++) w.getChunkAt(x, z).setForceLoaded(true);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::fastTick, 5L, 5L);
    }

    Location spectator() { return new Location(w, 0.5, FLOOR + 25, 0.5, 0f, 70f); }

    PState ps(Player p) { return pstate.computeIfAbsent(p.getUniqueId(), k -> new PState()); }

    // ------------------------------------------------------------------ Arena

    private void clearArena() {
        new Canvas(w).fill(-75, FLOOR - 20, -75, 75, FLOOR + 45, 75, Material.AIR);
        for (Entity e : w.getEntities()) if (!(e instanceof Player)) e.remove();
        placed.clear();
        diamondGens.clear();
        emeraldGens.clear();
        diaHolos.clear();
        spinners.clear();
        emHolo = null;
        mobOwner.clear();
        mobLife.clear();
        mobSummoner.clear();
    }

    private static int r(double v) { return (int) Math.floor(v); }

    /** Gestein unter einer Insel: verjüngt sich nach unten, wirkt schwebend. */
    private Material rock(int x, int y, int z) {
        int h = Math.abs(Canvas.hash(x * 3 + y, z * 5 - y));
        return switch (h % 7) {
            case 0, 1 -> Material.STONE;
            case 2 -> Material.ANDESITE;
            case 3 -> Material.COBBLESTONE;
            case 4 -> Material.TUFF;
            case 5 -> Material.STONE;
            default -> Material.ANDESITE;
        };
    }

    private void disc(Canvas c, int cx, int cz, double rad, int y, Material top, Material alt) {
        int ri = (int) Math.ceil(rad);
        for (int x = -ri; x <= ri; x++)
            for (int z = -ri; z <= ri; z++) {
                if (!Canvas.inCircle(x, z, rad)) continue;
                c.set(cx + x, y, cz + z, alt != null && Math.abs(Canvas.hash(cx + x, cz + z)) % 5 == 0 ? alt : top);
            }
        // Fels darunter
        for (int d = 1; d <= 5; d++) {
            double rr = rad - d * 0.9;
            if (rr < 1) break;
            int rri = (int) Math.ceil(rr);
            for (int x = -rri; x <= rri; x++)
                for (int z = -rri; z <= rri; z++)
                    if (Canvas.inCircle(x, z, rr)) c.set(cx + x, y - d, cz + z, rock(cx + x, y - d, cz + z));
        }
    }

    private TextDisplay holo(double x, double y, double z, String text, float scale) {
        TextDisplay td = new Canvas(w).hologram(x, y, z, Msg.mm(text), scale);
        td.setPersistent(false);
        return td;
    }

    private void spinner(Location l, Material block) {
        ItemDisplay d = w.spawn(l, ItemDisplay.class, it -> {
            it.setItemStack(new ItemStack(block));
            it.setPersistent(false);
            it.setTeleportDuration(5);
            it.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.6f, 0.6f, 0.6f), new Quaternionf()));
        });
        spinners.add(d);
    }

    /** Baut genau so viele Inseln wie Teams (k). */
    private void buildArena(int k) {
        long t0 = System.nanoTime();
        clearArena();
        Canvas c = new Canvas(w);
        radius = k <= 2 ? 42 : k <= 4 ? 46 : 56;

        // ---------- Mitte: Smaragd-Terrassen
        disc(c, 0, 0, 10.5, FLOOR, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS);
        disc(c, 0, 0, 6.5, FLOOR + 1, Material.POLISHED_ANDESITE, null);
        disc(c, 0, 0, 3.5, FLOOR + 2, Material.SMOOTH_QUARTZ, null);
        int[][] emPos = k > 4 ? new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}} : new int[][]{{2, 0}, {-2, 0}};
        for (int[] o : emPos) {
            c.set(o[0], FLOOR + 2, o[1], Material.EMERALD_BLOCK);
            emeraldGens.add(new Location(w, o[0] + 0.5, FLOOR + 3.2, o[1] + 0.5));
            spinner(new Location(w, o[0] + 0.5, FLOOR + 5.2, o[1] + 0.5), Material.EMERALD_BLOCK);
        }
        for (int[] o : new int[][]{{9, 9}, {-9, 9}, {9, -9}, {-9, -9}}) {
            int x = o[0] * 7 / 9, z = o[1] * 7 / 9;
            c.set(x, FLOOR + 1, z, Material.STONE_BRICK_WALL);
            c.set(x, FLOOR + 2, z, Material.LANTERN);
        }
        emHolo = holo(0.5, FLOOR + 7, 0.5, "", 1.1f);

        // ---------- Diamant-Inseln (zwischen den Basen)
        int nDia = Math.min(k, 4);
        for (int i = 0; i < nDia; i++) {
            double a = 2 * Math.PI * (i * (k / (double) nDia)) / k + Math.PI / k;
            double dr = radius * 0.7;
            int cx = r(Math.sin(a) * dr), cz = r(-Math.cos(a) * dr);
            disc(c, cx, cz, 4.5, FLOOR, Material.POLISHED_DEEPSLATE, Material.DEEPSLATE_TILES);
            c.set(cx, FLOOR, cz, Material.DIAMOND_BLOCK);
            diamondGens.add(new Location(w, cx + 0.5, FLOOR + 1.2, cz + 0.5));
            spinner(new Location(w, cx + 0.5, FLOOR + 3.2, cz + 0.5), Material.DIAMOND_BLOCK);
            diaHolos.add(holo(cx + 0.5, FLOOR + 5, cz + 0.5, "", 1.0f));
        }

        // ---------- Team-Inseln
        for (int i = 0; i < k; i++) {
            BTeam t = teams.get(i);
            double a = 2 * Math.PI * i / k;
            int cx = r(Math.sin(a) * radius), cz = r(-Math.cos(a) * radius);
            // Blickrichtung zur Mitte, auf Himmelsrichtung gerundet
            int fx, fz;
            if (Math.abs(cx) > Math.abs(cz)) { fx = cx > 0 ? -1 : 1; fz = 0; } else { fx = 0; fz = cz > 0 ? -1 : 1; }
            buildIsland(c, t, cx, cz, fx, fz);
        }
        plugin.getLogger().info("Bedwars-Arena (" + k + " Inseln) gebaut in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
    }

    private void buildIsland(Canvas c, BTeam t, int cx, int cz, int fx, int fz) {
        int rx = -fz, rz = fx; // rechts
        // u: Richtung Mitte (-7..6), v: seitlich (-6..6)
        for (int u = -7; u <= 6; u++)
            for (int v = -6; v <= 6; v++) {
                if ((u <= -6 || u >= 5) && Math.abs(v) >= 5) continue; // runde Ecken
                int x = cx + fx * u + rx * v, z = cz + fz * u + rz * v;
                boolean edge = u == -7 || u == 6 || Math.abs(v) == 6 || ((u == -5 || u == 4) && Math.abs(v) == 5) || ((u <= -6 || u >= 5) && Math.abs(v) == 4);
                Material m = edge ? t.color.concrete : (v == 0 && u > -5 && u < 3) ? t.color.terracotta : (Math.abs(Canvas.hash(x, z)) % 6 == 0 ? Material.STONE_BRICKS : Material.SMOOTH_STONE);
                c.set(x, FLOOR, z, m);
                for (int d = 1; d <= 5; d++) {
                    int du = Math.max(0, d - 1);
                    if (u < -7 + du || u > 6 - du || Math.abs(v) > 6 - du) continue;
                    if (d >= 3 && Math.abs(Canvas.hash(x + d, z)) % 4 == 0) continue;
                    c.set(x, FLOOR - d, z, rock(x, FLOOR - d, z));
                }
            }
        java.util.function.BiFunction<Integer, Integer, int[]> at = (u, v) -> new int[]{cx + fx * u + rx * v, cz + fz * u + rz * v};
        // Laternen
        for (int[] uv : new int[][]{{4, 4}, {4, -4}, {-5, 4}, {-5, -4}}) {
            int[] p = at.apply(uv[0], uv[1]);
            c.set(p[0], FLOOR + 1, p[1], Material.OAK_FENCE);
            c.set(p[0], FLOOR + 2, p[1], Material.LANTERN);
        }
        // Generator hinten
        int[] g = at.apply(-6, 0);
        c.set(g[0], FLOOR, g[1], Material.IRON_BLOCK);
        for (int dv : new int[]{-1, 1}) {
            int[] s = at.apply(-6, dv);
            c.set(s[0], FLOOR, s[1], Material.GOLD_BLOCK);
        }
        t.gen = new Location(w, g[0] + 0.5, FLOOR + 1.2, g[1] + 0.5);
        // Spawn
        int[] sp = at.apply(-3, 0);
        t.spawn = new Location(w, sp[0] + 0.5, FLOOR + 1, sp[1] + 0.5);
        t.spawn.setDirection(new Vector(fx, 0, fz));
        t.center = new Location(w, cx + 0.5, FLOOR + 1, cz + 0.5);
        // Bett vorne
        String face = fx == 1 ? "east" : fx == -1 ? "west" : fz == 1 ? "south" : "north";
        int[] foot = at.apply(3, 0), head = at.apply(4, 0);
        Block bf = w.getBlockAt(foot[0], FLOOR + 1, foot[1]), bh = w.getBlockAt(head[0], FLOOR + 1, head[1]);
        bf.setBlockData(Bukkit.createBlockData(t.color.bed, "[part=foot,facing=" + face + "]"), false);
        bh.setBlockData(Bukkit.createBlockData(t.color.bed, "[part=head,facing=" + face + "]"), false);
        t.bedFoot = bf;
        t.bedHead = bh;
        // Teamkiste (links) und Endertruhe (rechts) hinter dem Spawn
        int[] ch = at.apply(-5, -2), ec = at.apply(-5, 2);
        Block cb = w.getBlockAt(ch[0], FLOOR + 1, ch[1]), eb = w.getBlockAt(ec[0], FLOOR + 1, ec[1]);
        cb.setBlockData(Bukkit.createBlockData("minecraft:chest[facing=" + face + "]"), false);
        eb.setBlockData(Bukkit.createBlockData("minecraft:ender_chest[facing=" + face + "]"), false);
        t.chest = cb;
        t.enderChest = eb;
        holo(ch[0] + 0.5, FLOOR + 2.3, ch[1] + 0.5, "<" + t.color.mm + ">Teamkiste", 0.7f);
        holo(ec[0] + 0.5, FLOOR + 2.3, ec[1] + 0.5, "<light_purple>Endertruhe", 0.7f);
        // Händler links, Verbesserungen rechts
        int[] s1 = at.apply(-2, -5), s2 = at.apply(-2, 5);
        npc(new Location(w, s1[0] + 0.5, FLOOR + 1, s1[1] + 0.5).setDirection(new Vector(rx, 0, rz)), "bw_shop", Villager.Profession.ARMORER, "<gold><b>ITEM-SHOP</b>", "<gray>Rechtsklick");
        npc(new Location(w, s2[0] + 0.5, FLOOR + 1, s2[1] + 0.5).setDirection(new Vector(-rx, 0, -rz)), "bw_upgrades", Villager.Profession.LIBRARIAN, "<aqua><b>TEAM-VERBESSERUNGEN</b>", "<gray>Rechtsklick");
        holo(sp[0] + 0.5, FLOOR + 4.5, sp[1] + 0.5, "<" + t.color.mm + "><b>TEAM " + t.color.label.toUpperCase(), 1.4f);
    }

    private void npc(Location l, String tag, Villager.Profession prof, String name, String sub) {
        w.spawn(l, Villager.class, v -> {
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setPersistent(false);
            v.setProfession(prof);
            v.setVillagerType(Villager.Type.PLAINS);
            v.customName(Msg.mm(name));
            v.setCustomNameVisible(true);
            v.addScoreboardTag(tag);
        });
        holo(l.getX(), l.getY() + 2.45, l.getZ(), sub, 0.8f);
    }

    // ------------------------------------------------------------------ Warteschlange

    public void join(Player p, Mode m) {
        if (state == State.RUNNING || state == State.ENDING) {
            Msg.send(p, "<red>Eine Bedwars-Runde läuft. <gray>/bw zuschauen");
            return;
        }
        if (state == State.COUNTDOWN && mode != m) {
            Msg.send(p, "<red>Gleich startet eine " + mode.label + "-Runde – mach mit <yellow>/bw " + mode.name().toLowerCase() + "</yellow> mit.");
            return;
        }
        queue.put(p.getUniqueId(), m);
        long count = queue.values().stream().filter(x -> x == m).count();
        Msg.send(p, "Für <aqua>Bedwars " + m.label + "</aqua> angemeldet (" + count + " Spieler). Ab 2 geht's los.");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
    }

    long queued(Mode m) { return queue.values().stream().filter(x -> x == m).count(); }

    private void tick() {
        queue.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        switch (state) {
            case WAITING -> {
                for (Mode m : Mode.values()) {
                    if (queued(m) >= 2) {
                        mode = m;
                        state = State.COUNTDOWN;
                        timer = plugin.getConfig().getInt("bedwars.countdown-seconds", 15);
                        break;
                    }
                }
            }
            case COUNTDOWN -> {
                List<UUID> ids = idsFor(mode);
                if (ids.size() < 2) { state = State.WAITING; return; }
                int k = teamCount(ids.size());
                for (UUID id : ids) {
                    Player p = Bukkit.getPlayer(id);
                    if (p == null) continue;
                    p.sendActionBar(Msg.mm("<aqua>Bedwars " + mode.label + "</aqua> startet in <white>" + timer + "s</white> – " + ids.size() + " Spieler, " + k + " Inseln"));
                    if (timer <= 5) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f);
                }
                if (--timer <= 0) start();
            }
            case RUNNING -> {
                gameSeconds++;
                timeline();
                gensSlow();
                traps();
                healPools();
                mobs();
                for (BTeam t : teams) for (UUID id : t.members) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null && inGame(p) && p.getGameMode() == GameMode.SURVIVAL) enforceGear(p);
                }
                updateBar();
                for (Player v : w.getPlayers()) scoreboard(v);
                expireOffline();
                if (testMode) {
                    boolean any = false;
                    for (UUID id : teamOf.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null && p.getWorld().equals(w)) any = true; }
                    if (!any) end(null);
                } else checkWin();
            }
            default -> {}
        }
    }

    private int teamCount(int players) {
        return Math.min(TeamColor.values().length, Math.max(2, (int) Math.ceil(players / (double) mode.size)));
    }

    private List<UUID> idsFor(Mode m) {
        List<UUID> l = new ArrayList<>();
        for (var e : queue.entrySet()) if (e.getValue() == m) l.add(e.getKey());
        return l;
    }

    private void start() {
        List<Player> players = new ArrayList<>();
        for (UUID id : idsFor(mode)) { Player p = Bukkit.getPlayer(id); if (p != null) players.add(p); }
        for (Player p : players) queue.remove(p.getUniqueId());
        if (players.size() < 2) { state = State.WAITING; return; }
        int k = teamCount(players.size());
        resetRound();
        for (int i = 0; i < k; i++) teams.add(new BTeam(TeamColor.values()[i]));
        // Server-Teams (/team) möglichst zusammenlassen
        players.sort(Comparator.comparing(p -> plugin.teams() == null ? "" : String.valueOf(plugin.teams().tag(p.getUniqueId()))));
        if (plugin.teams() == null) Collections.shuffle(players, de.gambling.core.casino.CasinoGui.RNG);
        int idx = 0;
        for (Player p : players) {
            BTeam t = teams.get(Math.min(k - 1, idx / mode.size));
            // falls ein Team voll ist, nächstes freies
            if (t.members.size() >= mode.size) for (BTeam o : teams) if (o.members.size() < mode.size) { t = o; break; }
            t.members.add(p.getUniqueId());
            teamOf.put(p.getUniqueId(), t);
            idx++;
        }
        buildArena(k);
        for (Player p : players) launch(p);
        state = State.RUNNING;
        broadcast("<aqua><b>Bedwars " + mode.label + " beginnt!</b></aqua> " + players.size() + " Spieler auf " + k + " Inseln.");
        broadcast("<gray>Schütze dein Bett, kauf im <gold>Item-Shop</gold> ein und verbessere dein Team mit <aqua>Diamanten</aqua>!");
    }

    private void resetRound() {
        offline.clear();
        teams.clear();
        teamOf.clear();
        eliminated.clear();
        pstate.clear();
        gameSeconds = 0;
        diaTimer = DIA_INTERVAL[0];
        emTimer = EM_INTERVAL[0];
    }

    private void launch(Player p) {
        BTeam t = teamOf.get(p.getUniqueId());
        if (plugin.tables() != null && plugin.tables().seated(p)) plugin.tables().handleItem(p, "table_leave");
        p.teleport(t.spawn);
        kit(p);
        p.showBossBar(bar);
        p.showTitle(Title.title(Msg.mm("<" + t.color.mm + "><b>TEAM " + t.color.label.toUpperCase()), Msg.mm("<gray>Schütze dein Bett!"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
        p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.3f);
    }

    /** Testmodus: alleine Shop, Spawner, Verbesserungen und Bettabbau ausprobieren. */
    private void startTest(Player p) {
        queue.remove(p.getUniqueId());
        mode = Mode.SOLO;
        resetRound();
        testMode = true;
        teams.add(new BTeam(TeamColor.ROT));
        teams.add(new BTeam(TeamColor.BLAU));
        teams.get(0).members.add(p.getUniqueId());
        teamOf.put(p.getUniqueId(), teams.get(0));
        buildArena(2);
        launch(p);
        p.getInventory().addItem(new ItemStack(IRON, 64), new ItemStack(GOLD, 32), new ItemStack(DIA, 12), new ItemStack(EM, 6));
        state = State.RUNNING;
        Msg.send(p, "<yellow><b>Bedwars-Testmodus</b></yellow>: Startkapital bekommen, das blaue Bett darfst du zerstören. "
                + "Keine Belohnung. Beenden mit <yellow>/bw stop</yellow>.");
    }

    // ------------------------------------------------------------------ Ausrüstung

    static final String T_SWORD = "bw_sword", T_PICK = "bw_pick", T_AXE = "bw_axe", T_SHEARS = "bw_shears";

    private void kit(Player p) {
        p.setGameMode(GameMode.SURVIVAL);
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setFallDistance(0);
        p.setFireTicks(0);
        for (var e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(0, tagged(unbreakable(Material.WOODEN_SWORD), T_SWORD));
        PState s = ps(p);
        if (s.pick > 0) inv.addItem(pickaxe(s.pick));
        if (s.axe > 0) inv.addItem(axe(s.axe));
        if (s.shears) inv.addItem(tagged(unbreakable(Material.SHEARS), T_SHEARS));
        armor(p);
        enforceGear(p);
    }

    void armor(Player p) {
        BTeam t = teamOf.get(p.getUniqueId());
        int tier = ps(p).armor;
        Material[][] sets = {{Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS}, {Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS},
                {Material.IRON_LEGGINGS, Material.IRON_BOOTS}, {Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS}};
        PlayerInventory inv = p.getInventory();
        inv.setHelmet(leather(Material.LEATHER_HELMET, t.color.armor));
        inv.setChestplate(leather(Material.LEATHER_CHESTPLATE, t.color.armor));
        inv.setLeggings(tier == 0 ? leather(sets[0][0], t.color.armor) : unbreakable(sets[tier][0]));
        inv.setBoots(tier == 0 ? leather(sets[0][1], t.color.armor) : unbreakable(sets[tier][1]));
        enforceGear(p);
    }

    static final Material[] PICKS = {null, Material.WOODEN_PICKAXE, Material.IRON_PICKAXE, Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE};
    static final Material[] AXES = {null, Material.WOODEN_AXE, Material.STONE_AXE, Material.IRON_AXE, Material.DIAMOND_AXE};
    static final int[] PICK_EFF = {0, 1, 2, 3, 3}, AXE_EFF = {0, 1, 1, 2, 3};

    static ItemStack pickaxe(int tier) {
        ItemStack it = tagged(unbreakable(PICKS[tier]), T_PICK);
        it.editMeta(m -> m.addEnchant(Enchantment.EFFICIENCY, PICK_EFF[tier], true));
        return it;
    }

    static ItemStack axe(int tier) {
        ItemStack it = tagged(unbreakable(AXES[tier]), T_AXE);
        it.editMeta(m -> m.addEnchant(Enchantment.EFFICIENCY, AXE_EFF[tier], true));
        return it;
    }

    /** Team-Verbesserungen (Schärfe, Schutz, Eile) auf Ausrüstung anwenden. */
    void enforceGear(Player p) {
        BTeam t = teamOf.get(p.getUniqueId());
        if (t == null) return;
        boolean sword = false;
        for (ItemStack it : p.getInventory().getContents()) if (it != null && it.getType().name().endsWith("_SWORD")) sword = true;
        ItemStack cursor = p.getItemOnCursor();
        if (!sword && (cursor == null || !cursor.getType().name().endsWith("_SWORD")) && p.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING)
            p.getInventory().addItem(tagged(unbreakable(Material.WOODEN_SWORD), T_SWORD));
        for (ItemStack it : p.getInventory().getContents()) {
            if (it == null) continue;
            String n = it.getType().name();
            if (n.endsWith("_SWORD") || n.endsWith("_AXE")) {
                if (t.sharp > 0 && it.getEnchantmentLevel(Enchantment.SHARPNESS) < t.sharp) it.addUnsafeEnchantment(Enchantment.SHARPNESS, t.sharp);
            }
        }
        for (ItemStack it : p.getInventory().getArmorContents()) {
            if (it == null) continue;
            if (t.prot > 0 && it.getEnchantmentLevel(Enchantment.PROTECTION) != t.prot) it.addUnsafeEnchantment(Enchantment.PROTECTION, t.prot);
        }
        if (t.haste > 0) {
            PotionEffect cur = p.getPotionEffect(PotionEffectType.HASTE);
            if (cur == null || cur.getAmplifier() < t.haste - 1) p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, PotionEffect.INFINITE_DURATION, t.haste - 1, false, false, true));
        }
        if (gameSeconds >= 2400) p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 60, 0, false, false, false));
    }

    static ItemStack leather(Material m, Color c) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> { if (meta instanceof LeatherArmorMeta lm) lm.setColor(c); meta.setUnbreakable(true); });
        return it;
    }

    static ItemStack unbreakable(Material m) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> meta.setUnbreakable(true));
        return it;
    }

    static ItemStack tagged(ItemStack it, String tag) { return Items.tagged(it, tag); }

    // ------------------------------------------------------------------ Spawner

    private void fastTick() {
        if (state != State.RUNNING) return;
        fastTicks += 5;
        for (BTeam t : teams) {
            if (!t.aliveMembers() && !t.bed) continue;
            double mult = t.forge == 0 ? 1 : t.forge == 1 ? 1.5 : t.forge <= 3 ? 2 : 3;
            t.ironAcc += 5;
            t.goldAcc += 5;
            if (t.ironAcc >= 20 / mult) { t.ironAcc = 0; forgeDrop(t.gen, IRON, 48); }
            if (t.goldAcc >= 120 / mult) { t.goldAcc = 0; forgeDrop(t.gen, GOLD, 12); }
            if (t.forge >= 3) {
                t.emAcc += 5;
                if (t.emAcc >= 20 * 60) { t.emAcc = 0; forgeDrop(t.gen, EM, 2); }
            }
        }
        // Drehende Blöcke
        float yaw = (fastTicks * 4.5f) % 360f;
        for (ItemDisplay d : spinners) if (d.isValid()) d.setRotation(yaw, 0);
        // Unsichtbare: Rüstung für andere ausblenden
        if (fastTicks % 10 == 0) for (UUID id : teamOf.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !p.getWorld().equals(w)) continue;
            PState s = ps(p);
            boolean inv = p.hasPotionEffect(PotionEffectType.INVISIBILITY);
            if (inv || s.invisible) {
                for (Player o : w.getPlayers()) {
                    if (o == p) continue;
                    for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
                        o.sendEquipmentChange(p, slot, inv ? new ItemStack(Material.AIR) : p.getInventory().getItem(slot));
                }
            }
            s.invisible = inv;
        }
    }

    private void gensSlow() {
        int dTier = diaTier(), eTier = emTier();
        if (--diaTimer <= 0) {
            diaTimer = DIA_INTERVAL[dTier - 1];
            for (Location l : diamondGens) drop(l, DIA, 4);
        }
        if (--emTimer <= 0) {
            emTimer = EM_INTERVAL[eTier - 1];
            for (Location l : emeraldGens) drop(l, EM, 2);
        }
        for (TextDisplay td : diaHolos)
            if (td.isValid()) td.text(Msg.mm("<aqua><b>Diamant</b>\n<yellow>Stufe " + roman(dTier) + "\n<gray>Nächster in <white>" + diaTimer + "s"));
        if (emHolo != null && emHolo.isValid())
            emHolo.text(Msg.mm("<green><b>Smaragd</b>\n<yellow>Stufe " + roman(eTier) + "\n<gray>Nächster in <white>" + emTimer + "s"));
    }

    int diaTier() { return gameSeconds >= 1080 ? 3 : gameSeconds >= 360 ? 2 : 1; }

    int emTier() { return gameSeconds >= 1440 ? 3 : gameSeconds >= 720 ? 2 : 1; }

    static String roman(int n) { return n == 1 ? "I" : n == 2 ? "II" : n == 3 ? "III" : "IV"; }

    private Item drop(Location l, Material m, int max) {
        int n = 0;
        for (Entity e : w.getNearbyEntities(l, 1.5, 1.5, 1.5))
            if (e instanceof Item it && it.getItemStack().getType() == m) n += it.getItemStack().getAmount();
        if (n >= max) return null;
        Item it = w.dropItem(l, new ItemStack(m));
        it.setVelocity(new Vector(0, 0, 0));
        return it;
    }

    /** Team-Schmiede: Items werden unter Teamkollegen am Generator geteilt. */
    private void forgeDrop(Location l, Material m, int max) {
        Item it = drop(l, m, max);
        if (it != null) it.addScoreboardTag("bw_forge");
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p) || !p.getWorld().equals(w)) return;
        if (!inGame(p) || p.getGameMode() != GameMode.SURVIVAL) { e.setCancelled(true); return; }
        if (!e.getItem().getScoreboardTags().contains("bw_forge")) return;
        BTeam t = teamOf.get(p.getUniqueId());
        ItemStack stack = e.getItem().getItemStack();
        for (UUID id : t.members) {
            Player m = Bukkit.getPlayer(id);
            if (m == null || m == p || !inGame(m) || m.getGameMode() != GameMode.SURVIVAL) continue;
            if (m.getLocation().distanceSquared(e.getItem().getLocation()) > 3.0 * 3.0) continue;
            m.getInventory().addItem(stack.clone());
            m.playSound(m.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.3f, 1.6f);
        }
    }

    // ------------------------------------------------------------------ Zeitplan

    private Ev nextEvent() {
        for (Ev e : EVENTS) if (e.at() > gameSeconds) return e;
        return null;
    }

    private void timeline() {
        for (Ev e : EVENTS) {
            if (e.at() != gameSeconds) continue;
            switch (e.name()) {
                case "Diamant II", "Diamant III" -> broadcast("<aqua><b>Diamant-Spawner</b></aqua> sind jetzt <yellow>" + e.name().substring(8) + "</yellow>!");
                case "Smaragd II", "Smaragd III" -> broadcast("<green><b>Smaragd-Spawner</b></green> sind jetzt <yellow>" + e.name().substring(8) + "</yellow>!");
                case "Betten weg" -> {
                    for (BTeam t : teams) if (t.bed) destroyBed(t, null);
                    broadcast("<red><b>Alle Betten wurden zerstört!</b></red> Ab jetzt gibt es keinen Respawn mehr.");
                    titleAll("<red><b>BETTEN WEG!", "<gray>Kein Respawn mehr");
                }
                case "Showdown" -> {
                    broadcast("<dark_red><b>SHOWDOWN!</b></dark_red> <gray>Alle leuchten – in 10 Minuten ist Schluss.");
                    titleAll("<dark_red><b>SHOWDOWN", "<gray>Alle Spieler leuchten");
                }
                case "Spielende" -> {
                    BTeam best = null;
                    int bestN = -1;
                    boolean tie = false;
                    for (BTeam t : teams) {
                        int n = t.alive();
                        if (n > bestN) { best = t; bestN = n; tie = false; } else if (n == bestN) tie = true;
                    }
                    end(tie ? null : best);
                }
                default -> {}
            }
        }
    }

    private void titleAll(String title, String sub) {
        for (Player p : w.getPlayers()) {
            p.showTitle(Title.title(Msg.mm(title), Msg.mm(sub)));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1f);
        }
    }

    // ------------------------------------------------------------------ Fallen & Heilquelle

    private void traps() {
        for (BTeam t : teams) {
            if (t.trapCooldown > 0) { t.trapCooldown--; continue; }
            if (t.traps.isEmpty() || t.center == null) continue;
            for (Player p : w.getPlayers()) {
                BTeam pt = teamOf.get(p.getUniqueId());
                if (pt == null || pt == t || !inGame(p) || p.getGameMode() != GameMode.SURVIVAL) continue;
                if (ps(p).milkUntil > System.currentTimeMillis()) continue;
                Location l = p.getLocation();
                double dx = l.getX() - t.center.getX(), dz = l.getZ() - t.center.getZ();
                if (dx * dx + dz * dz > 11 * 11 || Math.abs(l.getY() - FLOOR) > 12) continue;
                Trap trap = t.traps.poll();
                t.trapCooldown = 15;
                switch (trap) {
                    case BLIND -> {
                        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 160, 0));
                        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 160, 0));
                    }
                    case FATIGUE -> p.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 200, 0));
                    case ALARM -> {
                        p.removePotionEffect(PotionEffectType.INVISIBILITY);
                        p.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 200, 0));
                    }
                    case COUNTER -> {
                        for (UUID id : t.members) {
                            Player m = Bukkit.getPlayer(id);
                            if (m == null || !inGame(m)) continue;
                            m.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 300, 1));
                            m.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 300, 1));
                        }
                    }
                }
                p.showTitle(Title.title(Msg.mm("<red><b>FALLE!"), Msg.mm("<gray>Du hast eine " + trap.label + " ausgelöst")));
                p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.6f);
                for (UUID id : t.members) {
                    Player m = Bukkit.getPlayer(id);
                    if (m == null) continue;
                    m.showTitle(Title.title(Msg.mm("<red><b>FALLE AUSGELÖST!"), Msg.mm(pt.tag() + " <white>" + p.getName() + "<gray> ist in deiner Basis (" + trap.label + ")")));
                    m.playSound(m.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.5f);
                }
                break;
            }
        }
    }

    private void healPools() {
        if (gameSeconds % 2 != 0) return;
        for (BTeam t : teams) {
            if (!t.heal || t.center == null) continue;
            for (UUID id : t.members) {
                Player p = Bukkit.getPlayer(id);
                if (p == null || !inGame(p) || p.getLocation().distanceSquared(t.center) > 12 * 12) continue;
                p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 0, true, false, true));
            }
            if (gameSeconds % 6 == 0) w.spawnParticle(Particle.HEART, t.center.clone().add(0, 1.5, 0), 3, 4, 0.5, 4, 0);
        }
    }

    // ------------------------------------------------------------------ Mobs (Eisenwächter, Silberfisch)

    void summon(Player owner, Location at, EntityType type, int seconds) {
        BTeam t = teamOf.get(owner.getUniqueId());
        if (t == null) return;
        Entity e = w.spawnEntity(at, type);
        e.setPersistent(false);
        e.addScoreboardTag("bw_mob");
        e.setCustomNameVisible(true);
        mobOwner.put(e.getUniqueId(), t);
        mobLife.put(e.getUniqueId(), seconds);
        mobSummoner.put(e.getUniqueId(), owner.getUniqueId());
        nameMob(e, t, seconds);
    }

    private void nameMob(Entity e, BTeam t, int sec) {
        String what = e instanceof IronGolem ? "Wächter" : "Silberfisch";
        e.customName(Msg.mm("<" + t.color.mm + ">" + what + " " + t.color.label + " <gray>" + sec + "s"));
    }

    private void mobs() {
        for (UUID id : new ArrayList<>(mobLife.keySet())) {
            Entity e = Bukkit.getEntity(id);
            int left = mobLife.get(id) - 1;
            if (e == null || !e.isValid() || left <= 0) {
                if (e != null) e.remove();
                mobLife.remove(id);
                mobOwner.remove(id);
                mobSummoner.remove(id);
                continue;
            }
            mobLife.put(id, left);
            BTeam t = mobOwner.get(id);
            nameMob(e, t, left);
            if (e instanceof Mob m) {
                Player best = null;
                double bd = 20 * 20;
                for (Player p : w.getPlayers()) {
                    BTeam pt = teamOf.get(p.getUniqueId());
                    if (pt == null || pt == t || !inGame(p) || p.getGameMode() != GameMode.SURVIVAL) continue;
                    double d = p.getLocation().distanceSquared(e.getLocation());
                    if (d < bd) { bd = d; best = p; }
                }
                if (best != null && m.getTarget() != best) m.setTarget(best);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent e) {
        if (!e.getEntity().getWorld().equals(w)) return;
        BTeam t = mobOwner.get(e.getEntity().getUniqueId());
        if (t == null) return;
        if (!(e.getTarget() instanceof Player p) || teamOf.get(p.getUniqueId()) == t || !inGame(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        if (!e.getEntity().getWorld().equals(w) || e.getEntity() instanceof Player) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
    }

    // ------------------------------------------------------------------ Status & Ende

    private void updateBar() {
        Ev n = nextEvent();
        if (testMode) bar.name(Msg.mm("<yellow><b>TESTMODUS</b></yellow> <gray>| " + clock(gameSeconds) + " | /bw stop zum Beenden"));
        else bar.name(Msg.mm(n == null ? "<gray>" + clock(gameSeconds) : "<white>" + n.name() + " <gray>in <green>" + clock(n.at() - gameSeconds)));
        bar.progress(n == null ? 1f : Math.max(0f, Math.min(1f, 1f - (n.at() - gameSeconds) / 360f)));
    }

    static String clock(int s) { return s / 60 + ":" + String.format("%02d", s % 60); }

    /** Bedwars-Bestenliste für die Lobby. */
    public List<String[]> topWins(int n) { return stats.topWins(n); }

    /** Sidebar für Spieler in der Bedwars-Welt (sonst null). */
    public List<String> sidebar(Player p) {
        if (w == null || !p.getWorld().equals(w) || state != State.RUNNING && state != State.ENDING) return null;
        List<String> l = new ArrayList<>();
        l.add("<gray>" + (testMode ? "Testmodus" : mode.label) + " <dark_gray>• <white>" + clock(gameSeconds));
        l.add(" ");
        Ev n = nextEvent();
        l.add(n == null ? "<gray>Letzte Phase" : "<white>" + n.name() + " <gray>in <green>" + clock(n.at() - gameSeconds));
        l.add("  ");
        BTeam mine = teamOf.get(p.getUniqueId());
        for (BTeam t : teams) {
            int alive = t.alive();
            String st = t.bed ? "<green>✔" : alive > 0 ? "<yellow>" + alive : "<red>✘";
            l.add("<" + t.color.mm + "><b>" + t.color.label.charAt(0) + "</b></" + t.color.mm + "> <white>" + t.color.label + " " + st + (t == mine ? " <gray>Du" : ""));
        }
        l.add("   ");
        PState s = pstate.get(p.getUniqueId());
        if (s != null) {
            l.add("<gray>Kills: <white>" + s.kills + " <gray>Finals: <white>" + s.finals);
            l.add("<gray>Betten: <white>" + s.beds);
        }
        if (l.size() < 15) l.add("<dark_gray>/bw stats");
        return l;
    }

    private void checkWin() {
        List<BTeam> left = new ArrayList<>();
        for (BTeam t : teams) if (t.aliveMembers()) left.add(t);
        if (left.size() <= 1) end(left.isEmpty() ? null : left.get(0));
    }

    private void end(BTeam winner) {
        if (state == State.ENDING) return;
        state = State.ENDING;
        boolean test = testMode;
        long win = plugin.getConfig().getLong("bedwars.win-reward", 500), part = plugin.getConfig().getLong("bedwars.participation", 50);
        if (!test) {
            for (var e : teamOf.entrySet()) {
                boolean won = e.getValue() == winner;
                plugin.economy().deposit(e.getKey(), won ? win : part);
                PState s = pstate.getOrDefault(e.getKey(), new PState());
                Player p = Bukkit.getPlayer(e.getKey());
                stats.record(e.getKey(), p != null ? p.getName() : null, won, s.kills, s.finals, s.beds, s.deaths, eliminated.contains(e.getKey()));
                if (p != null) {
                    p.showTitle(Title.title(Msg.mm(won ? "<gold><b>SIEG!" : "<red><b>Verloren"), Msg.mm("<gold>+" + Msg.money(won ? win : part))));
                    p.playSound(p.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_WITHER_DEATH, 0.8f, 1f);
                }
            }
            stats.save();
            Bukkit.broadcast(Msg.mm(Msg.PREFIX + "<aqua>Bedwars:</aqua> " + (winner == null ? "Unentschieden." : "<b>Team " + winner.tag() + "</b> gewinnt!")));
            // Zusammenfassung: beste Killer
            List<Map.Entry<UUID, PState>> top = new ArrayList<>(pstate.entrySet());
            top.sort((a, b) -> (b.getValue().kills + b.getValue().finals) - (a.getValue().kills + a.getValue().finals));
            StringBuilder sb = new StringBuilder("<gold><b>Top-Killer:</b></gold>");
            for (int i = 0; i < Math.min(3, top.size()); i++) {
                OfflinePlayer op = Bukkit.getOfflinePlayer(top.get(i).getKey());
                PState s = top.get(i).getValue();
                sb.append(" <yellow>").append(i + 1).append(".</yellow> ").append(op.getName()).append(" <gray>(").append(s.kills + s.finals).append(")");
            }
            broadcast(sb.toString());
            if (winner != null) for (UUID id : winner.members) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.getWorld().equals(w)) fireworks(p, winner.color.armor);
            }
        } else {
            for (UUID id : teamOf.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) Msg.send(p, "Testmodus beendet."); }
        }
        for (UUID id : teamOf.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) p.hideBossBar(bar); }
        testMode = false;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (Player p : new ArrayList<>(w.getPlayers())) {
                p.setGameMode(GameMode.ADVENTURE);
                p.hideBossBar(bar);
                for (var e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
                plugin.travel().toLobby(p);
            }
            clearArena();
            for (Player p : Bukkit.getOnlinePlayers()) cleanScoreboard(p);
            teams.clear();
            teamOf.clear();
            pstate.clear();
            state = State.WAITING;
        }, test ? 20L * 2 : 20L * 10);
    }

    private void fireworks(Player p, Color c) {
        new BukkitRunnable() {
            int n = 0;
            @Override
            public void run() {
                if (n++ >= 5 || !p.isOnline() || !p.getWorld().equals(w)) { cancel(); return; }
                Firework fw = w.spawn(p.getLocation().add(0, 1, 0), Firework.class, f -> {
                    FireworkMeta m = f.getFireworkMeta();
                    m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(c).withFade(Color.WHITE).trail(true).build());
                    m.setPower(1);
                    f.setFireworkMeta(m);
                });
                fw.addScoreboardTag("bw_fw");
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    void broadcast(String mini) {
        Set<Player> to = new HashSet<>(w.getPlayers());
        for (UUID id : teamOf.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) to.add(p); }
        for (Player p : to) Msg.send(p, "<aqua>[Bedwars]</aqua> " + mini);
    }

    boolean inGame(Player p) {
        return state == State.RUNNING && teamOf.containsKey(p.getUniqueId()) && !eliminated.contains(p.getUniqueId()) && p.getWorld().equals(w);
    }

    private static long key(Block b) {
        return ((long) (b.getX() & 0x3FFFFFF) << 38) | ((long) (b.getZ() & 0x3FFFFFF) << 12) | (b.getY() & 0xFFF);
    }

    void markPlaced(Block b) { placed.add(key(b)); }

    /** Darf hier ein Spielerblock stehen? (Grenzen, nicht auf Spawnern/Händlern) */
    boolean canBuild(Block b) {
        double lim = radius + 15;
        if (Math.abs(b.getX()) > lim || Math.abs(b.getZ()) > lim || b.getY() > FLOOR + 35 || b.getY() < FLOOR - 15) return false;
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        for (BTeam t : teams) if (t.gen.distanceSquared(c) < 2.5) return false;
        for (Location l : diamondGens) if (l.distanceSquared(c) < 2.5) return false;
        for (Location l : emeraldGens) if (l.distanceSquared(c) < 2.5) return false;
        for (Entity e : w.getNearbyEntities(c, 1.2, 1.6, 1.2))
            if (e.getScoreboardTags().contains("bw_shop") || e.getScoreboardTags().contains("bw_upgrades")) return false;
        return true;
    }

    // ------------------------------------------------------------------ Bett

    private void destroyBed(BTeam owner, Player by) {
        owner.bed = false;
        // Wer offline ist, kann ohne Bett nicht mehr zurück
        for (UUID id : owner.members) if (offline.remove(id) != null) eliminated.add(id);
        owner.bedFoot.setType(Material.AIR, false);
        owner.bedHead.setType(Material.AIR, false);
        w.spawnParticle(Particle.EXPLOSION, owner.bedFoot.getLocation().add(0.5, 0.5, 0.5), 3);
        if (by != null) {
            BTeam mine = teamOf.get(by.getUniqueId());
            broadcast("<b>BETT ZERSTÖRT!</b> Das Bett von Team " + owner.tag() + " wurde von " + mine.tag() + " <yellow>" + by.getName() + "</yellow> zerstört!");
            ps(by).beds++;
            if (!testMode) plugin.economy().deposit(by.getUniqueId(), plugin.getConfig().getLong("bedwars.bed-reward", 50));
        }
        for (UUID id : owner.members) {
            Player o = Bukkit.getPlayer(id);
            if (o != null) {
                o.showTitle(Title.title(Msg.mm("<red><b>BETT ZERSTÖRT!"), Msg.mm("<gray>Du hast keinen Respawn mehr")));
                o.playSound(o.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.8f, 1.2f);
            }
        }
        for (Player o : w.getPlayers()) if (!owner.members.contains(o.getUniqueId())) o.playSound(o.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
    }

    // ------------------------------------------------------------------ Events

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!e.getBlock().getWorld().equals(w)) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE && p.hasPermission("gambling.admin")) return;
        Block b = e.getBlock();
        if (!inGame(p) || !canBuild(b)) {
            e.setCancelled(true);
            if (inGame(p)) p.sendActionBar(Msg.mm("<red>Hier kannst du nicht bauen."));
            return;
        }
        if (b.getType() == Material.TNT) {
            b.setType(Material.AIR);
            w.spawn(b.getLocation().add(0.5, 0, 0.5), TNTPrimed.class, t -> { t.setFuseTicks(52); t.setSource(p); });
            return;
        }
        placed.add(key(b));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w)) return;
        if (!inGame(p) || !canBuild(e.getBlock())) { e.setCancelled(true); return; }
        placed.add(key(e.getBlock()));
        // Eimer verschwindet nach Benutzung
        plugin.getServer().getScheduler().runTask(plugin, () -> p.getInventory().remove(Material.BUCKET));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!b.getWorld().equals(w)) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE && p.hasPermission("gambling.admin")) return;
        if (!inGame(p)) { e.setCancelled(true); return; }
        if (b.getBlockData() instanceof Bed) {
            e.setCancelled(true);
            BTeam owner = null;
            for (BTeam t : teams) if (b.equals(t.bedFoot) || b.equals(t.bedHead)) owner = t;
            BTeam mine = teamOf.get(p.getUniqueId());
            if (owner == null) return;
            if (owner == mine) { p.sendActionBar(Msg.mm("<red>Das ist dein eigenes Bett!")); return; }
            if (!owner.bed) return;
            destroyBed(owner, p);
            return;
        }
        if (!placed.remove(key(b))) {
            e.setCancelled(true);
            p.sendActionBar(Msg.mm("<red>Du kannst nur Blöcke abbauen, die Spieler gesetzt haben."));
            return;
        }
        e.setDropItems(!b.getType().name().contains("GLASS"));
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (!e.getEntity().getWorld().equals(w)) return;
        e.setYield(0);
        // Glas und Obsidian halten, Map-Blöcke und Betten bleiben
        e.blockList().removeIf(b -> !placed.contains(key(b)) || b.getType().name().contains("GLASS") || b.getType() == Material.OBSIDIAN);
        for (Block b : e.blockList()) placed.remove(key(b));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || e.getHand() != EquipmentSlot.HAND || e.getItem() == null) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!inGame(p)) return;
        ItemStack it = e.getItem();
        String tag = Items.tag(it);
        if (it.getType() == Material.FIRE_CHARGE) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.FIRE_CHARGE)) return;
            p.setCooldown(Material.FIRE_CHARGE, 10);
            it.setAmount(it.getAmount() - 1);
            Fireball fb = p.launchProjectile(Fireball.class);
            fb.setYield(2f);
            fb.setIsIncendiary(false);
            fb.setVelocity(p.getLocation().getDirection().multiply(1.2));
            return;
        }
        if ("bw_golem".equals(tag) || "bw_tower".equals(tag)) {
            e.setCancelled(true);
            if (e.getClickedBlock() == null) { p.sendActionBar(Msg.mm("<gray>Auf einen Block klicken.")); return; }
            Location at = e.getClickedBlock().getRelative(e.getBlockFace()).getLocation().add(0.5, 0, 0.5);
            if ("bw_golem".equals(tag)) {
                summon(p, at, EntityType.IRON_GOLEM, 120);
                broadcast(teamOf.get(p.getUniqueId()).tag() + " <white>" + p.getName() + "</white> <gray>hat einen Eisenwächter gerufen!");
            } else {
                if (!e.getClickedBlock().getType().isSolid()) return;
                popupTower(p, e.getClickedBlock().getRelative(BlockFace.UP));
            }
            it.setAmount(it.getAmount() - 1);
        }
    }

    /** Turm-Kit: baut einen kleinen Wollturm mit Leiter (animiert). */
    private void popupTower(Player p, Block base) {
        BTeam t = teamOf.get(p.getUniqueId());
        Vector dir = p.getLocation().getDirection().setY(0);
        int fx, fz;
        if (Math.abs(dir.getX()) > Math.abs(dir.getZ())) { fx = dir.getX() > 0 ? 1 : -1; fz = 0; } else { fx = 0; fz = dir.getZ() > 0 ? 1 : -1; }
        String ladderFacing = fx == 1 ? "west" : fx == -1 ? "east" : fz == 1 ? "north" : "south";
        List<Object[]> steps = new ArrayList<>();
        for (int y = 0; y < 6; y++) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    if (y >= 2 && y <= 3 && dx == -fx && dz == -fz) continue; // kleines Fenster hinten
                    steps.add(new Object[]{base.getRelative(dx, y, dz), t.color.wool});
                }
            steps.add(new Object[]{base.getRelative(0, y, 0), "ladder"});
        }
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                steps.add(new Object[]{base.getRelative(dx, 6, dz), t.color.wool});
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) steps.add(new Object[]{base.getRelative(dx, 7, dz), t.color.wool});
            }
        new BukkitRunnable() {
            int i = 0;
            @Override
            public void run() {
                for (int n = 0; n < 6 && i < steps.size(); n++, i++) {
                    Block b = (Block) steps.get(i)[0];
                    if (!b.getType().isAir() || !canBuild(b)) continue;
                    Object m = steps.get(i)[1];
                    if ("ladder".equals(m)) {
                        // Leiter an der Wand in Blickrichtung
                        b.setBlockData(Bukkit.createBlockData("minecraft:ladder[facing=" + ladderFacing + "]"), false);
                    } else b.setType((Material) m, false);
                    placed.add(key(b));
                    w.playSound(b.getLocation(), Sound.BLOCK_WOOL_PLACE, 0.6f, 1.2f);
                }
                if (i >= steps.size() || state != State.RUNNING) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @EventHandler
    public void onEggThrow(PlayerEggThrowEvent e) {
        if (e.getPlayer().getWorld().equals(w)) e.setHatching(false);
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent e) {
        if (!e.getEntity().getWorld().equals(w) || !(e.getEntity().getShooter() instanceof Player p) || !inGame(p)) return;
        if (e.getEntity() instanceof Egg egg) {
            BTeam t = teamOf.get(p.getUniqueId());
            // Brücken-Ei: legt hinter sich eine Wollbrücke
            new BukkitRunnable() {
                int ticks = 0;
                @Override
                public void run() {
                    if (!egg.isValid() || ++ticks > 40 || state != State.RUNNING) { cancel(); return; }
                    if (ticks < 3) return;
                    Location l = egg.getLocation();
                    Vector v = egg.getVelocity().setY(0);
                    Vector side = v.lengthSquared() < 1e-4 ? new Vector(1, 0, 0) : new Vector(-v.getZ(), 0, v.getX()).normalize();
                    for (int s = -1; s <= 1; s++) {
                        Block b = l.clone().add(side.clone().multiply(s * 0.9)).subtract(0, 2, 0).getBlock();
                        if (b.getType().isAir() && canBuild(b)) {
                            b.setType(t.color.wool, false);
                            placed.add(key(b));
                        }
                    }
                    w.playSound(l, Sound.ENTITY_CHICKEN_EGG, 0.4f, 1.5f);
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }
    }

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        if (!e.getEntity().getWorld().equals(w) || !(e.getEntity() instanceof Snowball sb) || !(sb.getShooter() instanceof Player p) || !inGame(p)) return;
        summon(p, sb.getLocation(), EntityType.SILVERFISH, 15);
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || !inGame(p)) return;
        if (e.getItem().getType() == Material.MILK_BUCKET) {
            ps(p).milkUntil = System.currentTimeMillis() + 30_000;
            Msg.send(p, "<white>Schutzmilch:</white> <gray>30 s lang lösen gegnerische Fallen bei dir nichts aus.");
        }
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            p.getInventory().remove(Material.GLASS_BOTTLE);
            p.getInventory().remove(Material.BUCKET);
            enforceGear(p);
        });
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onNpc(PlayerInteractEntityEvent e) {
        Set<String> tags = e.getRightClicked().getScoreboardTags();
        boolean isShop = tags.contains("bw_shop"), isUp = tags.contains("bw_upgrades");
        if (!isShop && !isUp) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND || !inGame(e.getPlayer())) return;
        if (isShop) shop.openShop(e.getPlayer(), 0);
        else shop.openUpgrades(e.getPlayer());
    }

    private Player attacker(Entity damager) {
        if (damager instanceof Player d) return d;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player s) return s;
        if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player s) return s;
        UUID sum = mobSummoner.get(damager.getUniqueId());
        return sum == null ? null : Bukkit.getPlayer(sum);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!e.getEntity().getWorld().equals(w)) return;
        Set<String> tags = e.getEntity().getScoreboardTags();
        if (tags.contains("bw_shop") || tags.contains("bw_upgrades") || e.getDamager().getScoreboardTags().contains("bw_fw")) { e.setCancelled(true); return; }
        // eigene Mobs nicht angreifen
        BTeam mobTeam = mobOwner.get(e.getEntity().getUniqueId());
        Player a = attacker(e.getDamager());
        if (mobTeam != null && a != null && teamOf.get(a.getUniqueId()) == mobTeam) { e.setCancelled(true); return; }
        if (!(e.getEntity() instanceof Player v)) return;
        if (!inGame(v)) { e.setCancelled(true); return; }
        BTeam vt = teamOf.get(v.getUniqueId());
        if (mobOwner.get(e.getDamager().getUniqueId()) == vt) { e.setCancelled(true); return; }
        boolean explosion = e.getDamager() instanceof Fireball || e.getDamager() instanceof TNTPrimed;
        if (a != null && a != v && teamOf.get(a.getUniqueId()) == vt) { e.setCancelled(true); return; }
        if (explosion) {
            // Feuerball/TNT: weniger Schaden, mehr Rückstoß (Feuerball-Sprung)
            e.setDamage(e.getDamage() * (a == v ? 0.25 : 0.5));
            Vector push = v.getLocation().toVector().subtract(e.getDamager().getLocation().toVector());
            if (push.lengthSquared() < 0.01) push = new Vector(0, 1, 0);
            Vector vel = push.normalize().multiply(1.25).setY(0.75);
            plugin.getServer().getScheduler().runTask(plugin, () -> v.setVelocity(v.getVelocity().add(vel)));
        }
        if (a != null && a != v) {
            PState s = ps(v);
            s.lastHit = a.getUniqueId();
            s.lastHitAt = System.currentTimeMillis();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity().getWorld().equals(w)) e.setCancelled(true);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || e.getTo().getY() > FLOOR - 30) return;
        if (inGame(p) && p.getGameMode() == GameMode.SURVIVAL) {
            ps(p).voidDeath = true;
            p.setHealth(0);
        } else if (p.getGameMode() != GameMode.SURVIVAL) p.teleport(spectator());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (!p.getWorld().equals(w)) return;
        e.deathMessage(null);
        e.setKeepInventory(false);
        e.setDroppedExp(0);
        PState s = ps(p);
        Player killer = p.getKiller();
        if ((killer == null || killer == p) && s.lastHit != null && System.currentTimeMillis() - s.lastHitAt < 10_000) killer = Bukkit.getPlayer(s.lastHit);
        if (killer == p) killer = null;
        // Ressourcen gehen an den Killer, alles andere verschwindet
        List<ItemStack> res = new ArrayList<>();
        for (ItemStack it : e.getDrops())
            if (it != null && (it.getType() == IRON || it.getType() == GOLD || it.getType() == DIA || it.getType() == EM)) res.add(it);
        e.getDrops().clear();
        boolean wasVoid = s.voidDeath;
        s.voidDeath = false;
        s.lastHit = null;
        if (!inGame(p)) return;
        if (killer != null) {
            int ir = 0, go = 0, di = 0, em = 0;
            for (ItemStack it : res) {
                killer.getInventory().addItem(it);
                if (it.getType() == IRON) ir += it.getAmount(); else if (it.getType() == GOLD) go += it.getAmount(); else if (it.getType() == DIA) di += it.getAmount(); else em += it.getAmount();
            }
            if (ir + go + di + em > 0)
                Msg.send(killer, "<gray>Beute: " + (ir > 0 ? "<white>+" + ir + " Eisen " : "") + (go > 0 ? "<gold>+" + go + " Gold " : "") + (di > 0 ? "<aqua>+" + di + " Diamant " : "") + (em > 0 ? "<green>+" + em + " Smaragd" : ""));
        }
        BTeam t = teamOf.get(p.getUniqueId());
        boolean finalKill = !t.bed;
        s.deaths++;
        // Werkzeuge eine Stufe runter, Schwert weg
        if (s.pick > 1) s.pick--;
        if (s.axe > 1) s.axe--;
        if (finalKill) eliminated.add(p.getUniqueId());
        if (killer != null) {
            PState ks = ps(killer);
            if (finalKill) ks.finals++; else ks.kills++;
            if (!testMode) plugin.economy().deposit(killer.getUniqueId(), plugin.getConfig().getLong(finalKill ? "bedwars.final-kill-reward" : "bedwars.kill-reward", finalKill ? 25 : 10));
            killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, finalKill ? 0.7f : 1.4f);
        }
        EntityDamageEvent last = p.getLastDamageCause();
        EntityDamageEvent.DamageCause cause = last == null ? null : last.getCause();
        String kn = killer == null ? "" : teamOf.get(killer.getUniqueId()).tag() + " <white>" + killer.getName() + "</white>";
        String how;
        if (wasVoid) how = killer != null ? "wurde von " + kn + " ins Leere gestoßen" : "ist ins Leere gefallen";
        else if (cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION || cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION)
            how = killer != null ? "wurde von " + kn + " weggesprengt" : "ist explodiert";
        else if (cause == EntityDamageEvent.DamageCause.PROJECTILE) how = killer != null ? "wurde von " + kn + " erschossen" : "wurde erschossen";
        else if (cause == EntityDamageEvent.DamageCause.FALL) how = killer != null ? "ist auf der Flucht vor " + kn + " abgestürzt" : "ist abgestürzt";
        else how = killer != null ? "wurde von " + kn + " umgehauen" : "ist gestorben";
        broadcast(t.tag() + " <white>" + p.getName() + "</white> <gray>" + how + "<gray>." + (finalKill ? " <aqua><b>FINALER KILL!</b>" : ""));
        if (finalKill) {
            boolean teamOut = !t.aliveMembers();
            if (teamOut) broadcast("<red><b>Team " + t.tag() + "<red><b> ist ausgeschieden!</b>");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        BTeam t = teamOf.get(p.getUniqueId());
        if (t == null || state != State.RUNNING || !p.getWorld().equals(w)) return;
        e.setRespawnLocation(spectator());
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            p.setGameMode(GameMode.SPECTATOR);
            if (eliminated.contains(p.getUniqueId())) {
                p.showTitle(Title.title(Msg.mm("<red><b>AUSGESCHIEDEN"), Msg.mm("<gray>Du kannst weiter zuschauen")));
                Msg.send(p, "Du bist raus – schau noch zu oder geh mit <yellow>/lobby</yellow>.");
                return;
            }
            respawnLater(p, t, "<red><b>GESTORBEN");
        });
    }

    private void respawnLater(Player p, BTeam t, String title) {
        int[] sec = {5};
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!p.isOnline() || state != State.RUNNING || !p.getWorld().equals(w) || eliminated.contains(p.getUniqueId())) { cancel(); return; }
                if (sec[0] > 0) {
                    p.showTitle(Title.title(Msg.mm(title), Msg.mm("<yellow>Respawn in " + sec[0] + "..."),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                    sec[0]--;
                    return;
                }
                cancel();
                p.teleport(t.spawn);
                kit(p);
                p.showTitle(Title.title(Msg.mm("<green><b>RESPAWN"), Msg.mm(" "), Title.Times.times(Duration.ZERO, Duration.ofMillis(800), Duration.ofMillis(300))));
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    // ------------------------------------------------------------------ Verbindung verloren / Rejoin

    /** Spieler, die während der Runde offline gegangen sind und zurückkommen dürfen. */
    private final Map<UUID, Long> offline = new HashMap<>();
    private static final long REJOIN_MS = 3 * 60_000;

    private void expireOffline() {
        long now = System.currentTimeMillis();
        for (var it = offline.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (now - e.getValue() < REJOIN_MS) continue;
            it.remove();
            BTeam t = teamOf.get(e.getKey());
            if (t == null || eliminated.contains(e.getKey())) continue;
            eliminated.add(e.getKey());
            broadcast(t.tag() + " <white>" + Bukkit.getOfflinePlayer(e.getKey()).getName() + "</white> <gray>ist nicht zurückgekommen. <aqua><b>FINALER KILL!</b>");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoinBack(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (offline.remove(p.getUniqueId()) == null) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            BTeam t = teamOf.get(p.getUniqueId());
            if (!p.isOnline() || state != State.RUNNING || t == null || eliminated.contains(p.getUniqueId())) return;
            if (!t.bed) {
                eliminated.add(p.getUniqueId());
                Msg.send(p, "<red>Dein Bett wurde zerstört, während du weg warst – du bist raus.");
                broadcast(t.tag() + " <white>" + p.getName() + "</white> <gray>ist zurück, aber ohne Bett. <aqua><b>FINALER KILL!</b>");
                return;
            }
            if (plugin.tables() != null && plugin.tables().seated(p)) plugin.tables().handleItem(p, "table_leave");
            p.getInventory().clear();
            p.teleport(spectator());
            p.setGameMode(GameMode.SPECTATOR);
            p.showBossBar(bar);
            broadcast(t.tag() + " <white>" + p.getName() + "</white> <green>ist wieder da!");
            respawnLater(p, t, "<green><b>WILLKOMMEN ZURÜCK");
        }, 20L);
    }

    // ------------------------------------------------------------------ Teamfarben, Herzen, Kollision

    /** Teamfarben/Präfix im Namen + Tabliste, keine Kollision (gemeinsam am Generator stehen), Herzen unter dem Namen. */
    private void scoreboard(Player viewer) {
        Scoreboard sb = viewer.getScoreboard();
        for (BTeam t : teams) {
            org.bukkit.scoreboard.Team st = sb.getTeam("bw_" + t.color.name());
            if (st == null) {
                st = sb.registerNewTeam("bw_" + t.color.name());
                st.color(NamedTextColor.NAMES.valueOr(t.color.mm, NamedTextColor.WHITE));
                st.prefix(Msg.mm("<" + t.color.mm + "><b>" + t.color.label.charAt(0) + "</b> "));
                st.setOption(org.bukkit.scoreboard.Team.Option.COLLISION_RULE, org.bukkit.scoreboard.Team.OptionStatus.NEVER);
                st.setAllowFriendlyFire(false);
            }
            for (UUID id : t.members) {
                OfflinePlayer op = Bukkit.getOfflinePlayer(id);
                if (op.getName() != null && !st.hasEntry(op.getName())) st.addEntry(op.getName());
            }
        }
        if (sb.getObjective("bw_hp") == null) {
            Objective hp = sb.registerNewObjective("bw_hp", Criteria.HEALTH, Msg.mm("<red>❤"));
            hp.setDisplaySlot(DisplaySlot.BELOW_NAME);
        }
    }

    private void cleanScoreboard(Player p) {
        Scoreboard sb = p.getScoreboard();
        for (TeamColor c : TeamColor.values()) {
            org.bukkit.scoreboard.Team st = sb.getTeam("bw_" + c.name());
            if (st != null) st.unregister();
        }
        Objective hp = sb.getObjective("bw_hp");
        if (hp != null) hp.unregister();
    }

    // ------------------------------------------------------------------ Teamkiste, Endertruhe, Ausrüstung schützen

    @EventHandler(priority = EventPriority.HIGH)
    public void onContainer(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null || !e.getClickedBlock().getWorld().equals(w)) return;
        Block b = e.getClickedBlock();
        Player p = e.getPlayer();
        if (b.getType() == Material.ENDER_CHEST) {
            e.setCancelled(true);
            if (!inGame(p) || p.getGameMode() != GameMode.SURVIVAL) return;
            PState s = ps(p);
            if (s.ender == null) s.ender = Bukkit.createInventory(null, 27, Msg.mm("<dark_purple>Endertruhe <gray>(nur für dich)"));
            p.openInventory(s.ender);
            p.playSound(b.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.8f, 1f);
            return;
        }
        if (b.getType() != Material.CHEST) return;
        if (!inGame(p) || p.getGameMode() != GameMode.SURVIVAL) { e.setCancelled(true); return; }
        for (BTeam t : teams) {
            if (!b.equals(t.chest)) continue;
            BTeam mine = teamOf.get(p.getUniqueId());
            if (t != mine && t.aliveMembers()) {
                e.setCancelled(true);
                p.sendActionBar(Msg.mm("<red>Die Kiste von Team " + t.tag() + "<red> ist gesperrt, solange das Team lebt."));
                p.playSound(p.getLocation(), Sound.BLOCK_CHEST_LOCKED, 1f, 1f);
            }
        }
    }

    private static boolean protectedGear(ItemStack it) {
        if (it == null) return false;
        String tag = Items.tag(it);
        return (T_SWORD.equals(tag) && it.getType() == Material.WOODEN_SWORD) || T_PICK.equals(tag) || T_AXE.equals(tag) || T_SHEARS.equals(tag);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || !inGame(p)) return;
        if (protectedGear(e.getItemDrop().getItemStack())) {
            e.setCancelled(true);
            p.sendActionBar(Msg.mm("<gray>Das kannst du nicht wegwerfen."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !p.getWorld().equals(w) || !inGame(p)) return;
        // Rüstung bleibt an
        if (e.getSlotType() == InventoryType.SlotType.ARMOR) { e.setCancelled(true); return; }
        // Werkzeuge nicht in Kisten legen
        boolean top = e.getClickedInventory() != null && e.getClickedInventory() != p.getInventory();
        if (e.getView().getTopInventory().getType() != InventoryType.CRAFTING) {
            if (e.isShiftClick() && !top && protectedGear(e.getCurrentItem())) e.setCancelled(true);
            if (top && protectedGear(e.getCursor())) e.setCancelled(true);
            if (top && e.getClick() == org.bukkit.event.inventory.ClickType.NUMBER_KEY && protectedGear(p.getInventory().getItem(e.getHotbarButton()))) e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v) || !v.getWorld().equals(w) || !(e.getDamager() instanceof Arrow a) || !(a.getShooter() instanceof Player s) || s == v) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!v.isDead()) Msg.send(s, "<white>" + v.getName() + "</white> <gray>hat noch <red>" + String.format(java.util.Locale.GERMANY, "%.1f", v.getHealth() / 2) + " ❤");
            s.playSound(s.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.8f, 1f);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        queue.remove(p.getUniqueId());
        p.hideBossBar(bar);
        BTeam t = teamOf.get(p.getUniqueId());
        if (state == State.RUNNING && t != null && !eliminated.contains(p.getUniqueId()) && p.getWorld().equals(w) && !testMode) {
            if (t.bed) {
                offline.put(p.getUniqueId(), System.currentTimeMillis());
                broadcast(t.tag() + " <white>" + p.getName() + "</white> <gray>hat die Verbindung verloren – kann 3 Minuten lang zurückkommen, solange das Bett steht.");
            } else {
                eliminated.add(p.getUniqueId());
                broadcast(t.tag() + " <white>" + p.getName() + "</white> <gray>hat das Spiel verlassen. <aqua><b>FINALER KILL!</b>");
            }
        }
    }

    @EventHandler
    public void onLeaveWorld(PlayerChangedWorldEvent e) {
        if (!e.getFrom().equals(w)) return;
        Player p = e.getPlayer();
        p.hideBossBar(bar);
        cleanScoreboard(p);
        if (teamOf.containsKey(p.getUniqueId()) && state == State.RUNNING && !offline.containsKey(p.getUniqueId())) {
            eliminated.add(p.getUniqueId());
            for (var ef : p.getActivePotionEffects()) p.removePotionEffect(ef.getType());
        }
        if (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.SURVIVAL) p.setGameMode(GameMode.ADVENTURE);
    }

    // ------------------------------------------------------------------ /bw

    private final class ModeMenu extends Gui {
        ModeMenu(Player p) {
            super(3, Msg.mm("<dark_gray>Bedwars – Modus wählen"));
            int[] slots = {10, 11, 12, 13};
            for (int i = 0; i < Mode.values().length; i++) {
                Mode m = Mode.values()[i];
                long q = queued(m);
                set(slots[i], Items.of(m.icon, (int) Math.max(1, q), "<aqua><b>" + m.label + "</b>", m.size == 1 ? "Jeder für sich" : m.size + " Spieler pro Team",
                        q + " angemeldet" + (state == State.COUNTDOWN && mode == m ? " – <green>startet gleich!" : ""), "<yellow>Klick = anmelden"),
                        e -> { p.closeInventory(); join(p, m); });
            }
            set(15, Items.of(Material.TARGET, "<yellow><b>Testmodus</b>", "Alleine üben: Shop, Spawner,", "Verbesserungen, Bett abbauen"), e -> { p.closeInventory(); p.performCommand("bw test"); });
            set(16, Items.of(Material.PAPER, "<gold><b>Statistik</b>", "Deine Siege, Kills, Betten"), e -> { p.closeInventory(); p.performCommand("bw stats"); });
            set(22, Items.of(Material.BARRIER, "<red>Abmelden"), e -> { p.closeInventory(); p.performCommand("bw leave"); });
            fill(Items.filler());
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "" -> new ModeMenu(p).open(p);
            case "solo", "1" -> join(p, Mode.SOLO);
            case "duo", "2", "2er" -> join(p, Mode.DUO);
            case "trio", "3", "3er" -> join(p, Mode.TRIO);
            case "squad", "4", "4er", "teams" -> join(p, Mode.SQUAD);
            case "leave", "verlassen" -> {
                if (queue.remove(p.getUniqueId()) != null) Msg.send(p, "Abgemeldet.");
                else if (p.getWorld().equals(w)) plugin.travel().toLobby(p);
                else Msg.send(p, "<gray>Du bist nicht angemeldet.");
            }
            case "test", "testmodus" -> {
                if (state == State.RUNNING || state == State.ENDING) { Msg.send(p, "<red>Gerade läuft schon eine Runde."); return true; }
                if (queue.keySet().stream().anyMatch(id -> !id.equals(p.getUniqueId()))) { Msg.send(p, "<red>Es warten schon andere Spieler – spielt lieber zusammen."); return true; }
                startTest(p);
            }
            case "stats", "statistik" -> stats.show(p, args.length > 1 ? args[1] : p.getName());
            case "top" -> stats.top(p);
            case "start" -> {
                if (!p.hasPermission("gambling.admin")) { Msg.send(p, "<red>Nur für Admins."); return true; }
                if (state == State.RUNNING || state == State.ENDING) { Msg.send(p, "<red>Läuft schon."); return true; }
                Mode best = null;
                long bc = 0;
                for (Mode m : Mode.values()) {
                    long c = queued(m);
                    if (c > bc) { bc = c; best = m; }
                }
                if (state == State.COUNTDOWN) best = mode;
                if (best == null || idsFor(best).size() < 2) { Msg.send(p, "<red>Mindestens 2 angemeldete Spieler nötig."); return true; }
                mode = best;
                start();
            }
            case "stop" -> {
                if (testMode && teamOf.containsKey(p.getUniqueId())) { end(null); return true; }
                if (!p.hasPermission("gambling.admin")) { Msg.send(p, "<red>Nur für Admins."); return true; }
                if (state != State.RUNNING) { Msg.send(p, "<red>Keine Runde aktiv."); return true; }
                broadcast("<red>Die Runde wurde von einem Admin beendet.");
                end(null);
            }
            case "zuschauen", "spectate" -> {
                p.teleport(spectator());
                p.setGameMode(GameMode.SPECTATOR);
            }
            default -> {
                Msg.send(p, "<aqua><b>Bedwars</b></aqua> – es werden nur so viele Inseln gebaut, wie es Teams gibt.");
                Msg.send(p, "<yellow>/bw</yellow> Menü • <yellow>/bw solo|duo|trio|squad</yellow> • <yellow>/bw test</yellow> • <yellow>/bw stats</yellow> • <yellow>/bw top</yellow> • <yellow>/bw leave</yellow> • <yellow>/bw zuschauen</yellow>"
                        + (p.hasPermission("gambling.admin") ? " <gray>| Admin: /bw start, /bw stop" : ""));
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        List<String> l = new ArrayList<>(List.of("solo", "duo", "trio", "squad", "test", "stats", "top", "leave", "zuschauen"));
        if (sender.hasPermission("gambling.admin")) l.addAll(List.of("start", "stop"));
        return l;
    }
}

package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.table.Fx;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import de.gambling.core.world.Canvas;
import de.gambling.core.world.VoidGenerator;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.time.Duration;
import java.util.*;

/**
 * TNT-Wars: zwei Teams auf schwebenden Basen, dazwischen der Abgrund. Mit TNT-Kanonen (Redstone, Wasser) und
 * Wurf-TNT die Gegner wegsprengen. Jeder hat 3 Leben; das letzte Team mit Leben gewinnt (sonst nach 10 Minuten
 * das Team mit mehr Leben). Eigene Welt, wird nach jeder Runde neu gebaut.
 */
public final class TntWars implements Listener, CommandExecutor {

    public static final String WORLD = "tntwars";
    static final int FLOOR = 64, HALF_W = 17, BASE_NEAR = 13, BASE_FAR = 35;
    static final String IT_THROW = "tnt_throw";
    /** Spieler (und ihre Blöcke) müssen auf ihrer Seite bleiben: |z| >= LIMIT. TNT fliegt frei durch. */
    static final int LIMIT = 9;

    enum State { WAITING, COUNTDOWN, RUNNING, ENDING }

    enum Team {
        ROT("Rot", NamedTextColorHolder.RED, Material.RED_WOOL, Color.RED, -1),
        BLAU("Blau", NamedTextColorHolder.BLUE, Material.BLUE_WOOL, Color.BLUE, 1);

        final String label, mm;
        final Material wool;
        final Color armor;
        final int side; // -1 = Norden (negatives z), +1 = Süden

        Team(String label, String mm, Material wool, Color armor, int side) {
            this.label = label;
            this.mm = mm;
            this.wool = wool;
            this.armor = armor;
            this.side = side;
        }
    }

    /** MiniMessage-Farben (als Konstanten, damit das Enum lesbar bleibt). */
    private static final class NamedTextColorHolder {
        static final String RED = "red", BLUE = "blue";
    }

    private final GamblingCore plugin;
    private World w;
    private final Set<UUID> queue = new LinkedHashSet<>();
    /** Gewünschtes Team (fehlt = Zufall). */
    private final Map<UUID, Team> wish = new HashMap<>();
    private final Map<UUID, Team> team = new HashMap<>();
    private final Map<UUID, Integer> lives = new HashMap<>();
    private final Map<UUID, Long> throwCd = new HashMap<>();
    private final BossBar bar = BossBar.bossBar(Msg.mm(""), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    private State state = State.WAITING;
    private int timer;

    // ---- Rundenmodus (wie ein Taktik-Shooter): erster Team mit N Rundensiegen gewinnt, Seitenwechsel zur Halbzeit
    private int phase; // 0 = Vorbereitung, 1 = Kampf, 2 = Rundenende
    private int round, winsRot, winsBlau;
    private final Map<UUID, Long> spawnProt = new HashMap<>();
    int toWin() { return plugin.getConfig().getInt("tntwars.rounds-to-win", 7); }
    int halftime() { return plugin.getConfig().getInt("tntwars.halftime-after", 6); }
    int prepSeconds() { return plugin.getConfig().getInt("tntwars.prep-seconds", 15); }

    // ---- Testmodus (alleine üben): unendlich Leben, keine Zeit, Ziel-Puppen auf der Gegnerseite
    private boolean testMode;
    private static final String DUMMY_TAG = "tnt_dummy";
    private final ArmorStand[] dummies = new ArmorStand[5];
    private final int[] dummyRespawn = new int[5];
    private int dummyHits;

    public TntWars(GamblingCore plugin) {
        this.plugin = plugin;
    }

    int maxLives() { return plugin.getConfig().getInt("tntwars.lives", 3); }
    int matchSeconds() { return plugin.getConfig().getInt("tntwars.minutes", 10) * 60; }

    public void setup() {
        w = Bukkit.getWorld(WORLD);
        if (w == null) {
            w = new WorldCreator(WORLD).generator(new VoidGenerator(FLOOR + 1)).environment(World.Environment.NORMAL)
                    .generateStructures(false).createWorld();
        }
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setDifficulty(Difficulty.NORMAL);
        w.setTime(6000);
        w.setStorm(false);
        w.setSpawnLocation(new Location(w, 0.5, FLOOR + 22, 0.5));
        for (int x = -4; x <= 3; x++) for (int z = -4; z <= 3; z++) w.getChunkAt(x, z).setForceLoaded(true);
        buildArena();
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    // ------------------------------------------------------------------ Arena

    Location spawn(Team t) {
        int z = t.side * (BASE_FAR - 3);
        return new Location(w, 0.5, FLOOR + 1, z + 0.5, t.side < 0 ? 0f : 180f, 0f);
    }

    Location spectator() {
        return new Location(w, 0.5, FLOOR + 22, 0.5, 0f, 60f);
    }

    boolean inArena(Location l) {
        return l.getWorld().equals(w) && Math.abs(l.getX()) <= 55 && Math.abs(l.getZ()) <= 55 && l.getY() > FLOOR - 25 && l.getY() < FLOOR + 40;
    }

    void buildArena() {
        Canvas c = new Canvas(w);
        c.fill(-56, FLOOR - 25, -56, 56, FLOOR + 40, 56, Material.AIR);
        for (Entity e : w.getEntities()) if (!(e instanceof Player)) e.remove();
        for (Team t : Team.values()) {
            int s = t.side;
            for (int x = -HALF_W; x <= HALF_W; x++) {
                for (int dz = BASE_NEAR; dz <= BASE_FAR; dz++) {
                    int z = s * dz;
                    boolean edge = Math.abs(x) == HALF_W || dz == BASE_NEAR || dz == BASE_FAR;
                    // dreilagiger Boden, Unterseite Stein
                    c.set(x, FLOOR - 2, z, Material.STONE);
                    c.set(x, FLOOR - 1, z, Material.SANDSTONE);
                    c.set(x, FLOOR, z, edge ? t.wool : ((x + dz) % 5 == 0 ? Material.CUT_SANDSTONE : Material.SMOOTH_SANDSTONE));
                }
            }
            // Rückwand mit Fenstern + Unterstand
            int back = s * BASE_FAR;
            for (int x = -HALF_W; x <= HALF_W; x++)
                for (int y = FLOOR + 1; y <= FLOOR + 6; y++)
                    c.set(x, y, back, (y == FLOOR + 3 || y == FLOOR + 4) && x % 4 == 0 ? Material.GLASS : Material.SMOOTH_SANDSTONE);
            c.fill(-6, FLOOR + 5, back - s * 5, 6, FLOOR + 5, back, Material.SANDSTONE_SLAB);
            // Seitenmauern (niedrig)
            for (int dz = BASE_NEAR; dz <= BASE_FAR; dz++) {
                c.set(-HALF_W, FLOOR + 1, s * dz, Material.SMOOTH_SANDSTONE_SLAB);
                c.set(HALF_W, FLOOR + 1, s * dz, Material.SMOOTH_SANDSTONE_SLAB);
            }
            // Vordere Brüstung mit Lücken für Kanonen
            for (int x = -HALF_W; x <= HALF_W; x++) if (Math.abs(x) % 5 != 0) c.set(x, FLOOR + 1, s * BASE_NEAR, Material.SMOOTH_SANDSTONE_SLAB);
            c.hologram(0.5, FLOOR + 8, back - s * 0.5, Msg.mm("<" + t.mm + "><b>TEAM " + t.label.toUpperCase() + "</b>"), 2f);
        }
        // Mauer in der Mitte: erst durchsprengen, dann trifft man die andere Seite
        for (int x = -HALF_W - 3; x <= HALF_W + 3; x++)
            for (int y = FLOOR - 6; y <= FLOOR + 16; y++)
                for (int z = -1; z <= 1; z++) {
                    int h = Canvas.hash(x * 7 + z, y * 13);
                    c.set(x, y, z, h % 9 == 0 ? Material.CRACKED_STONE_BRICKS : h % 7 == 0 ? Material.MOSSY_STONE_BRICKS : Material.STONE_BRICKS);
                }
        // Tipp-Schild über der Mauer (schwebend)
        c.hologram(0.5, FLOOR + 20, 0.5, Msg.mm("<gold><b>TNT-WARS</b>\n<gray>Bau Kanonen: TNT ins Wasser = Treibladung,\n<gray>Geschoss-TNT davor, mit Redstone zünden!\n<yellow>Erst die Mauer wegsprengen!\n<yellow>Feuerball = Wurf-TNT"), 1.3f);
    }

    // ------------------------------------------------------------------ Beitreten

    private int wishCount(Team t) {
        int n = 0;
        for (UUID id : queue) if (wish.get(id) == t) n++;
        return n;
    }

    /** Team wählen (null = Zufall). Ein Team darf höchstens 1 Spieler mehr haben als das andere. */
    public void choose(Player p, Team t) {
        if (state == State.RUNNING || state == State.ENDING) { Msg.send(p, "<red>Eine Runde läuft gerade."); return; }
        if (t != null) {
            Team other = t == Team.ROT ? Team.BLAU : Team.ROT;
            int mine = wishCount(t) - (wish.get(p.getUniqueId()) == t ? 1 : 0);
            if (mine + 1 > wishCount(other) - (wish.get(p.getUniqueId()) == other ? 1 : 0) + 1) {
                Msg.send(p, "<red>Team " + t.label + " ist schon größer – nimm das andere Team oder Zufall.");
                return;
            }
            wish.put(p.getUniqueId(), t);
        } else wish.remove(p.getUniqueId());
        if (!queue.contains(p.getUniqueId())) join(p);
        Msg.send(p, "Team: " + (t == null ? "<gray>Zufall" : "<" + t.mm + "><b>" + t.label + "</b>") + " <gray>(Rot " + wishCount(Team.ROT) + " • Blau " + wishCount(Team.BLAU) + ")");
    }

    /** Menü zur Teamwahl (Navigator). */
    public void openTeamMenu(Player p) {
        de.gambling.core.gui.Gui g = new de.gambling.core.gui.Gui(3, Msg.mm("<dark_gray>TNT-Wars – Team wählen")) {};
        g.set(11, Items.of(Material.RED_WOOL, Math.max(1, wishCount(Team.ROT)), "<red><b>Team Rot</b>", wishCount(Team.ROT) + " Spieler"), e -> { p.closeInventory(); choose(p, Team.ROT); });
        g.set(13, Items.of(Material.TNT, "<gold><b>Zufall</b>", "Teams werden ausgeglichen"), e -> { p.closeInventory(); choose(p, null); });
        g.set(15, Items.of(Material.BLUE_WOOL, Math.max(1, wishCount(Team.BLAU)), "<blue><b>Team Blau</b>", wishCount(Team.BLAU) + " Spieler"), e -> { p.closeInventory(); choose(p, Team.BLAU); });
        g.fill(Items.filler());
        g.open(p);
    }

    public void join(Player p) {
        if (state == State.RUNNING || state == State.ENDING) {
            Msg.send(p, "<red>Eine Runde läuft gerade. <gray>/tnt zuschauen");
            return;
        }
        if (!queue.add(p.getUniqueId())) {
            Msg.send(p, "Du bist schon angemeldet. <gray>(/tnt leave)");
            return;
        }
        Msg.send(p, "Für <red>TNT</red>-<gold>Wars</gold> angemeldet! (" + queue.size() + " Spieler) – ab 2 Spielern geht's los.");
        for (UUID id : queue) {
            Player o = Bukkit.getPlayer(id);
            if (o != null && o != p) Msg.send(o, "<yellow>" + p.getName() + "</yellow> macht bei TNT-Wars mit (" + queue.size() + ")");
        }
    }

    private void tick() {
        queue.removeIf(id -> Bukkit.getPlayer(id) == null);
        switch (state) {
            case WAITING -> {
                if (queue.size() >= 2) {
                    state = State.COUNTDOWN;
                    timer = plugin.getConfig().getInt("tntwars.countdown-seconds", 10);
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < 2) { state = State.WAITING; return; }
                for (UUID id : queue) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) p.sendActionBar(Msg.mm("<gold>TNT-Wars startet in <white>" + timer + "s</white> – " + queue.size() + " Spieler"));
                }
                if (--timer <= 0) start();
            }
            case RUNNING -> {
                if (testMode) { tickTest(); return; }
                tickRound();
            }
            default -> {}
        }
    }

    private int teamLives(Team t) {
        int n = 0;
        for (var e : team.entrySet()) if (e.getValue() == t) n += lives.getOrDefault(e.getKey(), 0);
        return n;
    }

    private void start() {
        List<Player> players = new ArrayList<>();
        for (UUID id : queue) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) players.add(p);
        }
        queue.clear();
        if (players.size() < 2) { state = State.WAITING; return; }
        buildArena();
        Collections.shuffle(players, de.gambling.core.casino.CasinoGui.RNG);
        team.clear();
        lives.clear();
        // Wunschteams zuerst, Rest auffüllen (ausgeglichen)
        Map<UUID, Team> assign = new HashMap<>();
        int red = 0, blue = 0;
        for (Player p : players) {
            Team wt = wish.get(p.getUniqueId());
            if (wt == Team.ROT) { assign.put(p.getUniqueId(), wt); red++; }
            else if (wt == Team.BLAU) { assign.put(p.getUniqueId(), wt); blue++; }
        }
        for (Player p : players) {
            if (assign.containsKey(p.getUniqueId())) continue;
            Team t = red <= blue ? Team.ROT : Team.BLAU;
            assign.put(p.getUniqueId(), t);
            if (t == Team.ROT) red++; else blue++;
        }
        // Alle im selben Team? Dann einen rüberschieben
        if (red == 0 || blue == 0) {
            Player mv = players.get(players.size() - 1);
            assign.put(mv.getUniqueId(), red == 0 ? Team.ROT : Team.BLAU);
        }
        wish.clear();
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            Team t = assign.get(p.getUniqueId());
            team.put(p.getUniqueId(), t);
            if (plugin.tables() != null && plugin.tables().seated(p)) plugin.tables().handleItem(p, "table_leave");
            p.showBossBar(bar);
        }
        state = State.RUNNING;
        round = 1;
        winsRot = 0;
        winsBlau = 0;
        broadcast("<gold><b>TNT-Wars beginnt!</b></gold> " + players.size() + " Spieler. Wer zuerst <yellow>" + toWin() + " Runden</yellow> gewinnt, gewinnt das Match "
                + "<gray>(Seitenwechsel nach Runde " + halftime() + ", je " + maxLives() + " Leben pro Runde, keine Zeitbegrenzung).");
        startRound(true);
    }

    // ------------------------------------------------------------------ Runden

    private void startRound(boolean rebuild) {
        if (rebuild) buildArena();
        lives.clear();
        spawnProt.clear();
        for (var en : team.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.getWorld().equals(w) && round > 1) continue;
            Team t = en.getValue();
            lives.put(p.getUniqueId(), maxLives());
            p.teleport(spawn(t));
            prepare(p, t);
            p.showBossBar(bar);
            p.showTitle(Title.title(Msg.mm("<gold><b>RUNDE " + round + "</b>"),
                    Msg.mm("<" + t.mm + ">Team " + t.label + "</" + t.mm + "> <gray>| <red>" + winsRot + "</red> : <blue>" + winsBlau + "</blue> <gray>| Vorbereitung " + prepSeconds() + "s"),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(500))));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.2f);
        }
        phase = 0;
        timer = prepSeconds();
    }

    private void tickRound() {
        int red = teamLives(Team.ROT), blue = teamLives(Team.BLAU);
        String score = "<red><b>" + winsRot + "</b></red> <gray>:</gray> <blue><b>" + winsBlau + "</b></blue>";
        // Team komplett offline/weg -> anderes Team gewinnt das Match
        boolean redOn = online(Team.ROT), blueOn = online(Team.BLAU);
        if (phase != 2 && (!redOn || !blueOn)) {
            if (!redOn && !blueOn) { end(); return; }
            matchWon(redOn ? Team.ROT : Team.BLAU, "Das andere Team hat das Spiel verlassen.");
            return;
        }
        switch (phase) {
            case 0 -> {
                bar.name(Msg.mm("<gold>Runde " + round + "</gold> <gray>| " + score + " <gray>| <yellow>Vorbereitung " + timer + "s <gray>– jetzt Kanonen bauen!"));
                bar.progress(Math.max(0f, Math.min(1f, timer / (float) prepSeconds())));
                if (timer <= 3 && timer > 0) for (UUID id : team.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f); }
                if (--timer <= 0) {
                    phase = 1;
                    timer = 0;
                    for (UUID id : team.keySet()) {
                        Player p = Bukkit.getPlayer(id);
                        if (p == null) continue;
                        p.showTitle(Title.title(Msg.mm("<red><b>FEUER FREI!"), Msg.mm("<gray>Runde " + round), Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ofMillis(300))));
                        p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.4f);
                    }
                }
            }
            case 1 -> {
                timer++;
                bar.name(Msg.mm("<gold>Runde " + round + "</gold> <gray>| " + score + " <gray>| <red>Rot ❤ " + red + "</red>  <blue>Blau ❤ " + blue + "</blue> <gray>| " + timer / 60 + ":" + String.format("%02d", timer % 60)));
                bar.progress(1f);
                if (timer % 20 == 0) refillAll();
                if (red == 0 || blue == 0) roundWon(red > 0 ? Team.ROT : Team.BLAU);
            }
            default -> {}
        }
        drawBarrier();
    }

    private boolean online(Team t) {
        for (var e : team.entrySet()) {
            if (e.getValue() != t) continue;
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && p.getWorld().equals(w)) return true;
        }
        return false;
    }

    private void roundWon(Team t) {
        phase = 2;
        if (t == Team.ROT) winsRot++; else winsBlau++;
        String score = "<red><b>" + winsRot + "</b></red> : <blue><b>" + winsBlau + "</b></blue>";
        broadcast("<" + t.mm + "><b>Team " + t.label + "</b></" + t.mm + "> gewinnt Runde " + round + "! " + score);
        for (var e : team.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            boolean won = e.getValue() == t;
            p.showTitle(Title.title(Msg.mm(won ? "<green><b>RUNDE GEWONNEN" : "<red><b>RUNDE VERLOREN"), Msg.mm(score)));
            p.playSound(p.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
        }
        if (winsRot >= toWin() || winsBlau >= toWin()) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> matchWon(t, null), 20L * 3);
            return;
        }
        boolean half = round == halftime();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (state != State.RUNNING || phase != 2) return;
            if (half) switchSides();
            round++;
            if (winsRot == toWin() - 1 && winsBlau == toWin() - 1) broadcast("<light_purple><b>ENTSCHEIDUNGSRUNDE!</b> <gray>Wer diese Runde gewinnt, gewinnt das Match.");
            startRound(true);
        }, 20L * 5);
    }

    /** Halbzeit: Seiten tauschen – alle wechseln Insel und Teamfarbe, der Spielstand wandert mit. */
    private void switchSides() {
        for (var e : team.entrySet()) e.setValue(e.getValue() == Team.ROT ? Team.BLAU : Team.ROT);
        int tmp = winsRot;
        winsRot = winsBlau;
        winsBlau = tmp;
        broadcast("<yellow><b>HALBZEIT – SEITENWECHSEL!</b></yellow> <gray>Ihr spielt jetzt auf der anderen Insel (Teamfarbe getauscht). Stand: <red>" + winsRot + "</red> : <blue>" + winsBlau);
        for (var e : team.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) Msg.send(p, "Du bist jetzt in <" + e.getValue().mm + "><b>Team " + e.getValue().label + "</b>.");
        }
    }

    private void matchWon(Team winner, String why) {
        if (state != State.RUNNING) return;
        if (why != null) broadcast("<gray>" + why);
        // Leben so setzen, dass end() den Sieger erkennt
        lives.clear();
        for (var e : team.entrySet()) lives.put(e.getKey(), e.getValue() == winner ? 1 : 0);
        end();
    }

    private void prepare(Player p, Team t) {
        p.setGameMode(GameMode.SURVIVAL);
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setFallDistance(0);
        p.setFireTicks(0);
        for (var e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        PlayerInventory inv = p.getInventory();
        inv.clear();
        int throwCount = plugin.getConfig().getInt("tntwars.throws-per-life", 3);
        inv.setItem(0, Items.tagged(Items.glow(Items.of(Material.FIRE_CHARGE, throwCount, "<gold><b>Wurf-TNT</b> <gray>(Rechtsklick)",
                "Wirft scharfes TNT", throwCount + " Stück pro Leben, 5 s Abklingzeit")), IT_THROW));
        inv.setItem(1, new ItemStack(Material.TNT, 64));
        inv.setItem(2, new ItemStack(Material.REDSTONE, 64));
        inv.setItem(3, new ItemStack(Material.REPEATER, 32));
        inv.setItem(4, new ItemStack(Material.STONE_BUTTON, 16));
        inv.setItem(5, new ItemStack(Material.WATER_BUCKET));
        inv.setItem(6, new ItemStack(Material.WATER_BUCKET));
        inv.setItem(7, new ItemStack(Material.SMOOTH_SANDSTONE, 64));
        inv.setItem(8, new ItemStack(Material.SANDSTONE_SLAB, 64));
        inv.setItem(9, new ItemStack(Material.TNT, 64));
        inv.setItem(10, new ItemStack(Material.LEVER, 8));
        inv.setItem(11, new ItemStack(Material.FLINT_AND_STEEL));
        inv.setItem(12, new ItemStack(Material.REDSTONE_TORCH, 16));
        inv.setItem(13, new ItemStack(Material.SMOOTH_SANDSTONE, 64));
        inv.setItem(14, new ItemStack(Material.LADDER, 16));
        inv.setItem(15, new ItemStack(Material.BUCKET));
        ItemStack pick = new ItemStack(Material.IRON_PICKAXE);
        pick.editMeta(m -> { m.setUnbreakable(true); m.addEnchant(org.bukkit.enchantments.Enchantment.EFFICIENCY, 3, true); });
        inv.setItem(16, pick);
        inv.setItem(17, new ItemStack(Material.SHEARS));
        inv.setItem(18, new ItemStack(Material.DISPENSER, 16));
        inv.setItem(19, new ItemStack(Material.OBSERVER, 16));
        inv.setItem(20, new ItemStack(Material.PISTON, 16));
        inv.setItem(21, new ItemStack(Material.STICKY_PISTON, 16));
        inv.setItem(22, new ItemStack(Material.SLIME_BLOCK, 16));
        inv.setItem(23, new ItemStack(Material.COMPARATOR, 16));
        inv.setItem(24, new ItemStack(Material.REDSTONE_BLOCK, 16));
        inv.setItem(25, new ItemStack(Material.STONE_PRESSURE_PLATE, 16));
        inv.setItem(26, new ItemStack(Material.GLASS, 32));
        inv.setItem(27, new ItemStack(Material.OAK_TRAPDOOR, 16));
        inv.setItem(28, new ItemStack(Material.HOPPER, 8));
        inv.setItem(29, new ItemStack(Material.TARGET, 8));
        inv.setItem(30, new ItemStack(Material.STONE_BRICKS, 64));
        inv.setItem(31, new ItemStack(Material.OBSIDIAN, 8));
        inv.setItem(32, new ItemStack(Material.SCAFFOLDING, 32));
        inv.setItem(33, new ItemStack(Material.TRIPWIRE_HOOK, 8));
        inv.setItem(34, new ItemStack(Material.STRING, 16));
        inv.setItem(35, new ItemStack(Material.TNT, 64));
        inv.setHelmet(armor(Material.LEATHER_HELMET, t));
        inv.setChestplate(armor(Material.LEATHER_CHESTPLATE, t));
        inv.setHeldItemSlot(0);
    }

    private ItemStack armor(Material m, Team t) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> {
            if (meta instanceof LeatherArmorMeta lm) lm.setColor(t.armor);
            meta.setUnbreakable(true);
        });
        return it;
    }

    private void refillAll() {
        for (UUID id : team.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || p.getGameMode() != GameMode.SURVIVAL || !p.getWorld().equals(w)) continue;
            topUp(p, Material.TNT, 128);
            topUp(p, Material.SMOOTH_SANDSTONE, 64);
            topUp(p, Material.REDSTONE, 64);
        }
    }

    private void topUp(Player p, Material m, int target) {
        int have = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.getType() == m) have += it.getAmount();
        if (have < target) p.getInventory().addItem(new ItemStack(m, target - have));
    }

    private void end() {
        if (testMode) { endTest(); return; }
        state = State.ENDING;
        int red = teamLives(Team.ROT), blue = teamLives(Team.BLAU);
        Team winner = red == blue ? null : red > blue ? Team.ROT : Team.BLAU;
        long reward = plugin.getConfig().getLong("tntwars.win-reward", 300), part = plugin.getConfig().getLong("tntwars.participation", 50);
        for (var e : team.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            boolean won = e.getValue() == winner;
            long r = won ? reward : part;
            plugin.economy().deposit(e.getKey(), r);
            if (p != null) {
                p.showTitle(Title.title(Msg.mm(winner == null ? "<yellow><b>Unentschieden" : won ? "<gold><b>SIEG!" : "<red><b>Niederlage"),
                        Msg.mm("<gold>+" + Msg.money(r))));
                p.playSound(p.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_WITHER_DEATH, 0.8f, 1f);
                p.hideBossBar(bar);
            }
        }
        String res = winner == null ? "<yellow>Unentschieden!" : "<" + winner.mm + "><b>Team " + winner.label + " gewinnt!</b>";
        Bukkit.broadcast(Msg.mm(Msg.PREFIX + "<red>TNT</red>-<gold>Wars:</gold> " + res + " <gray>(Runden <red>" + winsRot + "</red> : <blue>" + winsBlau + "</blue>)"));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (UUID id : new ArrayList<>(team.keySet())) {
                Player p = Bukkit.getPlayer(id);
                if (p != null && p.getWorld().equals(w)) {
                    p.setGameMode(GameMode.ADVENTURE);
                    plugin.travel().toLobby(p);
                }
            }
            for (Player p : w.getPlayers()) {
                p.setGameMode(GameMode.ADVENTURE);
                plugin.travel().toLobby(p);
            }
            team.clear();
            lives.clear();
            buildArena();
            state = State.WAITING;
        }, 20L * 6);
    }

    // ------------------------------------------------------------------ Testmodus

    /** Alleine testen: du gegen Ziel-Puppen. Keine Belohnung, unendlich Leben, Ende mit /tnt stop. */
    private void startTest(Player p, Team t) {
        queue.clear();
        wish.clear();
        buildArena();
        team.clear();
        lives.clear();
        testMode = true;
        dummyHits = 0;
        team.put(p.getUniqueId(), t);
        lives.put(p.getUniqueId(), maxLives());
        if (plugin.tables() != null && plugin.tables().seated(p)) plugin.tables().handleItem(p, "table_leave");
        p.teleport(spawn(t));
        prepare(p, t);
        Arrays.fill(dummyRespawn, 0);
        Team enemy = t == Team.ROT ? Team.BLAU : Team.ROT;
        for (int i = 0; i < dummies.length; i++) spawnDummy(i, enemy);
        state = State.RUNNING;
        p.showBossBar(bar);
        bar.progress(1f);
        p.showTitle(Title.title(Msg.mm("<yellow><b>TESTMODUS"), Msg.mm("<gray>Triff die Puppen auf der Gegnerseite!"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
        Msg.send(p, "<yellow><b>Testmodus</b></yellow>: unendlich Leben, keine Zeitbegrenzung, keine Belohnung. "
                + "Auf der Gegnerseite stehen Puppen – spreng sie weg! Beenden mit <yellow>/tnt stop</yellow>.");
    }

    private Team testEnemy() {
        for (Team t : team.values()) return t == Team.ROT ? Team.BLAU : Team.ROT;
        return Team.BLAU;
    }

    private void spawnDummy(int i, Team enemy) {
        int[][] pos = {{-9, BASE_NEAR + 6}, {0, BASE_NEAR + 9}, {9, BASE_NEAR + 6}, {-5, BASE_FAR - 4}, {5, BASE_FAR - 4}};
        Location l = new Location(w, pos[i][0] + 0.5, FLOOR + 1, enemy.side * pos[i][1] + 0.5, enemy.side < 0 ? 0 : 180, 0);
        // Boden unter der Puppe reparieren, falls weggesprengt
        if (l.clone().add(0, -1, 0).getBlock().getType().isAir()) l.clone().add(0, -1, 0).getBlock().setType(Material.SMOOTH_SANDSTONE, false);
        if (!l.getBlock().getType().isAir()) l.getBlock().setType(Material.AIR, false);
        dummies[i] = w.spawn(l, ArmorStand.class, a -> {
            a.setPersistent(false);
            a.addScoreboardTag(DUMMY_TAG);
            a.setArms(true);
            a.setBasePlate(false);
            a.customName(Msg.mm("<" + enemy.mm + ">Puppe " + (i + 1)));
            a.setCustomNameVisible(true);
            a.getEquipment().setHelmet(colored(Material.LEATHER_HELMET, enemy.armor));
            a.getEquipment().setChestplate(colored(Material.LEATHER_CHESTPLATE, enemy.armor));
            a.getEquipment().setLeggings(colored(Material.LEATHER_LEGGINGS, enemy.armor));
        });
    }

    private static ItemStack colored(Material m, Color c) {
        ItemStack it = new ItemStack(m);
        if (it.getItemMeta() instanceof LeatherArmorMeta lm) { lm.setColor(c); it.setItemMeta(lm); }
        return it;
    }

    private void tickTest() {
        UUID id = team.keySet().stream().findFirst().orElse(null);
        Player p = id == null ? null : Bukkit.getPlayer(id);
        if (p == null || !p.getWorld().equals(w)) { endTest(); return; }
        Team enemy = testEnemy();
        for (int i = 0; i < dummies.length; i++) {
            ArmorStand a = dummies[i];
            if (a != null && (a.isDead() || !a.isValid() || a.getLocation().getY() < FLOOR - 10)) {
                if (a.isValid()) a.remove();
                dummies[i] = null;
                dummyHits++;
                dummyRespawn[i] = 4;
                p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1f);
                p.showTitle(Title.title(Msg.mm(" "), Msg.mm("<gold>Treffer! <gray>(" + dummyHits + ")"),
                        Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(300))));
            } else if (a == null && --dummyRespawn[i] <= 0) spawnDummy(i, enemy);
        }
        bar.name(Msg.mm("<yellow><b>TESTMODUS</b></yellow> <gray>| <gold>Treffer: " + dummyHits + "</gold> | /tnt stop zum Beenden"));
        if (++timer % 20 == 0) refillAll();
        drawBarrier();
    }

    private void endTest() {
        state = State.ENDING;
        testMode = false;
        for (ArmorStand a : dummies) if (a != null) a.remove();
        Arrays.fill(dummies, null);
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains(DUMMY_TAG)) e.remove();
        for (UUID id : new ArrayList<>(team.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                p.hideBossBar(bar);
                Msg.send(p, "Testmodus beendet – <gold>" + dummyHits + "</gold> Treffer.");
                if (p.getWorld().equals(w)) { p.setGameMode(GameMode.ADVENTURE); plugin.travel().toLobby(p); }
            }
        }
        for (Player p : w.getPlayers()) { p.setGameMode(GameMode.ADVENTURE); plugin.travel().toLobby(p); }
        team.clear();
        lives.clear();
        buildArena();
        state = State.WAITING;
    }

    @EventHandler
    public void onDummyDeath(EntityDeathEvent e) {
        if (e.getEntity().getScoreboardTags().contains(DUMMY_TAG)) { e.getDrops().clear(); e.setDroppedExp(0); }
    }

    private void broadcast(String mini) {
        Set<Player> to = new HashSet<>(w.getPlayers());
        for (UUID id : team.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) to.add(p); }
        for (Player p : to) Msg.send(p, "<red>[TNT-Wars]</red> " + mini);
    }

    private boolean inMatch(Player p) {
        return state == State.RUNNING && team.containsKey(p.getUniqueId()) && p.getWorld().equals(w);
    }

    // ------------------------------------------------------------------ Events

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || e.getHand() != EquipmentSlot.HAND) return;
        if (!IT_THROW.equals(Items.tag(e.getItem()))) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        e.setCancelled(true);
        if (!inMatch(p)) return;
        if (!testMode && phase != 1) { p.sendActionBar(Msg.mm("<yellow>Erst nach der Vorbereitung!")); return; }
        long now = System.currentTimeMillis();
        if (now - throwCd.getOrDefault(p.getUniqueId(), 0L) < 5000) return;
        throwCd.put(p.getUniqueId(), now);
        p.setCooldown(Material.FIRE_CHARGE, 100);
        ItemStack hand = e.getItem();
        hand.setAmount(hand.getAmount() - 1); // verbraucht
        Location eye = p.getEyeLocation();
        TNTPrimed tnt = w.spawn(eye.clone().add(eye.getDirection().multiply(0.8)), TNTPrimed.class, t -> {
            t.setFuseTicks(45);
            t.setSource(p);
            t.setVelocity(eye.getDirection().multiply(1.25).add(new org.bukkit.util.Vector(0, 0.15, 0)));
        });
        w.playSound(eye, Sound.ENTITY_TNT_PRIMED, 1f, 1.2f);
    }

    /** Spawn-Plattform: unzerstörbar, kein Zubauen (kein Spawn-Trapping). */
    boolean inSpawnZone(Location l) {
        for (Team t : Team.values()) {
            Location s = spawn(t);
            double dx = l.getX() - s.getX(), dz = l.getZ() - s.getZ();
            if (dx * dx + dz * dz <= 3.5 * 3.5 && l.getY() >= FLOOR - 3 && l.getY() <= FLOOR + 4) return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawnProtect(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !p.getWorld().equals(w)) return;
        Long until = spawnProt.get(p.getUniqueId());
        if (until != null && until > System.currentTimeMillis() && e.getCause() != EntityDamageEvent.DamageCause.VOID) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!e.getBlock().getWorld().equals(w) || e.getPlayer().hasPermission("gambling.admin") && e.getPlayer().getGameMode() == GameMode.CREATIVE) return;
        if (!inMatch(e.getPlayer()) || !inArena(e.getBlock().getLocation())) { e.setCancelled(true); return; }
        if (inSpawnZone(e.getBlock().getLocation().add(0.5, 0.5, 0.5))) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(Msg.mm("<red>Am Spawn darf nicht gebaut werden."));
            return;
        }
        // keine Brücken über die Barriere
        Team t = team.get(e.getPlayer().getUniqueId());
        if (t != null && e.getBlock().getZ() * t.side - (t.side < 0 ? 1 : 0) < LIMIT) { // Rot: Blockkante z+1 zählt
            e.setCancelled(true);
            e.getPlayer().sendActionBar(Msg.mm("<red>Nur auf deiner Seite der Barriere bauen!"));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!e.getBlock().getWorld().equals(w) || e.getPlayer().hasPermission("gambling.admin") && e.getPlayer().getGameMode() == GameMode.CREATIVE) return;
        if (!inMatch(e.getPlayer())) e.setCancelled(true);
        else {
            // Abgebaute Blöcke direkt ins Inventar
            e.setDropItems(false);
            for (ItemStack d : e.getBlock().getDrops(e.getPlayer().getInventory().getItemInMainHand(), e.getPlayer()))
                e.getPlayer().getInventory().addItem(d);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (e.getBlock().getWorld().equals(w) && !inMatch(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (e.getPlayer().getWorld().equals(w)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity().getWorld().equals(w)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (!e.getEntity().getWorld().equals(w)) return;
        e.setYield(0f); // keine Drops
        if (!testMode && state == State.RUNNING && phase != 1) { e.setCancelled(true); return; } // Vorbereitung: nichts explodiert
        e.blockList().removeIf(b -> !inArena(b.getLocation()) || inSpawnZone(b.getLocation()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v) || !v.getWorld().equals(w)) return;
        if (!inMatch(v)) { e.setCancelled(true); return; }
        if (e.getDamager() instanceof Player a && team.get(a.getUniqueId()) == team.get(v.getUniqueId())) e.setCancelled(true);
    }

    /** Unsichtbare Wand: Spieler kommen nicht über die Mitte, Blöcke/TNT schon. */
    private boolean crossesBarrier(Player p, Location to) {
        Team t = team.get(p.getUniqueId());
        if (t == null || p.getGameMode() != GameMode.SURVIVAL) return false;
        return to.getZ() * t.side < LIMIT;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBarrier(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || !inMatch(p) || !crossesBarrier(p, e.getTo())) return;
        Team t = team.get(p.getUniqueId());
        Location back = e.getFrom().clone();
        if (back.getZ() * t.side < LIMIT) back.setZ(t.side * (LIMIT + 0.5));
        back.setYaw(e.getTo().getYaw());
        back.setPitch(e.getTo().getPitch());
        e.setTo(back);
        p.setVelocity(new org.bukkit.util.Vector(0, 0.05, t.side * 0.2));
        p.sendActionBar(Msg.mm("<red>Barriere – hier geht's nicht weiter!"));
    }

    private void drawBarrier() {
        for (Team t : Team.values()) {
            double z = t.side * (LIMIT - 0.05);
            Particle.DustOptions dust = new Particle.DustOptions(t.armor, 1.2f);
            for (int x = -HALF_W - 4; x <= HALF_W + 4; x += 2)
                for (int y = FLOOR; y <= FLOOR + 10; y += 2)
                    w.spawnParticle(Particle.DUST, x + 0.5, y + 0.5, z, 1, 0.3, 0.3, 0, 0, dust);
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || e.getTo().getY() > FLOOR - 20) return;
        if (inMatch(p) && p.getGameMode() == GameMode.SURVIVAL) p.setHealth(0);
        else if (p.getGameMode() != GameMode.SURVIVAL) p.teleport(spectator());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (!p.getWorld().equals(w)) return;
        e.setKeepInventory(true);
        e.getDrops().clear();
        e.setKeepLevel(true);
        e.deathMessage(null);
        if (!inMatch(p)) return;
        int left = testMode ? 99 : lives.merge(p.getUniqueId(), -1, Integer::sum);
        Team t = team.get(p.getUniqueId());
        Player killer = p.getKiller();
        String how = p.getLastDamageCause() != null && p.getLastDamageCause().getCause() == EntityDamageEvent.DamageCause.VOID
                || p.getLocation().getY() < FLOOR - 15 ? "ist in den Abgrund gestürzt" : "wurde weggesprengt";
        broadcast("<" + t.mm + ">" + p.getName() + "</" + t.mm + "> " + how + (killer != null && killer != p ? " <gray>(von " + killer.getName() + ")" : "")
                + " <gray>– " + (testMode ? "Testmodus, weiter geht's" : left > 0 ? left + " Leben übrig" : "<red>raus für diese Runde!"));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Team t = team.get(p.getUniqueId());
        if (t == null || !(state == State.RUNNING || state == State.ENDING)) return;
        if (!p.getWorld().equals(w) && !(e.getRespawnLocation().getWorld().equals(w))) return;
        if (lives.getOrDefault(p.getUniqueId(), 0) > 0 && state == State.RUNNING) {
            e.setRespawnLocation(spawn(t));
            spawnProt.put(p.getUniqueId(), System.currentTimeMillis() + 3000);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                prepare(p, t);
                p.sendActionBar(Msg.mm("<green>3 Sekunden Spawnschutz"));
            });
        } else {
            e.setRespawnLocation(spectator());
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                p.getInventory().clear();
                p.setGameMode(GameMode.SPECTATOR);
                Msg.send(p, "Du bist raus für diese Runde – nächste Runde geht's weiter.");
            });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        queue.remove(id);
        wish.remove(id);
        if (team.containsKey(id)) lives.put(id, 0);
        e.getPlayer().hideBossBar(bar);
    }

    @EventHandler
    public void onLeaveWorld(PlayerChangedWorldEvent e) {
        if (!e.getFrom().equals(w)) return;
        Player p = e.getPlayer();
        p.hideBossBar(bar);
        if (team.containsKey(p.getUniqueId()) && state == State.RUNNING) {
            lives.put(p.getUniqueId(), 0);
            broadcast("<yellow>" + p.getName() + "</yellow> hat das Spiel verlassen.");
        }
        if (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.SURVIVAL) p.setGameMode(GameMode.ADVENTURE);
    }

    // ------------------------------------------------------------------ /tnt

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String sub = args.length > 0 ? args[0].toLowerCase() : "join";
        switch (sub) {
            case "join", "beitreten" -> {
                if (args.length > 1) {
                    String tn = args[1].toLowerCase();
                    choose(p, tn.startsWith("r") ? Team.ROT : tn.startsWith("b") ? Team.BLAU : null);
                } else join(p);
            }
            case "team" -> openTeamMenu(p);
            case "test", "testmodus", "solo" -> {
                if (state == State.RUNNING || state == State.ENDING) { Msg.send(p, "<red>Gerade läuft schon eine Runde."); return true; }
                if (queue.stream().anyMatch(id -> !id.equals(p.getUniqueId()))) { Msg.send(p, "<red>Es warten schon andere Spieler – spielt lieber zusammen (/tnt join)."); return true; }
                String tn = args.length > 1 ? args[1].toLowerCase() : "rot";
                startTest(p, tn.startsWith("b") ? Team.BLAU : Team.ROT);
            }
            case "start" -> {
                if (!p.hasPermission("gambling.admin")) { Msg.send(p, "<red>Nur für Admins."); return true; }
                if (state == State.RUNNING) { Msg.send(p, "<red>Läuft schon."); return true; }
                if (queue.size() < 2) { Msg.send(p, "<red>Mindestens 2 angemeldete Spieler nötig (" + queue.size() + ")."); return true; }
                start();
            }
            case "stop" -> {
                if (testMode && team.containsKey(p.getUniqueId())) { endTest(); return true; }
                if (!p.hasPermission("gambling.admin")) { Msg.send(p, "<red>Nur für Admins."); return true; }
                if (state != State.RUNNING) { Msg.send(p, "<red>Keine Runde aktiv."); return true; }
                broadcast("<red>Die Runde wurde von einem Admin beendet.");
                for (UUID id : team.keySet()) lives.put(id, 0);
                end();
            }
            case "leave", "verlassen" -> {
                if (queue.remove(p.getUniqueId())) Msg.send(p, "Abgemeldet.");
                else if (p.getWorld().equals(w)) plugin.travel().toLobby(p);
            }
            case "zuschauen", "spectate" -> {
                p.teleport(spectator());
                p.setGameMode(GameMode.SPECTATOR);
                Msg.send(p, "Du schaust zu. <gray>Zurück mit /lobby");
            }
            case "reset" -> {
                if (!p.hasPermission("gambling.admin")) return true;
                buildArena();
                Msg.send(p, "Arena neu gebaut.");
            }
            default -> Msg.send(p, "<yellow>/tnt join [rot|blau]</yellow> mitmachen, <yellow>/tnt team</yellow> Team wählen, <yellow>/tnt test</yellow> alleine üben, <yellow>/tnt leave</yellow>, <yellow>/tnt zuschauen</yellow>"
                    + (p.hasPermission("gambling.admin") ? " <gray>| Admin: /tnt start, /tnt stop, /tnt reset" : ""));
        }
        return true;
    }

    public boolean running() { return state == State.RUNNING; }
    public World world() { return w; }
}

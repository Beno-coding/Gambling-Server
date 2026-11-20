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
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.*;

/**
 * Bedwars (eigene Welt): Inseln im Kreis um eine Mittelinsel – es werden genau so viele Inseln gebaut,
 * wie es Teams gibt (Solo: 1 Spieler pro Team, Duo: 2). Bett schützen, gegnerische Betten zerstören,
 * mit Eisen/Gold/Diamant/Smaragd beim Händler einkaufen. Ohne Bett gibt es keinen Respawn.
 */
public final class Bedwars implements Listener, CommandExecutor, TabCompleter {

    public static final String WORLD = "bedwars";
    static final int FLOOR = 64, ISLAND = 4;

    public enum Mode {
        SOLO(1, "Solo"), DUO(2, "2er-Teams");
        final int size;
        final String label;
        Mode(int size, String label) { this.size = size; this.label = label; }
    }

    enum TeamColor {
        ROT("Rot", "red", Material.RED_WOOL, Material.RED_CONCRETE, Material.RED_BED, Color.RED),
        BLAU("Blau", "blue", Material.BLUE_WOOL, Material.BLUE_CONCRETE, Material.BLUE_BED, Color.BLUE),
        GRUEN("Grün", "green", Material.LIME_WOOL, Material.LIME_CONCRETE, Material.LIME_BED, Color.LIME),
        GELB("Gelb", "yellow", Material.YELLOW_WOOL, Material.YELLOW_CONCRETE, Material.YELLOW_BED, Color.YELLOW),
        AQUA("Türkis", "aqua", Material.CYAN_WOOL, Material.CYAN_CONCRETE, Material.CYAN_BED, Color.AQUA),
        WEISS("Weiß", "white", Material.WHITE_WOOL, Material.WHITE_CONCRETE, Material.WHITE_BED, Color.WHITE),
        PINK("Pink", "light_purple", Material.PINK_WOOL, Material.PINK_CONCRETE, Material.PINK_BED, Color.FUCHSIA),
        GRAU("Grau", "gray", Material.GRAY_WOOL, Material.GRAY_CONCRETE, Material.GRAY_BED, Color.GRAY);

        final String label, mm;
        final Material wool, concrete, bed;
        final Color armor;

        TeamColor(String label, String mm, Material wool, Material concrete, Material bed, Color armor) {
            this.label = label; this.mm = mm; this.wool = wool; this.concrete = concrete; this.bed = bed; this.armor = armor;
        }
    }

    final class BTeam {
        final TeamColor color;
        final List<UUID> members = new ArrayList<>();
        boolean bed = true;
        Location spawn, gen;
        Block bedFoot, bedHead;

        BTeam(TeamColor c) { this.color = c; }

        String tag() { return "<" + color.mm + ">" + color.label + "</" + color.mm + ">"; }

        boolean aliveMembers() {
            for (UUID id : members) if (!eliminated.contains(id) && Bukkit.getPlayer(id) != null) return true;
            return false;
        }
    }

    enum State { WAITING, COUNTDOWN, RUNNING, ENDING }

    private final GamblingCore plugin;
    private World w;
    private final Map<UUID, Mode> queue = new LinkedHashMap<>();
    private final List<BTeam> teams = new ArrayList<>();
    private final Map<UUID, BTeam> teamOf = new HashMap<>();
    private final Set<UUID> eliminated = new HashSet<>();
    private final Map<UUID, Integer> armorTier = new HashMap<>();
    private final Set<Long> placed = new HashSet<>();
    private final List<Location> diamondGens = new ArrayList<>();
    private Location emeraldGen;
    private final BossBar bar = BossBar.bossBar(Msg.mm(""), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    private State state = State.WAITING;
    private Mode mode;
    private int timer, gameSeconds;

    public Bedwars(GamblingCore plugin) {
        this.plugin = plugin;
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
    }

    Location spectator() { return new Location(w, 0.5, FLOOR + 25, 0.5, 0f, 70f); }

    // ------------------------------------------------------------------ Arena

    private void clearArena() {
        new Canvas(w).fill(-70, FLOOR - 20, -70, 70, FLOOR + 40, 70, Material.AIR);
        for (Entity e : w.getEntities()) if (!(e instanceof Player)) e.remove();
        placed.clear();
        diamondGens.clear();
    }

    private static int r(double v) { return (int) Math.floor(v); }

    /** Baut genau so viele Inseln wie Teams. */
    private void buildArena(int k) {
        clearArena();
        Canvas c = new Canvas(w);
        // Mittelinsel mit Smaragd- und Diamant-Spawnern
        for (int x = -6; x <= 6; x++)
            for (int z = -6; z <= 6; z++) {
                if (Math.abs(x) + Math.abs(z) > 9) continue;
                c.set(x, FLOOR, z, (x + z) % 2 == 0 ? Material.END_STONE_BRICKS : Material.END_STONE);
                c.set(x, FLOOR - 1, z, Material.END_STONE);
            }
        c.set(0, FLOOR, 0, Material.EMERALD_BLOCK);
        emeraldGen = new Location(w, 0.5, FLOOR + 1.2, 0.5);
        for (int[] o : new int[][]{{5, 0}, {-5, 0}, {0, 5}, {0, -5}}) {
            c.set(o[0], FLOOR, o[1], Material.DIAMOND_BLOCK);
            diamondGens.add(new Location(w, o[0] + 0.5, FLOOR + 1.2, o[1] + 0.5));
        }
        c.hologram(0.5, FLOOR + 4, 0.5, Msg.mm("<green><b>Smaragd</b>\n<aqua>Diamanten <gray>an den Ecken"), 1.2f);

        double radius = k <= 2 ? 30 : k <= 4 ? 34 : 40;
        for (int i = 0; i < k; i++) {
            BTeam t = teams.get(i);
            double a = 2 * Math.PI * i / k;
            double cxD = Math.sin(a) * radius, czD = -Math.cos(a) * radius;
            Vector f = new Vector(-cxD, 0, -czD).normalize(); // zur Mitte
            int cx = r(cxD), cz = r(czD);
            for (int x = -ISLAND; x <= ISLAND; x++)
                for (int z = -ISLAND; z <= ISLAND; z++) {
                    boolean edge = Math.abs(x) == ISLAND || Math.abs(z) == ISLAND;
                    c.set(cx + x, FLOOR, cz + z, edge ? t.color.concrete : t.color.wool);
                    c.set(cx + x, FLOOR - 1, cz + z, Material.STONE);
                }
            Location center = new Location(w, cx + 0.5, FLOOR + 1, cz + 0.5);
            // Spawn hinten, Spawner ganz hinten, Bett vorne Richtung Mitte
            Location spawn = center.clone().subtract(f.clone().multiply(1.5));
            spawn.setDirection(f);
            t.spawn = spawn;
            Location gen = center.clone().subtract(f.clone().multiply(3.4));
            c.set(gen.getBlockX(), FLOOR, gen.getBlockZ(), Material.IRON_BLOCK);
            t.gen = new Location(w, gen.getBlockX() + 0.5, FLOOR + 1.2, gen.getBlockZ() + 0.5);
            // Bett
            BlockFaceAxis face = BlockFaceAxis.of(f);
            Block foot = w.getBlockAt(cx + face.dx * 2, FLOOR + 1, cz + face.dz * 2);
            Block head = w.getBlockAt(cx + face.dx * 3, FLOOR + 1, cz + face.dz * 3);
            c.set(foot.getX(), FLOOR, foot.getZ(), t.color.concrete);
            c.set(head.getX(), FLOOR, head.getZ(), t.color.concrete);
            foot.setBlockData(Bukkit.createBlockData(t.color.bed, "[part=foot,facing=" + face.name + "]"), false);
            head.setBlockData(Bukkit.createBlockData(t.color.bed, "[part=head,facing=" + face.name + "]"), false);
            t.bedFoot = foot;
            t.bedHead = head;
            // Händler seitlich
            Vector right = new Vector(-f.getZ(), 0, f.getX());
            Location shop = center.clone().add(right.multiply(3)).subtract(f.clone().multiply(1));
            shop.setDirection(f.clone().multiply(-1).add(right.clone().multiply(-0.5)));
            w.spawn(new Location(w, shop.getBlockX() + 0.5, FLOOR + 1, shop.getBlockZ() + 0.5, shop.getYaw(), 0), Villager.class, v -> {
                v.setAI(false);
                v.setInvulnerable(true);
                v.setSilent(true);
                v.setProfession(Villager.Profession.ARMORER);
                v.customName(Msg.mm("<gold><b>Händler</b>"));
                v.setCustomNameVisible(true);
                v.addScoreboardTag("bw_shop");
            });
            c.hologram(cx + 0.5, FLOOR + 5, cz + 0.5, Msg.mm("<" + t.color.mm + "><b>TEAM " + t.color.label.toUpperCase()), 1.5f);
        }
    }

    /** Hilfsklasse: Hauptrichtung eines Vektors als Bett-Ausrichtung. */
    private record BlockFaceAxis(String name, int dx, int dz) {
        static BlockFaceAxis of(Vector v) {
            if (Math.abs(v.getX()) > Math.abs(v.getZ())) return v.getX() > 0 ? new BlockFaceAxis("east", 1, 0) : new BlockFaceAxis("west", -1, 0);
            return v.getZ() > 0 ? new BlockFaceAxis("south", 0, 1) : new BlockFaceAxis("north", 0, -1);
        }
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
    }

    private void tick() {
        queue.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        switch (state) {
            case WAITING -> {
                for (Mode m : Mode.values()) {
                    if (queue.values().stream().filter(x -> x == m).count() >= 2) {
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
                int k = Math.max(2, (int) Math.ceil(ids.size() / (double) mode.size));
                for (UUID id : ids) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) p.sendActionBar(Msg.mm("<aqua>Bedwars " + mode.label + "</aqua> startet in <white>" + timer + "s</white> – " + ids.size() + " Spieler, " + k + " Inseln"));
                }
                if (--timer <= 0) start();
            }
            case RUNNING -> {
                gameSeconds++;
                generators();
                updateBar();
                checkWin();
            }
            default -> {}
        }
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
        int k = Math.min(TeamColor.values().length, Math.max(2, (int) Math.ceil(players.size() / (double) mode.size)));
        teams.clear();
        teamOf.clear();
        eliminated.clear();
        armorTier.clear();
        for (int i = 0; i < k; i++) teams.add(new BTeam(TeamColor.values()[i]));
        Collections.shuffle(players, de.gambling.core.casino.CasinoGui.RNG);
        for (int i = 0; i < players.size(); i++) {
            BTeam t = teams.get(i % k);
            t.members.add(players.get(i).getUniqueId());
            teamOf.put(players.get(i).getUniqueId(), t);
        }
        buildArena(k);
        for (Player p : players) {
            BTeam t = teamOf.get(p.getUniqueId());
            if (plugin.tables() != null && plugin.tables().seated(p)) plugin.tables().handleItem(p, "table_leave");
            p.teleport(t.spawn);
            kit(p);
            p.showBossBar(bar);
            p.showTitle(Title.title(Msg.mm("<" + t.color.mm + "><b>TEAM " + t.color.label.toUpperCase()), Msg.mm("<gray>Schütze dein Bett!"),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.3f);
        }
        state = State.RUNNING;
        gameSeconds = 0;
        broadcast("<aqua><b>Bedwars " + mode.label + " beginnt!</b></aqua> " + players.size() + " Spieler auf " + k + " Inseln.");
    }

    private void kit(Player p) {
        BTeam t = teamOf.get(p.getUniqueId());
        p.setGameMode(GameMode.SURVIVAL);
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setFallDistance(0);
        p.setFireTicks(0);
        for (var e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        PlayerInventory inv = p.getInventory();
        inv.clear();
        ItemStack sword = new ItemStack(Material.WOODEN_SWORD);
        sword.editMeta(m -> m.setUnbreakable(true));
        inv.setItem(0, sword);
        inv.setHelmet(leather(Material.LEATHER_HELMET, t.color.armor));
        inv.setChestplate(leather(Material.LEATHER_CHESTPLATE, t.color.armor));
        int tier = armorTier.getOrDefault(p.getUniqueId(), 0);
        Material[][] sets = {{Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS}, {Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS},
                {Material.IRON_LEGGINGS, Material.IRON_BOOTS}, {Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS}};
        inv.setLeggings(tier == 0 ? leather(sets[0][0], t.color.armor) : unbreakable(sets[tier][0]));
        inv.setBoots(tier == 0 ? leather(sets[0][1], t.color.armor) : unbreakable(sets[tier][1]));
    }

    private ItemStack leather(Material m, Color c) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> { if (meta instanceof LeatherArmorMeta lm) lm.setColor(c); meta.setUnbreakable(true); });
        return it;
    }

    private static ItemStack unbreakable(Material m) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> meta.setUnbreakable(true));
        return it;
    }

    // ------------------------------------------------------------------ Spawner

    private void generators() {
        for (BTeam t : teams) {
            if (!t.aliveMembers() && !t.bed) continue;
            drop(t.gen, Material.IRON_INGOT, 48);
            if (gameSeconds % 8 == 0) drop(t.gen, Material.GOLD_INGOT, 16);
        }
        if (gameSeconds % 30 == 0) for (Location l : diamondGens) drop(l, Material.DIAMOND, 4);
        if (gameSeconds % 60 == 0) drop(emeraldGen, Material.EMERALD, 2);
    }

    private void drop(Location l, Material m, int max) {
        int n = 0;
        for (Entity e : w.getNearbyEntities(l, 1.5, 1.5, 1.5))
            if (e instanceof Item it && it.getItemStack().getType() == m) n += it.getItemStack().getAmount();
        if (n >= max) return;
        Item it = w.dropItem(l, new ItemStack(m));
        it.setVelocity(new Vector(0, 0, 0));
    }

    // ------------------------------------------------------------------ Status & Ende

    private void updateBar() {
        StringBuilder sb = new StringBuilder();
        for (BTeam t : teams) {
            int alive = 0;
            for (UUID id : t.members) if (!eliminated.contains(id) && Bukkit.getPlayer(id) != null) alive++;
            String mark = alive == 0 ? "<dark_gray>☠" : t.bed ? "<green>✔" : "<red>" + alive;
            sb.append("<").append(t.color.mm).append("><b>").append(t.color.label.charAt(0)).append("</b></").append(t.color.mm).append(">").append(mark).append("  ");
        }
        sb.append("<gray>").append(gameSeconds / 60).append(":").append(String.format("%02d", gameSeconds % 60));
        bar.name(Msg.mm(sb.toString().trim()));
    }

    private void checkWin() {
        List<BTeam> left = new ArrayList<>();
        for (BTeam t : teams) if (t.aliveMembers()) left.add(t);
        if (left.size() <= 1) end(left.isEmpty() ? null : left.get(0));
    }

    private void end(BTeam winner) {
        state = State.ENDING;
        long win = plugin.getConfig().getLong("bedwars.win-reward", 500), part = plugin.getConfig().getLong("bedwars.participation", 50);
        for (var e : teamOf.entrySet()) {
            boolean won = e.getValue() == winner;
            plugin.economy().deposit(e.getKey(), won ? win : part);
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) {
                p.showTitle(Title.title(Msg.mm(won ? "<gold><b>SIEG!" : "<red><b>Verloren"), Msg.mm("<gold>+" + Msg.money(won ? win : part))));
                p.playSound(p.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_WITHER_DEATH, 0.8f, 1f);
                p.hideBossBar(bar);
            }
        }
        Bukkit.broadcast(Msg.mm(Msg.PREFIX + "<aqua>Bedwars:</aqua> " + (winner == null ? "Keiner überlebt." : "<b>Team " + winner.tag() + "</b> gewinnt!")));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (Player p : new ArrayList<>(w.getPlayers())) {
                p.setGameMode(GameMode.ADVENTURE);
                plugin.travel().toLobby(p);
            }
            clearArena();
            teams.clear();
            teamOf.clear();
            state = State.WAITING;
        }, 20L * 8);
    }

    private void broadcast(String mini) {
        Set<Player> to = new HashSet<>(w.getPlayers());
        for (UUID id : teamOf.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) to.add(p); }
        for (Player p : to) Msg.send(p, "<aqua>[Bedwars]</aqua> " + mini);
    }

    private boolean inGame(Player p) {
        return state == State.RUNNING && teamOf.containsKey(p.getUniqueId()) && !eliminated.contains(p.getUniqueId()) && p.getWorld().equals(w);
    }

    private static long key(Block b) {
        return ((long) (b.getX() & 0x3FFFFFF) << 38) | ((long) (b.getZ() & 0x3FFFFFF) << 12) | (b.getY() & 0xFFF);
    }

    // ------------------------------------------------------------------ Events

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!e.getBlock().getWorld().equals(w)) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE && p.hasPermission("gambling.admin")) return;
        Block b = e.getBlock();
        if (!inGame(p) || Math.abs(b.getX()) > 70 || Math.abs(b.getZ()) > 70 || b.getY() > FLOOR + 30 || b.getY() < FLOOR - 15) {
            e.setCancelled(true);
            return;
        }
        // kein Zubauen direkt auf Spawner
        for (BTeam t : teams) if (t.gen.distanceSquared(b.getLocation().add(0.5, 0.5, 0.5)) < 1.5) { e.setCancelled(true); return; }
        if (b.getType() == Material.TNT) {
            b.setType(Material.AIR);
            w.spawn(b.getLocation().add(0.5, 0, 0.5), TNTPrimed.class, t -> { t.setFuseTicks(52); t.setSource(p); });
            return;
        }
        placed.add(key(b));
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
            owner.bed = false;
            owner.bedFoot.setType(Material.AIR, false);
            owner.bedHead.setType(Material.AIR, false);
            broadcast("<b>Bett von Team " + owner.tag() + "</b> wurde von " + mine.tag() + " <yellow>" + p.getName() + "</yellow> zerstört!");
            for (UUID id : owner.members) {
                Player o = Bukkit.getPlayer(id);
                if (o != null) {
                    o.showTitle(Title.title(Msg.mm("<red><b>BETT ZERSTÖRT!"), Msg.mm("<gray>Du hast keinen Respawn mehr")));
                    o.playSound(o.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.8f, 1.2f);
                }
            }
            for (Player o : w.getPlayers()) if (!owner.members.contains(o.getUniqueId())) o.playSound(o.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.5f);
            return;
        }
        if (!placed.remove(key(b))) {
            e.setCancelled(true);
            p.sendActionBar(Msg.mm("<red>Du kannst nur Blöcke abbauen, die Spieler gesetzt haben."));
            return;
        }
        e.setDropItems(b.getType().name().endsWith("_WOOL") || b.getType() == Material.END_STONE || b.getType().name().endsWith("_PLANKS"));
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
        if (e.getItem().getType() == Material.FIRE_CHARGE && inGame(p)) {
            e.setCancelled(true);
            if (p.hasCooldown(Material.FIRE_CHARGE)) return;
            p.setCooldown(Material.FIRE_CHARGE, 10);
            e.getItem().setAmount(e.getItem().getAmount() - 1);
            Fireball fb = p.launchProjectile(Fireball.class);
            fb.setYield(2f);
            fb.setIsIncendiary(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onShop(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains("bw_shop")) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND && inGame(e.getPlayer())) new Shop(e.getPlayer()).open(e.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!e.getEntity().getWorld().equals(w)) return;
        if (e.getEntity().getScoreboardTags().contains("bw_shop")) { e.setCancelled(true); return; }
        if (!(e.getEntity() instanceof Player v)) return;
        Player a = e.getDamager() instanceof Player d ? d : (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s) ? s : null;
        if (a != null && a != v && teamOf.get(a.getUniqueId()) == teamOf.get(v.getUniqueId())) e.setCancelled(true);
        if (!inGame(v)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity().getWorld().equals(w)) e.setCancelled(true);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || e.getTo().getY() > FLOOR - 25) return;
        if (inGame(p) && p.getGameMode() == GameMode.SURVIVAL) p.setHealth(0);
        else if (p.getGameMode() != GameMode.SURVIVAL) p.teleport(spectator());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (!p.getWorld().equals(w)) return;
        e.deathMessage(null);
        e.setKeepInventory(false);
        // Ressourcen gehen an den Killer, alles andere verschwindet
        Player killer = p.getKiller();
        List<ItemStack> res = new ArrayList<>();
        for (ItemStack it : e.getDrops())
            if (it != null && (it.getType() == Material.IRON_INGOT || it.getType() == Material.GOLD_INGOT || it.getType() == Material.DIAMOND || it.getType() == Material.EMERALD)) res.add(it);
        e.getDrops().clear();
        if (killer != null && killer != p) for (ItemStack it : res) killer.getInventory().addItem(it);
        if (!inGame(p)) return;
        BTeam t = teamOf.get(p.getUniqueId());
        boolean finalKill = !t.bed;
        if (finalKill) eliminated.add(p.getUniqueId());
        String how = p.getLocation().getY() < FLOOR - 15 ? "ist ins Leere gefallen" : "ist gestorben";
        broadcast(t.tag() + " <white>" + p.getName() + "</white> " + how + (killer != null && killer != p ? " <gray>(" + killer.getName() + ")" : "")
                + (finalKill ? " <red><b>FINAL KILL!</b>" : ""));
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
                Msg.send(p, "Du bist raus – schau noch zu oder geh mit <yellow>/lobby</yellow>.");
                return;
            }
            int[] sec = {5};
            new org.bukkit.scheduler.BukkitRunnable() {
                @Override
                public void run() {
                    if (!p.isOnline() || state != State.RUNNING || !p.getWorld().equals(w)) { cancel(); return; }
                    if (sec[0] > 0) {
                        p.showTitle(Title.title(Msg.mm("<red>Gestorben"), Msg.mm("<gray>Respawn in " + sec[0] + "..."),
                                Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)));
                        sec[0]--;
                        return;
                    }
                    cancel();
                    p.teleport(t.spawn);
                    kit(p);
                }
            }.runTaskTimer(plugin, 0L, 20L);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        queue.remove(e.getPlayer().getUniqueId());
        e.getPlayer().hideBossBar(bar);
    }

    @EventHandler
    public void onLeaveWorld(PlayerChangedWorldEvent e) {
        if (!e.getFrom().equals(w)) return;
        Player p = e.getPlayer();
        p.hideBossBar(bar);
        if (teamOf.containsKey(p.getUniqueId()) && state == State.RUNNING) eliminated.add(p.getUniqueId());
        if (p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.SURVIVAL) p.setGameMode(GameMode.ADVENTURE);
    }

    // ------------------------------------------------------------------ Shop

    private record Offer(int slot, Material item, int amount, Material cur, int price, String name, String special) {}

    private static final Material IRON = Material.IRON_INGOT, GOLD = Material.GOLD_INGOT, DIA = Material.DIAMOND, EM = Material.EMERALD;

    private static final List<Offer> OFFERS = List.of(
            new Offer(10, Material.WHITE_WOOL, 16, IRON, 4, "Wolle", "wool"),
            new Offer(11, Material.END_STONE, 12, IRON, 24, "Endstein", null),
            new Offer(12, Material.OAK_PLANKS, 16, GOLD, 4, "Holz", null),
            new Offer(13, Material.GLASS, 4, IRON, 12, "Explosionsfestes Glas", null),
            new Offer(14, Material.OBSIDIAN, 4, EM, 4, "Obsidian", null),
            new Offer(19, Material.STONE_SWORD, 1, IRON, 10, "Steinschwert", "sword"),
            new Offer(20, Material.IRON_SWORD, 1, GOLD, 7, "Eisenschwert", "sword"),
            new Offer(21, Material.DIAMOND_SWORD, 1, EM, 4, "Diamantschwert", "sword"),
            new Offer(22, Material.STICK, 1, GOLD, 5, "Rückstoß-Stock", "kb"),
            new Offer(23, Material.BOW, 1, GOLD, 12, "Bogen", null),
            new Offer(24, Material.ARROW, 8, GOLD, 2, "Pfeile", null),
            new Offer(28, Material.CHAINMAIL_BOOTS, 1, IRON, 30, "Kettenrüstung (dauerhaft)", "armor1"),
            new Offer(29, Material.IRON_BOOTS, 1, GOLD, 12, "Eisenrüstung (dauerhaft)", "armor2"),
            new Offer(30, Material.DIAMOND_BOOTS, 1, EM, 6, "Diamantrüstung (dauerhaft)", "armor3"),
            new Offer(31, Material.WOODEN_PICKAXE, 1, IRON, 10, "Holzspitzhacke", null),
            new Offer(32, Material.IRON_PICKAXE, 1, GOLD, 3, "Eisenspitzhacke", null),
            new Offer(33, Material.DIAMOND_PICKAXE, 1, GOLD, 6, "Diamantspitzhacke", null),
            new Offer(34, Material.SHEARS, 1, IRON, 20, "Schere", null),
            new Offer(37, Material.GOLDEN_APPLE, 1, GOLD, 3, "Goldapfel", null),
            new Offer(38, Material.TNT, 1, GOLD, 4, "TNT (zündet sofort)", null),
            new Offer(39, Material.FIRE_CHARGE, 1, IRON, 40, "Feuerball (Rechtsklick)", null),
            new Offer(40, Material.ENDER_PEARL, 1, EM, 4, "Enderperle", null),
            new Offer(41, Material.WATER_BUCKET, 1, GOLD, 3, "Wassereimer", null),
            new Offer(42, Material.LADDER, 8, IRON, 4, "Leitern", null)
    );

    private static String curName(Material m) {
        return m == IRON ? "<white>Eisen" : m == GOLD ? "<gold>Gold" : m == DIA ? "<aqua>Diamant" : "<green>Smaragd";
    }

    private final class Shop extends Gui {
        Shop(Player p) {
            super(6, Msg.mm("<dark_gray>Händler"));
            BTeam t = teamOf.get(p.getUniqueId());
            for (Offer o : OFFERS) {
                Material show = "wool".equals(o.special()) ? t.color.wool : o.item();
                set(o.slot(), Items.of(show, o.amount(), "<white><b>" + o.name() + "</b>", "Preis: " + o.price() + " " + curName(o.cur()),
                        "<dark_gray>Klick = kaufen"), e -> buy(p, o));
            }
            set(4, Items.of(Material.BOOK, "<yellow>Bedwars-Händler", "Bezahlt wird mit Eisen, Gold,", "Diamanten und Smaragden aus den Spawnern."));
            fill(Items.filler());
        }
    }

    private void buy(Player p, Offer o) {
        if (!inGame(p)) return;
        int have = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.getType() == o.cur()) have += it.getAmount();
        if (have < o.price()) {
            Msg.send(p, "<red>Du brauchst " + o.price() + " " + curName(o.cur()) + "<red> (du hast " + have + ").");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        if (o.special() != null && o.special().startsWith("armor")) {
            int tier = o.special().charAt(5) - '0';
            if (armorTier.getOrDefault(p.getUniqueId(), 0) >= tier) { Msg.send(p, "<yellow>Die hast du schon (oder besser)."); return; }
        }
        p.getInventory().removeItem(new ItemStack(o.cur(), o.price()));
        BTeam t = teamOf.get(p.getUniqueId());
        String sp = o.special() == null ? "" : o.special();
        switch (sp) {
            case "wool" -> p.getInventory().addItem(new ItemStack(t.color.wool, o.amount()));
            case "sword" -> {
                p.getInventory().remove(Material.WOODEN_SWORD);
                p.getInventory().addItem(unbreakable(o.item()));
            }
            case "kb" -> {
                ItemStack s = new ItemStack(Material.STICK);
                s.editMeta(m -> { m.addEnchant(Enchantment.KNOCKBACK, 1, true); m.displayName(Msg.item("<gold>Rückstoß-Stock")); });
                p.getInventory().addItem(s);
            }
            case "armor1", "armor2", "armor3" -> {
                armorTier.put(p.getUniqueId(), o.special().charAt(5) - '0');
                kitArmorOnly(p);
            }
            default -> p.getInventory().addItem(new ItemStack(o.item(), o.amount()));
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
    }

    private void kitArmorOnly(Player p) {
        BTeam t = teamOf.get(p.getUniqueId());
        int tier = armorTier.getOrDefault(p.getUniqueId(), 0);
        Material[][] sets = {{Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS}, {Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS},
                {Material.IRON_LEGGINGS, Material.IRON_BOOTS}, {Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS}};
        p.getInventory().setLeggings(tier == 0 ? leather(sets[0][0], t.color.armor) : unbreakable(sets[tier][0]));
        p.getInventory().setBoots(tier == 0 ? leather(sets[0][1], t.color.armor) : unbreakable(sets[tier][1]));
    }

    // ------------------------------------------------------------------ /bw

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "solo", "1" -> join(p, Mode.SOLO);
            case "duo", "2", "2er", "teams" -> join(p, Mode.DUO);
            case "leave", "verlassen" -> {
                if (queue.remove(p.getUniqueId()) != null) Msg.send(p, "Abgemeldet.");
                else if (p.getWorld().equals(w)) plugin.travel().toLobby(p);
            }
            case "start" -> {
                if (!p.hasPermission("gambling.admin")) { Msg.send(p, "<red>Nur für Admins."); return true; }
                if (state == State.RUNNING || state == State.ENDING) { Msg.send(p, "<red>Läuft schon."); return true; }
                Mode best = null; long bc = 0;
                for (Mode m : Mode.values()) {
                    long c = queue.values().stream().filter(x -> x == m).count();
                    if (c > bc) { bc = c; best = m; }
                }
                if (state == State.COUNTDOWN) best = mode;
                if (best == null || idsFor(best).size() < 2) { Msg.send(p, "<red>Mindestens 2 angemeldete Spieler nötig."); return true; }
                mode = best;
                start();
            }
            case "stop" -> {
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
                Msg.send(p, "<yellow>/bw solo</yellow> (jeder für sich) • <yellow>/bw duo</yellow> (2er-Teams) • <yellow>/bw leave</yellow> • <yellow>/bw zuschauen</yellow>"
                        + (p.hasPermission("gambling.admin") ? " <gray>| Admin: /bw start, /bw stop" : ""));
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 ? (sender.hasPermission("gambling.admin") ? List.of("solo", "duo", "leave", "zuschauen", "start", "stop") : List.of("solo", "duo", "leave", "zuschauen")) : List.of();
    }

    public World world() { return w; }
}

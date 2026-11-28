package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import de.gambling.core.world.VoidGenerator;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.*;

/**
 * Gunfight: Taktik-Shooter 2 Teams auf der eigenen Map "Oase". Angreifer legen die Bombe auf A oder B,
 * Verteidiger verhindern oder entschärfen sie. Kaufphase mit Credits, Waffen, Schilde, Rauch- und Blendgranaten.
 * Erstes Team mit 7 Rundensiegen gewinnt, Seitenwechsel nach Runde 6.
 */
public final class Gunfight implements Listener, CommandExecutor, TabCompleter {

    public static final String WORLD = "gunfight";
    /** Ausrichtung der Waffenmodelle in der Hand (Resourcepack-Variante), umschaltbar mit /gf ausrichtung. */
    static String variant = "";
    static final String[] VARIANTS = {"", "_v1", "_v2", "_v3"};
    static final int FLOOR = GfMap.FLOOR;
    static final String T_KNIFE = "gf_knife", T_SPIKE = "gf_spike", T_SMOKE = "gf_smoke", T_FLASH = "gf_flash", T_SHOP = "gf_shop",
            T_HE = "gf_he", T_MOLLY = "gf_molly", T_SHOCK = "gf_shock", T_RECON = "gf_recon";
    static final int PLANT_TICKS = 80, DEFUSE_TICKS = 140, MAX_CREDITS = 9000;

    enum Team {
        ROT("Rot", "red", Color.RED), BLAU("Blau", "blue", Color.BLUE);
        final String label, mm;
        final Color color;
        Team(String label, String mm, Color color) { this.label = label; this.mm = mm; this.color = color; }
        Team other() { return this == ROT ? BLAU : ROT; }
        String tag() { return "<" + mm + ">" + label + "</" + mm + ">"; }
    }

    enum State { WAITING, COUNTDOWN, RUNNING, ENDING }

    enum Phase { BUY, ROUND, PLANTED, POST }

    static final class PS {
        int credits = 800;
        GfWeapon primary, secondary = GfWeapon.PISTOLE;
        int shield, smokes, flashes;
        final Map<GfWeapon, int[]> ammo = new EnumMap<>(GfWeapon.class);
        long nextShot;
        GfWeapon reloading;
        long reloadEnd;
        boolean wasFiring, alive;
        int spray, kills, deaths, plant;
        UUID lastHit;
        long lastHitAt;
        String lastWeapon = "";
        boolean lastHead, lastWall;
        long tpCooldown;
        Location lastPos;
        long equipUntil, lastShotTick;
        double recoil;
        int lastSlot = -1;
        boolean zoomed, kit;
        Location lastStep;
        int hes, mollies, assists, mvps, roundKills;
        GfAgents.Agent agent;
        int ab1, ab2, ult;
        long adrenalineUntil;
        final Map<UUID, Double> dmgBy = new HashMap<>();
    }

    final GamblingCore plugin;
    World w;
    private final Set<UUID> queue = new LinkedHashSet<>();
    private final Map<UUID, Team> wish = new HashMap<>();
    final Map<UUID, Team> team = new HashMap<>();
    private final Map<UUID, PS> ps = new HashMap<>();
    private final EnumMap<Team, Integer> wins = new EnumMap<>(Team.class), lossStreak = new EnumMap<>(Team.class);
    private final BossBar bar = BossBar.bossBar(Msg.mm(""), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
    private final Random rnd = new Random();
    State state = State.WAITING;
    Phase phase = Phase.BUY;
    private int timer, round;
    private long ticks;
    private Team attackers = Team.ROT;
    boolean testMode;
    // Deathmatch (jeder gegen jeden)
    private boolean dm, dmQueued;
    // Fallengelassene Waffen: Item-Entity -> Munition
    private final Map<UUID, int[]> dropAmmo = new HashMap<>();
    // Aktive Rauchwolken (für "Rauch löscht Feuer")
    private final List<Location> activeSmokes = new ArrayList<>();
    private final List<Snowball> trails = new ArrayList<>();
    private final ArrayDeque<Entity> decals = new ArrayDeque<>();
    private long lastDefuseTick = -100, lastPlantTick = -100;
    final GfAgents agents = new GfAgents(this);
    final Map<Team, UUID> lastFallen = new EnumMap<>(Team.class);
    final Map<UUID, Location> lastFallenAt = new HashMap<>();
    // Agenten-Auswahl im Warteraum
    private final Map<UUID, GfAgents.Agent> pick = new HashMap<>();
    private final Set<UUID> locked = new HashSet<>();
    // Maps: Abstimmung und Rotation
    private final Map<UUID, String> votes = new HashMap<>();
    private int rotation;
    private String builtMap;
    private String forcedMap;

    /** Map für das nächste Match wählen (Abstimmung > Admin-Vorgabe > Rotation) und ggf. bauen. */
    private void chooseMap(String want) {
        GfMap.Def d = want == null ? null : GfMap.find(want);
        if (d == null && forcedMap != null) d = GfMap.find(forcedMap);
        if (d == null && !votes.isEmpty()) {
            Map<String, Integer> cnt = new HashMap<>();
            for (String v : votes.values()) cnt.merge(v, 1, Integer::sum);
            d = GfMap.find(Collections.max(cnt.entrySet(), Map.Entry.comparingByValue()).getKey());
        }
        if (d == null) d = GfMap.MAPS.get(rotation++ % GfMap.MAPS.size());
        votes.clear();
        forcedMap = null;
        GfMap.select(d);
        if (!d.name().equals(builtMap)) {
            long t0 = System.nanoTime();
            GfMap.build(w);
            builtMap = d.name();
            plugin.getLogger().info("Gunfight-Map " + d.name() + " gebaut in " + (System.nanoTime() - t0) / 1_000_000 + " ms");
        }
    }
    // Bombe
    private UUID spikeCarrier;
    private Item spikeDrop;
    private Location spikeLoc;
    private TextDisplay spikeHolo;
    private ItemDisplay spikeDisplay;
    private char plantedSite;
    private int defuseProgress, defuseSaved;
    private UUID planter, lastDefuser;
    // Testmodus: Ziel-Puppen
    private final Map<UUID, Double> dummyHp = new HashMap<>();
    private final List<Location> dummySpots = new ArrayList<>();

    public Gunfight(GamblingCore plugin) {
        this.plugin = plugin;
    }

    public void setup() {
        variant = VARIANTS[Math.floorMod(plugin.getConfig().getInt("gunfight.model-variant", 0), 4)];
        w = Bukkit.getWorld(WORLD);
        if (w == null) w = new WorldCreator(WORLD).generator(new VoidGenerator(FLOOR + 1)).generateStructures(false).createWorld();
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        w.setGameRule(GameRules.NATURAL_HEALTH_REGENERATION, false);
        w.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setDifficulty(Difficulty.NORMAL);
        w.setTime(5000);
        w.setStorm(false);
        w.setSpawnLocation(spectator());
        for (int x = -5; x <= 4; x++) for (int z = -4; z <= 3; z++) w.getChunkAt(x, z).setForceLoaded(true);
        for (int x = -2; x <= 1; x++) for (int z = 8; z <= 11; z++) w.getChunkAt(x, z).setForceLoaded(true);
        for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains("gf_waitholo")) e.remove();
        buildWaitingRoom();
        chooseMap(GfMap.MAPS.get(0).name());
        rotation = 0;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::fastTick, 1L, 1L);
    }

    Location spectator() { return new Location(w, 0.5, FLOOR + 30, 10.5, 180f, 70f); }

    int toWin() { return plugin.getConfig().getInt("gunfight.rounds-to-win", 7); }
    int halftime() { return plugin.getConfig().getInt("gunfight.halftime-after", 6); }
    int buySeconds() { return plugin.getConfig().getInt("gunfight.buy-seconds", 20); }
    int roundSeconds() { return plugin.getConfig().getInt("gunfight.round-seconds", 100); }
    int spikeSeconds() { return plugin.getConfig().getInt("gunfight.spike-seconds", 45); }

    PS ps(Player p) { return ps.computeIfAbsent(p.getUniqueId(), k -> new PS()); }

    boolean alive(Player p) {
        PS s = ps.get(p.getUniqueId());
        return state == State.RUNNING && s != null && s.alive && team.containsKey(p.getUniqueId()) && p.getWorld().equals(w) && p.getGameMode() == GameMode.ADVENTURE;
    }

    boolean isAttacker(Player p) { return team.get(p.getUniqueId()) == attackers; }

    // ------------------------------------------------------------------ Warteschlange

    // ------------------------------------------------------------------ Skins (eigene Bundles)

    record Skin(String id, String suffix, String name, String desc, Material icon) {}

    static final List<Skin> SKINS = List.of(
            new Skin("standard", "", "Standard", "Die normalen Waffen", Material.IRON_INGOT),
            new Skin("glut", "_glut", "Glutkern", "Schwarzer Obsidian mit glühenden Lava-Adern", Material.MAGMA_BLOCK),
            new Skin("frost", "_frost", "Frostbiss", "Weißes Porzellan mit leuchtendem Eisblau", Material.BLUE_ICE));

    private org.bukkit.configuration.file.YamlConfiguration skinYml;
    private java.io.File skinFile;

    private org.bukkit.configuration.file.YamlConfiguration skins() {
        if (skinYml == null) {
            skinFile = new java.io.File(plugin.getDataFolder(), "gunfight-skins.yml");
            skinYml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(skinFile);
        }
        return skinYml;
    }

    /** Skin-Suffix des Spielers fürs Resourcepack-Modell. */
    String skin(Player p) {
        String id = skins().getString(p.getUniqueId().toString(), "standard");
        for (Skin s : SKINS) if (s.id().equals(id)) return s.suffix();
        return "";
    }

    void openSkinMenu(Player p) {
        Gui g = new Gui(3, Msg.mm("<dark_gray>Waffen-Skins")) {};
        String cur = skins().getString(p.getUniqueId().toString(), "standard");
        int slot = 11;
        for (Skin sk : SKINS) {
            ItemStack icon = GfWeapon.GEWEHR.item(sk.suffix());
            boolean mine = sk.id().equals(cur);
            icon.editMeta(m -> {
                m.displayName(Msg.item((mine ? "<green>" : "<white>") + "<b>" + sk.name() + "</b>"));
                m.lore(List.of(Msg.item("<gray>" + sk.desc()), Msg.item("<gray>Für alle Waffen + Karambit (inkl. Inspect)"),
                        Msg.item(mine ? "<green>Ausgewählt" : "<yellow>Klick = auswählen")));
            });
            if (mine) Items.glow(icon);
            g.set(slot, icon, e -> {
                skins().set(p.getUniqueId().toString(), sk.id());
                try { skins().save(skinFile); } catch (java.io.IOException ex) { plugin.getLogger().warning("Skins nicht gespeichert: " + ex.getMessage()); }
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
                Msg.send(p, "Skin-Bundle: <gold>" + sk.name() + "</gold>" + (plugin.resourcePack() != null && !plugin.resourcePack().has(p) ? " <gray>(sichtbar mit dem Resourcepack)" : ""));
                if (alive(p)) refreshInventory(p, ps(p), team.get(p.getUniqueId()));
                openSkinMenu(p);
            });
            slot += 2;
        }
        g.fill(Items.filler());
        g.open(p);
    }

    // ------------------------------------------------------------------ Warteraum

    static final double WX = 0.5, WZ = 160.5;

    Location waitingSpawn() { return new Location(w, WX, FLOOR + 1, WZ, 180f, 0f); }

    boolean inWaiting(Player p) {
        return p.getWorld().equals(w) && Math.abs(p.getZ() - WZ) < 20 && Math.abs(p.getX() - WX) < 20;
    }

    private void buildWaitingRoom() {
        de.gambling.core.world.Canvas c = new de.gambling.core.world.Canvas(w);
        int cx = 0, cz = 160, r = 11;
        c.fill(cx - r - 1, FLOOR - 1, cz - r - 1, cx + r + 1, FLOOR + 8, cz + r + 1, Material.AIR);
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                boolean edge = Math.abs(x) == r || Math.abs(z) == r;
                c.set(cx + x, FLOOR - 1, cz + z, Material.POLISHED_BLACKSTONE);
                c.set(cx + x, FLOOR, cz + z, edge ? Material.GOLD_BLOCK : (Math.abs(x) + Math.abs(z)) % 4 == 0 ? Material.POLISHED_DEEPSLATE : Material.DEEPSLATE_TILES);
                if (edge) for (int y = 1; y <= 4; y++) c.set(cx + x, FLOOR + y, cz + z, y == 4 ? Material.GOLD_BLOCK : Material.TINTED_GLASS);
                c.set(cx + x, FLOOR + 6, cz + z, Material.BARRIER);
            }
        for (int[] o : new int[][]{{8, 8}, {-8, 8}, {8, -8}, {-8, -8}}) {
            c.set(cx + o[0], FLOOR + 1, cz + o[1], Material.POLISHED_BLACKSTONE_WALL);
            c.set(cx + o[0], FLOOR + 2, cz + o[1], Material.SOUL_LANTERN);
        }
        var td = c.hologram(WX, FLOOR + 4.2, WZ - 6, Msg.mm("<gold><b>GUNFIGHT – WARTERAUM</b>\n<gray>Team, Agent und Map wählen (Hotbar)\n<yellow>Ein Admin startet mit /start"), 1.3f);
        td.setPersistent(false);
        td.addScoreboardTag("gf_waitholo");
    }

    private void giveWaitingItems(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        Team t = wish.get(p.getUniqueId());
        inv.setItem(0, Items.tagged(Items.of(t == Team.ROT ? Material.RED_WOOL : t == Team.BLAU ? Material.BLUE_WOOL : Material.WHITE_WOOL,
                "<white><b>Team wählen</b> <gray>(" + (t == null ? "Zufall" : t.label) + ")"), "gf_wt_team"));
        GfAgents.Agent a = pick.get(p.getUniqueId());
        boolean lk = locked.contains(p.getUniqueId());
        inv.setItem(2, Items.tagged(Items.glow(Items.of(a == null ? Material.NETHER_STAR : a.icon, "<light_purple><b>Agent wählen</b> <gray>("
                + (a == null ? "keiner" : a.label + (lk ? " – festgelegt" : "")) + ")")), "gf_wt_agent"));
        inv.setItem(4, Items.tagged(Items.of(Material.MAP, "<yellow><b>Map abstimmen</b>"), "gf_wt_map"));
        inv.setItem(5, Items.tagged(Items.glow(Items.of(Material.AMETHYST_SHARD, "<light_purple><b>Waffen-Skins</b>", "Glutkern, Frostbiss, Standard")), "gf_wt_skin"));
        if (p.hasPermission("gambling.admin")) inv.setItem(6, Items.tagged(Items.glow(Items.of(Material.LIME_DYE, "<green><b>Match starten</b>", "Startet das Match (wie /start)")), "gf_wt_start"));
        inv.setItem(7, Items.tagged(Items.of(Material.TARGET, "<yellow><b>Testmodus</b>", "Alleine üben"), "gf_wt_test"));
        inv.setItem(8, Items.tagged(Items.of(Material.BARRIER, "<red><b>Warteraum verlassen</b>"), "gf_wt_leave"));
    }

    private boolean handleWaitingItem(Player p, ItemStack it) {
        String tag = Items.tag(it);
        if (tag == null || !tag.startsWith("gf_wt_")) return false;
        switch (tag) {
            case "gf_wt_team" -> openTeamMenu(p);
            case "gf_wt_agent" -> openAgentMenu(p);
            case "gf_wt_map" -> openMapMenu(p);
            case "gf_wt_skin" -> openSkinMenu(p);
            case "gf_wt_start" -> p.performCommand("gf start");
            case "gf_wt_test" -> p.performCommand("gf test");
            case "gf_wt_leave" -> p.performCommand("gf leave");
            default -> {}
        }
        return true;
    }

    public void join(Player p, Team want) {
        boolean running = state == State.RUNNING || state == State.ENDING;
        if (running && team.containsKey(p.getUniqueId())) { Msg.send(p, "<red>Du bist schon im Match."); return; }
        queue.add(p.getUniqueId());
        if (want != null) setWish(p, want);
        if (plugin.tables() != null && plugin.tables().seated(p)) plugin.tables().handleItem(p, "table_leave");
        if (!inWaiting(p)) p.teleport(waitingSpawn());
        p.setGameMode(GameMode.ADVENTURE);
        giveWaitingItems(p);
        Msg.send(p, "Du bist im <gold>Gunfight-Warteraum</gold> (" + queue.size() + " Spieler). Wähle Team, Agent und Map – ein Admin startet mit <yellow>/start</yellow>."
                + (running ? " <gray>(Gerade läuft noch ein Match.)" : ""));
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
    }

    private void setWish(Player p, Team want) {
        long same = wish.entrySet().stream().filter(e -> e.getValue() == want && !e.getKey().equals(p.getUniqueId())).count();
        long other = wish.entrySet().stream().filter(e -> e.getValue() == want.other() && !e.getKey().equals(p.getUniqueId())).count();
        if (same > other) { Msg.send(p, "<red>Team " + want.label + " ist schon größer."); return; }
        if (locked.contains(p.getUniqueId()) && takenBy(pick.get(p.getUniqueId()), want, p.getUniqueId()) != null) {
            Msg.send(p, "<red>Dein Agent ist in Team " + want.label + " schon vergeben.");
            return;
        }
        wish.put(p.getUniqueId(), want);
        Msg.send(p, "Team: " + want.tag());
    }

    /** Wer im (Wunsch-)Team hat diesen Agenten schon festgelegt? */
    private UUID takenBy(GfAgents.Agent a, Team t, UUID except) {
        if (a == null) return null;
        for (UUID id : locked) {
            if (id.equals(except) || pick.get(id) != a) continue;
            if (wish.get(id) == t) return id;
        }
        return null;
    }

    private void openTeamMenu(Player p) {
        Gui g = new Gui(3, Msg.mm("<dark_gray>Gunfight – Team wählen")) {};
        long red = wish.values().stream().filter(t -> t == Team.ROT).count(), blue = wish.values().stream().filter(t -> t == Team.BLAU).count();
        g.set(11, Items.of(Material.RED_WOOL, (int) Math.max(1, red), "<red><b>Team Rot</b>", red + " Spieler"), e -> { setWish(p, Team.ROT); giveWaitingItems(p); p.closeInventory(); });
        g.set(13, Items.of(Material.WHITE_WOOL, "<white><b>Zufall</b>", "Teams werden ausgeglichen"), e -> {
            if (locked.contains(p.getUniqueId())) { Msg.send(p, "<red>Mit festgelegtem Agenten bitte ein Team wählen."); return; }
            wish.remove(p.getUniqueId()); giveWaitingItems(p); p.closeInventory();
        });
        g.set(15, Items.of(Material.BLUE_WOOL, (int) Math.max(1, blue), "<blue><b>Team Blau</b>", blue + " Spieler"), e -> { setWish(p, Team.BLAU); giveWaitingItems(p); p.closeInventory(); });
        g.fill(Items.filler());
        g.open(p);
    }

    void openAgentMenu(Player p) {
        Gui g = new Gui(4, Msg.mm("<dark_gray>Agent wählen" + (locked.contains(p.getUniqueId()) ? " – festgelegt" : ""))) {};
        GfAgents.Agent mine = pick.get(p.getUniqueId());
        boolean lk = locked.contains(p.getUniqueId());
        Team t = wish.get(p.getUniqueId());
        int slot = 10;
        for (GfAgents.Agent a : GfAgents.Agent.values()) {
            UUID by = takenBy(a, t, p.getUniqueId());
            List<String> lore = new ArrayList<>();
            lore.add("<" + a.role.mm + ">" + a.role.label);
            lore.add(" ");
            lore.add("<aqua>" + a.buy.name() + " <dark_gray>(kaufbar, " + a.buy.price() + ")<gray>: " + a.buy.desc());
            lore.add("<aqua>" + a.sig.name() + " <dark_gray>(Signatur)<gray>: " + a.sig.desc());
            lore.add("<light_purple>" + a.ult.name() + " <dark_gray>(Ultimate " + a.ultCost + ")<gray>: " + a.ult.desc());
            lore.add(" ");
            lore.add(by != null ? "<red>Vergeben an " + Bukkit.getOfflinePlayer(by).getName() : a == mine ? (lk ? "<green>Festgelegt" : "<yellow>Ausgewählt – unten festlegen") : "<yellow>Klick = auswählen");
            ItemStack it = Items.of(a.icon, (a == mine ? "<green>" : by != null ? "<dark_gray>" : "<white>") + "<b>" + a.label + "</b>", lore.toArray(new String[0]));
            if (a == mine) Items.glow(it);
            g.set(slot++, it, e -> {
                if (lk) { Msg.send(p, "<red>Du hast deinen Agenten schon festgelegt."); return; }
                if (by != null) { Msg.send(p, "<red>" + a.label + " ist in deinem Team schon vergeben."); return; }
                pick.put(p.getUniqueId(), a);
                openAgentMenu(p);
            });
        }
        if (!lk) g.set(31, Items.glow(Items.of(Material.LIME_CONCRETE, "<green><b>FESTLEGEN</b>", mine == null ? "Erst einen Agenten wählen" : "Agent " + mine.label + " festlegen",
                "<gray>Danach nicht mehr änderbar")), e -> {
            if (mine == null) return;
            if (takenBy(mine, t, p.getUniqueId()) != null) { Msg.send(p, "<red>Schon vergeben."); return; }
            locked.add(p.getUniqueId());
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1.4f);
            for (UUID id : queue) { Player o = Bukkit.getPlayer(id); if (o != null) Msg.send(o, "<gold>[Gunfight]</gold> <white>" + p.getName() + "</white> <gray>hat</gray> <" + mine.role.mm + "><b>" + mine.label + "</b></" + mine.role.mm + "> <gray>festgelegt."); }
            giveWaitingItems(p);
            p.closeInventory();
        });
        else g.set(31, Items.of(Material.GREEN_STAINED_GLASS_PANE, "<green>Festgelegt: " + (mine == null ? "-" : mine.label)));
        g.fill(Items.filler());
        g.open(p);
    }

    private void openMapMenu(Player p) {
        Gui g = new Gui(3, Msg.mm("<dark_gray>Map abstimmen")) {};
        int slot = 11;
        Material[] icons = {Material.SAND, Material.CYAN_CONCRETE, Material.MOSSY_STONE_BRICKS};
        int i = 0;
        for (GfMap.Def d : GfMap.MAPS) {
            long v = votes.values().stream().filter(x -> x.equals(d.name())).count();
            boolean mineV = d.name().equals(votes.get(p.getUniqueId()));
            ItemStack it = Items.of(icons[i++ % icons.length], (int) Math.max(1, v), (mineV ? "<green>" : "<white>") + "<b>" + d.name() + "</b>", d.desc(), v + " Stimmen", mineV ? "<green>Deine Stimme" : "<yellow>Klick = abstimmen");
            if (mineV) Items.glow(it);
            g.set(slot, it, e -> { votes.put(p.getUniqueId(), d.name()); openMapMenu(p); });
            slot += 2;
        }
        g.fill(Items.filler());
        g.open(p);
    }

    /** Agenten zuteilen: festgelegte zuerst (einzigartig pro Team), Rest zufällig. */
    private void assignAgents() {
        Map<Team, Set<GfAgents.Agent>> used = new EnumMap<>(Team.class);
        for (Team t : Team.values()) used.put(t, EnumSet.noneOf(GfAgents.Agent.class));
        List<UUID> order = new ArrayList<>(team.keySet());
        order.sort(Comparator.comparing(id -> locked.contains(id) ? 0 : 1));
        for (UUID id : order) {
            Team t = team.get(id);
            GfAgents.Agent a = pick.get(id);
            if (a == null || used.get(t).contains(a)) a = GfAgents.randomFree(used.get(t), rnd);
            used.get(t).add(a);
            PS s = ps.computeIfAbsent(id, k -> new PS());
            s.agent = a;
            s.ab1 = 0;
            s.ab2 = a.sig.max();
            s.ult = 0;
            Player p = Bukkit.getPlayer(id);
            if (p != null) Msg.send(p, "Dein Agent: <" + a.role.mm + "><b>" + a.label + "</b></" + a.role.mm + "> <gray>(" + a.role.label + ") – Fähigkeiten in Slot 4, 5 und 7.");
        }
        pick.clear();
        locked.clear();
    }

    private void tick() {
        queue.removeIf(id -> Bukkit.getPlayer(id) == null);
        switch (state) {
            case WAITING -> {
                if (plugin.getConfig().getBoolean("gunfight.auto-start", false) && queue.size() >= 2) {
                    state = State.COUNTDOWN;
                    timer = plugin.getConfig().getInt("gunfight.countdown-seconds", 15);
                }
                for (UUID id : queue) {
                    Player p = Bukkit.getPlayer(id);
                    if (p == null || !inWaiting(p)) continue;
                    GfAgents.Agent a = pick.get(id);
                    p.sendActionBar(Msg.mm("<gold>Warteraum</gold> <gray>– " + queue.size() + " Spieler" + (dmQueued ? " (Deathmatch)" : "") + " | Agent: <white>"
                            + (a == null ? "keiner" : a.label + (locked.contains(id) ? " <green>✔" : " <yellow>(noch festlegen)")) + " <gray>| Start: <yellow>/start"));
                }
            }
            case COUNTDOWN -> {
                if (queue.size() < 2) { state = State.WAITING; return; }
                for (UUID id : queue) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) p.sendActionBar(Msg.mm("<gold>Gunfight" + (dmQueued ? " Deathmatch" : "") + "</gold> startet in <white>" + timer + "s</white> – " + queue.size() + " Spieler"));
                }
                if (--timer <= 0) { if (dmQueued) startDm(); else start(); }
            }
            case RUNNING -> secondTick();
            default -> {}
        }
    }

    // ------------------------------------------------------------------ Match / Runden

    private void start() {
        List<Player> players = new ArrayList<>();
        for (UUID id : queue) { Player p = Bukkit.getPlayer(id); if (p != null) players.add(p); }
        queue.clear();
        if (players.size() < 2) { state = State.WAITING; return; }
        reset();
        chooseMap(null);
        Collections.shuffle(players, rnd);
        int red = 0, blue = 0;
        for (Player p : players) {
            Team wt = wish.get(p.getUniqueId());
            if (wt == Team.ROT) red++; else if (wt == Team.BLAU) blue++;
            if (wt != null) team.put(p.getUniqueId(), wt);
        }
        for (Player p : players) {
            if (team.containsKey(p.getUniqueId())) continue;
            Team t = red <= blue ? Team.ROT : Team.BLAU;
            team.put(p.getUniqueId(), t);
            if (t == Team.ROT) red++; else blue++;
        }
        if (red == 0 || blue == 0) {
            Player mv = players.get(players.size() - 1);
            team.put(mv.getUniqueId(), red == 0 ? Team.ROT : Team.BLAU);
        }
        wish.clear();
        assignAgents();
        state = State.RUNNING;
        for (Player p : players) {
            if (plugin.tables() != null && plugin.tables().seated(p)) plugin.tables().handleItem(p, "table_leave");
            p.showBossBar(bar);
            ps(p);
        }
        broadcast("<gold><b>GUNFIGHT</b></gold> auf <yellow>" + GfMap.name() + "</yellow>: " + players.size() + " Spieler. Erstes Team mit <yellow>" + toWin()
                + " Rundensiegen</yellow> gewinnt, Seitenwechsel nach Runde " + halftime() + ".");
        broadcast("<gray>Angreifer legen die <red>Bombe</red> auf <gold>A</gold> oder <gold>B</gold> (schleichen + stillhalten), Verteidiger entschärfen (schleichen an der Bombe).");
        round = 0;
        nextRound();
    }

    private void reset() {
        team.clear();
        ps.clear();
        wins.put(Team.ROT, 0);
        wins.put(Team.BLAU, 0);
        lossStreak.put(Team.ROT, 0);
        lossStreak.put(Team.BLAU, 0);
        attackers = Team.ROT;
        clearSpike();
        removeDummies();
    }

    private void nextRound() {
        round++;
        clearSpike();
        clearDrops();
        agents.clearRound();
        lastFallen.clear();
        lastFallenAt.clear();
        phase = testMode ? Phase.ROUND : Phase.BUY;
        timer = testMode ? 0 : buySeconds();
        List<int[]> aSpawns = GfMap.cells('a'), dSpawns = GfMap.cells('d');
        List<UUID> atk = new ArrayList<>();
        for (var e : team.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !p.getWorld().equals(w) && round > 1) continue;
            PS s = ps(p);
            s.alive = true;
            s.spray = 0;
            s.reloading = null;
            s.plant = 0;
            s.roundKills = 0;
            s.dmgBy.clear();
            if (s.agent != null) s.ab2 = Math.max(s.ab2, s.agent.sig.max());
            boolean att = e.getValue() == attackers;
            if (att) atk.add(p.getUniqueId());
            int[] cell = (att ? aSpawns : dSpawns).get(rnd.nextInt((att ? aSpawns : dSpawns).size()));
            Location l = GfMap.center(w, cell[0], cell[1]);
            l.setYaw(att ? 180f : 0f);
            p.teleport(l);
            s.lastPos = l.clone();
            for (GfWeapon wp : new GfWeapon[]{s.primary, s.secondary}) if (wp != null) s.ammo.put(wp, new int[]{wp.mag, wp.reserve});
            prepare(p, s, e.getValue());
            p.showBossBar(bar);
            p.showTitle(Title.title(Msg.mm("<gold><b>RUNDE " + round + "</b>"),
                    Msg.mm((att ? "<red>ANGRIFF" : "<aqua>VERTEIDIGUNG") + " <gray>| " + score() + (testMode ? "" : " <gray>| Kaufphase " + buySeconds() + "s")),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(3), Duration.ofMillis(400))));
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.3f);
        }
        // Bombe an zufälligen Angreifer
        if (!atk.isEmpty()) {
            Player c = Bukkit.getPlayer(atk.get(rnd.nextInt(atk.size())));
            if (c != null) giveSpike(c);
        }
    }

    private String score() {
        return "<red><b>" + wins.get(Team.ROT) + "</b></red> <gray>:</gray> <blue><b>" + wins.get(Team.BLAU) + "</b></blue>";
    }

    /** Inventar für die Runde aufbauen. */
    void prepare(Player p, PS s, Team t) {
        p.setGameMode(GameMode.ADVENTURE);
        AttributeInstance abs = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (abs != null) abs.setBaseValue(20);
        p.setHealth(20);
        p.setFoodLevel(20);
        p.setSaturation(0);
        p.setFireTicks(0);
        p.setFallDistance(0);
        for (var e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setAbsorptionAmount(s.shield / 5.0);
        p.setInvulnerable(false);
        s.lastSlot = -1;
        s.recoil = 0;
        s.zoomed = false;
        p.setPose(Pose.STANDING, true); // Schleichen macht nur langsamer, nicht kleiner
        refreshInventory(p, s, t);
    }

    void refreshInventory(Player p, PS s, Team t) {
        boolean hadSpike = hasSpike(p);
        PlayerInventory inv = p.getInventory();
        inv.clear();
        String sk = skin(p);
        if (s.primary != null) inv.setItem(0, s.primary.item(sk));
        if (s.secondary != null) inv.setItem(1, s.secondary.item(sk));
        ItemStack knife = Items.tagged(Items.of(Material.IRON_SWORD, "<white><b>Karambit</b>", "50 Schaden, von hinten 100", "Schnellste Laufgeschwindigkeit", "<yellow>F = Spin (Taste in den Steuerungen umlegbar, z. B. auf Y)"), T_KNIFE);
        knife.editMeta(m -> m.setUnbreakable(true));
        GfWeapon.model(knife, "gc_gun_karambit" + sk + variant);
        inv.setItem(2, knife);
        if (hadSpike) inv.setItem(5, spikeItem());
        refreshAbilities(p, s);
        if (phase == Phase.BUY || testMode || dm) inv.setItem(8, Items.tagged(Items.glow(Items.of(Material.EMERALD, "<green><b>Kaufmenü</b>", "Rechtsklick – nur in der Kaufphase")), T_SHOP));
        inv.setChestplate(leather(Material.LEATHER_CHESTPLATE, t.color));
        inv.setHelmet(leather(Material.LEATHER_HELMET, t.color));
        inv.setHeldItemSlot(s.primary != null ? 0 : 1);
    }

    private static ItemStack leather(Material m, Color c) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> { if (meta instanceof LeatherArmorMeta lm) lm.setColor(c); meta.setUnbreakable(true); });
        return it;
    }

    /** Fähigkeiten des Agenten in Slot 4, 5 und 7. */
    void refreshAbilities(Player p, PS s) {
        PlayerInventory inv = p.getInventory();
        if (s.agent == null || dm) { inv.setItem(3, null); inv.setItem(4, null); inv.setItem(6, null); return; }
        inv.setItem(3, s.ab1 > 0 ? GfAgents.item(s.agent, 1, s.ab1, true) : null);
        inv.setItem(4, s.ab2 > 0 ? GfAgents.item(s.agent, 2, s.ab2, true) : null);
        inv.setItem(6, GfAgents.item(s.agent, 3, 1, testMode || s.ult >= s.agent.ultCost));
    }

    void addUlt(UUID id, int n) {
        PS s = ps.get(id);
        if (s == null || s.agent == null || dm) return;
        boolean was = s.ult >= s.agent.ultCost;
        s.ult = Math.min(s.agent.ultCost, s.ult + n);
        Player p = Bukkit.getPlayer(id);
        if (p != null && !was && s.ult >= s.agent.ultCost) {
            p.sendActionBar(Msg.mm("<light_purple><b>ULTIMATE BEREIT!</b> <gray>(" + s.agent.ult.name() + ")"));
            sfxTo(p, "gambling:gun.headshot", Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.7f);
        }
        if (p != null && alive(p)) refreshAbilities(p, s);
    }

    /** Wiederbeleben (Lumen). */
    void revive(Player d, Location at) {
        PS s = ps(d);
        s.alive = true;
        d.setGameMode(GameMode.ADVENTURE);
        d.teleport(at);
        prepare(d, s, team.get(d.getUniqueId()));
        broadcast("<green>" + d.getName() + " wurde wiederbelebt!");
    }

    private static ItemStack grenade(String tag, String name, String lore, String model) {
        ItemStack it = Items.tagged(Items.of(Material.SNOWBALL, name, lore), tag);
        it.setData(DataComponentTypes.ITEM_MODEL, Key.key(model));
        return it;
    }

    private static ItemStack smokeItem(int n) {
        ItemStack it = Items.tagged(Items.of(Material.SNOWBALL, n, "<gray><b>Rauchgranate</b>", "Werfen – 15 s Rauchwand"), T_SMOKE);
        it.setData(DataComponentTypes.ITEM_MODEL, Key.key("minecraft:gunpowder"));
        return it;
    }

    private static ItemStack flashItem(int n) {
        ItemStack it = Items.tagged(Items.of(Material.SNOWBALL, n, "<yellow><b>Blendgranate</b>", "Werfen – blendet alle, die hinschauen"), T_FLASH);
        it.setData(DataComponentTypes.ITEM_MODEL, Key.key("minecraft:glowstone_dust"));
        return it;
    }

    private static ItemStack spikeItem() {
        ItemStack it = Items.tagged(Items.of(Material.TNT, "<red><b>Bombe</b>", "Auf Platz A oder B:", "in die Hand nehmen, schleichen und 4 s stillhalten"), T_SPIKE);
        GfWeapon.model(it, "gc_gun_bomb");
        return it;
    }

    // ------------------------------------------------------------------ Sounds (eigene aus dem Resourcepack, sonst Vanilla)

    /** Einschussloch (schwarz) bzw. Wallbang-Loch (gelb), 12 s sichtbar. */
    private void bulletHole(Location hp, org.bukkit.block.BlockFace face, boolean wall) {
        if (face == null) return;
        Vector n = face.getDirection();
        Location l = hp.clone().add(n.clone().multiply(0.02));
        l.setDirection(n);
        TextDisplay d = w.spawn(l, TextDisplay.class, t -> {
            t.setPersistent(false);
            t.text(net.kyori.adventure.text.Component.text("\u25CF").color(net.kyori.adventure.text.format.TextColor.color(wall ? 0xFFD23C : 0x161616)));
            t.setBillboard(Display.Billboard.FIXED);
            t.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            t.setShadowed(false);
            t.setBrightness(new Display.Brightness(wall ? 15 : 4, wall ? 15 : 4));
            float sc = wall ? 0.9f : 0.55f;
            t.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0, -0.11f * sc, 0), new org.joml.Quaternionf(),
                    new org.joml.Vector3f(sc, sc, sc), new org.joml.Quaternionf()));
            t.addScoreboardTag("gf_decal");
        });
        decals.add(d);
        while (decals.size() > 160) { Entity old = decals.poll(); if (old != null) old.remove(); }
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> { d.remove(); decals.remove(d); }, wall ? 300L : 200L);
    }

    private boolean hasPack(Player p) {
        return plugin.resourcePack() != null && plugin.resourcePack().has(p);
    }

    void sfx(Location at, String key, Sound fallback, float vol, float pitch) {
        double range = 16 * Math.max(1, vol);
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(at) > range * range) continue;
            if (hasPack(p)) p.playSound(at, key, SoundCategory.PLAYERS, vol, pitch);
            else if (fallback != null) p.playSound(at, fallback, SoundCategory.PLAYERS, Math.min(vol, 1.5f), pitch);
        }
    }

    void sfxTo(Player p, String key, Sound fallback, float vol, float pitch) {
        if (hasPack(p)) p.playSound(p.getLocation(), key, SoundCategory.PLAYERS, vol, pitch);
        else if (fallback != null) p.playSound(p.getLocation(), fallback, SoundCategory.PLAYERS, vol, pitch);
    }

    // ------------------------------------------------------------------ Kamera-Rückstoß, Laufgeschwindigkeit

    // Relatives Dreh-Paket (wie /rotate ~ ~): der Client addiert den Rückstoß auf seine aktuelle Mausposition,
    // nichts wird zurückgesetzt -> kein Ruckeln. Fallback: setRotation.
    private static java.lang.reflect.Constructor<?> rotPacket;
    private static java.lang.reflect.Method getHandle, send;
    private static java.lang.reflect.Field connection;
    private static boolean rotFailed;

    private static boolean sendRelativeRotation(Player p, float dyaw, float dpitch) {
        if (rotFailed) return false;
        try {
            if (rotPacket == null) {
                Class<?> pk = Class.forName("net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket");
                rotPacket = pk.getConstructor(float.class, boolean.class, float.class, boolean.class);
                getHandle = p.getClass().getMethod("getHandle");
                Object h = getHandle.invoke(p);
                connection = h.getClass().getField("connection");
                Object conn = connection.get(h);
                send = conn.getClass().getMethod("send", Class.forName("net.minecraft.network.protocol.Packet"));
            }
            Object conn = connection.get(getHandle.invoke(p));
            send.invoke(conn, rotPacket.newInstance(dyaw, true, dpitch, true));
            return true;
        } catch (Throwable t) {
            rotFailed = true;
            return false;
        }
    }

    /** Blickrichtung weich verschieben (relativ). */
    private void rotate(Player p, double dyaw, double dpitch) {
        if (sendRelativeRotation(p, (float) dyaw, (float) dpitch)) return;
        Location l = p.getLocation();
        p.setRotation((float) (l.getYaw() + dyaw), (float) Math.max(-90, Math.min(90, l.getPitch() + dpitch)));
    }

    private NamespacedKey speedKey() { return new NamespacedKey(plugin, "gf_speed"); }

    /** Laufgeschwindigkeit je nach Waffe in der Hand (Messer am schnellsten, Scharfschützengewehr am langsamsten). */
    private void speed(Player p, double mod) {
        AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (a == null) return;
        AttributeModifier cur = a.getModifier(speedKey());
        if (cur != null && Math.abs(cur.getAmount() - mod) < 1e-6) return;
        if (cur != null) a.removeModifier(speedKey());
        if (mod != 0) a.addModifier(new AttributeModifier(speedKey(), mod, AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.ANY));
    }

    private boolean hasSpike(Player p) {
        for (ItemStack it : p.getInventory().getContents()) if (T_SPIKE.equals(Items.tag(it))) return true;
        return false;
    }

    private void giveSpike(Player p) {
        spikeCarrier = p.getUniqueId();
        p.getInventory().setItem(5, spikeItem());
        Msg.send(p, "<red><b>Du trägst die Bombe!</b></red> <gray>(Slot 6) Auf A oder B: in die Hand, schleichen, 4 s stillhalten.");
    }

    private void secondTick() {
        for (Player v : w.getPlayers()) nametags(v);
        if (testMode) { testTick(); return; }
        if (dm) { dmTick(); return; }
        // Team weg -> Match vorbei
        boolean r = online(Team.ROT), b = online(Team.BLAU);
        if (phase != Phase.POST && (!r || !b)) {
            if (!r && !b) { endMatch(null); return; }
            broadcast("<gray>Das andere Team hat das Spiel verlassen.");
            endMatch(r ? Team.ROT : Team.BLAU);
            return;
        }
        switch (phase) {
            case BUY -> {
                if (--timer <= 0) {
                    phase = Phase.ROUND;
                    timer = roundSeconds();
                    for (UUID id : team.keySet()) {
                        Player p = Bukkit.getPlayer(id);
                        if (p == null) continue;
                        p.getInventory().setItem(8, null);
                        if (p.getOpenInventory().getTopInventory().getHolder() instanceof Gui) p.closeInventory();
                        p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4f, 1.6f);
                        p.sendActionBar(Msg.mm("<red><b>LOS!</b>"));
                    }
                } else if (timer <= 3) for (UUID id : team.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f); }
            }
            case ROUND -> {
                if (--timer <= 0) roundWon(attackers.other(), "Zeit abgelaufen");
            }
            case PLANTED -> {
                if (--timer <= 0) detonate();
            }
            case POST -> {
                if (--timer <= 0) afterRound();
            }
        }
        updateBar();
    }

    private boolean online(Team t) {
        for (var e : team.entrySet()) {
            if (e.getValue() != t) continue;
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && p.getWorld().equals(w)) return true;
        }
        return false;
    }

    private int aliveCount(Team t) {
        int n = 0;
        for (var e : team.entrySet()) {
            if (e.getValue() != t) continue;
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && alive(p)) n++;
        }
        return n;
    }

    private void checkElimination() {
        if (state != State.RUNNING || testMode || dm || phase == Phase.POST || phase == Phase.BUY) return;
        int att = aliveCount(attackers), def = aliveCount(attackers.other());
        if (def == 0) roundWon(attackers, "Alle Verteidiger ausgeschaltet");
        else if (att == 0 && phase == Phase.ROUND) roundWon(attackers.other(), "Alle Angreifer ausgeschaltet");
    }

    private void roundWon(Team winner, String why) {
        if (phase == Phase.POST) return;
        phase = Phase.POST;
        timer = 6;
        Team loser = winner.other();
        wins.merge(winner, 1, Integer::sum);
        int streak = lossStreak.get(loser);
        lossStreak.put(loser, streak + 1);
        lossStreak.put(winner, 0);
        for (var e : team.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            PS s = ps.get(e.getKey());
            if (s == null) continue;
            boolean won = e.getValue() == winner;
            s.credits = Math.min(MAX_CREDITS, s.credits + (won ? 3000 : 1900 + 500 * Math.min(2, streak)));
            if (p == null) continue;
            p.showTitle(Title.title(Msg.mm(won ? "<green><b>RUNDE GEWONNEN" : "<red><b>RUNDE VERLOREN"), Msg.mm("<gray>" + why + " <dark_gray>| " + score())));
            p.playSound(p.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
        }
        broadcast(winner.tag() + " <white>gewinnt Runde " + round + "</white> <gray>(" + why + ") – " + score());
        if (spikeHolo != null) spikeHolo.text(Msg.mm("<gray>Runde vorbei"));
        // MVP der Runde: Entschärfer/Leger der Bombe, sonst meiste Kills im Siegerteam
        UUID mvp = null;
        if (why.contains("entschärft") && lastDefuser != null) mvp = lastDefuser;
        else if (why.contains("explodiert") && planter != null) mvp = planter;
        else {
            int best = 0;
            for (var e : team.entrySet()) {
                PS s = ps.get(e.getKey());
                if (e.getValue() == winner && s != null && s.roundKills > best) { best = s.roundKills; mvp = e.getKey(); }
            }
        }
        if (mvp != null && ps.containsKey(mvp)) {
            PS ms = ps.get(mvp);
            ms.mvps++;
            broadcast("<gold>★ MVP der Runde:</gold> <white>" + Bukkit.getOfflinePlayer(mvp).getName() + "</white> <gray>(" + ms.roundKills + " Kills)");
        }
    }

    private void afterRound() {
        // Tote verlieren ihre Ausrüstung
        for (var e : ps.entrySet()) {
            PS s = e.getValue();
            if (!s.alive) {
                s.primary = null;
                s.secondary = GfWeapon.PISTOLE;
                s.shield = 0;
                s.smokes = 0;
                s.flashes = 0;
                s.hes = 0;
                s.mollies = 0;
                s.kit = false;
            } else {
                Player p = Bukkit.getPlayer(e.getKey());
                if (p != null) s.shield = Math.min(s.shield, (int) Math.round(p.getAbsorptionAmount() * 5));
            }
        }
        if (wins.get(Team.ROT) >= toWin() || wins.get(Team.BLAU) >= toWin()) {
            endMatch(wins.get(Team.ROT) > wins.get(Team.BLAU) ? Team.ROT : Team.BLAU);
            return;
        }
        if (round == halftime()) {
            attackers = attackers.other();
            for (PS s : ps.values()) {
                s.credits = 800;
                s.primary = null;
                s.secondary = GfWeapon.PISTOLE;
                s.shield = 0;
                s.smokes = 0;
                s.flashes = 0;
                s.hes = 0;
                s.mollies = 0;
                s.kit = false;
            }
            lossStreak.put(Team.ROT, 0);
            lossStreak.put(Team.BLAU, 0);
            broadcast("<yellow><b>HALBZEIT – SEITENWECHSEL!</b></yellow> " + attackers.tag() + " <gray>greift jetzt an. Credits wieder auf 800.");
        }
        if (wins.get(Team.ROT) == toWin() - 1 && wins.get(Team.BLAU) == toWin() - 1) broadcast("<light_purple><b>ENTSCHEIDUNGSRUNDE!</b>");
        nextRound();
    }

    private void endMatch(Team winner) {
        if (state != State.RUNNING) return;
        state = State.ENDING;
        clearSpike();
        long win = plugin.getConfig().getLong("gunfight.win-reward", 400), part = plugin.getConfig().getLong("gunfight.participation", 50);
        if (!testMode) {
            for (var e : team.entrySet()) {
                boolean won = e.getValue() == winner;
                plugin.economy().deposit(e.getKey(), won ? win : part);
                Player p = Bukkit.getPlayer(e.getKey());
                if (p != null) {
                    p.showTitle(Title.title(Msg.mm(winner == null ? "<yellow><b>Unentschieden" : won ? "<gold><b>SIEG!" : "<red><b>Niederlage"), Msg.mm("<gold>+" + Msg.money(won ? win : part))));
                    p.playSound(p.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_WITHER_DEATH, 0.8f, 1f);
                }
            }
            Bukkit.broadcast(Msg.mm(Msg.PREFIX + "<gold>Gunfight:</gold> " + (winner == null ? "<yellow>Unentschieden" : "<b>Team " + winner.tag() + "</b> gewinnt!") + " <gray>(" + score() + "<gray>)"));
            // Bester Spieler
            UUID mvp = null;
            int best = -1;
            for (var e : ps.entrySet()) if (e.getValue().kills > best) { best = e.getValue().kills; mvp = e.getKey(); }
            if (mvp != null) broadcast("<gold>MVP:</gold> <white>" + Bukkit.getOfflinePlayer(mvp).getName() + "</white> <gray>mit " + best + " Kills");
        } else for (UUID id : team.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) Msg.send(p, "Testmodus beendet."); }
        boolean test = testMode;
        testMode = false;
        Set<UUID> back = new HashSet<>(team.keySet());
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            team.clear();
            ps.clear();
            state = State.WAITING;
            for (Player p : new ArrayList<>(w.getPlayers())) {
                p.hideBossBar(bar);
                p.setGameMode(GameMode.ADVENTURE);
                p.setAbsorptionAmount(0);
                speed(p, 0);
                clearNametags(p);
                for (var e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
                if (back.contains(p.getUniqueId()) && !test) join(p, null);
                else plugin.travel().toLobby(p);
            }
            agents.clearRound();
            removeDummies();
            team.clear();
            ps.clear();
            GfMap.build(w);
            builtMap = GfMap.name();
            state = State.WAITING;
        }, test ? 20L : 20L * 8);
    }

    private void updateBar() {
        String side = "";
        String t = switch (phase) {
            case BUY -> "<green>Kaufphase " + timer + "s";
            case ROUND -> testMode ? "<yellow>Testmodus <gray>| /gf stop" : "<white>" + clock(timer);
            case PLANTED -> "<red><b>BOMBE " + plantedSite + "</b> " + clock(timer);
            case POST -> "<gray>Nächste Runde in " + timer + "s";
        };
        bar.name(Msg.mm("<gold>Runde " + round + "</gold> <gray>| " + score() + " <gray>| " + t + side));
        bar.color(phase == Phase.PLANTED ? BossBar.Color.RED : phase == Phase.BUY ? BossBar.Color.GREEN : BossBar.Color.YELLOW);
        float prog = switch (phase) {
            case BUY -> timer / (float) Math.max(1, buySeconds());
            case ROUND -> testMode ? 1f : timer / (float) roundSeconds();
            case PLANTED -> timer / (float) spikeSeconds();
            case POST -> 1f;
        };
        bar.progress(Math.max(0f, Math.min(1f, prog)));
    }

    static String clock(int s) { return s / 60 + ":" + String.format("%02d", Math.max(0, s % 60)); }

    /** Sidebar (über HudManager). */
    public List<String> sidebar(Player p) {
        if (w == null || !p.getWorld().equals(w) || state != State.RUNNING && state != State.ENDING) return null;
        if (dm) return dmSidebar(p);
        List<String> l = new ArrayList<>();
        l.add("<gold>Gunfight <dark_gray>• <yellow>" + GfMap.name());
        l.add(" ");
        l.add("<gray>Runde <white>" + round + " <dark_gray>| " + score());
        Team t = team.get(p.getUniqueId());
        if (t != null) l.add(t == attackers ? "<red>Angriff" : "<aqua>Verteidigung");
        l.add("  ");
        l.add("<red>Rot <white>" + aliveCount(Team.ROT) + " <gray>leben");
        l.add("<blue>Blau <white>" + aliveCount(Team.BLAU) + " <gray>leben");
        l.add("   ");
        PS s = ps.get(p.getUniqueId());
        if (s != null) {
            l.add("<gray>Credits: <gold>" + s.credits + (s.kit ? " <aqua>✂" : ""));
            l.add("<gray>K/A/T: <white>" + s.kills + "/" + s.assists + "/" + s.deaths + (s.mvps > 0 ? " <gold>★" + s.mvps : ""));
        }
        if (s != null && s.agent != null) l.add("<gray>Agent: <" + s.agent.role.mm + ">" + s.agent.label + " <gray>Ult <light_purple>" + s.ult + "/" + s.agent.ultCost);
        l.add("<gray>Ort: <yellow>" + GfMap.zone(p.getX(), p.getZ()));
        return l;
    }

    // ------------------------------------------------------------------ Bombe

    private void clearSpike() {
        if (spikeDisplay != null) spikeDisplay.remove();
        spikeDisplay = null;
        if (spikeHolo != null) spikeHolo.remove();
        if (spikeDrop != null) spikeDrop.remove();
        spikeLoc = null;
        spikeHolo = null;
        spikeDrop = null;
        spikeCarrier = null;
        planter = null;
        defuseProgress = 0;
        defuseSaved = 0;
    }

    private void plant(Player p) {
        char site = GfMap.cellOf(p.getX(), p.getZ());
        spikeLoc = p.getLocation().getBlock().getLocation();
        spikeDisplay = w.spawn(spikeLoc.clone().add(0.5, 0.45, 0.5), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(spikeItem());
            d.addScoreboardTag("gf_bomb");
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(0.9f, 0.9f, 0.9f), new org.joml.Quaternionf()));
        });
        sfx(spikeLoc, "gambling:gun.plant", Sound.BLOCK_BEACON_POWER_SELECT, 2f, 1f);
        spikeHolo = w.spawn(spikeLoc.clone().add(0.5, 1.6, 0.5), TextDisplay.class, td -> {
            td.setPersistent(false);
            td.setBillboard(Display.Billboard.CENTER);
            td.setSeeThrough(true);
            td.text(Msg.mm("<red><b>BOMBE"));
            td.addScoreboardTag("gf_spikeholo");
        });
        for (int i = 0; i < p.getInventory().getSize(); i++) if (T_SPIKE.equals(Items.tag(p.getInventory().getItem(i)))) p.getInventory().setItem(i, null);
        spikeCarrier = null;
        planter = p.getUniqueId();
        plantedSite = site;
        phase = Phase.PLANTED;
        timer = spikeSeconds();
        ps(p).credits = Math.min(MAX_CREDITS, ps(p).credits + 300);
        addUlt(p.getUniqueId(), 1);
        broadcast("<red><b>BOMBE GELEGT</b></red> auf <gold>" + site + "</gold> von <white>" + p.getName() + "</white>!");
        for (Player o : w.getPlayers()) {
            boolean att = isAttacker(o);
            o.showTitle(Title.title(Msg.mm("<red><b>BOMBE GELEGT – " + site), Msg.mm(att ? "<gray>Verteidige die Bombe!" : "<aqua>Entschärfen: schleichen an der Bombe (7 s)"),
                    Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(300))));
            o.playSound(o.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1f, 0.6f);
        }
    }

    private void detonate() {
        Location c = spikeLoc.clone().add(0.5, 0.5, 0.5);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, c, 6, 3, 1, 3, 0);
        w.spawnParticle(Particle.FLAME, c, 200, 6, 2, 6, 0.05);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 4f, 0.5f);
        w.playSound(c, Sound.ENTITY_WITHER_SPAWN, 1f, 1.5f);
        for (Player p : w.getPlayers()) {
            if (!alive(p) || p.getLocation().distanceSquared(c) > 15 * 15) continue;
            ps(p).lastHit = null;
            ps(p).lastWeapon = "Bombe";
            p.setNoDamageTicks(0);
            p.damage(1000);
        }
        if (testMode) {
            broadcast("<red>Bombe explodiert!</red> <gray>Neue Bombe kommt gleich.");
            clearSpike();
            phase = Phase.ROUND;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                for (UUID id : team.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null && alive(p)) { giveSpike(p); break; } }
            }, 60L);
            return;
        }
        roundWon(attackers, "Bombe explodiert");
    }

    private void defused(Player p) {
        lastDefuser = p.getUniqueId();
        addUlt(p.getUniqueId(), 1);
        Location c = spikeLoc.clone().add(0.5, 0.5, 0.5);
        sfx(c, "gambling:gun.defuse", Sound.BLOCK_BEACON_DEACTIVATE, 2f, 1f);
        w.spawnParticle(Particle.HAPPY_VILLAGER, c, 40, 1, 1, 1, 0);
        if (spikeDisplay != null) spikeDisplay.remove();
        broadcast("<aqua><b>BOMBE ENTSCHÄRFT</b></aqua> von <white>" + p.getName() + "</white>!");
        if (testMode) { clearSpike(); phase = Phase.ROUND; return; }
        roundWon(attackers.other(), "Bombe entschärft");
    }

    // ------------------------------------------------------------------ Jeder Tick: Schießen, Legen, Entschärfen

    private void fastTick() {
        if (state != State.RUNNING) return;
        ticks++;
        agents.tick();
        // Sichtbare Flugbahnen von Granaten und Fähigkeiten
        trails.removeIf(sb -> !sb.isValid());
        for (Snowball sb : trails) {
            String tg = Items.tag(sb.getItem());
            Location l = sb.getLocation();
            if (T_SMOKE.equals(tg)) w.spawnParticle(Particle.DUST, l, 3, 0.05, 0.05, 0.05, 0, new Particle.DustOptions(Color.fromRGB(200, 200, 210), 1.3f));
            else if (T_FLASH.equals(tg)) w.spawnParticle(Particle.END_ROD, l, 2, 0.02, 0.02, 0.02, 0.01);
            else if (T_MOLLY.equals(tg)) w.spawnParticle(Particle.FLAME, l, 3, 0.05, 0.05, 0.05, 0.01);
            else if (T_RECON.equals(tg)) w.spawnParticle(Particle.DUST, l, 3, 0.05, 0.05, 0.05, 0, new Particle.DustOptions(Color.fromRGB(40, 220, 200), 1.2f));
            else if (T_SHOCK.equals(tg)) w.spawnParticle(Particle.ELECTRIC_SPARK, l, 3, 0.05, 0.05, 0.05, 0.02);
            else if (T_HE.equals(tg)) w.spawnParticle(Particle.SMOKE, l, 2, 0.03, 0.03, 0.03, 0.01);
        }
        for (Player p : w.getPlayers()) {
            if (!alive(p)) continue;
            PS s = ps(p);
            ItemStack hand = p.getInventory().getItemInMainHand();
            GfWeapon wpn = GfWeapon.of(hand);
            boolean firing = wpn != null && p.hasActiveItem() && GfWeapon.of(p.getActiveItem()) == wpn;
            int slot = p.getInventory().getHeldItemSlot();
            if (slot != s.lastSlot) {
                s.lastSlot = slot;
                s.reloading = null;
                if (s.zoomed) setZoom(p, s, null, false);
                if (wpn != null) {
                    s.equipUntil = ticks + wpn.equip;
                    p.setCooldown(wpn.base, wpn.equip);
                    sfxTo(p, "gambling:gun.equip", Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 1f);
                }
                boolean knife = T_KNIFE.equals(Items.tag(hand));
                speed(p, wpn != null ? wpn.speed : knife ? 0.08 : 0);
            }
            if (s.reloading != null && s.reloading != wpn) s.reloading = null;
            // Rückstoß erholt sich nach dem Loslassen
            if (!firing && s.recoil > 0.01 && ticks - s.lastShotTick > 3) {
                double back = Math.min(s.recoil, 0.35 + s.recoil * 0.2);
                rotate(p, 0, back);
                s.recoil -= back;
            }
            if (wpn != null) gun(p, s, wpn, firing);
            if (!firing) {
                s.wasFiring = false;
                if (s.spray > 0 && ticks % 2 == 0) s.spray--;
            }
            plantDefuse(p, s, hand);
            footsteps(p, s);
            if (ticks % 5 == 0) hud(p, s, wpn);
            if (s.zoomed && wpn != null) p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 3, wpn.zoom(), false, false, false));
        }
        // Bombe piepen
        if (phase == Phase.PLANTED && spikeLoc != null) {
            int every = timer > 20 ? 20 : timer > 10 ? 10 : timer > 5 ? 5 : 3;
            if (ticks % every == 0) {
                Location c = spikeLoc.clone().add(0.5, 0.5, 0.5);
                sfx(c, "gambling:gun.beep", Sound.BLOCK_NOTE_BLOCK_PLING, 1.8f, timer <= 5 ? 1.15f : 1f);
                w.spawnParticle(Particle.DUST, c.clone().add(0, 0.6, 0), 6, 0.2, 0.2, 0.2, 0, new Particle.DustOptions(Color.RED, 1.2f));
            }
            if (spikeHolo != null && ticks % 5 == 0)
                spikeHolo.text(Msg.mm("<red><b>BOMBE " + plantedSite + "</b>\n<white>" + clock(timer)));
        }
        // Liegende Bombe leuchtet
        if (spikeDrop != null && spikeDrop.isValid() && ticks % 10 == 0)
            w.spawnParticle(Particle.DUST, spikeDrop.getLocation().add(0, 0.5, 0), 4, 0.2, 0.3, 0.2, 0, new Particle.DustOptions(Color.RED, 1f));
    }

    /** Schritte: gut hörbar beim Laufen, lautlos beim Schleichen. */
    private void footsteps(Player p, PS s) {
        Location l = p.getLocation();
        if (!p.isOnGround() || p.isSneaking()) { s.lastStep = l; return; }
        if (s.lastStep == null || !s.lastStep.getWorld().equals(l.getWorld())) { s.lastStep = l; return; }
        double dx = l.getX() - s.lastStep.getX(), dz = l.getZ() - s.lastStep.getZ();
        if (dx * dx + dz * dz < 1.7 * 1.7) return;
        s.lastStep = l;
        Sound step = l.getBlock().getRelative(0, -1, 0).getBlockSoundGroup().getStepSound();
        for (Player o : w.getPlayers()) {
            if (o == p || o.getLocation().distanceSquared(l) > 22 * 22) continue;
            o.playSound(l, step, SoundCategory.PLAYERS, 1.4f, 0.85f + rnd.nextFloat() * 0.2f);
        }
    }

    /** Namensschilder: Gegner sehen deinen Namen nicht (Deathmatch: niemand). */
    private void nametags(Player viewer) {
        org.bukkit.scoreboard.Scoreboard sb = viewer.getScoreboard();
        for (Team t : Team.values()) {
            org.bukkit.scoreboard.Team st = sb.getTeam("gf_" + t.name());
            if (st == null) {
                st = sb.registerNewTeam("gf_" + t.name());
                st.color(net.kyori.adventure.text.format.NamedTextColor.NAMES.valueOr(t.mm, net.kyori.adventure.text.format.NamedTextColor.WHITE));
                st.setAllowFriendlyFire(false);
                st.setOption(org.bukkit.scoreboard.Team.Option.COLLISION_RULE, org.bukkit.scoreboard.Team.OptionStatus.FOR_OTHER_TEAMS);
            }
            st.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                    dm ? org.bukkit.scoreboard.Team.OptionStatus.NEVER : org.bukkit.scoreboard.Team.OptionStatus.FOR_OTHER_TEAMS);
            for (var e : team.entrySet()) {
                if (e.getValue() != t) continue;
                String n = Bukkit.getOfflinePlayer(e.getKey()).getName();
                if (n != null && !st.hasEntry(n)) st.addEntry(n);
            }
        }
    }

    private void clearNametags(Player p) {
        org.bukkit.scoreboard.Scoreboard sb = p.getScoreboard();
        for (Team t : Team.values()) {
            org.bukkit.scoreboard.Team st = sb.getTeam("gf_" + t.name());
            if (st != null) st.unregister();
        }
        if (p.hasFixedPose()) p.setPose(Pose.STANDING, false);
    }

    private void hud(Player p, PS s, GfWeapon wpn) {
        String ammo = "";
        if (wpn != null) {
            int[] a = s.ammo.computeIfAbsent(wpn, k -> new int[]{k.mag, k.reserve});
            if (s.reloading == wpn) {
                int left = (int) (s.reloadEnd - ticks);
                int done = 10 - (int) Math.ceil(10.0 * left / wpn.reload);
                ammo = "<yellow>Nachladen <green>" + "|".repeat(Math.max(0, done)) + "<dark_gray>" + "|".repeat(Math.max(0, 10 - done));
            } else ammo = "<white>" + wpn.label + " <yellow><b>" + a[0] + "</b></yellow><gray>/" + a[1];
        }
        String hp = "<red>" + Math.round(p.getHealth() * 5) + " ❤" + (p.getAbsorptionAmount() > 0 ? " <aqua>" + Math.round(p.getAbsorptionAmount() * 5) + " ⛨" : "");
        String plant = s.plant > 0 ? " <red>Bombe legen " + (s.plant * 100 / PLANT_TICKS) + " %" : "";
        p.sendActionBar(Msg.mm(hp + "  " + ammo + "  <gold>" + s.credits + " ⛁" + plant));
    }

    private void gun(Player p, PS s, GfWeapon wpn, boolean firing) {
        int[] a = s.ammo.computeIfAbsent(wpn, k -> new int[]{k.mag, k.reserve});
        if (s.reloading == wpn) {
            if (ticks >= s.reloadEnd) {
                int take = Math.min(wpn.mag - a[0], a[1]);
                a[0] += take;
                a[1] -= take;
                s.reloading = null;
            }
            return;
        }
        if (!firing) return;
        if (!wpn.auto && s.wasFiring) return;
        if (ticks < s.nextShot || ticks < s.equipUntil) return;
        if (phase == Phase.BUY && !testMode) return;
        if (a[0] <= 0) {
            s.wasFiring = true;
            if (!reload(p, s, wpn)) sfxTo(p, "gambling:gun.empty", Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1f);
            return;
        }
        a[0]--;
        s.nextShot = ticks + wpn.cooldown;
        s.wasFiring = true;
        fire(p, s, wpn);
        if (wpn.auto) s.spray = Math.min(s.spray + 1, 14);
        if (a[0] == 0) reload(p, s, wpn);
    }

    boolean reload(Player p, PS s, GfWeapon wpn) {
        int[] a = s.ammo.computeIfAbsent(wpn, k -> new int[]{k.mag, k.reserve});
        if (a[1] <= 0 || a[0] >= wpn.mag || s.reloading == wpn) return false;
        if (s.zoomed) setZoom(p, s, wpn, false);
        if (s.adrenalineUntil > System.currentTimeMillis()) {
            int take = Math.min(wpn.mag - a[0], a[1]);
            a[0] += take;
            a[1] -= take;
            return true;
        }
        s.reloading = wpn;
        s.reloadEnd = ticks + wpn.reload;
        p.setCooldown(wpn.base, wpn.reload); // Nachlade-Anzeige am Item
        sfx(p.getLocation(), "gambling:gun.reload", Sound.BLOCK_IRON_TRAPDOOR_OPEN, 1f, (float) (20.0 / Math.max(20, wpn.reload) * 1.4 + 0.3));
        return true;
    }

    private void fire(Player p, PS s, GfWeapon wpn) {
        Location eye = p.getEyeLocation();
        Vector base = eye.getDirection();
        double spread = wpn.spread + (wpn.auto ? s.spray * 0.0035 : 0);
        Vector vel = p.getVelocity();
        boolean moving = vel.getX() * vel.getX() + vel.getZ() * vel.getZ() > 0.004 || !p.isOnGround();
        if (moving) spread += wpn.moveSpread * (p.isOnGround() ? 1 : 2.5);
        if (p.isSneaking()) spread *= 0.75;
        if (s.zoomed) spread *= 0.5;
        if (s.adrenalineUntil > System.currentTimeMillis()) spread *= 0.3;
        if (wpn == GfWeapon.SNIPER && s.zoomed && !moving) spread = 0.0008;
        sfx(eye, wpn.soundKey(), wpn.sound, 4f, (float) (0.96 + rnd.nextDouble() * 0.08));
        // Mündungsfeuer rechts vor der Kamera
        Vector right = new Vector(-base.getZ(), 0, base.getX()).normalize();
        Location muzzle = eye.clone().add(base.clone().multiply(0.9)).add(right.multiply(0.28)).add(0, -0.22, 0);
        w.spawnParticle(Particle.DUST, muzzle, 3, 0.03, 0.03, 0.03, 0, new Particle.DustOptions(Color.fromRGB(255, 190, 60), 1.1f));
        w.spawnParticle(Particle.SMOKE, muzzle, 1, 0.02, 0.02, 0.02, 0.01);
        for (int i = 0; i < wpn.pellets; i++) {
            Vector dir = base.clone().add(new Vector(rnd.nextGaussian() * spread, rnd.nextGaussian() * spread, rnd.nextGaussian() * spread)).normalize();
            Location from = eye.clone();
            double left = wpn.range, travelled = 0, mult = 1;
            Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 220, 120), 0.45f);
            // Bis zu 2x durch Kisten/Fässer schießen (Wallbang), Wände stoppen die Kugel
            for (int pen = 0; pen < 3 && left > 0; pen++) {
                RayTraceResult r = w.rayTrace(from, dir, left, FluidCollisionMode.NEVER, true, 0.05, e -> isTarget(e, p));
                double seg = r == null ? left : r.getHitPosition().distance(from.toVector());
                for (double d = (pen == 0 ? 1.2 : 0.2); d < seg; d += (wpn.pellets > 1 ? 1.5 : 0.9))
                    w.spawnParticle(Particle.DUST, from.clone().add(dir.clone().multiply(d)), 1, 0, 0, 0, 0, dust);
                if (r == null) break;
                travelled += seg;
                if (r.getHitEntity() != null) { hit(p, r.getHitEntity(), r.getHitPosition(), wpn, travelled, mult); break; }
                if (r.getHitBlock() == null) break;
                Location hp = r.getHitPosition().toLocation(w);
                bulletHole(hp, r.getHitBlockFace(), false);
                w.spawnParticle(Particle.BLOCK, hp, 4, 0.05, 0.05, 0.05, 0, r.getHitBlock().getBlockData());
                if (i == 0) w.playSound(hp, Sound.BLOCK_STONE_HIT, 0.5f, 1.4f);
                Material m = r.getHitBlock().getType();
                if (m != Material.BARREL && m != Material.STRIPPED_SPRUCE_WOOD || wpn.pellets > 1) break;
                mult *= 0.5; // durch die Kiste: halber Schaden
                bulletHole(hp, r.getHitBlockFace(), true);
                // Austrittsloch auf der anderen Seite markieren
                Location beyond = hp.clone().add(dir.clone().multiply(3.0));
                RayTraceResult ex = w.rayTraceBlocks(beyond, dir.clone().multiply(-1), 3.0, FluidCollisionMode.NEVER, true);
                if (ex != null) bulletHole(ex.getHitPosition().toLocation(w), ex.getHitBlockFace(), true);
                from = hp.clone().add(dir.clone().multiply(2.2));
                left -= seg + 2.2;
                travelled += 2.2;
            }
        }
        // Rückstoß: Kamera springt hoch (bei Automatik steigend, nach dem Loslassen kommt sie zurück)
        double kick = wpn.recoil * (wpn.auto ? (s.spray < 3 ? 0.5 : 1.0 + Math.min(0.6, s.spray * 0.05)) : 1.0) * (p.isSneaking() ? 0.7 : 1.0);
        double jitter = (rnd.nextDouble() - 0.5) * kick * (wpn.auto && s.spray > 4 ? 0.9 : 0.25);
        rotate(p, jitter, -kick);
        s.recoil += kick;
        s.lastShotTick = ticks;
    }

    boolean isTarget(Entity e, Player shooter) {
        if (e == shooter) return false;
        if (e instanceof Player v) return alive(v) && (dm || team.get(v.getUniqueId()) != team.get(shooter.getUniqueId()));
        return dummyHp.containsKey(e.getUniqueId());
    }

    private void hit(Player shooter, Entity target, Vector pos, GfWeapon wpn, double dist, double mult) {
        double eyeY = target instanceof LivingEntity le ? le.getEyeLocation().getY() : target.getLocation().getY() + 1.6;
        boolean head = pos.getY() >= eyeY - 0.32;
        boolean legs = pos.getY() < target.getLocation().getY() + 0.75;
        boolean wall = mult < 1;
        // Wallbang: kein Kopfschuss-Instakill, Kopf zählt nur etwas mehr als Körper
        double dmg = wall ? wpn.damageAt((head ? wpn.body * 1.25 : legs ? wpn.body * 0.85 : wpn.body), dist) * mult
                : wpn.damageAt(head ? wpn.head : legs ? wpn.body * 0.85 : wpn.body, dist);
        if (target instanceof Player tv) ps(tv).lastWall = wall;
        if (head) sfxTo(shooter, "gambling:gun.headshot", Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1f);
        else sfxTo(shooter, "gambling:gun.hit", Sound.ENTITY_ARROW_HIT_PLAYER, 0.7f, 1f);
        w.spawnParticle(Particle.DAMAGE_INDICATOR, pos.toLocation(w), head ? 4 : 2, 0.1, 0.1, 0.1, 0);
        if (target instanceof Player v) damage(v, dmg, shooter, wpn.label, head);
        else dummyHit(shooter, target, dmg, head);
    }

    /** Schaden in HP (100 HP = 20 Lebenspunkte), Schild (Absorption) zuerst. */
    void damage(Player v, double hp, Player by, String weapon, boolean head) {
        PS s = ps(v);
        if (by != null) s.dmgBy.merge(by.getUniqueId(), Math.min(hp, (v.getHealth() + v.getAbsorptionAmount()) * 5), Double::sum);
        s.lastHit = by == null ? null : by.getUniqueId();
        s.lastHitAt = System.currentTimeMillis();
        s.lastWeapon = weapon;
        s.lastHead = head;
        if (weapon.equals("Karambit") || weapon.contains("granate") || weapon.contains("Schock") || weapon.equals("Bombe")) s.lastWall = false;
        v.setNoDamageTicks(0);
        v.damage(hp / 5.0);
        v.setNoDamageTicks(0);
        if (by != null && !v.isDead()) by.sendActionBar(Msg.mm((s.lastWall ? "<yellow><b>WALLBANG</b> " : "") + (head && !s.lastWall ? "<gold><b>KOPFSCHUSS</b> " : "<white>") + Math.round(hp) + " Schaden"));
    }

    private void plantDefuse(Player p, PS s, ItemStack hand) {
        Location now = p.getLocation();
        boolean still = s.lastPos != null && s.lastPos.getWorld().equals(now.getWorld()) && s.lastPos.distanceSquared(now) < 0.0025;
        s.lastPos = now.clone();
        // Legen
        if (dm) return;
        if ((phase == Phase.ROUND) && isAttacker(p) && T_SPIKE.equals(Items.tag(hand)) && p.isSneaking() && still) {
            char c = GfMap.cellOf(p.getX(), p.getZ());
            if (GfMap.isSite(c)) {
                if (s.plant % 10 == 0) sfx(p.getLocation(), "gambling:gun.plant_tick", Sound.BLOCK_NOTE_BLOCK_BIT, 1.8f, 1f);
                p.sendActionBar(Msg.mm("<red>Bombe legen <white>" + (s.plant * 100 / PLANT_TICKS) + " %"));
                if (++s.plant >= PLANT_TICKS) { s.plant = 0; plant(p); }
                return;
            } else if (ticks % 20 == 0) p.sendActionBar(Msg.mm("<red>Die Bombe kann nur auf einem Bomben-Platz gelegt werden (markierte Fläche)."));
        }
        s.plant = 0;
        // Entschärfen
        if (phase == Phase.PLANTED && !isAttacker(p) && spikeLoc != null && p.isSneaking() && still
                && p.getLocation().distanceSquared(spikeLoc.clone().add(0.5, 0, 0.5)) < 2.5 * 2.5) {
            // Hörbar für alle (Fake möglich): Start-Sound und Klicken, den Fortschritt sieht nur der Entschärfer
            if (ticks - lastDefuseTick > 4) sfx(spikeLoc, "gambling:gun.defuse_start", Sound.BLOCK_NOTE_BLOCK_COW_BELL, 2.5f, 1f);
            else if (ticks % 10 == 0) sfx(spikeLoc, "gambling:gun.defuse_tick", Sound.BLOCK_TRIPWIRE_CLICK_ON, 1.8f, 1f);
            lastDefuseTick = ticks;
            defuseProgress += s.kit ? 2 : 1; // Entschärfer-Set: doppelt so schnell
            if (defuseProgress >= DEFUSE_TICKS / 2) defuseSaved = DEFUSE_TICKS / 2; // halb entschärft bleibt
            p.sendActionBar(Msg.mm("<aqua>Entschärfen <white>" + (defuseProgress * 100 / DEFUSE_TICKS) + " %"));
            if (defuseProgress >= DEFUSE_TICKS) defused(p);
        } else if (phase == Phase.PLANTED && !isAttacker(p) && defuseProgress > defuseSaved && spikeLoc != null
                && p.getLocation().distanceSquared(spikeLoc.clone().add(0.5, 0, 0.5)) < 3 * 3) {
            defuseProgress = defuseSaved;
        }
    }

    // ------------------------------------------------------------------ Testmodus

    private void startTest(Player p, String map) {
        queue.remove(p.getUniqueId());
        reset();
        chooseMap(map != null ? map : GfMap.name());
        testMode = true;
        team.put(p.getUniqueId(), Team.ROT);
        PS s = ps(p);
        s.credits = MAX_CREDITS;
        s.agent = pick.getOrDefault(p.getUniqueId(), GfAgents.Agent.values()[rnd.nextInt(GfAgents.Agent.values().length)]);
        s.ab1 = s.agent.buy.max();
        s.ab2 = 1;
        s.ult = s.agent.ultCost;
        state = State.RUNNING;
        p.showBossBar(bar);
        round = 0;
        nextRound();
        spawnDummies();
        Msg.send(p, "<yellow><b>Gunfight-Testmodus</b></yellow>: 9000 Credits, Kaufmenü (Smaragd) jederzeit, Ziel-Puppen auf der Map. "
                + "Bombe legen auf A/B klappt auch. Beenden mit <yellow>/gf stop</yellow>.");
    }

    private void testTick() {
        UUID id = team.keySet().stream().findFirst().orElse(null);
        Player p = id == null ? null : Bukkit.getPlayer(id);
        if (p == null || !p.getWorld().equals(w)) { endMatch(null); return; }
        if (phase == Phase.PLANTED && --timer <= 0) detonate();
        ps(p).credits = MAX_CREDITS;
        updateBar();
    }

    private void spawnDummies() {
        dummySpots.clear();
        dummySpots.addAll(GfMap.dummySpots(w));
        for (Location l : dummySpots) spawnDummy(l);
    }

    private void spawnDummy(Location l) {
        ArmorStand a = w.spawn(l, ArmorStand.class, as -> {
            as.setPersistent(false);
            as.setArms(true);
            as.setBasePlate(false);
            as.addScoreboardTag("gf_dummy");
            as.customName(Msg.mm("<aqua>Ziel <white>100"));
            as.setCustomNameVisible(true);
            as.getEquipment().setHelmet(leather(Material.LEATHER_HELMET, Color.BLUE));
            as.getEquipment().setChestplate(leather(Material.LEATHER_CHESTPLATE, Color.BLUE));
            as.getEquipment().setLeggings(leather(Material.LEATHER_LEGGINGS, Color.BLUE));
        });
        dummyHp.put(a.getUniqueId(), 100.0);
    }

    private void dummyHit(Player shooter, Entity e, double dmg, boolean head) {
        double hp = dummyHp.getOrDefault(e.getUniqueId(), 100.0) - dmg;
        shooter.sendActionBar(Msg.mm((head ? "<gold><b>KOPFSCHUSS</b> " : "<white>") + Math.round(dmg) + " Schaden"));
        if (hp <= 0) {
            dummyHp.remove(e.getUniqueId());
            Location l = e.getLocation();
            e.remove();
            w.spawnParticle(Particle.POOF, l.clone().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
            shooter.playSound(shooter.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.8f);
            ps(shooter).kills++;
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (testMode) spawnDummy(l); }, 60L);
        } else {
            dummyHp.put(e.getUniqueId(), hp);
            e.customName(Msg.mm("<aqua>Ziel <white>" + Math.round(hp)));
        }
    }

    private void removeDummies() {
        if (w != null) for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains("gf_dummy")) e.remove();
        dummyHp.clear();
    }

    // ------------------------------------------------------------------ Kaufmenü

    private boolean canBuy(Player p) {
        if (testMode || dm) return true;
        if (phase != Phase.BUY) return false;
        char c = GfMap.cellOf(p.getX(), p.getZ());
        return c == (isAttacker(p) ? 'a' : 'd');
    }

    private void openShop(Player p) {
        PS s = ps(p);
        Gui g = new Gui(4, Msg.mm("<dark_gray>Kaufmenü – <gold>" + s.credits + " Credits")) {};
        int slot = 10;
        for (GfWeapon wp : GfWeapon.values()) {
            if (wp == GfWeapon.PISTOLE) continue;
            boolean owned = wp == s.primary || wp == s.secondary;
            ItemStack icon = wp.item(skin(p));
            icon.editMeta(m -> {
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>(Objects.requireNonNullElse(m.lore(), List.of()));
                lore.add(Msg.item(" "));
                lore.add(Msg.item(owned ? "<green>Hast du" : s.credits >= wp.price ? "<yellow>Klick: " + wp.price + " Credits" : "<red>" + wp.price + " Credits (zu wenig)"));
                lore.add(Msg.item(wp.secondary ? "<gray>Zweitwaffe (ersetzt die Pistole)" : "<gray>Hauptwaffe"));
                m.lore(lore);
            });
            g.set(slot++, icon, e -> {
                if (!canBuy(p) || owned) return;
                if (!pay(p, s, wp.price)) return;
                if (wp.secondary) s.secondary = wp; else s.primary = wp;
                s.ammo.put(wp, new int[]{wp.mag, wp.reserve});
                refreshInventory(p, s, team.get(p.getUniqueId()));
                openShop(p);
            });
        }
        g.set(19, Items.of(Material.IRON_NUGGET, "<aqua><b>Leichter Schild</b> <gray>(25)", s.shield >= 25 ? "<green>Hast du" : "<yellow>400 Credits"), e -> buyShield(p, s, 25, 400));
        g.set(20, Items.of(Material.IRON_INGOT, "<aqua><b>Schwerer Schild</b> <gray>(50)", s.shield >= 50 ? "<green>Hast du" : "<yellow>1000 Credits"), e -> buyShield(p, s, 50, 1000));
        if (s.agent != null) {
            GfAgents.Ab ab = s.agent.buy;
            ItemStack info = GfAgents.item(s.agent, 1, Math.max(1, s.ab1), true);
            info.editMeta(m -> m.lore(List.of(Msg.item("<gray>" + ab.desc()), Msg.item("<yellow>Klick: Ladung kaufen – " + ab.price() + " Credits"),
                    Msg.item("<gray>Du hast " + s.ab1 + "/" + ab.max()))));
            g.set(23, info, e -> {
                if (!canBuy(p) || s.ab1 >= ab.max() || !pay(p, s, ab.price())) return;
                s.ab1++;
                refreshAbilities(p, s);
                openShop(p);
            });
        }
        if (!isAttacker(p) && !dm)
            g.set(21, Items.of(Material.SHEARS, "<aqua><b>Entschärfer-Set</b>", s.kit ? "<green>Hast du" : "<yellow>400 Credits", "Bombe doppelt so schnell entschärfen"), e -> {
                if (!canBuy(p) || s.kit || !pay(p, s, 400)) return;
                s.kit = true;
                openShop(p);
            });
        g.set(31, Items.of(Material.GOLD_INGOT, "<gold><b>" + s.credits + " Credits</b>", "Sieg +3000 • Niederlage +1900 (+500/Serie)",
                "Kill: Messer +1500 • Schrot +900 • MP +600", "Pistole/Gewehr +300 • Scharfschütze +100", "Bombe legen +300",
                s.agent == null ? "" : "Agent: " + s.agent.label + " • Ultimate " + s.ult + "/" + s.agent.ultCost));
        g.fill(Items.filler());
        g.open(p);
    }

    private void buyShield(Player p, PS s, int amount, int price) {
        if (!canBuy(p) || s.shield >= amount || !pay(p, s, price)) return;
        s.shield = amount;
        p.setAbsorptionAmount(amount / 5.0);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 1f);
        openShop(p);
    }

    private boolean pay(Player p, PS s, int price) {
        if (dm || testMode) { p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f); return true; }
        if (s.credits < price) {
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            Msg.send(p, "<red>Zu wenig Credits (" + s.credits + "/" + price + ").");
            return false;
        }
        s.credits -= price;
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
        return true;
    }

    // ------------------------------------------------------------------ Events

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w)) return;
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK) e.setUseInteractedBlock(Event.Result.DENY); // Fässer etc. nicht öffnen
        if (e.getAction() == Action.PHYSICAL) { e.setCancelled(true); return; }
        if (e.getHand() != EquipmentSlot.HAND || e.getItem() == null) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        int abSlot = GfAgents.slotOf(e.getItem());
        if (abSlot > 0) {
            e.setCancelled(true);
            if (alive(p)) agents.use(p, ps(p), abSlot);
            return;
        }
        if (handleWaitingItem(p, e.getItem())) { e.setCancelled(true); return; }
        if (T_SHOP.equals(Items.tag(e.getItem()))) {
            e.setCancelled(true);
            if (alive(p) && canBuy(p)) openShop(p);
            else p.sendActionBar(Msg.mm("<red>Kaufen geht nur in der Kaufphase im eigenen Spawn."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent e) {
        if (!e.getEntity().getWorld().equals(w) || !(e.getEntity() instanceof Snowball sb) || !(sb.getShooter() instanceof Player p)) return;
        String tag = Items.tag(sb.getItem());
        if (!alive(p) || phase == Phase.BUY && !testMode) { e.setCancelled(true); return; }
        trails.add(sb);
        PS s = ps(p);
        if (T_HE.equals(tag)) {
            s.hes = Math.max(0, s.hes - 1);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (sb.isValid()) { explodeHe(sb.getLocation(), p); sb.remove(); } }, 30L);
        } else if (T_MOLLY.equals(tag)) {
            s.mollies = Math.max(0, s.mollies - 1);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (sb.isValid()) { fire(sb.getLocation(), p); sb.remove(); } }, 50L);
        } else if (T_SMOKE.equals(tag)) s.smokes = Math.max(0, s.smokes - 1);
        else if (T_FLASH.equals(tag)) {
            s.flashes = Math.max(0, s.flashes - 1);
            // Blendgranate zündet nach 0,7 s, auch in der Luft
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (sb.isValid()) { flash(sb.getLocation()); sb.remove(); } }, 14L);
        }
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!e.getEntity().getWorld().equals(w) || !(e.getEntity() instanceof Snowball sb)) return;
        String tag = Items.tag(sb.getItem());
        Location l = sb.getLocation();
        Player thrower = sb.getShooter() instanceof Player tp ? tp : null;
        if (T_SMOKE.equals(tag)) smoke(l);
        else if (T_FLASH.equals(tag)) flash(l);
        else if (T_SHOCK.equals(tag)) explodeHe(l, thrower, 0.6, "Schockpfeil");
        else if (T_RECON.equals(tag)) agents.reconPulse(l, thrower);
        else if (T_HE.equals(tag)) {
            // Sprenggranate rollt als Gegenstand weiter und zündet nach insgesamt 1,5 s
            Item g = w.dropItem(l.clone().add(0, 0.15, 0), sb.getItem());
            g.setPickupDelay(Integer.MAX_VALUE);
            g.setCanMobPickup(false);
            g.addScoreboardTag("gf_nade");
            g.setVelocity(sb.getVelocity().multiply(0.25).setY(0.12));
            long left = Math.max(1, 30 - sb.getTicksLived());
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> { if (g.isValid()) { explodeHe(g.getLocation().add(0, 0.3, 0), thrower); g.remove(); } }, left);
            sb.remove();
            e.setCancelled(true);
            return;        } else if (T_MOLLY.equals(tag)) fire(l, thrower);
        if (e.getHitEntity() != null) e.setCancelled(true);
    }

    void smoke(Location at) { smoke(at, 4.6, 360, 0xC4C6CE); }

    /**
     * Rauchwolke: dichte runde Wolke (Billboard-Scheibe, von jeder Seite rund und undurchsichtig) + Partikel.
     * Wer drin steht, sieht nichts. Löst sich am Ende sichtbar auf.
     */
    void smoke(Location at, double radius, int durationTicks, int rgb) {
        Location c = at.clone();
        for (int i = 0; i < 8 && c.getBlock().getRelative(0, -1, 0).getType().isAir() && c.getY() > FLOOR + 1; i++) c.add(0, -1, 0);
        if (c.getY() < FLOOR + 1) c.setY(FLOOR + 1);
        Location cc = c.clone();
        activeSmokes.add(cc);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> activeSmokes.remove(cc), durationTicks);
        w.playSound(c, Sound.BLOCK_FIRE_EXTINGUISH, 1.5f, 0.5f);
        w.playSound(c, Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.6f);
        // Glyphe "⬤" ist ~0,2 Blöcke groß -> Skalierung = Durchmesser / 0,2
        float scale = (float) (radius * 2 / 0.2);
        List<TextDisplay> discs = new ArrayList<>();
        double[][] parts = {{0, 0, 1.0}, {0.9, 0.6, 0.7}, {-0.9, 0.3, 0.7}};
        for (double[] pt : parts) {
            Location l = c.clone().add(pt[0], -0.2 + pt[1], pt[0] * 0.5);
            float sc = (float) (scale * pt[2]);
            discs.add(w.spawn(l, TextDisplay.class, d -> {
                d.setPersistent(false);
                d.text(net.kyori.adventure.text.Component.text("\u2B24").color(net.kyori.adventure.text.format.TextColor.color(rgb)));
                d.setBillboard(Display.Billboard.CENTER);
                d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
                d.setShadowed(false);
                d.setTextOpacity((byte) 242);
                d.setBrightness(new Display.Brightness(13, 13));
                d.setViewRange(3f);
                d.addScoreboardTag("gf_smoke");
                d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0, (float) -radius * 0.15f, 0), new org.joml.Quaternionf(),
                        new org.joml.Vector3f(sc * 0.2f, sc * 0.2f, sc * 0.2f), new org.joml.Quaternionf()));
            }));
        }
        // aufblähen
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (int i = 0; i < discs.size(); i++) {
                TextDisplay d = discs.get(i);
                if (!d.isValid()) continue;
                float sc = (float) (scale * parts[i][2]);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(12);
                d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0, (float) -radius * 0.15f, 0), new org.joml.Quaternionf(),
                        new org.joml.Vector3f(sc, sc, sc), new org.joml.Quaternionf()));
            }
        }, 2L);
        new BukkitRunnable() {
            int t = 0;
            @Override
            public void run() {
                t += 4;
                if (t >= durationTicks || state != State.RUNNING) {
                    for (TextDisplay d : discs) d.remove();
                    cancel();
                    return;
                }
                if (t == durationTicks - 24) for (TextDisplay d : discs) {
                    // auflösen
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(22);
                    d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(),
                            new org.joml.Vector3f(0.1f, 0.1f, 0.1f), new org.joml.Quaternionf()));
                }
                for (int i = 0; i < 25; i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, rr = Math.sqrt(rnd.nextDouble()) * radius, y = rnd.nextDouble() * radius * 1.3;
                    w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, c.getX() + Math.cos(a) * rr, c.getY() + y, c.getZ() + Math.sin(a) * rr, 1, 0, 0.01, 0, 0.002);
                }
                for (Player p : w.getPlayers())
                    if (alive(p) && p.getEyeLocation().distanceSquared(c.clone().add(0, Math.min(1.6, radius * 0.4), 0)) < (radius - 0.3) * (radius - 0.3))
                        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 30, 0, false, false, false));
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }

    /**
     * Blendung je nach Blickwinkel: voll hinsehen = ~4 s weiß, seitlich ~2 s, weggedreht nur kurz. Hinter Wänden nichts.
     */
    void flash(Location at) {
        w.spawnParticle(Particle.FLASH, at, 2, 0, 0, 0, 0, Color.WHITE);
        w.spawnParticle(Particle.END_ROD, at, 40, 0.2, 0.2, 0.2, 0.35);
        sfx(at, "gambling:gun.flash_pop", Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 2.5f, 1f);
        for (Player p : w.getPlayers()) {
            if (!alive(p)) continue;
            Location eye = p.getEyeLocation();
            Vector to = at.toVector().subtract(eye.toVector());
            double dist = to.length();
            if (dist > 28 || dist < 0.01) continue;
            if (w.rayTraceBlocks(eye, to.clone().normalize(), dist, FluidCollisionMode.NEVER, true) != null) continue;
            double dot = eye.getDirection().dot(to.normalize());
            int dur;
            if (dot >= 0.85) dur = 80;
            else if (dot >= 0.5) dur = (int) (45 + (dot - 0.5) / 0.35 * 35);
            else if (dot >= 0) dur = (int) (18 + dot / 0.5 * 27);
            else if (dot >= -0.5) dur = (int) (8 + (dot + 0.5) / 0.5 * 10);
            else dur = 5;
            if (dist > 16) dur = (int) (dur * 0.7);
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, Math.max(5, dur - 10), 0, false, false, false));
            // weißer Bildschirm, der ausblendet (stark = lang voll weiß)
            long stay = dur * 50L * 45 / 100, fade = dur * 50L * 55 / 100;
            net.kyori.adventure.text.Component white = hasPack(p)
                    ? net.kyori.adventure.text.Component.text("\uE100").font(Key.key("gambling", "flash")).color(net.kyori.adventure.text.format.NamedTextColor.WHITE)
                    : Msg.mm("<white>████████████████");
            p.showTitle(Title.title(white, net.kyori.adventure.text.Component.empty(), Title.Times.times(Duration.ZERO, Duration.ofMillis(stay), Duration.ofMillis(fade))));
            if (dur >= 40) p.sendActionBar(Msg.mm("<white><b>GEBLENDET</b>"));
        }
    }

    private void explodeHe(Location at, Player by) { explodeHe(at, by, 1.0, "Sprenggranate"); }

    private void explodeHe(Location at, Player by, double factor, String label) {
        w.spawnParticle(Particle.EXPLOSION, at, 3, 0.5, 0.3, 0.5, 0);
        w.spawnParticle(Particle.SMOKE, at, 40, 1, 0.5, 1, 0.05);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2.5f, 1.1f);
        for (Player p : w.getPlayers()) {
            if (!alive(p)) continue;
            if (by != null && p != by && !dm && team.get(p.getUniqueId()) == team.get(by.getUniqueId())) continue;
            Location c = p.getLocation().add(0, 1, 0);
            double d = c.distance(at);
            if (d > 6) continue;
            Vector to = c.toVector().subtract(at.toVector());
            if (d > 0.5 && w.rayTraceBlocks(at, to.clone().normalize(), d, FluidCollisionMode.NEVER, true) != null) continue;
            double dmg = 90 * factor * (1 - d / 6) * (p == by ? 0.5 : 1);
            if (dmg > 1) damage(p, dmg, p == by ? null : by, label, false);
        }
        for (Entity e : w.getNearbyEntities(at, 6, 6, 6)) if (dummyHp.containsKey(e.getUniqueId()) && by != null) dummyHit(by, e, 90 * factor * (1 - Math.min(1, e.getLocation().distance(at) / 6)), false);
    }

    /** Brandgranate: 7 s Feuerfläche (r=3), 8 Schaden pro halbe Sekunde, Rauch löscht. */
    private void fire(Location at, Player by) {
        fireZone(at, by, 3.2, 140);
    }

    void fireZone(Location at, Player by, double radius, int durationTicks) {
        Location c = at.clone();
        // auf den Boden setzen
        for (int i = 0; i < 6 && c.getBlock().getRelative(0, -1, 0).getType().isAir(); i++) c.add(0, -1, 0);
        for (Location sm : activeSmokes) if (sm.distanceSquared(c) < 4.5 * 4.5) { w.playSound(c, Sound.BLOCK_FIRE_EXTINGUISH, 1f, 1f); return; }
        w.playSound(c, Sound.ITEM_FIRECHARGE_USE, 1.5f, 0.7f);
        new BukkitRunnable() {
            int t = 0;
            @Override
            public void run() {
                if (t++ >= durationTicks / 2 || state != State.RUNNING) { cancel(); return; }
                for (Location sm : activeSmokes) if (sm.distanceSquared(c) < 4.5 * 4.5) { w.playSound(c, Sound.BLOCK_FIRE_EXTINGUISH, 1f, 1f); cancel(); return; }
                for (int i = 0; i < (int) (14 * radius / 3); i++) {
                    double a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(rnd.nextDouble()) * radius;
                    w.spawnParticle(i % 4 == 0 ? Particle.LAVA : Particle.FLAME, c.getX() + Math.cos(a) * r, c.getY() + 0.1, c.getZ() + Math.sin(a) * r, 1, 0, 0.05, 0, 0.01);
                }
                if (t % 4 == 0) w.playSound(c, Sound.BLOCK_FIRE_AMBIENT, 1f, 1f);
                if (t % 5 != 0) return;
                for (Player p : w.getPlayers()) {
                    if (!alive(p)) continue;
                    if (by != null && p != by && !dm && team.get(p.getUniqueId()) == team.get(by.getUniqueId())) continue;
                    Location l = p.getLocation();
                    double dx = l.getX() - c.getX(), dz = l.getZ() - c.getZ();
                    if (dx * dx + dz * dz > radius * radius || Math.abs(l.getY() - c.getY()) > 1.5) continue;
                    damage(p, 8, p == by ? null : by, "Brandgranate", false);
                    p.setFireTicks(0);
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    /** Messer: 50 Schaden, mit Waffen in der Hand kein Nahkampf. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onMelee(EntityDamageByEntityEvent e) {
        if (!e.getEntity().getWorld().equals(w)) return;
        if (!(e.getDamager() instanceof Player a)) { if (!(e.getDamager() instanceof Firework)) return; e.setCancelled(true); return; }
        e.setCancelled(true);
        if (!alive(a)) return;
        boolean knife = T_KNIFE.equals(Items.tag(a.getInventory().getItemInMainHand()));
        if (!knife || a.getAttackCooldown() < 0.9f) return;
        if (e.getEntity() instanceof Player v && isTarget(v, a)) {
            boolean back = v.getLocation().getDirection().setY(0).dot(a.getLocation().getDirection().setY(0)) > 0.5;
            damage(v, back ? 100 : 50, a, "Karambit", false);
            sfx(a.getLocation(), "gambling:gun.knife", Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1f);
        } else if (dummyHp.containsKey(e.getEntity().getUniqueId())) dummyHit(a, e.getEntity(), 50, false);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !p.getWorld().equals(w)) return;
        if (!alive(p)) { e.setCancelled(true); return; }
        if (phase == Phase.BUY && !testMode || phase == Phase.POST) e.setCancelled(true);
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL) e.setDamage(Math.max(0, e.getDamage() - 1));
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION || e.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        if (!v.getWorld().equals(w)) return;
        e.deathMessage(null);
        e.getDrops().clear();
        e.setKeepInventory(true);
        e.setDroppedExp(0);
        PS s = ps.get(v.getUniqueId());
        if (s == null || !s.alive || state != State.RUNNING) return;
        s.alive = false;
        s.deaths++;
        addUlt(v.getUniqueId(), 1);
        lastFallen.put(team.get(v.getUniqueId()), v.getUniqueId());
        lastFallenAt.put(v.getUniqueId(), v.getLocation().clone());
        if (hasSpike(v) && !testMode) {
            for (int i = 0; i < v.getInventory().getSize(); i++) if (T_SPIKE.equals(Items.tag(v.getInventory().getItem(i)))) v.getInventory().setItem(i, null);
            spikeCarrier = null;
            spikeDrop = w.dropItem(v.getLocation().add(0, 0.5, 0), spikeItem());
            spikeDrop.setGlowing(true);
            spikeDrop.setUnlimitedLifetime(true);
            spikeDrop.setInvulnerable(true);
            broadcastTeam(attackers, "<red>Die Bombe liegt am Boden!</red> <gray>Lauf drüber, um sie aufzuheben.");
        }
        Player killer = s.lastHit != null && System.currentTimeMillis() - s.lastHitAt < 5000 ? Bukkit.getPlayer(s.lastHit) : null;
        Team vt = team.get(v.getUniqueId());
        String where = GfMap.zone(v.getX(), v.getZ());
        if (!dm && !testMode && s.primary != null) dropWeapon(v, s, s.primary, v.getLocation().add(0, 0.6, 0), new Vector(0, 0.2, 0));
        if (killer != null && killer != v) {
            PS ks = ps(killer);
            ks.kills++;
            ks.roundKills++;
            addUlt(killer.getUniqueId(), 1);
            if (!dm) ks.credits = Math.min(MAX_CREDITS, ks.credits + killReward(s.lastWeapon));
            sfxTo(killer, "gambling:gun.kill", Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            broadcast(team.get(killer.getUniqueId()).tag().replace(team.get(killer.getUniqueId()).label, killer.getName())
                    + " <gray>[" + s.lastWeapon + "]" + (s.lastWall ? " <yellow>⧉" : "") + (s.lastHead && !s.lastWall ? " <gold>⌖" : "") + " <dark_gray>»</dark_gray> " + vt.tag().replace(vt.label, v.getName()));
        } else broadcast(vt.tag().replace(vt.label, v.getName()) + " <gray>" + ("Bombe".equals(s.lastWeapon) ? "wurde von der Bombe erwischt" : "ist gestorben"));
        // Assists: mind. 50 Schaden, aber nicht den Kill gemacht
        for (var d : s.dmgBy.entrySet()) {
            if (d.getValue() < 50 || killer != null && d.getKey().equals(killer.getUniqueId())) continue;
            PS as = ps.get(d.getKey());
            if (as == null) continue;
            as.assists++;
            Player ap = Bukkit.getPlayer(d.getKey());
            if (ap != null) ap.sendActionBar(Msg.mm("<gray>Assist gegen <white>" + v.getName() + " <gray>(" + Math.round(d.getValue()) + " Schaden)"));
        }
        if (!dm) broadcastTeam(vt, "<white>" + v.getName() + "</white> <gray>ist gefallen bei <yellow>" + where);
        // Wer diesem Spieler zugeschaut hat, schaut jetzt einem anderen zu
        for (Player o : w.getPlayers())
            if (o.getGameMode() == GameMode.SPECTATOR && v.equals(o.getSpectatorTarget())) plugin.getServer().getScheduler().runTask(plugin, () -> spectateMate(o));
        Location at = v.getLocation().clone();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (testMode) return;
            checkElimination();
        });
        deathLocations.put(v.getUniqueId(), at);
    }

    private final Map<UUID, Location> deathLocations = new HashMap<>();

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (!team.containsKey(p.getUniqueId()) || state != State.RUNNING) return;
        Location at = deathLocations.remove(p.getUniqueId());
        if (at == null || !at.getWorld().equals(w)) return;
        e.setRespawnLocation(at.clone().add(0, 1.5, 0));
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (testMode) {
                // Im Testmodus sofort weiter
                PS s = ps(p);
                s.alive = true;
                nextSpawnTest(p);
                return;
            }
            if (dm) { dmRespawn(p); return; }
            p.getInventory().clear();
            p.setGameMode(GameMode.SPECTATOR);
            p.showTitle(Title.title(Msg.mm("<red><b>AUSGESCHALTET"), Msg.mm("<gray>Du schaust einem Teamkollegen zu (Schleichen = frei)")));
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> spectateMate(p), 30L);
        });
    }

    private void nextSpawnTest(Player p) {
        List<int[]> a = GfMap.cells('a');
        int[] c = a.get(rnd.nextInt(a.size()));
        p.teleport(GfMap.center(w, c[0], c[1]));
        prepare(p, ps(p), team.get(p.getUniqueId()));
    }

    /** Kill-Belohnung je Waffe (Messer am meisten, Scharfschütze am wenigsten). */
    static int killReward(String weapon) {
        return switch (weapon) {
            case "Karambit" -> 1500;
            case "Schrotflinte" -> 900;
            case "Maschinenpistole" -> 600;
            case "Scharfschützengewehr" -> 100;
            default -> 300;
        };
    }

    private void dropWeapon(Player p, PS s, GfWeapon wpn, Location at, Vector vel) {
        int[] a = s.ammo.getOrDefault(wpn, new int[]{wpn.mag, wpn.reserve});
        Item it = w.dropItem(at, wpn.item());
        it.setVelocity(vel);
        it.setPickupDelay(20);
        it.setGlowing(true);
        it.addScoreboardTag("gf_drop");
        dropAmmo.put(it.getUniqueId(), a.clone());
    }

    private void clearDrops() {
        if (w != null) for (Entity e : w.getEntities()) if (e.getScoreboardTags().contains("gf_drop")) e.remove();
        dropAmmo.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!e.getEntity().getWorld().equals(w)) return;
        e.setCancelled(true);
        if (!(e.getEntity() instanceof Player p) || !alive(p)) return;
        GfWeapon dropped = GfWeapon.of(e.getItem().getItemStack());
        if (dropped != null) {
            PS s = ps(p);
            boolean take = dropped.secondary ? s.secondary == GfWeapon.PISTOLE || s.secondary == null : s.primary == null;
            if (!take) return;
            if (dropped.secondary) s.secondary = dropped; else s.primary = dropped;
            int[] a = dropAmmo.remove(e.getItem().getUniqueId());
            s.ammo.put(dropped, a != null ? a : new int[]{dropped.mag, dropped.reserve});
            e.getItem().remove();
            refreshInventory(p, s, team.get(p.getUniqueId()));
            p.getInventory().setHeldItemSlot(dropped.secondary ? 1 : 0);
            sfxTo(p, "gambling:gun.equip", Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 1f);
            p.sendActionBar(Msg.mm("<green>Aufgehoben: <white>" + dropped.label));
            return;
        }
        if (e.getItem().equals(spikeDrop) && isAttacker(p)) {
            spikeDrop.remove();
            spikeDrop = null;
            giveSpike(p);
            broadcastTeam(attackers, "<white>" + p.getName() + "</white> <gray>hat die Bombe aufgehoben.");
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w) || state != State.RUNNING) return;
        if (e.getTo().getY() < FLOOR - 10) {
            if (alive(p)) { ps(p).lastWeapon = "Abgrund"; p.setHealth(0); } else p.teleport(spectator());
            return;
        }
        if (!alive(p)) return;
        // Kaufphase: im Spawn bleiben
        if (phase == Phase.BUY && !testMode) {
            char want = isAttacker(p) ? 'a' : 'd';
            if (GfMap.cellOf(e.getTo().getX(), e.getTo().getZ()) != want && GfMap.cellOf(e.getFrom().getX(), e.getFrom().getZ()) == want) {
                Location back = e.getFrom().clone();
                back.setYaw(e.getTo().getYaw());
                back.setPitch(e.getTo().getPitch());
                e.setTo(back);
                p.sendActionBar(Msg.mm("<green>Kaufphase – du kannst den Spawn gleich verlassen."));
            }
            return;
        }
        // Teleporter
        char c = GfMap.cellOf(e.getTo().getX(), e.getTo().getZ());
        if ((c == 'T' || c == 'U') && e.getTo().getBlock().getRelative(0, -1, 0).getType() == Material.LODESTONE) {
            PS s = ps(p);
            if (System.currentTimeMillis() < s.tpCooldown) return;
            s.tpCooldown = System.currentTimeMillis() + 2500;
            int[] dest = GfMap.cells(c == 'T' ? 'U' : 'T').get(0);
            int dx = c == 'T' ? -1 : 1; // neben dem Ziel-Teleporter ankommen
            Location to = GfMap.center(w, dest[0] + dx, dest[1]);
            to.setYaw(c == 'T' ? 90f : -90f); // vom Ziel-Teleporter weg schauen
            to.setPitch(0f);
            w.spawnParticle(Particle.PORTAL, p.getLocation().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.5);
            w.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            e.setTo(to);
            w.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1.2f);
            w.spawnParticle(Particle.PORTAL, to.clone().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.5);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w)) return;
        e.setCancelled(true);
        GfWeapon wpn = GfWeapon.of(e.getItemDrop().getItemStack());
        if (wpn == null || !alive(p)) return;
        PS s = ps(p);
        if (p.isSneaking() && wpn != GfWeapon.PISTOLE && !testMode) {
            // Shift+Q: Waffe für einen Teamkollegen fallen lassen
            if (wpn.secondary) s.secondary = GfWeapon.PISTOLE; else s.primary = null;
            s.ammo.putIfAbsent(GfWeapon.PISTOLE, new int[]{GfWeapon.PISTOLE.mag, GfWeapon.PISTOLE.reserve});
            Location eye = p.getEyeLocation();
            dropWeapon(p, s, wpn, eye.clone().add(eye.getDirection().multiply(0.5)), eye.getDirection().multiply(0.35));
            plugin.getServer().getScheduler().runTask(plugin, () -> refreshInventory(p, s, team.get(p.getUniqueId())));
            return;
        }
        reload(p, s, wpn);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!p.getWorld().equals(w)) return;
        e.setCancelled(true);
        if (T_KNIFE.equals(Items.tag(p.getInventory().getItemInMainHand()))) { spinKnife(p); return; }
        GfWeapon wpn = GfWeapon.of(p.getInventory().getItemInMainHand());
        if (wpn == null || !alive(p)) return;
        PS s = ps(p);
        if (s.reloading == wpn) return;
        setZoom(p, s, wpn, !s.zoomed);
    }

    private final Set<UUID> spinning = new HashSet<>();
    static final int SPIN_FRAMES = 32; // 4 hoch, 24 drehen (2 Umdrehungen), 4 runter

    /** Karambit-Spin (F bzw. "Hand wechseln"): zwei Umdrehungen um den Fingerring, nur Optik. */
    void spinKnife(Player p) {
        if (!spinning.add(p.getUniqueId())) return;
        int slot = p.getInventory().getHeldItemSlot();
        new BukkitRunnable() {
            int t = 0;
            @Override
            public void run() {
                ItemStack it = p.getInventory().getItem(slot);
                boolean stop = !p.isOnline() || p.getInventory().getHeldItemSlot() != slot || it == null || !T_KNIFE.equals(Items.tag(it)) || t >= SPIN_FRAMES;
                if (stop) {
                    if (it != null && T_KNIFE.equals(Items.tag(it))) { GfWeapon.model(it, "gc_gun_karambit" + skin(p) + variant); p.getInventory().setItem(slot, it); }
                    spinning.remove(p.getUniqueId());
                    cancel();
                    return;
                }
                GfWeapon.model(it, "gc_gun_karambit" + skin(p) + variant + "_s" + t);
                p.getInventory().setItem(slot, it);
                // "Wusch" bei jeder Umdrehung, für Umstehende leiser hörbar
                if (t == 4 || t == 16) sfx(p.getLocation(), "gambling:gun.knife", Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, t == 4 ? 1.3f : 1.5f);
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** Zielen/Zoomen (F): engeres Sichtfeld, genauer, langsamer. Scharfschützengewehr mit Zielfernrohr-Einblendung. */
    private void setZoom(Player p, PS s, GfWeapon wpn, boolean on) {
        s.zoomed = on;
        if (!on) p.removePotionEffect(PotionEffectType.SLOWNESS);
        sfxTo(p, "gambling:gun.equip", Sound.ITEM_SPYGLASS_USE, 0.5f, on ? 1.4f : 1.1f);
        Team t = team.get(p.getUniqueId());
        if (t == null) return;
        ItemStack helmet = leather(Material.LEATHER_HELMET, t.color);
        if (on && wpn == GfWeapon.SNIPER && hasPack(p))
            helmet.setData(DataComponentTypes.EQUIPPABLE, io.papermc.paper.datacomponent.item.Equippable.equippable(EquipmentSlot.HEAD)
                    .cameraOverlay(Key.key("gambling:misc/scope")).build());
        p.getInventory().setHelmet(helmet);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvClick(InventoryClickEvent e) {
        if (e.getWhoClicked().getWorld().equals(w) && e.getClickedInventory() == e.getWhoClicked().getInventory()) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent e) {
        if (e.getEntity().getWorld().equals(w)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlock(BlockBreakEvent e) {
        if (e.getBlock().getWorld().equals(w) && !(e.getPlayer().getGameMode() == GameMode.CREATIVE && e.getPlayer().hasPermission("gambling.admin"))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e.getBlock().getWorld().equals(w) && !(e.getPlayer().getGameMode() == GameMode.CREATIVE && e.getPlayer().hasPermission("gambling.admin"))) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        queue.remove(id);
        wish.remove(id);
        e.getPlayer().hideBossBar(bar);
        PS s = ps.get(id);
        if (s != null && s.alive && state == State.RUNNING) {
            if (hasSpike(e.getPlayer()) && !testMode) {
                spikeDrop = w.dropItem(e.getPlayer().getLocation().add(0, 0.5, 0), spikeItem());
                spikeDrop.setGlowing(true);
                spikeDrop.setUnlimitedLifetime(true);
            }
            s.alive = false;
            plugin.getServer().getScheduler().runTask(plugin, this::checkElimination);
        }
    }

    @EventHandler
    public void onLeaveWorld(PlayerChangedWorldEvent e) {
        if (!e.getFrom().equals(w)) return;
        Player p = e.getPlayer();
        p.hideBossBar(bar);
        if (queue.remove(p.getUniqueId())) {
            wish.remove(p.getUniqueId());
            pick.remove(p.getUniqueId());
            locked.remove(p.getUniqueId());
            if (queue.isEmpty()) dmQueued = false;
        }
        p.setAbsorptionAmount(0);
        speed(p, 0);
        clearNametags(p);
        PS s = ps.get(p.getUniqueId());
        if (s != null && state == State.RUNNING) {
            s.alive = false;
            team.remove(p.getUniqueId());
            plugin.getServer().getScheduler().runTask(plugin, this::checkElimination);
        }
        if (p.getGameMode() == GameMode.SPECTATOR) p.setGameMode(GameMode.ADVENTURE);
    }

    /** Nach dem Tod: einem lebenden Teamkollegen zuschauen. */
    private void spectateMate(Player p) {
        if (!p.isOnline() || p.getGameMode() != GameMode.SPECTATOR || !p.getWorld().equals(w)) return;
        Team t = team.get(p.getUniqueId());
        for (var e : team.entrySet()) {
            if (e.getValue() != t || e.getKey().equals(p.getUniqueId())) continue;
            Player m = Bukkit.getPlayer(e.getKey());
            if (m != null && alive(m)) { p.setSpectatorTarget(m); p.sendActionBar(Msg.mm("<gray>Du schaust <white>" + m.getName() + "</white> zu")); return; }
        }
    }

    // ------------------------------------------------------------------ Deathmatch (jeder gegen jeden)

    int dmKills() { return plugin.getConfig().getInt("gunfight.dm-kills", 25); }
    int dmSeconds() { return plugin.getConfig().getInt("gunfight.dm-minutes", 10) * 60; }

    private void startDm() {
        List<Player> players = new ArrayList<>();
        for (UUID id : queue) { Player p = Bukkit.getPlayer(id); if (p != null) players.add(p); }
        queue.clear();
        dmQueued = false;
        if (players.size() < 2) { state = State.WAITING; return; }
        reset();
        chooseMap(null);
        dm = true;
        int i = 0;
        for (Player p : players) {
            team.put(p.getUniqueId(), i++ % 2 == 0 ? Team.ROT : Team.BLAU);
            PS s = ps(p);
            s.credits = MAX_CREDITS;
            s.primary = GfWeapon.GEWEHR;
            s.shield = 50;
            if (plugin.tables() != null && plugin.tables().seated(p)) plugin.tables().handleItem(p, "table_leave");
            p.showBossBar(bar);
        }
        state = State.RUNNING;
        phase = Phase.ROUND;
        round = 1;
        timer = dmSeconds();
        broadcast("<gold><b>DEATHMATCH</b></gold> – jeder gegen jeden, Respawn nach 2 s, alle Waffen gratis (Smaragd). Wer zuerst <yellow>" + dmKills() + " Kills</yellow> hat, gewinnt.");
        for (Player p : players) dmSpawn(p);
    }

    private void dmSpawn(Player p) {
        PS s = ps(p);
        s.alive = true;
        s.dmgBy.clear();
        List<int[]> cand = new ArrayList<>();
        for (char c : new char[]{'a', 'd', '.', 'A', 'B'}) cand.addAll(GfMap.cells(c));
        // Spawn möglichst weit weg von allen anderen
        Location best = null;
        double bestD = -1;
        for (int k = 0; k < 12; k++) {
            int[] c = cand.get(rnd.nextInt(cand.size()));
            Location l = GfMap.center(w, c[0], c[1]);
            double near = 1e9;
            for (Player o : w.getPlayers()) if (o != p && alive(o)) near = Math.min(near, o.getLocation().distanceSquared(l));
            if (near > bestD) { bestD = near; best = l; }
        }
        best.setYaw(rnd.nextFloat() * 360f);
        p.teleport(best);
        s.lastPos = best.clone();
        for (GfWeapon wp : new GfWeapon[]{s.primary, s.secondary}) if (wp != null) s.ammo.put(wp, new int[]{wp.mag, wp.reserve});
        if (s.shield == 0) s.shield = 50;
        prepare(p, s, team.get(p.getUniqueId()));
        p.setNoDamageTicks(40); // kurzer Spawnschutz
    }

    private void dmRespawn(Player p) {
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        p.showTitle(Title.title(Msg.mm("<red><b>AUSGESCHALTET"), Msg.mm("<gray>Respawn in 2 s"), Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(300))));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (dm && state == State.RUNNING && p.isOnline() && p.getWorld().equals(w) && team.containsKey(p.getUniqueId())) dmSpawn(p);
        }, 40L);
    }

    private void dmTick() {
        int online = 0;
        for (UUID id : team.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null && p.getWorld().equals(w)) online++; }
        UUID lead = null;
        int best = -1;
        for (var e : ps.entrySet()) if (team.containsKey(e.getKey()) && e.getValue().kills > best) { best = e.getValue().kills; lead = e.getKey(); }
        String leader = lead == null ? "-" : Bukkit.getOfflinePlayer(lead).getName();
        bar.name(Msg.mm("<gold>Deathmatch</gold> <gray>| Führung: <white>" + leader + " <gold>" + Math.max(0, best) + "</gold>/" + dmKills() + " <gray>| " + clock(timer)));
        bar.progress(Math.max(0f, Math.min(1f, timer / (float) dmSeconds())));
        if (online < 2 || best >= dmKills() || --timer <= 0) endDm(lead);
    }

    private void endDm(UUID winner) {
        if (state != State.RUNNING) return;
        state = State.ENDING;
        long win = plugin.getConfig().getLong("gunfight.dm-win-reward", 300), part = plugin.getConfig().getLong("gunfight.participation", 50);
        List<Map.Entry<UUID, PS>> rank = new ArrayList<>(ps.entrySet());
        rank.sort((a, b) -> b.getValue().kills - a.getValue().kills);
        StringBuilder sb = new StringBuilder("<gold><b>Deathmatch-Ergebnis:</b></gold>");
        for (int i = 0; i < Math.min(5, rank.size()); i++)
            sb.append(" <yellow>").append(i + 1).append(".</yellow> ").append(Bukkit.getOfflinePlayer(rank.get(i).getKey()).getName()).append(" <gray>(").append(rank.get(i).getValue().kills).append(")");
        broadcast(sb.toString());
        for (UUID id : team.keySet()) {
            boolean won = id.equals(winner);
            plugin.economy().deposit(id, won ? win : part);
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.showTitle(Title.title(Msg.mm(won ? "<gold><b>SIEG!" : "<gray><b>Deathmatch vorbei"), Msg.mm("<gold>+" + Msg.money(won ? win : part))));
        }
        if (winner != null) Bukkit.broadcast(Msg.mm(Msg.PREFIX + "<gold>Gunfight-Deathmatch:</gold> <white>" + Bukkit.getOfflinePlayer(winner).getName() + "</white> gewinnt!"));
        dm = false;
        Set<UUID> backDm = new HashSet<>(team.keySet());
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            team.clear();
            ps.clear();
            state = State.WAITING;
            for (Player p : new ArrayList<>(w.getPlayers())) {
                p.hideBossBar(bar);
                p.setGameMode(GameMode.ADVENTURE);
                p.setAbsorptionAmount(0);
                speed(p, 0);
                clearNametags(p);
                for (var e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
                if (backDm.contains(p.getUniqueId())) join(p, null);
                else plugin.travel().toLobby(p);
            }
            team.clear();
            ps.clear();
            clearDrops();
            state = State.WAITING;
        }, 20L * 8);
    }

    private List<String> dmSidebar(Player p) {
        List<String> l = new ArrayList<>();
        l.add("<gold>Deathmatch <dark_gray>• <yellow>" + GfMap.name());
        l.add("<gray>Ziel: <white>" + dmKills() + " Kills <dark_gray>| <white>" + clock(timer));
        l.add(" ");
        List<Map.Entry<UUID, PS>> rank = new ArrayList<>(ps.entrySet());
        rank.removeIf(e -> !team.containsKey(e.getKey()));
        rank.sort((a, b) -> b.getValue().kills - a.getValue().kills);
        for (int i = 0; i < Math.min(8, rank.size()); i++) {
            var e = rank.get(i);
            boolean me = e.getKey().equals(p.getUniqueId());
            l.add((me ? "<yellow>" : "<white>") + (i + 1) + ". " + Bukkit.getOfflinePlayer(e.getKey()).getName() + " <gold>" + e.getValue().kills);
        }
        l.add("  ");
        l.add("<gray>Ort: <yellow>" + GfMap.zone(p.getX(), p.getZ()));
        return l;
    }

    void broadcast(String mini) {
        Set<Player> to = new HashSet<>(w.getPlayers());
        for (UUID id : team.keySet()) { Player p = Bukkit.getPlayer(id); if (p != null) to.add(p); }
        for (Player p : to) Msg.send(p, "<gold>[Gunfight]</gold> " + mini);
    }

    private void broadcastTeam(Team t, String mini) {
        for (var e : team.entrySet()) {
            if (e.getValue() != t) continue;
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) Msg.send(p, "<gold>[Team]</gold> " + mini);
        }
    }

    // ------------------------------------------------------------------ /gf

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String sub = args.length > 0 ? args[0].toLowerCase() : "join";
        switch (sub) {
            case "stats", "tabelle", "score" -> {
                if (state != State.RUNNING && state != State.ENDING || !team.containsKey(p.getUniqueId())) { Msg.send(p, "<gray>Kein laufendes Match."); return true; }
                Team mine = team.get(p.getUniqueId());
                Msg.send(p, "<gold><b>Gunfight-Tabelle</b></gold> " + (dm ? "<gray>(Deathmatch)" : score()) + " <dark_gray>| K/A/T ★" + (dm ? "" : " | Credits (eigenes Team)"));
                List<Map.Entry<UUID, Team>> rows = new ArrayList<>(team.entrySet());
                rows.sort(Comparator.comparing((Map.Entry<UUID, Team> x) -> x.getValue())
                        .thenComparing(x -> -ps.getOrDefault(x.getKey(), new PS()).kills));
                for (var en : rows) {
                    PS st = ps.getOrDefault(en.getKey(), new PS());
                    String name = Bukkit.getOfflinePlayer(en.getKey()).getName();
                    Msg.send(p, (dm ? "<white>" : "<" + en.getValue().mm + ">") + name + " <gray>" + st.kills + "/" + st.assists + "/" + st.deaths
                            + (st.mvps > 0 ? " <gold>★" + st.mvps : "") + (!dm && en.getValue() == mine ? " <gold>" + st.credits + " Credits" : "")
                            + (st.alive ? "" : " <dark_gray>(tot)"));
                }
            }
            case "skins", "skin" -> openSkinMenu(p);
            case "agent", "agenten" -> {
                if (state == State.RUNNING && team.containsKey(p.getUniqueId()) && !testMode) { Msg.send(p, "<red>Im laufenden Match kannst du den Agenten nicht wechseln."); return true; }
                openAgentMenu(p);
            }
            case "maps", "karten" -> {
                Msg.send(p, "<gold><b>Gunfight-Maps</b></gold> <gray>(abstimmen mit /gf vote <map>)");
                for (GfMap.Def d : GfMap.MAPS) {
                    long v = votes.values().stream().filter(x -> x.equals(d.name())).count();
                    Msg.send(p, " <yellow>" + d.name() + "</yellow> <gray>– " + d.desc() + (v > 0 ? " <green>(" + v + " Stimmen)" : "") + (d.name().equals(GfMap.name()) ? " <dark_gray>[zuletzt]" : ""));
                }
            }
            case "vote", "abstimmen" -> {
                GfMap.Def d = args.length > 1 ? GfMap.find(args[1]) : null;
                if (d == null) { Msg.send(p, "<red>Unbekannte Map. <gray>/gf maps"); return true; }
                if (state == State.RUNNING || state == State.ENDING) { Msg.send(p, "<red>Abstimmen geht nur vor dem Match."); return true; }
                votes.put(p.getUniqueId(), d.name());
                Msg.send(p, "Stimme für <yellow>" + d.name() + "</yellow> abgegeben.");
            }
            case "map" -> {
                if (!p.hasPermission("gambling.admin")) { Msg.send(p, "<red>Nur für Admins."); return true; }
                GfMap.Def d = args.length > 1 ? GfMap.find(args[1]) : null;
                if (d == null) { Msg.send(p, "<red>Unbekannte Map. <gray>/gf maps"); return true; }
                forcedMap = d.name();
                Msg.send(p, "Nächstes Match auf <yellow>" + d.name() + "</yellow>.");
            }
            case "dm", "deathmatch" -> {
                if (state == State.RUNNING || state == State.ENDING) { Msg.send(p, "<red>Gerade läuft schon ein Match."); return true; }
                if (!queue.isEmpty() && !dmQueued && !(queue.size() == 1 && queue.contains(p.getUniqueId()))) { Msg.send(p, "<red>Gerade sammeln sich Spieler für normales Gunfight – mach mit <yellow>/gf join</yellow> mit."); return true; }
                dmQueued = true;
                join(p, null);
                Msg.send(p, "<gold>Deathmatch</gold> ist ausgewählt – ein Admin startet mit <yellow>/start</yellow>.");
            }
            case "join", "beitreten" -> {
                if (dmQueued && !queue.isEmpty() && !queue.contains(p.getUniqueId())) { Msg.send(p, "<yellow>Gerade wird ein Deathmatch gesammelt – du bist mit dabei."); }
                Team t = null;
                if (args.length > 1) t = args[1].toLowerCase().startsWith("r") ? Team.ROT : args[1].toLowerCase().startsWith("b") ? Team.BLAU : null;
                join(p, t);
            }
            case "leave", "verlassen" -> {
                wish.remove(p.getUniqueId());
                pick.remove(p.getUniqueId());
                locked.remove(p.getUniqueId());
                if (queue.remove(p.getUniqueId())) { Msg.send(p, "Abgemeldet."); if (queue.isEmpty()) dmQueued = false; }
                if (p.getWorld().equals(w) && !team.containsKey(p.getUniqueId())) { plugin.travel().toLobby(p); return true; }
                else if (p.getWorld().equals(w)) plugin.travel().toLobby(p);
            }
            case "test", "testmodus" -> {
                if (state == State.RUNNING || state == State.ENDING) { Msg.send(p, "<red>Gerade läuft schon ein Match."); return true; }
                if (queue.stream().anyMatch(id -> !id.equals(p.getUniqueId()))) { Msg.send(p, "<red>Es warten schon andere Spieler – spielt lieber zusammen (/gf join)."); return true; }
                startTest(p, args.length > 1 ? args[1] : null);
            }
            case "start" -> {
                if (!p.hasPermission("gambling.admin")) { Msg.send(p, "<red>Nur für Admins."); return true; }
                if (state == State.RUNNING) { Msg.send(p, "<red>Läuft schon."); return true; }
                if (queue.size() < 2) { Msg.send(p, "<red>Mindestens 2 angemeldete Spieler nötig (" + queue.size() + ")."); return true; }
                if (dmQueued || args.length > 1 && args[1].equalsIgnoreCase("dm")) startDm(); else start();
            }
            case "stop" -> {
                if (testMode && team.containsKey(p.getUniqueId())) { endMatch(null); return true; }
                if (!p.hasPermission("gambling.admin")) { Msg.send(p, "<red>Nur für Admins."); return true; }
                if (state != State.RUNNING) { Msg.send(p, "<red>Kein Match aktiv."); return true; }
                broadcast("<red>Das Match wurde von einem Admin beendet.");
                if (dm) endDm(null); else endMatch(null);
            }
            case "zuschauen", "spectate" -> {
                p.teleport(spectator());
                p.setGameMode(GameMode.SPECTATOR);
            }
            case "ausrichtung", "drehen" -> {
                if (!p.hasPermission("gambling.admin") && !(testMode && team.containsKey(p.getUniqueId()))) {
                    Msg.send(p, "<red>Nur für Admins oder im Testmodus (/gf test).");
                    return true;
                }
                int v = (java.util.Arrays.asList(VARIANTS).indexOf(variant) + 1) % 4;
                variant = VARIANTS[v];
                plugin.getConfig().set("gunfight.model-variant", v);
                plugin.saveConfig();
                for (var en : team.entrySet()) {
                    Player o = Bukkit.getPlayer(en.getKey());
                    if (o != null && alive(o)) refreshInventory(o, ps(o), en.getValue());
                }
                Msg.send(p, "Waffen-Ausrichtung <yellow>" + (v + 1) + "/4</yellow>. Zeigt der Lauf jetzt nach vorne? Sonst nochmal <yellow>/gf ausrichtung</yellow>. "
                        + "<gray>(Wird gespeichert und gilt für alle.)");
            }
            default -> Msg.send(p, "<gold><b>Gunfight</b></gold> (Map " + GfMap.name() + "): <yellow>/gf join [rot|blau]</yellow>, <yellow>/gf dm</yellow> Deathmatch, <yellow>/gf test</yellow> alleine üben, <yellow>/gf leave</yellow>, <yellow>/gf zuschauen</yellow>"
                    + (p.hasPermission("gambling.admin") ? " <gray>| Admin: /gf start, /gf stop" : ""));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> l = new ArrayList<>(List.of("join", "dm", "leave", "test", "zuschauen", "ausrichtung", "maps", "vote", "agent", "stats", "skins"));
            if (sender.hasPermission("gambling.admin")) l.addAll(List.of("start", "stop"));
            return l;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("join")) return List.of("rot", "blau");
        if (args.length == 2 && List.of("vote", "map", "test").contains(args[0].toLowerCase())) return GfMap.MAPS.stream().map(GfMap.Def::name).toList();
        return List.of();
    }
}

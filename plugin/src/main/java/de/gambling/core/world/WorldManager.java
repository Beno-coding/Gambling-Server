package de.gambling.core.world;

import de.gambling.core.GamblingCore;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Verwaltet die drei Bereiche:
 *  - lobby   (Void-Welt, gebaut vom Plugin)
 *  - casino  (Void-Welt, gebaut vom Plugin)
 *  - Attack  (die Hauptwelt des Servers inkl. Nether/End – normale Survival-Welt)
 */
public final class WorldManager {

    public static final String LOBBY = "lobby";
    public static final String CASINO = "casino";

    private final GamblingCore plugin;
    private final File file;
    private final YamlConfiguration data;
    private final List<Portal> portals = new ArrayList<>();

    private World lobby, casino, attack;
    private Location attackSpawn;
    private ParkourBuilder.Course parkour;

    public WorldManager(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "worlds.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    public void setup() {
        attack = Bukkit.getWorlds().get(0);
        lobby = createVoid(LOBBY, LobbyBuilder.FLOOR + 1);
        casino = createVoid(CASINO, CasinoBuilder.FLOOR + 1);

        hubRules(lobby, 6000);
        hubRules(casino, 18000);
        attack.setGameRule(GameRules.RESPAWN_RADIUS, 0);

        if (!data.getBoolean("built.lobby") || data.getInt("built.lobby-version", 1) < LobbyBuilder.VERSION) {
            plugin.getLogger().info("Baue Lobby (Version " + LobbyBuilder.VERSION + ")...");
            LobbyBuilder.build(lobby);
            data.set("built.lobby", true);
            data.set("built.lobby-version", LobbyBuilder.VERSION);
        }
        if (!data.getBoolean("built.casino") || data.getInt("built.casino-version", 1) < CasinoBuilder.VERSION) {
            plugin.getLogger().info("Baue Casino (Version " + CasinoBuilder.VERSION + ")...");
            CasinoBuilder.build(casino);
            data.set("built.casino", true);
            data.set("built.casino-version", CasinoBuilder.VERSION);
        }
        attackSpawn = data.getLocation("attack.spawn");
        if (attackSpawn == null || attackSpawn.getWorld() == null) {
            plugin.getLogger().info("Baue Gambling-Attack Spawn...");
            Location ws = attack.getSpawnLocation();
            attackSpawn = AttackSpawnBuilder.build(attack, ws.getBlockX(), ws.getBlockZ());
            data.set("attack.spawn", attackSpawn);
        }
        if (data.getInt("built.parkour-version", 0) < ParkourBuilder.VERSION) {
            plugin.getLogger().info("Baue Parkour...");
            ParkourBuilder.build(lobby);
            data.set("built.parkour-version", ParkourBuilder.VERSION);
        }
        parkour = ParkourBuilder.layout(lobby);
        lobby.setSpawnLocation(LobbyBuilder.spawn(lobby));
        casino.setSpawnLocation(CasinoBuilder.spawn(casino));

        WorldBorder border = attack.getWorldBorder();
        border.setCenter(attackSpawn);
        border.setSize(plugin.getConfig().getDouble("attack.border-size", 8000));

        reloadPortals();
        save();
    }

    public void reloadPortals() {
        portals.clear();
        portals.addAll(LobbyBuilder.portals(LOBBY));
        portals.addAll(CasinoBuilder.portals(CASINO));
        portals.add(new Portal(LOBBY, ParkourBuilder.SX - 1, ParkourBuilder.SY + 1, ParkourBuilder.SZ + 5,
                ParkourBuilder.SX + 1, ParkourBuilder.SY + 4, ParkourBuilder.SZ + 5, Portal.Destination.LOBBY));
        portals.add(AttackSpawnBuilder.portal(attack, attackSpawn));
    }

    public void rebuild(String what) {
        switch (what) {
            case "lobby" -> LobbyBuilder.build(lobby);
            case "casino" -> CasinoBuilder.build(casino);
            case "parkour" -> ParkourBuilder.build(lobby);
            case "attack" -> {
                attackSpawn = AttackSpawnBuilder.build(attack, attackSpawn.getBlockX(), attackSpawn.getBlockZ() - 2);
                data.set("attack.spawn", attackSpawn);
                attack.getWorldBorder().setCenter(attackSpawn);
            }
            default -> throw new IllegalArgumentException(what);
        }
        reloadPortals();
        save();
    }

    public void setAttackSpawn(Location l) {
        attackSpawn = AttackSpawnBuilder.build(attack, l.getBlockX(), l.getBlockZ());
        data.set("attack.spawn", attackSpawn);
        attack.getWorldBorder().setCenter(attackSpawn);
        reloadPortals();
        save();
    }

    private World createVoid(String name, int spawnY) {
        World w = Bukkit.getWorld(name);
        if (w != null) return w;
        WorldCreator wc = new WorldCreator(name)
                .generator(new VoidGenerator(spawnY))
                .environment(World.Environment.NORMAL)
                .generateStructures(false);
        w = wc.createWorld();
        if (w == null) throw new IllegalStateException("Welt konnte nicht erstellt werden: " + name);
        return w;
    }

    private void hubRules(World w, long time) {
        w.setGameRule(GameRules.ADVANCE_TIME, false);
        w.setGameRule(GameRules.ADVANCE_WEATHER, false);
        w.setGameRule(GameRules.SPAWN_MOBS, false);
        w.setGameRule(GameRules.SPAWN_MONSTERS, false);
        w.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        w.setGameRule(GameRules.SPAWN_PATROLS, false);
        w.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        w.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        w.setGameRule(GameRules.MOB_GRIEFING, false);
        w.setGameRule(GameRules.KEEP_INVENTORY, true);
        w.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        w.setGameRule(GameRules.FALL_DAMAGE, false);
        w.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);
        w.setDifficulty(Difficulty.PEACEFUL);
        w.setTime(time);
        w.setStorm(false);
        w.setThundering(false);
        w.setAutoSave(true);
    }

    private void save() {
        try {
            plugin.getDataFolder().mkdirs();
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("worlds.yml: " + e.getMessage());
        }
    }

    public List<Portal> portals() { return portals; }
    public ParkourBuilder.Course parkourCourse() { return parkour; }
    public World lobby() { return lobby; }
    public World casino() { return casino; }
    public World attack() { return attack; }
    public Location attackSpawn() { return attackSpawn.clone(); }
    public Location lobbySpawn() { return LobbyBuilder.spawn(lobby); }
    public Location casinoSpawn() { return CasinoBuilder.spawn(casino); }

    public boolean isHub(World w) {
        return w != null && (w.equals(lobby) || w.equals(casino));
    }

    /** Hauptwelt + zugehöriger Nether/End. */
    public boolean isAttack(World w) {
        if (w == null) return false;
        String n = w.getName();
        String main = attack.getName();
        return n.equals(main) || n.equals(main + "_nether") || n.equals(main + "_the_end");
    }
}

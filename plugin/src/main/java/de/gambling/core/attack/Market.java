package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Keys;
import de.gambling.core.util.Msg;
import de.gambling.core.world.Canvas;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Shop-Viertel: 8 Marktstände im Kreis um den Gambling-Attack-Spawn. Ein Stand wird mit /stand mieten übernommen;
 * darin darf der Mieter trotz Spawnschutz bauen (z.B. Kisten-Shops).
 */
public final class Market implements CommandExecutor {

    public static final int VERSION = 1;
    static final int COUNT = 8, DIST = 15, HALF = 2, HEIGHT = 5;
    static final Material[] ROOF = {Material.RED_WOOL, Material.YELLOW_WOOL, Material.LIME_WOOL, Material.LIGHT_BLUE_WOOL,
            Material.ORANGE_WOOL, Material.MAGENTA_WOOL, Material.CYAN_WOOL, Material.PINK_WOOL};

    public record Stall(int id, Location base) {
        public boolean contains(Location l) {
            return l.getWorld().equals(base.getWorld())
                    && Math.abs(l.getBlockX() - base.getBlockX()) <= HALF && Math.abs(l.getBlockZ() - base.getBlockZ()) <= HALF
                    && l.getBlockY() > base.getBlockY() && l.getBlockY() < base.getBlockY() + HEIGHT;
        }
    }

    private final GamblingCore plugin;
    private final File file;
    private final List<Stall> stalls = new ArrayList<>();
    private final Map<Integer, UUID> owner = new HashMap<>();
    private final Map<Integer, TextDisplay> labels = new HashMap<>();

    public Market(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "market.yml");
    }

    /** Lädt die Stände; baut sie, falls neu (oder Version erhöht). */
    public void setup() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        World w = plugin.worlds().attack();
        if (y.getInt("version", 0) < VERSION || !y.contains("stalls")) {
            plugin.getLogger().info("Baue Shop-Viertel...");
            build(w, plugin.worlds().attackSpawn());
            y.set("version", VERSION);
            List<String> l = new ArrayList<>();
            for (Stall s : stalls) l.add(s.base().getBlockX() + "," + s.base().getBlockY() + "," + s.base().getBlockZ());
            y.set("stalls", l);
            save(y);
        } else {
            int i = 0;
            for (String s : y.getStringList("stalls")) {
                String[] p = s.split(",");
                stalls.add(new Stall(++i, new Location(w, Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]))));
            }
        }
        var o = y.getConfigurationSection("owners");
        if (o != null) for (String k : o.getKeys(false)) owner.put(Integer.parseInt(k), UUID.fromString(o.getString(k)));
        for (Stall s : stalls) label(s);
    }

    private void save(YamlConfiguration y) {
        y.set("owners", null);
        for (var e : owner.entrySet()) y.set("owners." + e.getKey(), e.getValue().toString());
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("market.yml: " + e.getMessage());
        }
    }

    private void save() {
        save(YamlConfiguration.loadConfiguration(file));
    }

    private void build(World w, Location spawn) {
        Canvas c = new Canvas(w);
        stalls.clear();
        int cx = spawn.getBlockX(), cz = spawn.getBlockZ() - 2;
        for (int i = 0; i < COUNT; i++) {
            double a = Math.toRadians(i * 360.0 / COUNT + 22.5); // nicht genau Norden: dort ist das Portal
            int x = cx + (int) Math.round(Math.sin(a) * DIST), z = cz - (int) Math.round(Math.cos(a) * DIST);
            int ground = w.getHighestBlockYAt(x, z, HeightMap.OCEAN_FLOOR);
            int y = Math.max(ground, w.getSeaLevel());
            for (int dx = -HALF; dx <= HALF; dx++)
                for (int dz = -HALF; dz <= HALF; dz++) {
                    for (int fy = y - 1; fy > y - 30; fy--) {
                        Material m = c.get(x + dx, fy, z + dz);
                        if (m.isSolid()) break;
                        c.set(x + dx, fy, z + dz, Material.STONE_BRICKS);
                    }
                    c.set(x + dx, y, z + dz, (Math.abs(dx) == HALF || Math.abs(dz) == HALF) ? Material.STRIPPED_SPRUCE_LOG : Material.SPRUCE_PLANKS);
                    for (int ay = y + 1; ay < y + HEIGHT; ay++) c.set(x + dx, ay, z + dz, Material.AIR);
                    c.set(x + dx, y + HEIGHT, z + dz, ROOF[i]);
                }
            for (int[] o : new int[][]{{-HALF, -HALF}, {HALF, -HALF}, {-HALF, HALF}, {HALF, HALF}})
                c.fill(x + o[0], y + 1, z + o[1], x + o[0], y + HEIGHT - 1, z + o[1], "minecraft:spruce_fence");
            c.set(x, y + HEIGHT - 1, z, "minecraft:lantern[hanging=true]");
            stalls.add(new Stall(i + 1, new Location(w, x, y, z)));
        }
        for (var e : w.getNearbyEntities(spawn, DIST + 6, 40, DIST + 6))
            if (e.getScoreboardTags().contains("gc_market")) e.remove();
    }

    private void label(Stall s) {
        TextDisplay old = labels.remove(s.id());
        if (old != null) old.remove();
        UUID o = owner.get(s.id());
        String text = o == null ? "<green><b>Marktstand #" + s.id() + "</b>\n<gray>Frei – /stand mieten" :
                "<gold><b>" + plugin.economy().name(o) + "s Stand</b>\n<gray>Marktstand #" + s.id();
        Location l = s.base().clone().add(0.5, HEIGHT + 1.4, 0.5);
        for (var e : l.getWorld().getNearbyEntities(l, 1, 1, 1)) if (e.getScoreboardTags().contains("gc_market")) e.remove();
        TextDisplay td = l.getWorld().spawn(l, TextDisplay.class, t -> {
            t.text(Msg.mm(text));
            t.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            t.setPersistent(true);
            t.addScoreboardTag("gc_market");
            t.addScoreboardTag(Keys.BUILD_TAG);
        });
        labels.put(s.id(), td);
    }

    public Stall at(Location l) {
        for (Stall s : stalls) if (s.contains(l)) return s;
        return null;
    }

    /** Darf der Spieler hier trotz Spawnschutz bauen? */
    public boolean canBuild(Player p, Location l) {
        Stall s = at(l);
        if (s == null) return false;
        UUID o = owner.get(s.id());
        return o != null && (o.equals(p.getUniqueId()) || (plugin.teams() != null && plugin.teams().sameTeam(o, p.getUniqueId())));
    }

    private Stall ownedBy(UUID id) {
        for (var e : owner.entrySet()) if (e.getValue().equals(id)) return stalls.get(e.getKey() - 1);
        return null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        Stall here = at(p.getLocation().clone().add(0, 0.1, 0));
        switch (sub) {
            case "mieten", "rent" -> {
                if (ownedBy(p.getUniqueId()) != null) { Msg.send(p, "<red>Du hast schon einen Stand (#" + ownedBy(p.getUniqueId()).id() + ")."); return true; }
                if (here == null) { Msg.send(p, "<red>Stell dich in einen freien Marktstand am Spawn."); return true; }
                if (owner.containsKey(here.id())) { Msg.send(p, "<red>Dieser Stand ist schon vermietet."); return true; }
                long price = plugin.getConfig().getLong("market.price", 500);
                if (!plugin.economy().withdraw(p.getUniqueId(), price)) { Msg.send(p, "<red>Ein Stand kostet " + Msg.money(price) + "."); return true; }
                owner.put(here.id(), p.getUniqueId());
                save();
                label(here);
                Msg.send(p, "<green>Marktstand #" + here.id() + " gehört jetzt dir!</green> Bau darin Kisten-Shops (Schild <yellow>[Shop]</yellow>).");
            }
            case "aufgeben", "leave" -> {
                Stall s = ownedBy(p.getUniqueId());
                if (s == null) { Msg.send(p, "<red>Du hast keinen Stand."); return true; }
                owner.remove(s.id());
                save();
                label(s);
                Msg.send(p, "Stand #" + s.id() + " aufgegeben.");
            }
            default -> {
                Stall s = ownedBy(p.getUniqueId());
                Msg.send(p, "<gold><b>Shop-Viertel</b></gold> <gray>– 8 Marktstände rund um den Gambling-Attack-Spawn");
                Msg.send(p, "<yellow>/stand mieten</yellow> (im freien Stand stehen, " + Msg.money(plugin.getConfig().getLong("market.price", 500)) + "), <yellow>/stand aufgeben</yellow>");
                Msg.send(p, s == null ? "Du hast noch keinen Stand." : "Dein Stand: #" + s.id());
            }
        }
        return true;
    }
}

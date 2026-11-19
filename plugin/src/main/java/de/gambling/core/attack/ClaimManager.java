package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Chunk-Grundstücke in der Gambling-Attack-Welt. /claim, /unclaim, /trust, /untrust, /claims.
 * Fremde dürfen in fremden Grundstücken nicht bauen, abbauen, Kisten öffnen, Tiere schlagen usw.
 */
public final class ClaimManager implements Listener, CommandExecutor, TabCompleter {

    private final GamblingCore plugin;
    private final File file;
    /** "welt;cx;cz" -> Besitzer */
    private final Map<String, UUID> claims = new HashMap<>();
    /** Besitzer -> vertraute Spieler (gilt für alle seine Grundstücke) */
    private final Map<UUID, Set<UUID>> trusted = new HashMap<>();
    private final Map<UUID, String> lastClaimShown = new HashMap<>();

    public ClaimManager(GamblingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "claims.yml");
        load();
    }

    // ------------------------------------------------------------------ Daten

    static String key(Chunk c) {
        return c.getWorld().getName() + ";" + c.getX() + ";" + c.getZ();
    }

    static String key(Location l) {
        return l.getWorld().getName() + ";" + (l.getBlockX() >> 4) + ";" + (l.getBlockZ() >> 4);
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection c = y.getConfigurationSection("claims");
        if (c != null) for (String k : c.getKeys(false)) claims.put(k, UUID.fromString(c.getString(k)));
        ConfigurationSection t = y.getConfigurationSection("trusted");
        if (t != null) for (String k : t.getKeys(false)) {
            Set<UUID> s = new HashSet<>();
            for (String id : t.getStringList(k)) s.add(UUID.fromString(id));
            trusted.put(UUID.fromString(k), s);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : claims.entrySet()) y.set("claims." + e.getKey(), e.getValue().toString());
        for (var e : trusted.entrySet()) {
            List<String> l = new ArrayList<>();
            for (UUID id : e.getValue()) l.add(id.toString());
            y.set("trusted." + e.getKey(), l);
        }
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("claims.yml: " + ex.getMessage());
        }
    }

    public UUID owner(Location l) {
        return claims.get(key(l));
    }

    public int count(UUID owner) {
        int n = 0;
        for (UUID u : claims.values()) if (u.equals(owner)) n++;
        return n;
    }

    /** Darf der Spieler hier bauen/interagieren? */
    public boolean canBuild(Player p, Location l) {
        if (!plugin.worlds().isAttack(l.getWorld())) return true;
        UUID o = claims.get(key(l));
        if (o == null || o.equals(p.getUniqueId())) return true;
        if (plugin.teams() != null && plugin.teams().sameTeam(o, p.getUniqueId())) return true;
        if (p.hasPermission("gambling.admin") && p.isSneaking() && p.getGameMode() == org.bukkit.GameMode.CREATIVE) return true;
        return trusted.getOrDefault(o, Set.of()).contains(p.getUniqueId());
    }

    private boolean deny(Player p, Location l) {
        if (canBuild(p, l)) return false;
        UUID o = owner(l);
        p.sendActionBar(Msg.mm("<red>Grundstück von <yellow>" + plugin.economy().name(o) + "</yellow> – geschützt"));
        return true;
    }

    // ------------------------------------------------------------------ Befehle

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String cmd = command.getName();
        if (!plugin.worlds().isAttack(p.getWorld()) && !cmd.equals("claims")) {
            Msg.send(p, "<red>Grundstücke gibt es nur in der Gambling-Attack Welt.");
            return true;
        }
        switch (cmd) {
            case "claim" -> claim(p);
            case "unclaim" -> {
                String k = key(p.getLocation());
                if (!p.getUniqueId().equals(claims.get(k)) && !p.hasPermission("gambling.admin")) {
                    Msg.send(p, "<red>Das ist nicht dein Grundstück.");
                    return true;
                }
                claims.remove(k);
                save();
                Msg.send(p, "Grundstück freigegeben.");
            }
            case "trust", "untrust" -> {
                if (args.length < 1) { Msg.send(p, "<red>/" + cmd + " <spieler>"); return true; }
                UUID t = resolve(args[0]);
                if (t == null) { Msg.send(p, "<red>Spieler unbekannt."); return true; }
                Set<UUID> s = trusted.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());
                if (cmd.equals("trust")) s.add(t); else s.remove(t);
                save();
                Msg.send(p, "<yellow>" + args[0] + "</yellow> darf jetzt " + (cmd.equals("trust") ? "<green>auf all deinen Grundstücken bauen" : "<red>nicht mehr bauen") + ".");
            }
            case "claims" -> {
                List<String> mine = new ArrayList<>();
                for (var e : claims.entrySet()) if (e.getValue().equals(p.getUniqueId())) {
                    String[] parts = e.getKey().split(";");
                    mine.add("x " + (Integer.parseInt(parts[1]) * 16 + 8) + ", z " + (Integer.parseInt(parts[2]) * 16 + 8));
                }
                Msg.send(p, "Deine Grundstücke (" + mine.size() + "/" + max() + "): <white>" + (mine.isEmpty() ? "keine" : String.join(" | ", mine)));
                Set<UUID> t = trusted.getOrDefault(p.getUniqueId(), Set.of());
                List<String> names = new ArrayList<>();
                for (UUID id : t) names.add(plugin.economy().name(id));
                Msg.send(p, "Vertraut: <white>" + (names.isEmpty() ? "niemand" : String.join(", ", names)));
            }
            default -> { return false; }
        }
        return true;
    }

    private int max() { return plugin.getConfig().getInt("claims.max", 16); }

    private void claim(Player p) {
        String k = key(p.getLocation());
        UUID o = claims.get(k);
        if (o != null) {
            Msg.send(p, o.equals(p.getUniqueId()) ? "Das gehört dir schon." : "<red>Gehört bereits <yellow>" + plugin.economy().name(o) + "</yellow>.");
            return;
        }
        Location s = plugin.worlds().attackSpawn();
        double r = plugin.getConfig().getDouble("attack.spawn-protection-radius", 24) + 16;
        if (p.getWorld().equals(s.getWorld()) && p.getLocation().distanceSquared(s) < r * r) {
            Msg.send(p, "<red>Zu nah am Spawn.");
            return;
        }
        int have = count(p.getUniqueId());
        if (have >= max()) {
            Msg.send(p, "<red>Du hast schon " + have + " Grundstücke (Maximum " + max() + ").");
            return;
        }
        long free = plugin.getConfig().getLong("claims.free", 4);
        long price = have < free ? 0 : plugin.getConfig().getLong("claims.price", 250);
        if (price > 0 && !plugin.economy().withdraw(p.getUniqueId(), price)) {
            Msg.send(p, "<red>Ein weiteres Grundstück kostet " + Msg.money(price) + ".");
            return;
        }
        claims.put(k, p.getUniqueId());
        save();
        Msg.send(p, "<green>Grundstück gesichert!</green> (16x16 Blöcke, " + (have + 1) + "/" + max() + ")" + (price > 0 ? " Kosten: " + Msg.money(price) : " <gray>– kostenlos"));
        showBorder(p, p.getLocation().getChunk());
    }

    private UUID resolve(String name) {
        Player o = Bukkit.getPlayerExact(name);
        return o != null ? o.getUniqueId() : plugin.economy().findByName(name);
    }

    private void showBorder(Player p, Chunk c) {
        World w = c.getWorld();
        int bx = c.getX() << 4, bz = c.getZ() << 4;
        double y = p.getLocation().getY() + 0.5;
        for (int i = 0; i <= 16; i++) {
            for (double[] pt : new double[][]{{bx + i, bz}, {bx + i, bz + 16}, {bx, bz + i}, {bx + 16, bz + i}}) {
                p.spawnParticle(Particle.HAPPY_VILLAGER, pt[0], y, pt[1], 1, 0, 0.3, 0, 0);
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1 && (command.getName().equals("trust") || command.getName().equals("untrust")))
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase().startsWith(args[0].toLowerCase())) out.add(p.getName());
        return out;
    }

    // ------------------------------------------------------------------ Schutz

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucket(PlayerBucketFillEvent e) {
        if (deny(e.getPlayer(), e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null) return;
        // Shop-Schilder dürfen alle benutzen (ShopListener kümmert sich darum)
        if (b.getState() instanceof org.bukkit.block.Sign && ShopListener.isShop(b)) return;
        boolean sensitive = e.getAction() == org.bukkit.event.block.Action.PHYSICAL
                || b.getState() instanceof Container
                || b.getType().name().endsWith("_DOOR") || b.getType().name().endsWith("_TRAPDOOR") || b.getType().name().endsWith("_GATE")
                || b.getType().name().endsWith("_BUTTON") || b.getType() == org.bukkit.Material.LEVER
                || b.getType().name().contains("BED") || b.getType() == org.bukkit.Material.REPEATER || b.getType() == org.bukkit.Material.COMPARATOR
                || (e.getItem() != null && e.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK);
        if (sensitive && deny(e.getPlayer(), b.getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (t instanceof Player || t instanceof Villager) return;
        if (deny(e.getPlayer(), t.getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Player p = e.getDamager() instanceof Player d ? d
                : (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s) ? s : null;
        if (p == null || e.getEntity() instanceof Player || e.getEntity() instanceof Monster) return;
        if (deny(p, e.getEntity().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHanging(HangingBreakByEntityEvent e) {
        if (e.getRemover() instanceof Player p && deny(p, e.getEntity().getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> claims.containsKey(key(b.getLocation())));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent e) {
        UUID from = owner(e.getBlock().getLocation());
        for (Block b : e.getBlocks()) {
            UUID to = owner(b.getRelative(e.getDirection()).getLocation());
            if (to != null && !to.equals(from)) { e.setCancelled(true); return; }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        UUID to = owner(e.getToBlock().getLocation());
        if (to != null && !to.equals(owner(e.getBlock().getLocation()))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (owner(e.getBlock().getLocation()) != null) e.setCancelled(true);
    }

    /** Beim Betreten eines Grundstücks kurz anzeigen, wem es gehört. */
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (e.getFrom().getChunk() == e.getTo().getChunk()) return;
        if (!plugin.worlds().isAttack(e.getTo().getWorld())) return;
        UUID o = owner(e.getTo());
        String now = o == null ? "" : o.toString();
        String before = lastClaimShown.getOrDefault(e.getPlayer().getUniqueId(), "");
        if (now.equals(before)) return;
        lastClaimShown.put(e.getPlayer().getUniqueId(), now);
        e.getPlayer().sendActionBar(Msg.mm(o == null ? "<gray>Wildnis" : "<gold>Grundstück von <yellow>" + plugin.economy().name(o)));
    }
}

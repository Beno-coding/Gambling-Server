package de.gambling.core.lobby;

import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

/**
 * Gunfight-Agenten (eigene Figuren): jede mit einer kaufbaren Fähigkeit (Slot 4), einer Signatur-Fähigkeit
 * (gratis jede Runde, Slot 5) und einer Ultimate (Slot 7, lädt durch Kills, Tode, Bombe legen/entschärfen).
 */
final class GfAgents {

    enum Role {
        SMOKER("Smoker", "gray"), ANGREIFER("Angreifer", "red"), AUFKLAERER("Aufklärer", "green"), WAECHTER("Wächter", "aqua");
        final String label, mm;
        Role(String label, String mm) { this.label = label; this.mm = mm; }
    }

    enum Agent {
        NEBEL("Nebel", Role.SMOKER, Material.GRAY_DYE, 7,
                new Ab("Rauchkapsel", "Werfen: 15 s Rauchwolke", Material.GUNPOWDER, 2, 100),
                new Ab("Fernnebel", "2 Rauchwolken pro Runde, genau dort, wo du hinschaust (Vorschau-Kreis)", Material.FIREWORK_STAR, 2, 0),
                new Ab("Nebelbank", "Fünf große Rauchwolken in einer Linie (25 s)", Material.BLACK_CANDLE, 1, 0)),
        FUNKE("Funke", Role.ANGREIFER, Material.BLAZE_POWDER, 6,
                new Ab("Blitzladung", "Werfen: blendet alle, die hinschauen", Material.GLOWSTONE_DUST, 2, 150),
                new Ab("Schub", "Blitzschneller Sprung nach vorne", Material.FEATHER, 1, 0),
                new Ab("Adrenalin", "12 s schneller, treffsicher, sofort nachladen", Material.NETHER_STAR, 1, 0)),
        ECHO("Echo", Role.AUFKLAERER, Material.ECHO_SHARD, 7,
                new Ab("Schockpfeil", "Werfen: kleine Explosion (bis 55 Schaden)", Material.PRISMARINE_SHARD, 1, 200),
                new Ab("Ortungsimpuls", "Werfen: zeigt Gegner im Umkreis (14 Blöcke)", Material.AMETHYST_SHARD, 1, 0),
                new Ab("Weitsicht", "Alle Gegner leuchten 5 s auf", Material.ENDER_EYE, 1, 0)),
        BOLLWERK("Bollwerk", Role.WAECHTER, Material.SHIELD, 7,
                new Ab("Stolperdraht", "Falle, wo du hinschaust: verlangsamt + markiert", Material.TRIPWIRE_HOOK, 1, 200),
                new Ab("Schildwand", "Kugelfeste Glaswand vor dir (15 s)", Material.LIGHT_GRAY_STAINED_GLASS, 1, 0),
                new Ab("Sperrzone", "10 s: Gegner im Umkreis werden langsam und markiert", Material.IRON_BARS, 1, 0)),
        GLUT("Glut", Role.SMOKER, Material.MAGMA_CREAM, 7,
                new Ab("Brandflasche", "Werfen: 7 s Feuerfläche", Material.BLAZE_ROD, 1, 250),
                new Ab("Feuerwall", "Brennende Rauchwand nach vorne (8 s) – blockiert Sicht", Material.CAMPFIRE, 1, 0),
                new Ab("Inferno", "Riesige Feuerfläche, wo du hinschaust", Material.FIRE_CHARGE, 1, 0)),
        LUMEN("Lumen", Role.WAECHTER, Material.GLOW_BERRIES, 8,
                new Ab("Heilwelle", "Heilt dich und den nächsten Teamkollegen (+40)", Material.GLISTERING_MELON_SLICE, 1, 150),
                new Ab("Schutzschild", "+25 Schild für dich und Teamkollegen in der Nähe", Material.PRISMARINE_CRYSTALS, 1, 0),
                new Ab("Wiedergeburt", "Holt den zuletzt gefallenen Teamkollegen zurück", Material.TOTEM_OF_UNDYING, 1, 0));

        final String label;
        final Role role;
        final Material icon;
        final int ultCost;
        final Ab buy, sig, ult;

        Agent(String label, Role role, Material icon, int ultCost, Ab buy, Ab sig, Ab ult) {
            this.label = label;
            this.role = role;
            this.icon = icon;
            this.ultCost = ultCost;
            this.buy = buy;
            this.sig = sig;
            this.ult = ult;
        }

        Ab ab(int slot) { return slot == 1 ? buy : slot == 2 ? sig : ult; }
    }

    record Ab(String name, String desc, Material icon, int max, int price) {}

    static final String T_AB = "gf_ab:";

    private final Gunfight gf;
    /** Stolperdrähte: Ort -> Besitzer. */
    private final Map<Location, UUID> traps = new HashMap<>();
    private final List<Location> wallBlocks = new ArrayList<>();
    private final Random rnd = new Random();

    GfAgents(Gunfight gf) { this.gf = gf; }

    static ItemStack item(Agent a, int slot, int count, boolean ready) {
        Ab ab = a.ab(slot);
        String kind = slot == 1 ? "Kaufbar (" + ab.price() + " Credits)" : slot == 2 ? "Signatur – gratis jede Runde" : "Ultimate – " + a.ultCost + " Punkte";
        ItemStack it = Items.tagged(Items.of(ab.icon(), Math.max(1, count), (slot == 3 ? "<light_purple>" : "<aqua>") + "<b>" + ab.name() + "</b>",
                ab.desc(), "<dark_gray>" + kind, ready ? "<yellow>Rechtsklick = einsetzen" : "<red>Noch nicht bereit"), T_AB + slot);
        if (slot == 3 && ready) Items.glow(it);
        return it;
    }

    static int slotOf(ItemStack it) {
        String t = Items.tag(it);
        if (t == null || !t.startsWith(T_AB)) return 0;
        return t.charAt(T_AB.length()) - '0';
    }

    /** Fähigkeit benutzen. */
    void use(Player p, Gunfight.PS s, int slot) {
        Agent a = s.agent;
        if (a == null || !gf.alive(p)) return;
        if (gf.phase == Gunfight.Phase.BUY && !gf.testMode) { p.sendActionBar(Msg.mm("<yellow>Fähigkeiten gehen erst nach der Kaufphase.")); return; }
        if (slot == 1 && s.ab1 <= 0 || slot == 2 && s.ab2 <= 0) { p.sendActionBar(Msg.mm("<red>Keine Ladung mehr.")); return; }
        if (slot == 3 && s.ult < a.ultCost && !gf.testMode) { p.sendActionBar(Msg.mm("<red>Ultimate noch nicht bereit (" + s.ult + "/" + a.ultCost + ")")); return; }
        boolean done = switch (a) {
            case NEBEL -> slot == 1 ? throwNade(p, Gunfight.T_SMOKE) : slot == 2 ? remoteSmoke(p) : smokeLine(p);
            case FUNKE -> slot == 1 ? throwNade(p, Gunfight.T_FLASH) : slot == 2 ? dash(p) : adrenaline(p, s);
            case ECHO -> slot == 1 ? throwNade(p, Gunfight.T_SHOCK) : slot == 2 ? throwNade(p, Gunfight.T_RECON) : revealAll(p);
            case BOLLWERK -> slot == 1 ? tripwire(p) : slot == 2 ? wall(p) : lockdown(p);
            case GLUT -> slot == 1 ? throwNade(p, Gunfight.T_MOLLY) : slot == 2 ? fireWall(p) : inferno(p);
            case LUMEN -> slot == 1 ? heal(p) : slot == 2 ? shieldUp(p) : revive(p);
        };
        if (!done) return;
        if (slot == 1) s.ab1--;
        else if (slot == 2) s.ab2--;
        else s.ult = 0;
        if (gf.testMode) {
            // Testmodus: Ladungen kommen nach 3 s zurück
            gf.plugin.getServer().getScheduler().runTaskLater(gf.plugin, () -> {
                s.ab1 = Math.max(s.ab1, a.buy.max());
                s.ab2 = Math.max(s.ab2, 1);
                s.ult = a.ultCost;
                if (p.isOnline() && gf.alive(p)) gf.refreshAbilities(p, s);
            }, 60L);
        }
        gf.refreshAbilities(p, s);
        gf.sfx(p.getLocation(), "gambling:gun.equip", Sound.BLOCK_BEACON_ACTIVATE, 1f, slot == 3 ? 0.6f : 1.6f);
        if (slot == 3) gf.broadcast("<light_purple>" + p.getName() + "</light_purple> <gray>setzt</gray> <light_purple><b>" + a.ult.name() + "</b></light_purple> <gray>ein!");
    }

    // ------------------------------------------------------------------ Hilfen

    private boolean throwNade(Player p, String tag) {
        Snowball sb = p.launchProjectile(Snowball.class, p.getLocation().getDirection().multiply(1.3));
        ItemStack it = Items.tagged(new ItemStack(Material.SNOWBALL), tag);
        sb.setItem(it);
        return true;
    }

    private Location lookTarget(Player p, double range) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = gf.w.rayTraceBlocks(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true);
        Location l = r == null ? eye.clone().add(eye.getDirection().multiply(range)) : r.getHitPosition().toLocation(gf.w);
        // auf den Boden setzen
        for (int i = 0; i < 12 && l.getBlock().getRelative(0, -1, 0).getType().isAir() && l.getY() > Gunfight.FLOOR + 1; i++) l.add(0, -1, 0);
        if (r != null && r.getHitBlockFace() != null) l.add(r.getHitBlockFace().getDirection().multiply(0.6));
        return l;
    }

    private List<Player> enemies(Player p) {
        List<Player> l = new ArrayList<>();
        for (Player o : gf.w.getPlayers()) if (o != p && gf.isTarget(o, p)) l.add(o);
        return l;
    }

    private List<Player> mates(Player p, double r) {
        List<Player> l = new ArrayList<>();
        for (Player o : gf.w.getPlayers())
            if (gf.alive(o) && gf.team.get(o.getUniqueId()) == gf.team.get(p.getUniqueId()) && o.getLocation().distanceSquared(p.getLocation()) <= r * r) l.add(o);
        return l;
    }

    static void reveal(Player o, int ticks) {
        o.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, ticks, 0, false, false, false));
    }

    // ------------------------------------------------------------------ Nebel

    private boolean remoteSmoke(Player p) {
        gf.smoke(lookTarget(p, 50));
        return true;
    }

    private boolean smokeLine(Player p) {
        Vector d = p.getLocation().getDirection().setY(0).normalize();
        Location base = p.getLocation();
        for (int i = 0; i < 5; i++) {
            Location l = base.clone().add(d.clone().multiply(6 + i * 6));
            for (int k = 0; k < 8 && !l.getBlock().getType().isAir(); k++) l.add(0, 1, 0);
            gf.smoke(l, 5.0, 500, 0xB8BBC6);
        }
        return true;
    }

    // ------------------------------------------------------------------ Funke

    private boolean dash(Player p) {
        Vector v = p.getLocation().getDirection().setY(0).normalize().multiply(1.9).setY(0.25);
        p.setVelocity(v);
        p.setFallDistance(0);
        gf.w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.5, 0), 20, 0.3, 0.2, 0.3, 0.05);
        gf.w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1.2f, 1.3f);
        return true;
    }

    private boolean adrenaline(Player p, Gunfight.PS s) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 240, 1, false, false, true));
        s.adrenalineUntil = System.currentTimeMillis() + 12_000;
        for (var e : s.ammo.entrySet()) e.getValue()[0] = e.getKey().mag;
        s.reloading = null;
        return true;
    }

    // ------------------------------------------------------------------ Echo

    void reconPulse(Location at, Player by) {
        gf.w.playSound(at, Sound.BLOCK_SCULK_SENSOR_CLICKING, 2f, 0.8f);
        for (int pulse = 0; pulse < 2; pulse++) {
            gf.plugin.getServer().getScheduler().runTaskLater(gf.plugin, () -> {
                gf.w.spawnParticle(Particle.SONIC_BOOM, at, 1);
                for (Player o : by == null ? gf.w.getPlayers() : enemies(by))
                    if (o.getLocation().distanceSquared(at) <= 14 * 14) {
                        reveal(o, 80);
                        if (by != null) by.sendActionBar(Msg.mm("<green>Gegner entdeckt: <white>" + o.getName()));
                    }
            }, pulse * 30L);
        }
    }

    private boolean revealAll(Player p) {
        for (Player o : enemies(p)) reveal(o, 100);
        gf.w.playSound(p.getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, 1f, 1.4f);
        return true;
    }

    // ------------------------------------------------------------------ Bollwerk

    private boolean tripwire(Player p) {
        Location l = lookTarget(p, 10).getBlock().getLocation();
        if (l.distanceSquared(p.getLocation()) > 12 * 12) { p.sendActionBar(Msg.mm("<red>Zu weit weg.")); return false; }
        Block b = l.getBlock();
        if (!b.getType().isAir()) { p.sendActionBar(Msg.mm("<red>Hier geht keine Falle.")); return false; }
        b.setType(Material.TRIPWIRE, false);
        traps.put(l, p.getUniqueId());
        gf.w.playSound(l, Sound.BLOCK_TRIPWIRE_ATTACH, 1f, 1f);
        return true;
    }

    private int t;

    /** Jeden Tick: Ziel-Vorschau für Smoker, Fallen prüfen. */
    void tick() {
        if (++t % 4 == 0) for (Player p : gf.w.getPlayers()) {
            if (!gf.alive(p)) continue;
            Gunfight.PS s = gf.ps(p);
            if (s.agent == null) continue;
            int slot = slotOf(p.getInventory().getItemInMainHand());
            double r = s.agent == Agent.NEBEL && slot == 2 ? 4.6 : s.agent == Agent.GLUT && slot == 3 ? 6 : 0;
            if (r == 0) continue;
            Location c = lookTarget(p, s.agent == Agent.NEBEL ? 50 : 40);
            Particle.DustOptions dust = new Particle.DustOptions(s.agent == Agent.NEBEL ? Color.fromRGB(190, 200, 255) : Color.ORANGE, 1.2f);
            for (int i = 0; i < 28; i++) {
                double a = i / 28.0 * Math.PI * 2;
                p.spawnParticle(Particle.DUST, c.getX() + Math.cos(a) * r, c.getY() + 0.15, c.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0, dust);
            }
        }
        if (traps.isEmpty()) return;
        for (var it = traps.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player owner = Bukkit.getPlayer(e.getValue());
            Location c = e.getKey().clone().add(0.5, 0, 0.5);
            for (Player o : gf.w.getPlayers()) {
                if (owner == null || !gf.isTarget(o, owner) || o.getLocation().distanceSquared(c) > 1.4 * 1.4) continue;
                o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 3, false, false, true));
                reveal(o, 100);
                gf.w.playSound(c, Sound.BLOCK_TRIPWIRE_CLICK_ON, 1.5f, 0.6f);
                owner.sendActionBar(Msg.mm("<aqua>Stolperdraht ausgelöst: <white>" + o.getName() + " <gray>bei " + GfMap.zone(c.getX(), c.getZ())));
                e.getKey().getBlock().setType(Material.AIR, false);
                it.remove();
                break;
            }
        }
    }

    private boolean wall(Player p) {
        Vector f = p.getLocation().getDirection().setY(0).normalize();
        Vector side = new Vector(-f.getZ(), 0, f.getX());
        Location base = p.getLocation().add(f.clone().multiply(3));
        List<Location> placed = new ArrayList<>();
        for (int s = -2; s <= 2; s++)
            for (int y = 0; y < 3; y++) {
                Block b = base.clone().add(side.clone().multiply(s)).add(0, y, 0).getBlock();
                if (!b.getType().isAir()) continue;
                b.setType(Material.LIGHT_GRAY_STAINED_GLASS, false);
                placed.add(b.getLocation());
            }
        if (placed.isEmpty()) { p.sendActionBar(Msg.mm("<red>Kein Platz für die Wand.")); return false; }
        wallBlocks.addAll(placed);
        gf.w.playSound(base, Sound.BLOCK_GLASS_PLACE, 1.5f, 0.8f);
        gf.plugin.getServer().getScheduler().runTaskLater(gf.plugin, () -> {
            for (Location l : placed) if (l.getBlock().getType() == Material.LIGHT_GRAY_STAINED_GLASS) l.getBlock().setType(Material.AIR, false);
            wallBlocks.removeAll(placed);
        }, 300L);
        return true;
    }

    private boolean lockdown(Player p) {
        Location c = p.getLocation();
        new BukkitRunnable() {
            int t = 0;
            @Override
            public void run() {
                if (t++ >= 20 || gf.state != Gunfight.State.RUNNING) { cancel(); return; }
                for (int i = 0; i < 40; i++) {
                    double a = i / 40.0 * Math.PI * 2;
                    gf.w.spawnParticle(Particle.DUST, c.getX() + Math.cos(a) * 8, c.getY() + 0.3, c.getZ() + Math.sin(a) * 8, 1, 0, 0, 0, 0,
                            new Particle.DustOptions(Color.AQUA, 1.4f));
                }
                for (Player o : enemies(p))
                    if (o.getLocation().distanceSquared(c) <= 8 * 8) {
                        o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20, 2, false, false, true));
                        reveal(o, 20);
                    }
            }
        }.runTaskTimer(gf.plugin, 0L, 10L);
        return true;
    }

    // ------------------------------------------------------------------ Glut

    private boolean fireWall(Player p) {
        Vector f = p.getLocation().getDirection().setY(0).normalize();
        for (int i = 2; i <= 14; i += 3) {
            Location l = p.getLocation().add(f.clone().multiply(i));
            gf.fireZone(l, p, 1.6, 160);
            gf.smoke(l, 2.0, 160, 0xE0905A);
        }
        return true;
    }

    private boolean inferno(Player p) {
        gf.fireZone(lookTarget(p, 40), p, 6, 160);
        return true;
    }

    // ------------------------------------------------------------------ Lumen

    private boolean heal(Player p) {
        Player target = p;
        double best = 1e9;
        for (Player m : mates(p, 6)) {
            if (m == p) continue;
            double d = m.getLocation().distanceSquared(p.getLocation());
            if (d < best) { best = d; target = m; }
        }
        Set<Player> who = new HashSet<>(List.of(p, target));
        for (Player m : who) {
            new BukkitRunnable() {
                int t = 0;
                @Override
                public void run() {
                    if (t++ >= 8 || !gf.alive(m)) { cancel(); return; }
                    m.setHealth(Math.min(20, m.getHealth() + 1)); // 5 HP pro Schritt
                    gf.w.spawnParticle(Particle.HEART, m.getLocation().add(0, 2, 0), 1, 0.2, 0.1, 0.2, 0);
                }
            }.runTaskTimer(gf.plugin, 0L, 10L);
        }
        return true;
    }

    private boolean shieldUp(Player p) {
        for (Player m : mates(p, 7)) {
            m.setAbsorptionAmount(Math.min(10, m.getAbsorptionAmount() + 5));
            gf.w.spawnParticle(Particle.END_ROD, m.getLocation().add(0, 1, 0), 10, 0.3, 0.6, 0.3, 0.02);
            if (m != p) m.sendActionBar(Msg.mm("<aqua>+25 Schild von <white>" + p.getName()));
        }
        return true;
    }

    private boolean revive(Player p) {
        UUID dead = gf.lastFallen.get(gf.team.get(p.getUniqueId()));
        Player d = dead == null ? null : Bukkit.getPlayer(dead);
        if (d == null || gf.alive(d) || !d.getWorld().equals(gf.w)) { p.sendActionBar(Msg.mm("<red>Kein gefallener Teamkollege zum Wiederbeleben.")); return false; }
        Location at = gf.lastFallenAt.getOrDefault(dead, p.getLocation());
        gf.revive(d, at);
        gf.w.spawnParticle(Particle.TOTEM_OF_UNDYING, at.clone().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.3);
        gf.w.playSound(at, Sound.ITEM_TOTEM_USE, 1f, 1.2f);
        return true;
    }

    void clearRound() {
        for (Location l : traps.keySet()) if (l.getBlock().getType() == Material.TRIPWIRE) l.getBlock().setType(Material.AIR, false);
        traps.clear();
        for (Location l : wallBlocks) if (l.getBlock().getType() == Material.LIGHT_GRAY_STAINED_GLASS) l.getBlock().setType(Material.AIR, false);
        wallBlocks.clear();
    }

    static Agent randomFree(Collection<Agent> taken, Random r) {
        List<Agent> free = new ArrayList<>(Arrays.asList(Agent.values()));
        free.removeAll(taken);
        if (free.isEmpty()) free = new ArrayList<>(Arrays.asList(Agent.values()));
        return free.get(r.nextInt(free.size()));
    }
}

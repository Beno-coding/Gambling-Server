package de.gambling.core.pvp;

import com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent;
import de.gambling.core.GamblingCore;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.BlocksAttacks;
import io.papermc.paper.datacomponent.item.Weapon;
import io.papermc.paper.datacomponent.item.blocksattacks.DamageReduction;
import io.papermc.paper.datacomponent.item.blocksattacks.ItemDamageFunction;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 1.8-PvP in den PvP-Welten: kein Angriffs-Cooldown (Klick-Spam), kein Schwungangriff,
 * Waffenschaden und Rückstoß wie in 1.8, Schwerter blocken per Rechtsklick (50 % weniger Schaden),
 * Äxte deaktivieren das Blocken nicht.
 */
public final class LegacyPvp implements Listener {

    public static final double LEGACY_ATTACK_SPEED = 1024, MODERN_ATTACK_SPEED = 4.0;

    /** 1.8-Grundschaden (inkl. Faust) je Waffe. */
    static final Map<Material, Double> DAMAGE_18 = Map.ofEntries(
            Map.entry(Material.WOODEN_SWORD, 5.0), Map.entry(Material.GOLDEN_SWORD, 5.0), Map.entry(Material.STONE_SWORD, 6.0),
            Map.entry(Material.IRON_SWORD, 7.0), Map.entry(Material.DIAMOND_SWORD, 8.0), Map.entry(Material.NETHERITE_SWORD, 9.0),
            Map.entry(Material.WOODEN_AXE, 4.0), Map.entry(Material.GOLDEN_AXE, 4.0), Map.entry(Material.STONE_AXE, 5.0),
            Map.entry(Material.IRON_AXE, 6.0), Map.entry(Material.DIAMOND_AXE, 7.0), Map.entry(Material.NETHERITE_AXE, 8.0),
            Map.entry(Material.WOODEN_PICKAXE, 3.0), Map.entry(Material.GOLDEN_PICKAXE, 3.0), Map.entry(Material.STONE_PICKAXE, 4.0),
            Map.entry(Material.IRON_PICKAXE, 5.0), Map.entry(Material.DIAMOND_PICKAXE, 6.0), Map.entry(Material.NETHERITE_PICKAXE, 7.0),
            Map.entry(Material.WOODEN_SHOVEL, 2.0), Map.entry(Material.GOLDEN_SHOVEL, 2.0), Map.entry(Material.STONE_SHOVEL, 3.0),
            Map.entry(Material.IRON_SHOVEL, 4.0), Map.entry(Material.DIAMOND_SHOVEL, 5.0), Map.entry(Material.NETHERITE_SHOVEL, 6.0));

    private final GamblingCore plugin;
    private final Set<String> worlds = new HashSet<>();
    private final boolean enabled, blocking;

    public LegacyPvp(GamblingCore plugin) {
        this.plugin = plugin;
        this.enabled = plugin.getConfig().getBoolean("pvp.legacy-1-8", true);
        this.blocking = plugin.getConfig().getBoolean("pvp.sword-blocking", true);
        List<String> l = plugin.getConfig().getStringList("pvp.worlds");
        if (l.isEmpty()) l = List.of("bedwars", "tntwars", "attack", "attack_nether", "attack_the_end");
        worlds.addAll(l);
        // Inventare regelmäßig prüfen (Schwerter bekommen Blocken, Äxte brechen kein Blocken)
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) apply(p);
        }, 40L, 20L);
    }

    public boolean legacy(World w) {
        return enabled && w != null && worlds.contains(w.getName());
    }

    /** Angriffsgeschwindigkeit + Item-Komponenten passend zur Welt setzen. */
    public void apply(Player p) {
        boolean leg = legacy(p.getWorld());
        AttributeInstance speed = p.getAttribute(Attribute.ATTACK_SPEED);
        if (speed != null) {
            double want = leg ? LEGACY_ATTACK_SPEED : MODERN_ATTACK_SPEED;
            if (speed.getBaseValue() != want) speed.setBaseValue(want);
        }
        if (!leg || !blocking) return;
        ItemStack[] c = p.getInventory().getContents();
        for (int i = 0; i < c.length; i++) {
            ItemStack it = c[i];
            if (it == null) continue;
            String n = it.getType().name();
            if (n.endsWith("_SWORD") && !it.hasData(DataComponentTypes.BLOCKS_ATTACKS)) {
                makeBlocking(it);
                p.getInventory().setItem(i, it);
            } else if (n.endsWith("_AXE") && !it.hasData(DataComponentTypes.WEAPON)) {
                it.setData(DataComponentTypes.WEAPON, Weapon.weapon().itemDamagePerAttack(1).disableBlockingForSeconds(0f).build());
                p.getInventory().setItem(i, it);
            }
        }
    }

    /** Schwert-Blocken wie in 1.8: Rechtsklick halten = halber Schaden von vorne, kein Verschleiß, keine Verzögerung. */
    public static void makeBlocking(ItemStack it) {
        it.setData(DataComponentTypes.BLOCKS_ATTACKS, BlocksAttacks.blocksAttacks()
                .blockDelaySeconds(0f)
                .disableCooldownScale(0f)
                .addDamageReduction(DamageReduction.damageReduction().base(0f).factor(0.5f).horizontalBlockingAngle(90f).build())
                .itemDamage(ItemDamageFunction.itemDamageFunction().threshold(Float.MAX_VALUE).base(0f).factor(0f).build())
                .build());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        plugin.getServer().getScheduler().runTask(plugin, () -> apply(e.getPlayer()));
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        apply(e.getPlayer());
    }

    /** Kein Schwungangriff, Schaden wie 1.8. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!legacy(e.getEntity().getWorld())) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) { e.setCancelled(true); return; }
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !(e.getDamager() instanceof Player a)) return;
        ItemStack hand = a.getInventory().getItemInMainHand();
        double dmg = DAMAGE_18.getOrDefault(hand.getType(), -1.0);
        if (dmg < 0) return; // Faust/sonstige Items: unverändert
        int sharp = hand.getEnchantmentLevel(Enchantment.SHARPNESS);
        dmg += sharp * 1.25;
        PotionEffect str = a.getPotionEffect(PotionEffectType.STRENGTH);
        if (str != null) dmg += 3 * (str.getAmplifier() + 1);
        PotionEffect weak = a.getPotionEffect(PotionEffectType.WEAKNESS);
        if (weak != null) dmg -= 4 * (weak.getAmplifier() + 1);
        if (e.isCritical()) dmg *= 1.5;
        e.setDamage(Math.max(0, dmg));
    }

    /** Rückstoß wie in 1.8: Geschwindigkeit halbieren, 0,4 weg + 0,4 hoch (max 0,4), Sprint/Rückstoß-Bonus 0,5 pro Stufe. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onKnockback(EntityKnockbackByEntityEvent e) {
        LivingEntity v = e.getEntity();
        if (!legacy(v.getWorld()) || !(e.getHitBy() instanceof Player a)) return;
        Vector cur = v.getVelocity();
        if (e.getCause() == EntityKnockbackEvent.Cause.SWEEP_ATTACK) { e.setCancelled(true); return; }
        if (e.getCause() != EntityKnockbackEvent.Cause.ENTITY_ATTACK && e.getCause() != EntityKnockbackEvent.Cause.DAMAGE) return;
        float s = e.getKnockbackStrength();
        if (Math.abs(s - 0.4f) < 1e-3) {
            // Grund-Rückstoß beim Treffer
            Vector dir = v.getLocation().toVector().subtract(a.getLocation().toVector()).setY(0);
            if (dir.lengthSquared() < 1e-4) dir = new Vector(Math.random() - 0.5, 0, Math.random() - 0.5);
            dir.normalize();
            double ny = v.isOnGround() ? Math.min(0.4, cur.getY() / 2 + 0.4) : cur.getY();
            Vector want = new Vector(cur.getX() / 2 + dir.getX() * 0.4, ny, cur.getZ() / 2 + dir.getZ() * 0.4);
            e.setKnockback(want.subtract(cur));
        } else {
            // Zusatz durch Sprint / Rückstoß-Verzauberung (0,5 pro Stufe) in Blickrichtung des Angreifers
            double yaw = Math.toRadians(a.getLocation().getYaw());
            e.setKnockback(new Vector(-Math.sin(yaw) * s, 0.1, Math.cos(yaw) * s));
        }
    }

    /** Für /gc pvp: aktuelle Einstellung. */
    public String describe() {
        return enabled ? "1.8-PvP aktiv in: " + String.join(", ", worlds) + (blocking ? " (Schwert-Blocken an)" : "") : "1.8-PvP aus";
    }
}

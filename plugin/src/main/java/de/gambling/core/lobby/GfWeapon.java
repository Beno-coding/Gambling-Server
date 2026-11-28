package de.gambling.core.lobby;

import de.gambling.core.util.Items;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.inventory.ItemStack;

/**
 * Gunfight-Waffen. Schaden in HP (100 HP = 20 Lebenspunkte). Feuerrate als Ticks zwischen Schüssen.
 * Schießen: Rechtsklick (gedrückt halten bei Automatik). Nachladen: Q oder F.
 * Aussehen: eigenes 3D-Modell aus dem Resourcepack (custom_model_data "gc_gun_..."), ohne Pack das Vanilla-Item.
 */
enum GfWeapon {
    PISTOLE("Pistole", "pistol", Material.IRON_HOE, 0, 78, 26, 4, false, 12, 36, 35, 0.012, 0.045, 60, 1, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.6f, true,
            1.6, 15, 0.0, 30, 0.85),
    REVOLVER("Revolver", "revolver", Material.GOLDEN_HOE, 800, 159, 55, 9, false, 6, 24, 45, 0.004, 0.05, 70, 1, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.3f, true,
            3.5, 20, 0.0, 30, 0.85),
    MP("Maschinenpistole", "smg", Material.STONE_HOE, 1600, 67, 27, 2, true, 20, 60, 45, 0.02, 0.03, 45, 1, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.9f, false,
            0.6, 16, 0.0, 20, 0.8),
    SCHROT("Schrotflinte", "shotgun", Material.IRON_SHOVEL, 1850, 34, 17, 18, false, 5, 10, 50, 0.09, 0.1, 14, 8, Sound.ENTITY_GENERIC_EXPLODE, 1.6f, false,
            4.5, 20, -0.04, 8, 0.5),
    GEWEHR("Sturmgewehr", "rifle", Material.DIAMOND_HOE, 2900, 156, 40, 2, true, 25, 50, 50, 0.004, 0.06, 80, 1, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.1f, false,
            0.9, 20, -0.06, 0, 1.0),
    SNIPER("Scharfschützengewehr", "sniper", Material.NETHERITE_HOE, 4700, 255, 150, 30, false, 5, 10, 70, 0.09, 0.12, 120, 1, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.7f, false,
            6.0, 25, -0.12, 0, 1.0);

    final String label, model;
    final Material base;
    final int price, head, body, cooldown, mag, reserve, reload, range, pellets, equip, falloffStart;
    final boolean auto, secondary;
    final double spread, moveSpread, recoil, speed, falloffMult;
    final Sound sound;
    final float pitch;

    GfWeapon(String label, String model, Material base, int price, int head, int body, int cooldown, boolean auto, int mag, int reserve, int reload,
             double spread, double moveSpread, int range, int pellets, Sound sound, float pitch, boolean secondary,
             double recoil, int equip, double speed, int falloffStart, double falloffMult) {
        this.label = label;
        this.model = model;
        this.base = base;
        this.price = price;
        this.head = head;
        this.body = body;
        this.cooldown = cooldown;
        this.auto = auto;
        this.mag = mag;
        this.reserve = reserve;
        this.reload = reload;
        this.spread = spread;
        this.moveSpread = moveSpread;
        this.range = range;
        this.pellets = pellets;
        this.sound = sound;
        this.pitch = pitch;
        this.secondary = secondary;
        this.recoil = recoil;
        this.equip = equip;
        this.speed = speed;
        this.falloffStart = falloffStart;
        this.falloffMult = falloffMult;
    }

    static final String TAG = "gf_w:";

    static GfWeapon of(ItemStack it) {
        String t = Items.tag(it);
        if (t == null || !t.startsWith(TAG)) return null;
        try { return valueOf(t.substring(TAG.length())); } catch (IllegalArgumentException e) { return null; }
    }

    /** Zoomstärke (Langsamkeits-Stufe -> engeres Sichtfeld). */
    int zoom() {
        return switch (this) {
            case SNIPER -> 7;
            case GEWEHR -> 3;
            default -> 1;
        };
    }

    /** Sound-Schlüssel im Resourcepack. */
    String soundKey() { return "gambling:gun." + model; }

    /** Schaden auf Entfernung. */
    double damageAt(double base, double dist) {
        return falloffStart > 0 && dist > falloffStart ? base * falloffMult : base;
    }

    static void model(ItemStack it, String cmd) {
        it.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addString(cmd).build());
    }

    /** Waffen-Item: Rechtsklick halten = schießen (ohne Verlangsamung), eigenes 3D-Modell. */
    ItemStack item() { return item(""); }

    /** Mit Skin-Bundle (z. B. "_glut", "_frost", "" = Standard). */
    ItemStack item(String skin) {
        ItemStack it = Items.tagged(Items.of(base, "<white><b>" + label + "</b>",
                "Kopf " + head + " • Körper " + body + " Schaden",
                (auto ? "Automatik" : "Halbautomatik") + " • Magazin " + mag,
                "<yellow>Rechtsklick" + (auto ? " halten" : "") + " = schießen",
                "<yellow>F = zielen/zoomen • Q = nachladen"), TAG + name());
        model(it, "gc_gun_" + model + skin + Gunfight.variant);
        it.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable().consumeSeconds(100000f).animation(ItemUseAnimation.NONE)
                .sound(Key.key("minecraft:intentionally_empty")).hasConsumeParticles(false).build());
        it.setData(DataComponentTypes.USE_EFFECTS, UseEffects.useEffects().speedMultiplier(1f).canSprint(false).build());
        it.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        it.editMeta(m -> m.setUnbreakable(true));
        return it;
    }
}

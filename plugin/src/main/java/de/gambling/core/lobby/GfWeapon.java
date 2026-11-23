package de.gambling.core.lobby;

import de.gambling.core.util.Items;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.inventory.ItemStack;

/**
 * Gunfight-Waffen. Schaden in HP (100 HP = 20 Herzen-Punkte). Feuerrate als Ticks zwischen Schüssen.
 * Schießen: Rechtsklick (gedrückt halten bei Automatik). Nachladen: Q oder F.
 */
enum GfWeapon {
    //        Name               Preis  Kopf  Körper  cd  auto   Magazin Reserve Nachladen  Streuung Lauf   Reichw. Kugeln  Modell                    Sound
    PISTOLE("Pistole", 0, 78, 26, 4, false, 12, 36, 35, 0.012, 0.045, 60, 1, "minecraft:iron_hoe", Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.6f, true),
    REVOLVER("Revolver", 800, 159, 55, 9, false, 6, 24, 45, 0.004, 0.05, 70, 1, "minecraft:golden_hoe", Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.3f, true),
    MP("Maschinenpistole", 1600, 67, 27, 2, true, 20, 60, 45, 0.02, 0.03, 45, 1, "minecraft:stone_hoe", Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.9f, false),
    SCHROT("Schrotflinte", 1850, 34, 17, 18, false, 5, 10, 50, 0.09, 0.1, 14, 8, "minecraft:iron_shovel", Sound.ENTITY_GENERIC_EXPLODE, 1.6f, false),
    GEWEHR("Sturmgewehr", 2900, 156, 40, 2, true, 25, 50, 50, 0.004, 0.06, 80, 1, "minecraft:crossbow", Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.1f, false),
    SNIPER("Scharfschützengewehr", 4700, 255, 150, 30, false, 5, 10, 70, 0.09, 0.12, 120, 1, "minecraft:spyglass", Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.7f, false);

    final String label;
    final int price, head, body, cooldown, mag, reserve, reload, range, pellets;
    final boolean auto, secondary;
    final double spread, moveSpread;
    final String model;
    final Sound sound;
    final float pitch;

    GfWeapon(String label, int price, int head, int body, int cooldown, boolean auto, int mag, int reserve, int reload,
             double spread, double moveSpread, int range, int pellets, String model, Sound sound, float pitch, boolean secondary) {
        this.label = label;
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
        this.model = model;
        this.sound = sound;
        this.pitch = pitch;
        this.secondary = secondary;
    }

    static final String TAG = "gf_w:";

    static GfWeapon of(ItemStack it) {
        String t = Items.tag(it);
        if (t == null || !t.startsWith(TAG)) return null;
        try { return valueOf(t.substring(TAG.length())); } catch (IllegalArgumentException e) { return null; }
    }

    /** Waffen-Item: Rechtsklick halten = schießen (ohne Verlangsamung), eigenes Aussehen. */
    ItemStack item() {
        ItemStack it = Items.tagged(Items.of(Material.STICK, "<white><b>" + label + "</b>",
                "Kopf " + head + " • Körper " + body + " Schaden",
                (auto ? "Automatik" : "Halbautomatik") + " • Magazin " + mag,
                "<yellow>Rechtsklick" + (auto ? " halten" : "") + " = schießen",
                "<yellow>Q / F = nachladen" + (this == SNIPER ? " • Schleichen = zielen" : "")), TAG + name());
        it.setData(DataComponentTypes.ITEM_MODEL, Key.key(model));
        it.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable().consumeSeconds(100000f).animation(ItemUseAnimation.NONE)
                .sound(Key.key("minecraft:intentionally_empty")).hasConsumeParticles(false).build());
        it.setData(DataComponentTypes.USE_EFFECTS, UseEffects.useEffects().speedMultiplier(1f).canSprint(false).build());
        it.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        return it;
    }
}

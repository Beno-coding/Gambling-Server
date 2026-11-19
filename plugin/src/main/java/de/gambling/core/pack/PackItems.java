package de.gambling.core.pack;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.Card;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Items mit Texturen aus dem Resourcepack. Basis ist immer Papier + custom_model_data-String,
 * ohne Pack sieht man also einfach Papier.
 */
public final class PackItems {

    public static final long[] CHIP_VALUES = {10, 100, 1000, 10000, 100000};
    private static final String[] GUI_KEYS = {"menu", "roulette", "blackjack", "baccarat", "slots", "coinflip", "bank"};
    private static final Key GUI_FONT = Key.key("gambling", "gui");

    private PackItems() {}

    public static ItemStack model(String cmd, String name, String... lore) {
        ItemStack it = Items.of(Material.PAPER, name, lore);
        it.editMeta(m -> {
            var c = m.getCustomModelDataComponent();
            c.setStrings(List.of(cmd));
            m.setCustomModelDataComponent(c);
        });
        return it;
    }

    public static String suitKey(Card c) {
        return switch (c.suit()) {
            case 0 -> "s";
            case 1 -> "h";
            case 2 -> "d";
            default -> "c";
        };
    }

    public static ItemStack card(Card c) {
        String color = c.red() ? "<red>" : "<white>";
        return model("gc_card_" + suitKey(c) + c.rank(), color + "<b>" + c.label() + "</b>");
    }

    public static ItemStack cardBack() {
        return model("gc_card_back", "<blue><b>?</b> <gray>Verdeckte Karte");
    }

    public static ItemStack chip(long value, String name, String... lore) {
        return model("gc_chip_" + value, name, lore);
    }

    public static ItemStack blank() {
        return model("gc_blank", " ");
    }

    public static ItemStack wheel() {
        return model("gc_roulette_wheel", "<gold>Roulette-Rad");
    }

    public static ItemStack ball() {
        return model("gc_roulette_ball", "<white>Kugel");
    }

    /** Füller für Menüs: unsichtbar (mit Pack, damit der Filz sichtbar ist) oder schwarzes Glas. */
    public static ItemStack filler(Player p) {
        return hasPack(p) ? blank() : Items.filler();
    }

    public static boolean hasPack(Player p) {
        var rp = GamblingCore.get().resourcePack();
        return rp != null && rp.has(p);
    }

    /** Menütitel – mit Pack inklusive Filz-Hintergrund (Font-Glyphe). */
    public static Component title(Player p, String gui, String miniTitle) {
        boolean bgOn = hasPack(p) && GamblingCore.get().getConfig().getBoolean("resource-pack.gui-backgrounds", true);
        // Auf dem dunklen Holzrahmen hell, im normalen Kisten-Menü dunkel
        Component text = Msg.mm((bgOn ? "<gold>" : "<dark_gray>") + miniTitle);
        int idx = -1;
        for (int i = 0; i < GUI_KEYS.length; i++) if (GUI_KEYS[i].equals(gui)) idx = i;
        if (idx < 0 || !bgOn) {
            return text;
        }
        // -8px, Hintergrund (177px Vorschub), -169px zurück an den normalen Titelanfang
        Component bg = Component.text("\uF808" + (char) (0xE000 + idx) + "\uF8A9").font(GUI_FONT).color(NamedTextColor.WHITE);
        return Component.empty().append(bg).append(text);
    }
}

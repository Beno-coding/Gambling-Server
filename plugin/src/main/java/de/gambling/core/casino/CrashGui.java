package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Einsatz-Menü für Crash (/crash). Während des Flugs: Aussteigen-Knopf. */
public final class CrashGui extends CasinoGui {

    public CrashGui(GamblingCore plugin, Player player) {
        super(plugin, player, "slots", "<b>Crash</b>");
        CrashGame g = plugin.crash();
        if (g.hasBet(player) && !g.betting()) {
            set(22, Items.glow(Items.of(Material.LIME_DYE, "<green><b>AUSSTEIGEN</b>", "Aktuell: " + CrashGame.fmt(g.current()) + "x")), e -> {
                player.closeInventory();
                g.cashOut(player);
            });
        } else {
            set(22, Items.glow(Items.of(Material.FIREWORK_ROCKET, "<light_purple><b>Einsatz setzen</b>",
                    g.betting() ? "Die nächste Rakete startet gleich" : "<yellow>Rakete fliegt – warte auf die nächste Runde",
                    "Einsatz: " + Msg.money(bet))), e -> {
                if (g.placeBet(player, bet)) player.closeInventory();
            });
        }
        set(4, Items.of(Material.BOOK, "<yellow>So geht's",
                "Die Rakete startet bei 1,00x und steigt.",
                "Steig aus, bevor sie crasht –",
                "dann gibt's Einsatz × Multiplikator.",
                "<dark_gray>Crash kann jederzeit passieren (auch bei 1,00x)."));
        backButton(36);
        drawBetPanel();
        fill(filler());
    }
}

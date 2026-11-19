package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Kleines Einsatz-Menü für die physischen Tische. */
public final class BetGui extends CasinoGui {

    private final Runnable onClose;

    public BetGui(GamblingCore plugin, Player player, String guiKey, String title, Runnable onClose) {
        super(plugin, player, guiKey, title);
        this.onClose = onClose;
        set(22, Items.glow(Items.of(Material.EMERALD, "<green><b>Fertig</b>", "Einsatz übernehmen")), e -> player.closeInventory());
        set(31, Items.of(Material.BOOK, "<yellow>Tipp", "Links-/Rechtsklick auf die Chips unten", "erhöht bzw. senkt den Einsatz."));
        drawBetPanel();
        fill(filler());
    }

    public static long lastBet(GamblingCore plugin, Player p) {
        return CasinoGui.lastBet(plugin, p);
    }

    @Override
    public void onClose(Player p) {
        Msg.send(p, "Einsatz: " + Msg.money(bet));
        plugin.getServer().getScheduler().runTask(plugin, onClose);
    }
}

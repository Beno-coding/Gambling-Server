package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.FortuneWheel;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Einsatz-Menü fürs Glücksrad. Die Drehung passiert am echten Rad an der Wand. */
public final class WheelGui extends CasinoGui {

    private static final Material[] COLORS = {Material.YELLOW_WOOL, Material.BLUE_WOOL, Material.GREEN_WOOL, Material.PURPLE_WOOL, Material.RED_WOOL};

    public WheelGui(GamblingCore plugin, Player player) {
        super(plugin, player, "menu", "<b>Glücksrad</b>");
        int[] slots = {20, 21, 22, 23, 24};
        for (int i = 0; i < FortuneWheel.BET_VALUES.length; i++) {
            int v = FortuneWheel.BET_VALUES[i];
            int n = FortuneWheel.count(v);
            set(slots[i], Items.of(COLORS[i], Math.max(1, v), "<b>Feld " + v + "</b>",
                    "<yellow>Auszahlung " + v + "x",
                    n + " von " + FortuneWheel.SEGMENTS.length + " Feldern",
                    "<dark_gray>Klick = setzen & drehen"), e -> spin(v));
        }
        set(4, Items.of(Material.BOOK, "<yellow>So geht's",
                "Wähle ein Feld. Bleibt das Rad mit",
                "diesem Feld unter dem Zeiger stehen,",
                "gewinnst du das Vielfache.",
                "<dark_gray>★ = Haus gewinnt"));
        backButton(36);
        drawBetPanel();
        fill(filler());
    }

    private void spin(int value) {
        var wheel = plugin.tables().fortune();
        if (wheel == null) return;
        if (wheel.spinning()) {
            Msg.send(player, "<red>Das Rad dreht sich gerade – einen Moment!");
            return;
        }
        long stake = bet;
        if (!takeBet(stake)) return;
        int target = FortuneWheel.spin(RNG);
        player.closeInventory();
        Msg.send(player, "Einsatz " + Msg.money(stake) + " auf <yellow>" + value + "x</yellow> – das Rad dreht sich!");
        plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<yellow>" + player.getName() + "</yellow> dreht das <gold>Glücksrad</gold> (" + Msg.money(stake) + " auf " + value + "x)"),
                "gambling.wheel.notify");
        wheel.spin(target, () -> {
            int hit = FortuneWheel.SEGMENTS[target];
            long payout = FortuneWheel.payout(value, target, stake);
            player.showTitle(Title.title(Msg.mm(hit == 0 ? "<dark_gray><b>★ Haus ★</b>" : "<gold><b>" + hit + "x</b>"),
                    Msg.mm(payout > 0 ? "<green>Gewonnen!" : "<red>Verloren")));
            settle("Glücksrad", payout, stake);
        });
    }
}

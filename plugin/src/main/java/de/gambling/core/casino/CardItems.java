package de.gambling.core.casino;

import de.gambling.core.casino.logic.Card;
import de.gambling.core.util.Items;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

final class CardItems {
    private CardItems() {}

    static ItemStack card(Card c) {
        String color = c.red() ? "<red>" : "<white>";
        int amount = (c.rank() >= 2 && c.rank() <= 10) ? c.rank() : 1;
        return Items.of(c.red() ? Material.RED_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE, amount,
                color + "<b>" + c.label() + "</b>");
    }

    static ItemStack hidden() {
        return Items.of(Material.BLUE_STAINED_GLASS_PANE, "<blue><b>?</b> <gray>Verdeckte Karte");
    }
}

package de.gambling.core.casino;

import de.gambling.core.casino.logic.Card;
import de.gambling.core.util.Items;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

final class CardItems {
    private CardItems() {}

    static ItemStack card(Card c) {
        return de.gambling.core.pack.PackItems.card(c);
    }

    static ItemStack hidden() {
        return de.gambling.core.pack.PackItems.cardBack();
    }
}

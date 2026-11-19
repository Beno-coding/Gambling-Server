package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Die Items, die man in Lobby und Casino in der Hotbar hat. */
public final class HubKit {
    public static final String NAVIGATOR = "navigator";
    public static final String GAMES = "games";
    public static final String WALLET = "wallet";

    private HubKit() {}

    public static void give(Player p) {
        var inv = p.getInventory();
        inv.clear();
        inv.setItem(0, Items.tagged(Items.glow(Items.of(Material.COMPASS, "<gold><b>Navigator</b> <gray>(Rechtsklick)",
                "Lobby, Casino & Gambling-Attack")), NAVIGATOR));
        inv.setItem(4, Items.tagged(Items.of(Material.GOLD_NUGGET, "<yellow><b>Casino-Spiele</b> <gray>(Rechtsklick)",
                "Roulette, Blackjack, Baccarat, Slots ..."), GAMES));
        updateWallet(p);
        inv.setHeldItemSlot(0);
        if (GamblingCore.get().crash() != null) GamblingCore.get().crash().refreshItem(p);
    }

    public static void updateWallet(Player p) {
        long bal = GamblingCore.get().economy().balance(p.getUniqueId());
        p.getInventory().setItem(8, Items.tagged(Items.of(Material.SUNFLOWER, "<gold><b>Konto:</b> " + Msg.money(bal),
                "/pay <spieler> <betrag> zum Überweisen", "/daily für deinen Tagesbonus"), WALLET));
    }
}

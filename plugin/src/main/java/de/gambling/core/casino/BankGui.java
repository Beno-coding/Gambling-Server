package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.attack.DailyCommand;
import de.gambling.core.economy.Economy;
import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class BankGui extends Gui {

    public BankGui(GamblingCore plugin, Player p) {
        super(6, de.gambling.core.pack.PackItems.title(p, "bank", "<b>Bank</b>"));
        Economy eco = plugin.economy();
        long net = eco.casinoNet(p.getUniqueId());
        set(10, Items.glow(Items.of(Material.GOLD_BLOCK, "<gold><b>Kontostand</b>",
                Msg.money(eco.balance(p.getUniqueId())),
                "",
                "Casino-Bilanz: " + (net >= 0 ? "<green>+" : "<red>") + Msg.coins(net))));
        set(12, Items.of(Material.CHEST_MINECART, "<green><b>Tagesbonus abholen</b>", "Jeden Tag Coins – mit Streak-Bonus!"), e -> {
            p.closeInventory();
            DailyCommand.claim(plugin, p);
        });
        List<String> lore = new ArrayList<>();
        int i = 1;
        for (var entry : eco.top(8)) lore.add("<yellow>#" + i++ + " <white>" + eco.name(entry.getKey()) + " <dark_gray>- " + Msg.money(entry.getValue()));
        set(14, Items.of(Material.DIAMOND, "<aqua><b>Reichste Spieler</b>", lore.toArray(String[]::new)));
        set(16, Items.of(Material.PAPER, "<white><b>Überweisen</b>", "<yellow>/pay <spieler> <betrag>"));
        set(22, Items.of(Material.ARROW, "<gray>Zur Spielauswahl"), e -> new GamesMenu(plugin, p).open(p));
        fill(de.gambling.core.pack.PackItems.filler(p));
    }
}

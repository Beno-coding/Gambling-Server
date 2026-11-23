package de.gambling.core.lobby;

import de.gambling.core.GamblingCore;
import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class NavigatorGui extends Gui {

    public NavigatorGui(GamblingCore plugin, Player viewer) {
        super(3, Msg.mm("<dark_gray>Navigator"));
        set(10, Items.of(Material.NETHER_STAR, "<yellow><b>Lobby</b>", "Der zentrale Treffpunkt"), e -> {
            viewer.closeInventory();
            plugin.travel().toLobby(viewer);
        });
        set(13, Items.glow(Items.of(Material.GOLD_BLOCK, "<gold><b>Casino</b>",
                "Roulette • Blackjack • Baccarat", "Slots • Münzwurf", "",
                "<yellow>Kontostand: " + Msg.money(plugin.economy().balance(viewer.getUniqueId())))), e -> {
            viewer.closeInventory();
            plugin.travel().toCasino(viewer);
        });
        set(16, Items.of(Material.GRASS_BLOCK, "<green><b>Gambling-Attack</b>",
                "Survival mit deinen Freunden", "Farme Coins mit /sell", "und hol dir /daily"), e -> {
            viewer.closeInventory();
            plugin.travel().toAttack(viewer);
        });
        set(4, Items.of(Material.FEATHER, "<aqua><b>Parkour</b>", "40 Sprünge, Checkpoints, Bestzeiten", "Coins für den ersten Lauf am Tag"), e -> {
            viewer.closeInventory();
            plugin.travel().toParkour(viewer);
        });
        set(6, Items.of(Material.SNOW_BLOCK, "<aqua><b>Spleef</b>", "Grab den anderen den Boden weg!", "Letzter auf dem Feld gewinnt den Pott"), e -> {
            viewer.closeInventory();
            viewer.performCommand("spleef");
        });
        set(8, Items.glow(Items.of(Material.TNT, "<red><b>TNT-Wars</b>", "Zwei Teams, zwei Inseln, jede Menge TNT.", "Bau Kanonen und spreng die Gegner weg!", "<yellow>Linksklick = anmelden • Rechtsklick = Team wählen", "<yellow>Shift-Klick = Testmodus (alleine üben)")), e -> {
            viewer.closeInventory();
            viewer.performCommand(e.isShiftClick() ? "tnt test" : e.isRightClick() ? "tnt team" : "tnt join");
        });
        set(2, Items.glow(Items.of(Material.CROSSBOW, "<gold><b>Gunfight</b>", "Taktik-Shooter auf der Map " + GfMap.name() + ":",
                "Bombe legen oder entschärfen, Waffen kaufen,", "bis 7 Rundensiege, Seitenwechsel zur Halbzeit.", "Eigene Agenten • Maps: Oase, Hafen, Tempel", "<yellow>Linksklick = Warteraum • Rechtsklick = Testmodus", "<yellow>Shift-Klick = Deathmatch-Warteraum")), e -> {
            viewer.closeInventory();
            viewer.performCommand(e.isShiftClick() ? "gf dm" : e.isRightClick() ? "gf test" : "gf join");
        });
        set(0, Items.glow(Items.of(Material.RED_BED, "<aqua><b>Bedwars</b>", "Schütz dein Bett, zerstör die anderen!",
                "Solo, Duo, 3er & 4er – nur so viele Inseln wie Teams.", "Shop, Team-Verbesserungen, Fallen, Statistik", "<yellow>Klick = Modus wählen")), e -> {
            viewer.closeInventory();
            viewer.performCommand("bw");
        });
        set(22, Items.of(Material.BARRIER, "<red>Schließen"), e -> viewer.closeInventory());
        fill(Items.filler());
    }
}

package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;

public final class GamesMenu extends Gui {

    public GamesMenu(GamblingCore plugin, Player p) {
        super(6, de.gambling.core.pack.PackItems.title(p, "menu", "<b>Casino</b> – Spielauswahl"));
        set(10, Items.of(Material.RED_CONCRETE, "<red><b>Roulette</b>", "Rot/Schwarz, Dutzende, Zahlen", "<yellow>bis 36x"), e -> open(plugin, p, "roulette"));
        set(11, Items.of(Material.PAPER, "<white><b>Blackjack</b>", "Schlag den Dealer", "<yellow>Blackjack 3:2"), e -> open(plugin, p, "blackjack"));
        set(12, Items.of(Material.BLUE_CONCRETE, "<aqua><b>Baccarat</b>", "Spieler, Bank oder Tie", "<yellow>bis 9x"), e -> open(plugin, p, "baccarat"));
        set(14, Items.glow(Items.of(Material.NETHER_STAR, "<light_purple><b>Slots</b>", "3 Walzen, Jackpot 500x")), e -> open(plugin, p, "slots"));
        set(15, Items.of(Material.SUNFLOWER, "<gold><b>Münzwurf</b>", "Kopf oder Zahl"), e -> open(plugin, p, "coinflip"));
        set(16, Items.of(Material.GOLD_BLOCK, "<b>Bank</b>", "Kontostand, Tagesbonus, Rangliste"), e -> open(plugin, p, "bank"));
        set(13, Items.glow(Items.of(Material.CLOCK, "<gold><b>Glücksrad</b>", "Das große Rad an der Wand", "<yellow>bis 24x")), e -> open(plugin, p, "wheel"));
        set(30, Items.of(Material.SADDLE, "<gold><b>Pferderennen</b>", "6 Pferde, eigene Quoten", "<yellow>Rennbahn hinter der Ostwand"), e -> open(plugin, p, "race"));
        set(31, Items.glow(Items.of(Material.FIREWORK_ROCKET, "<light_purple><b>Crash</b>", "Steig aus, bevor die Rakete explodiert!", "<yellow>bis 100x")), e -> open(plugin, p, "crash"));
        set(22, Items.of(Material.BARRIER, "<red>Schließen"), e -> p.closeInventory());
        fill(de.gambling.core.pack.PackItems.filler(p));
    }

    public static void open(GamblingCore plugin, Player p, String game) {
        Gui gui = switch (game) {
            case "roulette" -> new RouletteGui(plugin, p);
            case "blackjack" -> new BlackjackGui(plugin, p);
            case "baccarat" -> new BaccaratGui(plugin, p);
            case "slots" -> new SlotsGui(plugin, p);
            case "coinflip" -> new CoinflipGui(plugin, p);
            case "bank" -> new BankGui(plugin, p);
            case "wheel" -> new WheelGui(plugin, p);
            case "crash" -> new CrashGui(plugin, p);
            case "race" -> plugin.tables().race().new RaceGui(plugin, p);
            default -> new GamesMenu(plugin, p);
        };
        gui.open(p);
    }

    /** Öffnet das Menü, wenn der Spieler im Casino ist (oder es überall erlaubt ist). */
    public static void openChecked(GamblingCore plugin, Player p) {
        if (plugin.getConfig().getBoolean("casino.only-in-casino", true) && !p.getWorld().equals(plugin.worlds().casino())) {
            Msg.send(p, "Die Spiele gibt es im <gold>Casino</gold>! Ab ins Portal im Norden oder <yellow>/casino</yellow>.");
            return;
        }
        new GamesMenu(plugin, p).open(p);
    }
}

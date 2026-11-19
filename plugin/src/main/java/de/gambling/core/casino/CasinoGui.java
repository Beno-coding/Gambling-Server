package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.gui.Gui;
import de.gambling.core.pack.PackItems;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Gemeinsame Basis für alle Casino-Spiele: Einsatz-Leiste, Abbuchen, Auszahlen. */
public abstract class CasinoGui extends Gui {

    public static final Random RNG = new SecureRandom();
    private static final Map<UUID, Long> LAST_BET = new HashMap<>();

    protected final GamblingCore plugin;
    protected final Player player;
    protected final int rows;
    protected long bet;
    /** Während einer Runde/Animation kann der Einsatz nicht geändert werden. */
    protected boolean busy;

    protected CasinoGui(GamblingCore plugin, Player player, String guiKey, String title) {
        super(6, PackItems.title(player, guiKey, title));
        this.plugin = plugin;
        this.player = player;
        this.rows = 6;
        this.bet = clamp(LAST_BET.getOrDefault(player.getUniqueId(), minBet() * 10));
    }

    /** Zuletzt gewählter Einsatz eines Spielers (für Tische ohne Menü). */
    public static long lastBet(GamblingCore plugin, Player p) {
        long min = plugin.getConfig().getLong("casino.min-bet", 10), max = plugin.getConfig().getLong("casino.max-bet", 100000);
        return Math.max(min, Math.min(max, LAST_BET.getOrDefault(p.getUniqueId(), min * 10)));
    }

    protected long minBet() { return plugin.getConfig().getLong("casino.min-bet", 10); }
    protected long maxBet() { return plugin.getConfig().getLong("casino.max-bet", 100000); }

    protected long clamp(long v) {
        return Math.max(minBet(), Math.min(maxBet(), v));
    }

    protected long balance() {
        return plugin.economy().balance(player.getUniqueId());
    }

    /** Einsatz-Leiste in der letzten Reihe: Chips (Links +, Rechts −), Anzeige, Halbieren/Verdoppeln, Min/All-in. */
    protected void drawBetPanel() {
        int b = (rows - 1) * 9;
        for (int i = 0; i < 4; i++) {
            long v = PackItems.CHIP_VALUES[i];
            set(b + i, PackItems.chip(v, "<gold><b>Chip " + Msg.coins(v) + "</b>",
                    "<green>Linksklick: +" + Msg.coins(v), "<red>Rechtsklick: −" + Msg.coins(v), "<dark_gray>Shift: x10"),
                    e -> {
                        long d = v * (e.isShiftClick() ? 10 : 1);
                        changeBet(e.isRightClick() ? bet - d : bet + d);
                    });
        }
        ItemStack display = Items.glow(PackItems.chip(chipFor(bet), "<gold><b>Einsatz: " + Msg.money(bet) + "</b>",
                "Kontostand: " + Msg.money(balance()),
                "Min " + Msg.coins(minBet()) + " • Max " + Msg.coins(maxBet())));
        set(b + 4, display);
        set(b + 5, Items.of(Material.IRON_NUGGET, "<red>Halbieren"), e -> changeBet(bet / 2));
        set(b + 6, Items.of(Material.GOLD_NUGGET, "<green>Verdoppeln"), e -> changeBet(bet * 2));
        set(b + 7, Items.of(Material.FEATHER, "<gray>Minimum"), e -> changeBet(minBet()));
        set(b + 8, Items.of(Material.TNT, "<red><b>ALL-IN</b>", "Setzt alles (bis zum Maximum)"), e -> changeBet(Math.min(maxBet(), balance())));
    }

    /** Größter Chip, der in den Betrag passt (für die Anzeige). */
    public static long chipFor(long amount) {
        long best = PackItems.CHIP_VALUES[0];
        for (long v : PackItems.CHIP_VALUES) if (amount >= v) best = v;
        return best;
    }

    protected ItemStack filler() {
        return PackItems.filler(player);
    }

    private void changeBet(long v) {
        if (busy) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
            return;
        }
        bet = clamp(v);
        LAST_BET.put(player.getUniqueId(), bet);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.6f);
        drawBetPanel();
    }

    /** Bucht den Einsatz ab. false + Nachricht, wenn nicht genug Geld. */
    protected boolean takeBet(long amount) {
        if (amount < minBet()) {
            Msg.send(player, "<red>Mindesteinsatz: " + Msg.money(minBet()));
            return false;
        }
        if (!plugin.economy().withdraw(player.getUniqueId(), amount)) {
            Msg.send(player, "<red>Nicht genug Coins! Du hast " + Msg.money(balance()) + ".");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return false;
        }
        player.playSound(player.getLocation(), Sound.BLOCK_CHAIN_PLACE, 1f, 1.4f);
        plugin.jackpot().onBet(player, amount);
        return true;
    }

    /**
     * Zahlt aus und meldet das Ergebnis.
     * @param payout Gesamtauszahlung inkl. Einsatz (0 = verloren)
     * @param stake  eingesetzter Betrag
     */
    protected void settle(String game, long payout, long stake) {
        if (payout > 0) plugin.economy().deposit(player.getUniqueId(), payout);
        long net = payout - stake;
        plugin.economy().recordCasino(player.getUniqueId(), net);
        if (net > 0) {
            Msg.send(player, "<green><b>Gewonnen!</b></green> " + game + ": +" + Msg.money(net));
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            if (net >= Math.max(5000, stake * 10)) {
                plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<gold><b>BIG WIN!</b></gold> <yellow>" + player.getName()
                        + "</yellow> hat bei " + game + " " + Msg.money(net) + " gewonnen!"));
            }
        } else if (net == 0) {
            Msg.send(player, "<yellow>Unentschieden</yellow> – " + game + ": Einsatz zurück.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
        } else {
            Msg.send(player, "<red>Verloren.</red> " + game + ": " + Msg.money(stake) + " weg.");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 0.8f);
        }
        drawBetPanel();
    }

    protected void backButton(int slot) {
        set(slot, Items.of(Material.ARROW, "<gray>Zurück zur Spielauswahl"), e -> {
            if (busy) return;
            new GamesMenu(plugin, player).open(player);
        });
    }

    protected boolean viewing() {
        return player.isOnline() && player.getOpenInventory().getTopInventory().getHolder(false) == this;
    }
}

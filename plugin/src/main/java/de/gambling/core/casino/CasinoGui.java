package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.gui.Gui;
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

    protected CasinoGui(GamblingCore plugin, Player player, int rows, String title) {
        super(rows, Msg.mm(title));
        this.plugin = plugin;
        this.player = player;
        this.rows = rows;
        this.bet = clamp(LAST_BET.getOrDefault(player.getUniqueId(), minBet() * 10));
    }

    protected long minBet() { return plugin.getConfig().getLong("casino.min-bet", 10); }
    protected long maxBet() { return plugin.getConfig().getLong("casino.max-bet", 100000); }

    protected long clamp(long v) {
        return Math.max(minBet(), Math.min(maxBet(), v));
    }

    protected long balance() {
        return plugin.economy().balance(player.getUniqueId());
    }

    /** Einsatz-Leiste in der letzten Reihe. */
    protected void drawBetPanel() {
        int b = (rows - 1) * 9;
        chip(b, Material.RED_CONCRETE, -1000);
        chip(b + 1, Material.RED_TERRACOTTA, -100);
        chip(b + 2, Material.PINK_TERRACOTTA, -10);
        set(b + 3, Items.of(Material.IRON_NUGGET, "<red>Halbieren"), e -> changeBet(bet / 2));
        ItemStack display = Items.glow(Items.of(Material.GOLD_INGOT, "<gold><b>Einsatz: " + Msg.money(bet) + "</b>",
                "Kontostand: " + Msg.money(balance()),
                "Min " + Msg.coins(minBet()) + " • Max " + Msg.coins(maxBet()),
                "",
                "<dark_gray>Linksklick: Max (All-in)",
                "<dark_gray>Rechtsklick: Minimum"));
        set(b + 4, display, e -> changeBet(e.isRightClick() ? minBet() : Math.min(maxBet(), balance())));
        set(b + 5, Items.of(Material.GOLD_NUGGET, "<green>Verdoppeln"), e -> changeBet(bet * 2));
        chip(b + 6, Material.LIME_TERRACOTTA, 10);
        chip(b + 7, Material.GREEN_TERRACOTTA, 100);
        chip(b + 8, Material.GREEN_CONCRETE, 1000);
    }

    private void chip(int slot, Material m, long delta) {
        String label = (delta > 0 ? "<green>+" : "<red>") + Msg.coins(delta);
        set(slot, Items.of(m, label, "<dark_gray>Shift-Klick: x10"), e -> changeBet(bet + (e.isShiftClick() ? delta * 10 : delta)));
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

package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.SlotMachine;
import de.gambling.core.casino.logic.SlotMachine.Symbol;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;

public final class SlotsGui extends CasinoGui {

    private static final int[] REEL_COLUMNS = {2, 4, 6};

    public SlotsGui(GamblingCore plugin, Player player) {
        super(plugin, player, "slots", "<b>Slots</b>");
        for (int c : REEL_COLUMNS) {
            for (int row = 0; row < 3; row++) set(row * 9 + c, symbolItem(SlotMachine.roll(RNG)));
        }
        set(9, Items.of(Material.LIME_STAINED_GLASS_PANE, "<green>▶ Gewinnlinie"));
        set(17, Items.of(Material.LIME_STAINED_GLASS_PANE, "<green>Gewinnlinie ◀"));
        set(40, Items.glow(Items.of(Material.LEVER, "<gold><b>DREHEN!</b>", "Einsatz wird abgebucht")), e -> spin());
        List<String> lore = new ArrayList<>();
        lore.add("<white>3 gleiche / 2 gleiche:");
        for (Symbol s : Symbol.values()) {
            lore.add(name(s) + " <gray>" + fmt(s.triple) + "x / " + (s.pair > 0 ? fmt(s.pair) + "x" : "-"));
        }
        set(36, Items.of(Material.BOOK, "<yellow>Gewinntabelle", lore.toArray(String[]::new)));
        backButton(44);
        drawBetPanel();
        fill(filler());
    }

    private static String fmt(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d).replace('.', ',');
    }

    static Material mat(Symbol s) {
        return switch (s) {
            case COAL -> Material.COAL;
            case IRON -> Material.IRON_INGOT;
            case GOLD -> Material.GOLD_INGOT;
            case EMERALD -> Material.EMERALD;
            case DIAMOND -> Material.DIAMOND;
            case STAR -> Material.NETHER_STAR;
        };
    }

    static String name(Symbol s) {
        return switch (s) {
            case COAL -> "<dark_gray>Kohle";
            case IRON -> "<white>Eisen";
            case GOLD -> "<gold>Gold";
            case EMERALD -> "<green>Smaragd";
            case DIAMOND -> "<aqua>Diamant";
            case STAR -> "<light_purple><b>Netherstern</b>";
        };
    }

    private ItemStack symbolItem(Symbol s) {
        ItemStack it = Items.of(mat(s), name(s));
        return s == Symbol.STAR ? Items.glow(it) : it;
    }

    private void spin() {
        if (busy) return;
        long stake = bet;
        if (!takeBet(stake)) return;
        busy = true;
        Symbol[] result = {SlotMachine.roll(RNG), SlotMachine.roll(RNG), SlotMachine.roll(RNG)};
        int[] stopAt = {18, 28, 38};

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                for (int r = 0; r < 3; r++) {
                    int col = REEL_COLUMNS[r];
                    if (t < stopAt[r]) {
                        if (t % 2 == 0) {
                            // Walze rutscht eine Position nach unten
                            set(18 + col, inv.getItem(9 + col));
                            set(9 + col, inv.getItem(col));
                            set(col, symbolItem(SlotMachine.roll(RNG)));
                        }
                    } else if (t == stopAt[r]) {
                        set(col, symbolItem(SlotMachine.roll(RNG)));
                        set(9 + col, symbolItem(result[r]));
                        set(18 + col, symbolItem(SlotMachine.roll(RNG)));
                        player.playSound(player.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.8f, 1.2f);
                    }
                }
                if (t % 2 == 0 && t < stopAt[2]) player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.4f, 2f);
                if (t >= stopAt[2]) {
                    cancel();
                    busy = false;
                    long payout = SlotMachine.payout(result[0], result[1], result[2], stake);
                    if (result[0] == Symbol.STAR && result[1] == Symbol.STAR && result[2] == Symbol.STAR) {
                        plugin.jackpot().win(player, "Slot-Jackpot");
                        plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + "<light_purple><b>JACKPOT!!!</b></light_purple> <yellow>" + player.getName() + "</yellow> hat 3 Nethersterne gedreht!"));
                    }
                    settle("Slots", payout, stake);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}

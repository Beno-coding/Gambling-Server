package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.Roulette;
import de.gambling.core.gui.Gui;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class RouletteGui extends CasinoGui {

    /** Letzte Ergebnisse am Tisch (für alle gleich). */
    private static final Deque<Integer> HISTORY = new ArrayDeque<>();

    private int wheelPos = CasinoGui.RNG.nextInt(Roulette.WHEEL.length);

    public RouletteGui(GamblingCore plugin, Player player) {
        super(plugin, player, "roulette", "<b>Roulette</b>");
        draw();
    }

    private void draw() {
        drawWheel();
        set(13, Items.of(Material.HOPPER, "<yellow>▲ Kugel", "Die Zahl über dem Pfeil gewinnt"));
        betButton(19, Material.RED_WOOL, Roulette.BetType.RED, "<red>");
        betButton(20, Material.BLACK_WOOL, Roulette.BetType.BLACK, "<dark_gray>");
        betButton(21, Material.WHITE_WOOL, Roulette.BetType.EVEN, "<white>");
        betButton(22, Material.GRAY_WOOL, Roulette.BetType.ODD, "<gray>");
        betButton(23, Material.LIGHT_BLUE_WOOL, Roulette.BetType.LOW, "<aqua>");
        betButton(24, Material.BLUE_WOOL, Roulette.BetType.HIGH, "<blue>");
        set(25, Items.of(Material.NAME_TAG, "<gold><b>Auf Zahl setzen</b>", "Zahl 0-36 auswählen", "<yellow>Auszahlung 36x"),
                e -> { if (!busy) new NumberPicker().open(player); });
        betButton(28, Material.ORANGE_TERRACOTTA, Roulette.BetType.DOZEN1, "<gold>");
        betButton(29, Material.ORANGE_TERRACOTTA, Roulette.BetType.DOZEN2, "<gold>");
        betButton(30, Material.ORANGE_TERRACOTTA, Roulette.BetType.DOZEN3, "<gold>");
        betButton(32, Material.PURPLE_TERRACOTTA, Roulette.BetType.COLUMN1, "<light_purple>");
        betButton(33, Material.PURPLE_TERRACOTTA, Roulette.BetType.COLUMN2, "<light_purple>");
        betButton(34, Material.PURPLE_TERRACOTTA, Roulette.BetType.COLUMN3, "<light_purple>");
        backButton(36);
        drawHistory();
        drawBetPanel();
        fill(filler());
    }

    private void betButton(int slot, Material m, Roulette.BetType type, String color) {
        String desc = switch (type) {
            case COLUMN1 -> "1, 4, 7 ... 34";
            case COLUMN2 -> "2, 5, 8 ... 35";
            case COLUMN3 -> "3, 6, 9 ... 36";
            default -> "";
        };
        set(slot, Items.of(m, color + "<b>" + type.label + "</b>", desc, "<yellow>Auszahlung " + type.multiplier + "x", "<dark_gray>Klick = setzen & drehen"),
                e -> spin(Roulette.Bet.of(type)));
    }

    private ItemStack numberItem(int n) {
        Material m = switch (Roulette.color(n)) {
            case RED -> Material.RED_CONCRETE;
            case BLACK -> Material.BLACK_CONCRETE;
            case GREEN -> Material.LIME_CONCRETE;
        };
        String c = switch (Roulette.color(n)) {
            case RED -> "<red>";
            case BLACK -> "<dark_gray>";
            case GREEN -> "<green>";
        };
        return Items.of(m, Math.max(1, n), c + "<b>" + n + "</b>");
    }

    private void drawWheel() {
        for (int i = 0; i < 9; i++) {
            int idx = Math.floorMod(wheelPos + i - 4, Roulette.WHEEL.length);
            set(i, numberItem(Roulette.WHEEL[idx]));
        }
    }

    private void drawHistory() {
        List<String> lore = new ArrayList<>();
        for (int n : HISTORY) lore.add(switch (Roulette.color(n)) {
            case RED -> "<red>● " + n;
            case BLACK -> "<dark_gray>● " + n;
            case GREEN -> "<green>● " + n;
        });
        if (lore.isEmpty()) lore.add("Noch keine Runden");
        set(44, Items.of(Material.BOOK, "<yellow>Letzte Zahlen", lore.toArray(String[]::new)));
    }

    void spin(Roulette.Bet bet) {
        if (busy) return;
        long stake = this.bet;
        if (!takeBet(stake)) return;
        busy = true;
        int target = Roulette.spinIndex(CasinoGui.RNG);
        int steps = Roulette.WHEEL.length * 2 + Math.floorMod(target - wheelPos, Roulette.WHEEL.length);
        Msg.send(player, "Einsatz " + Msg.money(stake) + " auf <yellow>" + bet.label() + "</yellow> – rien ne va plus!");
        drawBetPanel();

        // Am Tisch: echtes Rad drehen und zuschauen lassen
        var wheel3d = plugin.tables().wheel();
        if (wheel3d != null && !wheel3d.spinning() && wheel3d.near(player.getLocation(), 9)) {
            player.closeInventory();
            player.showTitle(net.kyori.adventure.title.Title.title(Msg.mm("<gold>Rien ne va plus!"), Msg.mm("<gray>" + bet.label() + " • " + Msg.money(stake))));
            wheel3d.spin(target, () -> {
                wheelPos = target;
                drawWheel();
                int n = Roulette.WHEEL[target];
                result(bet, stake, n);
                player.showTitle(net.kyori.adventure.title.Title.title(Msg.mm(colorName(n)), Msg.mm(Roulette.wins(bet, n) ? "<green>Gewonnen!" : "<red>Verloren")));
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline() && player.getOpenInventory().getType() == org.bukkit.event.inventory.InventoryType.CRAFTING
                            && plugin.worlds().casino().equals(player.getWorld())) open(player);
                }, 40L);
            });
            return;
        }

        new BukkitRunnable() {
            int done = 0;
            int wait = 0;

            @Override
            public void run() {
                if (wait-- > 0) return;
                wheelPos = Math.floorMod(wheelPos + 1, Roulette.WHEEL.length);
                done++;
                drawWheel();
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.8f);
                int left = steps - done;
                wait = left > 25 ? 0 : left > 12 ? 1 : left > 5 ? 3 : 5;
                if (done >= steps) {
                    cancel();
                    result(bet, stake, Roulette.WHEEL[wheelPos]);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private static String colorName(int n) {
        return switch (Roulette.color(n)) {
            case RED -> "<red><b>" + n + " Rot</b>";
            case BLACK -> "<dark_gray><b>" + n + " Schwarz</b>";
            case GREEN -> "<green><b>0 Grün</b>";
        };
    }

    private void result(Roulette.Bet bet, long stake, int n) {
        HISTORY.addFirst(n);
        while (HISTORY.size() > 10) HISTORY.removeLast();
        busy = false;
        Msg.send(player, "Die Kugel fällt auf " + colorName(n));
        settle("Roulette", Roulette.payout(bet, n, stake), stake);
        drawHistory();
    }

    /** Untermenü zur Zahlenwahl. */
    private final class NumberPicker extends Gui {
        NumberPicker() {
            super(6, Msg.mm("<dark_red>Roulette – Zahl wählen"));
            for (int n = 0; n <= 36; n++) {
                final int num = n;
                set(n, numberItem(n), e -> {
                    RouletteGui.this.open(player);
                    spin(Roulette.Bet.number(num));
                });
            }
            set(49, Items.of(Material.ARROW, "<gray>Zurück"), e -> RouletteGui.this.open(player));
            fill(filler());
        }
    }
}

package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

public final class CoinflipGui extends CasinoGui {

    private final ItemStack heads = Items.glow(Items.of(Material.GOLD_BLOCK, "<gold><b>KOPF</b>"));
    private final ItemStack tails = Items.of(Material.IRON_BLOCK, "<white><b>ZAHL</b>");

    public CoinflipGui(GamblingCore plugin, Player player) {
        super(plugin, player, 6, "<gold><b>Münzwurf</b>");
        double mult = plugin.getConfig().getDouble("casino.coinflip-multiplier", 1.95);
        String m = String.valueOf(mult).replace('.', ',');
        set(20, Items.of(Material.GOLD_BLOCK, "<gold><b>Kopf</b>", "<yellow>Auszahlung " + m + "x", "<dark_gray>Klick = werfen"), e -> flip(true));
        set(24, Items.of(Material.IRON_BLOCK, "<white><b>Zahl</b>", "<yellow>Auszahlung " + m + "x", "<dark_gray>Klick = werfen"), e -> flip(false));
        set(13, Items.of(Material.SUNFLOWER, "<yellow>Die Münze"));
        backButton(36);
        drawBetPanel();
        fill(Items.filler());
    }

    private void flip(boolean pickHeads) {
        if (busy) return;
        long stake = bet;
        if (!takeBet(stake)) return;
        busy = true;
        boolean resultHeads = RNG.nextBoolean();
        int flips = 14 + (resultHeads ? 0 : 1);
        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                i++;
                boolean showHeads = i % 2 == 0;
                set(13, showHeads ? heads : tails);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.5f + (i % 2) * 0.2f);
                if (i >= flips) {
                    cancel();
                    busy = false;
                    Msg.send(player, "Die Münze zeigt: " + (resultHeads ? "<gold><b>KOPF</b>" : "<white><b>ZAHL</b>"));
                    double mult = plugin.getConfig().getDouble("casino.coinflip-multiplier", 1.95);
                    long payout = pickHeads == resultHeads ? (long) Math.floor(stake * mult) : 0;
                    settle("Münzwurf", payout, stake);
                }
            }
        }.runTaskTimer(plugin, 1L, 3L);
    }
}

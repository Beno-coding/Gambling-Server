package de.gambling.core.casino;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.logic.BaccaratRound;
import de.gambling.core.casino.logic.Card;
import de.gambling.core.casino.logic.Shoe;
import de.gambling.core.util.Items;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;

public final class BaccaratGui extends CasinoGui {

    private final Shoe shoe = new Shoe(8, CasinoGui.RNG);

    public BaccaratGui(GamblingCore plugin, Player player) {
        super(plugin, player, 6, "<dark_blue><b>Baccarat</b>");
        set(0, Items.of(Material.BLUE_BANNER, "<aqua><b>Spieler</b>"));
        set(5, Items.of(Material.RED_BANNER, "<red><b>Bank</b>"));
        set(20, Items.of(Material.BLUE_WOOL, "<aqua><b>Auf Spieler</b>", "<yellow>Auszahlung 2x", "<dark_gray>Klick = setzen & austeilen"),
                e -> play(BaccaratRound.Side.PLAYER));
        set(22, Items.of(Material.LIME_WOOL, "<green><b>Unentschieden</b>", "<yellow>Auszahlung 9x", "<dark_gray>Klick = setzen & austeilen"),
                e -> play(BaccaratRound.Side.TIE));
        set(24, Items.of(Material.RED_WOOL, "<red><b>Auf Bank</b>", "<yellow>Auszahlung 1,95x", "<gray>(5% Kommission)", "<dark_gray>Klick = setzen & austeilen"),
                e -> play(BaccaratRound.Side.BANKER));
        set(40, Items.of(Material.BOOK, "<yellow>Regeln",
                "Wer näher an 9 ist, gewinnt.",
                "Bilder & 10 zählen 0, Ass zählt 1.",
                "Nur die Einerstelle zählt (7+8 = 5).",
                "Bei Unentschieden: Spieler/Bank-Wetten zurück."));
        backButton(36);
        drawBetPanel();
        fill(Items.filler());
    }

    private void play(BaccaratRound.Side side) {
        if (busy) return;
        long stake = bet;
        if (!takeBet(stake)) return;
        busy = true;
        shoe.maybeReshuffle();
        BaccaratRound r = new BaccaratRound(shoe);
        for (int s : new int[]{1, 2, 3, 6, 7, 8, 11, 16}) set(s, Items.filler());

        // Reihenfolge des Austeilens: S, B, S, B, (S3), (B3)
        List<int[]> order = new ArrayList<>();
        order.add(new int[]{0, 0});
        order.add(new int[]{1, 0});
        order.add(new int[]{0, 1});
        order.add(new int[]{1, 1});
        if (r.player().size() > 2) order.add(new int[]{0, 2});
        if (r.banker().size() > 2) order.add(new int[]{1, 2});

        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                if (i < order.size()) {
                    int[] o = order.get(i++);
                    List<Card> hand = o[0] == 0 ? r.player() : r.banker();
                    set((o[0] == 0 ? 1 : 6) + o[1], CardItems.card(hand.get(o[1])));
                    player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 1f);
                    return;
                }
                cancel();
                set(11, Items.of(Material.OAK_SIGN, "<aqua>Spieler: <white>" + r.playerTotal()));
                set(16, Items.of(Material.OAK_SIGN, "<red>Bank: <white>" + r.bankerTotal()));
                busy = false;
                String res = switch (r.result()) {
                    case PLAYER -> "<aqua><b>Spieler gewinnt</b>";
                    case BANKER -> "<red><b>Bank gewinnt</b>";
                    case TIE -> "<green><b>Unentschieden</b>";
                };
                Msg.send(player, res + " <gray>(" + r.playerTotal() + " : " + r.bankerTotal() + ")");
                settle("Baccarat", r.payout(side, stake), stake);
            }
        }.runTaskTimer(plugin, 5L, 12L);
    }
}

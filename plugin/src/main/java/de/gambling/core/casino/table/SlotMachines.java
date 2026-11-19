package de.gambling.core.casino.table;

import de.gambling.core.GamblingCore;
import de.gambling.core.casino.CasinoGui;
import de.gambling.core.casino.logic.SlotMachine;
import de.gambling.core.casino.logic.SlotMachine.Symbol;
import de.gambling.core.util.Msg;
import de.gambling.core.world.CasinoBuilder;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Die Slot-Automaten an der Nordwand: Walzen drehen sich sichtbar vorne am Gerät. */
public final class SlotMachines {

    private final GamblingCore plugin;
    private final List<Machine> machines = new ArrayList<>();

    public SlotMachines(GamblingCore plugin) {
        this.plugin = plugin;
    }

    public void start(World w) {
        for (int[] sl : CasinoBuilder.SLOTS) machines.add(new Machine(w, sl[0], sl[1]));
    }

    public void stop() {
        for (Machine m : machines) m.remove();
        machines.clear();
    }

    /** Nächster Automat zu einer Position (max. 2 Blöcke). */
    public Machine at(Location l) {
        Machine best = null;
        double bd = 4;
        for (Machine m : machines) {
            double d = m.center().distanceSquared(l);
            if (d < bd) { bd = d; best = m; }
        }
        return best;
    }

    public static ItemStack symbol(Symbol s) {
        Material m = switch (s) {
            case COAL -> Material.COAL;
            case IRON -> Material.IRON_INGOT;
            case GOLD -> Material.GOLD_INGOT;
            case EMERALD -> Material.EMERALD;
            case DIAMOND -> Material.DIAMOND;
            case STAR -> Material.NETHER_STAR;
        };
        return new ItemStack(m);
    }

    public final class Machine {
        final World w;
        final int x, z;
        final ItemDisplay[] reels = new ItemDisplay[3];
        TextDisplay screen;
        boolean busy;

        Machine(World w, int x, int z) {
            this.w = w;
            this.x = x;
            this.z = z;
            for (int i = 0; i < 3; i++) {
                reels[i] = Fx.item(reelLoc(i), symbol(SlotMachine.roll(CasinoGui.RNG)), new org.joml.Quaternionf(), 0.3f);
                reels[i].setTeleportDuration(0);
            }
            screen = Fx.text(new Location(w, x + 0.5, CasinoBuilder.FLOOR + 3.25, z + 1.05), Msg.mm("<gold>⛃ <yellow>Bereit"), 0.45f);
            screen.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
            screen.setRotation(0f, 0f);
        }

        Location center() {
            return new Location(w, x + 0.5, CasinoBuilder.FLOOR + 2, z + 0.5);
        }

        Location reelLoc(int i) {
            return new Location(w, x + 0.2 + i * 0.3, CasinoBuilder.FLOOR + 2.5, z + 1.04);
        }

        void remove() {
            for (ItemDisplay d : reels) if (d != null) d.remove();
            if (screen != null) screen.remove();
        }

        public void spin(Player p) {
            if (busy) {
                Msg.send(p, "<red>Der Automat läuft gerade.");
                return;
            }
            long stake = CasinoGui.lastBet(plugin, p);
            if (!plugin.economy().withdraw(p.getUniqueId(), stake)) {
                Msg.send(p, "<red>Nicht genug Coins für " + Msg.money(stake) + ". <gray>(Shift-Klick = Einsatz ändern)");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            busy = true;
            plugin.jackpot().onBet(p, stake);
            Symbol[] result = {SlotMachine.roll(CasinoGui.RNG), SlotMachine.roll(CasinoGui.RNG), SlotMachine.roll(CasinoGui.RNG)};
            int[] stopAt = {20, 32, 44};
            screen.text(Msg.mm("<yellow>" + p.getName() + "\n<gold>" + Msg.money(stake)));
            w.playSound(center(), Sound.BLOCK_LEVER_CLICK, 1f, 1f);

            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    t++;
                    for (int r = 0; r < 3; r++) {
                        if (t < stopAt[r]) {
                            if (t % 2 == 0) reels[r].setItemStack(symbol(SlotMachine.roll(CasinoGui.RNG)));
                        } else if (t == stopAt[r]) {
                            reels[r].setItemStack(symbol(result[r]));
                            w.playSound(center(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.8f, 1.2f);
                        }
                    }
                    if (t % 3 == 0 && t < stopAt[2]) w.playSound(center(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.4f, 2f);
                    if (t >= stopAt[2]) {
                        cancel();
                        busy = false;
                        finish(p, result, stake);
                    }
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }

        private void finish(Player p, Symbol[] r, long stake) {
            long payout = SlotMachine.payout(r[0], r[1], r[2], stake);
            if (payout > 0) plugin.economy().deposit(p.getUniqueId(), payout);
            long net = payout - stake;
            plugin.economy().recordCasino(p.getUniqueId(), net);
            boolean jackpot = r[0] == Symbol.STAR && r[1] == Symbol.STAR && r[2] == Symbol.STAR;
            if (jackpot && p.isOnline()) plugin.jackpot().win(p, "Slot-Jackpot");
            if (net > 0) {
                screen.text(Msg.mm((jackpot ? "<light_purple><b>JACKPOT!</b>" : "<green><b>GEWINN!</b>") + "\n<gold>+" + Msg.money(net)));
                w.spawnParticle(jackpot ? Particle.TOTEM_OF_UNDYING : Particle.HAPPY_VILLAGER, center().add(0, 0.6, 0.8), jackpot ? 80 : 15, 0.4, 0.4, 0.2);
                w.playSound(center(), jackpot ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
                if (jackpot || net >= Math.max(5000, stake * 10)) {
                    plugin.getServer().broadcast(Msg.mm(Msg.PREFIX + (jackpot ? "<light_purple><b>JACKPOT!!!</b></light_purple> " : "<gold><b>BIG WIN!</b></gold> ")
                            + "<yellow>" + p.getName() + "</yellow> gewinnt " + Msg.money(net) + " am Slot-Automaten!"));
                }
            } else if (net == 0) {
                screen.text(Msg.mm("<yellow>Einsatz zurück"));
            } else {
                screen.text(Msg.mm("<red>Leider nichts\n<gray>Nochmal?"));
            }
            if (p.isOnline()) {
                p.sendActionBar(Msg.mm(net > 0 ? "<green>+" + Msg.money(net) : net == 0 ? "<yellow>±0" : "<red>-" + Msg.coins(stake) + " ⛃"));
                if (net > 0) p.showTitle(Title.title(Msg.mm(jackpot ? "<light_purple><b>JACKPOT!</b>" : "<green><b>Gewonnen!</b>"),
                        Msg.mm("<gold>+" + Msg.money(net)), Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1200), Duration.ofMillis(300))));
            }
        }
    }
}

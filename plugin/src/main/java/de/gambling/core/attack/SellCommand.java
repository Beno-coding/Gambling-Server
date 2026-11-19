package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Msg;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** /sell [hand|all] – Items gegen Coins verkaufen (nur in der Gambling-Attack Welt). */
public final class SellCommand implements CommandExecutor, TabCompleter {

    private final GamblingCore plugin;

    public SellCommand(GamblingCore plugin) {
        this.plugin = plugin;
    }

    private long price(ItemStack it) {
        if (it == null || it.isEmpty()) return 0;
        // Umbenannte/verzauberte Items nicht versehentlich verkaufen
        if (it.hasItemMeta() && (it.getItemMeta().hasDisplayName() || it.getItemMeta().hasEnchants())) return 0;
        return plugin.getConfig().getLong("sell-prices." + it.getType().name(), 0);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        if (!plugin.worlds().isAttack(p.getWorld())) {
            Msg.send(p, "<red>Verkaufen geht nur in der Gambling-Attack Welt.");
            return true;
        }
        boolean all = args.length > 0 && args[0].equalsIgnoreCase("all");
        long total = 0;
        int count = 0;
        if (all) {
            ItemStack[] contents = p.getInventory().getStorageContents();
            for (int i = 0; i < contents.length; i++) {
                long pr = price(contents[i]);
                if (pr <= 0) continue;
                total += pr * contents[i].getAmount();
                count += contents[i].getAmount();
                contents[i] = null;
            }
            p.getInventory().setStorageContents(contents);
        } else {
            ItemStack hand = p.getInventory().getItemInMainHand();
            long pr = price(hand);
            if (pr <= 0) {
                Msg.send(p, "<red>Dieses Item kann man nicht verkaufen." + (hand.getType() == Material.AIR ? " (Hand ist leer)" : ""));
                return true;
            }
            total = pr * hand.getAmount();
            count = hand.getAmount();
            p.getInventory().setItemInMainHand(null);
        }
        if (total == 0) {
            Msg.send(p, "<red>Nichts Verkaufbares im Inventar.");
            return true;
        }
        plugin.economy().deposit(p.getUniqueId(), total);
        plugin.quests().add(p, Quests.Type.SELL, (int) Math.min(Integer.MAX_VALUE, total));
        Msg.send(p, "Verkauft: <yellow>" + count + " Items</yellow> für " + Msg.money(total) + ". Kontostand: " + Msg.money(plugin.economy().balance(p.getUniqueId())));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 ? List.of("hand", "all") : List.of();
    }
}

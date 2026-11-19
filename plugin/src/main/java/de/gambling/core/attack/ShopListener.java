package de.gambling.core.attack;

import de.gambling.core.GamblingCore;
import de.gambling.core.util.Keys;
import de.gambling.core.util.Msg;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Container;
import org.bukkit.block.Sign;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Base64;
import java.util.UUID;

/**
 * Kisten-Shops: Wandschild an eine Kiste/Fass, Item in der Hand, Schild beschriften:
 * <pre>
 *   [Shop]
 *   Verkauf 16        (oder: Ankauf 16)
 *   100               (Preis in Coins)
 * </pre>
 * Verkauf = Kunden kaufen aus der Kiste. Ankauf = Kunden verkaufen an dich (du zahlst).
 */
public final class ShopListener implements Listener {

    static NamespacedKey OWNER, ITEM, AMOUNT, PRICE, MODE;

    private final GamblingCore plugin;

    public ShopListener(GamblingCore plugin) {
        this.plugin = plugin;
        OWNER = new NamespacedKey(plugin, "shop_owner");
        ITEM = new NamespacedKey(plugin, "shop_item");
        AMOUNT = new NamespacedKey(plugin, "shop_amount");
        PRICE = new NamespacedKey(plugin, "shop_price");
        MODE = new NamespacedKey(plugin, "shop_mode");
    }

    public static boolean isShop(Block b) {
        return OWNER != null && b.getState() instanceof Sign s && s.getPersistentDataContainer().has(OWNER, PersistentDataType.STRING);
    }

    private static Block attached(Block sign) {
        if (!(sign.getBlockData() instanceof WallSign ws)) return null;
        Block b = sign.getRelative(ws.getFacing().getOppositeFace());
        return b.getState() instanceof Container ? b : null;
    }

    /** Shop-Schild an einem Container finden. */
    private static Sign shopOf(Block container) {
        for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block s = container.getRelative(f);
            if (isShop(s) && container.equals(attached(s))) return (Sign) s.getState();
        }
        return null;
    }

    private static String plain(net.kyori.adventure.text.Component c) {
        return c == null ? "" : PlainTextComponentSerializer.plainText().serialize(c).trim();
    }

    // ------------------------------------------------------------------ Anlegen

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCreate(SignChangeEvent e) {
        if (!plain(e.line(0)).equalsIgnoreCase("[shop]")) return;
        Player p = e.getPlayer();
        if (!plugin.worlds().isAttack(p.getWorld())) return;
        Block container = attached(e.getBlock());
        if (container == null) {
            Msg.send(p, "<red>Das Schild muss an einer Kiste oder einem Fass hängen.");
            return;
        }
        String[] l1 = plain(e.line(1)).toLowerCase().split("\\s+");
        boolean sell;
        int amount;
        long price;
        try {
            sell = !(l1[0].startsWith("ank") || l1[0].startsWith("buy") || l1[0].startsWith("kauf"));
            amount = Integer.parseInt(l1[l1.length - 1]);
            price = Long.parseLong(plain(e.line(2)).replaceAll("[^0-9]", ""));
        } catch (Exception ex) {
            Msg.send(p, "<red>Format: Zeile 2 <yellow>Verkauf 16</yellow> oder <yellow>Ankauf 16</yellow>, Zeile 3 <yellow>Preis</yellow>.");
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) {
            Msg.send(p, "<red>Halte beim Beschriften das Item in der Hand, das der Shop handeln soll.");
            return;
        }
        if (amount < 1 || amount > 64 * 27 || price < 1) {
            Msg.send(p, "<red>Menge 1–1728, Preis mindestens 1.");
            return;
        }
        ItemStack template = hand.clone();
        template.setAmount(1);
        String itemName = template.getType().name().toLowerCase().replace('_', ' ');
        e.line(0, Msg.mm("<dark_blue><b>[Shop]"));
        e.line(1, Msg.mm((sell ? "<dark_green>Verkauf " : "<dark_red>Ankauf ") + amount + "x"));
        e.line(2, Msg.mm("<black>" + (itemName.length() > 15 ? itemName.substring(0, 15) : itemName)));
        e.line(3, Msg.mm("<gold>" + price + " ⛃ <dark_gray>" + p.getName()));
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!(e.getBlock().getState() instanceof Sign s)) return;
            PersistentDataContainer pdc = s.getPersistentDataContainer();
            pdc.set(OWNER, PersistentDataType.STRING, p.getUniqueId().toString());
            pdc.set(ITEM, PersistentDataType.STRING, Base64.getEncoder().encodeToString(template.serializeAsBytes()));
            pdc.set(AMOUNT, PersistentDataType.INTEGER, amount);
            pdc.set(PRICE, PersistentDataType.LONG, price);
            pdc.set(MODE, PersistentDataType.STRING, sell ? "sell" : "buy");
            s.setWaxed(true);
            s.update();
        });
        Msg.send(p, "<green>Shop erstellt!</green> " + (sell ? "Kunden kaufen " : "Kunden verkaufen dir ") + amount + "x " + itemName + " für " + Msg.money(price) + ".");
    }

    // ------------------------------------------------------------------ Handeln

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null || e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (!isShop(b)) return;
        e.setCancelled(true);
        Sign s = (Sign) b.getState();
        PersistentDataContainer pdc = s.getPersistentDataContainer();
        UUID owner = UUID.fromString(pdc.get(OWNER, PersistentDataType.STRING));
        Player p = e.getPlayer();
        Block cb = attached(b);
        if (cb == null) {
            Msg.send(p, "<red>Die Shop-Kiste fehlt.");
            return;
        }
        if (owner.equals(p.getUniqueId())) {
            Msg.send(p, "Das ist dein Shop. <gray>Fülle die Kiste, Kunden klicken aufs Schild.");
            return;
        }
        ItemStack template = ItemStack.deserializeBytes(Base64.getDecoder().decode(pdc.get(ITEM, PersistentDataType.STRING)));
        int amount = pdc.get(AMOUNT, PersistentDataType.INTEGER);
        long price = pdc.get(PRICE, PersistentDataType.LONG);
        boolean sell = "sell".equals(pdc.get(MODE, PersistentDataType.STRING));
        Inventory chest = ((Container) cb.getState()).getInventory();
        String ownerName = plugin.economy().name(owner);

        if (sell) {
            if (count(chest, template) < amount) { Msg.send(p, "<red>Der Shop ist leer."); return; }
            if (!fits(p.getInventory(), template, amount)) { Msg.send(p, "<red>Dein Inventar ist voll."); return; }
            if (!plugin.economy().withdraw(p.getUniqueId(), price)) { Msg.send(p, "<red>Du brauchst " + Msg.money(price) + "."); return; }
            remove(chest, template, amount);
            give(p.getInventory(), template, amount);
            plugin.economy().ensure(owner, null);
            plugin.economy().deposit(owner, price);
            Msg.send(p, "Gekauft: <yellow>" + amount + "x</yellow> für " + Msg.money(price) + " bei <yellow>" + ownerName);
            notifyOwner(owner, "<yellow>" + p.getName() + "</yellow> hat " + amount + "x bei dir gekauft: +" + Msg.money(price));
        } else {
            if (count(p.getInventory(), template) < amount) { Msg.send(p, "<red>Du hast nicht genug davon."); return; }
            if (!fits(chest, template, amount)) { Msg.send(p, "<red>Die Shop-Kiste ist voll."); return; }
            if (!plugin.economy().withdraw(owner, price)) { Msg.send(p, "<red>" + ownerName + " hat nicht genug Coins für den Ankauf."); return; }
            remove(p.getInventory(), template, amount);
            give(chest, template, amount);
            plugin.economy().deposit(p.getUniqueId(), price);
            Msg.send(p, "Verkauft: <yellow>" + amount + "x</yellow> für " + Msg.money(price) + " an <yellow>" + ownerName);
            notifyOwner(owner, "<yellow>" + p.getName() + "</yellow> hat dir " + amount + "x verkauft: -" + Msg.money(price));
        }
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
    }

    private void notifyOwner(UUID owner, String msg) {
        Player o = plugin.getServer().getPlayer(owner);
        if (o != null) Msg.send(o, "<gold>[Shop]</gold> " + msg);
    }

    static int count(Inventory inv, ItemStack t) {
        int n = 0;
        for (ItemStack it : inv.getStorageContents()) if (it != null && it.isSimilar(t)) n += it.getAmount();
        return n;
    }

    static boolean fits(Inventory inv, ItemStack t, int amount) {
        int space = 0;
        for (ItemStack it : inv.getStorageContents()) {
            if (it == null || it.getType() == Material.AIR) space += t.getMaxStackSize();
            else if (it.isSimilar(t)) space += t.getMaxStackSize() - it.getAmount();
        }
        return space >= amount;
    }

    static void remove(Inventory inv, ItemStack t, int amount) {
        ItemStack[] c = inv.getStorageContents();
        for (int i = 0; i < c.length && amount > 0; i++) {
            if (c[i] == null || !c[i].isSimilar(t)) continue;
            int take = Math.min(amount, c[i].getAmount());
            c[i].setAmount(c[i].getAmount() - take);
            if (c[i].getAmount() <= 0) c[i] = null;
            amount -= take;
        }
        inv.setStorageContents(c);
    }

    static void give(Inventory inv, ItemStack t, int amount) {
        while (amount > 0) {
            ItemStack s = t.clone();
            s.setAmount(Math.min(amount, t.getMaxStackSize()));
            amount -= s.getAmount();
            inv.addItem(s);
        }
    }

    // ------------------------------------------------------------------ Schutz

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Sign shop = isShop(b) ? (Sign) b.getState() : (b.getState() instanceof Container ? shopOf(b) : null);
        if (shop == null) return;
        String owner = shop.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING);
        if (!e.getPlayer().getUniqueId().toString().equals(owner) && !e.getPlayer().hasPermission("gambling.admin")) {
            e.setCancelled(true);
            Msg.send(e.getPlayer(), "<red>Das ist ein Shop von " + plugin.economy().name(UUID.fromString(owner)) + ".");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!(e.getInventory().getHolder(false) instanceof Container c)) return;
        Sign shop = shopOf(c.getBlock());
        if (shop == null) return;
        String owner = shop.getPersistentDataContainer().get(OWNER, PersistentDataType.STRING);
        if (!p.getUniqueId().toString().equals(owner) && !p.hasPermission("gambling.admin")) {
            e.setCancelled(true);
            Msg.send(p, "<red>Shop-Kiste – klick aufs Schild zum Handeln.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryMoveItemEvent e) {
        if (e.getSource().getHolder(false) instanceof Container c && shopOf(c.getBlock()) != null) e.setCancelled(true);
    }
}

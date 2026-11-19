package de.gambling.core.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Basis für alle Kisten-Menüs. Klicks werden immer abgebrochen, Aktionen pro Slot. */
public abstract class Gui implements InventoryHolder {

    protected final Inventory inv;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();

    protected Gui(int rows, Component title) {
        this.inv = Bukkit.createInventory(this, rows * 9, title);
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    public void set(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        inv.setItem(slot, item);
        if (action != null) actions.put(slot, action);
        else actions.remove(slot);
    }

    public void set(int slot, ItemStack item) {
        set(slot, item, null);
    }

    public void clearSlot(int slot) {
        inv.setItem(slot, null);
        actions.remove(slot);
    }

    public void fill(ItemStack item) {
        for (int i = 0; i < inv.getSize(); i++) if (inv.getItem(i) == null) inv.setItem(i, item);
    }

    void handleClick(InventoryClickEvent e) {
        e.setCancelled(true);
        if (e.getClickedInventory() != inv) return;
        var a = actions.get(e.getRawSlot());
        if (a != null) a.accept(e);
    }

    /** Wird aufgerufen, wenn der Spieler das Menü schließt. */
    public void onClose(Player p) {}

    public void open(Player p) {
        p.openInventory(inv);
    }
}

package de.pvpcore;

import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Kleines Klick-Menü-Framework. */
public class Menu implements InventoryHolder {
    private final Inventory inventory;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();
    private int next = 0;

    public Menu(String title, int rows) {
        inventory = Bukkit.createInventory(this, rows * 9, Util.mm(title));
    }
    public Menu set(int slot, ItemStack item, Consumer<ClickType> action) {
        inventory.setItem(slot, item);
        if (action != null) actions.put(slot, action);
        return this;
    }
    public Menu add(ItemStack item, Consumer<ClickType> action) {
        if (next < inventory.getSize()) set(next++, item, action);
        return this;
    }
    public void open(Player p) {
        ItemStack pane = Util.item(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < inventory.getSize(); i++) if (inventory.getItem(i) == null) inventory.setItem(i, pane);
        p.openInventory(inventory);
    }
    public void click(int slot, ClickType type) {
        Consumer<ClickType> a = actions.get(slot);
        if (a != null) a.accept(type);
    }
    @Override public Inventory getInventory() { return inventory; }
}

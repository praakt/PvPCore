package de.pvpcore;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public final class Kit {
    public final String name;
    public ItemStack[] items = new ItemStack[41];
    public boolean destructible, ranked;
    public Kit(String name) { this.name = name; }

    public ItemStack icon() {
        for (ItemStack i : items) if (i != null && !i.getType().isAir()) return i.clone();
        return new ItemStack(Material.IRON_SWORD);
    }
    /** Spieler-Sortierung nur verwenden, wenn sie exakt dieselben Items enthält. */
    public ItemStack[] layoutFor(Profile p) {
        ItemStack[] own = p.layouts.get(name);
        ItemStack[] source = own != null && count(own).equals(count(items)) ? own : items;
        ItemStack[] copy = new ItemStack[41];
        for (int i = 0; i < 41; i++) copy[i] = source[i] == null ? null : source[i].clone();
        return copy;
    }
    private static Map<ItemStack, Integer> count(ItemStack[] array) {
        Map<ItemStack, Integer> map = new HashMap<>();
        for (ItemStack i : array) if (i != null && !i.getType().isAir()) map.merge(i.asOne(), i.getAmount(), Integer::sum);
        return map;
    }
}

package de.pvpcore;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Spieler sortieren die Items eines Kits um. Nichts kann hinzugefügt oder entnommen werden. */
public final class KitEditor implements InventoryHolder {
    private final Inventory inv;
    private final Kit kit;
    private final Profile profile;

    public KitEditor(Kit kit, Profile profile) {
        this.kit = kit;
        this.profile = profile;
        inv = Bukkit.createInventory(this, 54, Util.mm("<dark_aqua>Kit anpassen: " + kit.name));
        ItemStack[] items = kit.layoutFor(profile);
        for (int slot = 0; slot < 54; slot++) {
            int i = index(slot);
            if (i >= 0) inv.setItem(slot, items[i]);
            else inv.setItem(slot, Util.item(Material.BLACK_STAINED_GLASS_PANE, "<dark_gray>Oben Inventar, Mitte Hotbar"));
        }
    }
    /** GUI-Slot zu Inventar-Index, -1 = Deko. */
    private static int index(int slot) {
        if (slot < 27) return slot + 9;
        if (slot >= 36 && slot < 45) return slot - 36;
        if (slot >= 45 && slot < 49) return 36 + (slot - 45);
        if (slot == 49) return 40;
        return -1;
    }
    public void click(InventoryClickEvent e) {
        int s = e.getRawSlot();
        boolean editable = s >= 0 && s < 54 && index(s) >= 0 && !(s >= 45 && s < 49);
        boolean simple = e.getClick().isLeftClick() || e.getClick().isRightClick();
        if (!editable || !simple || e.getClick().isShiftClick()) e.setCancelled(true);
    }
    public void close(Player p) {
        ItemStack cursor = p.getItemOnCursor();
        if (!cursor.getType().isAir()) {
            for (int s = 0; s < 45; s++) {
                ItemStack there = inv.getItem(s);
                if (index(s) >= 0 && (there == null || there.getType().isAir())) { inv.setItem(s, cursor.clone()); break; }
            }
            p.setItemOnCursor(null);
        }
        ItemStack[] result = new ItemStack[41];
        for (int slot = 0; slot < 54; slot++) if (index(slot) >= 0) result[index(slot)] = inv.getItem(slot);
        profile.layouts.put(kit.name, result);
        Util.msg(p, "<green>Kit-Sortierung gespeichert.");
    }
    @Override public Inventory getInventory() { return inv; }
}

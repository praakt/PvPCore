package de.pvpcore;

import java.time.Duration;
import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class Util {
    public static final String BRAND = "<gradient:#00e5ff:#7c4dff><b>PvPCore</b></gradient>";
    public static Component mm(String s) { return MiniMessage.miniMessage().deserialize(s); }
    public static void msg(CommandSender to, String s) { to.sendMessage(mm(BRAND + " <dark_gray>» <gray>" + s)); }
    public static void title(Player p, String big, String small) {
        p.showTitle(Title.title(mm(big), mm(small),
            Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1200), Duration.ofMillis(300))));
    }
    public static ItemStack item(ItemStack base, String name, String... lore) {
        ItemStack stack = base.clone();
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(mm(name).decoration(TextDecoration.ITALIC, false));
        List<Component> lines = new ArrayList<>();
        for (String l : lore) lines.add(mm("<gray>" + l).decoration(TextDecoration.ITALIC, false));
        meta.lore(lines);
        stack.setItemMeta(meta);
        return stack;
    }
    public static ItemStack item(Material m, String name, String... lore) { return item(new ItemStack(m), name, lore); }
}

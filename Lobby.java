package de.pvpcore;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.*;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.*;

/** Lobby-Items, Scoreboard, Tab-Liste und Namensanzeige. */
public final class Lobby {
    private final PvPCore plugin;
    public Lobby(PvPCore plugin) { this.plugin = plugin; }

    public void send(Player p) {
        if (p.isDead()) return;
        p.closeInventory();
        p.setGameMode(GameMode.ADVENTURE);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
        p.setFoodLevel(20);
        p.teleport(plugin.lobbyLocation != null ? plugin.lobbyLocation : Bukkit.getWorlds().get(0).getSpawnLocation());
        items(p);
    }

    public void items(Player p) {
        UUID id = p.getUniqueId();
        if (plugin.matches.containsKey(id) || plugin.spectating.containsKey(id)) return;
        Profile profile = plugin.profile(id);
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(0, Util.item(Material.IRON_SWORD, "<aqua><b>Unranked", "Rechtsklick: Queue"));
        inv.setItem(1, Util.item(Material.DIAMOND_SWORD, "<gold><b>Ranked", "Rechtsklick: Queue"));
        inv.setItem(2, Util.item(Material.BLAZE_ROD, "<red><b>Duell", "Rechtsklick: Gegner wählen"));
        inv.setItem(3, Util.item(Material.BOOK, "<green><b>Kit-Editor"));
        inv.setItem(4, Util.item(Material.CAKE, "<light_purple><b>Party"));
        inv.setItem(5, Util.item(Material.PLAYER_HEAD, "<yellow><b>Freunde"));
        if (plugin.play.queued(id)) inv.setItem(8, Util.item(Material.RED_DYE, "<red><b>Queue verlassen"));
        if (profile.rank.vip()) {
            inv.setItem(7, Util.item(Material.FEATHER, "<white><b>Flugmodus", profile.elytra ? "<green>An" : "<red>Aus"));
            if (profile.elytra) {
                inv.setChestplate(Util.item(Material.ELYTRA, "<gradient:#ff5fd2:#00e5ff>Lobby-Elytra"));
                inv.setItem(6, new org.bukkit.inventory.ItemStack(Material.WIND_CHARGE, 64));
            }
        }
    }

    /** Wird alle 10 Ticks aufgerufen. */
    public void update() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            UUID id = viewer.getUniqueId();
            Profile profile = plugin.profile(id);
            Match match = plugin.matches.getOrDefault(id, plugin.spectating.get(id));
            if (match == null && profile.elytra && profile.rank.vip()) {
                var wind = viewer.getInventory().getItem(6);
                if (wind == null || wind.getType() != Material.WIND_CHARGE || wind.getAmount() < 64)
                    viewer.getInventory().setItem(6, new org.bukkit.inventory.ItemStack(Material.WIND_CHARGE, 64));
            }
            Scoreboard board = viewer.getScoreboard();
            if (board.equals(Bukkit.getScoreboardManager().getMainScoreboard())) {
                board = Bukkit.getScoreboardManager().getNewScoreboard();
                viewer.setScoreboard(board);
            }
            sidebar(board, viewer, profile, match);
            tab(board, viewer, profile, match);
        }
    }

    private void sidebar(Scoreboard board, Player viewer, Profile profile, Match match) {
        List<String> lines = new ArrayList<>();
        lines.add("<dark_gray><st>                    ");
        if (match == null) {
            lines.add("<white><b>Lobby");
            lines.add(" ");
            lines.add("<gray>Online: <aqua>" + Bukkit.getOnlinePlayers().size());
            lines.add("<gray>Ranked: " + profile.tierText());
            lines.add("<gray>Rang: " + profile.rank.gradient(profile.rank.label));
        } else {
            lines.add("<gray>Gegner: <red>" + match.opponents(viewer.getUniqueId()));
            lines.add("<gray>Runde: <yellow>" + match.round());
            lines.add("<gray>Stand: <white>" + match.standing(viewer.getUniqueId()));
        }
        lines.add("<dark_gray><st>                    <reset> ");
        Objective o = board.getObjective("pvp");
        if (o == null) {
            o = board.registerNewObjective("pvp", Criteria.DUMMY, Util.mm(Util.BRAND));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(NumberFormat.blank());
        }
        for (int i = 0; i < 8; i++) {
            if (i < lines.size()) {
                Score s = o.getScore("line" + i);
                s.setScore(lines.size() - i);
                s.customName(Util.mm(lines.get(i)));
            } else board.resetScores("line" + i);
        }
    }

    private void tab(Scoreboard board, Player viewer, Profile own, Match match) {
        for (Player target : Bukkit.getOnlinePlayers()) {
            UUID id = target.getUniqueId();
            Profile p = plugin.profile(id);
            String teamName = "p" + id.toString().substring(0, 13);
            Team team = board.getTeam(teamName);
            if (team == null) team = board.registerNewTeam(teamName);
            team.prefix(Util.mm(p.rank.prefix()));
            team.suffix(Util.mm(" <dark_gray>[" + p.tierText() + "<dark_gray>]"));
            team.color(NamedTextColor.nearestTo(TextColor.fromHexString(p.rank.from)));
            if (!team.hasEntry(target.getName())) team.addEntry(target.getName());

            if (target.equals(viewer) || !viewer.canSee(target)) continue;
            boolean show;
            if (match != null)
                show = plugin.matches.get(id) == match || plugin.spectating.get(id) == match;
            else show = !own.friendsOnly || own.friends.contains(id);
            if (show && !viewer.isListed(target)) viewer.listPlayer(target);
            if (!show && viewer.isListed(target)) viewer.unlistPlayer(target);
        }
        Profile p = own;
        viewer.playerListName(Util.mm(p.rank.prefix() + p.rank.gradient(viewer.getName()) + " <dark_gray>[" + p.tierText() + "<dark_gray>]"));
        viewer.setPlayerListOrder(p.rank.ordinal());
        viewer.sendPlayerListHeaderAndFooter(
            Util.mm("\n " + Util.BRAND + " \n<gray>" + (match != null ? "Im Kampf" : own.friendsOnly ? "<yellow>Freunde" : "Alle Spieler") + "\n"),
            Util.mm("\n<gray>Online: <aqua>" + Bukkit.getOnlinePlayers().size() + " <dark_gray>· <gray>Ping: <green>" + viewer.getPing()
                + " ms\n<dark_gray>Sneaken: Freunde / Alle\n"));
    }
}

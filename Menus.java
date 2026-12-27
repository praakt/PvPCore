package de.pvpcore;

import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

public final class Menus {
    private final PvPCore plugin;
    public Menus(PvPCore plugin) { this.plugin = plugin; }

    private ItemStack head(UUID id, String name, String... lore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(id));
        head.setItemMeta(meta);
        return Util.item(head, name, lore);
    }
    private String colored(UUID id) {
        Profile p = plugin.profile(id);
        return p.rank.gradient(p.name);
    }

    public void kits(Player p, String title, Consumer<Kit> pick) {
        Menu menu = new Menu(title, 6);
        for (Kit k : plugin.kits.values())
            menu.add(Util.item(k.icon(), "<aqua><b>" + k.name, k.destructible ? "Arena zerstörbar" : "Arena geschützt"),
                c -> { p.closeInventory(); pick.accept(k); });
        menu.open(p);
    }

    public void duelTargets(Player p) {
        Menu menu = new Menu("<red>Wen herausfordern?", 6);
        for (Player t : Bukkit.getOnlinePlayers()) {
            if (t.equals(p)) continue;
            menu.add(head(t.getUniqueId(), colored(t.getUniqueId())), c -> duelKit(p, t));
        }
        menu.open(p);
    }
    public void duelKit(Player p, Player target) {
        kits(p, "<red>Kit für das Duell", k -> { if (target.isOnline()) plugin.play.challenge(p, target, k); });
    }

    public void party(Player p) {
        Play.Party party = plugin.play.parties.get(p.getUniqueId());
        Menu menu = new Menu("<light_purple>Party", 3);
        if (party == null) {
            menu.set(13, Util.item(Material.CAKE, "<green>Party erstellen"), c -> { plugin.play.createParty(p); party(p); });
        } else {
            menu.set(10, Util.item(Material.PAPER, "<yellow>Spieler einladen"), c -> {
                Menu invite = new Menu("<yellow>Einladen", 6);
                for (Player t : Bukkit.getOnlinePlayers())
                    if (!party.members.contains(t.getUniqueId()))
                        invite.add(head(t.getUniqueId(), colored(t.getUniqueId())), x -> { p.closeInventory(); plugin.play.invite(p, t); });
                invite.open(p);
            });
            menu.set(12, Util.item(Material.TNT, "<red>Party FFA"),
                c -> kits(p, "<red>FFA-Kit", k -> plugin.play.partyFight(p, k, true)));
            menu.set(14, Util.item(Material.SHIELD, "<aqua>Party Duell", "Zwei zufällige Teams"),
                c -> kits(p, "<aqua>Duell-Kit", k -> plugin.play.partyFight(p, k, false)));
            menu.set(16, Util.item(Material.BARRIER, "<red>Party verlassen"), c -> {
                p.closeInventory();
                plugin.play.leaveParty(p);
                plugin.lobby.items(p);
            });
            int slot = 18;
            for (UUID id : party.members)
                if (slot < 27) menu.set(slot++, head(id, colored(id), id.equals(party.leader) ? "Leiter" : "Mitglied"), c -> {
                    Player target = Bukkit.getPlayer(id);
                    if (c.isShiftClick() && target != null && p.getUniqueId().equals(party.leader) && !target.equals(p)) {
                        plugin.play.leaveParty(target);
                        plugin.lobby.items(target);
                        party(p);
                    }
                });
        }
        menu.open(p);
    }

    public void friends(Player p) {
        Profile own = plugin.profile(p.getUniqueId());
        Menu menu = new Menu("<yellow>Freunde <gray>(/friend add <name>)", 6);
        for (UUID id : own.friends) {
            boolean online = Bukkit.getPlayer(id) != null;
            menu.add(head(id, colored(id), online ? "<green>Online" : "<red>Offline", "Ranked: " + plugin.profile(id).tierText(),
                "Linksklick: Duell", "Rechtsklick: Zuschauen", "Shift-Klick: Entfernen"), c -> {
                Player friend = Bukkit.getPlayer(id);
                if (c.isShiftClick()) {
                    own.friends.remove(id);
                    plugin.profile(id).friends.remove(p.getUniqueId());
                    friends(p);
                } else if (friend != null && c.isRightClick()) {
                    p.closeInventory();
                    plugin.spectate(p, friend);
                } else if (friend != null) duelKit(p, friend);
            });
        }
        menu.open(p);
    }

    // ---------- Admin ----------
    public void admin(Player p) {
        Menu menu = new Menu("<dark_red><b>Admin-Panel", 3);
        menu.set(10, Util.item(Material.PLAYER_HEAD, "<aqua>Spieler verwalten", "Elo, Rang, Bann"), c -> players(p));
        menu.set(12, Util.item(Material.CHEST, "<green>Kits", "Ranked-Auswahl, Zerstörbarkeit"), c -> kitSettings(p));
        menu.set(14, Util.item(Material.CLOCK, "<gold>Ranked-Runden: " + plugin.rankedRounds, "Siege pro Kit", "Links +1, Rechts -1"), c -> {
            plugin.rankedRounds = Math.max(1, plugin.rankedRounds + (c.isRightClick() ? -1 : 1));
            plugin.save();
            admin(p);
        });
        menu.set(15, Util.item(Material.COMPASS, "<yellow>Unranked-Runden: " + plugin.unrankedRounds, "Links +1, Rechts -1"), c -> {
            plugin.unrankedRounds = Math.max(1, plugin.unrankedRounds + (c.isRightClick() ? -1 : 1));
            plugin.save();
            admin(p);
        });
        menu.set(16, Util.item(Material.BEACON, "<white>Lobby hier setzen"), c -> {
            plugin.lobbyLocation = p.getLocation();
            plugin.save();
            p.closeInventory();
            Util.msg(p, "<green>Lobby gesetzt.");
        });
        menu.open(p);
    }
    private void kitSettings(Player p) {
        Menu menu = new Menu("<green>Kit-Einstellungen", 6);
        for (Kit k : plugin.kits.values())
            menu.add(Util.item(k.icon(), "<aqua>" + k.name, "Ranked: " + (k.ranked ? "<green>Ja" : "<red>Nein"),
                "Zerstörbar: " + (k.destructible ? "<green>Ja" : "<red>Nein"), "Linksklick: Ranked", "Rechtsklick: Zerstörbar"), c -> {
                if (c.isRightClick()) k.destructible = !k.destructible; else k.ranked = !k.ranked;
                plugin.save();
                kitSettings(p);
            });
        menu.open(p);
    }
    private void players(Player p) {
        Menu menu = new Menu("<aqua>Spieler", 6);
        List<UUID> ids = new ArrayList<>(plugin.profiles.keySet());
        ids.sort(Comparator.comparing((UUID id) -> Bukkit.getPlayer(id) == null)
            .thenComparing(id -> plugin.profile(id).name, String.CASE_INSENSITIVE_ORDER));
        for (UUID id : ids) menu.add(head(id, colored(id), plugin.profile(id).banned() ? "<red>Gebannt" : ""), c -> player(p, id));
        menu.open(p);
    }
    private void player(Player admin, UUID id) {
        Profile t = plugin.profile(id);
        Menu menu = new Menu("<aqua>" + t.name, 3);
        menu.set(4, head(id, colored(id), "Ranked: " + t.tierText(), "Elo: " + t.elo, "Siege: " + t.wins + " / Niederlagen: " + t.losses), null);
        int[] deltas = { -100, -25, 25, 100 };
        for (int i = 0; i < 4; i++) {
            int d = deltas[i];
            menu.set(9 + i, Util.item(d > 0 ? Material.LIME_DYE : Material.RED_DYE, (d > 0 ? "<green>+" : "<red>") + d + " Elo"), c -> {
                t.elo = Math.max(0, t.elo + d);
                t.placed = Profile.PLACEMENTS;
                plugin.save();
                player(admin, id);
            });
        }
        menu.set(13, Util.item(Material.WATER_BUCKET, "<gray>Ranked zurücksetzen"), c -> {
            t.elo = 1000; t.placed = 0; t.placementWins = 0;
            plugin.save();
            player(admin, id);
        });
        menu.set(14, Util.item(Material.NAME_TAG, "Rang: " + t.rank.gradient(t.rank.label), "Klicken: nächster Rang"), c -> {
            plugin.setRank(id, Rank.values()[(t.rank.ordinal() + 1) % Rank.values().length]);
            player(admin, id);
        });
        menu.set(15, Util.item(Material.IRON_BARS, "<red>1 Tag bannen"), c -> ban(admin, id, System.currentTimeMillis() + 86_400_000L));
        menu.set(16, Util.item(Material.IRON_DOOR, "<red>7 Tage bannen"), c -> ban(admin, id, System.currentTimeMillis() + 604_800_000L));
        menu.set(17, Util.item(Material.BEDROCK, "<dark_red>Permanent bannen"), c -> ban(admin, id, -1));
        menu.set(22, Util.item(Material.MILK_BUCKET, "<green>Entbannen"), c -> ban(admin, id, 0));
        menu.open(admin);
    }
    private void ban(Player admin, UUID id, long until) {
        if (id.equals(admin.getUniqueId()) && until != 0) return;
        plugin.profile(id).bannedUntil = until;
        plugin.save();
        Player target = Bukkit.getPlayer(id);
        if (target != null && until != 0) target.kick(Util.mm("<red>Du wurdest gebannt."));
        Util.msg(admin, until == 0 ? "<green>Entbannt." : "<red>Gebannt.");
        player(admin, id);
    }
}

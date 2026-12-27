package de.pvpcore;

import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

public final class Commands implements TabExecutor {
    private final PvPCore plugin;
    private final Map<UUID, Set<UUID>> friendRequests = new HashMap<>();
    public Commands(PvPCore plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        String name = cmd.getName();
        if (name.equals("rank")) return rank(sender, a);
        if (!(sender instanceof Player p)) { Util.msg(sender, "Nur im Spiel."); return true; }
        switch (name) {
            case "arena" -> arena(p, a);
            case "kit" -> kit(p, a);
            case "admin" -> plugin.menus.admin(p);
            case "setlobby" -> { plugin.lobbyLocation = p.getLocation(); plugin.save(); Util.msg(p, "<green>Lobby gesetzt."); }
            case "lobby" -> plugin.leave(p);
            case "duel" -> duel(p, a);
            case "spec" -> {
                Player t = a.length > 0 ? Bukkit.getPlayer(a[0]) : null;
                if (t == null) Util.msg(p, "/spec <spieler>");
                else plugin.spectate(p, t);
            }
            case "party" -> party(p, a);
            case "friend" -> friend(p, a);
        }
        return true;
    }

    private void arena(Player p, String[] a) {
        if (a.length == 1 && a[0].equalsIgnoreCase("list")) {
            plugin.arenas.values().forEach(x -> Util.msg(p, x.name + (x.ready() ? " <green>bereit" : " <red>unvollständig")));
            return;
        }
        String action = null, arenaName = null, position = null;
        for (String raw : a) {
            String s = raw.toLowerCase();
            if (s.equals("create") || s.equals("delete")) action = s;
            else if (s.equals("dual") || s.equals("duel")) action = "duel";
            else if (s.equals("pos1") || s.equals("pos2")) position = s;
            else arenaName = s;
        }
        if (arenaName == null || !arenaName.matches("[a-z0-9_-]+")) {
            Util.msg(p, "/arena create <name> · /arena <name> pos1|pos2 · /arena <name> duel pos1|pos2 · delete · list");
            return;
        }
        Arena arena = plugin.arenas.get(arenaName);
        if ("create".equals(action)) {
            if (arena != null) { Util.msg(p, "<red>Existiert bereits."); return; }
            plugin.createArena(arenaName);
            Util.msg(p, "<green>Arena erstellt: " + arenaName);
        } else if (arena == null) {
            Util.msg(p, "<red>Unbekannte Arena.");
            return;
        } else if ("delete".equals(action)) {
            plugin.arenas.remove(arenaName);
            Util.msg(p, "<red>Arena gelöscht.");
        } else if (position != null) {
            if (p.getWorld().equals(Arena.world())) { Util.msg(p, "<red>Nicht in der Kopie-Welt."); return; }
            boolean first = position.equals("pos1");
            if ("duel".equals(action)) {
                if (first) arena.spawn1 = p.getLocation(); else arena.spawn2 = p.getLocation();
            } else {
                if (first) arena.pos1 = p.getLocation(); else arena.pos2 = p.getLocation();
            }
            Util.msg(p, "<green>" + ("duel".equals(action) ? "Spawn " : "") + position + " gesetzt. "
                + (arena.ready() ? "Arena ist bereit!" : ""));
            if (arena.pos1 != null && arena.pos2 != null && arena.pos1.getWorld().equals(arena.pos2.getWorld())
                    && arena.volume() > plugin.maxVolume())
                Util.msg(p, "<red>Arena zu groß (max-arena-blocks in config.yml).");
        }
        plugin.save();
    }

    private void kit(Player p, String[] a) {
        if (a.length < 2 || !a[1].matches("[A-Za-z0-9_-]+")) { Util.msg(p, "/kit create|save|delete <name>"); return; }
        String n = a[1];
        Kit k = plugin.kits.get(n);
        switch (a[0].toLowerCase()) {
            case "create", "save" -> {
                if (k == null) plugin.kits.put(n, k = new Kit(n));
                for (int i = 0; i < 41; i++) {
                    var item = p.getInventory().getItem(i);
                    k.items[i] = item == null ? null : item.clone();
                }
                Util.msg(p, "<green>Kit aus deinem Inventar gespeichert. Einstellungen:");
                plugin.menus.admin(p);
            }
            case "delete" -> { plugin.kits.remove(n); Util.msg(p, "<red>Kit gelöscht."); }
            default -> Util.msg(p, "/kit create|save|delete <name>");
        }
        plugin.save();
    }

    private boolean rank(CommandSender sender, String[] a) {
        var target = a.length == 2 ? Bukkit.getPlayer(a[0]) : null;
        if (target != null) {
            for (Rank r : Rank.values()) if (r.name().equalsIgnoreCase(a[1])) {
                plugin.setRank(target.getUniqueId(), r);
                Util.msg(sender, "Rang gesetzt: " + r.gradient(r.label));
                return true;
            }
        }
        Util.msg(sender, "/rank <spieler> <spieler|vip|media|famous|admin|owner>");
        return true;
    }

    private void duel(Player p, String[] a) {
        if (a.length == 0) { plugin.menus.duelTargets(p); return; }
        boolean accept = a[0].equalsIgnoreCase("accept") && a.length > 1;
        Player t = Bukkit.getPlayer(a[accept ? 1 : 0]);
        if (t == null) Util.msg(p, "<red>Spieler nicht online.");
        else if (accept) plugin.play.accept(p, t);
        else plugin.menus.duelKit(p, t);
    }

    private void party(Player p, String[] a) {
        String sub = a.length == 0 ? "" : a[0].toLowerCase();
        Player t = a.length > 1 ? Bukkit.getPlayer(a[1]) : null;
        switch (sub) {
            case "create" -> plugin.play.createParty(p);
            case "invite" -> { if (t != null) plugin.play.invite(p, t); }
            case "accept" -> { if (t != null) plugin.play.join(p, t); }
            case "leave" -> { plugin.play.leaveParty(p); plugin.lobby.items(p); }
            default -> plugin.menus.party(p);
        }
    }

    private void friend(Player p, String[] a) {
        if (a.length < 2) { plugin.menus.friends(p); return; }
        Player t = Bukkit.getPlayer(a[1]);
        if (t == null || t.equals(p)) { Util.msg(p, "<red>Spieler nicht online."); return; }
        Profile own = plugin.profile(p.getUniqueId()), other = plugin.profile(t.getUniqueId());
        switch (a[0].toLowerCase()) {
            case "add", "accept" -> {
                if (own.friends.contains(t.getUniqueId())) return;
                if (friendRequests.getOrDefault(p.getUniqueId(), Set.of()).contains(t.getUniqueId())) {
                    friendRequests.get(p.getUniqueId()).remove(t.getUniqueId());
                    own.friends.add(t.getUniqueId());
                    other.friends.add(p.getUniqueId());
                    Util.msg(p, "<green>Du bist jetzt mit " + t.getName() + " befreundet.");
                    Util.msg(t, "<green>Du bist jetzt mit " + p.getName() + " befreundet.");
                    plugin.save();
                } else {
                    friendRequests.computeIfAbsent(t.getUniqueId(), k -> new HashSet<>()).add(p.getUniqueId());
                    Util.msg(p, "Anfrage gesendet.");
                    Util.msg(t, "<white>" + p.getName() + " <gray>möchte dein Freund sein "
                        + "<click:run_command:'/friend accept " + p.getName() + "'><green><b>[ANNEHMEN]</b></click>");
                }
            }
            case "remove" -> { own.friends.remove(t.getUniqueId()); other.friends.remove(p.getUniqueId()); plugin.save(); }
            default -> plugin.menus.friends(p);
        }
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        List<String> options = switch (cmd.getName()) {
            case "arena" -> {
                List<String> l = new ArrayList<>(plugin.arenas.keySet());
                l.addAll(List.of("create", "delete", "list", "duel", "pos1", "pos2"));
                yield l;
            }
            case "kit" -> a.length == 1 ? List.of("create", "save", "delete") : new ArrayList<>(plugin.kits.keySet());
            case "party" -> a.length == 1 ? List.of("create", "invite", "accept", "leave") : null;
            case "friend" -> a.length == 1 ? List.of("add", "accept", "remove") : null;
            case "rank" -> a.length == 2 ? Arrays.stream(Rank.values()).map(r -> r.name().toLowerCase()).toList() : null;
            default -> null;
        };
        if (options == null) return null; // Spielernamen
        String typed = a[a.length - 1].toLowerCase();
        return options.stream().filter(s -> s.toLowerCase().startsWith(typed)).toList();
    }
}

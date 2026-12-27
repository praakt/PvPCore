package de.pvpcore;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;

/** Queues, Ranked-Voting, Duell-Anfragen und Parties. */
public final class Play {
    private final PvPCore plugin;
    private final Map<String, UUID> unranked = new HashMap<>();
    private UUID rankedWaiting;
    private final Set<UUID> voting = new HashSet<>();
    private record Request(Kit kit, long expires) {}
    private final Map<String, Request> duels = new HashMap<>();
    public final Map<UUID, Party> parties = new HashMap<>();
    private final Map<UUID, Set<Party>> invites = new HashMap<>();

    public static final class Party {
        public UUID leader;
        public final Set<UUID> members = new LinkedHashSet<>();
        Party(UUID leader) { this.leader = leader; members.add(leader); }
    }

    public Play(PvPCore plugin) { this.plugin = plugin; }

    public boolean busy(UUID id) {
        return plugin.matches.containsKey(id) || plugin.spectating.containsKey(id) || voting.contains(id);
    }
    public boolean queued(UUID id) { return id.equals(rankedWaiting) || unranked.containsValue(id); }
    public void dequeue(UUID id) {
        if (id.equals(rankedWaiting)) rankedWaiting = null;
        unranked.values().removeIf(id::equals);
    }
    private boolean canPlay(Player p) {
        if (busy(p.getUniqueId())) { Util.msg(p, "<red>Du bist gerade beschäftigt."); return false; }
        if (parties.containsKey(p.getUniqueId())) { Util.msg(p, "<red>Verlasse zuerst deine Party."); return false; }
        return true;
    }

    private Arena randomArena() {
        List<Arena> ready = new ArrayList<>(plugin.arenas.values());
        ready.removeIf(a -> !a.ready() || a.volume() > plugin.maxVolume());
        return ready.isEmpty() ? null : ready.get(new Random().nextInt(ready.size()));
    }
    public boolean startMatch(List<List<UUID>> teams, List<Kit> kits, int rounds, boolean ranked) {
        Arena arena = randomArena();
        List<Player> all = new ArrayList<>();
        for (List<UUID> t : teams) for (UUID id : t) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || plugin.matches.containsKey(id) || plugin.spectating.containsKey(id)) return false;
            all.add(p);
        }
        if (arena == null) { all.forEach(p -> Util.msg(p, "<red>Keine fertige Arena vorhanden.")); return false; }
        Match match;
        try { match = new Match(plugin, teams, kits, rounds, ranked, arena); }
        catch (IllegalStateException ex) { all.forEach(p -> Util.msg(p, "<red>" + ex.getMessage())); return false; }
        all.forEach(p -> dequeue(p.getUniqueId()));
        match.start();
        return true;
    }

    public void queueUnranked(Player p, Kit kit) {
        if (!canPlay(p)) return;
        dequeue(p.getUniqueId());
        UUID other = unranked.remove(kit.name);
        if (other != null && Bukkit.getPlayer(other) != null && !busy(other)) {
            startMatch(List.of(List.of(other), List.of(p.getUniqueId())), List.of(kit), plugin.unrankedRounds, false);
        } else {
            unranked.put(kit.name, p.getUniqueId());
            Util.msg(p, "Unranked-Queue: <aqua>" + kit.name);
        }
        plugin.lobby.items(p);
    }

    public void queueRanked(Player p) {
        if (!canPlay(p)) return;
        List<Kit> pool = new ArrayList<>(plugin.kits.values());
        pool.removeIf(k -> !k.ranked);
        if (pool.size() < 5) { Util.msg(p, "<red>Ranked braucht mindestens 5 Ranked-Kits."); return; }
        dequeue(p.getUniqueId());
        UUID other = rankedWaiting;
        Player opponent = other == null ? null : Bukkit.getPlayer(other);
        if (opponent == null || busy(other)) {
            rankedWaiting = p.getUniqueId();
            Util.msg(p, "Du bist in der <gold>Ranked-Queue<gray>.");
            plugin.lobby.items(p);
            return;
        }
        rankedWaiting = null;
        Collections.shuffle(pool);
        new Vote(opponent, p, new ArrayList<>(pool.subList(0, Math.min(5, pool.size())))).begin();
    }

    /** Erst streicht jeder ein Kit, dann wählt jeder eines; ein weiteres entscheidet bei 1:1. */
    private final class Vote {
        private final UUID[] players;
        private final List<Kit> offered;
        private final Kit[] bans = new Kit[2], picks = new Kit[2];
        private boolean picking, done;

        Vote(Player a, Player b, List<Kit> offered) {
            players = new UUID[] { a.getUniqueId(), b.getUniqueId() };
            this.offered = offered;
        }
        void begin() {
            for (UUID id : players) voting.add(id);
            open();
            Bukkit.getScheduler().runTaskLater(plugin, () -> { if (!picking) advance(); }, 300);
        }
        private void open() {
            for (int i = 0; i < 2; i++) show(i);
        }
        private void show(int side) {
            Player p = Bukkit.getPlayer(players[side]);
            if (p == null || done) return;
            Menu menu = new Menu(picking ? "<green>Wähle ein Kit" : "<red>Streiche ein Kit", 1);
            int slot = 2;
            for (Kit k : offered) {
                if (picking && (k == bans[0] || k == bans[1])) continue;
                menu.set(slot++, Util.item(k.icon(), "<aqua>" + k.name, picking ? "Klicken zum Wählen" : "Klicken zum Streichen"), c -> {
                    if (done) return;
                    Kit[] target = picking ? picks : bans;
                    target[side] = k;
                    p.closeInventory();
                    Util.msg(p, (picking ? "Gewählt: <green>" : "Gestrichen: <red>") + k.name);
                    if (target[0] != null && target[1] != null) advance();
                });
            }
            menu.open(p);
        }
        /** Menü erneut öffnen, falls es ohne Auswahl geschlossen wurde. */
        private void advance() {
            if (done) return;
            for (UUID id : players) if (Bukkit.getPlayer(id) == null) { cancel(); return; }
            if (!picking) {
                picking = true;
                Bukkit.getScheduler().runTaskLater(plugin, this::open, 2);
                Bukkit.getScheduler().runTaskLater(plugin, this::finish, 302);
            } else finish();
        }
        private void finish() {
            if (done) return;
            List<Kit> rest = new ArrayList<>(offered);
            rest.remove(bans[0]);
            rest.remove(bans[1]);
            Collections.shuffle(rest);
            List<Kit> chosen = new ArrayList<>();
            for (Kit pick : picks) if (pick != null && rest.remove(pick)) chosen.add(pick);
            while (chosen.size() < 3 && !rest.isEmpty()) chosen.add(rest.remove(0));
            cancel();
            for (UUID id : players) {
                Player p = Bukkit.getPlayer(id);
                if (p == null) return;
                p.closeInventory();
                Util.msg(p, "Kits: <aqua>" + chosen.get(0).name + "<gray>, <aqua>" + chosen.get(1).name
                    + "<gray>, Entscheidung: <gold>" + chosen.get(2).name);
            }
            startMatch(List.of(List.of(players[0]), List.of(players[1])), chosen, plugin.rankedRounds, true);
        }
        private void cancel() {
            done = true;
            for (UUID id : players) voting.remove(id);
        }
    }

    public void challenge(Player from, Player to, Kit kit) {
        if (from.equals(to) || !canPlay(from)) return;
        if (busy(to.getUniqueId()) || parties.containsKey(to.getUniqueId())) { Util.msg(from, "<red>Spieler ist beschäftigt."); return; }
        duels.put(from.getUniqueId() + ":" + to.getUniqueId(), new Request(kit, System.currentTimeMillis() + 60000));
        Util.msg(from, "Anfrage an <white>" + to.getName() + " <gray>gesendet.");
        Util.msg(to, "<white>" + from.getName() + " <gray>fordert dich heraus (<aqua>" + kit.name + "<gray>) "
            + "<click:run_command:'/duel accept " + from.getName() + "'><green><b>[ANNEHMEN]</b></click>");
    }
    public void accept(Player to, Player from) {
        Request r = duels.remove(from.getUniqueId() + ":" + to.getUniqueId());
        if (r == null || r.expires < System.currentTimeMillis()) { Util.msg(to, "<red>Keine offene Anfrage."); return; }
        if (!canPlay(to) || !canPlay(from)) return;
        startMatch(List.of(List.of(from.getUniqueId()), List.of(to.getUniqueId())), List.of(r.kit), plugin.unrankedRounds, false);
    }

    public Party createParty(Player p) {
        dequeue(p.getUniqueId());
        Party party = parties.computeIfAbsent(p.getUniqueId(), Party::new);
        plugin.lobby.items(p);
        return party;
    }
    public void invite(Player leader, Player target) {
        Party party = createParty(leader);
        if (!party.leader.equals(leader.getUniqueId()) || leader.equals(target)) return;
        invites.computeIfAbsent(target.getUniqueId(), k -> new HashSet<>()).add(party);
        Util.msg(leader, "Eingeladen: <white>" + target.getName());
        Util.msg(target, "<white>" + leader.getName() + " <gray>lädt dich in eine Party ein "
            + "<click:run_command:'/party accept " + leader.getName() + "'><green><b>[BEITRETEN]</b></click>");
    }
    public void join(Player p, Player leader) {
        Party party = parties.get(leader.getUniqueId());
        Set<Party> open = invites.getOrDefault(p.getUniqueId(), Set.of());
        if (party == null || !open.contains(party) || busy(p.getUniqueId())) { Util.msg(p, "<red>Keine gültige Einladung."); return; }
        leaveParty(p);
        dequeue(p.getUniqueId());
        party.members.add(p.getUniqueId());
        parties.put(p.getUniqueId(), party);
        invites.remove(p.getUniqueId());
        announce(party, "<white>" + p.getName() + " <gray>ist beigetreten.");
        plugin.lobby.items(p);
    }
    public void leaveParty(Player p) {
        Party party = parties.remove(p.getUniqueId());
        if (party == null) return;
        party.members.remove(p.getUniqueId());
        if (party.leader.equals(p.getUniqueId()) && !party.members.isEmpty()) party.leader = party.members.iterator().next();
        announce(party, "<white>" + p.getName() + " <gray>hat die Party verlassen.");
        Util.msg(p, "Du hast die Party verlassen.");
    }
    private void announce(Party party, String text) {
        for (UUID id : party.members) { Player m = Bukkit.getPlayer(id); if (m != null) Util.msg(m, text); }
    }
    public void partyFight(Player p, Kit kit, boolean ffa) {
        Party party = parties.get(p.getUniqueId());
        if (party == null || !party.leader.equals(p.getUniqueId())) { Util.msg(p, "<red>Nur der Party-Leiter."); return; }
        List<UUID> members = new ArrayList<>(party.members);
        if (members.size() < 2 || members.stream().anyMatch(this::busy)) { Util.msg(p, "<red>Mindestens 2 freie Mitglieder nötig."); return; }
        Collections.shuffle(members);
        List<List<UUID>> teams = new ArrayList<>();
        if (ffa) members.forEach(id -> teams.add(List.of(id)));
        else {
            teams.add(members.subList(0, members.size() / 2));
            teams.add(members.subList(members.size() / 2, members.size()));
        }
        startMatch(teams, List.of(kit), plugin.unrankedRounds, false);
    }
}

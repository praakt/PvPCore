package de.pvpcore;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitRunnable;

/** Ein Match: mehrere Kits ("Sätze"), jeder Satz wird bis roundsToWin Runden gespielt. */
public final class Match {
    private final PvPCore plugin;
    public final List<List<UUID>> teams;
    private final List<Kit> kits;
    private final int roundsToWin, setsToWin;
    private final boolean ranked;
    private final Arena.Instance arena;
    public final Set<UUID> spectators = new HashSet<>();
    private final Set<UUID> alive = new HashSet<>();
    private final int[] score, sets;
    private int set = 0, round = 0;
    public boolean fighting, over;
    private boolean resetting;

    public Match(PvPCore plugin, List<List<UUID>> teams, List<Kit> kits, int roundsToWin, boolean ranked, Arena template) {
        this.plugin = plugin;
        this.teams = new ArrayList<>();
        for (List<UUID> t : teams) this.teams.add(new ArrayList<>(t));
        this.kits = kits;
        this.roundsToWin = roundsToWin;
        this.setsToWin = kits.size() / 2 + 1;
        this.ranked = ranked;
        this.arena = template.newInstance();
        score = new int[teams.size()];
        sets = new int[teams.size()];
    }

    public Kit kit() { return kits.get(set); }
    public Arena.Instance arena() { return arena; }
    public List<Player> players() {
        List<Player> list = new ArrayList<>();
        for (List<UUID> team : teams) for (UUID id : team) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && plugin.matches.get(id) == this) list.add(p);
        }
        return list;
    }
    private List<Player> audience() {
        List<Player> list = players();
        for (UUID id : spectators) { Player p = Bukkit.getPlayer(id); if (p != null) list.add(p); }
        return list;
    }
    public int team(UUID id) {
        for (int i = 0; i < teams.size(); i++) if (teams.get(i).contains(id)) return i;
        return -1;
    }
    public boolean alive(UUID id) { return alive.contains(id); }

    public void start() {
        for (List<UUID> team : teams) for (UUID id : team) plugin.matches.put(id, this);
        nextRound();
    }

    private void nextRound() {
        fighting = false;
        round++;
        for (Player p : players()) Util.title(p, "<aqua>Arena wird vorbereitet", "<gray>" + kit().name);
        resetting = true;
        arena.reset(plugin, () -> {
            resetting = false;
            if (over) { arena.release(); return; }
            alive.clear();
            int n = 0;
            for (Player p : players()) {
                prepare(p);
                alive.add(p.getUniqueId());
                Location spawn = arena.spawn(team(p.getUniqueId()) % 2);
                if (teams.size() > 2) { // FFA: abwechselnd an beiden Spawns, leicht versetzt
                    Location moved = spawn.clone().add((n / 2) % 3 - 1, 0, (n / 6) % 3 - 1);
                    if (arena.contains(moved) && moved.getBlock().isPassable()) spawn = moved;
                }
                n++;
                p.teleport(spawn);
            }
            for (UUID id : spectators) { Player s = Bukkit.getPlayer(id); if (s != null) s.teleport(arena.spawn(0)); }
            countdown();
        });
    }

    private void prepare(Player p) {
        p.closeInventory();
        p.setGameMode(GameMode.SURVIVAL);
        for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        p.getInventory().clear();
        p.getInventory().setContents(kit().layoutFor(plugin.profile(p.getUniqueId())));
        p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
        p.setFoodLevel(20);
        p.setSaturation(5);
        p.setFireTicks(0);
        p.setFallDistance(0);
    }

    private void countdown() {
        int current = round;
        new BukkitRunnable() {
            int seconds = 5;
            @Override public void run() {
                if (over || current != round) { cancel(); return; }
                if (seconds == 0) {
                    fighting = true;
                    for (Player p : audience()) {
                        Util.title(p, "<green><b>KÄMPFT!", "");
                        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                    }
                    cancel();
                    return;
                }
                for (Player p : audience()) {
                    Util.title(p, "<yellow><b>" + seconds, "<gray>Runde " + round + " · " + kit().name);
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f);
                }
                seconds--;
            }
        }.runTaskTimer(plugin, 0, 20);
    }

    public void eliminate(Player p) {
        if (!alive.remove(p.getUniqueId())) return;
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        for (Player other : audience()) Util.msg(other, "<red>" + p.getName() + " <gray>wurde eliminiert.");
        checkRound();
    }

    private void checkRound() {
        if (!fighting || over) return;
        Set<Integer> living = new HashSet<>();
        for (UUID id : alive) living.add(team(id));
        if (living.size() > 1) return;
        fighting = false;
        int winner = living.isEmpty() ? -1 : living.iterator().next();
        if (winner >= 0) {
            score[winner]++;
            for (Player p : audience()) Util.title(p, "<gold>" + teamName(winner), "<gray>gewinnt die Runde");
            if (score[winner] >= roundsToWin) {
                sets[winner]++;
                if (sets[winner] >= setsToWin) { later(() -> finish(winner)); return; }
                Arrays.fill(score, 0);
                set = Math.min(set + 1, kits.size() - 1);
                round = 0;
                for (Player p : audience()) Util.msg(p, "Nächstes Kit: <aqua>" + kit().name);
            }
        }
        later(this::nextRound);
    }
    private void later(Runnable r) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (!over) r.run(); }, 60);
    }

    public String teamName(int i) {
        String first = plugin.profile(teams.get(i).get(0)).name;
        return teams.get(i).size() == 1 ? first : "Team " + first;
    }
    public String opponents(UUID viewer) {
        int own = team(viewer);
        if (teams.size() > 2) return "FFA (" + alive.size() + " leben)";
        return teamName(own == 0 ? 1 : 0);
    }
    public int round() { return round; }
    public String standing(UUID viewer) {
        if (teams.size() > 2) {
            int own = team(viewer);
            return own < 0 ? "-" : score[own] + " Siege";
        }
        int own = Math.max(0, team(viewer)), other = 1 - own;
        String text = score[own] + " : " + score[other];
        return kits.size() > 1 ? text + " <gray>(Kits " + sets[own] + ":" + sets[other] + ")" : text;
    }

    /** Spieler verlässt das Match (Quit oder /leave) und gilt als ausgeschieden. */
    public void leave(UUID id) {
        int team = team(id);
        plugin.matches.remove(id);
        alive.remove(id);
        if (team < 0 || over) return;
        Set<Integer> remaining = new HashSet<>();
        for (Player p : players()) remaining.add(team(p.getUniqueId()));
        if (remaining.size() <= 1) {
            finish(remaining.isEmpty() ? -1 : remaining.iterator().next());
        } else checkRound();
    }

    private void finish(int winner) {
        if (over) return;
        boolean wasRunning = winner >= 0;
        over = true;
        fighting = false;
        if (ranked && wasRunning) {
            UUID a = teams.get(winner).get(0), b = teams.get(1 - winner).get(0);
            Profile pa = plugin.profile(a), pb = plugin.profile(b);
            int ea = pa.elo, eb = pb.elo;
            pa.result(true, eb);
            pb.result(false, ea);
            report(a, pa, ea);
            report(b, pb, eb);
        }
        if (winner >= 0) for (Player p : audience()) Util.msg(p, "<gold><b>" + teamName(winner) + "</b> <gray>gewinnt das Match!");
        List<Player> back = players();
        for (List<UUID> team : teams) for (UUID id : team) if (plugin.matches.get(id) == this) plugin.matches.remove(id);
        for (UUID id : new ArrayList<>(spectators)) { Player s = Bukkit.getPlayer(id); if (s != null) back.add(s); }
        spectators.clear();
        for (Player p : back) { plugin.spectating.remove(p.getUniqueId()); plugin.lobby.send(p); }
        if (!resetting) arena.release(); // sonst gibt der Reset-Callback den Platz frei
        plugin.save();
    }
    private void report(UUID id, Profile p, int before) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) return;
        if (!p.ranked()) Util.msg(player, "Einstufung: <aqua>" + p.placed + "/" + Profile.PLACEMENTS);
        else Util.msg(player, "Rang: " + p.tierText() + " <gray>· Elo <white>" + p.elo
            + (p.elo >= before ? " <green>(+" : " <red>(") + (p.elo - before) + ")");
    }
    public void abort() { finish(-1); }
}

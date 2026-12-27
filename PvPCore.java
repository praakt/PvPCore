package de.pvpcore;

import java.io.File;
import java.io.IOException;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class PvPCore extends JavaPlugin {
    public final Map<UUID, Profile> profiles = new HashMap<>();
    public final Map<String, Arena> arenas = new LinkedHashMap<>();
    public final Map<String, Kit> kits = new LinkedHashMap<>();
    public final Map<UUID, Match> matches = new HashMap<>();
    public final Map<UUID, Match> spectating = new HashMap<>();
    public Location lobbyLocation;
    public int rankedRounds = 2, unrankedRounds = 1;
    private int nextArenaIndex = 0;
    public Play play;
    public Lobby lobby;
    public Menus menus;
    private File file;

    @Override public void onEnable() {
        saveDefaultConfig();
        file = new File(getDataFolder(), "data.yml");
        Arena.world();
        load();
        play = new Play(this);
        lobby = new Lobby(this);
        menus = new Menus(this);
        getServer().getPluginManager().registerEvents(new Events(this), this);
        Commands commands = new Commands(this);
        for (String name : getDescription().getCommands().keySet()) {
            PluginCommand c = getCommand(name);
            c.setExecutor(commands);
            c.setTabCompleter(commands);
        }
        getServer().getScheduler().runTaskTimer(this, lobby::update, 20, 10);
        getServer().getScheduler().runTaskTimer(this, this::save, 1200, 1200);
    }
    @Override public void onDisable() {
        for (Match m : new HashSet<>(matches.values())) if (!m.over) m.over = true;
        for (Player p : Bukkit.getOnlinePlayers())
            if (matches.containsKey(p.getUniqueId()) || spectating.containsKey(p.getUniqueId())) {
                p.getInventory().clear();
                if (lobbyLocation != null) p.teleport(lobbyLocation);
            }
        save();
    }

    public long maxVolume() { return getConfig().getLong("max-arena-blocks", 500_000); }
    public Profile profile(UUID id) { return profiles.computeIfAbsent(id, k -> new Profile()); }
    public void setRank(UUID id, Rank rank) {
        Profile p = profile(id);
        p.rank = rank;
        if (!rank.vip()) p.elytra = false;
        save();
        Player online = Bukkit.getPlayer(id);
        if (online != null) lobby.items(online);
    }

    public void spectate(Player p, Player target) {
        Match m = matches.get(target.getUniqueId());
        if (m == null) { Util.msg(p, "<red>Dieser Spieler ist in keinem Duell."); return; }
        if (play.busy(p.getUniqueId())) { Util.msg(p, "<red>Du bist gerade beschäftigt."); return; }
        play.dequeue(p.getUniqueId());
        spectating.put(p.getUniqueId(), m);
        m.spectators.add(p.getUniqueId());
        p.closeInventory();
        p.getInventory().clear();
        p.setGameMode(GameMode.SPECTATOR);
        p.teleport(m.arena().spawn(0));
        Util.msg(p, "Du schaust zu. Verlassen mit <white>/lobby");
    }
    /** Verlässt Queue, Zuschauen oder Match und bringt den Spieler in die Lobby. */
    public void leave(Player p) {
        UUID id = p.getUniqueId();
        play.dequeue(id);
        Match watched = spectating.remove(id);
        if (watched != null) watched.spectators.remove(id);
        Match m = matches.get(id);
        if (m != null) m.leave(id);
        lobby.send(p);
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        lobbyLocation = y.getLocation("lobby");
        rankedRounds = y.getInt("rankedRounds", 2);
        unrankedRounds = y.getInt("unrankedRounds", 1);
        nextArenaIndex = y.getInt("nextArenaIndex", 0);
        for (String key : keys(y, "arenas")) {
            ConfigurationSection s = y.getConfigurationSection("arenas." + key);
            Arena a = new Arena(key, s.getInt("index"));
            a.pos1 = s.getLocation("pos1"); a.pos2 = s.getLocation("pos2");
            a.spawn1 = s.getLocation("spawn1"); a.spawn2 = s.getLocation("spawn2");
            arenas.put(key, a);
        }
        for (String key : keys(y, "kits")) {
            ConfigurationSection s = y.getConfigurationSection("kits." + key);
            Kit k = new Kit(key);
            k.items = items(s.getList("items"));
            k.destructible = s.getBoolean("destructible");
            k.ranked = s.getBoolean("ranked");
            kits.put(key, k);
        }
        for (String key : keys(y, "players")) {
            ConfigurationSection s = y.getConfigurationSection("players." + key);
            Profile p = profile(UUID.fromString(key));
            p.name = s.getString("name", "?");
            p.rank = Rank.valueOf(s.getString("rank", "SPIELER"));
            p.elo = s.getInt("elo", 1000); p.placed = s.getInt("placed"); p.placementWins = s.getInt("placementWins");
            p.wins = s.getInt("wins"); p.losses = s.getInt("losses");
            p.elytra = s.getBoolean("elytra"); p.bannedUntil = s.getLong("bannedUntil");
            for (String f : s.getStringList("friends")) p.friends.add(UUID.fromString(f));
            for (String kit : keys(s, "layouts")) p.layouts.put(kit, items(s.getList("layouts." + kit)));
        }
    }
    private static Set<String> keys(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent.getConfigurationSection(path);
        return s == null ? Set.of() : s.getKeys(false);
    }
    private static ItemStack[] items(List<?> list) {
        ItemStack[] array = new ItemStack[41];
        if (list != null) for (int i = 0; i < Math.min(41, list.size()); i++) array[i] = (ItemStack) list.get(i);
        return array;
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("lobby", lobbyLocation);
        y.set("rankedRounds", rankedRounds);
        y.set("unrankedRounds", unrankedRounds);
        y.set("nextArenaIndex", nextArenaIndex);
        arenas.forEach((n, a) -> {
            String path = "arenas." + n + ".";
            y.set(path + "index", a.index);
            y.set(path + "pos1", a.pos1); y.set(path + "pos2", a.pos2);
            y.set(path + "spawn1", a.spawn1); y.set(path + "spawn2", a.spawn2);
        });
        kits.forEach((n, k) -> {
            String path = "kits." + n + ".";
            y.set(path + "items", Arrays.asList(k.items));
            y.set(path + "destructible", k.destructible);
            y.set(path + "ranked", k.ranked);
        });
        profiles.forEach((id, p) -> {
            String path = "players." + id + ".";
            y.set(path + "name", p.name); y.set(path + "rank", p.rank.name());
            y.set(path + "elo", p.elo); y.set(path + "placed", p.placed); y.set(path + "placementWins", p.placementWins);
            y.set(path + "wins", p.wins); y.set(path + "losses", p.losses);
            y.set(path + "elytra", p.elytra); y.set(path + "bannedUntil", p.bannedUntil);
            y.set(path + "friends", p.friends.stream().map(UUID::toString).toList());
            p.layouts.forEach((kit, layout) -> y.set(path + "layouts." + kit, Arrays.asList(layout)));
        });
        try { y.save(file); }
        catch (IOException e) { getLogger().severe("Speichern fehlgeschlagen: " + e.getMessage()); }
    }
    public Arena createArena(String name) {
        Arena a = new Arena(name, nextArenaIndex++);
        arenas.put(name, a);
        return a;
    }
}

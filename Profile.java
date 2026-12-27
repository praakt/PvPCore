package de.pvpcore;

import java.util.*;
import org.bukkit.inventory.ItemStack;

public final class Profile {
    public static final int PLACEMENTS = 3;
    public String name = "?";
    public Rank rank = Rank.SPIELER;
    public int elo = 1000, placed, placementWins, wins, losses;
    public boolean elytra, friendsOnly;
    public long bannedUntil; // 0 = nicht gebannt, -1 = permanent
    public final Set<UUID> friends = new LinkedHashSet<>();
    public final Map<String, ItemStack[]> layouts = new HashMap<>();

    public boolean ranked() { return placed >= PLACEMENTS; }
    public boolean banned() { return bannedUntil == -1 || bannedUntil > System.currentTimeMillis(); }
    public String tierText() {
        if (!ranked()) return "<gray>Unranked";
        Tier t = Tier.of(elo);
        return "<" + t.color + ">" + t.label;
    }
    /** Einstufung in den ersten 3 Ranked-Matches, danach klassisches Elo. */
    public void result(boolean won, int enemyElo) {
        if (won) wins++; else losses++;
        if (!ranked()) {
            placed++;
            if (won) placementWins++;
            if (ranked()) elo = 800 + placementWins * 150;
            return;
        }
        double expected = 1.0 / (1.0 + Math.pow(10, (enemyElo - elo) / 400.0));
        int change = (int) Math.round(28 * ((won ? 1 : 0) - expected));
        elo = Math.max(0, elo + change);
    }
}

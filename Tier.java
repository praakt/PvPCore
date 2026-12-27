package de.pvpcore;

/** Ranked-Stufen mit Mindest-Elo. */
public enum Tier {
    D("D", 0, "#8b6f47"), DP("D+", 900, "#b08d57"), C("C", 1000, "#9e9e9e"), CP("C+", 1100, "#d0d0d0"),
    B("B", 1200, "#4fc3f7"), BP("B+", 1350, "#2979ff"), A("A", 1500, "#69f0ae"), AP("A+", 1650, "#00c853"),
    S("S", 1850, "#ffd740"), SP("S+", 2100, "#ff3d7f");

    public final String label, color; public final int min;
    Tier(String label, int min, String color) { this.label = label; this.min = min; this.color = color; }
    public static Tier of(int elo) {
        Tier result = D;
        for (Tier t : values()) if (elo >= t.min) result = t;
        return result;
    }
}

package de.pvpcore;

/** Spielerränge. Die Reihenfolge bestimmt die Sortierung in der Tab-Liste. */
public enum Rank {
    SPIELER("Spieler", "#aaaaaa", "#dddddd"),
    VIP("VIP", "#3dff8f", "#00c2a8"),
    MEDIA("Media", "#ff5fd2", "#9b5cff"),
    FAMOUS("Famous", "#ffe259", "#ff8a00"),
    ADMIN("Admin", "#ff4b4b", "#ff9068"),
    OWNER("Owner", "#b30000", "#ff2d55");

    public final String label, from, to;
    Rank(String label, String from, String to) { this.label = label; this.from = from; this.to = to; }
    public String gradient(String text) { return "<gradient:" + from + ":" + to + ">" + text + "</gradient>"; }
    public String prefix() { return gradient("<b>" + label.toUpperCase() + "</b>") + " <dark_gray>| "; }
    public boolean vip() { return this != SPIELER; }
}

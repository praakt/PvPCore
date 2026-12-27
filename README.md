# PvPCore (Paper 26.3)

## .jar bauen (ohne Installation)
1. Auf github.com ein neues Repository erstellen.
2. Diese ZIP entpacken und den INHALT des Ordners PvPCore hochladen (inkl. Ordner `.github`).
   Fehlt `.github`, lege die Datei `.github/workflows/build.yml` über "Add file > Create new file" an.
3. Tab "Actions" > "Build" öffnen und auf den grünen Haken warten.
4. Unten bei "Artifacts" `PvPCore-jar` laden und die .jar nach `plugins/` legen.

Lokal: JDK 25 + Gradle, dann `gradle build` (Ergebnis in `build/libs/`).

## Einrichtung
1. `/setlobby`
2. `/arena create test`, `/arena test pos1`, `/arena test pos2` an zwei gegenüberliegenden Ecken. Der Boden muss IM Bereich liegen und nach oben genug Luft sein
3. `/arena test duel pos1`, `/arena test duel pos2` (Spawns innerhalb des Bereichs)
4. Inventar füllen, `/kit create NoDebuff` (mindestens 5 Kits für Ranked)
5. `/admin` > Kits: Linksklick = Ranked, Rechtsklick = zerstörbar
6. `/rank <name> owner`

## Befehle
/duel, /spec, /party, /friend, /lobby; Admin: /arena, /kit, /rank, /admin, /setlobby

## Gut zu wissen
- Jeder Kampf läuft in einer Kopie der Arena (Welt `pvp_arenas`), das Original wird nie verändert.
- Kopiert werden Blöcke, aber keine Kisteninhalte, Schildtexte, Biome oder Entities.
- Party-Mitglieder entfernen: Shift-Klick auf den Kopf im Party-Menü.

# Roadmap

Jede /loop-Iteration erledigt den nächsten offenen Punkt (von oben nach unten), testet ihn und pusht.

## ✅ Iteration 1 – Fundament
- [x] Paper 1.21.11 + Setup-/Startskripte (Windows & Linux), Plugins per Modrinth (LuckPerms, ViaVersion, ViaBackwards, WorldEdit, Chunky)
- [x] Plugin **GamblingCore**: eigene Economy (Coins, /money, /pay, /baltop, /eco, /daily mit Streak)
- [x] Lobby (schwebende Insel, Brunnen, Portale, Hologramme) – Join immer in die Lobby
- [x] Casino-Halle mit Dealern & Slot-Automaten
- [x] Spiele: Roulette, Blackjack, Baccarat, Slots, Münzwurf, Bank
- [x] Gambling-Attack: Survival-Hauptwelt mit Spawn-Platz, Spawnschutz, Weltgrenze, /sell
- [x] Getrennte Inventare Hub ↔ Survival, Kampf-Sperre für /lobby
- [x] Unit-Tests für Spiellogik + Bot-Smoke-Test (alle grün)

## ✅ Iteration 2 – HUD
- [x] Sidebar (Bereich, Konto, Casino-Bilanz, Daily-Status), flackerfrei; `/hud` blendet sie aus
- [x] Tablist mit Header/Footer, Online-Zähler, Ping, farbiger Bereichs-Punkt vor dem Namen
- [x] Windows-Fixes: setup.ps1 (PowerShell 5.1), start.bat (veraltetes Java-Flag)

## ✅ Iteration 3 – Casino wie eine Mod
- [x] Eigenes Resourcepack (aus Code generiert): 52 Karten + Rückseite, Chips, Roulette-Rad, Kugel, Filz-Menüs
- [x] Eingebauter Webserver liefert das Pack aus, Fallback auf Papier ohne Pack
- [x] Menüs mit echten Karten, Chip-Einsatzleiste, Filz-Hintergrund
- [x] **Blackjack-Tisch physisch**: hinsetzen (Hocker), Karten fliegen auf den Tisch, Dealer-Karte wird umgedreht, Chips-Stapel, Hotbar-Steuerung, Anzeige über dem Platz, 3 Plätze
- [x] **Roulette-Rad physisch**: Rad dreht sich auf dem Tisch, Kugel läuft aus und landet im richtigen Fach

## ✅ Iteration 4 – Alle Tische physisch
- [x] Baccarat-Tisch physisch (Bank oben, Spieler unten, Wetten per Hotbar)
- [x] Slot-Automaten mit sichtbaren Walzen vorne am Gerät, Hebel ziehen, Anzeige oben, Jackpot-Effekte
- [x] Gewinn-Chips werden vom Dealer zum Spieler geschoben, verlorene Chips wandern zum Dealer
- [x] Dealer dreht sich beim Austeilen zum Spieler
- [x] Casino-Halle bleibt geladen (Tisch-Displays verschwinden nie)
- [x] **Casino-Umbau**: Holzvertäfelung, Kassettendecke mit warmem Licht, Teppichmuster, Tisch-Inseln mit Hängelampen, Bar mit Barkeeper (Drink aufs Haus), Bank mit Gitter, Lounge-Sofas, 10 Slot-Automaten
- [x] **Lobby aufgehübscht**: Blumenbeete, Bänke, Schachbrett um den Brunnen, durchgehender Rand
- [x] Screenshots in der README (automatisch gerendert, `tests/bot/screenshots.js`)

## ⏳ Als Nächstes
- [ ] **Casino 2.0**: Glücksrad (großes Rad an der Wand), Crash-Spiel, Poker gegen Freunde (Texas Hold'em, 2–6 Spieler), PvP-Münzwurf (`/cf <spieler> <betrag>`)
- [ ] **Jackpot-Pool**: Teil jedes Einsatzes geht in einen Server-Jackpot, Anzeige als Hologramm
- [ ] **Gambling-Attack Features**: Spieler-Shops (Schild-/Kisten-Shops), Grundstücksschutz (Claims), Team-/Clan-System, Shop-Viertel am Spawn
- [ ] **Coins verdienen**: Jobs (Miner, Farmer, Holzfäller), Quests, Belohnung für Spielzeit
- [ ] **Ränge per LuckPerms** (Spieler / VIP-Spaß-Rang „High Roller“ ab X Coins / Admin), Chat-Prefixe
- [ ] **Voice-Chat** (Simple Voice Chat Plugin – Client-Mod optional)
- [ ] **Minigames-Portal** im Westen der Lobby (z. B. Parkour mit Coin-Belohnung, Spleef)
- [ ] **V-Server-Betrieb**: systemd-Dienst, automatische Backups, Docker-Variante
- [ ] Java 25 / Minecraft 26.x Update, sobald alle Plugins bereit sind

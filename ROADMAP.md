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

## ⏳ Als Nächstes
- [ ] **Screenshots** der Lobby & des Casinos für die README (Headless-Render)
- [ ] **Casino 2.0**: Glücksrad (großes Rad an der Wand), Crash-Spiel, Poker gegen Freunde (Texas Hold'em, 2–6 Spieler), PvP-Münzwurf (`/cf <spieler> <betrag>`)
- [ ] **Jackpot-Pool**: Teil jedes Einsatzes geht in einen Server-Jackpot, Anzeige als Hologramm
- [ ] **Gambling-Attack Features**: Spieler-Shops (Schild-/Kisten-Shops), Grundstücksschutz (Claims), Team-/Clan-System, Shop-Viertel am Spawn
- [ ] **Coins verdienen**: Jobs (Miner, Farmer, Holzfäller), Quests, Belohnung für Spielzeit
- [ ] **Ränge per LuckPerms** (Spieler / VIP-Spaß-Rang „High Roller“ ab X Coins / Admin), Chat-Prefixe
- [ ] **Voice-Chat** (Simple Voice Chat Plugin – Client-Mod optional)
- [ ] **Minigames-Portal** im Westen der Lobby (z. B. Parkour mit Coin-Belohnung, Spleef)
- [ ] **V-Server-Betrieb**: systemd-Dienst, automatische Backups, Docker-Variante
- [ ] Java 25 / Minecraft 26.x Update, sobald alle Plugins bereit sind

# 🎰 Gambling-Server

Ein Minecraft-Server für dich und deine Freunde (~6 Leute) mit drei Bereichen:

| Bereich | Was ist das? |
|---|---|
| **Lobby** | Schwebende Insel mit Brunnen, Kirschbäumen und Portalen. Hier landet man **immer** beim Joinen. |
| **Casino** | Große Halle mit Dealern: **Roulette, Blackjack, Baccarat, Slots, Münzwurf** + Bank. Gespielt wird mit Ingame-Coins. |
| **Gambling-Attack** | Survival-Welt im CraftAttack-Stil (inkl. Nether/End). Items mit `/sell` zu Coins machen – und im Casino verzocken. |

Lobby und Casino werden vom eigenen Plugin **GamblingCore** automatisch gebaut. Das Survival-Inventar bleibt
getrennt: In Lobby/Casino hast du nur Navigator & Co., in der Attack-Welt wieder dein echtes Inventar.

- Minecraft **1.21.11** (Paper) – dank ViaVersion können auch neuere/ältere Clients joinen
- Java **21**

## Schnellstart (Windows-PC)

1. **Java 21** installieren: https://adoptium.net/temurin/releases/?version=21 (JDK, Windows x64, .msi)
2. Dieses Repo herunterladen (grüner „Code“-Button → *Download ZIP*) und entpacken – oder `git clone`.
3. `scripts\setup.bat` doppelklicken → lädt Paper + Plugins nach `run\`.
4. `scripts\start.bat` doppelklicken → Server läuft.
5. Im Server-Fenster dich und deine Freunde freischalten (Whitelist ist an):
   ```
   whitelist add DeinName
   op DeinName
   ```
6. Freunde verbinden: siehe [docs/HOSTING.md](docs/HOSTING.md) (playit.gg-Tunnel oder Port-Freigabe).

## Schnellstart (Linux / V-Server)

```bash
sudo apt install openjdk-21-jre-headless python3 curl git
```
```bash
git clone https://github.com/beno-coding/gambling-server.git && cd gambling-server
```
```bash
./scripts/setup.sh
```
```bash
./scripts/start.sh
```

## Befehle

| Befehl | Wirkung |
|---|---|
| `/lobby` (`/spawn`, `/hub`) | In die Lobby |
| `/casino` | Ins Casino |
| `/attack` | In die Gambling-Attack Welt (an deine letzte Position) |
| `/games` | Casino-Spielemenü (nur im Casino) |
| `/money [spieler]` | Kontostand |
| `/pay <spieler> <betrag>` | Coins überweisen (`5k` = 5.000, `1m` = 1.000.000) |
| `/baltop` | Rangliste |
| `/daily` | Tagesbonus (mit Streak) |
| `/hud` | Sidebar ein-/ausblenden |
| `/sell [hand\|all]` | Items verkaufen (nur in der Attack-Welt), Preise in `config.yml` |
| `/eco <give\|take\|set> <spieler> <betrag>` | Admin: Coins ändern |
| `/gc rebuild <lobby\|casino\|attack>` | Admin: Bereich neu bauen |
| `/gc build` | Admin: Baumodus in Lobby/Casino |
| `/gc setattackspawn` | Admin: Attack-Spawn an deine Position verlegen |

## Casino-Spiele

| Spiel | Regeln / Auszahlung |
|---|---|
| Roulette | Europäisch (eine 0). Rot/Schwarz/Gerade/Ungerade/1-18/19-36: 2x · Dutzend/Reihe: 3x · Zahl: 36x |
| Blackjack | 6 Decks, Dealer steht auf 17, Blackjack 3:2, Double auf 2 Karten |
| Baccarat | Punto Banco, Spieler 2x, Bank 1,95x, Unentschieden 9x |
| Slots | 3 Walzen, 2 oder 3 gleiche gewinnen, 3 Nethersterne = 500x (Quote ≈ 94,6 %) |
| Münzwurf | Kopf oder Zahl, 1,95x |

Einsatz wird unten im Menü eingestellt (−/+ Chips, Shift-Klick = x10, Klick auf Gold = All-in).

## Projektstruktur

```
plugin/          Eigenes Plugin GamblingCore (Java, Gradle)
dist/            Fertig gebautes GamblingCore.jar
server/          Server-Vorlagen (server.properties, Plugin-Liste)
scripts/         setup/start für Windows & Linux
tests/bot/       Automatischer Bot-Test
docs/            Hosting-Anleitung
ROADMAP.md       Was fertig ist und was als Nächstes kommt
```

Plugin selbst bauen: `./gradlew :plugin:build` (Tests laufen mit).

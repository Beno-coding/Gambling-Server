# 🎰 Gambling-Server

Ein Minecraft-Server für dich und deine Freunde (~6 Leute) mit drei Bereichen:

| Bereich | Was ist das? |
|---|---|
| **Lobby** | Schwebende Insel mit Brunnen, Blumenbeeten, Portalen und Bestenlisten (Bedwars-Siege, Reichste, Parkour). Hier landet man **immer** beim Joinen. Im Westen: **Parkour** mit Bestzeiten & Coin-Belohnung, dahinter die **Spleef-Arena**. |
| **Casino** | Große Halle mit Dealern: **Roulette, Blackjack, Baccarat, Slots, Münzwurf** + Bank. Gespielt wird mit Ingame-Coins. |
| **Gambling-Attack** | Survival-Welt im CraftAttack-Stil (inkl. Nether/End). Items mit `/sell` zu Coins machen – und im Casino verzocken. |

| Lobby | Casino |
|---|---|
| ![Lobby](docs/screenshots/lobby.jpg) | ![Casino](docs/screenshots/casino.jpg) |
| ![Lobby Portale](docs/screenshots/lobby-portale.jpg) | ![Slots](docs/screenshots/casino-slots.jpg) |

<sub>Automatisch gerenderte Vorschau (ohne Resourcepack, Dealer, Karten & Roulette-Rad – die sieht man nur im Spiel).</sub>

Lobby und Casino werden vom eigenen Plugin **GamblingCore** automatisch gebaut. Das Survival-Inventar bleibt
getrennt: In Lobby/Casino hast du nur Navigator & Co., in der Attack-Welt wieder dein echtes Inventar.

- Minecraft **1.21.11** (Paper) – dank ViaVersion können auch neuere/ältere Clients joinen
- Java **21**
- **1.8-PvP** in Bedwars, TNT-Wars und Gambling-Attack: kein Angriffs-Cooldown, kein Schwungangriff, 1.8-Schaden und -Rückstoß, Schwert-Blocken per Rechtsklick (einstellbar unter `pvp:` in der `config.yml`). Dank ViaRewind kann man sogar mit einem **1.8.9-Client** joinen.
- **Voice-Chat** in der Nähe (Simple Voice Chat – optionale Client-Mod, siehe [docs/HOSTING.md](docs/HOSTING.md))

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

## Schnellstart (Mac)

1. **Java 21** installieren: https://adoptium.net/temurin/releases/?version=21&os=mac
   (Apple-Chip M1–M4 → *aarch64*, Intel-Mac → *x64*, die `.pkg`-Datei)
2. Repo herunterladen: [ZIP-Download](https://github.com/beno-coding/gambling-server/archive/refs/heads/claude/sharp-gauss-hf07ek.zip) und entpacken (Doppelklick).
3. Im Ordner `mac/` **`1-Einrichten.command`** doppelklicken → lädt Paper + Plugins.
   Beim ersten Mal sagt macOS evtl. *„nicht verifizierter Entwickler“*: **Rechtsklick → Öffnen → Öffnen**.
   Fragt macOS nach den *Befehlszeilentools* (für python3) → installieren, danach nochmal doppelklicken.
4. **`2-Server-starten.command`** doppelklicken → Server läuft (der Mac schläft dabei nicht ein).
5. Im Server-Fenster `whitelist add DeinName` und `op DeinName`.
6. Freunde verbinden: playit.gg gibt's auch für macOS, siehe [docs/HOSTING.md](docs/HOSTING.md).

Falls die Doppelklick-Dateien nicht starten („keine Berechtigung“), einmal im Terminal im entpackten Ordner:
```bash
chmod +x mac/*.command scripts/*.sh
```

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
| `/crash` | Crash-Spiel (setzen / aussteigen) |
| `/bw` | Bedwars-Menü: Solo, Duo, 3er, 4er (nur so viele Inseln wie Teams), Testmodus, Statistik |
| `/bw stats [spieler]` / `/bw top` | Bedwars-Statistik (Siege, Kills, finale Kills, Betten, K/D) und Bestenliste |
| `/tnt join [rot\|blau]` / `/tnt team` | TNT-Wars: Team wählen, Mauer in der Mitte wegsprengen, Kanonen bauen (Dispenser, Kolben, Observer …), Gegner wegsprengen. Abgebaute Blöcke landen im Inventar |
| TNT-Wars-Rundenmodus | Unbegrenzte Rundenzeit, jede Runde frische Arena + 15 s Vorbereitung (Kanonen bauen, noch nichts explodiert). Erstes Team mit **7 Rundensiegen** gewinnt (12 Runden, Seitenwechsel nach Runde 6, bei 6:6 Entscheidungsrunde). Spawn-Plattform unzerstörbar, 3 s Spawnschutz – kein Spawn-Trapping. |
| `/tnt test [rot\|blau]` | TNT-Wars-Testmodus alleine: Ziel-Puppen auf der Gegnerseite, unendlich Leben, keine Zeit – Ende mit `/tnt stop` |
| `/gf` | **Gunfight** – Taktik-Shooter auf der eigenen Map *Oase* (siehe unten) |
| `/spleef [join\|leave]` | Spleef-Arena (Letzter auf dem Feld gewinnt den Pott) |
| `/lotto [kaufen <anzahl>]` | Wochen-Lotterie, Ziehung sonntags 20 Uhr |
| `/cf <spieler> <betrag>` | Münzwurf-Duell |
| `/sell [hand\|all]` | Items verkaufen (nur in der Attack-Welt), Preise in `config.yml` |
| `/claim` / `/unclaim` | Grundstück (Chunk) sichern / freigeben – nur in Gambling-Attack |
| `/trust <spieler>` / `/untrust` | Freund darf auf deinen Grundstücken bauen |
| `/claims` | Deine Grundstücke |
| `/job` | Job wählen und Level ansehen |
| `/stand mieten` / `/stand aufgeben` | Marktstand am Spawn |
| `/quests` | Deine 3 Tagesquests |
| `/rang` | Dein Rang (nach Kontostand) und alle Ränge |
| `/team …` / `/tc` | Team gründen, einladen, Team-Chat |
| `/eco <give\|take\|set> <spieler> <betrag>` | Admin: Coins ändern |
| `/tnt start\|stop`, `/bw start\|stop` | Admin: Runde sofort starten (ab 2 Spielern) / abbrechen |
| `/gc rebuild <lobby\|casino\|attack>` | Admin: Bereich neu bauen |
| `/gc build` | Admin: Baumodus in Lobby/Casino |
| `/gc setattackspawn` | Admin: Attack-Spawn an deine Position verlegen |

## Gambling-Attack – Survival mit Freunden

- **Grundstück sichern:** in deinem Chunk `/claim` – niemand außer dir (und Leuten mit `/trust`) kann dort bauen, Kisten öffnen oder Tiere schlagen.
- **Team:** `/team create <name> [farbe]`, Freunde mit `/team invite` holen – ihr baut gemeinsam auf allen Team-Grundstücken, `/tc` ist der Team-Chat, kein Friendly Fire.
- **Shop-Viertel:** Rund um den Spawn stehen 8 Marktstände – in einen freien Stand stellen, `/stand mieten` (500 Coins), dann darfst du dort bauen und deinen Shop aufziehen. Alle kommen am Spawn vorbei!
- **Eigener Shop:** Kiste hinstellen, Wandschild daran, Item in die Hand nehmen und Schild beschriften:
  ```
  [Shop]
  Verkauf 16      (oder: Ankauf 16)
  100
  ```
  Kunden klicken aufs Schild – das Geld landet direkt auf deinem Konto.
- **Coins verdienen:** `/job` (Miner, Holzfäller, Farmer, Jäger, Fischer – mit Leveln), `/sell` (Items an den Server), `/daily`, Spielzeit-Bonus, eigene Shops – und dann ab ins Casino.

## Bedwars

- **Modi:** Solo, Duo, 3er- und 4er-Teams – es werden nur so viele Inseln gebaut, wie es Teams gibt. Mitglieder eines `/team` landen möglichst zusammen.
- **Map:** schwebende Team-Inseln (Generator, Bett, Item-Shop, Team-Verbesserungen), Diamant-Inseln dazwischen, Smaragd-Terrassen in der Mitte – mit drehenden Blöcken und Countdown.
- **Item-Shop** mit Reitern: Schnellkauf, Blöcke (Wolle, Ton, sprengfestes Glas, Endstein, Holz, Obsidian), Nahkampf, Rüstung (dauerhaft), Werkzeuge (stufenweise, nach dem Tod −1 Stufe), Fernkampf, Tränke (Tempo, Sprung, Unsichtbarkeit – Rüstung wird mit ausgeblendet), Extras (Feuerball, TNT, Enderperle, Wasser, Schwamm, Brücken-Ei, Turm-Kit, Eisenwächter, Silberfisch-Ball, Schutzmilch). Shift-Klick kauft 5x.
- **Team-Verbesserungen** (Diamanten): Scharfe Klingen, Verstärkte Rüstung I–IV, Flinke Hände (Eile), Schmiede I–IV (mehr Eisen/Gold, Smaragde in der Basis), Heilquelle, bis zu 3 Fallen (Blend-, Konter-, Alarm-, Müdigkeitsfalle).
- **Ablauf:** Diamant II (6 min), Smaragd II (12), Diamant III (18), Smaragd III (24), **Betten weg** (30), **Showdown** (40, alle leuchten), Spielende (50). Sidebar zeigt Teams, nächstes Ereignis, Kills.
- **Team-Insel:** Generator wird unter Teamkollegen geteilt (alle, die dort stehen, bekommen die Items), keine Rempelei unter Teamkollegen, **Teamkiste** (Gegner kommen erst ran, wenn euer Team raus ist) und **Endertruhe** (nur für dich, nur diese Runde).
- **Anzeige:** Teamfarbe vor dem Namen und in der Tabliste, Herzen unter dem Namen, Bogentreffer zeigen die Restherzen. Holzschwert/Werkzeuge kann man nicht wegwerfen, Rüstung nicht ausziehen.
- **Kämpfe:** Void-Kills zählen für den, der zuletzt zugeschlagen hat; Beute (Eisen/Gold/Diamant/Smaragd) geht an den Killer. Feuerball/TNT machen wenig Schaden, aber viel Rückstoß (Feuerball-Sprung).
- **Coins:** Sieg 500, Teilnahme 50, pro Kill 10, finaler Kill 25, Bett 50 (`config.yml`).
- **Verbindung verloren?** Einfach neu joinen – solange dein Bett steht, bist du nach 5 s wieder auf deiner Insel (3 Minuten Zeit).
- **Testmodus:** `/bw test` – alleine mit Startkapital Shop, Verbesserungen und Bettabbau ausprobieren, `/bw stop` beendet.

## Gunfight (Taktik-Shooter)

**Warteraum:** Navigator → Gunfight bringt dich in den Warteraum. Dort per Hotbar Team wählen, **Agent wählen und festlegen**, Map abstimmen. Ein Admin startet mit **`/start`**. Nach dem Match geht's zurück in den Warteraum.

**Maps** (eigene Entwürfe, abwechselnd oder per Abstimmung `/gf vote <map>`) – verwinkelt mit Knick-Gängen, versetzten Türen, Säulen und Podesten; von den Spawns sieht man weder auf die Plätze noch in die Mitte, keine Sichtlinie länger als ~48 Blöcke:
- **Oase** – Wüstenstadt, Bomben-Plätze A/B, Markt, Teleporter zwischen A- und B-Vorplatz
- **Hafen** – Container, Kanal mit drei Brücken, Lagerhallen
- **Tempel** – Dschungel-Ruine mit **drei** Bomben-Plätzen A, B, C

**Agenten** (eigene Figuren; Fähigkeiten in Slot 4 = kaufbar, 5 = Signatur gratis pro Runde, 7 = Ultimate):
| Agent | Rolle | Kaufbar | Signatur | Ultimate |
|---|---|---|---|---|
| Nebel | Smoker | Rauchkapsel | Fernnebel (Rauch, wo du hinschaust) | Nebelbank (3 Rauchwolken) |
| Glut | Smoker | Brandflasche | Feuerwall | Inferno |
| Funke | Angreifer | Blitzladung | Schub (Sprung nach vorne) | Adrenalin (schnell, treffsicher, sofort nachladen) |
| Echo | Aufklärer | Schockpfeil | Ortungsimpuls (Gegner leuchten) | Weitsicht (alle Gegner leuchten) |
| Bollwerk | Wächter | Stolperdraht | Schildwand (kugelfest) | Sperrzone |
| Lumen | Wächter | Heilwelle | Schutzschild (+25 für dein Team) | Wiedergeburt (Teamkollege zurück) |

Die Ultimate lädt sich durch Kills, Tode, Bombe legen und entschärfen auf. Pro Team kann jeder Agent nur einmal festgelegt werden.

**Wie in Valorant:** Rauch ist eine dichte, runde Wolke (18 s, löst sich auf), Nebel zeigt beim Zielen einen Vorschau-Kreis. Flashes blenden je nach Blickwinkel (voll reinschauen ~4 s weiß, seitlich ~2 s, weggedreht nur kurz). Granaten/Fähigkeiten ziehen eine farbige Spur. Wallbangs hinterlassen gelbe Ein- und Austrittslöcher, zeigen „WALLBANG“ und machen keinen Kopfschuss-Instakill (halber Schaden, Kopf nur leicht erhöht). Entschärfen und Legen sind für alle hörbar, den Fortschritt sieht nur der Entschärfer – Faken möglich.

- **Ablauf:** 20 s Kaufphase (Spawn gesperrt) → 100 s Runde. Angreifer legen die **Bombe** auf A/B (Bombe in die Hand, schleichen, 4 s stillhalten), danach 45 s bis zur Explosion. Verteidiger **entschärfen** (an der Bombe schleichen, 7 s – ab der Hälfte bleibt der Fortschritt). Jeder hat ein Leben pro Runde.
- **Match:** erstes Team mit **7 Rundensiegen** gewinnt, Seitenwechsel nach Runde 6, bei 6:6 Entscheidungsrunde.
- **Eigene 3D-Modelle und Sounds** im Resourcepack (Pistole, Revolver, Maschinenpistole, Schrotflinte, Sturmgewehr, Scharfschützengewehr, **Karambit**, Bombe) – ohne Pack sieht man Hacken/Schwert. Realistisches Gefühl: Kamera-Rückstoß (bei Dauerfeuer steigend, erholt sich danach), Mündungsfeuer, Ziehzeit beim Waffenwechsel, Nachlade-Anzeige am Item, Laufgeschwindigkeit je Waffe (Karambit am schnellsten), Schadensabfall auf Distanz.
- **Waffen** (Rechtsklick = schießen, gedrückt halten bei Automatik, **F = zielen/zoomen**, **Q = nachladen**): Pistole (gratis), Revolver 800, Maschinenpistole 1600, Schrotflinte 1850, Sturmgewehr 2900, Scharfschützengewehr 4700 (mit Zielfernrohr-Ansicht beim Zoomen). Kopfschüsse machen viel mehr Schaden. Karambit: 50, von hinten 100 – mit **F** lässt du ihn um den Fingerring wirbeln (Taste in den Minecraft-Steuerungen auf z. B. Y umlegbar: „Gegenstand mit Zweithand tauschen“).
- **Ausrüstung:** Leichter Schild 400, Schwerer Schild 1000, Rauchgranate 200, Blendgranate 250 (Kaufmenü = Smaragd in der Kaufphase).
- **Credits:** Start 800, Sieg +3000, Niederlage +1900 (+500 pro Niederlage in Folge), Kill +200, Bombe legen +300. Wer stirbt, verliert seine Ausrüstung.
- **Wie im Taktik-Shooter:** Namen der Gegner sind unsichtbar, dafür hört man **Schritte** (Schleichen = lautlos). Schleichen macht nur langsamer, nicht kleiner. Waffen von Toten liegen am Boden und können aufgehoben werden, **Shift+Q** wirft deine Waffe einem Teamkollegen zu. Kugeln gehen durch Kisten/Fässer (halber Schaden). Kill-Belohnung je Waffe (Messer +1500, Schrot +900, MP +600, Pistole/Gewehr +300, Scharfschütze +100). Assists ab 50 Schaden, MVP der Runde (★), Callouts in der Sidebar und an dein Team, nach dem Tod schaust du einem Teamkollegen zu. `/gf stats` zeigt die Tabelle (K/A/T, ★, Credits deines Teams).
- **Granaten:** Rauch, Blend, **Spreng** (bis 90 Schaden) und **Brand** (7 s Feuerfläche, Rauch löscht sie). Verteidiger können ein **Entschärfer-Set** kaufen (doppelt so schnell).
- **Deathmatch:** `/gf dm` (oder Navigator Shift-Klick) – jeder gegen jeden, Respawn nach 2 s, alle Waffen gratis, wer zuerst 25 Kills hat, gewinnt (max. 10 Minuten).
- **Waffen-Skins:** eigene Bundles **Glutkern** (schwarzer Obsidian mit glühenden Lava-Adern) und **Frostbiss** (weißes Porzellan mit leuchtendem Eisblau) für alle Waffen und den Karambit inkl. Inspect – im Warteraum (Amethyst) oder mit `/gf skins` wählen, wird gespeichert.
- **Waffen falsch herum in der Hand?** Im Testmodus (oder als Admin) `/gf ausrichtung` eingeben, bis der Lauf nach vorne zeigt – wird gespeichert und gilt für alle.
- **Befehle:** `/gf join [rot|blau]` (Warteraum), `/gf agent`, `/gf maps`, `/gf vote <map>`, `/gf stats`, `/start` (Admin, im Warteraum), `/gf test [map]` (alleine mit Ziel-Puppen und 9000 Credits üben), `/gf leave`, `/gf zuschauen`, Admin: `/gf start`, `/gf stop`. Im Navigator: Linksklick anmelden, Rechtsklick Testmodus.

## Casino – so fühlt es sich an

Das Casino arbeitet mit einem **eigenen Resourcepack** (wird beim Joinen automatisch angeboten – bitte annehmen):
echte Spielkarten, Chips, ein Roulette-Rad und Filz-Menüs. Die Tische sind **physisch**:

| Ort | Wie spielen? |
|---|---|
| **Blackjack-Tisch** | **Alle spielen zusammen gegen einen Dealer.** Auf den Tisch klicken → Hocker. *Setzen* (Smaragd) – ab dem ersten Einsatz 15 s Wettphase (sobald alle gesetzt haben, geht's sofort los). Dann ist jeder reihum dran: *Karte / Halten / Verdoppeln* (25 s). Der Dealer deckt einmal für alle auf. |
| **Baccarat-Tisch** | **Gemeinsame Runde:** jeder setzt per Hotbar auf *Spieler*, *Unentschieden* oder *Bank*, nach der Wettphase wird einmal in der Tischmitte für alle ausgeteilt. |
| **Roulette** | **Gemeinsame Runde:** Wetten wählen (auch mehrere), 15 s Wettfenster für alle am Tisch, dann dreht sich das echte Rad einmal für alle. |
| **Slot-Automaten** | Klick auf den Automaten oder den Hebel = drehen, Shift-Klick = Einsatz ändern. Walzen drehen sich vorne am Gerät. |
| **Poker** | Texas Hold'em gegen Freunde (2–6): Klick auf den Tisch, Chips kaufen. Deine 2 Karten stehen vor dir – **nur du siehst die Vorderseite**. Hotbar: Fold / Check-Call / Raise / All-in. Blinds 10/20. |
| **Münzwurf** | Über `/games`. |
| **Pferderennen** | Durch die Tür in der Ostwand zur Rennbahn: beim Buchmacher auf eines von 6 Pferden wetten (eigene Quoten), 30 s später geht's los. |
| **Crash** | Raketen-Item in der Hotbar (Slot 3): Rechtsklick = setzen, während des Flugs = aussteigen, Shift = Einsatz ändern. Bis 100x. |
| **Glücksrad** | Großes Rad an der Nordwand: Feld wählen (2x–24x), das Rad dreht sich. |
| **Duell** | `/cf <spieler> <betrag>` – Münzwurf gegen einen Freund, Gewinner nimmt alles. |
| **Jackpot** | 1 % jedes Einsatzes landet im Jackpot – 3 Nethersterne am Automaten oder pures Glück gewinnt ihn. |
| **Bar** | Barkeeper anklicken – ein Drink aufs Haus. |
| **Bank** | Kontostand, Tagesbonus, Rangliste. |

Alle Spiele gibt es zusätzlich als Menü über `/games`.

## Casino-Spiele (Regeln)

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
scripts/         setup/start für Windows & Linux/Mac
mac/             Doppelklick-Starter für macOS
tests/bot/       Automatischer Bot-Test
docs/            Hosting-Anleitung
ROADMAP.md       Was fertig ist und was als Nächstes kommt
```

Plugin selbst bauen: `./gradlew :plugin:build` (Tests laufen mit).

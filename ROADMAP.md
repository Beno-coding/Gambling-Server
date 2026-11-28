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

## ✅ Iteration 5 – Casino 2.0 (Teil 1)
- [x] **Glücksrad** an der Nordwand: 4 Blöcke großes Rad dreht sich mit Klackern, Zeiger oben, 2x–24x (Quote 92 %)
- [x] **Jackpot-Pool**: 1 % jedes Einsatzes, Hologramm im Mittelgang + Tablist, Gewinn bei 3 Nethersternen oder als Mystery-Jackpot
- [x] **Münzwurf-Duell** `/cf <spieler> <betrag>` mit klickbarem Annehmen/Ablehnen, Gewinner nimmt den Pott (−2 %)

## ✅ Iteration 6 – Poker
- [x] **Texas Hold'em No-Limit** für 2–6 Freunde am physischen Tisch (ersetzt die Münzwurf-Insel; Münzwurf weiter über `/games`)
- [x] Blinds 10/20 (Config), Dealer-Button wandert, Big-Blind-Option, Min-Raise, All-in, **Side-Pots**, Split-Pots
- [x] Verdeckte Karten vor jedem Platz, Gemeinschaftskarten in der Mitte, Chip-Stapel für Einsätze & Pott, Anzeige pro Platz
- [x] Eigene Hand in der Hotbar (echte Karten), Fold / Check-Call / Raise-Menü (Min, ½ Pott, Pott, All-in) / All-in
- [x] 30-Sekunden-Zugtimer (dann Check oder Fold), Showdown mit Handnamen, Chips kaufen/nachkaufen, Aufstehen jederzeit
- [x] Tests: Hand-Bewertung, Side-Pots, 3.000 Zufallshände ohne Chip-Verlust, Bot-Hand am echten Tisch

## ✅ Iteration 7 – Crash
- [x] **Crash** für alle im Casino gleichzeitig: 10 s Wettphase, Rakete steigt (Bossbar + große Anzeige an der Westwand + fliegende Rakete), Aussteigen per Hotbar-Item oder `/crash`, bis 100x, Quote 96 %

## ✅ Iteration 8 – Gambling-Attack: Grundstücke & Shops
- [x] **Grundstücke** `/claim` (Chunk 16x16, 4 gratis, dann 250 Coins, max. 16), `/unclaim`, `/trust`, `/untrust`, `/claims`
- [x] Schutz vor Abbauen, Bauen, Kisten, Türen, Eimern, Tieren, Rahmen, Explosionen, Kolben, Lava/Wasser, Feuer; Anzeige „Grundstück von …“ beim Betreten
- [x] **Kisten-Shops**: Schild `[Shop]` / `Verkauf 16` oder `Ankauf 16` / Preis an Kiste, Item in der Hand – Kunden klicken aufs Schild; Kiste & Schild nur für den Besitzer, Trichter-Schutz
- [x] Bot-Test: Claim-Schutz, Trust, Shop-Kauf mit Geldfluss

## ✅ Iteration 9 – Jobs
- [x] **Jobs** `/job`: Miner, Holzfäller, Farmer (nur reife Pflanzen), Jäger, Fischer – Lohn pro Aktion, Level 1–20 (+5 % je Level), Wechsel-Cooldown
- [x] Schutz gegen Ausnutzen: selbst platzierte Erze/Stämme zahlen nichts (Markierung im Chunk)
- [x] **Spielzeit-Bonus**: alle 30 aktiven Minuten in Gambling-Attack 50 Coins (kein AFK)

## ✅ Iteration 10 – Teams
- [x] **Teams** `/team create|invite|join|leave|kick|info|list`, Team-Chat `/tc`, Team-Tag im Chat & in der Tablist
- [x] Teammitglieder bauen automatisch auf allen Team-Grundstücken, kein Friendly Fire
- [x] Neues Chat-Format: `[Team] Name » Nachricht`
- [x] **V-Server-Betrieb**: `install-vps.sh` (Java, Plugins, systemd-Dienst mit tmux-Konsole, tägliches Backup, Firewall), `backup.sh`/`backup.bat`

## ✅ Iteration 11 – Ränge & Quests
- [x] **Ränge nach Kontostand**: Neuling → Spieler (2,5k) → Zocker (10k) → High Roller (50k) → Wal (250k) → Casino-Legende (1M), Admin für OPs; Prefix im Chat, Namensfarbe in der Tablist, Zeile in der Sidebar, `/rang`
- [x] **Tagesquests** `/quests`: 3 zufällige Aufgaben pro Tag (Abbauen, Fällen, Monster, Angeln, Ernten, Erze, Casino-Runden/-Siege, Verkaufen), Belohnung + Bonus für alle 3

## ✅ Iteration 12 – Parkour
- [x] **Parkour** hinter dem West-Portal der Lobby (+ Navigator): 40 generierte Sprünge (immer schaffbar), 3 Checkpoints, Ziel
- [x] Stoppuhr in der Actionbar, Absturz -> letzter Checkpoint, Hotbar: Checkpoint / Neustart / Verlassen
- [x] Bestzeiten-Hologramm, 200 Coins für den ersten Lauf am Tag, +100 für neue Bestzeit

## ✅ Iteration 13 – Voice-Chat
- [x] **Simple Voice Chat** (Proximity + Gruppen) als Plugin, Doku für UDP-Port/playit, Firewall-Regel im V-Server-Skript

## ✅ Iteration 14 – Shop-Viertel
- [x] **8 Marktstände** im Kreis um den Gambling-Attack-Spawn (bunte Dächer, Laterne, Hologramm mit Besitzer)
- [x] `/stand mieten` (500 Coins) / `/stand aufgeben` – im eigenen Stand darf man trotz Spawnschutz bauen (z.B. Kisten-Shops), Teammitglieder auch

## ✅ Iteration 15 – Regression & Pferderennen
- [x] `tests/bot/run-all.sh`: alle 11 Bot-Testsuiten – **86/86 PASS**
- [x] **Pferderennbahn** hinter der Casino-Ostwand: Tribüne, 6 Bahnen, Startboxen, Zielbogen, Lichtmasten
- [x] 6 echte Pferde mit wechselnder Form & Quoten (92 %), Wetten beim Buchmacher, Rennen startet 30 s nach der ersten Wette, Bossbar „Es führt …“, Zieleinlauf, Feuerwerk
- [x] Baufehler legen das Plugin nicht mehr lahm (Rennbahn-Bau abgesichert)

## ✅ Iteration 16 – Lotterie
- [x] **Wochen-Lotto** `/lotto kaufen [anzahl]` (100 Coins/Los, max. 100), Pott = Startgeld + 90 % der Lose, Ziehung So 20:00 mit Namens-Roulette als Titel für alle, Hologramm in der Lobby; Admin: `/lotto ziehen`

## ✅ Iteration 17 – Spleef
- [x] **Spleef-Arena** südlich des Parkours (Brücke vom Parkour-Start, Navigator, `/spleef`): runder Schneeboden, Glaswand, erhöhter Zuschauerring
- [x] Anmelden per Klick aufs Gold oder `/spleef join`, ab 2 Spielern 15 s Countdown, Startgebühr in den Pott, Schaufel mit Effizienz X
- [x] Wer fällt, ist raus; nach 90 s Sudden Death (Boden bröckelt); Letzter gewinnt Pott + 100 Bonus; Boden wird automatisch erneuert

## ✅ Iteration 18 – Gemeinsam spielen
- [x] **Blackjack**: alle am Tisch spielen eine Runde gegen einen gemeinsamen Dealer (Wettphase, Spieler reihum mit Timer, Dealer deckt einmal auf) – Logik mit Unit-Tests
- [x] **Baccarat**: gemeinsame Wettphase, ein Austeilen in der Tischmitte für alle
- [x] **Roulette**: gemeinsames Wettfenster (mehrere Wetten pro Spieler), das Rad dreht sich einmal für alle
- [x] Resourcepack: `public-url` auch ohne `http://`, verwendete Adresse wird beim Start geloggt

## ✅ Iteration 19 – Feedback-Runde
- [x] **Poker**: eigene Karten nicht mehr in der Hand (andere konnten sie sehen) – sie stehen aufgestellt vor dir, Vorderseite **nur für dich sichtbar**, alle anderen sehen Rückseiten; Aufdecken beim Showdown
- [x] Gemeinschaftskarten größer & weiter auseinander, Kartentext über dem Pott (z.B. `A♥ K♠ 7♦`); Blackjack-/Baccarat-Karten größer, Kartentext über jedem Platz
- [x] Karten heißen jetzt J/Q/K wie auf den Texturen
- [x] **Spleef**: Countdown 5 s
- [x] **Crash-Item in der Hotbar** (Casino, Slot 3): Rechtsklick = setzen / aussteigen, Shift = Einsatz ändern, zeigt Countdown & aktuellen Gewinn

## ✅ Iteration 20 – TNT-Wars
- [x] **TNT-Wars** (eigene Welt): zwei schwebende Basen (Rot/Blau) mit 30 Blöcken Abgrund dazwischen
- [x] Kit: TNT, Redstone, Verstärker, Knöpfe, Hebel, Wassereimer, Feuerzeug, Baublöcke, Leiter – Nachschub alle 20 s; Team-Rüstung
- [x] **Wurf-TNT** (Feuerball, 2,5 s Abklingzeit) für schnelle Action, eigene Kanonen mit Redstone & Wasser
- [x] 3 Leben pro Spieler, 10 Minuten, Bossbar mit Team-Leben & Zeit, Sieger +300 Coins, alle anderen +50
- [x] Anmelden: `/tnt join` oder Navigator, ab 2 Spielern 10 s Countdown, Teams automatisch; `/tnt zuschauen`; Arena wird nach jeder Runde neu gebaut

## ✅ Iteration 21 – TNT-Wars-Feinschliff
- [x] Wurf-TNT begrenzt: 3 pro Leben, 5 s Abklingzeit
- [x] **Barriere** in der Mitte: Spieler kommen nicht rüber (Partikel-Vorhang in Teamfarbe), TNT & Blöcke fliegen durch; kein Brückenbau übers Niemandsland
- [x] Eisen-Spitzhacke (Effizienz III) + Schere im Kit

## ✅ Iteration 22 – Bedwars
- [x] **Bedwars** (eigene Welt) mit Modi **Solo** und **2er-Teams** – es werden **nur so viele Inseln gebaut, wie es Teams gibt** (bis 8), im Kreis um eine Mittelinsel
- [x] Pro Insel: Bett, Eisen-/Gold-Spawner, Händler; Mitte: Diamanten (4) & Smaragd
- [x] Händler: Wolle in Teamfarbe, Endstein, Holz, Glas, Obsidian, Schwerter, Rückstoß-Stock, Bogen/Pfeile, dauerhafte Rüstung, Spitzhacken, Schere, Goldapfel, TNT (zündet sofort), Feuerball, Enderperle, Wasser, Leitern
- [x] Nur gesetzte Blöcke abbaubar, Explosionen zerstören nur Spielerblöcke (Glas/Obsidian halten), kein Teamschaden
- [x] Mit Bett: Respawn nach 5 s, ohne Bett: Final Kill; Ressourcen gehen an den Killer; Bossbar mit Team-Status; Sieger +500, andere +50
- [x] `/bw solo|duo|leave|zuschauen`, Navigator (Links = Solo, Rechts = 2er)

## ✅ Iteration 23 – TNT-Wars 2.0
- Mauer aus Steinziegeln (3 dick, 23 hoch) in der Mitte – erst durchsprengen, dann trifft man die Gegnerseite
- Abgebaute Blöcke kommen direkt ins Inventar
- Volles Inventar: Dispenser, Observer, (Klebe-)Kolben, Schleim, Komparator, Redstone-Block, Trichter, Glas, Obsidian, Gerüst …
- Teams wählbar (`/tnt join rot|blau`, `/tnt team`, Navigator Rechtsklick) – ein Team darf max. 1 Spieler mehr haben, Rest wird ausgeglichen
- Admin: `/tnt start|stop`, `/bw start|stop`
- Inseln größer (35×23 statt 23×13)
- Bot-Test `tnt2-test.js` (12/12)

## ✅ Iteration 24 – TNT-Wars-Testmodus
- `/tnt test [rot|blau]` (oder Navigator Shift-Klick): alleine üben, 5 Ziel-Puppen auf der Gegnerseite (kommen nach Treffer wieder), Trefferzähler, unendlich Leben, keine Belohnung, `/tnt stop` beendet
- Mac-Starter (`mac/*.command`), Setup robust gegen Zertifikatsprobleme
- Bot-Test `tnt-solo-test.js`

## ✅ Iteration 25 – Bedwars 2.0
- Modi Solo/Duo/3er/4er, Modus-Menü (`/bw`, Navigator), Testmodus `/bw test`
- Neue Map: große Team-Inseln mit Fels-Unterseite, Diamant-Inseln, Smaragd-Terrassen, drehende Generator-Blöcke + Countdown-Hologramme
- Item-Shop mit 8 Reitern, Stufen-Werkzeuge (Downgrade beim Tod), dauerhafte Rüstung, Tränke, Unsichtbarkeit blendet Rüstung aus
- Extras: Feuerball-Sprung, sofort zündendes TNT, Brücken-Ei, Turm-Kit, Eisenwächter, Silberfisch-Ball, Schutzmilch
- Team-Verbesserungen: Schärfe, Schutz I–IV, Eile I–II, Schmiede I–IV, Heilquelle, Fallen-Warteschlange (4 Fallen)
- Zeitplan (Diamant/Smaragd II+III, Betten weg, Showdown, Spielende), Bedwars-Sidebar, Bossbar
- Kill-Zuordnung (auch Void), Beute an Killer, Kill-/Bett-Coins, Top-Killer, Feuerwerk, Statistik `/bw stats`, `/bw top`
- Bot-Tests `bedwars-shop-test.js` (23), `bedwars-test.js` (16)

## ✅ Iteration 26 – Bedwars-Feinschliff
- Schmiede wird unter Teamkollegen am Generator geteilt, keine Kollision zwischen Spielern
- Teamkiste (gesperrt für Gegner, solange das Team lebt) und eigene Endertruhe pro Runde
- Teamfarben/Präfix im Namen und Tab, Herzen unter dem Namen, Restherzen bei Bogentreffern
- Werkzeuge nicht wegwerfbar, Rüstung fest, ohne Schwert gibt's ein Holzschwert

## ✅ Iteration 27 – 1.8-PvP
- Kein Angriffs-Cooldown (Angriffstempo 1024), kein Schwungangriff, 1.8-Waffenschaden (Schärfe +1,25/Stufe, Krit ×1,5), 1.8-Rückstoß inkl. Sprint-Bonus
- Schwerter blocken per Rechtsklick (50 % weniger Schaden), Äxte brechen kein Blocken
- Welten einstellbar (`pvp.worlds`), außerhalb normales Tempo
- ViaRewind: 1.8.x-Clients können joinen
- Bot-Test `pvp18-test.js` (7)

## ✅ Iteration 28 – Performance, Rejoin, Bestenlisten
- Arenen werden viel schneller gebaut/geleert (Luft wird übersprungen): Bedwars-Arena ~70 ms statt mehrerer Sekunden Lag
- Bedwars-Rejoin: Verbindung verloren -> 3 Minuten Zeit zurückzukommen, solange das Bett steht
- Lobby-Bestenlisten (Bedwars-Siege, Reichste, Parkour), jede Minute aktualisiert
- Bot-Test `bedwars-rejoin-test.js`

## ✅ Iteration 29 – TNT-Wars-Rundenmodus
- Runden ohne Zeitlimit, erstes Team mit 7 Rundensiegen gewinnt, Seitenwechsel nach Runde 6 (Spielstand wandert mit), Entscheidungsrunde bei 6:6
- Jede Runde: frische Arena, 15 s Vorbereitung (kein Wurf-TNT, keine Explosionen)
- Kein Spawn-Trapping: Spawn-Plattform unzerstörbar/unbebaubar, 3 s Spawnschutz nach Respawn
- Bot-Test `tnt-rounds-test.js`

## ✅ Iteration 30 – Gunfight (Taktik-Shooter)
- Eigene Map „Oase“ (Wüstenstadt, 2 Bomben-Plätze, Markt, Teleporter), aus einem Raster gebaut (~250 ms)
- Waffen mit Hitscan, Kopf-/Körper-/Bein-Schaden, Magazin/Nachladen, Streuung (Laufen/Springen/Dauerfeuer), Leuchtspuren
- Kaufphase mit Credits, Schilde, Rauch- und Blendgranaten, Messer (Rückenstich)
- Bombe legen/entschärfen (mit Halb-Checkpoint), Explosion, Bombe fallen lassen/aufheben
- Runden bis 7 Siege, Seitenwechsel, Entscheidungsrunde, Killfeed, MVP, Sidebar, Bossbar
- Testmodus mit Ziel-Puppen; Bot-Tests `gunfight-solo-test.js` (15) und `gunfight-match-test.js` (14)

## ✅ Iteration 31 – Gunfight: Modelle, Sounds, Waffengefühl
- Resourcepack: 3D-Modelle (6 Waffen, Karambit, Bombe) aus Quadern + Material-Atlas, eigene synthetisierte Sounds (Schüsse je Waffe, Nachladen, Leer-Klick, Ziehen, Treffer, Kopfschuss, Kill, Bombe)
- Mit Pack eigene Sounds, ohne Pack Vanilla-Ersatz; Modelle über custom_model_data, ohne Pack Vanilla-Items
- Kamera-Rückstoß mit Erholung, Mündungsfeuer, Ziehzeit, Nachlade-/Zieh-Anzeige am Item, Laufgeschwindigkeit je Waffe, Schadensabfall, Zielen mit Gewehr
- Bombe als 3D-Modell statt TNT-Block

## ✅ Iteration 32 – Flüssiger Rückstoß, Zoom
- Rückstoß über relatives Dreh-Paket (wie /rotate ~ ~) statt Teleport: kein Maus-Ruckeln mehr
- Waffenmodelle zeigen nach vorne; Zoomen mit F (Scharfschützengewehr mit Zielfernrohr-Einblendung)

## ✅ Iteration 33 – Gunfight wie ein Taktik-Shooter
- Namen für Gegner versteckt (Deathmatch: alle), Schritte hörbar (Schleichen lautlos), Schleichen ohne kleinere Hitbox
- Waffen fallen lassen/aufheben (Shift+Q), Wallbang durch Kisten, Kill-Belohnung je Waffe, Assists, Runden-MVP, `/gf stats`
- Spreng- und Brandgranate (Rauch löscht Feuer), Entschärfer-Set, Callouts, Zuschauen beim Teamkollegen
- Deathmatch-Modus `/gf dm`
- Bot-Test `gunfight-cs-test.js` (18)

## ✅ Iteration 34 – Agenten, Maps, Warteraum
- 6 eigene Agenten in 4 Rollen (Smoker, Angreifer, Aufklärer, Wächter) mit kaufbarer, Signatur- und Ultimate-Fähigkeit, Ult-Punkte
- Neue Maps Hafen (Kanal, Container) und Tempel (3 Bomben-Plätze), Map-Abstimmung und Rotation, Callouts je Map
- Warteraum mit Team-, Agenten- (Festlegen, pro Team einzigartig) und Map-Auswahl; Start nur per `/start`; nach dem Match zurück in den Warteraum
- Bot-Test `gunfight-agents-test.js`

## ✅ Iteration 35 – Valorant-Feinschliff
- Rauch als dichte runde Wolke (Billboard-Scheiben + Partikel, 18 s, Auflösen), Nebel 2 Fernnebel + Ziel-Vorschau, Feuerwall blockiert Sicht
- Flash nach Blickwinkel (bis 4 s, weiße Blendung mit Ausblenden per Resourcepack), sichtbare Flugbahnen
- Einschusslöcher, Wallbang gelb markiert + „WALLBANG“ + ⧉ im Killfeed, Wallbang ohne Kopfschuss-Instakill
- Entschärfen/Legen hörbar (eigene Sounds), Fortschritt nur für den Entschärfer (Fake)
- Bot-Test `gunfight-valo-test.js` (10)

## ✅ Iteration 36 – Karambit-Inspect & Skin-Bundles
- Karambit am Ring gehalten, Inspect mit F (hoch, 2 Drehungen um den Ring mit Wusch-Spur, runter; Rotationen per Matrix berechnet)
- Eigene Skin-Bundles Glutkern und Frostbiss (eigene Atlanten mit Adern, leuchtende Teile per light_emission, Zierstreifen), Auswahl gespeichert
- Bot-Tests `gunfight-spin-test.js`, `gunfight-skin-test.js`

## ✅ Iteration 37 – Verwinkelte Maps
- Oase, Hafen und Tempel neu: Knick-Gänge, versetzte Türen, Chokepoints, Säulen (p) und Podeste (h)
- Map-Analyse-Skript: Erreichbarkeit, keine Sicht von Spawns auf Plätze/Mitte, längste Sichtlinie ≤ 16 Zellen; Säulen werden automatisch an den kritischsten Stellen gesetzt

## ⏳ Als Nächstes
- [ ] Bogenschießen-Minigame
- [ ] Java 25 / Minecraft 26.x Update, sobald alle Plugins bereit sind

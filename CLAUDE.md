# BensoXXL – Pommesberg

Ein First-Person-Spiel für Steam (geplanter Preis 3,99 €), gebaut mit **Godot 4.3** (GDScript). Im Restaurant **BensoXXL** ist über Nacht die Fritteuse durchgedreht: Mitten im Gastraum liegt ein Berg aus 1.000.000 Pommes. Der Spieler saugt ihn mit einem Sauger Stück für Stück weg, leert den Tank an der Packstation, die Maschine packt Tüten und verkauft sie. Jeden Abend um 22 Uhr kommt **Redo** und greift an, dagegen gibt es kaufbare Waffen.

Genre: "Chore-/Incremental-Game" (eine riesige Aufgabe, die man mit Upgrades immer schneller abträgt).

## Sprache & Ton
- Alle Texte im Spiel auf **Deutsch**, locker und witzig.
- Mit Ben (Entwickler) auf Deutsch, locker, direkt und praktisch kommunizieren.

## Starten & Bauen
- Godot 4.3 öffnen → `project.godot` importieren → F5.
- Windows-.exe: Projekt → Exportieren → "Windows Desktop" (Export-Vorlagen 4.3 müssen installiert sein), oder per Kommandozeile:
  `godot --headless --path . --export-release "Windows Desktop" build/windows/Pommesberg.exe`
- Screenshots ohne Bildschirm (Entwickler-Werkzeug `scripts/devshot.gd`):
  `godot --path . -- --shot=/tmp/a.png --start --pose=0,0,14,0,0 --frames=40`
  Weitere Schalter: `--suck`, `--night`, `--redo`, `--slot=1`, `--shop`, `--money=300`, `--bots=4`.
- Spielstand: `user://pommesberg_save.json` (Windows: `%APPDATA%\Godot\app_userdata\BensoXXL – Pommesberg\`), Einstellungen in `user://einstellungen.cfg`.

## Aufbau (`scripts/`)
- `config.gd` (`Cfg`): **alle Balancing-Werte**, Upgrade- und Waffenlisten, deutsche Zahlenformatierung.
- `state.gd` (`GameState`): Spielstand, Laden/Speichern, **Migration** über `version`.
- `mountain.gd` (`Mountain`): Höhenfeld 113×113 über 30×30 m (`H`, `height_at`, `dig`, `talus` nur im geänderten Bereich, `ray_hit`). Die Höhen liegen in einer Float-Textur, `shaders/mountain.gdshader` verschiebt die Vertices und malt die Pommes prozedural. Pommes-Anzahl = Volumen × `dens`.
- `world.gd` (`World`): Restaurant aus Grundformen (Boden-/Fenster-Shader, Möbel, Menütafeln mit Label3D, Licht), Packstation, Förderband, Abholregal, Hindernisse `obs` + `push_out`, `apply_night`.
- `main.gd`: Spieler (Ego-Perspektive, WASD, Springen, Gamepad), Sauger, Tank leeren, Packmaschine, Mini-Sauger, Tag/Nacht, Redo, Waffen, Schüsse, HUD-Updates, Speichern.
- `hud.gd` (`Hud`): komplette Oberfläche in Code (Anzeigen, Shop als Tab-Overlay, Start/Ende/Pause/Einstellungen/K.O.).
- `sfx.gd` (`Sfx`): synthetische Sounds, beim Start als WAV vorberechnet. Später gegen echte Sounds tauschen.
- `steam_hook.gd` (`SteamHook`): Achievements über GodotSteam, macht ohne Plugin einfach nichts.
- `legacy/index.html`: die alte Three.js-Version als Referenz.

## Regeln
- **Keine echten Marken**: kein McDonald's (Name, "Mc", goldenes M, Rot-Gelb-Design, Produktnamen wie McFlurry). Das Restaurant heißt BensoXXL, Farben Dunkelgrün `#1d5a4d` + Orange `#ff7a1a`.
- **Redo** ist ein eigener Cartoon-Charakter. Falls er nach einer echten Person benannt ist: vor dem Steam-Release deren Einverständnis holen.
- Comic-Gewalt, kein Blut (Ketchup ist okay).
- Spielstand-Format nur mit Migration ändern (`GameState.from_dict`, `Cfg.SAVE_VERSION` hochzählen).
- Nach jeder größeren Änderung testen: `godot --headless --path . --quit-after 200` ohne Skriptfehler, dann Screenshots mit `devshot` (Saugen, Packen, Kampf).
- Schriften: Lilita One + Inter (beide SIL OFL, Lizenzen in `fonts/`).

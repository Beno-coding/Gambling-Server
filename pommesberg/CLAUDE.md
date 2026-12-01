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
- `sfx.gd` (`Sfx`): Soundeffekte und Musik (Tag/Nacht mit Überblendung, `set_music`). Samples in `sounds/` erzeugt `tools/make_audio.py` (numpy + ffmpeg); Dateien mit gleichem Namen ersetzen = echte Sounds.
- `juice.gd` (`Juice`): Partikel – Konfetti, Münzen, Pommes-Krümel beim Saugen, Ketchup, Rauch.
- Effekte in `main.gd`: `add_trauma` (Screenshake), `hitstop`, `slowmo`, `flicker_lights`, Combo beim Dauersaugen (bis ×2 Saugtempo), Redo-Auftritt und K.O.-Flug. `hud.slam()` für große animierte Texte, `hud.flash()`, `hud.set_bars()` (Letterbox).
- `trailer.gd`: Trailer-Regie, zwei Fassungen: `--trailer` (16:9, 50 s) und `--trailer=tiktok` (9:16, 22 s, Untertitel), 60 fps. Übergänge (`shaders/transition.gdshader`: Whip, Zoom-Punch, Streifen, Glitch, Kreis) und Beat-Pulse (`shaders/post.gdshader`). Sprecher aus `sounds/vo/` + `cues.json` (erzeugt von `tools/make_voice.py`, Text in `docs/SPRECHERTEXT.md`), Musik duckt automatisch. Rendern: `tools/render_trailer.bat` (Windows, Doppelklick) bzw. `tools/render_trailer.sh`.
- `steam_hook.gd` (`SteamHook`): Achievements über GodotSteam, macht ohne Plugin einfach nichts.
- `legacy/index.html`: die alte Three.js-Version als Referenz.

## Regeln
- **Keine echten Marken**: kein McDonald's (Name, "Mc", goldenes M, Rot-Gelb-Design, Produktnamen wie McFlurry). Das Restaurant heißt BensoXXL, Farben Dunkelgrün `#1d5a4d` + Orange `#ff7a1a`.
- **Redo** ist ein eigener Cartoon-Charakter. Falls er nach einer echten Person benannt ist: vor dem Steam-Release deren Einverständnis holen.
- Comic-Gewalt, kein Blut (Ketchup ist okay).
- Spielstand-Format nur mit Migration ändern (`GameState.from_dict`, `Cfg.SAVE_VERSION` hochzählen).
- Trailer und `devshot` speichern nie (`main.no_save`).
- Nach jeder größeren Änderung testen: `godot --headless --path . --quit-after 200` ohne Skriptfehler, dann Screenshots mit `devshot` (Saugen, Packen, Kampf).
- Schriften: Lilita One + Inter (beide SIL OFL, Lizenzen in `fonts/`).

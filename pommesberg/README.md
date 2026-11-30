# BensoXXL – Pommesberg

Im BensoXXL ist über Nacht die Fritteuse durchgedreht. Jetzt liegt ein Berg aus **1.000.000 Pommes** mitten im Gastraum. Saug ihn weg, pack die Pommes in Tüten, verkauf sie und überleb Redo, der jeden Abend um 22 Uhr vorbeikommt.

Godot 4.3 · GDScript · Windows/Linux · geplant für Steam

## Spielen
- **Windows:** `Pommesberg.exe` starten (aus `build/windows/` oder dem Release-ZIP).
- **Aus dem Quellcode:** [Godot 4.3](https://godotengine.org/download/archive/4.3-stable/) öffnen → Projekt importieren → F5.

| Taste | Aktion |
|---|---|
| Maus / WASD / Leertaste | umsehen / laufen / springen |
| Linke Maustaste (oder E) | saugen bzw. angreifen |
| 1–4, Mausrad, Q | Waffe wählen |
| H | Energydrink |
| Tab | Shop |
| Esc | Pause & Einstellungen |
| F11 / M | Vollbild / Ton |

Gamepad: linker Stick laufen, rechter Stick umsehen, rechter Trigger saugen.

## Bauen
```bash
godot --headless --path . --export-release "Windows Desktop" build/windows/Pommesberg.exe
```
Voraussetzung: Export-Vorlagen für Godot 4.3 (Editor → Exportvorlagen verwalten).

## Testen
```bash
godot --headless --path . --script res://tools/selftest.gd
```

Mehr: [CLAUDE.md](CLAUDE.md) (Aufbau), [ROADMAP.md](ROADMAP.md), [docs/STEAM.md](docs/STEAM.md).

Schriften: Lilita One (Juan Montoreano) und Inter (Rasmus Andersson), beide SIL Open Font License.

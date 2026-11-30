# Weg nach Steam

## 1. Steamworks-Konto (einmalig)
1. Auf <https://partner.steamgames.com> registrieren (Steuer- und Bankdaten, Identitätsprüfung).
2. **Steam Direct Fee**: 100 USD pro Spiel. Kommt zurück, sobald das Spiel 1.000 USD Umsatz gemacht hat.
3. Nach der Zahlung bekommst du eine **App-ID**. Die trägst du in `scripts/steam_hook.gd` bei `APP_ID` ein.

## 2. GodotSteam einbauen
1. In Godot: AssetLib → "GodotSteam GDExtension" (Version für Godot 4.3) → Installieren. Es landet in `addons/godotsteam/`.
2. Fertig: `SteamHook` erkennt das Plugin automatisch.
3. Testen ohne eigene App-ID: `APP_ID = 480` (Valves Testspiel), Steam-Client muss laufen.

## 3. Achievements anlegen
In Steamworks unter *Stats & Achievements* genau diese API-Namen anlegen:

| API-Name | Anzeigename (Vorschlag) | Wann |
|---|---|---|
| `ACH_FIRST_BAG` | Erste Tüte! | erste Tüte verkauft |
| `ACH_PCT_25` | Ein Viertel weg | 25 % des Bergs |
| `ACH_PCT_50` | Halbzeit | 50 % |
| `ACH_PCT_75` | Fast da | 75 % |
| `ACH_BERG_DONE` | Bergbezwinger | ersten Berg geschafft |
| `ACH_BERG_3` | Pommes-Prestige | dritten Berg geschafft |
| `ACH_REDO_KO` | Redo? Erledigt. | Redo zum ersten Mal K.O. |
| `ACH_REDO_5` | Stammkunde Redo | Redo 5× K.O. |
| `ACH_ALL_BOTS` | Roboter-Armee | 8 Mini-Sauger |
| `ACH_MILLIONAIRE` | Pommes-Millionär | 1.000.000 € Umsatz |

## 4. Build hochladen
1. In Godot exportieren: `build/windows/Pommesberg.exe` (eine Datei, das PCK steckt drin).
2. Steamworks SDK laden, `tools/ContentBuilder` benutzen: Depot für Windows anlegen, Ordner `build/windows/` als Inhalt.
3. `steamcmd +login <name> +run_app_build app_build_<appid>.vdf +quit`
4. In Steamworks den Build auf den Branch `default` setzen.

## 5. Shop-Seite (früh machen, Wishlists sammeln!)
- Capsule-Bilder: 460×215 (Header), 231×87, 616×353, 374×448 (Library), 3840×1240 (Library Hero).
- Mindestens 5 Screenshots (1920×1080), Trailer 30–60 s.
- Kurzbeschreibung, Tags: *Simulation, Casual, Incremental, First-Person, Funny, Singleplayer*.
- Seite muss **mindestens 2 Wochen** als "Coming Soon" sichtbar sein, bevor du veröffentlichen kannst.
- Steam prüft Build und Seite vor dem Release (meist 2–5 Werktage).

## 6. Vor dem Release prüfen
- [ ] Redo: Einverständnis der echten Person (falls es eine gibt)
- [ ] Keine echten Marken im Spiel
- [ ] Eigene App-ID eingetragen, Achievements testen
- [ ] .exe-Symbol gesetzt (Godot-Export, Option "Modify Resources", braucht rcedit unter Windows)
- [ ] Spielstand überlebt Update (Migration testen)
- [ ] Steam Deck: Steuerung mit Gamepad durchspielen

# Hosting – wo läuft der Server?

## Warum nicht in der Claude-Cloud?

Die Cloud-Umgebung, in der Claude arbeitet, ist ein **kurzlebiger Container ohne eingehende Verbindungen**:
deine Freunde könnten sich nicht verbinden, und der Container wird nach Inaktivität gelöscht. Dort wird der
Server nur **gebaut und automatisch getestet**. Spielen müsst ihr auf deinem PC oder einem V-Server.

## Phase 1: Auf deinem PC

**Hardware für 6 Spieler:** 4 GB RAM für den Server (in `scripts/start.bat` → `MEMORY=4G`), ein halbwegs
aktueller Prozessor. Der PC muss laufen, solange gespielt wird.

### Variante A: playit.gg (empfohlen, keine Router-Einstellungen)
1. https://playit.gg → Programm für Windows herunterladen und starten.
2. Im Browser anmelden, einen **Minecraft Java** Tunnel anlegen, lokaler Port `25565`.
3. Du bekommst eine Adresse wie `irgendwas.joinmc.link` – die geben deine Freunde in Minecraft ein.

### Variante B: Port-Freigabe am Router
1. Im Router (z. B. FritzBox: *Internet → Freigaben*) TCP-Port **25565** auf deinen PC freigeben.
2. Windows-Firewall: Java erlauben, wenn gefragt.
3. Freunde verbinden sich mit deiner öffentlichen IP (z. B. über https://wieistmeineip.de).
   Achtung: Viele Anschlüsse (DS-Lite) haben keine echte IPv4 – dann Variante A nehmen.

## Resourcepack (echte Karten, Chips, Roulette-Rad)

Der Server verschickt beim Joinen automatisch ein Resourcepack. Dafür läuft im Plugin ein kleiner
Webserver auf **Port 8124**. Spieler müssen diesen Port ebenfalls erreichen können:

- **Du selbst am Server-PC** (`localhost`): funktioniert sofort.
- **Port-Freigabe**: zusätzlich TCP **8124** freigeben – fertig, die Adresse wird automatisch erkannt.
- **playit.gg**: einen zweiten Tunnel anlegen (Typ *TCP*, lokaler Port `8124`). playit zeigt dir eine Adresse
  wie `abc.ply.gg:12345`. Trage sie in `run/plugins/GamblingCore/config.yml` ein:
  ```yaml
  resource-pack:
    public-url: "http://abc.ply.gg:12345"
  ```
  und starte den Server neu.

Wer das Pack ablehnt, kann trotzdem spielen – Karten erscheinen dann als Papier.
Falls jemand versehentlich abgelehnt hat: *Mehrspieler → Server auswählen → Bearbeiten → Server-Ressourcenpakete: Aktiviert*.

## Voice-Chat (Simple Voice Chat)

Auf dem Server läuft das Plugin **Simple Voice Chat** – man hört Mitspieler in der Nähe (Proximity) und kann
Gruppen bilden (Taste **G**). Jeder, der sprechen will, braucht die **Client-Mod** (Fabric/Forge/NeoForge/Quilt):
https://modrinth.com/plugin/simple-voice-chat – ohne Mod kann man ganz normal spielen, hört aber nichts.

Der Voice-Chat nutzt **UDP-Port 24454**:
- **Port-Freigabe**: zusätzlich **UDP 24454** freigeben.
- **playit.gg**: einen dritten Tunnel anlegen (Typ *UDP*, lokaler Port `24454`). Dann in
  `run/plugins/voicechat/voicechat-server.properties` die playit-Adresse eintragen:
  ```
  voice_host=abc.ply.gg:12345
  ```
- **V-Server**: `install-vps.sh` öffnet den Port automatisch.

## Phase 2: V-Server

Ports **25565** (Minecraft), **8124** (Resourcepack) und **24454/UDP** (Voice-Chat) freigeben. Für 6 Spieler reicht ein V-Server mit **4 vCPU / 8 GB RAM** (z. B. Netcup, Hetzner, Contabo).

### Einrichtung (Ubuntu/Debian, ein Befehl)

```bash
git clone -b claude/sharp-gauss-hf07ek https://github.com/Beno-coding/Gambling-Server.git && cd Gambling-Server
```
```bash
MEMORY=6G ./scripts/install-vps.sh
```

Das Skript installiert Java 21, lädt Paper + Plugins, richtet einen **systemd-Dienst** ein (startet automatisch beim
Booten und nach Abstürzen), legt ein **tägliches Backup um 4:30** an (die letzten 14 bleiben) und öffnet die Ports.

| Was | Befehl |
|---|---|
| Status | `sudo systemctl status gambling-server` |
| Konsole (whitelist, op …) | `tmux attach -t gambling` – verlassen mit Strg+B, dann D |
| Neustart | `sudo systemctl restart gambling-server` |
| Backup jetzt | `./scripts/backup.sh` |
| Update | `git pull && ./scripts/setup.sh && sudo systemctl restart gambling-server` |

### Umzug vom PC
1. Server am PC stoppen (`stop`).
2. Den Ordner `run/` vom PC in den `Gambling-Server`-Ordner auf dem V-Server kopieren (z. B. mit WinSCP) –
   enthält Welten, Konten, Inventare, Grundstücke.
3. `sudo systemctl restart gambling-server`.

## Backups

- **V-Server:** automatisch täglich (siehe oben), manuell `./scripts/backup.sh`.
- **Windows-PC:** Server stoppen, dann `scripts\backup.bat` – legt eine ZIP in `backups\` an.

Wiederherstellen: Server stoppen, Archiv in `run/` entpacken (überschreibt die Welten), Server starten.

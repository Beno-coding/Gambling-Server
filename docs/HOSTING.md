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

## Phase 2: V-Server

Ports **25565** (Minecraft) und **8124** (Resourcepack) freigeben. Für 6 Spieler reicht ein V-Server mit **4 vCPU / 8 GB RAM** (z. B. Netcup, Hetzner, Contabo).

Umzug:
1. Server am PC stoppen (`stop`).
2. Den kompletten Ordner `run/` auf den V-Server kopieren (enthält Welten, Konten, Inventare).
3. Auf dem V-Server: Repo klonen, `run/` hineinlegen, `./scripts/setup.sh` (aktualisiert nur Jars), `./scripts/start.sh`.
4. Dauerhaft laufen lassen, z. B. in `tmux` oder als systemd-Dienst (kommt in einer späteren Iteration).

## Backups

Wichtig ist der Ordner `run/` – vor allem `attack*`, `lobby`, `casino` und `plugins/GamblingCore/`.
Einfach regelmäßig kopieren (Server vorher stoppen oder `save-all` ausführen).

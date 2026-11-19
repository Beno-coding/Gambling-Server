#!/usr/bin/env bash
# Einmalige Einrichtung auf einem Ubuntu/Debian-V-Server (als normaler Benutzer mit sudo ausführen).
#  - installiert Java 21, tmux, python3, curl
#  - lädt Paper + Plugins (setup.sh)
#  - richtet den systemd-Dienst ein (Autostart, Neustart bei Absturz)
#  - tägliches Backup um 4:30 per cron
#  - öffnet die Ports in ufw (falls aktiv)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MEMORY="${MEMORY:-6G}"

sudo apt-get update
sudo apt-get install -y openjdk-21-jre-headless tmux python3 curl
"$ROOT/scripts/setup.sh"

sed -e "s#__USER__#$USER#g" -e "s#__ROOT__#$ROOT#g" -e "s#__MEMORY__#$MEMORY#g" \
  "$ROOT/scripts/gambling-server.service" | sudo tee /etc/systemd/system/gambling-server.service >/dev/null
sudo systemctl daemon-reload
sudo systemctl enable --now gambling-server

( crontab -l 2>/dev/null | grep -v gambling-backup; echo "30 4 * * * $ROOT/scripts/backup.sh >> $ROOT/backups/backup.log 2>&1 # gambling-backup" ) | crontab -
mkdir -p "$ROOT/backups"

if command -v ufw >/dev/null 2>&1 && sudo ufw status | grep -q active; then
  sudo ufw allow 25565/tcp
  sudo ufw allow 8124/tcp
  sudo ufw allow 24454/udp
fi
echo
echo "Fertig! Status: sudo systemctl status gambling-server"
echo "Konsole:       tmux attach -t gambling   (raus: Strg+B, dann D)"
echo "Backups:       $ROOT/backups (täglich 4:30, die letzten 14)"

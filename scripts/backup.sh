#!/usr/bin/env bash
# Sichert Welten + Plugin-Daten nach backups/ (behält die letzten KEEP Sicherungen, Standard 14).
# Läuft auch bei laufendem Server: speichert vorher per tmux-Konsole ("save-all"), falls vorhanden.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN="${RUN_DIR:-$ROOT/run}"
DEST="${BACKUP_DIR:-$ROOT/backups}"
KEEP="${KEEP:-14}"
mkdir -p "$DEST"
if command -v tmux >/dev/null 2>&1 && tmux has-session -t gambling 2>/dev/null; then
  tmux send-keys -t gambling "save-off" Enter "save-all flush" Enter
  sleep 10
fi
STAMP=$(date +%Y-%m-%d_%H-%M)
cd "$RUN"
PARTS=()
for p in attack attack_nether attack_the_end lobby casino plugins/GamblingCore plugins/LuckPerms server.properties whitelist.json ops.json; do
  [ -e "$p" ] && PARTS+=("$p")
done
tar --exclude='*.lock' -czf "$DEST/backup_$STAMP.tar.gz" "${PARTS[@]}"
if command -v tmux >/dev/null 2>&1 && tmux has-session -t gambling 2>/dev/null; then
  tmux send-keys -t gambling "save-on" Enter
fi
ls -1t "$DEST"/backup_*.tar.gz | tail -n +$((KEEP + 1)) | while read -r old; do rm -- "$old"; done
echo "Backup: $DEST/backup_$STAMP.tar.gz ($(du -h "$DEST/backup_$STAMP.tar.gz" | cut -f1))"

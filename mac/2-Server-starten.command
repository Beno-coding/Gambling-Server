#!/bin/bash
# Doppelklick: startet den Server. RAM: unten MEMORY anpassen (z.B. 6G).
source "$(dirname "$0")/_common.sh"
need_java
[ -f run/paper.jar ] || { echo "!! Erst '1-Einrichten.command' ausführen."; pause; exit 1; }
# Mac nicht einschlafen lassen, solange der Server läuft
MEMORY="${MEMORY:-4G}" caffeinate -i ./scripts/start.sh
pause

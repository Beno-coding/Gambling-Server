#!/bin/bash
# Doppelklick: lädt Paper + Plugins nach run/ (einmalig bzw. für Updates)
source "$(dirname "$0")/_common.sh"
need_java; need_python
BUILD_PLUGIN=no ./scripts/setup.sh || { echo "!! Einrichten fehlgeschlagen (Internet?)"; pause; exit 1; }
echo; echo "Fertig! Jetzt '2-Server-starten.command' doppelklicken."
pause

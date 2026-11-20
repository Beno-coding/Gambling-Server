#!/bin/bash
# Doppelklick: sichert Welten + Daten nach backups/
source "$(dirname "$0")/_common.sh"
./scripts/backup.sh
pause

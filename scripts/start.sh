#!/usr/bin/env bash
# Startet den Server mit optimierten JVM-Flags (Aikar). RAM über MEMORY anpassbar, z.B. MEMORY=6G
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "${RUN_DIR:-$ROOT/run}"
MEM="${MEMORY:-4G}"
while true; do
  java -Xms$MEM -Xmx$MEM -XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 \
    -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch \
    -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M -XX:G1ReservePercent=20 \
    -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 -XX:InitiatingHeapOccupancyPercent=15 \
    -XX:G1MixedGCLiveThresholdPercent=90 -XX:G1RSetUpdatingPauseIntervalMillis=100 -XX:SurvivorRatio=32 \
    -XX:+PerfDisableSharedMem -XX:MaxTenuringThreshold=1 \
    -jar paper.jar --nogui
  [ "${AUTO_RESTART:-1}" = "1" ] || break
  echo "Server gestoppt. Neustart in 5 Sekunden (Strg+C zum Beenden)..."
  sleep 5
done

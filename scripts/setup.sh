#!/usr/bin/env bash
# Richtet den Server im Ordner run/ ein (Linux/macOS/VPS).
# Lädt Paper + Plugins herunter und kopiert GamblingCore. Mehrfach ausführbar (Update).
set -euo pipefail

MC_VERSION="${MC_VERSION:-1.21.11}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
RUN="${RUN_DIR:-$ROOT/run}"
UA="gambling-server-setup/1.0"

mkdir -p "$RUN/plugins"
cd "$RUN"

echo "==> Paper $MC_VERSION"
PAPER_URL=$(curl -fsSL -A "$UA" "https://fill.papermc.io/v3/projects/paper/versions/$MC_VERSION/builds/latest" \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["downloads"]["server:default"]["url"])')
curl -fsSL -A "$UA" -o paper.jar "$PAPER_URL"

echo "==> Plugins (Modrinth)"
grep -v '^[[:space:]]*#' "$ROOT/server/plugins.txt" | sed 's/#.*//' | awk 'NF{print $1}' | while read -r entry; do
  slug=${entry%@*}; want=""; [ "$entry" != "$slug" ] && want=${entry#*@}
  info=$(curl -fsSL -A "$UA" "https://api.modrinth.com/v2/project/$slug/version?loaders=%5B%22paper%22,%22bukkit%22,%22spigot%22%5D&game_versions=%5B%22$MC_VERSION%22%5D" \
    | WANT="$want" python3 -c 'import json,os,sys
d=json.load(sys.stdin)
w=os.environ.get("WANT")
if w: d=[v for v in d if v["version_number"]==w]
if not d: sys.exit(1)
f=next((f for f in d[0]["files"] if f["primary"]), d[0]["files"][0])
print(f["url"]+" "+f["filename"])') || { echo "   !! $slug: keine Version für $MC_VERSION gefunden"; continue; }
  url=${info% *}; file=${info#* }
  # alte Versionen desselben Plugins entfernen
  find plugins -maxdepth 1 -iname "*${slug%%-*}*" ! -name "$file" -delete 2>/dev/null || true
  if [ ! -f "plugins/$file" ]; then curl -fsSL -A "$UA" -o "plugins/$file" "$url"; fi
  echo "   $slug -> $file"
done

echo "==> GamblingCore"
if [ "${BUILD_PLUGIN:-auto}" != "no" ] && command -v javac >/dev/null 2>&1; then
  (cd "$ROOT" && ./gradlew -q :plugin:build) && cp "$ROOT/plugin/build/libs/GamblingCore.jar" plugins/GamblingCore.jar
else
  cp "$ROOT/dist/GamblingCore.jar" plugins/GamblingCore.jar
fi

echo "==> Konfiguration"
[ -f server.properties ] || cp "$ROOT/server/config/server.properties" server.properties
[ -f eula.txt ] || cp "$ROOT/server/config/eula.txt" eula.txt

echo
echo "Fertig! Starten mit: scripts/start.sh"
echo "Hinweis: Mit dem Start akzeptierst du die Minecraft-EULA (https://aka.ms/MinecraftEULA)."

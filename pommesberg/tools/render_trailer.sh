#!/usr/bin/env bash
# Rendert den Trailer als MP4 (1080p, 30 fps) mit Godots Movie Maker.
#
#   tools/render_trailer.sh [godot-binary] [breite] [höhe]
#
# Läuft auch ohne Bildschirm (dann mit xvfb-run). Auf einem PC mit
# Grafikkarte einfach weglassen und Forward+ nutzen: schöner und schneller.
set -euo pipefail
cd "$(dirname "$0")/.."
GODOT="${1:-godot}"
W="${2:-1920}"
H="${3:-1080}"
mkdir -p build
RENDER=()
if [ -z "${DISPLAY:-}" ]; then
	RENDER=(xvfb-run -a -s "-screen 0 ${W}x${H}x24")
	EXTRA=(--rendering-method gl_compatibility --rendering-driver opengl3)
else
	EXTRA=()
fi
"${RENDER[@]}" "$GODOT" --path . "${EXTRA[@]}" --resolution "${W}x${H}" \
	--write-movie build/trailer.avi --fixed-fps 30 -- --trailer
ffmpeg -y -loglevel error -i build/trailer.avi \
	-vf "scale=1920:1080:flags=lanczos" -c:v libx264 -preset slow -crf 17 -pix_fmt yuv420p \
	-c:a aac -b:a 192k -movflags +faststart build/Pommesberg-Trailer.mp4
echo "Fertig: build/Pommesberg-Trailer.mp4"

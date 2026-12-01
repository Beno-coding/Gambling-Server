#!/usr/bin/env bash
# Rendert die Trailer als MP4 mit Godots Movie Maker (60 fps).
#
#   tools/render_trailer.sh [godot-binary] [trailer|tiktok|beide]
#
# Ohne Bildschirm läuft es über xvfb-run (Software-Grafik). Auf einem PC mit
# Grafikkarte direkt starten: schöner und schneller.
set -euo pipefail
cd "$(dirname "$0")/.."
GODOT="${1:-godot}"
WHICH="${2:-beide}"
FPS=60
mkdir -p build
"$GODOT" --headless --path . --import >/dev/null 2>&1 || true

render() {
	local name="$1" arg="$2" w="$3" h="$4" scale="$5"
	local RUN=() EXTRA=()
	if [ -z "${DISPLAY:-}" ]; then
		RUN=(xvfb-run -a -s "-screen 0 ${w}x${h}x24")
		EXTRA=(--rendering-method gl_compatibility --rendering-driver opengl3)
	fi
	"${RUN[@]}" "$GODOT" --path . "${EXTRA[@]}" --resolution "${w}x${h}" \
		--write-movie "build/$name.avi" --fixed-fps $FPS -- "$arg" --fps=$FPS
	ffmpeg -y -loglevel error -i "build/$name.avi" \
		-vf "scale=$scale:force_original_aspect_ratio=decrease:flags=lanczos,pad=$scale:(ow-iw)/2:(oh-ih)/2" \
		-c:v libx264 -preset slow -crf 18 -pix_fmt yuv420p -r $FPS \
		-c:a aac -b:a 192k -movflags +faststart "build/$name.mp4"
	rm -f "build/$name.avi"
	echo "Fertig: build/$name.mp4"
}

if [ "$WHICH" != "tiktok" ]; then render Pommesberg-Trailer --trailer 1920 1080 1920:1080; fi
if [ "$WHICH" != "trailer" ]; then render Pommesberg-TikTok --trailer=tiktok 1080 1920 1080:1920; fi

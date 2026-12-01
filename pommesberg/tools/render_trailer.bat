@echo off
rem Rendert beide Trailer als MP4 (Windows, 60 fps). Doppelklick genuegt.
rem Pfad zu Godot unten anpassen, falls noetig.
rem Voraussetzung: Godot 4.3, ffmpeg (winget install ffmpeg), Projekt einmal im Editor geoeffnet.

set GODOT=G:\Godot_v4.3-stable_win64.exe\Godot_v4.3-stable_win64_console.exe

cd /d "%~dp0.."
if not exist build mkdir build
rem Godot braucht einen Pfad mit / statt \
set OUT=%CD:\=/%/build
echo Ausgabe nach: %OUT%

echo [0/2] Importiere neue Dateien (Sounds, Shader) ...
"%GODOT%" --headless --path . --import

echo [1/2] Trailer 16:9 ... (Fenster nicht anklicken, schliesst sich selbst)
"%GODOT%" --path . --resolution 1920x1080 --write-movie "%OUT%/trailer.avi" --fixed-fps 60 -- --trailer --fps=60
if errorlevel 1 goto godotfehler
if not exist build\trailer.avi goto keinvideo
ffmpeg -y -loglevel error -i build\trailer.avi -c:v libx264 -preset slow -crf 18 -pix_fmt yuv420p -c:a aac -b:a 192k -movflags +faststart build\Pommesberg-Trailer.mp4
if errorlevel 1 goto ffmpegfehler
del build\trailer.avi

echo [2/2] TikTok 9:16 ...
"%GODOT%" --path . --resolution 1080x1920 --write-movie "%OUT%/tiktok.avi" --fixed-fps 60 -- --trailer=tiktok --fps=60
if errorlevel 1 goto godotfehler
if not exist build\tiktok.avi goto keinvideo
ffmpeg -y -loglevel error -i build\tiktok.avi -vf "scale=1080:1920:force_original_aspect_ratio=decrease:flags=lanczos,pad=1080:1920:(ow-iw)/2:(oh-ih)/2" -c:v libx264 -preset slow -crf 18 -pix_fmt yuv420p -c:a aac -b:a 192k -movflags +faststart build\Pommesberg-TikTok.mp4
if errorlevel 1 goto ffmpegfehler
del build\tiktok.avi

echo Fertig: build\Pommesberg-Trailer.mp4 und build\Pommesberg-TikTok.mp4
start "" build
pause
exit /b 0

:godotfehler
echo Godot ist mit einem Fehler beendet worden. Stimmt der Pfad in GODOT oben?
pause
exit /b 1

:keinvideo
echo Godot hat kein Video geschrieben. Bitte die Fehlermeldungen oben an Claude schicken.
pause
exit /b 1

:ffmpegfehler
echo ffmpeg nicht gefunden oder Fehler. Installieren mit: winget install ffmpeg (danach neu starten)
pause
exit /b 1

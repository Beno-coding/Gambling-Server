@echo off
rem Rendert den Pommesberg-Trailer als MP4 (Windows).
rem Doppelklick genuegt. Pfad zu Godot unten anpassen, falls noetig.
rem Voraussetzung: Godot 4.3, ffmpeg (winget install ffmpeg), Projekt einmal im Editor geoeffnet.

set GODOT=G:\Godot_v4.3-stable_win64.exe\Godot_v4.3-stable_win64_console.exe

cd /d "%~dp0.."
if not exist build mkdir build

echo Rendere Trailer ... (Fenster nicht anklicken, schliesst sich nach dem Video selbst)
"%GODOT%" --path . --resolution 1920x1080 --write-movie build\trailer.avi --fixed-fps 30 -- --trailer
if errorlevel 1 (
	echo Godot ist mit einem Fehler beendet worden. Stimmt der Pfad in GODOT oben?
	pause
	exit /b 1
)

echo Wandle in MP4 um ...
ffmpeg -y -loglevel error -i build\trailer.avi -c:v libx264 -preset slow -crf 17 -pix_fmt yuv420p -c:a aac -b:a 192k -movflags +faststart build\Pommesberg-Trailer.mp4
if errorlevel 1 (
	echo ffmpeg nicht gefunden oder Fehler. Installieren mit: winget install ffmpeg
	pause
	exit /b 1
)

del build\trailer.avi
echo Fertig: build\Pommesberg-Trailer.mp4
start "" build
pause

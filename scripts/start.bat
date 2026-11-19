@echo off
REM Startet den Server. RAM hier anpassen (z.B. 6G), wenn dein PC genug hat.
set MEMORY=4G
cd /d "%~dp0..\run"
where java >nul 2>nul || (echo Java nicht gefunden! Bitte Java 21 installieren: https://adoptium.net/temurin/releases/?version=21 & pause & exit /b 1)
echo Verwendete Java-Version:
java -version
if not exist paper.jar (echo paper.jar fehlt - bitte zuerst scripts\setup.bat ausfuehren & pause & exit /b 1)
:start
java -Xms%MEMORY% -Xmx%MEMORY% -XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M -XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 -XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem -XX:MaxTenuringThreshold=1 -jar paper.jar --nogui
echo Server gestoppt. Neustart in 5 Sekunden (Fenster schliessen zum Beenden)...
timeout /t 5
goto start

@echo off
REM Sichert Welten und Plugin-Daten nach backups\ (Server vorher stoppen oder "save-all" eingeben).
cd /d "%~dp0.."
if not exist backups mkdir backups
for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyy-MM-dd_HH-mm"') do set STAMP=%%i
powershell -NoProfile -Command "Compress-Archive -Force -Path run\attack,run\attack_nether,run\attack_the_end,run\lobby,run\casino,run\plugins\GamblingCore -DestinationPath backups\backup_%STAMP%.zip"
echo Backup erstellt: backups\backup_%STAMP%.zip
pause

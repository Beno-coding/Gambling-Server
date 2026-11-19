# Smoke-Test mit Bot

Testet einen laufenden **lokalen Test-Server** (nicht den echten!) mit einem Bot-Spieler.

Voraussetzungen in `run/server.properties` (nur zum Testen):
```
online-mode=false
white-list=false
enable-rcon=true
rcon.password=testpw
```

```bash
cd tests/bot && npm install && node smoke-test.js TestBot && node table-test.js && node casino2-test.js && node poker-test.js && node crash-test.js && node attack-test.js && node jobs-test.js && node team-test.js && node quest-test.js && node parkour-test.js && node market-test.js
```
Ausgabe: `PASS`/`FAIL` pro Prüfung.

Alle Tests auf einmal (mit Zusammenfassung):
```bash
cd tests/bot && npm install && ./run-all.sh
```

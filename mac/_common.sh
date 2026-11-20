# Gemeinsame Prüfungen für die Mac-Starter (wird von den .command-Dateien eingebunden)
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
pause() { echo; read -r -p "Enter drücken zum Schließen ..." _; }
need_java() {
  if ! /usr/libexec/java_home -v 21+ >/dev/null 2>&1 && ! command -v java >/dev/null 2>&1; then
    echo "!! Java 21 fehlt."
    echo "   Bitte installieren: https://adoptium.net/temurin/releases/?version=21&os=mac"
    echo "   (Apple-Chip M1/M2/M3/M4 = aarch64, Intel-Mac = x64, Datei .pkg)"
    open "https://adoptium.net/temurin/releases/?version=21&os=mac" 2>/dev/null || true
    pause; exit 1
  fi
  JH=$(/usr/libexec/java_home -v 21+ 2>/dev/null || true)
  [ -n "$JH" ] && export JAVA_HOME="$JH" && export PATH="$JH/bin:$PATH"
}
need_python() {
  if ! python3 -c 'import json' >/dev/null 2>&1; then
    echo "!! python3 fehlt. macOS fragt gleich, ob die 'Befehlszeilentools' installiert werden sollen -> Installieren."
    echo "   Danach diese Datei nochmal doppelklicken."
    xcode-select --install 2>/dev/null || true
    pause; exit 1
  fi
}

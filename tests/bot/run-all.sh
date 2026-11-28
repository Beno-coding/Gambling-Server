#!/usr/bin/env bash
# Führt alle Bot-Tests nacheinander gegen den laufenden Test-Server aus und fasst zusammen.
cd "$(dirname "$0")"
pass=0; fail=0
for t in smoke-test table-test casino2-test poker-test crash-test attack-test jobs-test team-test quest-test parkour-test market-test race-test lotto-test spleef-test bj-multi-test privacy-test tnt-test tnt2-test tnt-rounds-test tnt-solo-test pvp18-test gunfight-solo-test gunfight-match-test gunfight-cs-test gunfight-agents-test gunfight-valo-test gunfight-spin-test gunfight-skin-test bedwars-test bedwars-rejoin-test bedwars-shop-test bedwars-duo-test; do
  out=$(timeout 200 node "$t.js" "${t^}Bot" 2>&1)
  p=$(grep -c '^PASS' <<<"$out"); f=$(grep -cE '^FAIL|^EXC' <<<"$out")
  pass=$((pass + p)); fail=$((fail + f))
  echo "== $t: $p PASS, $f FAIL"
  grep -E '^FAIL|^EXC' <<<"$out" | sed 's/^/   /'
done
echo "GESAMT: $pass PASS, $fail FAIL"

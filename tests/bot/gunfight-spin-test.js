// Karambit-Spin: F mit dem Messer in der Hand spielt die Drehstufen ab und setzt danach das normale Modell zurück.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
(async () => {
  const a = await new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: 'Spinner', version: '1.21.11' }); b.once('spawn', () => res(b)); });
  await sleep(1500); a.chat('/gf test Oase'); await sleep(2500);
  a.setQuickBarSlot(2); await sleep(500);
  const seen = new Set();
  a._client.write('block_dig', { status: 6, location: { x: 0, y: 0, z: 0 }, face: 0, sequence: 0 });
  for (let i = 0; i < 18; i++) { await sleep(90); const m = rcon('data get entity Spinner Inventory[{Slot:2b}].components."minecraft:custom_model_data".strings[0]').match(/"(gc_gun_[^"]+)"/); if (m) seen.add(m[1]); }
  await sleep(1200);
  const end = rcon('data get entity Spinner Inventory[{Slot:2b}].components."minecraft:custom_model_data".strings[0]').match(/"(gc_gun_[^"]+)"/)?.[1];
  console.log((seen.size >= 10 ? 'PASS' : 'FAIL') + ' Spin-Stufen gesehen: ' + seen.size + ' ' + [...seen].slice(0, 5).join(','));
  console.log((end === 'gc_gun_karambit' ? 'PASS' : 'FAIL') + ' Danach wieder normales Modell: ' + end);
  a.chat('/gf stop'); await sleep(1500); a.quit(); process.exit(0);
})();

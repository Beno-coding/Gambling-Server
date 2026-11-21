// 1.8-PvP: Angriffsgeschwindigkeit, 1.8-Schaden, kein Sweep, Schwert-Blocken, 1.8.9-Client kann joinen.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const mk = (name, version = '1.21.11') => new Promise((res, rej) => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); b.once('kicked', r => rej(new Error('kicked ' + r))); b.once('error', rej); });
const hp = n => Number(rcon(`data get entity ${n} Health`).split(':').pop().replace('f', ''));
(async () => {
  try {
    const a = await mk('Haudrauf'), b = await mk('Prellbock');
    await sleep(2000);
    a.chat('/bw solo'); b.chat('/bw solo'); await sleep(500);
    rcon('op Haudrauf'); a.chat('/bw start'); rcon('deop Haudrauf');
    for (let i = 0; i < 15 && !a.chatLog.some(m => m.includes('beginnt')); i++) await sleep(500);
    await sleep(2500);
    ok(/1024/.test(rcon('attribute Haudrauf minecraft:attack_speed base get')), 'Kein Angriffs-Cooldown (Angriffstempo 1024)');
    ok(/blocks_attacks/.test(rcon('data get entity Haudrauf Inventory[{id:"minecraft:wooden_sword"}].components')), 'Holzschwert kann blocken (Rechtsklick)');
    // Gegenüberstellen und schlagen
    rcon('execute in minecraft:bedwars run tp Haudrauf 0.5 67 2.5 180 0'); rcon('execute in minecraft:bedwars run tp Prellbock 0.5 67 0.5 0 0'); await sleep(1500);
    a.setQuickBarSlot(0); await sleep(200);
    const h0 = hp('Prellbock');
    a.attack(b.entity); await sleep(150);
    const h1 = hp('Prellbock');
    console.log('Schaden', (h0 - h1).toFixed(2));
    // Holzschwert 1.8 = 5 Schaden, Lederrüstung (7) -> 4,1 ; modern wäre 3,2
    ok(Math.abs((h0 - h1) - 4.1) < 0.3, '1.8-Schaden: Holzschwert ' + (h0 - h1).toFixed(2) + ' (1.8: 4,1 / neu: 3,2)');
    // Schnell hintereinander: zweiter Treffer nach Trefferpause voll
    await sleep(450); const h1b = hp('Prellbock');
    a.attack(b.entity); await sleep(150);
    const h2 = hp('Prellbock');
    ok(Math.abs((h1b - h2) - 4.1) < 0.3, 'Kein Cooldown: 2. Schlag nach 0,6 s voller Schaden (' + (h1b - h2).toFixed(2) + ')');
    // Rückstoß
    await sleep(800);
    rcon('execute in minecraft:bedwars run tp Prellbock 0.5 67 0.5 0 0'); await sleep(800);
    let kb = null;
    b._client.on('entity_velocity', pk => { if (pk.entityId === b.entity.id) kb = pk.velocity; });
    a.attack(b.entity); await sleep(600);
    ok(kb && Math.abs(kb.z + 0.4) < 0.05 && kb.y > 0.2 && kb.y <= 0.401, '1.8-Rückstoß gesendet: ' + JSON.stringify(kb));
    rcon('execute as Haudrauf run bw stop');
    a.chat('/lobby'); b.chat('/lobby'); await sleep(1500);
    rcon('op Haudrauf'); a.chat('/bw stop'); rcon('deop Haudrauf'); await sleep(2000);
    ok(/is 4\.0$/.test(rcon('attribute Haudrauf minecraft:attack_speed base get')), 'In der Lobby normales Angriffstempo (4,0)');
    a.quit(); b.quit();
    // 1.8.9-Client
    const old = await mk('AltClient', '1.8.9').catch(e => { console.log('ERR', e.message); return null; });
    ok(!!old, '1.8.9-Client kann joinen (ViaRewind)');
    if (old) { await sleep(2000); old.quit(); }
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

// TNT-Wars Rundenmodus: Vorbereitung, Rundensieg, Seitenwechsel zur Halbzeit, Spawnschutz, Match-Sieg.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
(async () => {
  for (let i = 0; i < 40; i++) { try { rcon('list'); break; } catch (e) { await sleep(1000); } }
  const restore = require('./tntcfg')(rcon, { 'rounds-to-win': 2, 'halftime-after': 1, 'prep-seconds': 4, lives: 1 });
  try {
    const a = await mk('Rundenmann'), b = await mk('Seitenwechsler');
    await sleep(2000);
    rcon('eco set Rundenmann 1000'); rcon('eco set Seitenwechsler 1000');
    a.chat('/tnt join rot'); b.chat('/tnt join blau');
    for (let i = 0; i < 25 && !a.chatLog.some(m => m.includes('TNT-Wars beginnt')); i++) await sleep(1000);
    await sleep(1500);
    ok(a.chatLog.some(m => m.includes('2 Runden')), 'Rundenmodus angekündigt');
    const za = a.entity.position.z;
    ok(za < -20, 'Rundenmann startet auf Rot (z=' + za.toFixed(0) + ')');
    // Vorbereitung: Wurf-TNT gesperrt
    a.setQuickBarSlot(0); await sleep(200); a.activateItem(); await sleep(400);
    ok(a.inventory.slots[36]?.count === 3, 'Vorbereitung: Wurf-TNT gesperrt');
    // Spawnschutz: Block am Spawn setzen verboten
    const below = a.blockAt(a.entity.position.offset(1, -1, 0));
    const before = rcon(`execute in minecraft:tntwars if block ${below.position.x} ${below.position.y + 1} ${below.position.z} air`);
    await a.equip(a.inventory.items().find(i => i.name === 'smooth_sandstone'), 'hand').catch(() => {});
    await a.placeBlock(below, new (require('vec3').Vec3)(0, 1, 0)).catch(() => {});
    await sleep(500);
    ok(/passed/.test(rcon(`execute in minecraft:tntwars if block ${below.position.x} ${below.position.y + 1} ${below.position.z} air`)), 'Spawn-Zone: kein Bauen');
    await sleep(4000);
    // Runde 1: Blau stürzt ab
    rcon('execute in minecraft:tntwars run tp Seitenwechsler 0.5 30 0.5'); await sleep(3000);
    ok(a.chatLog.some(m => m.includes('gewinnt Runde 1')), 'Runde 1 an Rot');
    for (let i = 0; i < 12 && !a.chatLog.some(m => m.includes('SEITENWECHSEL')); i++) await sleep(500);
    ok(a.chatLog.some(m => m.includes('SEITENWECHSEL')), 'Halbzeit: Seitenwechsel');
    await sleep(2500);
    ok(a.entity.position.z > 20 && b.entity.position.z < -20, 'Seiten getauscht (Rundenmann z=' + a.entity.position.z.toFixed(0) + ')');
    ok(b.game.gameMode === 'survival', 'Neue Runde: alle wieder im Spiel');
    await sleep(4000);
    // Runde 2: wieder stürzt Seitenwechsler ab -> Rundenmann 2 Siege -> Match
    rcon('execute in minecraft:tntwars run tp Seitenwechsler 0.5 30 0.5'); await sleep(3000);
    for (let i = 0; i < 10 && !a.chatLog.some(m => m.includes('TNT-Wars:') && m.includes('gewinnt')); i++) await sleep(500);
    const res = a.chatLog.find(m => m.includes('TNT-Wars:'));
    ok(res && /gewinnt/.test(res) && /2 : 0|0 : 2/.test(res.replace(/\s+/g, ' ')), 'Match entschieden: ' + res);
    ok(bal('Rundenmann') === 1300 && bal('Seitenwechsler') === 1050, 'Belohnung (' + bal('Rundenmann') + ' / ' + bal('Seitenwechsler') + ')');
    await sleep(7000);
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  restore();
  setTimeout(() => process.exit(0), 500);
})();

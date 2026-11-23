// TNT-Wars: Teams, Kit, Wurf-TNT sprengt Blöcke, Leben, Sieg, Belohnung, Arena-Reset.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const blocks = (y) => Number((rcon(`execute in minecraft:tntwars if blocks -11 ${y} -27 11 ${y} -15 -11 ${y} -27 all`).match(/Count: (\d+)/) || [0, 0])[1]);
(async () => {
  for (let i = 0; i < 40; i++) { try { rcon('list'); break; } catch (e) { await sleep(1000); } }
  const restore = require('./tntcfg')(rcon, { 'rounds-to-win': 1, 'prep-seconds': 2 });
  try {
    const a = await mk('Sprengmeister'), b = await mk('Kanonier');
    await sleep(2000);
    rcon('eco set Sprengmeister 1000'); rcon('eco set Kanonier 1000');
    a.chat('/tnt join'); b.chat('/tnt join');
    for (let i = 0; i < 20 && !a.chatLog.some(m => m.includes('TNT-Wars beginnt')); i++) await sleep(1000);
    ok(a.chatLog.some(m => m.includes('TNT-Wars beginnt')), 'Runde gestartet');
    await sleep(2500); // Vorbereitung abwarten
    await sleep(1500);
    const za = a.entity.position.z, zb = b.entity.position.z;
    ok(Math.sign(za) !== Math.sign(zb) && Math.abs(za) > 14, 'Auf gegenüberliegenden Inseln (z ' + za.toFixed(0) + ' / ' + zb.toFixed(0) + ')');
    ok(a.game.gameMode === 'survival' && a.inventory.slots[36]?.name === 'fire_charge' && a.inventory.items().some(i => i.name === 'tnt'), 'Kit: Wurf-TNT, TNT, Survival');
    ok(a.inventory.slots[36]?.count === 3, 'Nur 3 Wurf-TNT pro Leben');
    ok(a.inventory.items().some(i => i.name === 'iron_pickaxe'), 'Spitzhacke im Kit');
    // Barriere: auf die Mitte zulaufen
    const side = Math.sign(za);
    rcon(`execute in minecraft:tntwars run tp ${a.username} 0.5 65 ${side * 14.5} ${side < 0 ? 0 : 180} 0`); await sleep(800);
    rcon(`execute in minecraft:tntwars run fill -2 64 ${side * 13} 2 64 0 smooth_sandstone`); await sleep(300); // Steg zur Mitte
    a.setControlState('forward', true); a.setControlState('sprint', true); await sleep(3000); a.setControlState('forward', false); a.setControlState('sprint', false);
    await sleep(500);
    console.log('z nach Laufen:', a.entity.position.z.toFixed(2));
    ok(Math.abs(a.entity.position.z) >= 8.9, 'Barriere hält Spieler auf (z=' + a.entity.position.z.toFixed(1) + ')');
    rcon(`execute in minecraft:tntwars run fill -2 64 ${side * 8} 2 64 0 air`);
    // Wurf-TNT nach unten auf die eigene Insel -> Krater
    const before = Number((rcon('execute in minecraft:tntwars if blocks 0 64 0 0 64 0 0 64 0 all') || '').length); // Dummy
    const self = za < 0 ? 'Sprengmeister' : 'Kanonier';
    const thrower = za < 0 ? a : b;
    const floorZ = -20;
    rcon(`execute in minecraft:tntwars run tp ${thrower.username} 0.5 65 ${floorZ + 0.5} 0 90`); await sleep(1000);
    rcon(`execute in minecraft:tntwars run tp ${thrower.username} 6.5 65 -24.5 0 0`); await sleep(500);
    await thrower.look(0, -Math.PI / 2.2); // steil nach unten
    rcon(`execute in minecraft:tntwars run tp ${thrower.username} 0.5 70 -20.5`); await sleep(300);
    thrower.setQuickBarSlot(0); await sleep(200); thrower.activateItem();
    await sleep(3500);
    // Krater suchen: Luftblöcke im Inselboden (y=64) rund um die Wurfstelle zählen
    let air = 0, where = [];
    for (let x = -6; x <= 6; x += 2) for (let z = -27; z <= -15; z += 2)
      if (/passed/.test(rcon(`execute in minecraft:tntwars if block ${x} 64 ${z} air`))) { air++; where.push(x + '/' + z); }
    console.log('Krater-Blöcke:', air, where.join(' '));
    ok(air > 0, 'Wurf-TNT sprengt Blöcke aus der Insel');
    // Kanonier stürzt 3x in den Abgrund
    const loser = b;
    for (let i = 0; i < 3; i++) {
      rcon(`execute in minecraft:tntwars run tp ${loser.username} 0.5 30 0.5`); await sleep(2500);
    }
    for (let i = 0; i < 10 && !a.chatLog.some(m => m.includes('gewinnt!')); i++) await sleep(1000);
    const win = a.chatLog.find(m => m.includes('TNT-Wars:'));
    ok(win && win.includes('gewinnt'), 'Ergebnis: ' + win);
    ok(a.chatLog.some(m => m.includes('Kanonier') && m.includes('Abgrund')), 'Tod-Nachricht (Abgrund)');
    await sleep(500);
    const wb = bal(a.username === (za < 0 ? 'Sprengmeister' : 'Kanonier') ? 'Sprengmeister' : 'Sprengmeister');
    ok(bal('Sprengmeister') === 1300 && bal('Kanonier') === 1050, 'Belohnung: Sieger +300, Verlierer +50 (' + bal('Sprengmeister') + ' / ' + bal('Kanonier') + ')');
    await sleep(7000);
    ok(a.inventory.slots[36]?.name === 'compass', 'Nach der Runde zurück in der Lobby');
    ok(/passed/.test(rcon('execute in minecraft:tntwars if block 0 64 -20 smooth_sandstone')) || /passed/.test(rcon('execute in minecraft:tntwars if block 0 64 -20 cut_sandstone')), 'Arena neu gebaut');
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  restore();
  setTimeout(() => process.exit(0), 500);
})();

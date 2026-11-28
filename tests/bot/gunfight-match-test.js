// Gunfight 1 gegen 1: Teams, Spawn-Sperre in der Kaufphase, Pistolen-Kill, Runden- und Match-Sieg, Belohnung.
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
  const restore = require('./cfg')(rcon, 'gunfight', { 'rounds-to-win': 2, 'buy-seconds': 7 });
  try {
    const a = await mk('Angreifer'), b = await mk('Verteidiger');
    await sleep(2000);
    rcon('eco set Angreifer 1000'); rcon('eco set Verteidiger 1000');
    a.chat('/gf join rot'); b.chat('/gf join blau'); await sleep(600);
    a.chat('/gf vote Oase'); b.chat('/gf vote Oase'); await sleep(300);
    rcon('op Angreifer'); a.chat('/gf start'); await sleep(300); rcon('deop Angreifer');
    for (let i = 0; i < 10 && !a.chatLog.some(m => m.includes('GUNFIGHT')); i++) await sleep(500);
    await sleep(600);
    ok(a.entity.position.z > 28 && b.entity.position.z < -30, `Angreifer im Süden, Verteidiger im Norden (z ${a.entity.position.z.toFixed(0)} / ${b.entity.position.z.toFixed(0)})`);
    ok(a.inventory.items().some(i => i.name === 'tnt'), 'Angreifer hat die Bombe');
    // Kaufphase: Spawn nicht verlassen
    await a.look(0, 0); a.setControlState('forward', true); a.setControlState('sprint', true); await sleep(2200);
    a.setControlState('forward', false); a.setControlState('sprint', false); await sleep(300);
    ok(a.entity.position.z >= 29.95 && a.entity.position.z < 34.5, 'Kaufphase: Spawn-Sperre nach Norden (z=' + a.entity.position.z.toFixed(1) + ')');
    await sleep(5000);
    // Aufstellung im Markt: Verteidiger steht, Angreifer 5 Blöcke davor
    rcon('execute in minecraft:gunfight run tp Verteidiger -0.5 65 -6.5 0 0');
    rcon('execute in minecraft:gunfight run tp Angreifer -0.5 65 -1.5 180 0'); await sleep(1200);
    await a.lookAt(b.entity.position.offset(0, 1.1, 0), true);
    a.setQuickBarSlot(1); await sleep(300);
    for (let i = 0; i < 8 && !a.chatLog.some(m => m.includes('[Pistole]')); i++) { a.activateItem(); await sleep(120); a.deactivateItem(); await sleep(300); await a.lookAt(b.entity.position.offset(0, 1.1, 0), true); }
    await sleep(500);
    ok(a.chatLog.some(m => m.includes('Angreifer') && m.includes('[Pistole]') && m.includes('Verteidiger')), 'Kill mit der Pistole (Killfeed)');
    for (let i = 0; i < 6 && !a.chatLog.some(m => m.includes('gewinnt Runde 1')); i++) await sleep(500);
    ok(a.chatLog.some(m => m.includes('gewinnt Runde 1') && m.includes('Verteidiger ausgeschaltet')), 'Runde an Rot: alle Verteidiger ausgeschaltet');
    // Runde 2: Bombe auf A legen, Verteidiger entschärft
    for (let i = 0; i < 20 && !a.chatLog.some(m => m.includes('Kaufphase') || /RUNDE 2/.test(m)) && b.game.gameMode !== 'adventure'; i++) await sleep(500);
    await sleep(8500); // Nachrunde + Kaufphase
    ok(b.game.gameMode === 'adventure', 'Runde 2: Verteidiger wieder im Spiel');
    rcon('execute in minecraft:gunfight run tp Angreifer -38.5 65 -17.5'); await sleep(800);
    const spike = a.inventory.items().find(i => i.name === 'tnt');
    ok(!!spike, 'Runde 2: Angreifer hat wieder die Bombe');
    if (spike) await a.equip(spike, 'hand');
    a.setControlState('sneak', true); await sleep(4800); a.setControlState('sneak', false);
    ok(b.chatLog.some(m => m.includes('BOMBE GELEGT') && m.includes(' A')), 'Bombe auf A gelegt');
    rcon('execute in minecraft:gunfight run tp Angreifer -12.5 65 25.5');
    rcon('execute in minecraft:gunfight run tp Verteidiger -37.5 65 -16.5'); await sleep(800);
    b.setControlState('sneak', true); await sleep(7800); b.setControlState('sneak', false); await sleep(500);
    ok(a.chatLog.some(m => m.includes('BOMBE ENTSCHÄRFT') && m.includes('Verteidiger')), 'Bombe entschärft');
    ok(a.chatLog.some(m => m.includes('gewinnt Runde 2') && m.includes('entschärft')), 'Runde 2 an Blau (1:1)');
    // Runde 3: Verteidiger erschießt Angreifer
    await sleep(6500);
    ok(a.chatLog.some(m => m.includes('ENTSCHEIDUNGSRUNDE')), 'Entscheidungsrunde angekündigt');
    await sleep(7000);
    rcon('execute in minecraft:gunfight run tp Angreifer -0.5 65 -6.5 0 0');
    rcon('execute in minecraft:gunfight run tp Verteidiger -0.5 65 -1.5 180 0'); await sleep(1200);
    b.setQuickBarSlot(1); await sleep(300);
    for (let i = 0; i < 10 && !b.chatLog.some(m => m.includes('Gunfight:')); i++) { await b.lookAt(a.entity.position.offset(0, 1.1, 0), true); b.activateItem(); await sleep(120); b.deactivateItem(); await sleep(300); }
    for (let i = 0; i < 16 && !a.chatLog.some(m => m.includes('Gunfight:') && m.includes('gewinnt')); i++) await sleep(500);
    ok(a.chatLog.some(m => m.includes('Gunfight:') && m.includes('Blau') && m.includes('gewinnt')), 'Match an Blau (2:1): ' + a.chatLog.find(m => m.includes('Gunfight:')));
    ok(bal('Verteidiger') === 1400 && bal('Angreifer') === 1050, 'Belohnung (' + bal('Verteidiger') + ' / ' + bal('Angreifer') + ')');
    await sleep(9000);
    ok(/wool/.test(a.inventory.slots[36]?.name || '') && a.inventory.slots[38]?.name !== undefined, 'Zurück im Warteraum (für die nächste Runde)');
    a.chat('/gf leave'); b.chat('/gf leave'); await sleep(2000);
    ok(a.inventory.slots[36]?.name === 'compass', 'Warteraum verlassen -> Lobby');
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  restore();
  setTimeout(() => process.exit(0), 500);
})();

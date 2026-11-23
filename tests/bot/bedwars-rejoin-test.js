// Bedwars: Verbindung verloren -> Rejoin mit Bett, Lobby-Bestenlisten, Arena-Bauzeit.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const fs = require('fs');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const count = sel => Number((rcon(sel).match(/Count: (\d+)/) || [0, 0])[1]);
(async () => {
  try {
    for (let i = 0; i < 20 && count('execute in minecraft:lobby if entity @e[type=text_display,tag=gc_board]') !== 3; i++) await sleep(500);
    ok(count('execute in minecraft:lobby if entity @e[type=text_display,tag=gc_board]') === 3, 'Lobby: 3 Bestenlisten-Hologramme');
    const a = await mk('Bleiber'), b = await mk('Wackler');
    await sleep(2000);
    a.chat('/bw solo'); b.chat('/bw solo');
    for (let i = 0; i < 25 && !a.chatLog.some(m => m.includes('beginnt')); i++) await sleep(1000);
    await sleep(2000);
    const log = fs.readFileSync(path.join(__dirname, '../../run/server.log'), 'utf8');
    const ms = Number((log.match(/Bedwars-Arena \(2 Inseln\) gebaut in (\d+) ms/g) || ['0']).pop().match(/(\d+) ms/)?.[1] ?? 99999);
    ok(ms < 1500, 'Arena-Bau schnell: ' + ms + ' ms');
    const home = b.entity.position.clone();
    b.quit(); await sleep(1500);
    ok(a.chatLog.some(m => m.includes('Wackler') && m.includes('Verbindung verloren')), 'Meldung: Verbindung verloren');
    await sleep(2000);
    ok(!a.chatLog.some(m => m.includes('Bedwars:') && m.includes('gewinnt')), 'Runde läuft weiter');
    const b2 = await mk('Wackler');
    for (let i = 0; i < 20 && !(b2.game.gameMode === 'survival' && b2.entity.position.distanceTo(home) < 4); i++) await sleep(500);
    ok(a.chatLog.some(m => m.includes('Wackler') && m.includes('wieder da')), 'Meldung: wieder da');
    ok(b2.game.gameMode === 'survival' && b2.entity.position.distanceTo(home) < 4, 'Rejoin: zurück auf der eigenen Insel (' + b2.entity.position.distanceTo(home).toFixed(1) + ')');
    ok(b2.inventory.items().some(i => i.name === 'wooden_sword'), 'Rejoin: Kit wieder da');
    rcon('op Bleiber'); a.chat('/bw stop'); rcon('deop Bleiber'); await sleep(11000);
    a.quit(); b2.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

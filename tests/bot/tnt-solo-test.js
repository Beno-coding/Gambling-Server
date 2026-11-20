// TNT-Wars Testmodus: alleine starten, Puppen auf der Gegnerseite, Treffer zählen, kein Leben-Verlust, /tnt stop.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
(async () => {
  try {
    const a = await new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: 'Solist', version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
    await sleep(2000);
    rcon('deop Solist'); rcon('eco set Solist 1000');
    a.chat('/tnt test'); await sleep(2500);
    ok(a.chatLog.some(m => m.includes('Testmodus')), 'Testmodus gestartet (ohne Admin, alleine)');
    ok(a.entity.position.z < -20 && a.game.gameMode === 'survival', 'Auf Insel Rot, Survival (z=' + a.entity.position.z.toFixed(0) + ')');
    const stands = () => Object.values(a.entities).filter(e => e.name === 'armor_stand').length;
    ok(stands() === 5, 'Puppen auf der Gegnerseite: ' + stands());
    ok(a.inventory.items().some(i => i.name === 'dispenser'), 'Volles Kit');
    // TNT direkt bei Puppe 2 (0, 65, 22) zünden
    rcon('execute in minecraft:tntwars run summon tnt 0.5 65 22.5 {fuse:10}'); await sleep(2500);
    ok(a.chatLog.length >= 0 && stands() === 4, 'Puppe weggesprengt (' + stands() + ' übrig)');
    await sleep(5000);
    ok(stands() === 5, 'Puppe kommt wieder (' + stands() + ')');
    // Sterben: kein Ende
    rcon('execute in minecraft:tntwars run tp Solist 0.5 30 0.5'); await sleep(3500);
    ok(a.chatLog.some(m => m.includes('Testmodus, weiter')) && a.game.gameMode === 'survival' && a.entity.position.z < -20, 'Tod im Testmodus: Respawn, kein Leben-Verlust');
    a.chat('/tnt stop'); await sleep(2000);
    ok(a.chatLog.some(m => m.includes('Testmodus beendet') && m.includes('1')), 'Mit /tnt stop beendet: ' + a.chatLog.find(m => m.includes('Testmodus beendet')));
    ok(a.inventory.slots[36]?.name === 'compass', 'Zurück in der Lobby');
    ok(bal('Solist') === 1000, 'Keine Belohnung im Testmodus');
    ok(/No entity was found|0/.test(rcon('execute in minecraft:tntwars run kill @e[tag=tnt_dummy]')), 'Puppen entfernt');
    a.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

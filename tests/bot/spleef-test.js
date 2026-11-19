// Spleef: zwei Spieler, einer gräbt sich den Boden weg, der andere gewinnt Pott + Bonus.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
(async () => {
  try {
    const a = await mk('Schneemann'), b = await mk('Eisbaer');
    await sleep(2000);
    rcon('eco set Schneemann 1000'); rcon('eco set Eisbaer 1000');
    a.chat('/spleef'); await sleep(2500);
    ok(a.entity.position.z > 40 && a.entity.position.x < -190, '/spleef bringt zur Arena (' + a.entity.position.floored() + ')');
    a.chat('/spleef join'); b.chat('/spleef join');
    for (let i = 0; i < 25 && !a.chatLog.some(m => m.includes('Spleef läuft')); i++) await sleep(1000);
    ok(a.chatLog.some(m => m.includes('Spleef läuft')), 'Runde gestartet');
    await sleep(1500);
    ok(b.game.gameMode === 'survival' && b.inventory.items().some(i => i.name === 'diamond_shovel'), 'Survival + Schaufel');
    ok(bal('Schneemann') === 950 && bal('Eisbaer') === 950, 'Startgebühr abgebucht');
    // Eisbär gräbt sich selbst den Boden weg
    const p = b.entity.position.floored();
    const under = b.blockAt(new Vec3(p.x, 100, p.z));
    console.log('unter Eisbär:', under && under.name);
    // mineflayer kann die verzauberte Schaufel nicht auswerten -> mit der Hand graben (dauert etwas länger)
    b.setQuickBarSlot(3); await sleep(300);
    try { await b.dig(under, true); } catch (e) { console.log('dig', e.message); }
    for (let i = 0; i < 10 && !a.chatLog.some(m => m.includes('gewinnt Spleef')); i++) await sleep(700);
    const win = a.chatLog.find(m => m.includes('gewinnt Spleef'));
    ok(win && win.includes('Schneemann gewinnt'), 'Sieger: ' + win);
    ok(bal('Schneemann') === 950 + 200 && bal('Eisbaer') === 950, 'Pott (100) + Bonus (100) an den Sieger (' + bal('Schneemann') + ')');
    ok(rcon('execute in minecraft:lobby if block -200 100 62 snow_block').includes('passed'), 'Boden wieder aufgefüllt');
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

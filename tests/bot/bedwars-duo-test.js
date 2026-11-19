// Bedwars 2er-Teams: 4 Spieler -> 2 Inseln, Teamkollegen auf derselben Insel.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const count = sel => Number((rcon('execute in minecraft:bedwars if entity ' + sel).match(/Count: (\d+)/) || [0, 0])[1]);
(async () => {
  try {
    const bots = [];
    for (const n of ['DuoA', 'DuoB', 'DuoC', 'DuoD']) bots.push(await mk(n));
    await sleep(2000);
    for (const b of bots) b.chat('/bw duo');
    for (let i = 0; i < 25 && !bots[0].chatLog.some(m => m.includes('Bedwars 2er-Teams beginnt')); i++) await sleep(1000);
    ok(bots[0].chatLog.some(m => m.includes('4 Spieler auf 2 Inseln')), '2er-Teams, 4 Spieler -> 2 Inseln');
    ok(count('@e[type=villager,tag=bw_shop]') === 2, 'Nur 2 Inseln gebaut (2 Händler)');
    await sleep(1500);
    // Paare finden: wer steht nah beieinander
    const pos = bots.map(b => b.entity.position);
    let pairs = 0;
    for (let i = 0; i < 4; i++) for (let j = i + 1; j < 4; j++) if (pos[i].distanceTo(pos[j]) < 6) pairs++;
    ok(pairs === 2, 'Je 2 Spieler auf derselben Insel');
    // Teamkollege kann Teamkollegen nicht schlagen
    let mate = -1;
    for (let j = 1; j < 4; j++) if (pos[0].distanceTo(pos[j]) < 6) mate = j;
    const before = rcon(`data get entity ${bots[mate].username} Health`).split(':').pop();
    for (let k = 0; k < 3; k++) { bots[0].attack(bots[mate].entity); await sleep(600); }
    ok(rcon(`data get entity ${bots[mate].username} Health`).split(':').pop() === before, 'Kein Schaden unter Teamkollegen');
    for (const b of bots) b.chat('/lobby');
    await sleep(3000);
    for (const b of bots) b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

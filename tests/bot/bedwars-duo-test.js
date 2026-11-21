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
    for (let i = 0; i < 25 && !bots[0].chatLog.some(m => m.includes('Bedwars Duo beginnt')); i++) await sleep(1000);
    ok(bots[0].chatLog.some(m => m.includes('4 Spieler auf 2 Inseln')), 'Duo, 4 Spieler -> 2 Inseln');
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
    // Gemeinsam am Generator: beide bekommen Eisen
    const A = bots[0], M = bots[mate];
    const iron = b => b.inventory.items().filter(i => i.name === 'iron_ingot').reduce((x, i) => x + i.count, 0);
    rcon(`execute as ${A.username} at @s run tp @s @e[type=item,tag=bw_forge,sort=nearest,limit=1]`); await sleep(300);
    rcon(`execute as ${M.username} at @s run tp @s ${A.username}`);
    const i0 = iron(A), j0 = iron(M);
    await sleep(4000);
    ok(iron(A) - i0 >= 2 && iron(M) - j0 >= 2, `Generator wird geteilt (+${iron(A) - i0} / +${iron(M) - j0} Eisen)`);
    // Teamkiste & Endertruhe
    const myChest = A.findBlock({ matching: b => b.name === 'chest', maxDistance: 8 });
    const ender = A.findBlock({ matching: b => b.name === 'ender_chest', maxDistance: 8 });
    ok(!!myChest && !!ender, 'Teamkiste und Endertruhe auf der Insel');
    const cw = await Promise.race([A.openContainer(myChest), sleep(3000).then(() => null)]);
    ok(!!cw, 'Eigene Teamkiste lässt sich öffnen'); if (cw) cw.close(); await sleep(400);
    const ew = await Promise.race([new Promise(r => { A.once('windowOpen', r); A.activateBlock(ender); }), sleep(3000).then(() => null)]);
    ok(ew && /Endertruhe/.test(JSON.stringify(ew.title)), 'Endertruhe öffnet eigenes Bedwars-Fach'); if (ew) A.closeWindow(ew); await sleep(400);
    // Gegner kommt nicht an die Kiste
    const enemy = bots.find((b, i) => i !== 0 && i !== mate);
    rcon(`execute in minecraft:bedwars run tp ${enemy.username} ${myChest.position.x + 0.5} ${myChest.position.y} ${myChest.position.z + 1.5}`); await sleep(1500);
    const ec = enemy.blockAt(myChest.position);
    const ew2 = ec ? await Promise.race([new Promise(r => { enemy.once('windowOpen', r); enemy.activateBlock(ec); }), sleep(2500).then(() => null)]) : 'nf';
    ok(ew2 === null, 'Gegner kann die Teamkiste nicht öffnen');
    // Teamfarben im Namen, Herzen unter dem Namen
    const teamsA = Object.keys(A.teams || {});
    ok(teamsA.some(t => t.startsWith('bw_')), 'Teamfarben (Scoreboard-Teams): ' + teamsA.filter(t => t.startsWith('bw_')).join(','));
    ok(!!(A.scoreboards && A.scoreboards['bw_hp']), 'Herzen unter dem Namen');
    for (const b of bots) b.chat('/lobby');
    await sleep(3000);
    for (const b of bots) b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

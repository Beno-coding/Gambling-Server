// Bedwars Solo mit 3 Spielern: 3 Inseln, Spawner, Shop, Bett zerstören, Final Kill, Sieg.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const count = sel => Number((rcon('execute in minecraft:bedwars if entity ' + sel).match(/Count: (\d+)/) || [0, 0])[1]);
(async () => {
  try {
    const bots = [await mk('BettA'), await mk('BettB'), await mk('BettC')];
    await sleep(2000);
    for (const b of bots) { rcon('eco set ' + b.username + ' 1000'); b.chat('/bw solo'); }
    for (let i = 0; i < 25 && !bots[0].chatLog.some(m => m.includes('Bedwars Solo beginnt')); i++) await sleep(1000);
    ok(bots[0].chatLog.some(m => m.includes('3 Spieler auf 3 Inseln')), 'Solo, 3 Spieler -> 3 Inseln');
    ok(count('@e[type=villager,tag=bw_shop]') === 3 && count('@e[type=villager,tag=bw_upgrades]') === 3, '3 Item-Shops + 3 Team-Verbesserer (einer pro Insel)');
    await sleep(3000);
    ok(count('@e[type=item,nbt={Item:{id:"minecraft:iron_ingot"}}]') >= 3, 'Eisen-Spawner laufen');
    const [A, B, C] = bots;
    ok(A.game.gameMode === 'survival' && A.inventory.items().some(i => i.name === 'wooden_sword'), 'Start-Kit (Holzschwert)');
    // Shop: Wolle kaufen
    rcon('give BettA iron_ingot 10'); await sleep(500);
    rcon('execute as BettA at @s run tp @s @e[tag=bw_shop,sort=nearest,limit=1]'); await sleep(500);
    rcon('execute as BettA at @s run tp @s ~ ~ ~1'); await sleep(800);
    const shop = Object.values(A.entities).filter(e => e.name === 'villager').sort((x, y) => x.position.distanceTo(A.entity.position) - y.position.distanceTo(A.entity.position))[0];
    const w = await new Promise(r => { A.once('windowOpen', r); A.activateEntity(shop); });
    await A.clickWindow(19, 0, 0); await sleep(1000);
    A.closeWindow(A.currentWindow); await sleep(600);
    ok(A.inventory.items().some(i => i.name.endsWith('_wool') && i.count >= 16), 'Wolle im Shop gekauft');
    // A zerstört B's Bett
    const bedB = B.findBlock({ matching: b => b.name.endsWith('_bed'), maxDistance: 8 });
    ok(!!bedB, 'Bett auf B\'s Insel gefunden');
    rcon(`execute in minecraft:bedwars run tp BettA ${bedB.position.x + 0.5} ${bedB.position.y} ${bedB.position.z + 1.5}`); await sleep(1500);
    rcon('gamemode survival BettA');
    try { await A.dig(A.blockAt(bedB.position), true); } catch (e) { console.log('dig', e.message); }
    await sleep(800);
    ok(B.chatLog.some(m => m.includes('Bett von Team') && m.includes('zerstört')), 'Bett zerstört (Meldung)');
    // B fällt ins Leere -> Final Kill
    rcon(`execute in minecraft:bedwars run tp BettB 0 30 0`); await sleep(2500);
    ok(A.chatLog.some(m => m.includes('BettB') && m.includes('FINALER KILL')), 'Final Kill ohne Bett');
    // C fällt mit Bett -> respawnt
    rcon(`execute in minecraft:bedwars run tp BettC 0 30 0`); await sleep(8000);
    ok(C.game.gameMode === 'survival', 'Mit Bett: Respawn nach 5 s');
    // C's Bett zerstören und C nochmal fallen lassen -> A gewinnt
    const bedC = C.findBlock({ matching: b => b.name.endsWith('_bed'), maxDistance: 8 });
    rcon(`execute in minecraft:bedwars run tp BettA ${bedC.position.x + 0.5} ${bedC.position.y} ${bedC.position.z + 1.5}`); await sleep(1500);
    try { await A.dig(A.blockAt(bedC.position), true); } catch (e) { console.log('dig', e.message); }
    await sleep(500);
    // A schlägt C, dann fällt C ins Leere -> Kill zählt für A
    rcon(`execute in minecraft:bedwars run tp BettA BettC`); await sleep(800);
    A.attack(C.entity); await sleep(400);
    rcon(`execute in minecraft:bedwars run tp BettC 0 30 0`); await sleep(3000);
    ok(A.chatLog.some(m => m.includes('BettC') && m.includes('ins Leere gestoßen') && m.includes('BettA') && m.includes('FINALER KILL')), 'Void-Kill wird dem Angreifer zugerechnet');
    const win = A.chatLog.find(m => m.includes('Bedwars:') && m.includes('gewinnt'));
    ok(!!win, 'Sieg: ' + win);
    ok(A.chatLog.some(m => m.includes('Top-Killer') && m.includes('BettA')), 'Zusammenfassung mit Top-Killern');
    ok(bal('BettA') === 1625 && bal('BettB') === 1050, 'Belohnung (Sieg +500, 2 Betten +100, finaler Kill +25 / andere +50): ' + bal('BettA') + ' / ' + bal('BettB'));
    await sleep(9000);
    ok(A.inventory.slots[36]?.name === 'compass', 'Zurück in der Lobby');
    A.chat('/bw stats'); await sleep(800);
    ok(A.chatLog.some(m => m.includes('Siege:') && /Siege: \d+ \/ \d+/.test(m)), 'Statistik: ' + A.chatLog.find(m => m.includes('Siege:')));
    A.chat('/bw top'); await sleep(800);
    ok(A.chatLog.some(m => m.includes('Bestenliste')), 'Bestenliste');
    for (const b of bots) b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

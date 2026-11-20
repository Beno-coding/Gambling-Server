// TNT-Wars 2: Teamwahl, Admin-Start/Stop, Mauer, größere Inseln, Blöcke zurück, Extra-Items.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const is = (x, y, z, b) => /passed/.test(rcon(`execute in minecraft:tntwars if block ${x} ${y} ${z} ${b}`));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
(async () => {
  try {
    const a = await mk('Rotfuchs'), b = await mk('Blaumann'), c = await mk('Dritter');
    await sleep(2000);
    rcon('op Rotfuchs'); rcon('deop Blaumann');
    // Wunschteams: a + c wollen beide Rot -> c wird abgewiesen
    a.chat('/tnt join rot'); await sleep(400);
    b.chat('/tnt join blau'); await sleep(400);
    c.chat('/tnt join rot'); await sleep(400);
    c.chat('/tnt join rot'); await sleep(600); // Rot 2 vs Blau 1 ist erlaubt (1 mehr)
    ok(a.chatLog.some(m => m.includes('Team: Rot')), 'Rotfuchs hat Team Rot gewählt');
    ok(b.chatLog.some(m => m.includes('Team: Blau')), 'Blaumann hat Team Blau gewählt');
    c.chat('/tnt leave'); await sleep(500);
    // Nicht-Admin darf nicht starten
    b.chat('/tnt start'); await sleep(600);
    ok(b.chatLog.some(m => m.includes('Nur für Admins')), 'Nicht-Admin: /tnt start verweigert');
    a.chat('/tnt start');
    for (let i = 0; i < 8 && !a.chatLog.some(m => m.includes('TNT-Wars beginnt')); i++) await sleep(500);
    ok(a.chatLog.some(m => m.includes('TNT-Wars beginnt')), 'Admin-Start sofort (ohne Countdown)');
    await sleep(1500);
    const za = a.entity.position.z, zb = b.entity.position.z;
    ok(za < -20 && zb > 20, `Wunschteams eingehalten (Rot z=${za.toFixed(0)}, Blau z=${zb.toFixed(0)})`);
    ok(is(0, 64, 0, 'minecraft:stone_bricks') || is(0, 64, 0, '#minecraft:stone_bricks'), 'Mauer in der Mitte steht');
    ok(!is(0, 66, 0, 'air') && !is(15, 75, 1, 'air'), 'Mauer hoch und breit');
    ok(is(16, 64, -30, 'smooth_sandstone') || !is(16, 64, -30, 'air'), 'Insel größer (Block bei x=16, z=-30)');
    const names = a.inventory.items().map(i => i.name);
    ok(['dispenser', 'observer', 'piston', 'sticky_piston', 'slime_block', 'comparator'].every(n => names.includes(n)), 'Extra-Items: Dispenser, Observer, Kolben, Schleim, Komparator');
    // Block abbauen -> landet im Inventar
    const cnt = () => a.inventory.items().filter(i => i.name === 'slime_block').reduce((s, i) => s + i.count, 0);
    const before = cnt();
    const p = a.entity.position.floored();
    const tx = p.x + 1, tz = p.z;
    rcon(`execute in minecraft:tntwars run setblock ${tx} ${p.y} ${tz} slime_block`); await sleep(500);
    const blk = a.blockAt(a.entity.position.offset(1, 0, 0).floored());
    a.setQuickBarSlot(2); // Redstone in der Hand (Bot kann nicht mit verzauberter Hacke graben)
    try { await a.dig(blk, true); } catch (e) { console.log('dig', e.message); }
    await sleep(800);
    ok(cnt() === before + 1, `Abgebauter Block zurück im Inventar (${before} -> ${cnt()})`);
    // Admin-Stop
    b.chat('/tnt stop'); await sleep(400);
    a.chat('/tnt stop');
    for (let i = 0; i < 10 && !a.chatLog.some(m => m.includes('von einem Admin beendet')); i++) await sleep(500);
    ok(a.chatLog.some(m => m.includes('von einem Admin beendet')), 'Admin-Stop beendet die Runde');
    await sleep(9000);
    ok(a.inventory.slots[36]?.name === 'compass', 'Nach Stop zurück in der Lobby');
    rcon('deop Rotfuchs');
    a.quit(); b.quit(); c.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

// Poker: eigene Karten nur für einen selbst sichtbar; Crash: Setzen/Aussteigen per Hotbar-Item.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const near = (b, x, z, r) => Object.values(b.entities).filter(e => e.name === 'item_display' && Math.hypot(e.position.x - x, e.position.z - z) < r);
(async () => {
  try {
    const a = await mk('Pokerface'), b = await mk('Gegenueber');
    await sleep(2000);
    for (const x of [a, b]) rcon('eco set ' + x.username + ' 5000');
    // A sitzt Süden links (x=15), B Norden rechts
    const tps = ['execute in minecraft:casino run tp Pokerface 15.5 65 10.5 180 0', 'execute in minecraft:casino run tp Gegenueber 21.5 65 3.5 0 0'];
    for (let i = 0; i < 2; i++) {
      const x = [a, b][i];
      rcon(tps[i]); await sleep(1500);
      const it = Object.values(x.entities).filter(e => e.name === 'interaction' && Math.abs(e.position.z - 7.5) < 0.6 && e.position.x > 14 && e.position.x < 23)
        .sort((p, q) => p.position.distanceTo(x.entity.position) - q.position.distanceTo(x.entity.position))[0];
      const w = await new Promise(r => { x.once('windowOpen', r); x.activateEntity(it); });
      await x.clickWindow(11, 0, 0); await sleep(1200);
    }
    // Countdown 5 s + Austeilen
    await sleep(9000);
    const holeA = { x: 15.5, z: 8.95 }; // Platz A (Süden, x=15): Karten bei z = cz + 1.95
    const aSees = near(a, holeA.x, holeA.z, 0.45), bSees = near(b, holeA.x, holeA.z, 0.45);
    const yA = aSees.map(e => e.position.y.toFixed(2)).sort(), yB = bSees.map(e => e.position.y.toFixed(2)).sort();
    console.log('A sieht an seinem Platz:', yA.join(','), '| B sieht dort:', yB.join(','));
    ok(aSees.length === 2 && bSees.length === 2, 'Beide sehen 2 Karten an Platz A');
    ok(yA.join() !== yB.join(), 'A sieht andere Karten (aufgestellt, Vorderseite) als B (Rückseiten)');
    ok(a.inventory.slots[36]?.name === 'book', 'Keine echte Karte in der Hand – nur Text-Item');
    for (const x of [a, b]) { x.setQuickBarSlot(7); await sleep(200); x.activateItem(); await sleep(600); }

    // Crash per Hotbar
    rcon('eco set Pokerface 5000');
    rcon('execute in minecraft:casino run tp Pokerface -24.5 65 0.5 -90 0'); await sleep(2500);
    const item = () => a.inventory.slots[38];
    ok(item() && item().name === 'firework_rocket', 'Crash-Item in der Hotbar');
    // warten bis Wettphase
    for (let i = 0; i < 30 && !(item()?.customName && JSON.stringify(item().customName).includes('Setzen')); i++) await sleep(500);
    a.setQuickBarSlot(2); await sleep(200); a.activateItem(); await sleep(800);
    ok(bal('Pokerface') === 4900, 'Per Rechtsklick gesetzt');
    for (let i = 0; i < 30 && item()?.name !== 'lime_dye' && !a.chatLog.some(m => m.includes('Gecrasht')); i++) await sleep(500);
    if (item()?.name === 'lime_dye') {
      a.activateItem(); await sleep(1000);
      ok(a.chatLog.some(m => m.includes('steigt bei')), 'Per Rechtsklick ausgestiegen');
    } else ok(a.chatLog.some(m => m.includes('Gecrasht')), 'Sofort gecrasht (1,00x) – Aussteigen nicht möglich');
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

// Testet Glücksrad, Jackpot-Hologramm und das Münzwurf-Duell zwischen zwei Bots.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
(async () => {
  try {
    const a = await mk('WheelBot'), b = await mk('DuelBot');
    await sleep(2500);
    rcon('eco set WheelBot 5000'); rcon('eco set DuelBot 5000');
    ok(/Count: 2/.test(rcon('execute in minecraft:casino if entity @e[type=item_display,x=0.5,y=70,z=-19,distance=..3]')), 'Glücksrad + Zeiger an der Wand');
    ok(/Count: 1/.test(rcon('execute in minecraft:casino if entity @e[type=text_display,x=0.5,y=69,z=7.5,distance=..1.5]')), 'Jackpot-Hologramm');
    rcon('execute in minecraft:casino run tp WheelBot 0.5 65 -15.5 180 0'); await sleep(2000);
    const wi = Object.values(a.entities).find(e => e.name === 'interaction' && Math.hypot(e.position.x - 0.5, e.position.z + 18) < 0.8);
    ok(!!wi, 'Glücksrad: Klickfläche');
    const w = await new Promise(r => { a.once('windowOpen', r); a.activateEntity(wi); });
    ok(!!w, 'Glücksrad: Menü');
    await a.clickWindow(20, 0, 0); await sleep(500);
    ok(bal('WheelBot') === 4900, 'Glücksrad: Einsatz abgebucht');
    await sleep(8000);
    ok(a.chatLog.some(m => m.includes('Glücksrad') && /Gewonnen|Verloren/.test(m)), 'Glücksrad: abgerechnet (' + bal('WheelBot') + ')');
    // Duell
    const wa = bal('WheelBot');
    a.chat('/cf DuelBot 1000'); await sleep(800);
    ok(b.chatLog.some(m => m.includes('fordert dich')), 'Duell: Herausforderung angekommen');
    b.chat('/cf accept WheelBot'); await sleep(4500);
    const ta = bal('WheelBot'), tb = bal('DuelBot');
    console.log('nach Duell', ta, tb);
    ok((ta === wa - 1000 + 1960 && tb === 4000) || (tb === 5000 - 1000 + 1960 && ta === wa - 1000), 'Duell: Pott korrekt verteilt (2 % Gebühr)');
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

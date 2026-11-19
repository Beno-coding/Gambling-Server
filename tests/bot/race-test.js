// Pferderennen: 6 Pferde an der Startlinie, Wette beim Buchmacher, Rennen läuft, Auszahlung korrekt.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const bot = mineflayer.createBot({ host: '127.0.0.1', username: 'Wettfreund', version: '1.21.11' });
const chat = []; bot.on('messagestr', m => chat.push(m));
bot.once('spawn', async () => {
  try {
    await sleep(2000);
    rcon('eco set Wettfreund 5000');
    ok(/Count: 6/.test(rcon('execute in minecraft:casino if entity @e[type=horse,x=40,y=65,z=-23,distance=..8]')), '6 Pferde in den Startboxen');
    rcon('execute in minecraft:casino run tp Wettfreund 36.5 65 -14.5 -90 0'); await sleep(2000);
    const bm = Object.values(bot.entities).find(e => e.name === 'interaction' && Math.hypot(e.position.x - 34.5, e.position.z + 13.5) < 1);
    ok(!!bm, 'Buchmacher-Klickfläche');
    const w = await new Promise(r => { bot.once('windowOpen', r); bot.activateEntity(bm); });
    const odds = Number(w.slots[19].customName ? 0 : 0);
    await bot.clickWindow(19, 0, 0); await sleep(800);
    const betMsg = chat.find(m => m.includes('Wette:'));
    ok(!!betMsg && bal('Wettfreund') === 4900, 'Wette platziert: ' + betMsg);
    const quote = Number(betMsg.match(/Quote ([\d,]+)x/)[1].replace(',', '.'));
    rcon('execute in minecraft:casino run tp Wettfreund 70.5 66 -14.5 180 0');
    // Countdown 30 s + Rennen ~16 s
    for (let i = 0; i < 70 && !chat.some(m => m.includes('Zieleinlauf')); i++) await sleep(1000);
    const res = chat.find(m => m.includes('Zieleinlauf'));
    ok(!!res, 'Rennen gelaufen: ' + res);
    const won = res && res.includes('1. Blitz');
    const expect = won ? 4900 + Math.floor(100 * quote + 1e-9) : 4900;
    ok(bal('Wettfreund') === expect, 'Auszahlung korrekt (' + (won ? 'gewonnen' : 'verloren') + ', ' + bal('Wettfreund') + ')');
    ok(/Count: 6/.test(rcon('execute in minecraft:casino if entity @e[type=horse,x=100,y=65,z=-23,distance=..10]')), 'Pferde im Ziel');
  } catch (e) { console.log('EXC', e); }
  bot.quit(); setTimeout(() => process.exit(0), 300);
});

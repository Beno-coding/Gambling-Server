// Crash: Einsatz setzen, nach dem Start sofort aussteigen (oder Crash bei 1,00x), Geld prüfen.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const bot = mineflayer.createBot({ host: '127.0.0.1', username: 'CrashBot', version: '1.21.11' });
const chat = []; bot.on('messagestr', m => chat.push(m));
let bossName = '';
bot._client.on('boss_bar', d => { if (d.title) bossName = JSON.stringify(d.title); });
bot.once('spawn', async () => {
  try {
    await sleep(2500);
    rcon('eco set CrashBot 5000');
    rcon('execute in minecraft:casino run tp CrashBot -24.5 65 0.5 -90 0'); await sleep(2000);
    ok(/CRASH/.test(bossName), 'Bossbar im Casino sichtbar');
    const w = await new Promise(r => { bot.once('windowOpen', r); bot.chat('/crash'); });
    ok(!!w, '/crash Menü');
    await bot.clickWindow(22, 0, 0); await sleep(800);
    ok(bal('CrashBot') === 4900, 'Einsatz 100 abgebucht');
    ok(bot.inventory.slots[38]?.name === 'firework_rocket', 'Crash-Item in der Hotbar (gesetzt)');
    // warten bis Rakete fliegt
    let waited = 0;
    for (; waited < 30 && !/✈ \d/.test(bossName); waited++) await sleep(500);
    console.log('Start erkannt nach', waited * 0.5, 's');
    await sleep(600);
    const early = /CRASH|explodiert/i.test(bossName) && !/✈ \d/.test(bossName);
    ok(bot.inventory.slots[38]?.name === 'lime_dye' || early, 'Im Flug: Aussteigen-Item in der Hotbar');
    bot.setQuickBarSlot(2); await sleep(150); bot.activateItem();
    for (let i = 0; i < 40 && !chat.some(m => m.includes('steigt bei') || m.includes('Gecrasht bei')); i++) await sleep(250);
    const out = chat.find(m => m.includes('steigt bei'));
    const crashed = chat.find(m => m.includes('Gecrasht bei'));
    console.log(out || crashed);
    if (out) {
      const m = Number(out.match(/bei ([\d,]+)x/)[1].replace(',', '.'));
      ok(bal('CrashBot') === 4900 + Math.floor(100 * m + 1e-9), 'Auszahlung = Einsatz × ' + m + ' (' + bal('CrashBot') + ')');
    } else {
      if (!crashed) console.log('CHAT', chat.slice(-6).join(' // '), '| BOSS', bossName);
      ok(!!crashed && bal('CrashBot') === 4900, 'Gecrasht vor dem Aussteigen – Einsatz weg');
    }
  } catch (e) { console.log('EXC', e); }
  bot.quit(); setTimeout(() => process.exit(0), 300);
});

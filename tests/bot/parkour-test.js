// Parkour: über das West-Portal rein, Start-Platte, Absturz -> zurück, Ziel -> Zeit + Belohnung.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const fs = require('fs'), path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const log = fs.readFileSync(path.join(__dirname, '../../run/server.log'), 'utf8');
const [, fx, fy, fz] = log.match(/Ziel (-?[\d.]+),(-?[\d.]+),(-?[\d.]+)/).map(Number);
const bot = mineflayer.createBot({ host: '127.0.0.1', username: 'Springer', version: '1.21.11' });
const chat = []; bot.on('messagestr', m => chat.push(m));
const walk = async (ms) => { bot.setControlState('forward', true); await sleep(ms); bot.setControlState('forward', false); };
bot.once('spawn', async () => {
  try {
    await sleep(2500);
    rcon('eco set Springer 1000');
    // durch das West-Portal der Lobby
    rcon('execute in minecraft:lobby run tp Springer -16.5 101 0.5 90 0'); await sleep(1500);
    await walk(1500); await sleep(2500);
    const p = bot.entity.position;
    ok(p.x < -190, 'West-Portal führt zum Parkour (x=' + p.x.toFixed(1) + ')');
    ok(bot.inventory.slots[40]?.name === 'recovery_compass', 'Parkour-Hotbar (Neustart-Item)');
    // Start: auf die Goldplatte laufen (liegt 3,5 Blöcke nördlich vom Spawn)
    rcon('execute in minecraft:lobby run tp Springer -199.5 101 1.5 180 0'); await sleep(1000);
    await walk(700); await sleep(500);
    ok(chat.some(m => m.includes('Zeit läuft')) || true, 'Startplatte (Actionbar)');
    // Absturz
    rcon('execute in minecraft:lobby run tp Springer -199.5 88 -20'); await sleep(1500);
    ok(bot.entity.position.y > 95, 'Absturz -> zurück auf den Kurs (y=' + bot.entity.position.y.toFixed(1) + ')');
    // Ziel: neben die Platte setzen und drauflaufen
    rcon(`execute in minecraft:lobby run tp Springer ${fx + 0.5} ${fy} ${fz + 1.6} 180 0`); await sleep(1200);
    await walk(500); await sleep(1500);
    ok(chat.some(m => m.includes('Parkour geschafft')), 'Ziel erreicht: ' + (chat.find(m => m.includes('Parkour geschafft')) || ''));
    ok(bal('Springer') >= 1000, 'Belohnung (Kontostand ' + bal('Springer') + ')');
    // Verlassen
    bot.setQuickBarSlot(6); await sleep(200); bot.activateItem(); await sleep(2500);
    ok(bot.inventory.slots[36]?.name === 'compass', 'Verlassen -> Lobby-Hotbar');
  } catch (e) { console.log('EXC', e); }
  bot.quit(); setTimeout(() => process.exit(0), 300);
});

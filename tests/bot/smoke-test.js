const mineflayer = require('mineflayer');
const fs = require('fs');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: process.argv[2] || 'TestBot', version: '1.21.11' });
const chat = [];
bot.on('messagestr', m => { chat.push(m); console.log('[CHAT]', m); });
bot.on('kicked', r => console.log('KICKED', JSON.stringify(r)));
bot.on('error', e => console.log('ERR', e.message));
const consoleCmd = c => require('child_process').execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]);
function pos() { const p = bot.entity.position; return `${p.x.toFixed(1)},${p.y.toFixed(1)},${p.z.toFixed(1)}`; }
function inv() { return bot.inventory.items().map(i => `${i.slot}:${i.name}x${i.count}`).join(' '); }
async function openWin(action) { const p = new Promise(r => bot.once('windowOpen', r)); action(); return Promise.race([p, sleep(4000).then(() => null)]); }
function names(w) { return w.slots.slice(0, w.inventoryStart).map((s, i) => s ? `${i}:${s.name}` : null).filter(Boolean).join(' '); }
const ok = (c, msg) => console.log(c ? 'PASS' : 'FAIL', msg);

bot.once('spawn', async () => {
  try {
    await sleep(3000);
    console.log('pos', pos(), 'gm', bot.game.gameMode, 'inv', inv());
    ok(Math.abs(bot.entity.position.y - 101) < 1.5 && Math.abs(bot.entity.position.z - 14.5) < 1.5, 'Join in Lobby-Spawn');
    ok(bot.inventory.slots[36]?.name === 'compass', 'Navigator-Kompass in Slot 0');
    ok(bot.game.gameMode === 'adventure', 'Adventure in Lobby');

    // Navigator öffnen
    bot.setQuickBarSlot(0);
    let w = await openWin(() => bot.activateItem());
    ok(!!w, 'Navigator öffnet'); if (w) { console.log('nav', names(w)); bot.closeWindow(w); }

    // Portal zum Casino: laufen nach Norden
    const walkTo = async (x, z, maxMs = 15000) => {
      const t0 = Date.now();
      while (Date.now() - t0 < maxMs) {
        const p = bot.entity.position;
        if (Math.hypot(p.x - x, p.z - z) < 0.6 || p.y < 90) break;
        await bot.lookAt(new (require('vec3'))(x, p.y + 1.6, z), true);
        bot.setControlState('forward', true);
        await sleep(100);
      }
      bot.setControlState('forward', false);
    };
    await walkTo(7.5, 12.5); await walkTo(7.5, -14.5); await walkTo(0.5, -15.5);
    console.log('vor portal', pos());
    await walkTo(0.5, -25, 6000);
    await sleep(2000);
    console.log('after portal walk', pos());
    ok(Math.abs(bot.entity.position.y - 65) < 1.5, 'Portal Lobby->Casino');

    bot.chat('/money'); await sleep(800);
    // Roulette per /games
    w = await openWin(() => bot.chat('/games'));
    ok(!!w, '/games im Casino'); if (!w) throw 'no games';
    console.log('games', names(w));
    let w2 = await openWin(() => bot.clickWindow(10, 0, 0));
    ok(!!w2, 'Roulette öffnet');
    console.log('roulette', names(w2));
    await bot.clickWindow(19, 0, 0); // Rot
    await sleep(9000);
    bot.closeWindow(w2);

    // Blackjack
    w = await openWin(() => bot.chat('/games'));
    w2 = await openWin(() => bot.clickWindow(11, 0, 0));
    await bot.clickWindow(44, 0, 0); // Austeilen
    await sleep(800);
    console.log('bj', names(bot.currentWindow));
    if (bot.currentWindow.slots[40]) await bot.clickWindow(40, 0, 0); // Stand
    await sleep(5000);
    bot.closeWindow(bot.currentWindow);

    for (const [slot, click, name] of [[12, 20, 'Baccarat'], [14, 40, 'Slots'], [15, 20, 'Münzwurf']]) {
      w = await openWin(() => bot.chat('/games'));
      w2 = await openWin(() => bot.clickWindow(slot, 0, 0));
      await bot.clickWindow(click, 0, 0);
      await sleep(7000);
      ok(chat.some(m => m.includes(name) && /Gewonnen|Verloren|Unentschieden/.test(m)), name + ' Runde abgerechnet');
      bot.closeWindow(bot.currentWindow);
    }
    ok(chat.some(m => m.includes('Roulette') && /Gewonnen|Verloren/.test(m)), 'Roulette abgerechnet');
    ok(chat.some(m => m.includes('Blackjack') && /Gewonnen|Verloren|Unentschieden/.test(m)), 'Blackjack abgerechnet');

    // Attack-Welt + Inventartrennung
    bot.chat('/attack'); await sleep(3000);
    console.log('attack', pos(), bot.game.gameMode, inv());
    ok(bot.game.gameMode === 'survival' && bot.inventory.items().length === 0, 'Attack: Survival, leeres Inventar');
    consoleCmd(`give ${bot.username} diamond 5`); consoleCmd(`give ${bot.username} iron_ingot 10`);
    await sleep(1500);
    bot.chat('/sell hand'); await sleep(800);
    console.log('inv attack', inv());
    bot.chat('/lobby'); await sleep(3000);
    ok(bot.inventory.slots[36]?.name === 'compass' && !bot.inventory.items().some(i => i.name === 'diamond'), 'Lobby: Hub-Kit statt Survival-Items');
    bot.chat('/attack'); await sleep(3000);
    console.log('inv back', inv());
    ok(bot.inventory.items().some(i => i.name === 'diamond' || i.name === 'iron_ingot'), 'Attack: Items wiederhergestellt');
    consoleCmd(`clear ${bot.username}`); await sleep(500); // Test wiederholbar halten
    bot.chat('/daily'); await sleep(800); bot.chat('/daily'); await sleep(800);
    bot.chat('/money'); await sleep(800);
  } catch (e) { console.log('EXC', e); }
  bot.quit(); setTimeout(() => process.exit(0), 500);
});

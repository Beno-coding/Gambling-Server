// Jobs: Miner wählen, Erz abbauen -> Coins; selbst platziertes Erz -> nichts.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const X = -140, Y = 100, Z = -230;
const at = c => rcon('execute in minecraft:overworld run ' + c);
const bot = mineflayer.createBot({ host: '127.0.0.1', username: 'Bergmann', version: '1.21.11' });
const chat = []; bot.on('messagestr', m => chat.push(m));
bot.once('spawn', async () => {
  try {
    await sleep(2000);
    rcon(`execute in minecraft:overworld run tp Bergmann ${X + 0.5} ${Y + 2} ${Z + 0.5}`); await sleep(3000);
    at(`fill ${X - 3} ${Y - 1} ${Z - 3} ${X + 3} ${Y - 1} ${Z + 3} stone`);
    at(`fill ${X - 3} ${Y} ${Z - 3} ${X + 3} ${Y + 4} ${Z + 3} air`);
    rcon('gamemode survival Bergmann'); await sleep(1500);
    const w = await new Promise(r => { bot.once('windowOpen', r); bot.chat('/job'); });
    ok(!!w, '/job Menü');
    await bot.clickWindow(11, 0, 0); await sleep(800);
    ok(chat.some(m => m.includes('als Miner') || m.includes('Jobwechsel erst')) || w.slots[11]?.components?.some?.(c => c.type === 'enchantment_glint_override'), 'Miner gewählt');
    bot.closeWindow(bot.currentWindow || w); await sleep(300);
    rcon('clear Bergmann'); rcon('give Bergmann diamond_pickaxe 1'); rcon('give Bergmann diamond_ore 1');
    at(`setblock ${X + 1} ${Y} ${Z} diamond_ore`);
    await sleep(1500);
    console.log('Inventar:', bot.inventory.items().map(i => i.name).join(','), '|', rcon('data get entity Bergmann Inventory').slice(0, 160));
    await bot.equip(bot.inventory.items().find(i => i.name === 'diamond_pickaxe'), 'hand');
    rcon('eco set Bergmann 1000');
    const ore = bot.blockAt(new Vec3(X + 1, Y, Z));
    console.log('Erz:', ore && ore.name, 'Pos', bot.entity.position, 'gm', bot.game.gameMode);
    for (let i = 0; i < 3; i++) { try { await bot.dig(bot.blockAt(new Vec3(X + 1, Y, Z)), true); break; } catch (e) { console.log('dig', e.message); await sleep(800); } }
    await sleep(6000);
    const after1 = bal('Bergmann');
    ok(after1 >= 1025, 'Natürliches Diamanterz bezahlt (+' + (after1 - 1000) + ')');
    // selbst platzieren
    await bot.equip(bot.inventory.items().find(i => i.name === 'diamond_ore'), 'hand');
    await bot.placeBlock(bot.blockAt(new Vec3(X - 1, Y - 1, Z)), new Vec3(0, 1, 0)).catch(e => console.log('place', e.message));
    await sleep(800);
    await bot.equip(bot.inventory.items().find(i => i.name === 'diamond_pickaxe'), 'hand');
    const pb = bot.blockAt(new Vec3(X - 1, Y, Z));
    console.log('platziert:', pb && pb.name);
    if (pb && pb.name === 'diamond_ore') await bot.dig(pb, true);
    await sleep(6000);
    ok(bal('Bergmann') === after1, 'Selbst platziertes Erz bringt nichts (' + bal('Bergmann') + ')');
  } catch (e) { console.log('EXC', e); }
  bot.quit(); setTimeout(() => process.exit(0), 300);
});

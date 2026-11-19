// Shop-Viertel: Stand mieten, darin bauen erlaubt, daneben (Spawnschutz) nicht.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { execFileSync } = require('child_process');
const fs = require('fs'), path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const yml = fs.readFileSync(path.join(__dirname, '../../run/plugins/GamblingCore/market.yml'), 'utf8');
const [x, y, z] = yml.match(/- ['"]?(-?\d+),(-?\d+),(-?\d+)/).slice(1).map(Number);
const bot = mineflayer.createBot({ host: '127.0.0.1', username: 'Haendler', version: '1.21.11' });
const chat = []; bot.on('messagestr', m => chat.push(m));
bot.once('spawn', async () => {
  try {
    await sleep(2000);
    rcon('eco set Haendler 2000');
    bot.chat('/stand aufgeben'); await sleep(400);
    rcon(`execute in minecraft:overworld run tp Haendler ${x + 0.5} ${y + 1} ${z + 0.5}`); await sleep(2500);
    rcon('gamemode survival Haendler');
    bot.chat('/stand mieten'); await sleep(800);
    ok(chat.some(m => m.includes('gehört jetzt dir')), 'Stand gemietet');
    rcon('clear Haendler'); rcon('give Haendler chest 2'); await sleep(800);
    await bot.equip(bot.inventory.items().find(i => i.name === 'chest'), 'hand');
    await bot.placeBlock(bot.blockAt(new Vec3(x + 1, y, z)), new Vec3(0, 1, 0)).catch(e => console.log('place1', e.message));
    await sleep(800);
    ok(rcon(`execute in minecraft:overworld if block ${x + 1} ${y + 1} ${z} chest`).includes('passed'), 'Im eigenen Stand bauen erlaubt');
    // außerhalb des Stands, aber im Spawnschutz
    const outside = new Vec3(x + 3, y, z);
    rcon(`execute in minecraft:overworld run setblock ${x + 3} ${y} ${z} stone`);
    rcon(`execute in minecraft:overworld run setblock ${x + 3} ${y + 1} ${z} air`);
    await sleep(500);
    await bot.equip(bot.inventory.items().find(i => i.name === 'chest'), 'hand');
    await bot.placeBlock(bot.blockAt(outside), new Vec3(0, 1, 0)).catch(e => {});
    await sleep(800);
    ok(!rcon(`execute in minecraft:overworld if block ${x + 3} ${y + 1} ${z} chest`).includes('passed'), 'Außerhalb des Stands: Spawnschutz greift');
    bot.chat('/stand aufgeben'); await sleep(500);
  } catch (e) { console.log('EXC', e); }
  bot.quit(); setTimeout(() => process.exit(0), 300);
});

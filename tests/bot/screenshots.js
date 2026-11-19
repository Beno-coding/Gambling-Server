const mineflayer = require('mineflayer');
const { mineflayer: viewer } = require('prismarine-viewer');
const { chromium } = require('playwright');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString();
const OUT = process.argv[2];
const bot = mineflayer.createBot({ host: '127.0.0.1', username: 'Kamera', version: '1.21.4' });
bot.on('error', e => console.log('ERR', e.message));
bot.on('kicked', e => console.log('KICK', e));
const shots = [
  ['lobby', 'execute in minecraft:lobby run tp Kamera 0.5 112 30 180 25'],
  ['lobby-portale', 'execute in minecraft:lobby run tp Kamera -13 104 13 -135 12'],
  ['casino', 'execute in minecraft:casino run tp Kamera 0.5 70 18.5 180 18'],
  ['casino-tische', 'execute in minecraft:casino run tp Kamera 4 70 4 130 25'],
  ['casino-bar', 'execute in minecraft:casino run tp Kamera -12 69 8 135 15'],
  ['casino-slots', 'execute in minecraft:casino run tp Kamera 0.5 67 -11 180 10'],
  ['attack-spawn', 'execute in minecraft:attack run tp Kamera ~ ~ ~'],
];
bot.once('spawn', async () => {
  rcon('gamemode spectator Kamera');
  viewer(bot, { port: 3007, firstPerson: true, viewDistance: 4 });
  const browser = await chromium.launch({ args: ['--use-gl=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await browser.newPage({ viewport: { width: 1280, height: 720 } });
  page.on('console', m => { if (m.type() === 'error') console.log('page:', m.text().slice(0, 120)); });
  await page.goto('http://localhost:3007');
  for (const [name, cmd] of shots) {
    if (name === 'attack-spawn') {
      const sp = rcon('execute in minecraft:attack run tp Kamera ~ ~ ~');
      continue;
    }
    console.log(rcon(cmd).trim());
    await sleep(9000);
    await page.screenshot({ path: `${OUT}/${name}.png` });
    console.log('shot', name);
  }
  await browser.close();
  bot.quit(); setTimeout(() => process.exit(0), 500);
});

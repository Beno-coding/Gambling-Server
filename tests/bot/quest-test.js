// Ränge & Tagesquests.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bot = mineflayer.createBot({ host: '127.0.0.1', username: 'Questbot', version: '1.21.11' });
const chat = []; bot.on('messagestr', m => chat.push(m));
bot.once('spawn', async () => {
  try {
    await sleep(2500);
    rcon('eco set Questbot 60000');
    bot.chat('/rang'); await sleep(800);
    ok(chat.some(m => m.includes('Dein Rang: [High Roller]')), 'Rang nach Kontostand (60.000 = High Roller)');
    rcon('eco set Questbot 100'); await sleep(200);
    bot.chat('/rang'); await sleep(800);
    ok(chat.some(m => m.includes('Dein Rang: [Neuling]')), 'Abstieg nach Verlust (100 = Neuling)');
    const w = await new Promise(r => { bot.once('windowOpen', r); bot.chat('/quests'); });
    const items = [11, 13, 15].map(i => w.slots[i]).filter(Boolean);
    ok(items.length === 3, 'Drei Tagesquests im Menü');
    bot.closeWindow(w);
    // Casino-Runden zählen (Slots am Automaten) -> Fortschritt bei "Runden"-Quests
    rcon('eco set Questbot 5000');
    rcon('execute in minecraft:casino run tp Questbot 3.5 65 -15.5 180 0'); await sleep(2000);
    const si = Object.values(bot.entities).find(e => e.name === 'interaction' && Math.hypot(e.position.x - 3.5, e.position.z + 17.5) < 0.8);
    for (let i = 0; i < 3 && si; i++) { bot.activateEntity(si); await sleep(3200); }
    console.log(rcon('data get entity Questbot Pos').slice(-40));
    const yml = require('fs').readFileSync(require('path').join(__dirname, '../../run/plugins/GamblingCore/quests.yml'), 'utf8');
    console.log(yml.split('\n').filter(l => l.includes('play') || l.includes('win')).join(' | ') || '(keine Casino-Quest heute – nur Menü geprüft)');
  } catch (e) { console.log('EXC', e); }
  bot.quit(); setTimeout(() => process.exit(0), 300);
});

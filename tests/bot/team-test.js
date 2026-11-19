// Teams: gründen, einladen, beitreten, Chat-Tag, Bauen auf Team-Grundstück, kein Friendly Fire.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const X = -120, Y = 100, Z = -200;
const at = c => rcon('execute in minecraft:overworld run ' + c);
(async () => {
  try {
    const a = await mk('Chefin'), b = await mk('Kumpel');
    await sleep(2000);
    a.chat('/team leave'); b.chat('/team leave'); await sleep(600);
    rcon(`execute in minecraft:overworld run tp Chefin ${X + 0.5} ${Y + 2} ${Z + 0.5}`);
    rcon(`execute in minecraft:overworld run tp Kumpel ${X + 2.5} ${Y + 2} ${Z + 0.5}`);
    await sleep(3000);
    at(`fill ${X - 4} ${Y - 1} ${Z - 4} ${X + 4} ${Y - 1} ${Z + 4} stone`);
    at(`fill ${X - 4} ${Y} ${Z - 4} ${X + 4} ${Y + 4} ${Z + 4} air`);
    rcon('gamemode survival Chefin'); rcon('gamemode survival Kumpel');
    await sleep(1500);
    a.chat('/unclaim'); await sleep(300); a.chat('/claim'); await sleep(600);
    a.chat('/team create Drachen red'); await sleep(600);
    ok(a.chatLog.some(m => m.includes('gegründet')), 'Team gegründet');
    a.chat('/team invite Kumpel'); await sleep(600);
    ok(b.chatLog.some(m => m.includes('lädt dich ins Team')), 'Einladung angekommen');
    b.chat('/team join Drachen'); await sleep(600);
    ok(a.chatLog.some(m => m.includes('Kumpel ist dem Team beigetreten')), 'Beigetreten');
    a.chat('Hallo Team'); await sleep(800);
    console.log('B sieht:', b.chatLog.slice(-2));
    // mineflayer zeigt bei signiertem Chat nur den Rohtext -> gerenderte Zeile im Server-Log prüfen
    const log = require('fs').readFileSync(require('path').join(__dirname, '../../run/server.log'), 'utf8').replace(/\x1b\[[0-9;]*m/g, '');
    ok(/\[Drachen\] Chefin . Hallo Team/.test(log), 'Chat mit Team-Tag (Server-Log)');
    b.chat('/tc geheim'); await sleep(600);
    ok(a.chatLog.some(m => m.includes('[Team Drachen] Kumpel: geheim')), 'Team-Chat');
    // Kumpel baut auf Chefins Grundstück ab
    console.log('vorher:', rcon(`execute in minecraft:overworld if block ${X + 1} ${Y - 1} ${Z} stone`));
    for (let i = 0; i < 3; i++) { try { await b.dig(b.blockAt(new Vec3(X + 1, Y - 1, Z)), true); break; } catch (e) { console.log('dig', e.message); await sleep(700); } }
    await sleep(800);
    ok(!rcon(`execute in minecraft:overworld if block ${X + 1} ${Y - 1} ${Z} stone`).includes('passed'), 'Teammitglied darf auf Team-Grundstück bauen');
    // Friendly Fire
    const before = rcon('data get entity Kumpel Health');
    const ent = b.players['Chefin'] && a.entity; // A greift B an
    const target = a.players['Kumpel']?.entity;
    if (target) { a.attack(target); await sleep(600); a.attack(target); await sleep(800); }
    const after = rcon('data get entity Kumpel Health');
    console.log(before.split(':').pop(), '->', after.split(':').pop());
    ok(!!target && before.split(':').pop() === after.split(':').pop(), 'Kein Friendly Fire');
    a.chat('/team leave'); b.chat('/team leave'); await sleep(500);
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

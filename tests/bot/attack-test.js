// Gambling-Attack: Grundstücke (/claim, /trust) und Kisten-Shops.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const X = -150, Y = 100, Z = -253;
const at = (cmd) => rcon('execute in minecraft:overworld run ' + cmd);
(async () => {
  try {
    const a = await mk('Erbauer'), b = await mk('Nachbar');
    await sleep(2000);
    // erst hinteleportieren (Chunks laden), dann die Testfläche bauen
    rcon(`execute in minecraft:overworld run tp Erbauer ${X + 0.5} ${Y + 3} ${Z + 0.5}`);
    rcon(`execute in minecraft:overworld run tp Nachbar ${X + 2.5} ${Y + 3} ${Z + 0.5}`);
    await sleep(3000);
    console.log(at(`fill ${X - 8} ${Y - 1} ${Z - 8} ${X + 8} ${Y - 1} ${Z + 8} stone`));
    at(`fill ${X - 8} ${Y} ${Z - 8} ${X + 8} ${Y + 6} ${Z + 8} air`);
    for (const n of ['Erbauer', 'Nachbar']) rcon('gamemode survival ' + n);
    await sleep(2500);
    a.chat('/unclaim'); await sleep(500);
    a.chat('/claim'); await sleep(800);
    console.log('A-Chat:', a.chatLog.slice(-3).join(' | '), '| pos', a.entity.position);
    ok(a.chatLog.some(m => m.includes('Grundstück gesichert')), 'Claim gesichert');
    // Nachbar versucht abzubauen
    const target = b.blockAt(new Vec3(X + 1, Y - 1, Z));
    try { await b.dig(target, true); } catch (e) {}
    await sleep(800);
    ok(rcon(`execute in minecraft:overworld if block ${X + 1} ${Y - 1} ${Z} stone`).includes('passed'), 'Fremder kann nicht abbauen');
    a.chat('/trust Nachbar'); await sleep(800);
    try { await b.dig(b.blockAt(new Vec3(X + 1, Y - 1, Z)), true); } catch (e) { console.log('dig', e.message); }
    await sleep(800);
    ok(!rcon(`execute in minecraft:overworld if block ${X + 1} ${Y - 1} ${Z} stone`).includes('passed'), 'Nach /trust darf er abbauen');
    a.chat('/untrust Nachbar'); await sleep(500);

    // Shop
    at(`setblock ${X} ${Y} ${Z - 2} chest`);
    at(`item replace block ${X} ${Y} ${Z - 2} container.0 with diamond 32`);
    rcon('give Erbauer diamond 1'); rcon('give Erbauer oak_sign 1');
    await sleep(1000);
    at(`setblock ${X} ${Y} ${Z - 1} oak_wall_sign[facing=south]`);
    await sleep(800);
    await a.equip(a.inventory.items().find(i => i.name === 'diamond'), 'hand');
    const sb = a.blockAt(new Vec3(X, Y, Z - 1));
    console.log('Schild:', sb && sb.name);
    const opened = new Promise(r => a._client.once('open_sign_entity', r));
    await a.activateBlock(sb);
    await Promise.race([opened, sleep(2000)]);
    a.updateSign(sb, '[Shop]\nVerkauf 16\n500\n');
    await sleep(1500);
    ok(a.chatLog.some(m => m.includes('Shop erstellt')), 'Shop erstellt');
    rcon('eco set Nachbar 2000'); rcon('eco set Erbauer 1000');
    const diaBefore = b.inventory.items().filter(i => i.name === 'diamond').reduce((s, i) => s + i.count, 0);
    await b.activateBlock(b.blockAt(new Vec3(X, Y, Z - 1))); await sleep(1000);
    const dia = b.inventory.items().filter(i => i.name === 'diamond').reduce((s, i) => s + i.count, 0);
    ok(dia - diaBefore === 16, 'Kunde hat 16 Diamanten mehr (' + diaBefore + ' -> ' + dia + ')');
    ok(bal('Nachbar') === 1500 && bal('Erbauer') === 1500, 'Geld geflossen: Kunde ' + bal('Nachbar') + ', Besitzer ' + bal('Erbauer'));
    // Kunde darf Kiste nicht öffnen
    const w = await Promise.race([new Promise(r => b.once('windowOpen', r)), sleep(1500).then(() => null), b.activateBlock(b.blockAt(new Vec3(X, Y, Z - 2))).then(() => sleep(1500)).then(() => null)]);
    ok(!w || !b.currentWindow, 'Shop-Kiste für Fremde gesperrt');
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

// Gunfight: Warteraum, Agent festlegen (pro Team einzigartig), Map-Abstimmung, /start, Fähigkeiten, Ultimate.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const gui = (bot, slot) => new Promise(r => { bot.once('windowOpen', r); bot.setQuickBarSlot(slot); setTimeout(() => bot.activateItem(), 200); });
(async () => {
  for (let i = 0; i < 40; i++) { try { rcon('list'); break; } catch (e) { await sleep(1000); } }
  const restore = require('./cfg')(rcon, 'gunfight', { 'rounds-to-win': 1, 'buy-seconds': 4 });
  try {
    const a = await mk('Agenta'), b = await mk('Agentb');
    await sleep(2000);
    // Navigator -> Warteraum
    a.chat('/gf join rot'); await sleep(1500); b.chat('/gf join rot'); await sleep(1500);
    ok(Math.abs(a.entity.position.z - 160.5) < 12, 'Gunfight-Warteraum (z=' + a.entity.position.z.toFixed(0) + ')');
    ok(a.inventory.slots[36]?.name === 'red_wool' && a.inventory.slots[38]?.name === 'nether_star' && a.inventory.slots[44]?.name === 'barrier', 'Warteraum-Hotbar: Team, Agent, Map, Verlassen');
    await sleep(4000);
    ok(!a.chatLog.some(m => m.includes('GUNFIGHT')), 'Kein automatischer Start (wartet auf /start)');
    // Agent festlegen: A nimmt Nebel, B darf Nebel nicht mehr nehmen
    let w = await gui(a, 2); await a.clickWindow(10, 0, 0); await sleep(400); await a.clickWindow(31, 0, 0); await sleep(600);
    ok(b.chatLog.some(m => m.includes('Agenta') && m.includes('Nebel') && m.includes('festgelegt')), 'Agent Nebel festgelegt (Meldung an alle)');
    w = await gui(b, 2);
    await b.clickWindow(11, 0, 0); await sleep(400); await b.clickWindow(31, 0, 0); await sleep(600);
    ok(a.chatLog.some(m => m.includes('Agentb') && m.includes('Funke')), 'Agent Funke festgelegt');
    // Map abstimmen: Tempel
    for (const bot of [a, b]) { w = await gui(bot, 4); await bot.clickWindow(15, 0, 0); await sleep(400); bot.closeWindow(bot.currentWindow); await sleep(300); }
    // /start (Admin)
    rcon('op Agenta'); a.chat('/start'); await sleep(600); rcon('deop Agenta');
    for (let i = 0; i < 10 && !a.chatLog.some(m => m.includes('GUNFIGHT')); i++) await sleep(500);
    ok(a.chatLog.some(m => m.includes('GUNFIGHT') && m.includes('Tempel')), 'Start mit /start auf der gewählten Map Tempel');
    ok(a.chatLog.some(m => m.includes('Dein Agent') && m.includes('Nebel')) && b.chatLog.some(m => m.includes('Dein Agent') && m.includes('Funke')), 'Festgelegte Agenten im Match');
    ok(/passed/.test(rcon('execute in minecraft:gunfight if block 34 64 -15 #minecraft:sand') || 'x') || /passed/.test(rcon('execute in minecraft:gunfight if block 34 64 -15 smooth_sandstone')) || /passed/.test(rcon('execute in minecraft:gunfight if block 34 64 -15 chiseled_sandstone')), 'Tempel: Bomben-Platz C gebaut');
    ok(a.inventory.slots[40]?.name === 'firework_star' && a.inventory.slots[42]?.name === 'black_candle', 'Nebel: Fernnebel (Slot 5) und Ultimate (Slot 7)');
    await sleep(4500); // Kaufphase
    // Ultimate noch nicht bereit
    a.setQuickBarSlot(6); await sleep(300); a.activateItem(); await sleep(400); a.deactivateItem();
    // Fernnebel
    a.setQuickBarSlot(4); await sleep(300); a.activateItem(); await sleep(400); a.deactivateItem(); await sleep(500);
    ok(a.inventory.slots[40]?.count === 1, 'Fernnebel eingesetzt (1 von 2 Ladungen übrig)');
    // Funke: Schub
    let vel = null;
    b._client.on('entity_velocity', d => { if (d.entityId === b.entity.id) vel = d.velocity; });
    b.setQuickBarSlot(4); await sleep(300); b.activateItem(); await sleep(700); b.deactivateItem();
    const sp = vel ? Math.hypot(vel.x, vel.z) : 0;
    ok(sp > 1.5, 'Funke: Schub schleudert nach vorne (Tempo ' + sp.toFixed(2) + ')');
    a.chat('/gf stats'); await sleep(500);
    rcon('op Agenta'); a.chat('/gf stop'); await sleep(300); rcon('deop Agenta');
    await sleep(9000);
    ok(/wool/.test(a.inventory.slots[36]?.name || ''), 'Nach dem Match zurück im Warteraum');
    a.chat('/gf leave'); b.chat('/gf leave'); await sleep(1500);
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  restore();
  setTimeout(() => process.exit(0), 500);
})();

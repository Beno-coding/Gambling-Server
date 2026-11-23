// Gunfight-Extras: Namen versteckt, Schleichen ohne kleiner werden, Schritte, Waffe fallen lassen/aufheben,
// Entschärfer-Set, Kill-Belohnung je Waffe, Tabelle, Callouts, Sprenggranate, Deathmatch.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const count = sel => Number((rcon('execute in minecraft:gunfight if entity ' + sel).match(/Count: (\d+)/) || [0, 0])[1]);
const drop = b => b._client.write('block_dig', { status: 4, location: { x: 0, y: 0, z: 0 }, face: 0, sequence: 0 });
(async () => {
  for (let i = 0; i < 40; i++) { try { rcon('list'); break; } catch (e) { await sleep(1000); } }
  let restore = require('./cfg')(rcon, 'gunfight', { 'rounds-to-win': 1, 'buy-seconds': 12 });
  try {
    const a = await mk('Csa'), b = await mk('Csb');
    await sleep(2000);
    a.chat('/gf join rot'); b.chat('/gf join blau'); await sleep(500);
    a.chat('/gf vote Oase'); b.chat('/gf vote Oase'); await sleep(300);
    rcon('op Csa'); a.chat('/gf start'); await sleep(300); rcon('deop Csa');
    await sleep(2500);
    // Namen: Gegner sehen sie nicht
    const t = a.teams && a.teams['gf_BLAU'];
    ok(t && /hide_?for_?other_?teams/i.test(JSON.stringify(t.nameTagVisibility ?? t)), 'Namen für Gegner versteckt (' + (t && t.nameTagVisibility) + ')');
    // Kaufphase: A kauft Revolver (800), B das Entschärfer-Set (400)
    const buy = async (bot, slot) => { bot.setQuickBarSlot(8); await sleep(200); await new Promise(r => { bot.once('windowOpen', r); bot.activateItem(); }); await bot.clickWindow(slot, 0, 0); await sleep(600); bot.closeWindow(bot.currentWindow); await sleep(300); };
    await buy(a, 10); await buy(b, 21);
    ok(a.inventory.slots[37]?.name === 'golden_hoe', 'Revolver gekauft');
    b.chat('/gf stats'); await sleep(600);
    ok(b.chatLog.some(m => m.includes('Csb') && m.includes('400 Credits')), 'Entschärfer-Set gekauft (400 Credits übrig)');
    // Waffe fallen lassen (Shift+Q) und vom anderen aufheben lassen
    a.setQuickBarSlot(1); await sleep(300);
    a.setControlState('sneak', true); await sleep(200); drop(a); await sleep(600); a.setControlState('sneak', false);
    ok(a.inventory.slots[37]?.name === 'iron_hoe' && count('@e[type=item,tag=gf_drop]') === 1, 'Shift+Q: Revolver fallen gelassen, Pistole zurück');
    rcon('execute in minecraft:gunfight as Csb run tp @s @e[type=item,tag=gf_drop,limit=1]'); await sleep(1500);
    ok(b.inventory.slots[37]?.name === 'golden_hoe', 'Gegner/Teamkollege hebt den Revolver auf');
    // Schleichen macht nicht kleiner, Schritte hörbar
    await sleep(9000); // Kaufphase vorbei
    rcon('execute in minecraft:gunfight run tp Csa -0.5 65 -1.5 180 0'); rcon('execute in minecraft:gunfight run tp Csb -0.5 65 -6.5 0 0'); await sleep(1000);
    b.setControlState('sneak', true); await sleep(800);
    const ent = a.players['Csb']?.entity;
    const meta = JSON.stringify(ent?.metadata || {});
    ok(!!ent && !/crouching/i.test(meta) && ent.metadata?.[6] !== 5, 'Schleichen: Gegner bleibt aufrecht (keine Duck-Pose übertragen)');
    let steps = 0;
    a._client.on('sound_effect', d => { steps++; });
    b.setControlState('forward', true); await sleep(1500); b.setControlState('forward', false);
    const sneakSteps = steps; steps = 0;
    b.setControlState('sneak', false); await b.look(Math.PI, 0);
    b.setControlState('forward', true); await sleep(1500); b.setControlState('forward', false);
    ok(steps >= 2 && sneakSteps < steps, 'Schritte hörbar beim Laufen (' + steps + '), leise beim Schleichen (' + sneakSteps + ')');
    // B erschießt A mit dem Revolver -> +300, Callout, Rundensieg
    rcon('execute in minecraft:gunfight run tp Csa -0.5 65 -1.5 180 0'); rcon('execute in minecraft:gunfight run tp Csb -0.5 65 -6.5 0 0'); await sleep(1200);
    b.setQuickBarSlot(1); await sleep(1300);
    for (let i = 0; i < 8 && !b.chatLog.some(m => m.includes('[Revolver]')); i++) { await b.lookAt(a.entity.position.offset(0, 1.1, 0), true); b.activateItem(); await sleep(120); b.deactivateItem(); await sleep(500); }
    ok(b.chatLog.some(m => m.includes('[Revolver]') && m.includes('Csa')), 'Kill mit aufgehobenem Revolver');
    ok(a.chatLog.some(m => m.includes('ist gefallen bei') && m.includes('Markt')), 'Callout an das Team: "gefallen bei Markt"');
    b.chat('/gf stats'); await sleep(600);
    ok(b.chatLog.some(m => m.includes('Csb') && m.includes('700 Credits') && m.includes('1/0/0')), 'Kill-Belohnung Revolver +300 und Tabelle (K/A/T)');
    ok(a.chatLog.some(m => m.includes('MVP der Runde') && m.includes('Csb')), 'MVP der Runde');
    for (let i = 0; i < 20 && !a.chatLog.some(m => m.includes('Gunfight:')); i++) await sleep(500);
    await sleep(9000);
    // Schockpfeil (Agent Echo) im Testmodus auf eine Ziel-Puppe
    a.chat('/gf leave'); b.chat('/gf leave'); await sleep(1500);
    const pickAgent = async (bot, slot) => { const w = await new Promise(r => { bot.once('windowOpen', r); bot.chat('/gf agent'); }); await bot.clickWindow(slot, 0, 0); await sleep(500); await bot.clickWindow(31, 0, 0); await sleep(500); };
    await pickAgent(a, 12);
    a.chat('/gf test Oase'); await sleep(2500);
    ok(a.inventory.slots[39]?.name === 'prismarine_shard', 'Agent Echo mit Schockpfeil');
    rcon('execute in minecraft:gunfight as Csa at @s run tp @s @e[tag=gf_dummy,sort=nearest,limit=1]'); await sleep(300);
    const d = Object.values(a.entities).filter(e => e.name === 'armor_stand').sort((x, y) => x.position.distanceTo(a.entity.position) - y.position.distanceTo(a.entity.position))[0];
    rcon(`execute in minecraft:gunfight run tp Csa ${d.position.x} ${d.position.y} ${d.position.z + 3}`); await sleep(800);
    await a.lookAt(d.position.offset(0, 0.2, 0), true);
    a.setQuickBarSlot(3); await sleep(300);
    const before = count('@e[tag=gf_dummy]');
    a.activateItem(); await sleep(2500);
    const name = rcon('execute as Csa at @s run data get entity @e[tag=gf_dummy,sort=nearest,limit=1] CustomName');
    ok(count('@e[tag=gf_dummy]') < before || !/Ziel", "?100|\b100\b/.test(name.replace(/.*=>/, '')), 'Schockpfeil verletzt die Puppe');
    a.chat('/gf stop'); await sleep(3000);
    // Deathmatch: 1 Kill zum Sieg
    restore();
    restore = require('./cfg')(rcon, 'gunfight', { 'dm-kills': 1 });
    a.chat('/gf dm'); await sleep(300); b.chat('/gf dm'); await sleep(500);
    a.chat('/gf vote Oase'); b.chat('/gf vote Oase'); await sleep(300);
    rcon('op Csa'); a.chat('/gf start'); await sleep(300); rcon('deop Csa');
    await sleep(2500);
    ok(a.chatLog.some(m => m.includes('DEATHMATCH')), 'Deathmatch gestartet');
    ok(a.inventory.slots[36]?.name === 'diamond_hoe', 'Deathmatch: Sturmgewehr direkt dabei');
    const t2 = a.teams && (a.teams['gf_BLAU'] || a.teams['gf_ROT']);
    ok(t2 && /never/.test(JSON.stringify(t2.nameTagVisibility ?? t2)), 'Deathmatch: Namen für alle versteckt');
    rcon('execute in minecraft:gunfight run tp Csa -0.5 65 -1.5 180 0'); rcon('execute in minecraft:gunfight run tp Csb -0.5 65 -6.5 0 0'); await sleep(2500);
    a.setQuickBarSlot(0); await sleep(1200);
    for (let i = 0; i < 6 && !a.chatLog.some(m => m.includes('Deathmatch-Ergebnis')); i++) { await a.lookAt(b.entity.position.offset(0, 1.5, 0), true); a.activateItem(); await sleep(500); a.deactivateItem(); await sleep(300); }
    await sleep(800);
    ok(a.chatLog.some(m => m.includes('Deathmatch-Ergebnis') && m.includes('Csa')), 'Deathmatch: Sieg nach 1 Kill');
    await sleep(9000);
    ok(/wool/.test(a.inventory.slots[36]?.name || ''), 'Nach dem Deathmatch zurück im Warteraum');
    a.chat('/gf leave'); b.chat('/gf leave'); await sleep(1500);
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  restore();
  setTimeout(() => process.exit(0), 500);
})();

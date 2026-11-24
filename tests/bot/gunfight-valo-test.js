// Gunfight: Flash je nach Blickwinkel, Wallbang (sichtbar, kein Kopfschuss-Instakill), Rauchwolke, Entschärfen hörbar ohne Prozent.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
const count = sel => Number((rcon('execute in minecraft:gunfight if entity ' + sel).match(/Count: (\d+)/) || [0, 0])[1]);
const blind = n => { const m = rcon(`data get entity ${n} active_effects`).match(/id: "minecraft:blindness"[^}]*duration: (\d+)|duration: (\d+)[^}]*id: "minecraft:blindness"/); return m ? Number(m[1] || m[2]) : 0; };
const hp = n => Number(rcon(`data get entity ${n} Health`).split(':').pop().replace('f', ''));
const pickAgent = async (bot, slot) => { await new Promise(r => { bot.once('windowOpen', r); bot.chat('/gf agent'); }); await bot.clickWindow(slot, 0, 0); await sleep(400); await bot.clickWindow(31, 0, 0); await sleep(500); };
(async () => {
  for (let i = 0; i < 40; i++) { try { rcon('list'); break; } catch (e) { await sleep(1000); } }
  let restore = () => {};
  try {
    const a = await mk('Valoa'), b = await mk('Valob');
    await sleep(2000);
    // --- Flash im Testmodus (Funke)
    await pickAgent(a, 11);
    a.chat('/gf test Oase'); await sleep(2500);
    rcon('execute in minecraft:gunfight run tp Valoa -0.5 65 3.5 180 0'); await sleep(800); // Markt, Blick nach Norden
    await a.look(0, 0, true);
    a.setQuickBarSlot(3); await sleep(300); a.activateItem(); await sleep(60); a.deactivateItem();
    await sleep(900);
    const full = blind('Valoa');
    await sleep(4500);
    a.activateItem(); await sleep(60); a.deactivateItem(); await sleep(150);
    await a.look(Math.PI, 0, true); // sofort wegdrehen
    let away = 0;
    for (let i = 0; i < 16; i++) { await sleep(80); away = Math.max(away, blind('Valoa')); }
    ok(full >= 55, 'Flash voll angeschaut: lange geblendet (' + (full / 20).toFixed(1) + ' s Restdauer)');
    ok(away > 0 && away < 20, 'Flash weggedreht: nur kurz (' + (away / 20).toFixed(1) + ' s)');
    a.chat('/gf stop'); await sleep(2500);
    // --- Nebel: Rauchwolke im Testmodus
    a.chat('/gf leave'); await sleep(1000);
    await pickAgent(a, 10);
    a.chat('/gf test Oase'); await sleep(2500);
    rcon('execute in minecraft:gunfight run tp Valoa -0.5 65 3.5 180 0'); await sleep(800);
    await a.look(0, -0.15, true);
    a.setQuickBarSlot(4); await sleep(300); a.activateItem(); await sleep(60); a.deactivateItem(); await sleep(800);
    ok(count('@e[type=text_display,tag=gf_smoke]') >= 3, 'Fernnebel: dichte Rauchwolke (' + count('@e[type=text_display,tag=gf_smoke]') + ' Teile)');
    ok(a.inventory.slots[40]?.count === 1, 'Nebel hat 2 Fernnebel-Ladungen (eine übrig)');
    a.chat('/gf stop'); await sleep(2500);
    a.chat('/gf leave'); await sleep(1000);
    // --- Match: Wallbang + Entschärfen
    restore = require('./cfg')(rcon, 'gunfight', { 'rounds-to-win': 1, 'buy-seconds': 3 });
    a.chat('/gf join rot'); b.chat('/gf join blau'); await sleep(600);
    a.chat('/gf vote Oase'); b.chat('/gf vote Oase'); await sleep(300);
    rcon('op Valoa'); a.chat('/start'); await sleep(300); rcon('deop Valoa');
    await sleep(5000);
    // Kiste im Markt bei x -6..-5, z -9..-8 (2 hoch). B dahinter, A davor.
    rcon('execute in minecraft:gunfight run tp Valob -5 65 -11.5 0 0'); rcon('execute in minecraft:gunfight run tp Valoa -5 65 -4.5 180 0'); await sleep(1500);
    const decals0 = count('@e[type=text_display,tag=gf_decal]');
    const h0 = hp('Valob');
    await a.lookAt(b.entity.position.offset(0, 1.65, 0), true);
    a.setQuickBarSlot(1); await sleep(1200);
    a.activateItem(); await sleep(100); a.deactivateItem(); await sleep(400);
    const h1 = hp('Valob');
    ok(h1 < h0 && h1 > 0, 'Wallbang durch die Kiste trifft, aber kein Instakill (' + ((h0 - h1) * 5).toFixed(0) + ' Schaden)');
    ok((h0 - h1) * 5 <= 20, 'Wallbang-Kopftreffer stark reduziert (Pistole: max ~16 statt 78)');
    ok(count('@e[type=text_display,tag=gf_decal]') >= decals0 + 2, 'Ein- und Austrittsloch sichtbar');
    // Bombe legen (A ist Angreifer) und B entschärft kurz (Fake)
    rcon('execute in minecraft:gunfight run tp Valoa -38.5 65 -17.5'); await sleep(800);
    await a.equip(a.inventory.items().find(i => i.name === 'tnt'), 'hand');
    a.setControlState('sneak', true); await sleep(4800); a.setControlState('sneak', false); await sleep(500);
    ok(b.chatLog.some(m => m.includes('BOMBE GELEGT')), 'Bombe gelegt');
    let sounds = 0;
    a._client.on('sound_effect', () => sounds++);
    rcon('execute in minecraft:gunfight run tp Valoa -30.5 65 -17.5'); rcon('execute in minecraft:gunfight run tp Valob -37.5 65 -16.5'); await sleep(800);
    b.setControlState('sneak', true); await sleep(2000); b.setControlState('sneak', false); await sleep(400);
    ok(sounds >= 2, 'Entschärfen ist hörbar (' + sounds + ' Sounds)');
    const holo = rcon('execute in minecraft:gunfight run data get entity @e[type=text_display,tag=gf_spikeholo,limit=1] text');
    ok(!/Entsch|%/.test(holo), 'Kein Entschärf-Fortschritt am Bomben-Hologramm (Fake möglich)');
    rcon('op Valoa'); a.chat('/gf stop'); await sleep(300); rcon('deop Valoa'); await sleep(9000);
    a.chat('/gf leave'); b.chat('/gf leave'); await sleep(1500);
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  restore();
  setTimeout(() => process.exit(0), 500);
})();

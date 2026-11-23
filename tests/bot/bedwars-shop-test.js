// Bedwars Testmodus: Shop-Kategorien, Stufen-Werkzeuge, Rüstung, Team-Verbesserungen, Fallen, Turm-Kit, Eisenwächter, Bett, Stop.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const count = sel => Number((rcon('execute in minecraft:bedwars if entity ' + sel).match(/Count: (\d+)/) || [0, 0])[1]);
const N = 'Bettenbauer';
(async () => {
  try {
    const a = await new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: N, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
    await sleep(2000);
    a.chat('/bw test'); await sleep(3000);
    rcon(`give ${N} iron_ingot 30`); await sleep(500);
    ok(a.chatLog.some(m => m.includes('Bedwars-Testmodus')), 'Testmodus gestartet');
    ok(count('@e[type=villager,tag=bw_shop]') === 2 && count('@e[type=villager,tag=bw_upgrades]') === 2, 'Pro Insel Item-Shop + Team-Verbesserungen');
    ok(count('@e[type=item_display]') >= 4, 'Drehende Generator-Blöcke');
    const has = n => a.inventory.items().filter(i => i.name === n).reduce((s, i) => s + i.count, 0);
    ok(has('iron_ingot') >= 64 + 30 && has('diamond') === 12, 'Startkapital im Testmodus');
    const near = () => Object.values(a.entities).filter(e => e.name === 'villager').sort((x, y) => x.position.distanceTo(a.entity.position) - y.position.distanceTo(a.entity.position))[0];
    const openAt = async tag => {
      rcon(`execute as ${N} at @s run tp @s @e[tag=${tag},sort=nearest,limit=1]`); await sleep(600);
      rcon(`execute as ${N} at @s run tp @s ~ ~ ~1`); await sleep(600);
      return await new Promise(r => { a.once('windowOpen', r); a.activateEntity(near()); });
    };
    let win = await openAt('bw_shop');
    ok(win.slots[0]?.name === 'nether_star' && win.slots[7]?.name === 'tnt', 'Shop mit Kategorie-Reiter');
    await a.clickWindow(19, 0, 0); await sleep(500);   // Wolle
    await a.clickWindow(20, 0, 0); await sleep(500);   // Steinschwert
    await a.clickWindow(21, 0, 0); await sleep(500);   // Kettenrüstung
    await a.clickWindow(22, 0, 0); await sleep(500);   // Holzspitzhacke
    await a.clickWindow(22, 0, 0); await sleep(500);   // -> Eisenspitzhacke
    ok(has('red_wool') === 16, 'Wolle in Teamfarbe');
    ok(has('stone_sword') === 1 && has('wooden_sword') === 0, 'Steinschwert ersetzt Holzschwert');
    ok(a.inventory.slots[7]?.name === 'chainmail_leggings', 'Kettenrüstung angelegt');
    ok(has('iron_pickaxe') === 1 && has('wooden_pickaxe') === 0, 'Spitzhacke stufenweise (Holz -> Eisen)');
    // Extras-Seite: Turm-Kit
    await a.clickWindow(7, 0, 0); await sleep(700);
    win = a.currentWindow;
    ok(win.slots[28]?.name === 'chest', 'Extras-Seite mit Turm-Kit');
    await a.clickWindow(28, 0, 0); await sleep(1200);
    a.closeWindow(a.currentWindow); await sleep(500);
    ok(has('chest') === 1, 'Turm-Kit gekauft');
    // Team-Verbesserungen
    win = await openAt('bw_upgrades');
    await a.clickWindow(10, 0, 0); await sleep(500);   // Schärfe (4)
    await a.clickWindow(13, 0, 0); await sleep(500);   // Schmiede I (2)
    await a.clickWindow(28, 0, 0); await sleep(500);   // Blendfalle (1)
    await a.clickWindow(29, 0, 0); await sleep(500);   // Konterfalle (2)
    win = a.currentWindow;
    ok(win && win.slots[39]?.name === 'tripwire_hook' && win.slots[40]?.name === 'feather', 'Fallen-Warteschlange (2 Fallen)');
    a.closeWindow(win); await sleep(1500);
    ok(has('diamond') === 12 - 4 - 2 - 1 - 2, 'Diamanten bezahlt (übrig ' + has('diamond') + ')');
    const inv = rcon(`data get entity ${N} Inventory[{id:"minecraft:stone_sword"}].components."minecraft:enchantments"`);
    if (!/sharpness/.test(inv)) console.log('INVDATA', inv.slice(0, 600));
    ok(/stone_sword[^}]*\}[^}]*sharpness|sharpness[^\]]*\][^\]]*stone_sword|"minecraft:sharpness"|minecraft:sharpness/.test(inv), 'Schärfe auf dem Schwert');
    ok(a.chatLog.some(m => m.includes('Scharfe Klingen')), 'Team-Meldung zur Verbesserung');
    // Turm-Kit auf der eigenen Insel benutzen
    rcon(`execute as ${N} at @s run tp @s @e[tag=bw_shop,sort=nearest,limit=1]`); await sleep(300);
    rcon(`execute as ${N} at @s run tp @s ~ ~ ~2`); await sleep(800);
    const chest = a.inventory.items().find(i => i.name === 'chest');
    await a.equip(chest, 'hand'); await sleep(300);
    const ground = a.blockAt(a.entity.position.offset(0, -1, 0));
    const blocksBefore = a.findBlocks({ matching: b => b.name === 'red_wool', maxDistance: 8, count: 200 }).length;
    await a.activateBlock(ground).catch(() => {}); await sleep(2500);
    const blocksAfter = a.findBlocks({ matching: b => b.name === 'red_wool', maxDistance: 8, count: 200 }).length;
    ok(blocksAfter - blocksBefore > 40 && a.findBlocks({ matching: b => b.name === 'ladder', maxDistance: 6, count: 10 }).length >= 5, 'Turm-Kit baut Turm mit Leiter (' + (blocksAfter - blocksBefore) + ' Wolle)');
    // Eisenwächter
    rcon(`give ${N} iron_ingot 128`); await sleep(500);
    win = await openAt('bw_shop');
    await a.clickWindow(7, 0, 0); await sleep(600);
    await a.clickWindow(29, 0, 0); await sleep(500);
    a.closeWindow(a.currentWindow); await sleep(300);
    const egg = a.inventory.items().find(i => i.name === 'iron_golem_spawn_egg');
    ok(!!egg, 'Eisenwächter gekauft');
    rcon(`execute as ${N} at @s run tp @s ~ ~ ~2`); await sleep(500);
    await a.equip(egg, 'hand'); await sleep(300);
    await a.activateBlock(a.blockAt(a.entity.position.offset(0, -1, 0))).catch(() => {}); await sleep(1500);
    ok(count('@e[type=iron_golem,tag=bw_mob]') === 1, 'Eisenwächter erscheint');
    // Gegnerisches Bett abbauen
    rcon(`execute in minecraft:bedwars as ${N} run tp @s @e[tag=bw_upgrades,sort=furthest,limit=1]`); await sleep(1500);
    const bed = a.findBlock({ matching: b => b.name === 'blue_bed', maxDistance: 12 });
    ok(!!bed, 'Blaues Bett gefunden');
    rcon(`execute in minecraft:bedwars run tp ${N} ${bed.position.x + 0.5} ${bed.position.y} ${bed.position.z + 1.5}`); await sleep(1200);
    a.setQuickBarSlot(8); await sleep(200);
    try { await a.dig(a.blockAt(bed.position), true); } catch (e) { console.log('dig', e.message); }
    await sleep(800);
    ok(a.chatLog.some(m => m.includes('BETT ZERSTÖRT') && m.includes('Blau')), 'Gegnerisches Bett zerstört');
    a.chat('/bw stop'); await sleep(4000);
    ok(a.chatLog.some(m => m.includes('Testmodus beendet')) && a.inventory.slots[36]?.name === 'compass', 'Testmodus beendet, zurück in der Lobby');
    ok(count('@e[type=villager,tag=bw_shop]') === 0, 'Arena aufgeräumt');
    a.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

// Gunfight-Testmodus: Map, Kaufmenü, Schießen auf Ziel-Puppen, Bombe legen, Teleporter, Stop.
const mineflayer = require('mineflayer');
const { Vec3 } = require('vec3');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const count = sel => Number((rcon('execute in minecraft:gunfight if entity ' + sel).match(/Count: (\d+)/) || [0, 0])[1]);
const N = 'Schuetze';
(async () => {
  try {
    const a = await new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: N, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
    await sleep(2000);
    a.chat('/gf test Oase'); await sleep(2500);
    ok(a.chatLog.some(m => m.includes('Gunfight-Testmodus')), 'Testmodus gestartet');
    const dummies = count('@e[tag=gf_dummy]');
    ok(dummies >= 6, 'Ziel-Puppen auf der Map: ' + dummies);
    ok(a.inventory.slots[37]?.name === 'iron_hoe' && a.inventory.slots[38]?.name === 'iron_sword', 'Start: Pistole + Karambit');
    ok(/gc_gun_pistol/.test(rcon(`data get entity ${N} Inventory[{Slot:1b}].components."minecraft:custom_model_data"`)) && /gc_gun_karambit/.test(rcon(`data get entity ${N} Inventory[{Slot:2b}].components."minecraft:custom_model_data"`)), 'Waffen-Modelle gesetzt (Pistole, Karambit)');
    ok(a.inventory.items().some(i => i.name === 'tnt'), 'Bombe bekommen (Angreifer)');
    // Kaufmenü: Sturmgewehr + schwerer Schild + Rauch
    a.setQuickBarSlot(8); await sleep(300);
    const win = await new Promise(r => { a.once('windowOpen', r); a.activateItem(); });
    ok(/Kaufmenü/.test(JSON.stringify(win.title)), 'Kaufmenü geöffnet');
    await a.clickWindow(13, 0, 0); await sleep(700);
    await a.clickWindow(20, 0, 0); await sleep(700);
    a.closeWindow(a.currentWindow); await sleep(500);
    ok(a.inventory.slots[36]?.name === 'diamond_hoe' && /Sturmgewehr/.test(JSON.stringify(a.inventory.slots[36]?.customName ?? a.inventory.slots[36]?.nbt ?? a.inventory.slots[36])) || /Sturmgewehr/.test(rcon(`data get entity ${N} Inventory[{Slot:0b}]`)), 'Sturmgewehr gekauft (Slot 1)');
    ok(/Absorption|absorption/i.test(rcon(`data get entity ${N} AbsorptionAmount`)) && /10\.0/.test(rcon(`data get entity ${N} AbsorptionAmount`)), 'Schwerer Schild (50) aktiv: ' + rcon(`data get entity ${N} AbsorptionAmount`));
    ok(!!a.inventory.slots[39] && !!a.inventory.slots[40] && !!a.inventory.slots[42], 'Agenten-Fähigkeiten in Slot 4, 5 und 7');
    // Auf eine Puppe schießen (Puppe im Markt bei Zelle 19/13)
    rcon(`execute in minecraft:gunfight run tp ${N} @e[tag=gf_dummy,sort=nearest,limit=1]`); await sleep(300);
    const d = Object.values(a.entities).filter(e => e.name === 'armor_stand').sort((x, y) => x.position.distanceTo(a.entity.position) - y.position.distanceTo(a.entity.position))[0];
    rcon(`execute in minecraft:gunfight run tp ${N} ${d.position.x} ${d.position.y} ${d.position.z + 6}`); await sleep(800);
    await a.lookAt(d.position.offset(0, 1.1, 0), true); await sleep(300);
    a.setQuickBarSlot(0); await sleep(300);
    const pitch0 = a.entity.pitch;
    const before = count('@e[tag=gf_dummy]');
    await sleep(1100); // Ziehzeit des Gewehrs (1 s)
    const swap = () => a._client.write('block_dig', { status: 6, location: { x: 0, y: 0, z: 0 }, face: 0, sequence: 0 });
    swap(); await sleep(400);
    ok(/slowness/.test(rcon(`data get entity ${N} active_effects`)), 'F = Zoomen an');
    swap(); await sleep(400);
    ok(!/slowness/.test(rcon(`data get entity ${N} active_effects`)), 'F nochmal = Zoomen aus');
    let maxPitch = pitch0, rotUp = 0, rotDown = 0, rotPos = 0;
    a._client.on('player_rotation', d => { if (d.relativePitch) { if (d.pitch < 0) rotUp += d.pitch; else rotDown += d.pitch; } });
    a._client.on('position', () => rotPos++);
    a.activateItem();
    for (let i = 0; i < 7; i++) { await sleep(100); maxPitch = Math.max(maxPitch, a.entity.pitch); }
    a.deactivateItem(); await sleep(300);
    ok(maxPitch - pitch0 > 0.02, 'Rückstoß hebt die Kamera (' + ((maxPitch - pitch0) * 180 / Math.PI).toFixed(1) + '°)');
    await sleep(1200);
    ok(rotUp < -1 && Math.abs(rotUp + rotDown) < 0.01, 'Rückstoß relativ (hoch ' + rotUp.toFixed(1) + '°, zurück ' + rotDown.toFixed(1) + '°)');
    ok(rotPos === 0, 'Kein Positions-Reset beim Schießen (kein Maus-Ruckeln)');
    const name = rcon(`execute as ${N} at @s run data get entity @e[tag=gf_dummy,sort=nearest,limit=1] CustomName`);
    const killed = count('@e[tag=gf_dummy]') < before;
    ok(killed || !/Ziel", "?100|\b100\b/.test(name.replace(/.*=>/, '')), 'Treffer auf Ziel-Puppe (' + (killed ? 'umgefallen' : name.replace(/.*=>/, '').slice(0, 120)) + ')');
    await sleep(3500);
    ok(count('@e[tag=gf_dummy]') === dummies, 'Puppe steht wieder auf');
    // Teleporter: A-Vorplatz -> B-Vorplatz
    rcon(`execute in minecraft:gunfight run tp ${N} -52.5 65 22.5 -90 0`); await sleep(800); // westlich vom T-Pad
    a.setControlState('forward', true); await sleep(900); a.setControlState('forward', false); await sleep(800);
    ok(a.entity.position.x > 40, 'Teleporter A -> B (x=' + a.entity.position.x.toFixed(1) + ')');
    // Bombe auf A legen: Mitte von Platz A (Zelle 7/9)
    rcon(`execute in minecraft:gunfight run tp ${N} -38.5 65 -17.5`); await sleep(800);
    const spike = a.inventory.items().find(i => i.name === 'tnt');
    await a.equip(spike, 'hand'); await sleep(300);
    a.setControlState('sneak', true); await sleep(5000); a.setControlState('sneak', false); await sleep(500);
    ok(a.chatLog.some(m => m.includes('BOMBE GELEGT') && m.includes('A')), 'Bombe auf A gelegt');
    ok(count('@e[type=item_display,tag=gf_bomb]') === 1, 'Bombe liegt (3D-Modell)');
    ok(/gc_gun_bomb/.test(rcon('execute in minecraft:gunfight run data get entity @e[type=item_display,tag=gf_bomb,limit=1] item.components."minecraft:custom_model_data"')), 'Bombe mit eigenem Modell (custom_model_data)');
    a.chat('/gf stop'); await sleep(3000);
    ok(a.chatLog.some(m => m.includes('Testmodus beendet')) && a.inventory.slots[36]?.name === 'compass', 'Testmodus beendet, zurück in der Lobby');
    ok(count('@e[tag=gf_dummy]') === 0, 'Puppen entfernt');
    a.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
const bot = mineflayer.createBot({ host: '127.0.0.1', username: 'TableBot', version: '1.21.11' });
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const chat = [];
bot.on('messagestr', m => { chat.push(m); console.log('[CHAT]', m); });
bot.on('error', e => console.log('ERR', e.message));
bot._client.on('add_resource_pack', d => { for (const r of [3, 4, 0]) bot._client.write('resource_pack_receive', { uuid: d.uuid, result: r }); });
const near = (name, x, z, r = 3) => Object.values(bot.entities).filter(e => e.name === name && Math.hypot(e.position.x - x, e.position.z - z) < r);
bot.once('spawn', async () => {
  try {
    await sleep(3000);
    rcon('eco set TableBot 5000');
    rcon('execute in minecraft:casino run tp TableBot 18.5 65 -4.5 180 0');
    await sleep(2500);
    console.log('displays am BJ-Tisch vor Start:', near('item_display', 18.5, -8.5, 4).length);
    const inter = near('interaction', 18.5, -8.5, 1)[0];
    ok(!!inter, 'Klickfläche Blackjack gefunden');
    bot.activateEntity(inter); await sleep(1500);
    ok(!!bot.vehicle, 'sitzt am Tisch (Vehicle)');
    console.log('hotbar', bot.inventory.items().map(i => i.slot + ':' + i.name).join(' '));
    ok(bot.inventory.slots[40]?.name === 'emerald', 'Austeilen-Item in Slot 4');
    bot.setQuickBarSlot(4); await sleep(200);
    bot.activateItem(); await sleep(3500);
    const cards = near('item_display', 18.5, -8.5, 4).length;
    console.log('Displays nach Austeilen:', cards);
    ok(cards >= 5, 'Karten + Chips liegen auf dem Tisch');
    console.log('hotbar im Spiel', bot.inventory.items().map(i => i.slot + ':' + i.name).join(' '));
    if (bot.inventory.slots[40]?.name === 'red_dye') { bot.setQuickBarSlot(4); await sleep(200); bot.activateItem(); }
    // Dealer deckt auf, Abrechnung, 6 s Pause
    for (let i = 0; i < 20 && bot.inventory.slots[40]?.name !== 'emerald'; i++) await sleep(1000);
    ok(bot.inventory.slots[40]?.name === 'emerald', 'Runde vorbei, wieder Setzen-Item');
    // Aufstehen
    bot.setQuickBarSlot(6); await sleep(200); bot.activateItem(); await sleep(1500);
    console.log('server vehicle:', rcon('execute as TableBot on vehicle run say HASVEHICLE') || 'keins');
    ok(!/HASVEHICLE =>.+/.test(rcon('execute as TableBot on vehicle run say HASVEHICLE')), 'Server: sitzt nicht mehr');
    console.log('vehicle', !!bot.vehicle, 'inv', bot.inventory.items().map(i => i.slot + ':' + i.name).join(' '));
    ok(bot.inventory.slots[36]?.name === 'compass', 'aufgestanden, Hub-Items zurück');
    console.log('Displays nach Aufstehen:', near('item_display', 18.5, -8.5, 4).length);

    // Baccarat
    rcon('execute in minecraft:casino run tp TableBot -17.5 65 11.5 180 0'); await sleep(2000);
    const bi = near('interaction', -17.5, 7.5, 1)[0];
    ok(!!bi, 'Klickfläche Baccarat gefunden');
    bot.activateEntity(bi); await sleep(1500);
    console.log('baccarat hotbar', bot.inventory.items().map(i => i.slot + ':' + i.name).join(' '));
    ok(bot.inventory.slots[38]?.name === 'blue_wool', 'Baccarat: Wett-Items in der Hotbar');
    bot.setQuickBarSlot(2); await sleep(200); bot.activateItem(); await sleep(5500);
    ok(/Count: [4-9]|Count: 1[0-9]/.test(rcon('execute in minecraft:casino if entity @e[type=item_display,x=-17.5,y=66,z=7.5,distance=..4]')), 'Baccarat: Karten liegen auf dem Tisch');
    await sleep(7000);
    ok(chat.some(m => m.includes('Baccarat') && /gewinnt|Unentschieden/.test(m)), 'Baccarat: Runde abgerechnet');
    bot.setQuickBarSlot(7); await sleep(200); bot.activateItem(); await sleep(1500);
    ok(bot.inventory.slots[36]?.name === 'compass', 'Baccarat: aufgestanden');

    // Slots
    rcon('execute in minecraft:casino run tp TableBot 3.5 65 -15.5 180 0'); await sleep(2000);
    ok(/Count: 30/.test(rcon('execute in minecraft:casino if entity @e[type=item_display,x=-12,y=66,z=-19,dx=24,dy=1,dz=16]')), 'Slots: 10 Automaten mit je 3 Walzen');
    const bal = () => Number((rcon('money TableBot').replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
    const before = bal();
    const si = near('interaction', 3.5, -17.5, 1)[0];
    ok(!!si, 'Slots: Klickfläche gefunden');
    bot.activateEntity(si); await sleep(500);
    ok(bal() === before - 100, 'Slots: Einsatz abgebucht (' + before + ' -> ' + bal() + ')');
    await sleep(3000);
    const diff = bal() - (before - 100);
    ok(diff === 0 || diff >= 100, 'Slots: Auszahlung plausibel (+' + diff + ')');

    // Roulette
    rcon('execute in minecraft:casino run tp TableBot -17.5 65 -4.5 180 0'); await sleep(2000);
    ok(/Count: 2/.test(rcon('execute in minecraft:casino if entity @e[type=item_display,x=-17.5,y=66,z=-8.5,distance=..2]')), 'Roulette-Rad + Kugel vorhanden');
    const ri = near('interaction', -17.5, -8.5, 1)[0];
    const w = await new Promise(r => { bot.once('windowOpen', r); bot.activateEntity(ri); });
    await bot.clickWindow(19, 0, 0); await sleep(1000);
    ok(chat.some(m => m.includes('[Roulette]') && m.includes('setzt')), 'Roulette: Wette im gemeinsamen Wettfenster');
    // Wettfenster 15 s + Drehung ~6 s
    for (let i = 0; i < 30 && !chat.some(m => m.includes('Die Kugel fällt')); i++) await sleep(1000);
    ok(chat.some(m => m.includes('Die Kugel fällt')), 'Roulette: Rad hat sich gedreht');
    ok(chat.some(m => /Roulette .*(Gewonnen|Verloren|Einsatz zurück)/.test(m)), 'Roulette: abgerechnet');
  } catch (e) { console.log('EXC', e); }
  bot.quit(); setTimeout(() => process.exit(0), 300);
});

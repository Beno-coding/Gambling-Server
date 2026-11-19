// Zwei Bots spielen eine Hand Texas Hold'em am physischen Tisch (Check/Call bis zum Showdown).
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', require('path').join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
(async () => {
  try {
    const bots = [await mk('PokerA'), await mk('PokerB')];
    await sleep(2500);
    for (const b of bots) rcon('eco set ' + b.username + ' 5000');
    const tps = ['execute in minecraft:casino run tp PokerA 15.5 65 10.5 180 0', 'execute in minecraft:casino run tp PokerB 21.5 65 3.5 0 0'];
    for (let i = 0; i < 2; i++) {
      rcon(tps[i]); await sleep(1500);
      const b = bots[i];
      const it = Object.values(b.entities).filter(e => e.name === 'interaction' && Math.abs(e.position.z - 7.5) < 0.6 && e.position.x > 14 && e.position.x < 23)
        .sort((x, y) => x.position.distanceTo(b.entity.position) - y.position.distanceTo(b.entity.position))[0];
      ok(!!it, b.username + ': Klickfläche Pokertisch');
      const w = await new Promise(r => { b.once('windowOpen', r); b.activateEntity(it); });
      ok(!!w, b.username + ': Buy-in-Menü');
      await b.clickWindow(11, 0, 0); await sleep(1200);
      ok(bal(b.username) === 4600, b.username + ': 400 Chips gekauft');
    }
    // Hand spielen: wer Check/Call (lime_dye in Slot 4) hat, klickt
    let done = false, actions = 0;
    for (let t = 0; t < 120 && !done; t++) {
      await sleep(500);
      for (const b of bots) {
        if (b.inventory.slots[40]?.name === 'lime_dye') {
          b.setQuickBarSlot(4); await sleep(150); b.activateItem(); actions++; await sleep(700);
        }
      }
      done = bots.some(b => b.chatLog.some(m => /\[Poker\].*gewinnt/.test(m)));
    }
    ok(done, 'Hand zu Ende gespielt (' + actions + ' Aktionen)');
    console.log(bots[0].chatLog.filter(m => m.includes('[Poker]')).slice(-6).join('\n'));
    ok(/Count: [2-9]/.test(rcon('execute in minecraft:casino if entity @e[type=item_display,x=18.5,y=66,z=7.5,distance=..1.5]')), 'Gemeinschaftskarten liegen in der Mitte');
    await sleep(7000);
    // Aufstehen (Tür in Slot 7)
    for (const b of bots) { b.setQuickBarSlot(7); await sleep(200); b.activateItem(); await sleep(800); }
    const sum = bal('PokerA') + bal('PokerB');
    ok(sum === 10000, 'Coins erhalten: ' + bal('PokerA') + ' + ' + bal('PokerB') + ' = ' + sum);
    for (const b of bots) b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

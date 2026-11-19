// Gemeinsames Blackjack: zwei Spieler am selben Tisch, eine Runde gegen denselben Dealer.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const bal = n => Number((rcon('money ' + n).replace(/§./g, '').match(/hat ([\d.]+)/) || [0, '0'])[1].replace(/\./g, ''));
const mk = name => new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: name, version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
(async () => {
  try {
    const bots = [await mk('KartenA'), await mk('KartenB')];
    await sleep(2000);
    for (const b of bots) rcon('eco set ' + b.username + ' 5000');
    const spots = ['16.5 65 -5.5', '20.5 65 -5.5'];
    for (let i = 0; i < 2; i++) {
      const b = bots[i];
      rcon(`execute in minecraft:casino run tp ${b.username} ${spots[i]} 180 0`); await sleep(1500);
      const it = Object.values(b.entities).find(e => e.name === 'interaction' && Math.hypot(e.position.x - 18.5, e.position.z + 8.5) < 0.6);
      b.activateEntity(it); await sleep(1200);
    }
    ok(bots.every(b => b.inventory.slots[40]?.name === 'emerald'), 'Beide sitzen, Setzen-Item da');
    for (const b of bots) { b.setQuickBarSlot(4); await sleep(200); b.activateItem(); await sleep(400); }
    ok(bal('KartenA') === 4900 && bal('KartenB') === 4900, 'Beide haben gesetzt');
    // Runde startet sofort, wenn alle gesetzt haben (2 s)
    let turns = 0;
    for (let t = 0; t < 80; t++) {
      await sleep(500);
      for (const b of bots) {
        if (b.inventory.slots[40]?.name === 'red_dye') { b.setQuickBarSlot(4); await sleep(150); b.activateItem(); turns++; await sleep(600); }
      }
      if (bots.every(b => b.chatLog.some(m => /Blackjack (Gewonnen|Verloren|Push|BLACKJACK)/.test(m)))) break;
    }
    const resA = bots[0].chatLog.find(m => /Blackjack (Gewonnen|Verloren|Push|BLACKJACK)/.test(m));
    const resB = bots[1].chatLog.find(m => /Blackjack (Gewonnen|Verloren|Push|BLACKJACK)/.test(m));
    console.log('A:', resA); console.log('B:', resB);
    ok(resA && resB, 'Beide abgerechnet (' + turns + ' Züge)');
    const dA = resA && resA.match(/: (\d+)\)/), dB = resB && resB.match(/: (\d+)\)/);
    ok(dA && dB && dA[1] === dB[1], 'Gleicher Dealer-Wert für beide (' + (dA && dA[1]) + ')');
    ok(bots[0].chatLog.some(m => m.includes('[Blackjack]') && m.includes('KartenB')), 'A sieht die Aktionen von B');
    const expect = r => /BLACKJACK/.test(r) ? 4900 + 250 : /Gewonnen/.test(r) ? 5100 : /Push/.test(r) ? 5000 : 4900;
    ok(bal('KartenA') === expect(resA) && bal('KartenB') === expect(resB), 'Auszahlungen stimmen (' + bal('KartenA') + ' / ' + bal('KartenB') + ')');
    for (const b of bots) { b.setQuickBarSlot(6); await sleep(200); b.activateItem(); await sleep(500); b.quit(); }
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

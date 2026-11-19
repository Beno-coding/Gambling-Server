// Lotterie: Lose kaufen, Pott wächst, Ziehung per Konsole, Gewinner bekommt den Pott.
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
    const a = await mk('LosA'), b = await mk('LosB');
    await sleep(2000);
    rcon('eco set LosA 1000'); rcon('eco set LosB 1000');
    a.chat('/lotto kaufen 3'); b.chat('/lotto kaufen 1'); await sleep(1000);
    ok(bal('LosA') === 700 && bal('LosB') === 900, 'Lose bezahlt (700 / 900)');
    a.chat('/lotto'); await sleep(600);
    const info = a.chatLog.find(m => m.includes('Wochen-Lotto'));
    ok(info && info.includes('1.360'), 'Pott = 1.000 Start + 90 % von 400 = 1.360: ' + info);
    rcon('lotto ziehen');
    for (let i = 0; i < 20 && !a.chatLog.some(m => m.includes('LOTTO-GEWINNER')); i++) await sleep(500);
    const win = a.chatLog.find(m => m.includes('LOTTO-GEWINNER'));
    ok(!!win, 'Ziehung: ' + win);
    const aWon = win && win.includes('LosA gewinnt');
    ok(aWon ? bal('LosA') === 700 + 1360 && bal('LosB') === 900 : bal('LosB') === 900 + 1360 && bal('LosA') === 700,
      'Gewinner hat den Pott (' + bal('LosA') + ' / ' + bal('LosB') + ')');
    a.chat('/lotto'); await sleep(600);
    ok(a.chatLog.filter(m => m.includes('Wochen-Lotto')).pop().includes('0 Lose'), 'Neue Runde: Lose zurückgesetzt');
    a.quit(); b.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

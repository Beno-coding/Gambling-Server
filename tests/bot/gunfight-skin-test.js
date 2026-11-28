// Gunfight-Skins: Bundle wählen (gespeichert), Waffen und Karambit (inkl. Inspect) mit Skin-Modell, zurück auf Standard.
const mineflayer = require('mineflayer');
const { execFileSync } = require('child_process');
const path = require('path');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const rcon = c => execFileSync('python3', ['-I', path.join(__dirname, 'rcon.py'), c]).toString().trim();
const ok = (c, m) => console.log(c ? 'PASS' : 'FAIL', m);
const cmd = slot => (rcon(`data get entity Skinner Inventory[{Slot:${slot}b}].components."minecraft:custom_model_data".strings[0]`).match(/"(gc_gun_[^"]+)"/) || [])[1];
(async () => {
  try {
    const a = await new Promise(res => { const b = mineflayer.createBot({ host: '127.0.0.1', username: 'Skinner', version: '1.21.11' }); b.chatLog = []; b.on('messagestr', m => b.chatLog.push(m)); b.once('spawn', () => res(b)); });
    await sleep(1500);
    a.chat('/gf join'); await sleep(1500);
    ok(a.inventory.slots[41]?.name === 'amethyst_shard', 'Warteraum: Skin-Button');
    let w = await new Promise(r => { a.once('windowOpen', r); a.chat('/gf skins'); });
    await a.clickWindow(13, 0, 0); await sleep(600); a.closeWindow(a.currentWindow); await sleep(300);
    ok(a.chatLog.some(m => m.includes('Skin-Bundle') && m.includes('Glutkern')), 'Glutkern gewählt');
    a.chat('/gf leave'); await sleep(1000);
    a.chat('/gf test Oase'); await sleep(2500);
    ok(cmd(1) === 'gc_gun_pistol_glut' && cmd(2) === 'gc_gun_karambit_glut', 'Pistole und Karambit im Glutkern-Skin (' + cmd(1) + ', ' + cmd(2) + ')');
    a.setQuickBarSlot(2); await sleep(400);
    a._client.write('block_dig', { status: 6, location: { x: 0, y: 0, z: 0 }, face: 0, sequence: 0 });
    await sleep(500);
    ok(/gc_gun_karambit_glut_s\d+/.test(cmd(2) || ''), 'Inspect im Skin (' + cmd(2) + ')');
    await sleep(1500);
    ok(cmd(2) === 'gc_gun_karambit_glut', 'Nach dem Inspect wieder Skin-Modell');
    a.chat('/gf stop'); await sleep(1500);
    w = await new Promise(r => { a.once('windowOpen', r); a.chat('/gf skins'); });
    await a.clickWindow(11, 0, 0); await sleep(500); a.closeWindow(a.currentWindow);
    ok(/standard/.test(require('fs').readFileSync(path.join(__dirname, '../../run/plugins/GamblingCore/gunfight-skins.yml'), 'utf8')), 'Auswahl gespeichert (zurück auf Standard)');
    a.chat('/gf leave'); await sleep(800);
    a.quit();
  } catch (e) { console.log('EXC', e); }
  setTimeout(() => process.exit(0), 500);
})();

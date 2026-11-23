// Hilfsfunktion: TNT-Wars-Einstellungen für Tests setzen/zurücksetzen (Test-Server).
const fs = require('fs');
const path = require('path');
const FILE = path.join(__dirname, '../../run/plugins/GamblingCore/config.yml');
module.exports = (rcon, vals) => {
  const orig = fs.readFileSync(FILE, 'utf8');
  let s = orig;
  const lines = Object.entries(vals).map(([k, v]) => `  ${k}: ${v}`).join('\n');
  if (/\ntntwars:\n/.test(s)) s = s.replace(/\ntntwars:\n/, `\ntntwars:\n${lines}\n`);
  else s += `\ntntwars:\n${lines}\n`;
  fs.writeFileSync(FILE, s);
  rcon('gc reload');
  return () => { fs.writeFileSync(FILE, orig); rcon('gc reload'); };
};

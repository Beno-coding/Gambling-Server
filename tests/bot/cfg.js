// Hilfsfunktion: Einstellungen eines Config-Abschnitts für Tests setzen/zurücksetzen (Test-Server).
const fs = require('fs');
const path = require('path');
const FILE = path.join(__dirname, '../../run/plugins/GamblingCore/config.yml');
module.exports = (rcon, section, vals) => {
  const orig = fs.readFileSync(FILE, 'utf8');
  let s = orig;
  const lines = Object.entries(vals).map(([k, v]) => `  ${k}: ${v}`).join('\n');
  const re = new RegExp(`\\n${section}:\\n`);
  if (re.test(s)) s = s.replace(re, `\n${section}:\n${lines}\n`);
  else s += `\n${section}:\n${lines}\n`;
  fs.writeFileSync(FILE, s);
  rcon('gc reload');
  return () => { fs.writeFileSync(FILE, orig); rcon('gc reload'); };
};

#!/usr/bin/env node
// A pretend Rust WebRCON server for testing Bunker without a real game server. No dependencies.
//
//   node tools/mock-rcon-server.js [--port 28016] [--password test] [--name "My Server"] [--players 6] [--joining 1] [--static]   (and test controls over RCON: mock.fps 12 | mock.drop | mock.restart | mock.leave NAME | mock.join NAME [steamid]) [--noplugin] [--fast]
//
// From the Android emulator the host PC is 10.0.2.2, so add a server with address 10.0.2.2, port 28016, password "test".
// It answers serverinfo / playerlist / banlistex and common admin commands, sends console noise and chat,
// and makes players come and go. Connecting with the wrong password gets the socket closed at once, like Rust does.

const http = require('http');
const crypto = require('crypto');

const arg = (name, def) => { const i = process.argv.indexOf('--' + name); return i > 0 ? process.argv[i + 1] : def; };
const flag = (name) => process.argv.includes('--' + name);
const PORT = parseInt(arg('port', '28016'), 10);
const PASSWORD = arg('password', 'test');
const NO_PLUGIN = flag('noplugin');
const FAST = flag('fast');
const STATIC = flag('static');   // nobody joins or leaves, and only the players at the top of an A-Z list chat (tidy screenshots)
const START_PLAYERS = parseInt(arg('players', '6'), 10);   // how many players are online at the start
const JOINING = parseInt(arg('joining', '-1'), 10);       // -1 = random, otherwise always this many joining
const NAME = arg('name', 'Bunker Test Server [PVE x2]');
const fs = require('fs');
const path = require('path');

let started = Date.now();
let uptimeBase = 86400 * 2 + 5000;   // the server claims to have been up two days already, until mock.restart
let forcedFps = null;                // set with: mock.fps 12   (clear with: mock.fps off)
const gone = new Map();              // players who left with mock.leave, so mock.join brings back the same Steam ID
const names = ['Ironclad', 'RustLord', 'Scrapper', 'Nomad', 'LootGoblin', 'BaseBuilder', 'Hatchet Harry', 'Sulfur Sam', 'OilRigOllie', 'Medic', 'Zed', 'Pixel', 'Wolfie', 'xX_Raider_Xx', 'Cobalt', 'Mariner', 'Vex', 'Tundra', 'Ashen', 'Kestrel', 'Rook', 'Dune', 'Halcyon', 'Marauder', 'Thorn', 'Cinder', 'Banshee', 'Atlas', 'Grizzly', 'Nova', 'Onyx', 'Phantom', 'Quill', 'Riot', 'Saber', 'Talon', 'Umbra', 'Vandal', 'Warden', 'Yeti', 'Zephyr', 'Bramble', 'Corvus', 'Drift', 'Ember', 'Fable', 'Gale', 'Havoc', 'Jinx', 'Kodiak', 'Lynx', 'Mako', 'Nimbus', 'Orion', 'Piston', 'Quartz', 'Raven', 'Sprocket', 'Tinker', 'Anvil', 'Bishop', 'Cadence'];
const colours = ['#5af', '#fa5', '#af5', '#f5a', '#a5f', '#5fa', '#ddd'];
let nextSteam = 76561202250000100n;   // far above any real Steam account, so a card lookup never shows a real person
const players = [];
const bans = [{ id: '76561202250000901', name: 'Griefer9000', reason: 'Griefing', expiry: -1 }, { id: '76561202250000902', name: 'SpeedyG', reason: 'Speed hack', expiry: Math.floor(Date.now() / 1000) + 86400 * 3 }];
let maxPlayers = 100;
let timeHour = 12;
const clients = new Set();

// A name nobody online is using. Rare fallback once the roster is used up.
function freeName() {
  const free = names.filter(n => !players.some(p => p.DisplayName === n));
  if (free.length) return free[STATIC ? 0 : Math.floor(Math.random() * free.length)];
  return names[rand(names.length)] + '_' + (10 + rand(90));
}
function addPlayer(name) {
  const p = { SteamID: String(nextSteam++), DisplayName: name || freeName(), Ping: 20 + Math.floor(Math.random() * 120), Address: `82.${rand(255)}.${rand(255)}.${rand(255)}:${40000 + rand(20000)}`, ConnectedSeconds: 0, Health: 40 + Math.random() * 60, joined: Date.now(), colour: colours[rand(colours.length)] };
  players.push(p);
  return p;
}
function rand(n) { return Math.floor(Math.random() * n); }
for (let i = 0; i < START_PLAYERS; i++) { const p = addPlayer(); p.joined -= rand(7200) * 1000; }

function serverInfo() {
  return JSON.stringify({
    Hostname: NAME, MaxPlayers: maxPlayers, Players: players.length, Queued: 0, Joining: JOINING >= 0 ? JOINING : (rand(3) === 0 ? 1 : 0),
    EntityCount: 180000 + rand(2000), GameTime: `${String(timeHour).padStart(2, '0')}:00:00`, Uptime: Math.floor((Date.now() - started) / 1000) + uptimeBase,
    Map: 'Procedural Map', Framerate: forcedFps != null ? forcedFps : Math.round((30 + Math.random() * 28) * 10) / 10, Memory: 6200 + rand(300), MemoryUsageSystem: 8400, Collections: 12, NetworkIn: 100, NetworkOut: 200, Restarting: false, SaveCreatedTime: new Date().toISOString(),
  });
}
function playerList() {
  return JSON.stringify(players.map(p => ({ SteamID: p.SteamID, OwnerSteamID: '0', DisplayName: p.DisplayName, Ping: p.Ping + rand(10) - 5, Address: p.Address, ConnectedSeconds: Math.floor((Date.now() - p.joined) / 1000), VoiationLevel: 0, CurrentLevel: 0, UnspentXp: 0, Health: p.Health })));
}
const findPlayer = (id) => players.find(p => p.SteamID === id);

// ----------------------------------------------------------------------------------------------- commands
function tokenise(line) {
  const out = []; const re = /"([^"]*)"|(\S+)/g; let m;
  while ((m = re.exec(line))) out.push(m[1] !== undefined ? m[1] : m[2]);
  return out;
}
function chat(name, id, text, colour, channel = 0) {
  broadcast({ Identifier: -1, Type: 'Chat', Stacktrace: '', Message: JSON.stringify({ Channel: channel, Message: text, UserId: id, Username: name, Color: colour, Time: Math.floor(Date.now() / 1000) }) });
}
// An F7 report, sent the way Rust sends it: Type "Report", the text is JSON. Without a target it is feedback.
const reportReasons = [['cheat', 'aimbot', 'Hit me 6 times through a wall at oil rig'], ['abuse', 'toxic in chat', 'Keeps spamming slurs in global'], ['cheat', 'esp', 'Knew exactly where my stash was'], ['name', 'offensive name', ''], ['spam', 'advertising', 'Posting a discord link every minute']];
function report(fromP, toP, pick) {
  const [type, subject, message] = pick || reportReasons[rand(reportReasons.length)];
  broadcast({ Identifier: -1, Type: 'Report', Stacktrace: '', Message: JSON.stringify({ PlayerId: fromP.SteamID, PlayerName: fromP.DisplayName, TargetId: toP ? toP.SteamID : '', TargetName: toP ? toP.DisplayName : '', Subject: subject, Message: message, Type: type }) });
}
// A combat log in Rust's text-table layout: a header row, then one padded row per hit.
function combatLog(id) {
  const me = findPlayer(id); if (!me) return 'invalid player';
  const others = players.filter(p => p !== me); if (!others.length) return 'Combat log empty.';
  const weapons = [['rifle.ak', 'riflebullet'], ['rifle.lr300', 'riflebullet'], ['pistol.semiauto', 'pistolbullet'], ['bow.hunting', 'arrow.wooden'], ['shotgun.pump', 'buckshot']];
  const areas = ['head', 'chest', 'stomach', 'arm', 'leg', 'head'];
  const head = ['time', 'attacker', 'id', 'target', 'id', 'weapon', 'ammo', 'area', 'distance', 'old_hp', 'new_hp', 'info', 'hits', 'integrity', 'travel', 'mismatch', 'desync'];
  const rows = []; let t = 300 + rand(200);
  for (let i = 0; i < 9; i++) {
    const o = others[rand(others.length)]; const out = Math.random() < 0.6; const [w, a] = weapons[rand(weapons.length)];
    const hp = 20 + rand(80); const dmg = 5 + rand(40);
    rows.push([(t -= 10 + rand(40)).toFixed(2) + 's', out ? me.DisplayName : o.DisplayName, out ? me.SteamID : o.SteamID, out ? o.DisplayName : me.DisplayName, out ? o.SteamID : me.SteamID,
      w, a, areas[rand(areas.length)], (3 + Math.random() * 180).toFixed(1) + 'm', hp.toFixed(1), Math.max(0, hp - dmg).toFixed(1), hp - dmg <= 0 ? 'killed' : '', '1', '1.00', '0.05s', '0.00m', '0']);
  }
  const all = [head, ...rows]; const w = head.map((_, c) => Math.max(...all.map(r => r[c].length)));
  return all.map(r => r.map((v, c) => v.padEnd(w[c])).join('  ').trimEnd()).join('\n') + '\n';
}
function log(text, type = 'Generic') { broadcast({ Identifier: -1, Type: type, Stacktrace: '', Message: text }); }

function run(line) {
  const [cmd, ...a] = tokenise(line);
  switch ((cmd || '').toLowerCase()) {
    case 'serverinfo': return serverInfo();
    case 'playerlist': return playerList();
    case 'mock.report': { if (players.length < 2) return 'need two players'; const f = players[rand(players.length)]; let t = players[rand(players.length)]; while (t === f) t = players[rand(players.length)]; report(f, a[0] === 'feedback' ? null : t, a[0] === 'feedback' ? ['bug', 'stuck in rock', 'Fell through the map near the dome'] : null); return 'report sent'; }
    case 'combatlog': case 'server.combatlog': return combatLog(a[0]);
    case 'say': chat('SERVER', '0', a.join(' '), '#eee'); return '';
    case 'bunker.say':
      if (NO_PLUGIN) return 'Unknown command: bunker.say';
      chat(a[1], a[0], a[3], a[2]); return 'sent';
    case 'kick': { const p = findPlayer(a[0]); if (!p) return `Player not found: ${a[0]}`; players.splice(players.indexOf(p), 1); log(`${p.SteamID}/${p.DisplayName} kicked: ${a[1] || ''}`); return `Kicked: ${p.DisplayName}`; }
    case 'banid': { const d = /^(\d+)([smhdw])$/.exec(a[3] || ''); const secs = d ? +d[1] * { s: 1, m: 60, h: 3600, d: 86400, w: 604800 }[d[2]] : 0;
      bans.push({ id: a[0], name: a[1] || '', reason: a[2] || '', expiry: secs ? Math.floor(Date.now() / 1000) + secs : -1 }); } { const p = findPlayer(a[0]); if (p) players.splice(players.indexOf(p), 1); } return `Banned: ${a[0]}`;
    case 'unban': { const i = bans.findIndex(b => b.id === a[0]); if (i < 0) return `User ${a[0]} isn't banned`; bans.splice(i, 1); return `Unbanned User: ${a[0]}`; }
    case 'banlistex': return bans.map((b, i) => `${i + 1} ${b.id} "${b.name}" "${b.reason}" ${b.expiry}`).join('\n');
    case 'mute': return `Muted ${a[0]}`;
    case 'unmute': return `Unmuted ${a[0]}`;
    case 'teleport': return `Teleported ${a[0]} to ${a[1]}`;
    case 'inventory.giveto': return `Gave ${a[0]} ${a[2]} x ${a[1]}`;
    case 'inventory.giveall': return `Gave everyone ${a[1]} x ${a[0]}`;
    case 'server.save': log('Saving complete'); return 'Saved';
    case 'server.writecfg': return 'Config Saved';
    case 'env.time': timeHour = parseFloat(a[0]); return `env.time: "${a[0]}"`;
    case 'restart': log(`Restarting in ${a[0]} seconds`, 'Warning'); return `Restarting in ${a[0]}s`;
    case 'moderatorid': case 'ownerid': return `Added ${cmd}: ${a[0]}`;
    case 'removemoderator': case 'removeowner': return `Removed: ${a[0]}`;
    case 'c.plugins': try { return fs.readFileSync(path.join(__dirname, 'sample-carbon-plugins.txt'), 'utf8'); } catch (e) { return 'Unknown command: c.plugins'; }
    case 'oxide.plugins': return 'Unknown command: oxide.plugins';
    case 'c.reload': log(`[Carbon] Reloading plugin ${a[0]}`); return `Reloaded plugin '${a[0]}'`;
    case 'c.load': return `Loaded plugin '${a[0]}'`;
    case 'c.unload': return `Unloaded plugin '${a[0]}'`;
    // ---- test controls: make things happen on demand (not part of Rust)
    case 'mock.fps': forcedFps = (a[0] === undefined || a[0] === 'off') ? null : parseFloat(a[0]); return 'fps: ' + (forcedFps === null ? 'random' : forcedFps);
    case 'mock.drop': { const n = Math.floor(players.length * 0.6); for (let i = 0; i < n; i++) players.pop(); return 'dropped ' + n + ' players'; }
    case 'mock.restart': started = Date.now(); uptimeBase = 0; log('Server shutting down for restart', 'Warning'); return 'restarted';
    case 'mock.leave': { const p = players.find(x => x.DisplayName === a.join(' ')); if (!p) return 'no such player'; players.splice(players.indexOf(p), 1); gone.set(p.DisplayName, p); log(`${p.Address}/${p.SteamID}/${p.DisplayName} disconnecting: disconnect`); return 'left'; }
    case 'mock.join': { const name = a[0] || 'Newcomer'; let p = gone.get(name); if (p) { gone.delete(name); players.push(p); } else { p = addPlayer(name); if (a[1]) p.SteamID = a[1]; } log(`${p.Address}/${p.SteamID}/${p.DisplayName} joined [windows/${p.SteamID}]`); return p.SteamID; }
    case 'status': return `hostname: Bunker Test Server\nversion : 2500 secure\nmap     : Procedural Map\nplayers : ${players.length} (${maxPlayers} max)`;
    case 'echo': return a.join(' ');
    default: return `Unknown command: ${cmd}`;
  }
}

// ----------------------------------------------------------------------------------------------- websocket plumbing
function frame(opcode, payload) {
  const len = payload.length; let header;
  if (len < 126) header = Buffer.from([0x80 | opcode, len]);
  else if (len < 65536) { header = Buffer.alloc(4); header[0] = 0x80 | opcode; header[1] = 126; header.writeUInt16BE(len, 2); }
  else { header = Buffer.alloc(10); header[0] = 0x80 | opcode; header[1] = 127; header.writeBigUInt64BE(BigInt(len), 2); }
  return Buffer.concat([header, payload]);
}
function send(socket, obj) { if (!socket.destroyed) socket.write(frame(1, Buffer.from(JSON.stringify(obj)))); }
function broadcast(obj) { for (const c of clients) send(c, obj); }

const server = http.createServer((req, res) => { res.writeHead(426); res.end('Upgrade required'); });
server.on('upgrade', (req, socket) => {
  const key = req.headers['sec-websocket-key'];
  const accept = crypto.createHash('sha1').update(key + '258EAFA5-E914-47DA-95CA-C5AB0DC85B11').digest('base64');
  socket.write('HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ' + accept + '\r\n\r\n');
  const pw = decodeURIComponent((req.url || '/').slice(1));
  if (pw !== PASSWORD) { console.log(`[${new Date().toLocaleTimeString()}] wrong password "${pw}" - closing`); socket.write(frame(8, Buffer.from([0x03, 0xe8]))); socket.end(); return; }
  console.log(`[${new Date().toLocaleTimeString()}] client connected (${clients.size + 1})`);
  clients.add(socket);
  send(socket, { Identifier: -1, Type: 'Generic', Stacktrace: '', Message: 'Welcome to the Bunker mock server' });

  let buf = Buffer.alloc(0);
  socket.on('data', (chunk) => {
    buf = Buffer.concat([buf, chunk]);
    for (;;) {
      if (buf.length < 2) return;
      const op = buf[0] & 0x0f; const masked = (buf[1] & 0x80) !== 0; let len = buf[1] & 0x7f; let off = 2;
      if (len === 126) { if (buf.length < 4) return; len = buf.readUInt16BE(2); off = 4; }
      else if (len === 127) { if (buf.length < 10) return; len = Number(buf.readBigUInt64BE(2)); off = 10; }
      if (buf.length < off + (masked ? 4 : 0) + len) return;
      let payload;
      if (masked) { const mask = buf.slice(off, off + 4); payload = Buffer.from(buf.slice(off + 4, off + 4 + len)); for (let i = 0; i < len; i++) payload[i] ^= mask[i % 4]; off += 4; }
      else payload = buf.slice(off, off + len);
      buf = buf.slice(off + len);
      if (op === 8) { socket.end(frame(8, Buffer.alloc(0))); return; }
      if (op === 9) { socket.write(frame(10, payload)); continue; }
      if (op === 1) {
        try {
          const msg = JSON.parse(payload.toString('utf8'));
          const reply = run(String(msg.Message || ''));
          console.log(`  > ${msg.Message}`);
          send(socket, { Identifier: msg.Identifier, Type: 'Generic', Stacktrace: '', Message: reply });
        } catch (e) { console.log('bad message', e.message); }
      }
    }
  });
  const gone = () => { if (clients.delete(socket)) console.log(`[${new Date().toLocaleTimeString()}] client left (${clients.size})`); };
  socket.on('close', gone); socket.on('error', gone);
});

// ----------------------------------------------------------------------------------------------- pretend life
const noise = [
  ['Generic', '[Player Stats] Saving stats for 214 players'],
  ['Generic', '[Player Stats] Saving stats for 214 players'],
  ['Generic', '[Kit Shop] Refreshing shop prices'],
  ['Generic', 'Saving 183204 ents took 0.42 seconds'],
  ['Generic', '[Loot Booster] Daily bonus claimed by a player'],
  ['Warning', '[Raid Alerts] Could not place a marker, retrying'],
  ['Warning', 'Calling ent.ServerInit took 13ms'],
  ['Error', '[Quick Kits] Failed to run hook OnPlayerRespawned: NullReferenceException: Object reference not set'],
  ['Generic', 'Network: client count changed'],
];
const every = (ms, fn) => setInterval(fn, FAST ? Math.max(500, ms / 5) : ms);
every(2500, () => { const [t, m] = noise[rand(noise.length)]; log(m, t); });
every(9000, () => {
  if (STATIC) return;
  if (players.length < maxPlayers && (Math.random() < 0.55 || players.length < 3)) { const p = addPlayer(); log(`${p.Address}/${p.SteamID}/${p.DisplayName} joined [windows/${p.SteamID}]`); }
  else if (players.length > 2) { const p = players.splice(rand(players.length), 1)[0]; log(`${p.Address}/${p.SteamID}/${p.DisplayName} disconnecting: disconnect`); }
});
const lines = ['anyone want to trade?', 'who is raiding me', 'GG', 'free guns at outpost', 'how do I craft a tea?', 'lol', 'server is lagging a bit', 'any admins on?', 'nice base', 'need scrap, paying in wood', 'anyone near launch site?', 'team up for oil rig?', 'base at G12, come say hi', 'ok that was close', 'thanks for the help earlier', 'heli incoming!', 'selling ak, 400 scrap', 'who has a spare furnace?'];
every(7000, () => {
  if (!players.length) return;
  const pool = STATIC ? [...players].sort((a, b) => a.DisplayName.toLowerCase().localeCompare(b.DisplayName.toLowerCase())).slice(0, 9) : players;
  const p = pool[rand(pool.length)];
  const team = Math.random() < 0.15; const tag = Math.random() < 0.2 ? '[VIP] ' : '';
  chat(p.DisplayName, p.SteamID, tag ? `${tag}${p.DisplayName}: ${lines[rand(lines.length)]}` : lines[rand(lines.length)], p.colour, team ? 1 : 0);
});
every(60000, () => { if (STATIC || players.length < 2) return; const f = players[rand(players.length)]; let t = players[rand(players.length)]; if (t !== f) report(f, t); });
every(4000, () => { for (const p of players) { p.Ping = Math.max(8, Math.min(320, p.Ping + rand(21) - 10)); p.Health = Math.max(5, Math.min(100, p.Health + rand(15) - 7)); } });

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Mock Rust WebRCON server on port ${PORT}, password "${PASSWORD}"${NO_PLUGIN ? ' (BunkerChat plugin missing)' : ''}`);
  console.log('From the Android emulator use address 10.0.2.2.');
});

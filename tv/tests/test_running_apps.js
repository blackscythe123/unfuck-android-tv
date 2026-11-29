// Running apps on the TV home (29 Nov 2026): a tile next to More apps lists what is in memory and closes it,
// because Android TV has no recent apps screen. Runs the real functions from tv-home/web/app.js against a pretend TV.
const fs = require('fs');
const vm = require('vm');
const assert = require('assert');
const source = fs.readFileSync(require('path').join(__dirname, '../tv-home/web/app.js'), 'utf8').replace(/\r\n/g, '\n');

function pull(name) {
  const start = source.indexOf('  function ' + name + '(');
  assert(start >= 0, 'function exists: ' + name);
  return source.slice(start, source.indexOf('\n  }\n', start) + 4);
}

function tv(running, { canLook = true, closable = () => true } = {}) {
  const calls = { closed: [], status: [], rendered: 0, startFocus: 0 };
  let list = running.slice();
  const ctx = {
    ICONS: { apps: '<svg a/>', close: '<svg x/>' }, zone: 'grid', askKind: 'upd', ai: 0, runningList: null,
    t: (k, v) => k + (v ? ':' + JSON.stringify(v) : ''), esc: (s) => String(s), iconUrl: (p) => 'icon/' + p,
    TV: {
      runningApps: () => (canLook ? JSON.stringify(list) : ''),
      closeApp: (p) => { if (!closable(p)) return false; calls.closed.push(p); list = list.filter((a) => a.package !== p); return true; },
    },
    status: (s) => calls.status.push(s), clearFocus() {}, renderAsk() { calls.rendered += 1; },
    startFocus() { calls.startFocus += 1; }, paintFocus() {}, upd: () => ({ auto() {} }), keep() {}, kept() {},
    $: () => ({ classList: { remove() {} } }), document: { documentElement: { classList: { remove() {} } } },
  };
  vm.createContext(ctx);
  vm.runInContext(['readRunning', 'runningRows', 'openRunning', 'runningPick', 'answerAsk'].map(pull).join('\n'), ctx);
  ctx.calls = calls;
  return ctx;
}
// arrays made inside the pretend TV's own context: compare them as JSON
const same = (a, b, m) => assert.strictEqual(JSON.stringify(a), JSON.stringify(b), m);
const apps = [
  { package: 'org.smarttube.stable', name: 'SmartTube', mb: 166 },
  { package: 'org.videolan.vlc', name: 'VLC', mb: 59 },
];

// the list: Close all first with the total, then each app with its size and its own icon
{
  const c = tv(apps);
  c.openRunning();
  assert.strictEqual(c.zone, 'updask');
  assert.strictEqual(c.askKind, 'running');
  const rows = c.runningRows();
  assert.strictEqual(rows.length, 3);
  assert.strictEqual(rows[0][1], 'running_close_all');
  assert.strictEqual(rows[0][2], 'running_mb:{"mb":225}');
  same(rows.slice(1).map((r) => r[1]), ['SmartTube', 'VLC']);
  assert(rows[1][0].includes('icon/org.smarttube.stable'), 'the app icon');
}

// OK on one app closes just that one, says so, and the list stays up, redrawn
{
  const c = tv(apps);
  c.openRunning();
  c.runningPick(2);
  same(c.calls.closed, ['org.videolan.vlc']);
  assert.strictEqual(c.calls.status[0], 'note_app_quit:{"name":"VLC"}');
  assert.strictEqual(c.zone, 'updask', 'still open, to close another');
  same(c.runningRows().slice(1).map((r) => r[1]), ['SmartTube']);
  assert(c.ai <= c.runningRows().length - 1, 'the focus stays on a row that is there');
}

// Close all closes every app on the list
{
  const c = tv(apps);
  c.openRunning();
  c.runningPick(0);
  same(c.calls.closed, ['org.smarttube.stable', 'org.videolan.vlc']);
  assert.strictEqual(c.calls.status[0], 'running_closed_n:{"n":2}');
  assert.strictEqual(c.runningRows()[0][1], 'running_none');
}

// one the TV refuses to close is not counted as closed
{
  const c = tv(apps, { closable: (p) => p !== 'org.smarttube.stable' });
  c.openRunning();
  c.runningPick(0);
  same(c.calls.status, ['note_app_quit:{"name":"VLC"}']);
}

// nothing running, or no link to look with: a plain line, and OK or Back just closes the list
{
  const c = tv([]);
  c.openRunning();
  assert.strictEqual(c.runningRows()[0][1], 'running_none');
  c.runningPick(0);
  assert.strictEqual(c.zone, 'grid');
  const d = tv(apps, { canLook: false });
  d.openRunning();
  assert.strictEqual(d.runningRows()[0][1], 'running_needs_link_row');
  d.answerAsk(false);
  assert.strictEqual(d.zone, 'grid');
  assert.strictEqual(d.calls.closed.length, 0, 'Back closes nothing');
}

// wired in: the tile sits in the dock tools (next to More apps), OK opens the list, the popup takes any number of rows
assert(source.includes('if (runningOn() && !expanded) list.push(runningItem());'));
assert(source.includes('if (a.kind === "running") { openRunning(); return; }'));
assert(source.includes('if (zone === "updask" && askKind === "running") { runningPick(ai); return; }'));
assert(source.includes('ai = Math.max(0, Math.min(askRows().length - 1, ai + dy))'));
// it never closes anything itself: the TV app's CloseAppRules decides (CloseAppRulesTest)
const home = fs.readFileSync(require('path').join(__dirname, '../on-tv/android/app/src/main/java/dev/couchtv/ontv/Tv.kt'), 'utf8');
assert(home.includes('val cmd = CloseAppRules.command(pkg, ctx.packageName) ?: return false'));

console.log('test_running_apps: ok');

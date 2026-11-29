// A newly installed app: the home asks "Add <app> to your dock?" before it goes there (29 Nov 2026).
// Yes puts it at the end of the dock; No (or Back) keeps it first behind More apps; a full dock never asks.
// Runs the real detectNew, dockAsk and dockAnswer from tv-home/web/app.js against a pretend TV.
const fs = require('fs');
const vm = require('vm');
const assert = require('assert');
const source = fs.readFileSync(require('path').join(__dirname, '../tv-home/web/app.js'), 'utf8').replace(/\r\n/g, '\n');

function pull(name) {
  const start = source.indexOf('  function ' + name + '(');
  assert(start >= 0, 'function exists: ' + name);
  return source.slice(start, source.indexOf('\n  }\n', start) + 4);
}

function tv({ dock = ['smarttube', 'vlc', 'netmirror', 'store', 'tv'], more = ['browser', 'timers'], DOCK_APPS = 10, seen = null } = {}) {
  const store = { 'tvhome.apps.seen': seen || dock.concat(more) };
  const ctx = {
    NIGHT: true, DOCK_APPS, SETTINGS_PKG: 'gear', zone: 'grid', askKind: 'upd', ai: 0,
    newApps: [], dockQueue: [], dockPkg: '', saves: 0, asked: 0,
    data: { apps: dock.concat(more).map((p) => ({ package: p, name: p })), order: { saved: true, line: dock.length, packages: dock.concat(more) } },
    kept: (k) => store[k], keep: (k, v) => { store[k] = JSON.parse(JSON.stringify(v)); },
    // like the real one: a saved order keeps its apps, and apps it has never seen go below the line
    materialise() { const o = ctx.data.order; ctx.data.apps.forEach((a) => { if (o.packages.indexOf(a.package) < 0) o.packages.push(a.package); }); },
    persistOrder() { ctx.saves += 1; }, tucked: () => false, kidsOn: () => false, updSheetUp: () => false,
    clearFocus() {}, renderAsk() { ctx.asked += 1; }, render() {}, setTimeout() {},
  };
  vm.createContext(ctx);
  vm.runInContext(['detectNew', 'dockAsk', 'dockAnswer'].map(pull).join('\n'), ctx);
  ctx.install = (p) => { ctx.data.apps.push({ package: p, name: p }); ctx.detectNew(); };
  ctx.store = store;
  return ctx;
}
const inDock = (c) => c.data.order.packages.slice(0, c.data.order.line);

// asks first, and the app waits behind More apps until the answer
{
  const c = tv();
  c.install('crunchyroll');
  assert.strictEqual(c.zone, 'updask', 'the question comes up');
  assert.strictEqual(c.askKind, 'dock');
  assert.strictEqual(c.dockPkg, 'crunchyroll');
  assert(!inDock(c).includes('crunchyroll'), 'not moved into the dock before the answer');
  // Yes: at the end of the dock, saved
  const saves = c.saves;
  c.dockAnswer(true);
  assert.deepStrictEqual(inDock(c), ['smarttube', 'vlc', 'netmirror', 'store', 'tv', 'crunchyroll']);
  assert(c.saves > saves, 'the new order is saved');
  assert.deepStrictEqual(c.store['tvhome.dock.ask'], [], 'nothing left to ask');
}

// No: stays first behind More apps, and is never asked about again
{
  const c = tv();
  c.install('crunchyroll');
  c.dockAnswer(false);
  assert.deepStrictEqual(inDock(c), ['smarttube', 'vlc', 'netmirror', 'store', 'tv']);
  assert(c.data.order.packages.indexOf('crunchyroll') >= c.data.order.line, 'behind More apps');
  c.zone = 'grid'; c.asked = 0;
  c.detectNew(); c.dockAsk();
  assert.strictEqual(c.asked, 0, 'a No is final');
}

// a full dock never asks: the new app goes behind More apps as before
{
  const full = ['a1', 'a2', 'a3', 'a4', 'a5', 'a6', 'a7', 'a8', 'a9', 'a10'];
  const c = tv({ dock: full, more: [] });
  c.install('crunchyroll');
  assert.strictEqual(c.asked, 0);
  assert.notStrictEqual(c.zone, 'updask');
  assert.deepStrictEqual(inDock(c), full);
}

// never over another question or a sheet: it waits for the home to be calm, then asks
{
  const c = tv();
  c.zone = 'settings';
  c.install('crunchyroll');
  assert.strictEqual(c.asked, 0, 'not over Home settings');
  assert.deepStrictEqual(c.store['tvhome.dock.ask'], ['crunchyroll'], 'kept for later');
  c.zone = 'grid';
  c.dockAsk();
  assert.strictEqual(c.dockPkg, 'crunchyroll', 'asked once the home is back');
}

// an app removed before the question came up is never asked about
{
  const c = tv();
  c.zone = 'settings';
  c.install('crunchyroll');
  c.data.apps = c.data.apps.filter((a) => a.package !== 'crunchyroll');
  c.zone = 'grid';
  c.dockAsk();
  assert.strictEqual(c.asked, 0);
}

// the first start counts what is there: no question for apps the TV already had
{
  const c = tv({ seen: false });
  c.store['tvhome.apps.seen'] = undefined;
  c.detectNew();
  assert.strictEqual(c.asked, 0);
}

// Back answers No (the popup's Back handler), and the popup has the words in every language that has them
assert(source.includes('if (zone === "updask") { answerAsk(false); return; }'));
const i18n = fs.readFileSync(require('path').join(__dirname, '../tv-home/web/i18n.js'), 'utf8');
['dock_ask', 'dock_ask_sub', 'dock_ask_yes', 'dock_ask_yes_sub', 'dock_ask_no', 'dock_ask_no_sub'].forEach((k) => {
  const n = (i18n.match(new RegExp('\\n\\s+' + k + ': ', 'g')) || []).length;
  assert.strictEqual(n, (i18n.match(/\n\s+home_ask_no_sub: /g) || []).length, k + ' in every language that has the home question');
});

console.log('test_dock_ask: ok');

// Live typing from the phone remote (29 Nov 2026): every letter typed, and every letter deleted, shows on the TV
// as it happens, in order. Before, nothing reached the TV until the send button was pressed, and people waited.
import assert from 'node:assert';
import { typeSteps, liveTyper } from '../remote/src/liveType.js';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

assert.deepStrictEqual(typeSteps('', 'b'), { del: 0, add: 'b' });
assert.deepStrictEqual(typeSteps('blu', 'bluey'), { del: 0, add: 'ey' });
assert.deepStrictEqual(typeSteps('bluey', 'blu'), { del: 2, add: '' });
assert.deepStrictEqual(typeSteps('blue', 'blur'), { del: 1, add: 'r' }, 'an autocorrect swaps the end');
assert.deepStrictEqual(typeSteps('cat', 'dog'), { del: 3, add: 'dog' });
assert.deepStrictEqual(typeSteps('same', 'same'), { del: 0, add: '' });
assert.deepStrictEqual(typeSteps(null, undefined), { del: 0, add: '' });

// the steps reach the TV one at a time, in order, deletes before the letters after them
const log = [];
const slow = (what) => new Promise((r) => setTimeout(() => { log.push(what); r(); }, 5));
const typer = liveTyper({ key: (k) => slow('key:' + k), text: (s) => slow('text:' + s) });
typer('b'); typer('bl'); typer('blur'); typer('blu'); typer('bluey');
await typer.done();
assert.deepStrictEqual(log, ['text:b', 'text:l', 'text:ur', 'key:DEL', 'text:ey']);

// after Enter the phone's box empties without deleting the search on the TV
log.length = 0;
typer.reset();
typer('');
typer('x');
await typer.done();
assert.deepStrictEqual(log, ['text:x']);

// wired in: the type box sends as you type, and the send button presses Enter
const sheets = fs.readFileSync(path.join(path.dirname(fileURLToPath(import.meta.url)), '../remote/src/Sheets.jsx'), 'utf8');
const box = sheets.slice(sheets.indexOf('export const TypeSheet'), sheets.indexOf('function GuestName'));
assert(box.includes('onLive(e.target.value)'), 'every change goes to the TV');
assert(box.includes("onEnter()"), 'the send button presses Enter on the TV');
assert(box.includes('<Ic.Enter'), 'and it looks like Enter');
console.log('test_live_typing: ok');

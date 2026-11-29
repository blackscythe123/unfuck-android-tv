// Live typing (29 Nov 2026): what the phone sends so the TV's search box matches the phone's box as you type.
// From what the TV already has ("sent") to what the box shows now: delete what no longer matches from the end,
// then type the rest. tests/test_live_typing.mjs checks it.
export function typeSteps(sent, now) {
  const a = sent || '';
  const b = now || '';
  let same = 0;
  while (same < a.length && same < b.length && a[same] === b[same]) same += 1;
  return { del: a.length - same, add: b.slice(same) };
}

// Sends steps one after another, never two at once (a delete must land before the letters after it).
// send: { key(name), text(s) } returning promises. Returns a function: (now) => the promise of the last step.
export function liveTyper(send) {
  let sent = '';
  let chain = Promise.resolve();
  const typer = (now) => {
    const { del, add } = typeSteps(sent, now);
    sent = now;
    for (let i = 0; i < del; i += 1) chain = chain.then(() => send.key('DEL'));
    if (add) chain = chain.then(() => send.text(add));
    return chain;
  };
  // after Enter, or a new box on the TV: the phone's box starts empty without deleting what the TV has
  typer.reset = () => { sent = ''; };
  typer.done = () => chain;
  return typer;
}

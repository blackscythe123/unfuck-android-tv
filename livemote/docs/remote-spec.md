# Livemote: a native, fast phone remote for Couch TV

## The ask (owner, 29 Nov 2026)

"Declutter the remote. I just need a remote, a proper fast remote." Typing and arrow moves are already fast; volume
and "a lot of things" feel slow. Remove the person switch ("Person 1 / Both"), "Ask for a show", the Watch tab and
every AI feature. When the app opens it must ask which TV to control instead of detecting one and going straight
in. Speed is the point: native, not a web page in a WebView (the owner's reference is Voxa, a Rust app that is
fast because it is not Electron).

## Today (Couch Remote 1.1)

- An Android WebView around the TV's own phone page (React), served by the TV on port 5400.
- Finds TVs on the Wi-Fi: the TV announces `_couchtv._tcp` (mDNS) and the app also scans the phone's /24 for
  `/api/health` on port 5400. Opens the remembered TV, or the only one, automatically.
- Pairing: `POST /api/pair/start` shows a 6 digit code on the TV, `POST /api/pair {pin, name}` returns a token;
  every call then sends `Authorization: Bearer <token>`. Any number of phones can pair.
- The TV side already offers: `POST /api/key {key, hold}` (up/down/left/right/ok/back/home/play_pause/
  rewind/fast_forward/next/previous/captions/menu/info/input/power, digits, raw KEYCODE_*), `POST /api/text`
  (typing, now through a fast key injector), `POST /api/volume {action: up|down|mute}`, `POST /api/power
  {state}`, `POST /api/quit-app` (close the app on screen), `GET /api/now` (what app is on screen, volume
  level, playing state), `GET /api/apps` + `POST /api/launch {app}`, `POST /api/sleep {minutes}`, and a
  WebSocket `/api/ws` taking `{"key"}`, `{"volume"}`, `{"text"}` with a reply per message and live "now" events.
- Measured on the owner's TV (Sony Android TV 9, 2 GB): a key through the fast injector 20 to 40 ms server side;
  volume still goes through `input keyevent`, about 1.3 to 1.6 s per press.

## Proposed (2.0)

Native Android UI (Kotlin views, no WebView, no React), one persistent WebSocket per TV for keys, volume and
text; HTTP only for pairing, close app and power.

### Screens

1. **Pick a TV** (every launch): "Finding TVs…" list (name + address), Search again, Type an address. Tapping a
   TV opens it; the last one used is marked but never opened automatically.
2. **Pair** (first time per TV): "Show a code on the TV" + 6 digit box.
3. **Remote**:
   - Top bar: TV name (tap: back to Pick a TV), Close app (X), Power.
   - D-pad: a big touch pad (swipe = arrows, tap middle = OK) with tappable arrow edges.
   - Row: Back, Home, Play/Pause.
   - Volume: -, mute, +, holding repeats.
   - Keyboard button: a text field typing live into the TV's search box; Enter key runs the search.
   - Haptic tick on every press.

### Removed

Person switch, Ask for a show, Watch tab (Keep watching, apps grid, ideas), AI, Kids mode, designs, Home
settings links, scenes, guest name, picture mode, sleep timer, subtitles shortcut, input switch, move to
another TV.

### Server change

Volume up/down/mute through the fast injector like the arrows (falling back to the old path).

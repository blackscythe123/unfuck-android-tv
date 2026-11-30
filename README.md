# unfuck-android-tv

A clean, fast, private Android TV: a new home screen, the bloat and trackers gone, and **Livemote**, a native
phone remote that is live the moment you tap.

Built on [couch-tv](https://github.com/Seagey/couch-tv) (MIT), with these changes on top.

## What is in here

| Folder | What |
| --- | --- |
| `tv/` | couch-tv with the changes below: the on-TV app (`tv/on-tv/android`), the TV home page (`tv/tv-home/web`), the web phone remote (`tv/remote`), tests (`tv/tests`). |
| `livemote/` | **Livemote**, the native Android phone remote (Kotlin, no WebView). |

## Changes on top of couch-tv

**TV app and home**
- **Home button on Google's Android TV Home** (Sony Bravia and other plain Android TVs): the Home watch catches the
  Home key and opens the home directly, and "Use as home screen" no longer switches itself off on these TVs
  (`HomeKeyRules.catchesHomeKey`, `HomeAsk.keepAliasOn`).
- **Fast keys:** one key injector started once (`KeyPump`) instead of `input keyevent` per press: 20 to 40 ms a press
  instead of 1.3 to 1.6 s on a 2 GB TV. Arrows, volume and typing all use it.
- **Media keys through the media session:** play/pause, next, previous, rewind and fast forward reach any player app
  the way headphones and TV remotes do.
- **Close app** (`POST /api/quit-app`), **Running apps** tile in the dock with Close and Close all
  (`GET /api/running`, `POST /api/running/close`), never touching the TV's own system apps (`CloseAppRules`).
- **New apps ask** "Add <app> to your dock?" before joining the dock.
- **"Allow on the TV" pairing:** a phone asks, the TV shows Allow / Don't allow, one OK press pairs it
  (`/api/pair/ask`, `AllowRules`, `AllowActivity`).
- **Found by name on the Wi-Fi:** the TV announces itself as `_couchtv._tcp` (`Announce`).
- **Live typing** from the phone (letters and deletes as you type) and an Enter key; real app names for apps
  couch-tv does not know (SmartTube, not "Stable").

**Livemote (phone)**
- Which TV? on every launch: TVs on the Wi-Fi found by mDNS and a scan of the home network.
- The remote in the web remote's look: the show's artwork blurred behind glass buttons, show card with progress,
  previous/next (tap to skip, hold to scrub faster and faster), ±10 s, subtitles, swipe pad, Back, Home, play/pause,
  live keyboard with Enter, volume (the phone's own volume buttons work too), close app.
- Apps tab: what is running (with sizes, Close, Close all) and every TV app to open.
- TV menu: sleep timer, subtitles, input, TV settings, arrange apps, switch or forget the TV, next scene, home
  settings, turn off (hold).
- One live WebSocket per TV with automatic reconnect; presses are never saved up while the TV is away.

## Build

Needs JDK 21 and the Android SDK (platform 34).

```sh
# the TV app (couch-tv-ontv-watch.apk)
cd tv && (cd remote && npm ci && npm run build) && tv-home/android/gradlew -p on-tv/android assembleGithubWatch

# Livemote
cd livemote && ./gradlew assembleRelease
```

## Tests

```sh
cd tv && tv-home/android/gradlew -p on-tv/android testDebugUnitTest
cd tv && node tests/test_dock_ask.js && node tests/test_running_apps.js && node tests/test_live_typing.mjs
cd livemote && ./gradlew testReleaseUnitTest
```

## Licence

MIT. couch-tv is copyright (c) 2026 Seagey; the changes here are under the same licence (see `LICENSE`).

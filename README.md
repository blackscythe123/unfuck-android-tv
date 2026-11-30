<p align="center">
  <img src="docs/brand/hero.gif" alt="unfuck-android-tv: a clean, private Android TV home and Livemote, a live phone remote" width="880">
</p>

# unfuck-android-tv

A clean, fast, private Android TV: a new home screen with no ads, the bloat and trackers gone, and **Livemote**, a
native phone remote that is live the moment you tap.

Built on [couch-tv](https://github.com/Seagey/couch-tv) (MIT), with the changes below on top. Tested on a Sony
Bravia (Android TV 9, 2 GB) and an Android phone.

<p align="center">
  <img src="docs/brand/shots/home-2.jpg" alt="The home in the fog scene" width="49%">
  <img src="docs/brand/shots/home-1.jpg" alt="The home in the volcano scene" width="49%">
  <img src="docs/brand/shots/home-4.jpg" alt="The home in the alpine lake scene" width="49%">
  <img src="docs/brand/shots/home-3.jpg" alt="The home in the lake at dusk scene" width="49%">
</p>
<p align="center">
  <img src="docs/brand/shots/livemote.png" alt="Livemote, the phone remote" width="260">
</p>

## Install

From the [latest release](https://github.com/blackscythe123/unfuck-android-tv/releases/latest):

- **`unfuck-android-tv-tv.apk`** goes on the TV (with ADB from a computer: `adb install`). It is couch-tv's on-TV
  app with the Home button watch and every change below. Then follow couch-tv's
  [on-TV setup](tv/on-tv/README.md).
- **`livemote.apk`** goes on each phone. Open it, pick the TV, press Allow on the TV.

Both are signed with a development key, so Android asks to allow installing them.

## What is in here

| Folder | What |
| --- | --- |
| `tv/` | couch-tv with the changes below: the on-TV app (`tv/on-tv/android`), the TV home page (`tv/tv-home/web`), the web phone remote (`tv/remote`), tests (`tv/tests`). |
| `livemote/` | **Livemote**, the native Android phone remote (Kotlin, no WebView). |
| `docs/brand/` | The social preview, the hero above and the screenshots. |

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
- **The picture of what is playing** from the player's own media session (`MediaArt`, `GET /api/now/art`), for
  any player app that gives Android one; Couch TV switches on an empty notification listener for it and reads no
  notification.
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

## Known limits

- **Subtitles (CC)** sends Android's captions key. Apps that listen to it switch subtitles; SmartTube does not
  (tested), so use SmartTube's own subtitles button there.
- **The show card's picture** is the show's poster, else the picture the player app gives Android (a YouTube
  video's thumbnail in SmartTube), and Livemote's background takes its colours from it. A YouTube app that gives only
  the video's id gets YouTube's own thumbnail and title. An app that gives neither shows its icon.

- **Apps that don't tell Android what is playing** (NetMirror and other web players): Livemote shows the app and the
  video buttons, and presses them on the TV's screen. Some of these players only listen while their own controls
  are showing: tap the middle of the pad first to bring them up.

## Build

Needs JDK 21 and the Android SDK (platform 34).

```sh
# the TV app (with the Home watch)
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

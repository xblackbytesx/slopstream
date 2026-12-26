# Slopstream

Your subscriptions, newest first, at the best quality your device can play. One Android app
for phones, tablets and TVs (Android 11+, including the NVIDIA Shield and Google TV).

[![CI](https://github.com/xblackbytesx/slopstream/actions/workflows/ci.yml/badge.svg)](https://github.com/xblackbytesx/slopstream/actions/workflows/ci.yml)
[![Release](https://github.com/xblackbytesx/slopstream/actions/workflows/release.yml/badge.svg)](https://github.com/xblackbytesx/slopstream/actions/workflows/release.yml)
[![Latest release](https://img.shields.io/github/v/release/xblackbytesx/slopstream?sort=semver)](https://github.com/xblackbytesx/slopstream/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Android 11+](https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white)](#install)
[![Android TV 11+](https://img.shields.io/badge/Android%20TV-11%2B-3DDC84?logo=android&logoColor=white)](#install)

![Slopstream on a TV: the newest videos from the channels you follow, one tile lit by the remote](docs/screenshots/tv-videos.png)

- Only the channels you follow. No recommendations, no algorithm, no Google account.
- YouTube, Floatplane and Sauce+, each on its own (switch between them; they never mix).
  Floatplane and Sauce+ appear only once you sign in with your own membership.
- Shorts live on their own screen and never mix into your videos.
- Picks the best stream your hardware decodes (AV1, VP9, HEVC, H.264, HDR), with an
  optional cap at 2160p, 1440p, 1080p or 720p.
- A device check on first start measures decoders, display and connection speed.
- Resume where you left off, watched marks, Watch later and History.
- Favorite videos and playlists of your own: long-press a video (or use the player) and tick
  where it goes. Creators' playlists are on their channel page, next to Videos, Shorts and Live.
- TV: made for the remote. Every screen is a press or two away on the rail, Back steps back
  one level at a time, and focus always shows. The player's extras sit in one row under the
  video; hold left or right to seek faster. Refresh-rate matching.
- Phone: double-tap the sides to seek; in landscape tap the middle to pause, swipe the left
  half for brightness and the right half for volume; picture-in-picture. Videos in large
  tiles, two columns or a list, one tap on the header to switch.
- A dark theme, or true black for OLED screens.
- Every channel page can go back through the channel's whole history: "Load older videos"
  at the end of each tab fetches the next page, one press at a time.
- Download videos (YouTube, Floatplane, Sauce+) to watch offline, in any quality your device plays, or as audio
  only, which plays like a podcast: on with the screen off, with lock-screen controls, a mini
  player while you browse, and resuming where you left off. A Downloads screen shows what they take and deletes them.
- Share a video from its long-press menu or the player (phones and tablets): the plain link,
  without tracking.
- Search all of YouTube, or only the channels you follow. Recent searches sit under the search
  field, one press to run again; they stay on the device.
- The creator's description beside the video, with its chapters as buttons that jump there.
  It comes with the video, so it costs nothing and reads offline for downloads.
- Comments on YouTube, Floatplane and Sauce+, if you turn them on: loaded only when you open
  them, never stored.
- Experimental: Slopstream's own YouTube extractor (Settings, Experimental). Videos start about a
  second sooner, and every stream is checked before it plays, so a video that would stop partway
  is caught and rescued first. Downloads use it too, checked the same way before they start.
  NewPipe takes over whenever it fails.
- OLED-safe: after a few idle minutes (anywhere, including a paused or finished video) the
  screen goes black with a bouncing logo, DVD-player style. It does hit the corner.
- Import from NewPipe (subscriptions JSON or database zip) or Google Takeout
  (`subscriptions.csv`). On a TV, the import screen shows an address to open from your
  phone.
- Optional [sync server](#sync-server-optional) for one library per person across devices,
  and to send a video from your phone to the TV and use the phone as its remote.

## Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/tv-player.png" alt="The TV player: the title on top, the seek bar and one row of controls at the bottom, Description lit"></td>
    <td><img src="docs/screenshots/tv-description.png" alt="The creator's description beside the video on a TV"></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/tv-channel.png" alt="A channel page on a TV: Videos, Shorts and Live tabs"></td>
    <td><img src="docs/screenshots/tv-subscriptions.png" alt="Subscriptions on a TV: favorites pinned on top"></td>
  </tr>
</table>

<table>
  <tr>
    <td width="22%"><img src="docs/screenshots/phone-videos.png" alt="Videos on a phone, newest first"></td>
    <td width="22%"><img src="docs/screenshots/phone-videos-compact.png" alt="Videos on a phone in two columns, in the black theme"></td>
    <td width="22%"><img src="docs/screenshots/phone-subscriptions.png" alt="Subscriptions on a phone, with a filter and favorites"></td>
    <td><img src="docs/screenshots/phone-player.png" alt="The player on a phone in landscape"></td>
  </tr>
</table>

The pictures show real channels and their public videos, rendered by `make showcase` from
[`demo/`](demo/). The videos and thumbnails belong to their creators.

## Install

Get the APK from [Releases](https://github.com/xblackbytesx/slopstream/releases/latest), or
add this repository to [Obtainium](https://github.com/ImranR98/Obtainium) for updates.
Every release is signed with the same key; the release log prints its SHA-256 certificate
digest.

On a TV without a browser: enable developer options and network debugging, then
`adb connect <tv-ip>:5555` and `adb install slopstream-vX.Y.Z.apk`. Slopstream appears in the
TV's app row.

## Services

| Service | Account | Notes |
|---|---|---|
| YouTube | none | Subscriptions are kept on your device (or your sync server). Feeds come from YouTube's public RSS, playback through NewPipeExtractor. |
| Floatplane | your own paid membership | Subscriptions follow your account. Live streams show while they are on. |
| Sauce+ | your own paid membership | Pick creators from the catalog, or add them all. |

Floatplane and Sauce+ sign in through their own website login in a web view (on a TV: paste
the session from your phone). This is a stopgap until Floatplane registers a client for the
app. Sessions are encrypted with an Android Keystore key and sent only to those services and
to your own sync server. Nothing here bypasses a paywall: you see what your plan includes.

## Sync server (optional)

With [Slopstream server](https://github.com/xblackbytesx/slopstream-server) running at home,
every person in the house gets one library across their devices: subscriptions and
favorites, Watch later, playlists, progress and history, and their own Floatplane and Sauce+ sign-ins
(sign in once, on any device). The server also fetches the video lists all day, so a TV shows
a fresh grid the moment it is switched on, and changes reach an open app within seconds.
With a server, "Play on…" (in a video's menu or the player) sends a video to a player that
has Slopstream open, and the phone becomes its remote. TVs are players from the start; any
device can be one (Settings, Sync server, or the server's Devices page), and the button shows
only when there is another player to send to. Set a player to Everyone on the Devices page to
let the whole house send to it; each person's progress stays theirs.
Connect in Settings, Sync server: the TV shows a code to type on the server's website.
Without a server the app works on its own.

## Build

Everything runs in Docker:

```
make test         # offline tests
make smoke        # live checks against YouTube
make smoke-floatplane  # read-only report from your Floatplane account (see AGENTS.md)
make keystore     # once: your release key and keystore.properties (see Release signing)
make release      # the APK to use: build-output/slopstream-release.apk
make install      # adb install the release APK
make build        # debug APK for development only (slow; id ...slopstream.debug)
make screenshots  # phone and TV renders in build-output/screenshots/
make showcase     # the README's pictures from demo/ (python3 demo/fetch.py first)
```

### Release signing

`make keystore` creates `keystore/release.jks` and a git-ignored `keystore.properties`, so
`make release` signs with the same key as the GitHub releases and installs over them, and
Obtainium keeps updating a locally built install. If the key already exists, it asks for the
key's password and writes only `keystore.properties`; compare the SHA-256 it prints with the
one in a release log. If you write `keystore.properties` by hand, double every backslash in
the password. For releases from GitHub Actions, set the repository secrets
`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` (`slopstream`) and
`RELEASE_KEY_PASSWORD`. Back up the keystore and its password: without them, every install
must be removed before it can take an update.

Design decisions and invariants: [AGENTS.md](AGENTS.md).

## Licence

Slopstream, a subscriptions-only video player for Android phones and TVs.
Copyright (C) 2026 xblackbytesx

This program is free software: you can redistribute it and/or modify it under the terms of
the GNU General Public License as published by the Free Software Foundation, either version 3
of the License, or (at your option) any later version. See [LICENSE](LICENSE).

Built on:

- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0-or-later) by
  the NewPipe team, with jsoup (MIT), nanojson (MIT/Apache-2.0), Rhino (MPL-2.0) and
  protobuf-javalite (BSD-3-Clause).
- The PoToken code in `app/.../potoken/` and `po_token.html`, ported from
  [NewPipe](https://github.com/TeamNewPipe/NewPipe) (GPL-3.0-or-later).
- [Anton](https://github.com/googlefonts/AntonFont) by The Anton Project Authors (SIL Open
  Font License 1.1, shipped in the app as `assets/licenses/Anton-OFL.txt`) for the
  screensaver logo.
- AndroidX, Jetpack Compose, Media3 (ExoPlayer), Room, Hilt, OkHttp, Coil and kotlinx
  (Apache-2.0).

Not affiliated with YouTube, Google, Floatplane Media or Sauce+.

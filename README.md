<img src="docs/brand/banner.svg" alt="IPTV" width="320">

# IPTV

**A live-TV-only IPTV player for Android TV, built around a remote control.**

The app is called IPTV. It is a personal fork of [OpenTV](https://github.com/opentvproject/opentv), based on version 0.14.4.
It drops everything that isn't live TV, along with the phone and tablet layouts, and rebuilds the
guide to work more like a cable box.

[![Build](https://github.com/jjjwelch/opentv-custom/actions/workflows/build.yml/badge.svg)](https://github.com/jjjwelch/opentv-custom/actions/workflows/build.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

**[Download the latest APK](https://github.com/jjjwelch/opentv-custom/releases/latest)** ·
[Setup guide](SETUP.md) · [Changelog](CHANGELOG.md) · [Privacy](docs/PRIVACY.md)

It is a player only. It comes with no channels or playlists; you add your own. There is no account,
no subscription and no server behind it.

> **Want movies, series, recording, device sync or a phone app?** Those were removed here. Use the
> [original OpenTV](https://github.com/opentvproject/opentv) instead.

## What's different from OpenTV

| | OpenTV 0.14.4 | This fork |
|---|---|---|
| **Devices** | TVs, phones and tablets | Android TV with a remote |
| **Content** | Live TV, movies, series, add-ons | Live TV, plus catch-up where the provider has it |
| **Recording** | To the device, USB or a NAS | Removed |
| **Profiles and device sync** | Yes | Removed |
| **App opens on** | The guide | The channel you were last watching |
| **Channel order** | The playlist's order | Channel number (`tvg-chno`), lowest first |
| **Navigation** | Side menu | Icons above the guide, with remote shortcuts |
| **Color themes** | 4 | 23 |

### Guide

- Shows a set number of whole rows, 7 by default, or anything from 4 to 10.
- The cursor stays in the middle while channels scroll past it. Up on the first channel wraps around
  to the last, and Down on the last wraps to the first.
- Channels show their number and logo. The name appears only when there is no logo.
- Highlighting a later program shows its time, description and when it starts.
- The cursor starts on the program that's on now. Up and Down on a program stay in the same time slot.
- OK on a program changes the channel and goes full screen. OK on a channel box changes the channel in
  the video window and stays in the guide.
- Channels with no guide info can be highlighted and selected the same way.
- Five menu styles: Frosted glass, Aero glass, Sci-fi glass, Clear overlay (the channel fills the screen
  behind the guide, Search and Settings) and Solid. The glass styles take their background from the color theme.
- Live clock and 12-hour times.
- Holding Up or Down no longer freezes the app.

### Remote control

- The Guide button and the four colored buttons work from any screen. Each can be changed in
  **Settings → Remote buttons**, which also shows the code of the last button pressed.
- Each icon above the guide shows the color of its button.

| Button | Default job |
|---|---|
| Guide | Open the guide |
| Red | Categories |
| Green | Search |
| Yellow | Refresh |
| Blue | Settings |
| Left, from the channel list | Up to the video window, then Right for the icons |
| Right or Back, from Categories | Close the panel and return to the icons |
| Number keys, in the guide | Jump the cursor to that channel number |
| Info or Menu, in the guide | Channel options |
| Hold OK, on a channel | Channel options |
| Hold OK, on a program | Program options: reminders, catch-up |

### Windows and Linux

The same app, with the same screens, also builds for PCs. It takes the Android app's own source files and
plays video with [mpv](https://mpv.io). Test builds are on the
[desktop-test pre-release](https://github.com/jjjwelch/opentv-custom/releases/tag/desktop-test); the
code is in [`desktop/`](desktop). Put a playlist (`.m3u`) beside the program and it is loaded on first start.

| Key | Job |
|---|---|
| Arrows, Enter, Esc | The remote's arrows, OK and Back. Hold Enter for options |
| F1 to F5 | Guide, Categories, Search, Refresh, Settings |
| G | Guide, and back to the channel |
| U | Play a stream address typed or pasted in, without adding it to the channels |
| Page Up / Page Down | Channel up and down |
| F or F11 | Full screen |
| + / - / M | Volume and mute |

### Playback and settings

- Opens on the last channel watched, full screen. Back goes to the guide. This can be turned off in
  **Settings → Display & playback → Resume last channel on startup**.
- Leaving the app stops the video, so nothing keeps playing behind the home screen.
- The channel keeps playing in a small window on the settings pages.
- Leaving a settings page returns the cursor to the item that opened it.
- US English spelling throughout.

The [changelog](CHANGELOG.md) lists every change by version.

## What it keeps from OpenTV

- **Sources:** Xtream Codes logins, M3U/M3U8 playlists and Stalker portals, with more than one
  provider at a time.
- **Guide data:** XMLTV guides that refresh in the background. A failed refresh keeps the old guide.
- **Channel tools:** favorites, categories, hiding, search, and a channel manager you can open in a
  browser on your phone or laptop.
- **Player:** subtitles, audio tracks, quality and aspect ratio, sleep timer, picture-in-picture, and
  hand-off to an external player such as VLC.
- **Everything else:** program reminders, a parental PIN, playback diagnostics, translations, and an
  update check that points at this fork's releases.

## Install

You need an Android TV device running Android 6.0 or newer. This fork is made for one Android TV box
and has not been tested on a wide range of devices.

1. Download `iptv.apk` from the [latest release](https://github.com/jjjwelch/opentv-custom/releases/latest).
2. Install it on the TV, either with a file manager or from a computer:

   ```
   adb connect <tv-ip-address>
   adb install -r iptv.apk
   ```

3. Add your provider or playlist when the app opens. [SETUP.md](SETUP.md) covers this step by step.

> **Already have the original OpenTV?** Uninstall it first. Both use the same app ID but different
> signing keys, so Android won't install one over the other. Uninstalling erases its settings.

## The scheduled guide

A [GitHub Action](.github/workflows/guide.yml) builds a small XMLTV guide every 2 hours for the
channels listed in [`epg/channels.json`](epg/channels.json) and publishes it on the
[`epg` branch](https://github.com/jjjwelch/opentv-custom/tree/epg). It exists because the full public
guides are large for a TV box to process.

The list matches the maintainer's own playlist, so it will only be useful to you if you edit it.
[docs/GUIDE.md](docs/GUIDE.md) explains how.

## Build it yourself

You need JDK 17 or newer and the Android SDK (API 35).

```bash
git clone https://github.com/jjjwelch/opentv-custom.git
cd opentv-custom
./gradlew test
./gradlew assembleGithubDebug
```

The APK lands in `app/build/outputs/apk/github/debug/`. [docs/RELEASING.md](docs/RELEASING.md) covers
how releases are made, and [docs/README.md](docs/README.md) lists the rest of the documentation.

## Credits

OpenTV was created by [the OpenTV project](https://github.com/opentvproject/opentv) and its
contributors, and most of the code here is theirs. This fork is not affiliated with or endorsed by
them. Please report problems with this fork here, not to them.

If you find the app useful, consider supporting the original author through
[GitHub Sponsors](https://github.com/sponsors/legionnaireneyland). The donation links inside the app
go to them too.

The changes in this fork were directed by its maintainer and written with Claude, Anthropic's AI
assistant. The original project was built the same way.

## License

[GPL-3.0-or-later](LICENSE), the same as OpenTV. See [NOTICE](NOTICE) for attribution and third-party
components.

IPTV is a media player. It includes no channels, playlists or links to any, and you are
responsible for having the right to watch what you add to it.

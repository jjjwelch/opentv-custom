# Privacy

This page covers IPTV, the [opentv-custom](https://github.com/jjjwelch/opentv-custom) fork of OpenTV.

The app collects nothing. There is no analytics SDK, no crash reporter and no telemetry, and the
project runs no servers.

This page lists **every** network destination the app can reach and what triggers each one, so
"it collects nothing" is checkable rather than a claim. It was last reconciled against the code
in `app/src/main/java/app/opentv/` at v0.14.4-21.

## What is stored, and where

Everything lives in this app's private storage on your device:

- Your provider's address, username and password (plaintext, see below)
- The channel list downloaded from your provider
- The guide (EPG)
- Your favorites, hidden channels, reminders, settings and the last channel you watched
- Playback history used by *Playback diagnostics*
- A hashed parental PIN (never the PIN itself)

None of it is uploaded to the project. There is no account and no project server to upload it to.

### Android Backup is disabled

`android:allowBackup="false"`, with `fullBackupContent` and `dataExtractionRules` excluding every
domain. Android's own Auto Backup (and the device-to-device transfer on Android 12+) would
otherwise copy this private storage — provider credentials included — to the user's Google Drive.
That is the one route by which those credentials could leave the device without the user asking,
so it is closed.

### Plaintext credentials, and why

The provider password is stored as written, in the app's SQLite database. It is protected by
Android's per-app sandbox, not by encryption at rest. The app does not encrypt it because the
key would have to live on the same device, which moves the problem rather than solving it; a proper keystore-backed store is the known next step.
What it does mean: **on a rooted device, or with physical access to an unlocked one, that
password is readable.** Treat the box accordingly.

## Every destination the app can contact

| Destination | When | What leaves the device |
|---|---|---|
| **Your provider** (Xtream Codes, M3U URL, or Stalker portal) | On every channel list, guide and stream fetch | Your credentials, as the protocol requires |
| **The address of each channel logo** | When the logo loads, unless it is a file on the device | Only the image request |
| **Your playlist's guide address** | When the guide refreshes, about every 3 hours | The guide request |
| **`api.github.com`** | When the app opens, at most once every 6 hours, and when you select *Check for updates* in About | A request for this fork's latest release. No account, no identifier |
| **`github.com`** | Only when you choose to install an update | The APK download |
| **`api.themoviedb.org`, `image.tmdb.org`** | Only if you add your own TMDB API key (left over from OpenTV's movie features) | The title/year being looked up and **your** key |
| **`epgshare01.online`, `raw.githubusercontent.com`** | Only if a built-in guide is enabled — which now requires you to accept a suggestion | The XMLTV request. No account, no identifier |
| **`speed.cloudflare.com`** | Only when you run the internet test in *Playback diagnostics* | A download of throwaway test data, to measure your connection. No account, no identifier |
| **Phones and computers on your own network** | Only while *Manage on phone or laptop* or phone setup is open | See below |
| **`paypal.com` / `github.com/sponsors`** | Only if you select a donate button | Nothing; it is an ordinary browser intent |

There is no third-party SDK in the APK beyond the libraries any Android app ships (AndroidX,
Media3/ExoPlayer, OkHttp, Room). None of them phone home on their own in this configuration.

### Guide feeds are opt-in

Earlier builds inferred a region from channel names and **switched the matching free guide on by
itself**, which meant a download from a third-party host the user never chose. Detection now only
produces a suggestion, shown in Settings → TV guide with *Turn it on* / *Not now*. No suggestion,
no request.

### The phone/laptop manager

The page is served by the TV itself, only on your network and only while its screen is open. It uses
a random high port and a short-lived token, refuses requests from non-private addresses, closes after
a period of inactivity, and sends `Cache-Control: no-store` on the page that handles credentials. Your provider
password is typed in that page and goes straight to the device on your LAN.

## Cleartext HTTP

The app allows plain HTTP (`usesCleartextTraffic="true"`). The overwhelming majority of IPTV
panels are HTTP-only; refusing them would make the app useless for most of the people it is for.

Be aware of what that means: **on an HTTP connection, your provider username and password are
sent unencrypted**, and anyone able to observe the network between you and your provider can read
them. This is a property of how these services are built, not of this app. If your provider offers
an HTTPS endpoint, use it.

## Uninstalling

Removing the app removes the database, the preferences and everything in them. Because backup is
disabled, there is no copy to restore.

## Reporting a privacy problem

Contact the maintainer through [their GitHub profile](https://github.com/jjjwelch). Never post your
provider's address, username or password publicly.

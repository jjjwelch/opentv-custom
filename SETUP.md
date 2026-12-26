# IPTV setup guide

How to get this fork running on an Android TV device. For what the app does, see the
[README](README.md).

## 1. Install the app

If the original OpenTV is installed, uninstall it first. The two are signed with different keys, so
Android won't install one over the other.

Download `iptv.apk` from the
[latest release](https://github.com/jjjwelch/opentv-custom/releases/latest), then use one of these:

- **From a computer:** turn on network or USB debugging in the TV's Developer options, then run:

  ```
  adb connect <tv-ip-address>
  adb install -r iptv.apk
  ```

- **On the TV:** copy the APK over with a USB drive or a file manager and open it. Android will ask
  you to allow installs from that app.

Later versions install over the top and keep your settings. The app also checks this repository for
new releases and offers to install them.

## 2. Add your channels

On first launch the app shows a QR code, so you can type your details on a phone connected to the same
network. You can also enter them on the TV. It accepts:

- **Xtream Codes:** server address, username and password
- **M3U playlist:** a web address, plus a guide address if the playlist doesn't include one
- **Stalker portal:** portal address and MAC address

To add or change one later, go to **Settings → Providers**.

### Playlist fields that matter

| Field | What it does |
|---|---|
| `tvg-chno` | Channel number. The guide is sorted by it. |
| `tvg-id` | Matches the channel to its guide data. |
| `tvg-logo` | The logo shown in the guide. |
| `group-title` | The category it appears under. Separate several with semicolons, as in `series;comedy`. |
| `x-tvg-url` (first line) | The guide address. |

### Keeping logos on the TV

Logos load faster from the device than from the web. Copy them into the app's folder:

```
adb push logos/. /sdcard/Android/data/app.opentv/files/
```

Then point each channel at its file:

```
tvg-logo="file:///sdcard/Android/data/app.opentv/files/logo_example.png"
```

Uninstalling the app deletes this folder.

## 3. Set up your remote

The Guide button opens the guide. Red, Green, Yellow and Blue open Categories, Search, Refresh and
Settings.

To change one, go to **Settings → Remote buttons**, select a job, then press the button you want.

If a button does nothing, press it on that page and look at **Last button pressed**. If the line
doesn't change, the TV is keeping that button for itself and the app never receives it.

## 4. Settings worth knowing

These are under **Settings → Display & playback**:

- **Guide rows on screen:** 4, 5, 6 or 7.
- **Color theme:** 23 to choose from.
- **Resume last channel on startup:** turn this off to open on the guide.
- **Live preview in the guide:** turn this off if the guide stutters on a slower box.

If a channel buffers, **Settings → Playback diagnostics** helps show whether the cause is your
connection, the provider or the stream.

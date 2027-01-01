# Changelog

Versions numbered `0.14.4-1` and up are this fork, [opentv-custom](https://github.com/jjjwelch/opentv-custom).
Version `0.14.4` and everything below it is the original [OpenTV](https://github.com/opentvproject/opentv).

## 0.14.4-34

- The main Settings menu has the same layout as its pages: the picture stays on the left and the list
  scrolls beside it at the full height of the screen.

## 0.14.4-33

- **The picture stays put on the settings pages.** The video window, title and buttons keep their place
  on the left, and the settings scroll beside them at the full height of the screen.
- In Clear overlay, the bar at the top of the settings pages stays put in the same way.

## 0.14.4-32

- **The channel now keeps playing on the remaining settings pages:** adding or editing a provider, phone
  setup, the diagnostics channel picker and Optimize streams. In a window, or behind the whole page in
  Clear overlay.
- On Optimize streams the picture stops while a test run is going, because the tests wait for as long
  as anything is playing. It comes back when the run ends.

## 0.14.4-31

- **New Search screen.** The channel you're watching keeps playing in a window above the keyboard, and
  the matches use the full height of the screen. Back from a result returns to the same search.
- **Clear overlay: Search and Settings appear over the full-size picture,** like the guide. One picture
  stays behind all three, so moving between them doesn't interrupt it.
- The main Settings menu fills the screen in two columns in Clear overlay.

## 0.14.4-30

- **Guide rows on screen now goes up to 10.** Where rows get thin, titles take one line instead of two.
- **Clear overlay: more room for the program info.** Larger channel and program lines, and a two-line
  description across the full width.

## 0.14.4-29

- **Clear overlay: the guide fills the screen.** The Watch button, description, day arrows and icons
  share one slim bar at the top, and the channel rows use all the height below it.

## 0.14.4-28

- **Aero glass** menu style: glossy panels with light edges, over the same background as Frosted glass
  and in the color theme's colors.

## 0.14.4-27

- **Sci-fi glass** menu style: square panels with corner brackets and its own lettering, over the same
  background as Frosted glass. It follows the color theme too.
- **Clear overlay** menu style: the channel fills the screen behind the guide. Clear overlay darkness
  sets how much of the picture shows through.
- Both are in Settings → Display & playback → Menu style.

## 0.14.4-26

- Typing the number of the channel the cursor is already on keeps hold-OK and Info working there.

## 0.14.4-25

- **The guide opens with the cursor on the program,** not the channel box: when the guide opens, when
  you come back from full screen, after typing a channel number and after picking a category.
- **OK on a channel box changes the channel and stays in the guide.** It plays in the video window.
- **OK on a program changes the channel and goes full screen.** Hold OK for the program's options
  (reminders, switching to it when it starts, catch-up), which a short press used to open.
- **Channels with no guide info can be highlighted** like any program, so the cursor no longer moves
  over to the channel box on them.
- Info and Menu open the channel's options from its programs too.
- The cursor stays put when new guide listings load.

## 0.14.4-24

- **Frosted glass menus.** See-through panels over a soft background, in the guide, Categories and
  Settings. The background is made from your color theme, so each theme gets its own. Choose Frosted
  glass or Solid in Settings → Display & playback → Menu style.
- **Seven guide rows** is the new standard (4, 5 and 6 are still there).
- **Up and Down on a program go straight up and down.** The cursor keeps to the same time slot and the
  timeline stays put, instead of drifting right past long shows.

## 0.14.4-23

- **Type a channel number in the guide** and the cursor jumps to that channel. It goes at once after
  four digits or when you press OK, and after two seconds otherwise. What is playing doesn't change.
- If that channel isn't in the category being shown, the guide switches to All channels first.

## 0.14.4-22

- **A channel can be in several categories.** `group-title="series;comedy"` in a playlist now lists the
  channel under both Series and Comedy, instead of making a category called "series;comedy".
- **Favorites, renames and hidden channels survive an ID change.** When a playlist gives a channel a new
  `tvg-id` but the stream stays the same, the app keeps your settings for it.
- Categories that are no longer in the playlist are removed.

## 0.14.4-21

- **The new name is used everywhere else too:** the download is now `iptv.apk`, and the release notes,
  documentation, install page and code comments say IPTV. The app ID is unchanged, so this still
  installs over earlier versions.

## 0.14.4-20

- **Rounded corners** on the TV banner and on the stripes in the icon.

## 0.14.4-19

- **The app is now called IPTV**, with a new icon and TV banner: a play button made of guide rows, the
  middle one highlighted. It installs over earlier versions and keeps your settings.

## 0.14.4-18

- **Settings remembers your place.** Leaving a settings page puts the cursor back on the item that
  opened it, instead of at the start of the menu.

## 0.14.4-17

- **The app opens on the channel you were last watching**, full screen, instead of the guide. This
  includes coming back after Home, another app or the TV sleeping. Back opens the guide. To turn it
  off: Settings → Display & playback → Resume last channel on startup.
- **Coming back to a full-screen channel restarts it.** Its stream is stopped when you leave the app.
- **The guide's cursor stays in the middle** while the channels scroll past it, still in whole rows.
  It only leaves the middle near the top and bottom of the list.

## 0.14.4-16

- **Left from the channel list** (not Right) jumps up to the video window at the top of the guide;
  Right from there reaches the header icons, and Down goes back into the guide. Right from a channel
  moves into its program listings again.

## 0.14.4-15

Not released. 0.14.4-16 replaced it and uses Left instead.

- **Right from the channel list** jumps up to the video window at the top of the guide; Right again
  reaches the header icons, and Down goes back into the guide.

## 0.14.4-14

- **Right (or Back) from the Categories panel** now reliably lands on the Categories icon at the top
  of the guide; it keeps trying until the icon has focus.
- **The focused header icon is highlighted** with a filled circle, so you can see where you are.

## 0.14.4-13

- **Remote buttons:** the button you press is now picked up before any screen can take it, and the
  page shows the last button the app received (name, key code and scan code), so any remote's
  buttons can be checked.

## 0.14.4-12

- **Leaving the app stops the video.** Home, switching apps or the TV sleeping stops the picture and
  sound; it no longer keeps playing in a floating window behind the launcher.
- **Android TV only.** Phone and touchscreen layouts, Interface mode and profiles are removed.
- **Live TV keeps playing in Settings.** Every settings page shows the channel in a window at the top
  left with its Watch button; Channel manager and Manage on phone are laid out around it.
- **Settings → Remote buttons.** Pick which remote button does each job. Defaults: Guide opens the
  guide; Red = Categories, Green = Search, Yellow = Refresh, Blue = Settings. They work from any screen.
- **Guide header:** the profile button is gone; a Categories icon is added; each icon shows its
  remote button's color above it.
- **Categories** opens only from its icon (or its remote button), never at launch. Right or Back
  closes it and returns to the header icons. The panel is narrower.

## 0.14.4-11

- **Watch goes back to what's playing.** Selecting the video window (or its Watch button) opens the
  channel playing in it, not the one highlighted in the guide.
- **Categories settings are TV-only.** The Shows and Movies tabs are gone.
- **"Sync watch history" removed**, with its device-to-device sharing code and its text in every
  language.

## 0.14.4-10

- **US English spelling** throughout the app and the browser channel manager: favorite, program,
  license, optimize, organize, catalog, canceled.
- **14 more color themes:** Teal, Cyan, Sky blue, Indigo, Lavender, Magenta, Pink, Coral, Crimson,
  Gold, Lime, Mint, Brown and Slate (Settings → Appearance → Color theme).

## 0.14.4-9

- **Fixed the guide freezing (and Android closing the app) when Up or Down is held.** Held keys
  now move the guide one channel per frame directly, and presses that arrive while a move is
  still finishing are dropped rather than queued. The no-animation scrolling from 0.14.4-8 is gone.
  While held, the highlight moves down the channel column; single presses work as before.

## 0.14.4-8

- **Smoother guide scrolling.** A single press glides one row; holding Up or Down steps row to row
  without animation so it keeps up with the remote. The guide no longer tracks stream-strength data
  it no longer shows, which was redrawing every row.
- **Channel number before the name** at the top of the guide.
- **New setting: Guide rows on screen** (4, 5, 6 or 7) under Settings → Appearance.

## 0.14.4-7

- **The guide keeps five whole rows while scrolling.** It now moves one row at a time instead of
  keeping the highlighted row part-way up the screen.
- **The Watch bubble shows the number of the channel playing in the video window**, not the one
  highlighted in the guide.

## 0.14.4-6

- **Five whole rows in the guide.** Row height follows the screen, so there are no part-rows above
  or below.
- **Holding Up or Down stays in the guide.** It no longer overshoots into the video and icons above.
- **Upcoming programs are described.** Moving onto a later show puts its time, title, description
  and when it starts in the panel at the top.
- **Live clock** in the corner above the channel numbers.
- **12-hour times** (4:00 PM) everywhere.
- **The Watch bubble shows the channel number**, e.g. "Watch 296".
- The guide refreshes in the background every 3 hours instead of 6.

## 0.14.4-5

- **Fixed "is not a valid server address" for playlist guides.** A playlist provider with an empty
  or mistyped guide address no longer treats the playlist file as a server. A guide address typed
  without `https://` now works, spaces around it are ignored, and an address that still can't be
  used is replaced by the one the playlist declares on its next refresh.

## 0.14.4-4

- **No signal badges in the guide.** The colored stream-strength score next to channels is gone.
- **Four-digit channel numbers show in full.** The number column was too narrow, so 1101 read as 110.

## 0.14.4-3

- **The side menu is gone.** Search and the profile button move to the guide's top-right corner,
  which now reads Search, Refresh, Profile, Settings. The Categories panel is the only thing down the
  left edge, and the guide takes the full width when it's closed.
- **"Live TV" above the category list is now "Categories".**
- **Logos replace names in the guide.** A channel with a logo shows its number and a larger logo;
  the name only appears when there's no logo or it fails to load.
- Up from the top of the Categories list jumps to the header icons (Up on the first channel still
  wraps to the bottom).

## 0.14.4-2

- **Live TV is all this app does.** The Library, My View, Movies, Shows, add-ons and downloads are
  gone; search finds channels only, and movies and series are never synced. Catch-up still plays.
- **Recording is removed** — recording, scheduling, series links, the Recordings list, Recording
  settings, NAS/USB storage and NAS sync. (The empty recordings table stays in the database so an
  existing install upgrades without a migration.)
- **The guide opens on All channels.**
- **Settings is in the guide's top-right corner**, where the record button was. The "+" button there
  is gone (add a provider from Settings → Providers).
- **Wrap-around:** Up on the first channel jumps to the last, and Down on the last jumps to the first.
  Holding the key stops at the edge.
- **More color themes:** Red, Yellow, Green, Orange and Purple join the existing ones.
- The app creates its own files folder on first launch, so a playlist can be copied in over ADB
  straight away.

## 0.14.4-1

- The guide now lists channels by their playlist channel number (`tvg-chno`), lowest first. Renumbering a playlist re-sorts the guide on the next refresh, instead of keeping each channel's old position. Channels without a number follow in playlist order, as before.
- About, update checks and source links point at this repository.

# Original OpenTV

## 0.14.4

- **The player is properly full screen on phones.** The status bar and the navigation line now
  hide while a channel, film or episode is playing, and come back when you leave the player.
  Swipe in from the edge to peek at them. (#67)
- **Small phone screens are tidier.** In settings, the Done button drops onto its own line
  instead of being squeezed beside a long title, and rows of buttons and tabs (Categories,
  Providers, Sync) wrap rather than breaking words letter by letter. With the phone on its side,
  the menu down the left shows its tabs again. (#68)
- **Channel manager works on a phone.** Held upright, it now has a search box, sources and
  categories to swipe through, and the channel list at full width. TVs and tablets keep the
  two-column layout.

## 0.14.3

- **A recording that was cut short no longer gets stuck as "recording".** If OpenTV was closed
  or the device restarted mid-recording, the leftover entry could keep channel previews switched
  off and show "Recording in progress" for good. OpenTV now tidies these up on start: what was
  saved is kept as a finished recording, and an empty one is marked as failed. Stopping a stuck
  recording from the list works too. (#31)

## 0.14.2

- **Protected channels play (JioTV-style playlists).** Playlists that give a channel ClearKey keys
  or a licence server with `#KODIPROP` lines now play, as do the per-channel headers set with
  `#EXTVLCOPT`, `#EXTHTTP` or `url|Header=value` (User-Agent, Referer, cookies). Widevine licence
  servers are passed on too. Recording, downloads, stream tests and external players get the
  same headers. (#13)
- **A channel that won't start can't freeze the player.** If a stream hasn't started after 30
  seconds, OpenTV stops trying and says so, with Try again. DRM failures get a plain message
  instead of an error code.
- **Favourite channels straight from search.** Each search result has a star; tap it (or
  long-press the result) to add or remove the channel from Favourites. (#60)

## 0.14.1

- **A Compact interface size.** Settings → Display & playback → Interface size now has
  **Compact** (92%) between Small and Recommended, for TVs where Small is a step too far. (#27)
- **Better on tablets, foldables and phones with gesture bars.** Content no longer slides under
  the status or navigation bars, the category list stays reachable by touch, and the guide drops
  its preview card when the screen is too narrow for it.
- **Built for Android 16.** OpenTV now targets the latest Android version, as Google requires.
- **Coming to Google Play.** OpenTV is in testing on the Play Store. The Play version has the same
  features but updates through Play instead of the in-app updater, and has no donation links.
  Installs from GitHub keep updating from GitHub as before. Moving between the two needs an
  uninstall first, because Play signs apps with its own key.
- The privacy policy now covers the Play build and lists the speed test server used by
  stream diagnostics.

## 0.14.0

- **Downloads survive a dropped connection and an app restart.** Providers cut long transfers
  part-way all the time; a download now carries on from the byte it reached instead of failing
  and binning what was saved. The same goes for the app being closed or updated mid-download:
  it picks the file up where it stopped, on this device, a USB drive or a NAS. If the provider's
  login was edited after a download was queued, it is fetched with the login as it is now.
- **Use the TV's own keyboard, if you'd rather.** Settings → Display & playback → Typing swaps
  OpenTV's on-screen keyboard for your device's in search and name boxes — the way to other
  alphabets, lower case and voice typing. (#33)
- **Search ignores accents and case in every alphabet.** "pokemon" finds "Pokémon", "orumcek"
  finds "Örümcek", and Turkish dotted and dotless i all match each other. (#33)
- **Text boxes behave with a remote.** Moving through a form no longer opens the keyboard on
  every box: the box you are on is clearly highlighted, OK opens the keyboard, and Back or
  Up/Down closes it and moves on.
- **Back closes the stream stats panel** instead of leaving it stuck over every channel.
- **Choose what each provider brings in, or switch one off.** Settings → Providers now has a
  Provider on/off switch and Channels / Movies / Series buttons for each provider. Left-out
  content disappears from every list and search straight away, keeping favourites and renames for
  when it's turned back on, and isn't downloaded on refresh. (#53)
- **No more dead "Fix" button for background recording.** Google TV devices such as Chromecast
  have no battery optimisation screen to open, so the button did nothing. OpenTV now spots
  that and says so, and stops asking when you start a recording.
- **Audio can be turned off.** The in-player **Audio** picker (live and VOD) now has an **Off**
  entry alongside the stream's audio tracks, for watching with the sound from somewhere else or a
  stream whose audio track is broken. Tuning to another channel brings audio back. (thanks
  @jagjordi)
- **Back from full-screen TV lands on the channel you were watching**, and the guide's preview
  carries on with the same stream instead of reloading it: the guide and the player now share
  one player. Hold OK on a channel for its menu (watch, favourite, external player, record); a
  short OK watches. Settings → Display & playback chooses whether the preview keeps the current
  channel or follows the highlight. (thanks @Datacus1, #6, #8)
- **Favourite from the player.** A star on the control bar adds or removes the channel you're
  watching, every quality of it at once. (thanks @nedarta, #40)
- **Original or merged channel lists, external player, CH+/CH− keys.** Choose whether a playlist
  keeps every channel and name as written or folds quality variants together (merged stays the
  default); play channels in VLC or MX Player by default; CH+/CH− change channel and can be
  swapped; channel up/down wraps round; hold OK on a category in the rail to hide it.
  (thanks @neutr0nslayer, #15)
- **Organise categories, My Views, more control over films.** Hide and reorder Live TV, Movies and
  Shows categories (Settings → Categories); Movies and Shows get a category rail; My Views keeps
  continue-watching and watched titles per profile; films and episodes take external SRT, VTT,
  SSA/ASS and TTML subtitles and offer the next episode; colour themes, interface size and an
  in-app language choice. (thanks @mithunskumar, #42)
- **Catch-up for M3U playlists.** Playlists that describe their archive (catchup, catchup-source,
  Flussonic, Xtream-style) now offer "Watch from start" on finished programmes, timed on the
  provider's own clock. Also: a playback buffer size, a software-decoder option for boxes whose
  hardware decoder misbehaves, a TV / phone interface mode, how many days of guide to keep, and a
  Turn off button in the film player. (thanks @T3lo5, #20, #21)
- **Load an M3U playlist from a file** on the device, for playlists you build yourself or a
  tablet too old to fetch one over HTTPS. (thanks @Keldarne, #18, #28)
- **Provider passwords stay on the device.** Android cloud backup no longer copies the app's
  data, which held provider and NAS logins. (thanks @Amaru221, #39)
- **Focused buttons are easy to see** on every settings screen, even on a projector.
  (thanks @sekmo, #24, #38)
- **A cancelled recording no longer stays stuck as "recording".** (thanks @Datacus1, #7)
- **Live HLS keeps a safer distance from the live edge** and learns, per channel, to sit further
  back after a stall. (thanks @Datacus1, #5)
- **Newer video player (Media3 1.11).** (thanks @Datacus1, #4)

## 0.13.0

- **Portrait mode on phones.** Hold the phone upright and OpenTV now lays itself out for it: a
  top bar with search, profile and settings, the categories as a strip you swipe sideways, a
  channel list with what's on now, and the Live TV / Movies / Shows / Library tabs along the
  bottom. Film and show pages, search, settings and the first-run screens all fit the narrow
  screen. Anything that plays — a channel, a film, an episode — turns the phone to landscape
  for the full screen and turns back when you leave. TVs and tablets are unchanged. (#49)
- **Downloads: choose the copy, see the size, take a whole season.** Download on a film now asks
  first, showing the file's real size and the space free on the device; when your provider lists
  the film in more than one quality (4K, FHD, HD, SD) each copy is offered with its own size, so
  you can take the small one for a phone. A show's page gains **Download season** beside each
  season, with an estimate for the lot. Downloads now run one after another rather than all at
  once, so a season doesn't trip a provider's one-connection limit, and removing a download
  while it is still running stops it. Files are saved exactly as the provider sends them, so
  audio and subtitle tracks inside the file keep working offline. (#50)
- **Downloads go where your recordings go — this device, a USB drive or a NAS.** The download
  box now says where the file will be saved and how much room that place has (a network share
  and a USB drive report their own free space), and selecting it opens the storage setting to
  change it. Each episode on a show's page shows whether it is downloaded or on its way, and
  Download season only counts and fetches the ones you don't have yet.
- **Open a search from outside the app.** `opentv://search?q=…` opens OpenTV's search with the
  words already filled in, which lets a voice-search helper (or any launcher or automation app)
  send "search for …" straight to it. (#48)

## 0.12.0

- **Playback diagnostics: find out why it buffers, and get moved to a stream that doesn't.**
  Every channel you watch is now measured in the background — how long it took to start, how often
  it buffered, how often the provider dropped the connection, whether the picture jumped back and
  replayed, whether the stream arrived with pieces missing. **Settings → Playback diagnostics**
  turns that into plain answers: a neutral internet speed test, a response test of each provider's
  server, a per-provider scorecard, and a verdict that says whose side the problem is on ("your
  internet is fine — this provider is not keeping up"). **Test every copy** downloads a few
  seconds of each copy of a channel across all your providers and ranks them. A **VPN
  comparison** puts the same measurements side by side with your VPN off and on, so you can see
  whether your ISP is throttling the provider (OpenTV does not include a VPN; it measures yours).
  In the player, a **Stats** button shows the live numbers, and when a stream keeps buffering
  OpenTV offers — or, if you turn it on, automatically switches to — the copy of that channel
  with the best record on this device. Everything stays on the device; nothing is uploaded.
- **Optimise streams: open the copy of each channel that actually plays.** Providers carry the
  same channel several times (4K, FHD, HD, SD), often on servers of very different strength.
  **Settings → Playback diagnostics → Optimise streams** tests each copy for a few seconds —
  your favourites, the categories you choose, or everything — and from then on a channel opens on
  the best quality that keeps up, passing over copies that buffer or do not open. It tests one
  stream at a time and pauses whenever you watch or record, so it can also **run every night at
  3 am**. The screen lists every channel that now opens differently and why; **Use the results**
  turns it all off again. What you watch feeds the same record, and the buffering rescue uses it
  to pick a copy that has been measured rather than guessed at.
- **Fix my streams: one button, one answer.** At the top of Playback diagnostics, one press tests
  your internet, each provider's server and every copy of the channels you watch most, moves each
  of those channels onto the copy that plays best, and finishes with a single sentence saying what
  it found and whose side any problem is on.
- **A score out of 100 beside every channel that has been tested or watched.** It is how much
  faster the stream arrives here than it needs to: 80 and over (green) plays with room to spare,
  50–79 (amber) may buffer, under 50 (red) struggles. No score means the channel has not been
  measured yet. Each copy in Playback diagnostics carries the same score.
- **Buffering rescue is now on by default, and you can undo it.** When a channel keeps buffering
  OpenTV moves you to a steadier copy on its own and says so; press OK within ten seconds to go
  straight back. Turn it off under *When a stream struggles* to be asked first instead.
- **OpenTV learns when a copy is weak.** Measurements are now also kept by time of day (morning,
  afternoon, evening, night), so a copy that is fine at lunchtime but falls over on a busy
  evening is passed over in the evening and still used at lunchtime.
- **Weekly provider report card.** Each provider gets a letter, A to E, for the week's actual
  viewing — buffering per hour, how fast channels start, dropped connections — next to how it did
  the week before.
- **Test every copy of any channel, not just the last one you watched.** The copy test now starts
  on the channel you watch most, and **Choose a different channel** searches for any other by
  name. The copy marked **Best** is the highest quality that arrives with room to spare; it used
  to be whichever had the most headroom, which was always the SD one.
- **The speed test now shows what your connection can play.** Under the result is a bar for SD,
  HD, Full HD and 4K: a full green bar means that quality should stream perfectly, amber means it
  fits but may buffer when the connection is shared, red means too slow. The bars climb live
  while the test runs.
- The speed test's response time and jitter are now measured as plain network round trips. They
  used to include the test server's own thinking time, which made a good connection look
  "unsteady".
- The stats overlay no longer says "Unsteady" for the second or two a channel takes to start; it
  says "Starting…" until there is a picture to judge.
- **A channel banner when you zap, and full programme detail on Info.** Changing channel now
  flashes a compact banner — channel number, logo, name, what's on with its times and a progress
  bar, and what's next. It appears the instant you press the key, before the picture loads and
  even if the stream fails, so you can keep zapping without waiting for each channel to come up.
  Press **Info** (or the Info button on the player bar, for remotes without one) to expand it into
  the full synopsis, series/episode and genre. Channel surfing is also debounced now, so holding
  channel-up only opens the channel you settle on instead of starting a stream for every one you
  pass through.
- **Download films and shows for offline viewing, in a new Library.** Open a film or episode and
  choose **Download** — it saves to your recording storage (internal, USB or NAS) and appears in the
  new **Library** tab, which brings your downloaded **Films** (grouped by genre), **TV Shows**
  (grouped by series) and your **Recordings** together in one place — each with artwork, year, genre
  and download date. Downloads run in the background with a progress bar, keep their resume point,
  and the poster is saved too so the Library looks right even fully offline.
- **Smoother NAS playback.** Recordings and downloads stored on a NAS now reuse a single SMB
  connection while you watch, instead of reconnecting on every seek — fixing the constant buffering
  that random-access seeking a movie over the network used to cause.

## 0.11.10

- **Fire TV: app row fix, take two.** v0.11.9 replaced the placeholder artwork but the stick still
  wouldn't list OpenTV. Fire OS reads a sideloaded app's launcher icon straight out of the APK by
  path, and it only looks in `res/drawable…` folders (a known Fire OS 7/8 quirk that leaves apps
  with icons under `res/mipmap…` broken or missing). The icon now lives in `drawable-*dpi` and is
  referenced as `@drawable/ic_launcher`, and the release build keeps real resource paths instead
  of aapt2-shortened ones, so the stick can find it. After updating, uninstall OpenTV, restart the
  stick and install it again from Downloader so the launcher re-reads the APK.

## 0.11.9

- **OpenTV now shows up on the TV home screen.** The app was built with a placeholder vector
  banner and an adaptive-only (XML) launcher icon, which the Fire TV and Google TV launchers
  either rendered as a blank dark tile with no name on it or failed to render at all, so a
  sideloaded install only appeared under Settings → Applications. The APK now ships a proper
  320×180 **banner with the OpenTV wordmark** (Google TV / Android TV home screen) and plain
  **PNG launcher icons at every density** (Fire TV app row, phones), which is what both
  launchers expect. Install the update and the OpenTV tile appears in the apps row — on the
  new Fire TV layout it lands at the end of the row, so hold Select → Move to bring it forward.

## 0.11.8

- **Edit a saved provider.** Settings → Providers now has an **Edit** button on each provider, so you
  can fix a server address, password, MAC or name in place instead of removing and re-adding it —
  your favourites, hidden channels and per-provider settings are kept.
- **Stalker portals: fewer dropped sessions.** A portal that occasionally rejected a call
  mid-session (channels loading only "sometimes") now gets one automatic re-handshake and retry, so
  an intermittent refusal becomes a silent re-auth rather than an empty channel list or a channel
  that won't tune.
- **Player controls stay clear of the system bar off-TV.** On phones and tablets the bottom control
  bar (subtitles, audio, quality, aspect ratio) could be drawn under the navigation bar and cut off;
  it's now inset above it. No change on Android TV.

## 0.11.7

- **Stalker portals: closer to a real box.** Building on v0.11.6, OpenTV now sends the rest of the
  identity a real MAG set-top box presents at login — the auth token in the session cookie (not just
  the header), a hardware-version hash, a timestamp and the box's API signature — and it probes a
  couple more portal paths. Some Ministra/Stalker panels only return the channel list when they see
  all of this, so lines that connected but showed no channels have a better chance of loading. If a
  portal still comes up empty, please open an issue and say which panel software it runs.

## 0.11.6

- **Stalker portals: full set-top-box identity.** OpenTV now authenticates to Stalker/Ministra
  portals the way a real MAG box does — sending the device serial, `device_id`, a signature and a
  metrics blob derived from your MAC, instead of the MAC on its own. Many portals won't hand over
  the channel list or stream links to a box that only presents a MAC, which is why some lines that
  worked in other apps came up empty in OpenTV. This lets those portals authorise OpenTV. If a
  portal still fails, please open an issue and say which one — it helps a lot.

## 0.11.5

- **Add a provider from your phone or laptop.** The "Manage on phone or laptop" web page now has an
  **Add a provider** section — pick Xtream, M3U or Stalker portal, fill it in with a real keyboard,
  then Test and Add. Channels load straight onto the TV, so you never have to type a server address
  or a MAC on the remote again.
- **Fixed the "camera won't scan it?" web address.** The manage screen was printing that link without
  its access token, so typing it into a browser hit a dead "Not found". It now shows the full working
  URL, and the token is short enough to type.


## 0.11.4

The big DVR release. Recordings behave like Sky Q, you can record straight to a NAS, watch a
recording while it's still taping, and the whole interface now speaks 30 languages.

### Recording & DVR

- **Watch a recording while it's still recording.** Start playing something the moment it begins
  taping — OpenTV reads the growing file straight off disk, so it costs **zero extra connections**
  to your provider. On a single-stream account that's the difference between "wait until it's
  finished" and "watch now". Fast-forward and rewind work within whatever's been taped so far.
- **Record straight to a NAS.** Point recordings at a network share over SMB (Settings →
  Recordings → NAS, or set it up from the phone/laptop web manager) so a cheap box isn't boxed in
  by its own storage — and every OpenTV in the house can reach the same recordings.
- **Single-connection auto-switch.** On a one-stream provider, if a recording is due to start on
  another channel, OpenTV moves the screen onto that recording as it begins — with a **30-second
  warning** first and a *Keep watching* button if you'd rather not. No more "why did my live stream
  just cut out?" (Recordings → Recording behaviour → *Auto-switch when recording starts*.)
- **Clash handling with multi-provider fallback.** Book two overlapping recordings and, if more
  than one of your providers carries that channel, OpenTV records each from a **different provider**
  so neither is cut. On a single provider it flags the clash instead.
- **Recording padding.** Start each recording a minute early and run a few minutes past the listed
  end, so a late kick-off or an overrun isn't clipped. Adjustable per side.
- **Series links show the next episode.** A series link now tells you exactly when it next records.
- **Storage readout.** See how much space recordings use and how much is left.

### Live TV

- **Pause & rewind live TV** *(experimental, opt-in).* Holds the last couple of minutes so you can
  pause and jump back. Off by default — it uses more memory.

### Languages

- **30 languages.** The whole interface is translated into Spanish, French, German, Italian,
  Portuguese, Dutch, Polish, Russian, Turkish, Arabic, Simplified Chinese, Japanese, Korean, Hindi,
  Swedish, Danish, Finnish, Norwegian, Czech, Greek, Romanian, Hungarian, Ukrainian, Indonesian,
  Thai, Vietnamese, Bulgarian, Slovak, Croatian and Persian. Settings → Language (each listed in
  its own name), or leave it on *System* to follow your device.

### Fixes & polish

- Smoother watch-while-recording, especially from a NAS: playback now keeps a buffer behind the
  live edge so a network share doesn't stutter at the write head.
- Back never lands you on a stray live channel or drops you out by accident — coming back from a
  recording returns to your recordings, and Back on the home screen asks before it exits.
- Password fields are masked, with a show/hide toggle.
- Recording stability: NAS write timeouts and reconnect handling, so a quiet network doesn't
  silently freeze a capture.

### Notes

- Everything stays on your device — provider logins never leave the box.
- Free and open source (GPL-3.0): https://github.com/opentvproject/opentv


## 0.10.0

- **Movies & Shows, redesigned.** A Plex-style layout with big artwork, cast & director, "more with
  this cast" rows, and cleaned-up titles (no more "NF -" / "(KR)" junk). Optional: add your own free
  TMDB key in Settings → Metadata and OpenTV fills in any posters, backdrops, cast or synopses your
  provider left blank — the key stays on your device.
- **No more stuck "Loading movies & shows".** The movies/series catalogue is cached, so it loads
  instantly on later launches instead of re-downloading every time — and the live preview no longer
  stutters while it loads.
- **Record to a USB / external drive.** Settings → Recordings → USB, pick a folder on a plugged-in
  drive, and recordings write straight there (no storage permission needed) and play back in-app.
- **Recordings screen overhaul.** Scheduled recordings show *when* they'll record and sit in their
  own "Scheduled" section; failed ones have a **Retry**; each is tagged to a profile; and bookings
  re-arm on every launch so a force-stop or app update can't quietly drop them.

## 0.9.0

- **Manage your channels from a phone or laptop.** A new "Manage on phone or laptop" screen in
  Settings shows a QR code and a link — open it on any device on your wifi and you get a proper web
  page to browse, **rename**, hide, favourite and **reorder** channels with a real keyboard and
  mouse. Changes apply to the TV instantly. Local-only: the TV is the server, nothing touches a
  cloud.
- **Recording keeps going when you leave the app or the box sleeps.** OpenTV can now ask Android to
  exempt it from battery optimisation (Settings → Recording → "Recording in the background"), which
  is what keeps recordings running in standby and when you switch away — swiping OpenTV out of
  recents no longer stops a recording either.
- **Rename channels.** Give a channel your own name; it sticks and survives a guide refresh (from
  the web manager for now).
- **Tidier update notes.** The "update available" prompt shows a clean summary of what's new instead
  of build metadata.

## 0.8.0

- **No more endless "Loading channels".** If a provider fails to load or comes back empty (a wrong
  login, a dead server), the guide now shows a clear error with **Retry** and **Provider setup**
  buttons instead of spinning forever.
- **Set up on a phone without the QR dance.** Installing on a phone now shows the login form
  directly so you can type your details in; the QR code is only offered on a TV, where typing is the
  painful part.
- **Paste into the setup fields.** The URL, username and password fields — and the on-screen
  keyboard — now have a **Paste** button, so a copied Xtream line drops straight in.
- **MPEG-TS or HLS, your choice.** Each Xtream provider now has a **Stream format** toggle. If your
  panel only serves `.ts` and channels wouldn't play, switch to MPEG-TS and they will. Defaults to
  HLS, so nothing changes unless you need it.
- **Parental controls scrolls.** The hidden-categories list is reachable to the bottom now, however
  many categories your provider has.
- **A real Channel Manager.** Settings → Channels is now a browsable, two-pane manager: pick a
  category on the left, see its channels on the right, hide or favourite each one — including
  hidden channels so you can bring them back. With more than one provider, a **source filter** keeps
  them separate instead of merged into one list.

## 0.3.0

- **Profiles.** Add local profiles (just a name — no accounts) from the person icon in the top
  menu, and switch between them. Each profile keeps its own resume points and watched state, so
  your half-watched film doesn't show as watched on someone else's profile. Existing resume points
  become the default "Me" profile's — nothing is lost.
- **Continue Watching.** Movies and Shows now open with a "Continue watching" shelf for the active
  profile — pick up your last film or episode where you left off, with a progress bar on each.
- **Local sync (no servers).** Settings → Sync copies your continue-watching between two OpenTV
  devices over your own wifi: one device shares behind a six-digit code, the other receives. It's
  local-only — nothing leaves the house — the household answer to the cloud sync that died with
  Viewella.

- **Proper player controls.** A single control bar slides up from the bottom with play/pause,
  rewind/forward (where the stream allows it), and pickers for **subtitles, audio track, quality
  and aspect ratio**. It hides after a few seconds and any remote button brings it back —
  nothing is ever left painted permanently over the picture.
- **Captions that actually show.** Subtitles are now chosen from the real tracks in the stream
  (and can be turned off), instead of a blind on/off that often left the renderer enabled but
  nothing on screen. Audio-track switching works the same way for multi-language streams.
- **Page through the guide.** Earlier / Now / Later buttons above the guide move the timeline
  forward and back, so you can see what's on later this evening with a remote.
- **Live preview in the guide.** The highlighted channel now plays, muted, inside the preview
  pane. It uses a single player that stops the instant you go full-screen or leave the guide —
  no second decoder — and it can be turned off in Display & playback for older boxes.
- **Channel manager.** Settings → Channels: search for a channel and hide it from the guide (or
  favourite it). Hidden channels drop out of Live TV and search but stay here, greyed, so you can
  bring them back. Hiding covers every quality variant of a channel at once.
- **Parental controls.** Set a 4-digit PIN and mark categories as hidden — they drop out of the
  guide, All channels and search until you unlock them (and with a PIN set, the parental screen
  itself is locked). In Settings → Parental controls.
- **Unified search with an on-screen keyboard.** Search now has its own screen with a d-pad
  keyboard (no more "type on your phone") and covers **channels, movies and shows** together, with
  live results as you type. Reachable from the top menu.
- **Loading indicators for Movies and Shows.** Both now show a spinner while the catalogue is
  syncing instead of a premature "nothing here".
- **Settings and Search in the top menu.** Both now live top-right, next to Live TV / Movies /
  Shows, instead of being buried behind the guide's icons.
- **A single Settings screen.** One Settings hub — Providers (add / remove / re-test sources), TV
  guide, Display & playback, Parental controls, and About (version, a manual update check,
  licence and links).
- **Dark / light / follow-system.** A new appearance setting. TV still defaults to dark; pick
  Dark or Light to force it on any device.
- **Quality picker only when there's a choice.** No more "Quality: Standard" on single-quality
  channels; the picker appears only when a channel actually has multiple qualities.
- New **Display & playback** settings screen (the sliders icon in the guide).

## 0.2.0

- **Guide detail pane** — highlighting a channel now shows its logo, what's on now with
  start/end times and a live progress bar, a synopsis when the guide carries one, and what's
  on next. Press to watch full-screen.
- **Live progress fill** on the current programme in the guide grid, and a focus highlight on
  the highlighted channel.
- **Fix: never asks for your provider again.** A cold launch could briefly decide "first run"
  before your saved sources had loaded and drop you on the setup screen — it now waits for the
  sources to load before deciding what to show.
- **Fix: no second video decoder on the guide**, which was locking up low-end boxes (a
  Chromecast could freeze). The detail pane is logo + guide info; the one decoder lives
  full-screen.

## 0.1.0

First public release.

- Xtream Codes and M3U/M3U8 sources
- Streaming XMLTV guide parsing with incremental, non-destructive sync
- Live TV playback on Media3/ExoPlayer with IPTV-tuned retry behaviour
- Movies and series catalogue
- Favourites, categories, search
- In-app self-update for sideloaded installs
- Single APK for Android TV, Fire TV, phones and tablets

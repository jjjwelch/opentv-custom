# The scheduled guide

`.github/workflows/guide.yml` runs `epg/build_guide.py` every 2 hours and publishes the result at:

```
https://raw.githubusercontent.com/jjjwelch/opentv-custom/epg/guide.xml.gz
```

The script downloads public XMLTV guides for Pluto TV, The Roku Channel, Plex, Samsung TV Plus and US
broadcast and cable. It keeps only the channels in `epg/channels.json`, gives each one the `tvg-id` the
playlist uses, and writes one small file.

`report.txt` on the [`epg` branch](https://github.com/jjjwelch/opentv-custom/tree/epg) shows which
channels were matched and which weren't.

## Using it for your own playlist

1. Fork this repository and turn on Actions.
2. Edit `epg/channels.json` to list your channels, following the entries already there (see below).
3. Push to `main`. The guide rebuilds whenever something in `epg/` changes.
4. Put your fork's address in the playlist's first line as `x-tvg-url`, or in the provider's guide
   address field.

### Entries in `channels.json`

Each entry's key is the channel's `tvg-id` in your playlist.

| Field | Meaning |
|---|---|
| `name` | The channel's name in the finished guide |
| `source` | Which guide to look in: `pluto`, `roku`, `plex`, `samsung`, `epgshare_us2` or `epgshare_plex` |
| `id` | The channel's ID in that guide |
| `names` | Names to search for, when you don't have the ID |
| `exact` | Set to `true` to accept only an exact name match |
| `shift_hours` | Moves the listings by this many hours, for East and West feeds |
| `alts` | Other places to look. The one with the most listings ahead is used |

GitHub pauses scheduled workflows on repositories with no activity for 60 days. If the guide stops
updating, turn the workflow back on from the Actions tab.

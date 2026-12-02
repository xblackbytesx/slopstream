# Demo channels

The README's pictures, in this repo and in
[slopstream-server](https://github.com/xblackbytesx/slopstream-server), are made from this
folder.

| File | What it is |
| --- | --- |
| `channels.json` | The channels: handle, channel id, and which are favorites. |
| `fetch.py` | Run by hand after editing the list: reads each channel's uploads feed and its newest videos' pages on YouTube, writes `demo.json`, and caches the pictures in `.cache/`. Plain Python 3. |
| `demo.json` | The facts (names, titles, dates, lengths, descriptions), committed, so a render needs no lookups. |

Then:

```sh
python3 demo/fetch.py   # once, or to refresh the videos
make showcase           # phone and TV pictures -> docs/screenshots/
```

`ShowcaseTest` renders the real screens with these videos. Dates are moved so the newest
upload came out three hours before the render; everything else is as published. The server
repo's `make screenshots` runs `make showcase` here, then seeds a throwaway server with the
same channels.

`.cache/` is git-ignored. Thumbnails and channel pictures belong to their creators and are
never committed except inside the screenshots.

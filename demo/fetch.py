"""Looks up the demo channels on YouTube and writes demo.json; caches pictures in .cache/.

Run by hand after editing channels.json (plain Python 3, no packages):

    python3 demo/fetch.py

demo.json holds the facts (names, titles, dates, lengths) and is committed, so the
screenshots never need a lookup. The thumbnails and channel pictures belong to their
creators: they live in demo/.cache/ (git-ignored) and only ever end up inside the
screenshots. A second run fetches only what the cache misses.
"""
import json
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
CACHE = HERE / ".cache"
PER_CHANNEL = 4
UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36"
NS = {"a": "http://www.w3.org/2005/Atom", "yt": "http://www.youtube.com/xml/schemas/2015",
      "media": "http://search.yahoo.com/mrss/"}


def get(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "en", "Cookie": "SOCS=CAE="})
    with urllib.request.urlopen(req, timeout=30) as r:
        return r.read()


def cached(name: str, urls: list[str]) -> bool:
    path = CACHE / name
    if path.exists():
        return True
    for url in urls:
        try:
            path.write_bytes(get(url))
            return True
        except Exception:
            continue
    return False


def main() -> None:
    CACHE.mkdir(exist_ok=True)
    channels = json.loads((HERE / "channels.json").read_text())
    out = []
    for c in channels:
        uc = c["id"]
        # The uploads playlist without Shorts and streams, as the app reads it.
        feed = ET.fromstring(get(f"https://www.youtube.com/feeds/videos.xml?playlist_id=UULF{uc[2:]}"))
        name = feed.find("a:author/a:name", NS).text
        page = get(f"https://www.youtube.com/channel/{uc}").decode("utf-8", "replace")
        avatar = re.search(r'<meta property="og:image" content="([^"]+)"', page)
        avatar_url = avatar.group(1) if avatar else None
        if avatar_url:
            cached(f"{uc}.jpg", [avatar_url])
        videos = []
        for e in feed.findall("a:entry", NS)[:PER_CHANNEL]:
            vid = e.find("yt:videoId", NS).text
            watch = get(f"https://www.youtube.com/watch?v={vid}").decode("utf-8", "replace")
            length = re.search(r'"lengthSeconds":"(\d+)"', watch)
            views = e.find("media:group/media:community/media:statistics", NS)
            description = e.find("media:group/media:description", NS)
            videos.append({
                "id": vid,
                "title": e.find("a:title", NS).text,
                "published": e.find("a:published", NS).text,
                "durationSec": int(length.group(1)) if length else None,
                "views": int(views.get("views")) if views is not None else None,
                "description": (description.text or "") if description is not None else "",
            })
            cached(f"{vid}.jpg", [f"https://i.ytimg.com/vi/{vid}/hq720.jpg", f"https://i.ytimg.com/vi/{vid}/hqdefault.jpg"])
        out.append({"handle": c["handle"], "id": uc, "name": name, "avatar": avatar_url,
                    "favorite": c.get("favorite", False), "videos": videos})
        print(f"{name}: {len(videos)} videos", file=sys.stderr)
    (HERE / "demo.json").write_text(json.dumps(out, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()

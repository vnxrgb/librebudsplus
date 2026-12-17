#!/usr/bin/env python3
"""One-time import of the authorized black FreeBuds 6i product PNGs.
Run from the repository root. No runtime network dependency.
"""
from pathlib import Path
from urllib.request import Request, urlopen
from io import BytesIO
from PIL import Image, ImageChops, ImageDraw
import hashlib
import json
from collections import deque

ROOT = Path("android/app/src/main/res")
OUT = ROOT / "drawable-nodpi"
OUT.mkdir(parents=True, exist_ok=True)
BUDS = "https://img01.huaweifile.com/eu/uk/huawei/uomcdn/GBHW/pms/202405/gbom/6942103123542/group/800_800_D312C89CC440F13D741587284E96399E.png"
CASE = "https://img01.huaweifile.com/eu/uk/huawei/uomcdn/GBHW/pms/202405/gbom/6942103123542/group/800_800_B6B77D99DBFE0DD39E651C5962EE4BE0.png"
OPEN = "https://img01.huaweifile.com/sg/ms/ph/pms/uomcdn/PH_HW_B2B2C/pms/202407/gbom/6942103123542/800_800_020B865C0EC8AD5F601C67FA5A34446Bmp.png"
records = {}

def fetch(name, url):
    with urlopen(Request(url, headers={"User-Agent": "Mozilla/5.0", "Accept": "image/png,image/*", "Referer": "https://consumer.huawei.com/"}), timeout=45) as response:
        raw = response.read(10_000_001)
    if len(raw) > 10_000_000:
        raise RuntimeError("Unexpectedly large source asset")
    image = Image.open(BytesIO(raw))
    image.load()
    if image.width < 300 or image.height < 300 or image.width > 4000 or image.height > 4000:
        raise RuntimeError("Unexpected source image dimensions")
    records[name] = {"url": url, "sha256": hashlib.sha256(raw).hexdigest(), "size": image.size}
    image = image.convert("RGBA")
    # Preserve existing transparency. Some storefront variants have an opaque
    # white background; only remove light pixels connected to the image edges.
    if image.getchannel("A").getextrema() == (255, 255):
        w, h = image.size
        mask = Image.new("L", image.size, 0)
        pix = image.load()
        m = mask.load()
        q = deque([(x, 0) for x in range(w)] + [(x,h-1) for x in range(w)] + [(0,y) for y in range(h)] + [(w-1,y) for y in range(h)])
        while q:
            x, y = q.popleft()
            if not (0 <= x < w and 0 <= y < h) or m[x,y]:
                continue
            r,g,b,a = pix[x,y]
            if min(r,g,b) < 226 or max(r,g,b)-min(r,g,b) > 24:
                continue
            m[x,y] = 255
            q.extend(((x-1,y),(x+1,y),(x,y-1),(x,y+1)))
        image.putalpha(ImageChops.invert(mask))
    bbox = image.getchannel("A").getbbox()
    if not bbox or bbox[2]-bbox[0] < 100 or bbox[3]-bbox[1] < 100:
        raise RuntimeError("Asset has no usable foreground")
    return image

def trimmed(im):
    bbox = im.getchannel("A").getbbox()
    if not bbox:
        raise RuntimeError("Empty crop")
    return im.crop(bbox)

def save(im, name, size, margin):
    im = trimmed(im)
    im.thumbnail((size-2*margin, size-2*margin), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (size, size))
    canvas.alpha_composite(im, ((size-im.width)//2, (size-im.height)//2))
    if canvas.getchannel("A").getextrema() != (0,255):
        raise RuntimeError("Invalid transparency for " + name)
    canvas.save(OUT / (name + ".png"), optimize=True)
    print(name, canvas.size, (OUT / (name + ".png")).stat().st_size)

buds = fetch("left_right", BUDS)
closed = fetch("closed_case", CASE)
opened = fetch("open_case", OPEN)
# The verified front view explicitly labels the left bud L and the right R.
w,h = buds.size
save(buds.crop((0,0,w//2,h)), "battery_bud_left_freebuds_6i", 320, 18)
save(buds.crop((w//2,0,w,h)), "battery_bud_right_freebuds_6i", 320, 18)
save(buds, "thumb_buds_freebuds_6i", 384, 12)
save(closed, "battery_case_freebuds_6i", 320, 18)
save(opened, "hero_freebuds_6i", 512, 16)
Path("docs/freebuds_6i_artwork_manifest.json").write_text(json.dumps(records, indent=2) + "\n")
# Only remove the temporary aliases after all five files are successfully written.
(ROOT / "values/freebuds_6i_import_aliases.xml").unlink(missing_ok=True)

#!/usr/bin/env python3
"""Extract the isolated, front-facing closed case from the original Huawei connection loop."""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "android/app/src/main/assets/huawei6i"

for color in ("01", "02", "07"):
    folder = ROOT / color
    with Image.open(folder / "connected_repeat.webp") as clip:
        assert clip.is_animated
        clip.seek(0)
        frame = clip.convert("RGBA")
    w, h = frame.size
    # Verified first frame for all three 6i colors: two buds on the left,
    # a separated front-facing closed case on the right.
    crop = frame.crop((round(w * 0.45), 0, w, h))
    alpha = crop.getchannel("A")
    bbox = alpha.point(lambda a: 255 if a > 24 else 0).getbbox()
    assert bbox and bbox[0] > 0, (color, "case crosses crop boundary")
    case = crop.crop(bbox)
    assert 1.10 < case.width / case.height < 1.7, (color, case.size)
    case.save(folder / "case.png", optimize=True)
    print(color, "case from original connected_repeat frame 0", case.size, flush=True)

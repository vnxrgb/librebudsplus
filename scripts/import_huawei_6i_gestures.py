#!/usr/bin/env python3
"""Convert official FreeBuds 6i APNGs to lossless animated WebP; preserve the visible timeline."""
import hashlib
import io
import pathlib
import urllib.request
import zipfile
from PIL import Image

BASE = "https://smarthome-drcn.dbankcdn.cn/device/guide/AAM001/000153/"
ROOT = pathlib.Path(__file__).resolve().parents[1] / "android/app/src/main/assets/huawei6i"
NAMES = {"double": ("gesture_double_click.png", 49), "triple": ("gesture_triple_click.png", 61),
         "hold": ("gesture_hold.png", 96), "swipe": ("gesture_swipe.png", 105)}
COLORS = ("01", "02", "07")

def visible_hash(frame):
    # RGB under completely transparent pixels is not visible and WebP may normalize it.
    rgba = frame.convert("RGBA")
    opaque = Image.new("RGBA", rgba.size)
    opaque.alpha_composite(rgba)
    return hashlib.sha256(opaque.tobytes()).hexdigest()

def timeline(frames, durations):
    result = []
    for frame, duration in zip(frames, durations):
        digest = visible_hash(frame)
        if result and result[-1][0] == digest:
            result[-1][1] += duration
        else:
            result.append([digest, duration])
    return result

def read_frames(image):
    frames, durations = [], []
    start = int(bool(image.info.get("default_image", False)))
    elapsed = 0.0
    for n in range(start, image.n_frames):
        image.seek(n)
        frame = image.convert("RGBA")
        duration = float(image.info["duration"])
        frames.append(frame)
        next_elapsed = elapsed + duration
        durations.append(round(next_elapsed) - round(elapsed))
        elapsed = next_elapsed
    return frames, durations

def main():
    for color in COLORS:
        out = ROOT / color
        out.mkdir(parents=True, exist_ok=True)
        with urllib.request.urlopen(BASE + "000153_" + color + ".zip", timeout=60) as response:
            data = response.read(32 * 1024 * 1024 + 1)
        assert len(data) <= 32 * 1024 * 1024
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            members = {pathlib.PurePosixPath(n).name: n for n in archive.namelist()}
            for name, (filename, expected) in NAMES.items():
                with Image.open(io.BytesIO(archive.read(members[filename]))) as source:
                    assert source.is_animated and source.size == (720, 520), filename
                    frames, durations = read_frames(source)
                assert len(frames) == expected, (filename, len(frames))
                assert all(d > 0 for d in durations), filename
                target = out / (name + ".webp")
                frames[0].save(target, format="WEBP", save_all=True, append_images=frames[1:],
                               duration=durations, loop=0, lossless=True, quality=100, method=4)
                with Image.open(target) as converted:
                    assert converted.is_animated and converted.size == (720, 520), target
                    actual_frames, actual_durations = read_frames(converted)
                assert timeline(frames, durations) == timeline(actual_frames, actual_durations), target
                assert target.stat().st_size <= 8 * 1024 * 1024, target
                print(color, name, "source frames", expected, "encoded frames", len(actual_frames),
                      "duration ms", sum(durations), "verified visible timeline", flush=True)

if __name__ == "__main__":
    main()

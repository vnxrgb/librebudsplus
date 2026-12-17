#!/usr/bin/env python3
"""Generate local, authorized Huawei 6i popup media. Source archives pinned by SHA-256.
Only decode/repackage original frames; do not synthesize new geometry or motion.
"""
import hashlib, io, pathlib, subprocess, tempfile, urllib.request, zipfile, json
import numpy as np
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEST = ROOT / "android/app/src/main/assets/huawei6i"
CDN = "https://smarthome-drcn.dbankcdn.cn/device/guide/AAM001/000153/"
PACKS = {
    "01": "b38cb640f5521ab9e1c1bd3eca3bd7a1e99413d88be422311b1cbd63d797b8f8",
    "02": "6e39309adbcb67c7dc216c5d1a27fd877bc770a68aa859affd2da8af90ce107a",
    "07": "096abe2770c6c01053088582dd3666c2c689344bad17a8820b1becbbf3eb34d7",
}
CLIPS = {
    "connected": "ear_connected_success_overlap.mp4",
    "connected_repeat": "ear_connected_success_overlap_repeat.mp4",
    "detect": "ear_detect_overlap.mp4",
    "detect_repeat": "ear_detect_overlap_repeat.mp4",
}
def run(*args):
    return subprocess.check_output(args)

def convert(source, output):
    info = json.loads(run("ffprobe","-v","error","-select_streams","v:0","-show_entries","stream=width,height,r_frame_rate","-of","json",str(source)))["streams"][0]
    w,h = info["width"],info["height"]
    fps = 30
    # Huawei documents the side-by-side color/alpha format. Refuse unexpected layouts.
    if w/h < 1.5 or w%2:
        raise ValueError(f"Unexpected source layout {w}x{h}: {source.name}")
    half = w//2
    sw = min(half, 480)
    sh = round(h*sw/half)
    raw = run("ffmpeg","-v","error","-i",str(source),"-vf",f"fps={fps},scale={sw*2}:{sh}:flags=lanczos","-f","rawvideo","-pix_fmt","rgb24","-")
    frames = np.frombuffer(raw,dtype=np.uint8).reshape(-1,sh,sw*2,3)
    # Right half is the authored alpha plane: white foreground, black background.
    rgb = frames[:,:,:sw,:]
    plane = frames[:,:,sw:,:]
    if np.mean(np.abs(plane[:,:,:,0].astype(np.int16)-plane[:,:,:,1].astype(np.int16)))>8:
        raise ValueError(f"Alpha plane not grayscale: {source.name}")
    alpha = np.rint(plane.mean(axis=3)).astype(np.uint8)
    # Some encoders use limited-range blacks; normalize only the lowest 8 codes.
    alpha = np.clip((alpha.astype(np.float32)-8)*255/247,0,255).astype(np.uint8)
    active = (alpha > 24).any(axis=0)
    yy,xx=np.where(active)
    if not len(xx) or len(xx)>active.size*.95 or alpha.max()<180:
        raise ValueError(f"Unusable alpha plane: {source.name}")
    x0=max(0,int(xx.min())-10); x1=min(sw,int(xx.max())+11)
    y0=max(0,int(yy.min())-10); y1=min(sh,int(yy.max())+11)
    rgba=np.concatenate((rgb,alpha[:,:,:,None]),axis=3)[:,y0:y1,x0:x1,:]
    images=[Image.fromarray(frame,"RGBA") for frame in rgba]
    if len(images)<2: raise ValueError("Not an animation")
    images[0].save(output,save_all=True,append_images=images[1:],duration=[round((n+1)*1000/fps)-round(n*1000/fps) for n in range(len(images))],loop=0,quality=86,method=4)
    print(f"{output}: source {w}x{h}, {len(images)} frames; crop {x1-x0}x{y1-y0}, {output.stat().st_size} bytes",flush=True)
    # Review contact sheet using neutral dark and light backgrounds.
    sample=[images[round((len(images)-1)*n/3)] for n in range(4)]
    sheet=Image.new("RGB",(4*240,2*200),"white")
    for i,img in enumerate(sample):
        for row,bg in enumerate(("#ffffff","#1a1b22")):
            tile=Image.new("RGBA",(240,200),bg)
            p=img.copy(); p.thumbnail((220,180))
            tile.alpha_composite(p,((240-p.width)//2,(200-p.height)//2))
            sheet.paste(tile.convert("RGB"),(240*i,200*row))
    review=ROOT/"build/huawei6i-review";review.mkdir(parents=True,exist_ok=True)
    sheet.save(review/f"{output.parent.name}_{output.stem}.png")

def main():
    for color,expected in PACKS.items():
        dest=DEST/color; dest.mkdir(parents=True,exist_ok=True)
        with urllib.request.urlopen(CDN+f"000153_{color}.zip",timeout=60) as response:
            data=response.read(20_000_001)
        if hashlib.sha256(data).hexdigest()!=expected: raise ValueError(f"Changed source pack {color}; review before updating hashes")
        with zipfile.ZipFile(io.BytesIO(data)) as archive,tempfile.TemporaryDirectory() as temp:
            def read(name):
                matches=[n for n in archive.namelist() if pathlib.PurePosixPath(n).name==name]
                if len(matches)!=1: raise ValueError(f"Ambiguous/missing {name}")
                return archive.read(matches[0])
            (dest/"product.png").write_bytes(read("iv_device_logo.png"))
            for output,name in CLIPS.items():
                source=pathlib.Path(temp)/name; source.write_bytes(read(name))
                convert(source,dest/(output+".webp"))
    print("All 12 original animations and 3 static images generated.",flush=True)
if __name__=="__main__": main()

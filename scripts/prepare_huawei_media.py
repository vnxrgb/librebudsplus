#!/usr/bin/env python3
"""Prepare bounded, color-specific official media archives; no synthesized frames."""
import argparse, hashlib, io, json, pathlib, re, subprocess, tempfile, urllib.request, zipfile
from PIL import Image
import numpy as np

ROOT=pathlib.Path(__file__).resolve().parents[1]
BASE="https://smarthome-drcn.dbankcdn.cn/device/guide/AAM001/"
NAMES={
"iv_device_logo.png":"product.png","iv_device_logo_id_bar.png":"bar.png","iv_device_logo_id_pad.png":"tablet.png",
"mediacontroller_icon.png":"media.png","find_left_icon.png":"find_left.png","find_right_icon.png":"find_right.png",
"fit_left_icon.png":"fit_left.png","fit_right_icon.png":"fit_right.png","gesture_left.png":"left.png","gesture_right.png":"right.png",
"gesture_double_click.png":"double.png","gesture_triple_click.png":"triple.png","gesture_hold.png":"hold.png","gesture_swipe.png":"swipe.png",
"ota_device_icon.png":"firmware.png","ear_failed.png":"failed.png","detect_music.ogg":"detect.ogg",
"gesture_music_a.mp3":"gesture_a.mp3","gesture_music_b.mp3":"gesture_b.mp3"}
CLIPS={"ear_connected_success_overlap.mp4":"connected.webp","ear_connected_success_overlap_repeat.mp4":"connected_repeat.webp",
"ear_detect_overlap.mp4":"detect.webp","ear_detect_overlap_repeat.mp4":"detect_repeat.webp"}
def get(url,limit):
    with urllib.request.urlopen(url,timeout=60) as response:
        data=response.read(limit+1)
    if len(data)>limit: raise ValueError("oversized download")
    return data
def convert(source,target):
    info=json.loads(subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0","-show_entries","stream=width,height","-of","json",str(source)]))["streams"][0]
    w,h=info["width"],info["height"]
    if w%2 or w/h<1.5: raise ValueError("no side-by-side alpha layout")
    sw=min(400,w//2); sh=round(h*sw/(w//2)); fps=24
    raw=subprocess.check_output(["ffmpeg","-v","error","-i",str(source),"-t","12","-vf",f"fps={fps},scale={2*sw}:{sh}:flags=lanczos","-f","rawvideo","-pix_fmt","rgb24","-"])
    frames=np.frombuffer(raw,np.uint8).reshape(-1,sh,2*sw,3)
    if len(frames)<2: raise ValueError("too few frames")
    p=frames[:,:,sw:,:]
    if np.mean(np.abs(p[:,:,:,0].astype(np.int16)-p[:,:,:,1]))>8: raise ValueError("invalid alpha plane")
    alpha=np.clip((p.mean(axis=3).astype(np.float32)-8)*255/247,0,255).astype(np.uint8)
    active=(alpha>24).any(axis=0)
    y,x=np.where(active)
    if not len(x) or len(x)>active.size*.95 or alpha.max()<180: raise ValueError("invalid mask")
    x0=max(0,int(x.min())-8); x1=min(sw,int(x.max())+9)
    y0=max(0,int(y.min())-8); y1=min(sh,int(y.max())+9)
    images=[Image.fromarray(f,"RGBA") for f in np.concatenate((frames[:,:,:sw,:],alpha[:,:,:,None]),axis=3)[:,y0:y1,x0:x1,:]]
    images[0].save(target,save_all=True,append_images=images[1:],duration=[round((n+1)*1000/fps)-round(n*1000/fps) for n in range(len(images))],loop=0,quality=82,method=3)
    if target.stat().st_size>8*1024*1024: target.unlink(); raise ValueError("animation too large")
def main():
    p=argparse.ArgumentParser(); p.add_argument("model"); p.add_argument("output",type=pathlib.Path); args=p.parse_args()
    model=args.model.upper(); assert re.fullmatch(r"[0-9A-F]{6}",model)
    args.output.mkdir(parents=True,exist_ok=True)
    report={"model":model,"packs":[]}
    try:
        config=json.loads(get(f"{BASE}{model}/{model}.json",1_000_000).decode("utf-8-sig"))
        if config["modelId"].upper()!=model: raise ValueError("manifest mismatch")
    except Exception as exc:
        report["error"]=str(exc); (args.output/f"{model}.json").write_text(json.dumps(report)); return
    for color,resource in config.get("resourceMap",{}).items():
        if not re.fullmatch(r"[0-9A-Fa-f]{2}",color): continue
        color=color.upper()
        name=resource.get("resourceRemark","")
        if not re.fullmatch(r"[A-Za-z0-9_.-]+\.zip",name): continue
        entry={"color":color,"source":name,"files":[],"skipped":[]}
        report["packs"].append(entry)
        try:
            data=get(f"{BASE}{model}/{name}",32*1024*1024)
            entry["sha256"]=hashlib.sha256(data).hexdigest()
            with zipfile.ZipFile(io.BytesIO(data)) as z,tempfile.TemporaryDirectory() as d:
                dest=pathlib.Path(d)
                for i in z.infolist():
                    bn=pathlib.PurePosixPath(i.filename).name
                    if i.file_size>8*1024*1024: continue
                    if bn in NAMES:
                        (dest/NAMES[bn]).write_bytes(z.read(i))
                    elif bn in CLIPS:
                        target=dest/CLIPS[bn]
                        if model=="000153":
                            bundled=ROOT/"android/app/src/main/assets/huawei6i"/color/CLIPS[bn]
                            if bundled.is_file(): target.write_bytes(bundled.read_bytes()); continue
                        source=dest/"source.mp4"; source.write_bytes(z.read(i))
                        try: convert(source,target)
                        except Exception as exc:
                            entry["skipped"].append({"file":bn,"reason":str(exc)})
                            target.unlink(missing_ok=True)
                        finally: source.unlink(missing_ok=True)
                if not (dest/"product.png").is_file(): raise ValueError("no product image")
                output=args.output/f"{model}_{color}.zip"
                with zipfile.ZipFile(output,"w",compression=zipfile.ZIP_DEFLATED,compresslevel=5) as out:
                    for f in sorted(dest.iterdir()):
                        out.write(f,f.name); entry["files"].append(f.name)
                if output.stat().st_size>32*1024*1024: output.unlink(); raise ValueError("archive too large")
                print(model,color,entry["files"],"skipped",entry["skipped"],flush=True)
        except Exception as exc: entry["error"]=str(exc)
    (args.output/f"{model}.json").write_text(json.dumps(report,indent=2))
if __name__=="__main__": main()

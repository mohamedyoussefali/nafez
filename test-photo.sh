#!/usr/bin/env bash
# صور التابلت الحقيقية: بيطبع النص اللي المحرك بيقراه لكل صورة، وهل البراند ظهر.
# محتاج tesseract + tessdata فيه ara و eng: TESSDATA=/path ./test-photo.sh
set -euo pipefail
cd "$(dirname "$0")"
TESSDATA="${TESSDATA:-/tmp/tessdata}"
command -v tesseract >/dev/null || { echo "tesseract مش موجود"; exit 1; }
python3 - "$TESSDATA" <<'PY'
import subprocess, sys, glob, os
from PIL import Image, ImageEnhance
TESS = sys.argv[1]
EXPECT = {
 "photo1": ["polyfresh", "بولي فريش"],
 "photo2": ["ارتيسوي", "أرتيسوي", "artisoy"],
 "photo3": ["artisoy", "ارتيسوي"],
 "photo4": ["polyfresh", "بولي فريش"],
 "photo5": ["بولي فريش", "بولى فر يش", "هيالورونات"],
 "photo6": ["بولي فريش", "ارتيسوي", "أرتيسوي"],
}
def ocr(im, lang):
    im.save("/tmp/_ph.png")
    return subprocess.run(["tesseract","/tmp/_ph.png","-","-l",lang,"--tessdata-dir",TESS,"--psm","3"],
                          capture_output=True,text=True,timeout=180).stdout.strip()
def variants(base):
    w,h = base.size
    out = []
    for variant in ("as-is","contrast"):
        for scale in (1600, int(w*0.5)):
            im = base.copy()
            k = scale/float(w); im = im.resize((max(1,int(w*k)), max(1,int(h*k))))
            if variant == "contrast": im = ImageEnhance.Contrast(im).enhance(2.2)
            out.append((variant, scale, im))
    top = base.crop((0,0,base.size[0],int(base.size[1]*0.45)))
    cw,ch = top.size; k = 2200/float(cw)
    out.append(("crop-top", 2200, top.resize((int(cw*k),int(ch*k)))))
    return out
for f in sorted(glob.glob("test/photos/photo*.jpg")):
    name = os.path.basename(f).split(".")[0]
    base = Image.open(f).convert("RGB")
    texts = []
    for variant, scale, im in variants(base):
        for lang in ("ara","eng"):
            t = ocr(im, lang)
            if t.strip(): texts.append(f"[{variant} {scale} {lang}] " + " | ".join(t.split("\n")))
    merged = "\n".join(texts)
    low = merged.lower()
    found = [e for e in EXPECT.get(name, []) if e in low]
    print("="*70)
    print(name, "->", ("البراند ظهر: " + ", ".join(found)) if found else "البراند مشفش")
    for t in texts[:4]:
        print("   ", t[:180])
PY

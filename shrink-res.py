#!/usr/bin/env python3
"""Shrink res/ to the resources the code and the manifest actually name.

Kept: anything referenced as R.<type>.<name> in the java sources, anything the
manifest names, every values/*.xml (they are the theme), and everything those
files reference (@drawable/x, @mipmap/y, ...) to a fixpoint.
Dropped: file-based resources nobody names. Prints what it dropped.
"""
import os, re, shutil, sys

src_dir = sys.argv[1] if len(sys.argv) > 1 else "res"
out_dir = sys.argv[2] if len(sys.argv) > 2 else "res-shrunk"

TYPE_OF = {"drawable": "drawable", "mipmap": "mipmap", "font": "font", "layout": "layout",
           "xml": "xml", "raw": "raw", "anim": "anim", "color": "color", "menu": "menu"}

def rtype(d):
    for k in TYPE_OF:
        if d.startswith(k):
            return TYPE_OF[k]
    return None

files = []
for d in sorted(os.listdir(src_dir)):
    p = os.path.join(src_dir, d)
    if not os.path.isdir(p):
        continue
    for f in sorted(os.listdir(p)):
        files.append((d, f))

# names the java code references
code = ""
for root, _, fs in os.walk("src"):
    for f in fs:
        if f.endswith(".java"):
            code += open(os.path.join(root, f), encoding="utf-8", errors="ignore").read()
refs = set()
for m in re.finditer(r"\bR\.(\w+)\.(\w+)", code):
    refs.add((m.group(1), m.group(2)))
manifest = open("AndroidManifest.xml", encoding="utf-8").read()
for m in re.finditer(r"@(\w+)/(\w+)", manifest):
    refs.add((m.group(1), m.group(2)))
for m in re.finditer(r"android:theme=\"@style/(\w+)\"", manifest):
    refs.add(("style", m.group(1)))

# values/*.xml always stay; they carry the theme and the app icon layers
keep_files = set()
for d, f in files:
    if d == "values" or rtype(d) is None:
        keep_files.add((d, f))

# follow @type/name references inside kept files until nothing new shows up
changed = True
while changed:
    changed = False
    for d, f in files:
        if (d, f) not in keep_files:
            continue
        txt = open(os.path.join(src_dir, d, f), encoding="utf-8", errors="ignore").read()
        for m in re.finditer(r"@(\w+)/(\w+)", txt):
            refs.add((m.group(1), m.group(2)))
    for d, f in files:
        if (d, f) in keep_files:
            continue
        t = rtype(d)
        name = f.rsplit(".", 1)[0]
        if (t, name) in refs:
            keep_files.add((d, f))
            changed = True

if os.path.isdir(out_dir):
    shutil.rmtree(out_dir)
os.makedirs(out_dir)
dropped = []
for d, f in files:
    dst = os.path.join(out_dir, d)
    os.makedirs(dst, exist_ok=True)
    if (d, f) in keep_files:
        shutil.copy2(os.path.join(src_dir, d, f), os.path.join(dst, f))
    else:
        dropped.append(os.path.join(d, f))
print("resources kept: %d, dropped: %d" % (len(keep_files), len(dropped)))
for x in dropped:
    print("  dropped " + x)

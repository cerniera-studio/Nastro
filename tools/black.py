#!/usr/bin/env python3
"""How black Nero is (20 Dec 2026): reads a screenshot and counts the pixels of the screen's rim that are
not exactly #000000. Only #000000 turns an OLED pixel off, so only it is one with the bezel round it.
The cover's volume wheel stands at the right edge by design, so its stretch is left out.
Usage: black.py <picture> <cover|main>. Needs ffmpeg."""
import re, subprocess, sys
f, kind = sys.argv[1:3]
w, h = map(int, re.search(r"(\d+)x(\d+)", subprocess.run(
    ["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height", "-of", "csv=s=x:p=0", f],
    capture_output=True, text=True).stdout).groups())
d = subprocess.run(["ffmpeg", "-v", "error", "-i", f, "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], capture_output=True).stdout
n = max(4, round(min(w, h) * 0.008))
lit = total = worst = 0
for y in range(h):
    for x in (range(w) if y < n or y >= h - n else [*range(n), *range(w - n, w)]):
        if kind == "cover" and x >= w - n and y < h * 0.3: continue
        v = max(d[(y * w + x) * 3:(y * w + x) * 3 + 3]); total += 1
        if v: lit += 1; worst = max(worst, v)
ok = lit == 0
print(f"::{'notice' if ok else 'error'}::Nero, {kind}: {lit} of {total} pixels in the outer {n} px are lit (brightest {worst} of 255)")

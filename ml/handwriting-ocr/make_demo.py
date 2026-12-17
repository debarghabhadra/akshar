"""Puts test words (make_bench.py, second half only) onto a page, two lines of three words, to try
the whole-page reader and the parent report. Writes PAGE.png and PAGE.json (the meant words).
usage: python make_demo.py BENCH_DIR SCRIPT OUT_PREFIX"""
import json, os, sys
import numpy as np
import cv2

bench, script, out = sys.argv[1:4]
items = [x for x in json.load(open(os.path.join(bench, "bench.json"))) if x["script"] == script and int(x["file"][3:7]) >= 200]
rng = np.random.default_rng(5)
want = ["reversal", "mirror", "order", "none", "missing", "extra"]
chosen = []
for k in want:
    c = [x for x in items if x["error"] == k and x not in chosen]
    if c:
        chosen.append(c[rng.integers(len(c))])
imgs = [cv2.imread(os.path.join(bench, "img", x["file"]), cv2.IMREAD_GRAYSCALE) for x in chosen]
lines = [imgs[:3], imgs[3:]]
W = max(sum(i.shape[1] for i in l) + 60 * len(l) for l in lines) + 80
H = sum(max(i.shape[0] for i in l) for l in lines) + 60 * len(lines) + 80
page = np.full((H, W), 236, np.uint8)
y = 60
for l in lines:
    x = 50
    for im in l:
        h, w = im.shape
        # blend onto the page: keep the darker pixel
        page[y:y + h, x:x + w] = np.minimum(page[y:y + h, x:x + w], np.clip(im.astype(int) + (236 - int(np.median(im))), 0, 255).astype(np.uint8))
        x += w + 70
    y += max(i.shape[0] for i in l) + 60
cv2.imwrite(out + ".png", page)
json.dump([{"meant": x["meant"], "written": x["written"], "error": x["error"]} for x in chosen], open(out + ".json", "w"), ensure_ascii=False)
print(" ".join(x["meant"] for x in chosen))

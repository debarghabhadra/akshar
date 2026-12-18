"""Chooses the benefit-of-the-doubt ratio and the backwards threshold on the dev half (words 0-199)
of the test set, from readings saved by bench.py. usage: python tune.py bench_out.json"""
import json, sys
import numpy as np
from hwocr import compare
from bench import EXPECT, HALF
rows = json.load(open(sys.argv[1]))["rows"]
for reader in ("ours", "hybrid", "ppocr_v5"):
    for s in ("en", "hi"):
        R = [r for r in rows if r["reader"] == reader and r["script"] == s and int(r["file"][3:7]) < HALF]
        best = []
        for ratio in (None, 0.1, 0.25, 0.5):
            for mt in (0.5, 0.85, 0.95):
                f = [compare(r["meant"], r["reading"], s, mirror_threshold=mt, ratio=ratio) for r in R]
                found = np.mean([bool({x["kind"] for x in ff} & EXPECT[r["error"]]) for r, ff in zip(R, f) if r["error"] != "none"])
                fa = np.mean([bool(ff) for r, ff in zip(R, f) if r["error"] == "none"])
                best.append((found - fa, ratio, mt, round(found, 3), round(fa, 3)))
        best.sort(key=lambda x: -x[0])
        print(reader, s, best[:3])

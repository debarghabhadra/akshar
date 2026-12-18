"""Scores the CTC line reader on the English half of the dyslexic-style test set (make_bench.py),
with the same measures as bench.py, so it can be set beside results_bench.json.
Each test word is read as a one-word line. The bench letters come from EMNIST test and held-out
letters; the line reader was trained on EMNIST train letters and IAM, so none were seen in training.
usage: python bench_lines.py BENCH_DIR LINES_MODEL [LETTER_MODEL] [OUT.json]
"""
import json, os, sys, time
import numpy as np
import cv2
from bench import cer, EXPECT, HALF
from page_ctc import CtcPageReader
from hwocr import compare


def main():
    bench, lines_model = sys.argv[1:3]
    letter_model = sys.argv[3] if len(sys.argv) > 3 and not sys.argv[3].endswith(".json") else None
    out = sys.argv[-1] if sys.argv[-1].endswith(".json") else None
    r = CtcPageReader(lines_model, letter_model, ppocr_dir=os.environ.get("PPOCR"), mirror_model=os.environ.get("MIRROR"))
    dev = os.environ.get("DEV") == "1"  # score the tuning half instead
    items = [it for it in json.load(open(os.path.join(bench, "bench.json"))) if it["script"] == "en"]
    rows = []
    for it in items:
        img = cv2.imread(os.path.join(bench, "img", it["file"]), cv2.IMREAD_GRAYSCALE)
        t = time.time()
        ws = r.read_line(img)
        ms = (time.time() - t) * 1000
        # one word expected; if the reader split it, join the pieces
        letters = [l for w in ws for l in w["letters"]]
        reading = {"letters": letters, "literal": "".join(l["letter"] for l in letters),
                   "sure": bool(ws) and all(w["sure"] for w in ws)}
        lit = reading["literal"]
        f = compare(it["meant"], reading, "en")
        kinds = {x["kind"] for x in f}
        rows.append({"file": it["file"], "error": it["error"], "meant": it["meant"], "written": it["written"],
                     "read": lit, "word_ok": lit == it["written"], "cer": cer(list(it["written"]), list(lit)),
                     "hidden": it["error"] not in ("none", "mirror") and lit == it["meant"],
                     "found": bool(kinds & EXPECT.get(it["error"], set())), "any": bool(f),
                     "sure": reading["sure"], "conf": min((l["p"] for l in letters), default=0.0), "ms": ms})
    R = [x for x in rows if (int(x["file"][3:7]) < HALF) == dev]
    err = [x for x in R if x["error"] != "none"]; clean = [x for x in R if x["error"] == "none"]
    S = [x for x in R if x["sure"]]
    d = {"n": len(R), "word_acc": np.mean([x["word_ok"] for x in R]), "cer": np.mean([x["cer"] for x in R]),
         "hidden": np.mean([x["hidden"] for x in err if x["error"] != "mirror"]),
         "found": np.mean([x["found"] for x in err]), "false_alarm": np.mean([x["any"] for x in clean]),
         "ms_per_word": np.median([x["ms"] for x in R]), "sure_share": np.mean([x["sure"] for x in R]),
         "sure_found": np.mean([x["found"] for x in S if x["error"] != "none"]) if S else 0,
         "sure_false_alarm": np.mean([x["any"] for x in S if x["error"] == "none"]) if S else 0,
         "sure_word_acc": np.mean([x["word_ok"] for x in S]) if S else 0}
    for k in EXPECT:
        K = [x for x in R if x["error"] == k]
        if K:
            d["found_" + k] = np.mean([x["found"] for x in K])
    summary = {"lines/en": {k: round(float(v), 4) for k, v in d.items()}}
    print(json.dumps(summary, indent=1))
    if out:
        json.dump({"summary": summary, "rows": rows}, open(out, "w"), indent=0, default=float)


if __name__ == "__main__":
    main()

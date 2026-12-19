"""Whole-photo check that reads like the app: the photo as taken and cleaned (page_prep, the
app's PagePrep), the reading with more confident letters kept (PagePrep.score), only letter words.
Each page is also read photographed crooked on a dark desk with a bright object above it
(on_desk, seeds 1-3), where shadows and edges tempt the reader to invent words.
Scores against the letters written: exact words, character error, invented words (read words that
match nothing written) and garbled words (matched, but more than half the letters differ).

usage: python eval_e2e.py PHOTO:TRUTH.json [PHOTO:TRUTH.json ...]   [--no-gate] [--lines MODEL]
env:   PPOCR = PP-OCRv5 model dir (default model/ppocr)
"""
import json, os, sys
import numpy as np
import cv2
from rapidfuzz.distance import Levenshtein as L
import page_prep
from page_ctc import CtcPageReader

HERE = os.path.dirname(os.path.abspath(__file__))


def on_desk(g, seed):
    """The page photographed on a dark desk, a little crooked, with a bright object at the top."""
    rng = np.random.default_rng(seed)
    h, w = g.shape
    H2, W2 = int(h * 1.7), int(w * 1.3)
    canvas = np.full((H2, W2), int(rng.integers(20, 50)), np.uint8)
    canvas = cv2.add(canvas, rng.integers(0, 12, canvas.shape, dtype=np.uint8))
    cv2.rectangle(canvas, (0, 0), (int(W2 * .5), int(H2 * .04)), 200, -1)  # a laptop's edge
    cv2.rectangle(canvas, (int(W2 * .4), int(H2 * .05)), (int(W2 * .55), int(H2 * .07)), 170, -1)
    M = cv2.getRotationMatrix2D((w / 2, h / 2), float(rng.uniform(-6, 6)), 1.0)
    M[0, 2] += (W2 - w) / 2; M[1, 2] += (H2 - h) / 2 + rng.uniform(-.05, .05) * H2
    page = cv2.warpAffine(g, M, (W2, H2), borderValue=0)
    mask = cv2.warpAffine(np.full_like(g, 255), M, (W2, H2), borderValue=0)
    out = np.where(mask > 0, page, canvas).astype(np.uint8)
    s = min(1.0, 2048 / max(out.shape))  # the app's photo: long side at most 2048
    return cv2.resize(out, None, fx=s, fy=s, interpolation=cv2.INTER_AREA)


def score_reading(words):
    """PagePrep.score: sure letters count, very unsure ones count against."""
    return sum(1.0 if l["p"] >= 0.9 else (-0.5 if l["p"] < 0.5 else 0.0) for w in words for l in w["letters"])


def letters_only(w):
    return "".join(c for c in w["literal"] if c.isalpha())


def app_read(reader, grey, gate=True):
    a = [w for line in reader.read(grey, gate=gate) for w in line]
    b = [w for line in reader.read(page_prep.prepare(grey), gate=gate) for w in line]
    if score_reading(b) > score_reading(a):
        a = b
    return [x for x in (letters_only(w) for w in a) if x]


def align_words(t, r):
    n, m = len(t), len(r)
    sub = lambda a, b: L.normalized_distance(a, b) * 1.5
    D = np.zeros((n + 1, m + 1)); D[:, 0] = np.arange(n + 1); D[0, :] = np.arange(m + 1)
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            D[i, j] = min(D[i - 1, j] + 1, D[i, j - 1] + 1, D[i - 1, j - 1] + sub(t[i - 1], r[j - 1]))
    i, j, ops = n, m, []
    while i or j:
        if i and j and abs(D[i, j] - (D[i - 1, j - 1] + sub(t[i - 1], r[j - 1]))) < 1e-9:
            ops.append(("sub", t[i - 1], r[j - 1])); i -= 1; j -= 1
        elif j and abs(D[i, j] - (D[i, j - 1] + 1)) < 1e-9:
            ops.append(("ins", None, r[j - 1])); j -= 1
        else:
            ops.append(("del", t[i - 1], None)); i -= 1
    return ops[::-1]


def metrics(tw, rw):
    ops = align_words(tw, rw)
    return {"exact": sum(o[0] == "sub" and o[1] == o[2] for o in ops) / len(tw),
            "cer": L.distance("".join(tw), "".join(rw)) / max(1, len("".join(tw))),
            "invented": [o[2] for o in ops if o[0] == "ins"],
            "garbled": [o[2] for o in ops if o[0] == "sub" and L.normalized_distance(o[1], o[2]) > 0.5]}


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    lines = sys.argv[sys.argv.index("--lines") + 1] if "--lines" in sys.argv else os.path.join(HERE, "model/lines.tflite")
    args = [a for a in args if a != lines]
    gate = "--no-gate" not in sys.argv
    r = CtcPageReader(lines, None, ppocr_dir=os.environ.get("PPOCR", os.path.join(HERE, "model/ppocr")),
                      mirror_model=os.path.join(HERE, "model/lines_mirror.tflite"))
    tot = {"exact": 0.0, "cer": 0.0, "invented": 0, "garbled": 0, "n": 0}
    for spec in args:
        photo, truth = spec.split(":")
        tw = [w for l in json.load(open(truth))["lines"] for w, _ in l]
        g = cv2.imread(photo, cv2.IMREAD_GRAYSCALE)
        for v, img in [("photo", g)] + [(f"desk{s}", on_desk(g, s)) for s in (1, 2, 3)]:
            m = metrics(tw, app_read(r, img, gate))
            print(f"{os.path.basename(photo)[:12]:12s} {v:6s} exact {m['exact']:.3f} cer {m['cer']:.3f} "
                  f"invented {len(m['invented']):2d} {m['invented'][:6]} garbled {len(m['garbled'])}", flush=True)
            tot["exact"] += m["exact"]; tot["cer"] += m["cer"]; tot["n"] += 1
            tot["invented"] += len(m["invented"]); tot["garbled"] += len(m["garbled"])
    n = max(1, tot["n"])
    print(f"mean exact {tot['exact'] / n:.3f}, mean cer {tot['cer'] / n:.3f}, invented {tot['invented']}, garbled {tot['garbled']}")


if __name__ == "__main__":
    main()

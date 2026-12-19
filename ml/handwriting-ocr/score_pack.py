"""Scores the app's page reader (app_reader.AppReader: photo as taken + cleaned page, as the
phone does) on a folder of photos with truth files (testpack/make_pages.py, or real photos with
a hand-typed truth in the same format).

  python score_pack.py DIR [DIR ...] [--out results.json] [--jobs 4] [--no-clean] [--finder old|new]

Scores, all against the letters actually written (a misspelling read as written is right):
  words      words read exactly as written
  cer        letter error rate
  kept       planted misspellings read exactly as the child wrote them
  hidden     planted misspellings read as the meant word (the reader "fixed" the child's mistake): must stay 0
  correct_ok words the child wrote correctly that were read correctly (else a false alarm in the report)
  sure_right of words marked sure, the share read exactly
"""
import argparse, glob, json, os, sys
from multiprocessing import Pool
import numpy as np
import cv2
from hwocr import align
from eval_page import norm_words

ARGS = None
_R = None


def _reader():
    global _R
    if _R is None:
        from app_reader import AppReader
        finder = None
        if ARGS.finder == "new":
            from page_lines2 import find_lines as finder
        _R = AppReader(finder=finder)
    return _R


def score_one(path):
    truth = json.load(open(path[:-4] + ".json"))
    pairs = [(norm_words(w)[0] if norm_words(w) else "", " ".join(norm_words(m))) for L in truth["lines"] for w, m in L]
    tw = [w for w, _ in pairs]
    grey = cv2.imread(path, cv2.IMREAD_GRAYSCALE)
    r = _reader()
    words = r.read(grey, clean=not ARGS.no_clean)
    rw = [w["written"] for w in words]
    sure = [w["sure"] for w in words]
    ops = align(tw, rw)
    got = {}
    for op in ops:
        if op[0] in ("same", "sub"):
            got[op[3]] = op[4]
    res = {"n": len(tw), "words_ok": 0, "mis": 0, "kept": 0, "hidden": 0, "correct": 0, "correct_ok": 0,
           "sure": sum(sure), "sure_ok": 0}
    for i, (w, m) in enumerate(pairs):
        j = got.get(i); read = rw[j] if j is not None else None
        ok = read == w
        res["words_ok"] += ok
        if w != m.replace(" ", ""):
            res["mis"] += 1; res["kept"] += ok
            res["hidden"] += read is not None and read == m.replace(" ", "")
        else:
            res["correct"] += 1; res["correct_ok"] += ok
        if j is not None and sure[j] and ok:
            res["sure_ok"] += 1
    t, rr = list("".join(tw)), list("".join(rw))
    res["char_err"] = sum(op[0] != "same" for op in align(t, rr)); res["chars"] = len(t)
    res["cands"] = {k: [[n, w["literal"], [l["p"] for l in w["letters"]]] for n, w in v] for k, v in r.cands.items()}
    res["how"] = r.how; res["read"] = " ".join(rw); res["meta"] = truth.get("meta", {})
    return os.path.basename(path), res


def summary(rows):
    s = lambda k: sum(r[k] for r in rows)
    return {"pages": len(rows), "words": round(s("words_ok") / max(1, s("n")), 3), "cer": round(s("char_err") / max(1, s("chars")), 3),
            "kept": round(s("kept") / max(1, s("mis")), 3), "hidden": round(s("hidden") / max(1, s("mis")), 3),
            "correct_ok": round(s("correct_ok") / max(1, s("correct")), 3), "sure_right": round(s("sure_ok") / max(1, s("sure")), 3),
            "sure_share": round(s("sure") / max(1, s("n")), 3)}


def init(a):
    global ARGS
    ARGS = a


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("dirs", nargs="+"); ap.add_argument("--out"); ap.add_argument("--jobs", type=int, default=4)
    ap.add_argument("--no-clean", action="store_true"); ap.add_argument("--finder", default="old")
    a = ap.parse_args()
    paths = sorted(p for d in a.dirs for p in glob.glob(os.path.join(d, "*.jpg")) + glob.glob(os.path.join(d, "*.png"))
                   if os.path.exists(os.path.splitext(p)[0] + ".json"))
    paths = [p if p.endswith(".jpg") else p for p in paths]
    with Pool(a.jobs, initializer=init, initargs=(a,)) as pool:
        out = dict(pool.map(score_one, [p[:-4] + p[-4:] for p in paths]))
    rows = list(out.values())
    res = {"all": summary(rows),
           "easy": summary([r for r in rows if not r["meta"].get("hard")]),
           "hard": summary([r for r in rows if r["meta"].get("hard")]),
           "pages": out}
    for k in ("all", "easy", "hard"):
        print(k, res[k])
    if a.out:
        json.dump(res, open(a.out, "w"), indent=1)


if __name__ == "__main__":
    main()

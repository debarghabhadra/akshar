"""Scores the readers on the dyslexic-style test set (make_bench.py).

For each reader and script:
  word_acc     the reading matches the letters actually on the page
  cer          character error rate against the letters on the page
  hidden       of the words with a mistake, how often the reader "fixed" it back to the meant word
               (the mistake disappears from the parent report)
  found        of the words with a mistake, how often the right kind of mistake is reported
  false_alarm  of the words written right, how often a mistake is reported anyway
usage: python bench.py BENCH_DIR MODEL PPOCR_DIR [OUT.json] [TROCR_DIR]
"""
import json, os, sys, time
import numpy as np
import cv2
from hwocr import LetterModel, PaddleReader, read_word, read_word_hybrid, read_word_akshar, compare, units, align

PARAMS = {}
HALF = 200  # words 0-199 of each script were used to tune segmentation and the hybrid; scores use 200+

EXPECT = {"mirror": {"reversal"}, "reversal": {"reversal", "lookalike", "letter"}, "order": {"order"},
          "missing": {"missing"}, "extra": {"extra"}}


def cer(a, b):
    if not a:
        return float(len(b) > 0)
    return sum(op[0] != "same" for op in align(a, b)) / len(a)


def text_reading(text, script):
    return {"letters": [{"letter": u, "reversed": 0.0, "box": None} for u in units(text, script)], "literal": text}


def main():
    bench, model_path, pp = sys.argv[1:4]
    out = sys.argv[4] if len(sys.argv) > 4 else None
    trocr = None
    if len(sys.argv) > 5:
        from trocr_reader import TrocrReader
        trocr = TrocrReader(sys.argv[5])
    items = json.load(open(os.path.join(bench, "bench.json")))
    model = LetterModel(model_path)
    readers = {"en": PaddleReader(os.path.join(pp, "en_PP-OCRv5_mobile_rec_infer.onnx"), os.path.join(pp, "ppocrv5_en_dict.txt")),
               "hi": PaddleReader(os.path.join(pp, "devanagari_PP-OCRv5_mobile_rec_infer.onnx"), os.path.join(pp, "ppocrv5_devanagari_dict.txt"))}
    rows = []
    for it in items:
        img = cv2.imread(os.path.join(bench, "img", it["file"]), cv2.IMREAD_GRAYSCALE)
        s = it["script"]
        t = time.time(); r = read_word(img, s, model); t_ours = time.time() - t
        t = time.time(); ptxt, pconf = readers[s].read(img); t_pp = time.time() - t
        t = time.time(); h = read_word_hybrid(img, s, model, readers[s]); t_h = time.time() - t
        t = time.time(); ak = read_word_akshar(img, s, model, readers[s]); t_ak = time.time() - t
        if s == "en":
            ptxt = "".join(ch for ch in ptxt.lower() if ch.isalpha())
        else:
            ptxt = "".join(ch for ch in ptxt if "\u0900" <= ch <= "\u097f")
        cand = [("ours", r, t_ours), ("ppocr_v5", text_reading(ptxt, s), t_pp), ("hybrid", h, t_h), ("akshar", ak, t_ak)]
        if trocr is not None and s == "en":
            t = time.time(); ttxt = trocr.read(img); t_tr = time.time() - t
            cand.append(("trocr_small", text_reading("".join(ch for ch in ttxt.lower() if ch.isalpha()), s), t_tr))
        for name, reading, ms in cand:
            lit = "".join(l["letter"] for l in reading["letters"])
            f = compare(it["meant"], reading, s, **PARAMS)
            kinds = {x["kind"] for x in f}
            rows.append({"reader": name, "script": s, "error": it["error"], "file": it["file"], "meant": it["meant"], "written": it["written"],
                         "read": lit, "word_ok": units(lit, s) == units(it["written"], s),
                         "cer": cer(units(it["written"], s), units(lit, s)),
                         "hidden": it["error"] != "none" and it["error"] != "mirror" and units(lit, s) == units(it["meant"], s),
                         "found": bool(kinds & EXPECT.get(it["error"], set())), "any": bool(f),
                         "mirror_flag": any(l.get("reversed", 0) >= 0.5 for l in reading["letters"]), "ms": ms * 1000,
                         "sure": reading.get("sure"), "findings": f, "reading": {"letters": [{k: v for k, v in l.items() if k in ("letter", "alts", "reversed", "p")} for l in reading["letters"]]}})
    summary = {}
    for name in ("ours", "ppocr_v5", "hybrid", "akshar", "trocr_small"):
        for s in ("en", "hi"):
            R = [x for x in rows if x["reader"] == name and x["script"] == s and int(x["file"][3:7]) >= HALF]
            if not R:
                continue
            err = [x for x in R if x["error"] != "none"]
            clean = [x for x in R if x["error"] == "none"]
            nonmirror = [x for x in err if x["error"] != "mirror"]
            d = {"n": len(R), "word_acc": np.mean([x["word_ok"] for x in R]), "cer": np.mean([x["cer"] for x in R]),
                 "hidden": np.mean([x["hidden"] for x in nonmirror]), "found": np.mean([x["found"] for x in err]),
                 "false_alarm": np.mean([x["any"] for x in clean]), "ms_per_word": np.median([x["ms"] for x in R])}
            for k in EXPECT:
                K = [x for x in R if x["error"] == k]
                if K:
                    d["found_" + k] = np.mean([x["found"] for x in K])
            if name == "akshar":
                S = [x for x in R if x["sure"]]
                d["sure_share"] = np.mean([x["sure"] for x in R])
                d["sure_found"] = np.mean([x["found"] for x in S if x["error"] != "none"])
                d["sure_false_alarm"] = np.mean([x["any"] for x in S if x["error"] == "none"])
                d["sure_word_acc"] = np.mean([x["word_ok"] for x in S])
            summary[f"{name}/{s}"] = {k: (round(float(v), 4) if not isinstance(v, int) else v) for k, v in d.items()}
    print(json.dumps(summary, indent=1, ensure_ascii=False))
    if out:
        json.dump({"summary": summary, "rows": rows}, open(out, "w"), ensure_ascii=False, indent=0, default=float)


if __name__ == "__main__":
    main()

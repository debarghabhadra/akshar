"""Scores the readers on one real photographed page against a hand transcription.

truth.json: {"lines": [[[written, meant or null], ...], ...]}
Reports, for each reader: character error rate and word accuracy against the letters on the page
(reading order, whole page), and, for the Akshar reader, how many of the child's misspellings
were flagged and how many correctly written words were flagged anyway.
Parsing: lines found, and words found as one box each.
usage: python eval_page.py PHOTO TRUTH.json MODEL PPOCR_DIR [TROCR_DIR] [OUT.json]
"""
import json, sys
import numpy as np
import cv2
from page import PageReader, line_bands
from hwocr import align, binarise, compare, units


def norm_words(text):
    return ["".join(c for c in w.lower() if c.isalnum()) for w in text.split() if any(c.isalnum() for c in w)]


def wer_cer(truth_words, read_words):
    ops = align(truth_words, read_words)
    word_ok = sum(op[0] == "same" for op in ops)
    t, r = list("".join(truth_words)), list("".join(read_words))
    cer = sum(op[0] != "same" for op in align(t, r)) / max(1, len(t))
    return word_ok / max(1, len(truth_words)), cer


def main():
    photo, truth_p, model, pp = sys.argv[1:5]
    trocr_dir = sys.argv[5] if len(sys.argv) > 5 and not sys.argv[5].endswith(".json") else None
    out = sys.argv[-1] if sys.argv[-1].endswith(".json") and sys.argv[-1] != truth_p else None
    truth = json.load(open(truth_p))["lines"]
    tw = [w for l in truth for w, _ in l]
    bgr = cv2.imread(photo); grey = cv2.cvtColor(bgr, cv2.COLOR_BGR2GRAY)
    pr = PageReader(model, pp)
    words = pr.read(bgr, "en")
    lines = pr.lines
    res = {"truth_lines": len(truth), "truth_words": len(tw), "lines_found": len(lines), "word_boxes": len(words)}
    # readers
    readings = {}
    readings["akshar (ours + PP-OCRv5), per word box"] = [w["literal"] for w in words]
    readings["our letter model alone, per word box"] = [w.get("ours_alone", "") for w in words]
    readings["PP-OCRv5 alone, per word box"] = [w.get("paddle", "") for w in words]
    pl = []
    for x0, y0, x1, y1 in lines:
        pl += norm_words(pr.rec["en"].read(grey[y0:y1, x0:x1])[0])
    readings["PP-OCRv5 alone, per line (its own word splitting)"] = pl
    if trocr_dir:
        from trocr_reader import TrocrReader
        tr = TrocrReader(trocr_dir); tl = []
        for x0, y0, x1, y1 in lines:
            tl += norm_words(tr.read(grey[y0:y1, x0:x1], max_len=40))
        readings["TrOCR small, per line"] = tl
    res["readers"] = {}
    for k, v in readings.items():
        rw = [x for w in v for x in norm_words(w)] if "per word box" in k else v
        wa, cer = wer_cer(tw, rw)
        res["readers"][k] = {"word_accuracy": round(wa, 3), "cer": round(cer, 3), "text": " ".join(rw)}
    # flags: pair truth words with Akshar word boxes in order
    rw = [w["literal"] for w in words]
    pairs = {}
    for op in align(tw, rw):
        if op[0] in ("same", "sub"):
            pairs[op[3]] = op[4]
    flat = [(w, m) for l in truth for w, m in l]
    mis = [(i, w, m) for i, (w, m) in enumerate(flat) if m is not None and w != m]
    ok = [(i, w, m) for i, (w, m) in enumerate(flat) if m is not None and w == m]
    def flagged(i, m):
        j = pairs.get(i)
        return j is not None and bool(compare(m, words[j], "en"))
    def found_box(i):
        return i in pairs
    res["misspelt_words"] = len(mis)
    res["misspelt_flagged"] = sum(flagged(i, m) for i, w, m in mis)
    res["right_words"] = len(ok)
    res["right_words_flagged"] = sum(flagged(i, m) for i, w, m in ok)
    res["words_with_own_box"] = sum(found_box(i) for i in range(len(flat)))
    res["sure_words"] = sum(bool(w.get("sure")) for w in words)
    res["sure_words_read_right"] = sum(bool(w.get("sure")) and pairs_get(pairs, j) is not None and flat[pairs_get(pairs, j)][0] == w["literal"] for j, w in enumerate(words))
    print(json.dumps(res, indent=1, ensure_ascii=False))
    if out:
        json.dump(res, open(out, "w"), indent=1, ensure_ascii=False)


def pairs_get(pairs, j):
    for i, jj in pairs.items():
        if jj == j:
            return i
    return None


if __name__ == "__main__":
    main()

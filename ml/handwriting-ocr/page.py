"""Whole-page reading: finds the handwritten lines and words on a photo (PP-OCRv5 mobile detector),
reads each word, and pairs the words with the words the child meant.

usage (CLI): python page.py PHOTO "meant words ..." --script en|hi --out report.html
"""
import argparse, base64, html, json, os
import numpy as np
import cv2
import onnxruntime as ort
from hwocr import LetterModel, PaddleReader, read_word_akshar, compare, binarise

HERE = os.path.dirname(os.path.abspath(__file__))


class Detector:
    """PP-OCRv5 mobile text detector (DB). Returns text-line boxes."""

    def __init__(self, path):
        self.s = ort.InferenceSession(path, providers=["CPUExecutionProvider"])

    def detect(self, bgr, limit=960):
        h, w = bgr.shape[:2]
        r = min(1.0, limit / max(h, w))
        nh, nw = max(32, int(round(h * r / 32)) * 32), max(32, int(round(w * r / 32)) * 32)
        im = cv2.resize(bgr, (nw, nh)).astype(np.float32) / 255.0
        im = (im - np.array([0.485, 0.456, 0.406])) / np.array([0.229, 0.224, 0.225])
        p = self.s.run(None, {self.s.get_inputs()[0].name: im.transpose(2, 0, 1)[None].astype(np.float32)})[0][0, 0]
        m = (p > 0.3).astype(np.uint8)
        m = cv2.dilate(m, np.ones((3, 3), np.uint8))
        n, lab, st, _ = cv2.connectedComponentsWithStats(m, 8)
        boxes = []
        for i in range(1, n):
            x, y, bw, bh, a = st[i]
            if a < 20 or p[lab == i].mean() < 0.5:
                continue
            # DB shrinks text; grow it back
            g = int(0.4 * bh) + 2
            x0, y0, x1, y1 = max(0, x - g), max(0, y - g), min(nw, x + bw + g), min(nh, y + bh + g)
            boxes.append((int(x0 * w / nw), int(y0 * h / nh), int(x1 * w / nw), int(y1 * h / nh)))
        # reading order: group into lines by vertical centre, then left to right
        lines = []
        for b in sorted(boxes, key=lambda b: (b[1] + b[3]) / 2):
            cy, h = (b[1] + b[3]) / 2, b[3] - b[1]
            if lines and abs(cy - lines[-1][0]) < 0.5 * h:
                lines[-1][1].append(b)
            else:
                lines.append([cy, [b]])
        return [b for _, l in lines for b in sorted(l, key=lambda b: b[0])]


WORD_GAP = 0.9  # gap between words, in letter heights (children space letters unevenly)


def line_bands(ink, min_share=0.25):
    """All text bands in a box, top to bottom: a detector box sometimes holds two crowded lines."""
    rows = (ink > 0).sum(1).astype(float)
    if rows.max() == 0:
        return [(0, len(rows))]
    k = max(3, len(rows) // 12)
    sm = np.convolve(rows, np.ones(k) / k, mode="same")
    on = sm > 0.2 * sm.max()
    bands, start = [], None
    for i, v in enumerate(on):
        if v and start is None:
            start = i
        if not v and start is not None:
            bands.append((start, i)); start = None
    if start is not None:
        bands.append((start, len(on)))
    mass = [rows[a:b].sum() for a, b in bands]
    keep = [b for b, m in zip(bands, mass) if m >= min_share * max(mass) and b[1] - b[0] >= 0.25 * max(x[1] - x[0] for x in bands)]
    out = []
    for a, b in keep:
        pad = int(0.2 * (b - a))
        out.append((max(0, a - pad), min(len(rows), b + pad)))
    return out


def line_band(ink):
    """Rows of the main text line inside a box (neighbouring lines often poke in on real pages)."""
    rows = (ink > 0).sum(1).astype(float)
    if rows.max() == 0:
        return 0, len(rows)
    k = max(3, len(rows) // 12)
    sm = np.convolve(rows, np.ones(k) / k, mode="same")
    c = int(sm.argmax()); lo = hi = c
    while lo > 0 and sm[lo - 1] > 0.15 * sm[c]:
        lo -= 1
    while hi < len(sm) - 1 and sm[hi + 1] > 0.15 * sm[c]:
        hi += 1
    pad = int(0.15 * (hi - lo + 1))
    return max(0, lo - pad), min(len(rows), hi + pad + 1)


def split_words(grey, box):
    """Splits a text-line box into word boxes at gaps wider than about half a letter height."""
    x0, y0, x1, y1 = box
    ink = binarise(grey[y0:y1, x0:x1])
    r0, r1 = line_band(ink)
    ink = ink[r0:r1]
    y0, y1 = y0 + r0, y0 + r1
    n, lab, st, _ = cv2.connectedComponentsWithStats(ink, 8)
    hs = [st[i][3] for i in range(1, n) if st[i][4] > 15]
    letter_h = float(np.median(hs)) if hs else (y1 - y0)
    cols = (ink > 0).sum(0) > 0
    words, start, gap = [], None, 0
    for i, c in enumerate(cols):
        if c:
            if start is None:
                start = i
            gap = 0
        elif start is not None:
            gap += 1
            if gap > WORD_GAP * letter_h:
                words.append((x0 + start, y0, x0 + i - gap + 1, y1)); start = None
    if start is not None:
        last = int(np.nonzero(cols)[0].max())
        words.append((x0 + start, y0, x0 + last + 1, y1))
    return [w for w in words if w[2] - w[0] > 4]


class PageReader:
    def __init__(self, model_path, ppocr_dir):
        self.model = LetterModel(model_path)
        self.det = Detector(os.path.join(ppocr_dir, "PP-OCRv5_mobile_det_infer.onnx"))
        self.rec = {"en": PaddleReader(os.path.join(ppocr_dir, "en_PP-OCRv5_mobile_rec_infer.onnx"), os.path.join(ppocr_dir, "ppocrv5_en_dict.txt")),
                    "hi": PaddleReader(os.path.join(ppocr_dir, "devanagari_PP-OCRv5_mobile_rec_infer.onnx"), os.path.join(ppocr_dir, "ppocrv5_devanagari_dict.txt"))}

    def read(self, bgr, script):
        grey = cv2.cvtColor(bgr, cv2.COLOR_BGR2GRAY)
        out = []
        lines = []
        for box in self.det.detect(bgr):
            ink = binarise(grey[box[1]:box[3], box[0]:box[2]])
            for a, b in line_bands(ink):
                lines.append((box[0], box[1] + a, box[2], box[1] + b))
        self.lines = lines
        for line in lines:
            for wb in split_words(grey, line):
                x0, y0, x1, y1 = wb
                pad = 4
                crop = grey[max(0, y0 - pad):y1 + pad, max(0, x0 - pad):x1 + pad]
                r = read_word_akshar(crop, script, self.model, self.rec[script])
                r["box"] = [max(0, x0 - pad), max(0, y0 - pad), x1 + pad, y1 + pad]
                out.append(r)
        return out


def pair(meant, read):
    """Pairs meant words with read words in order (same count: one to one; otherwise by best match)."""
    if len(meant) == len(read):
        return list(zip(meant, read))
    from hwocr import align
    pairs, used = [], set()
    for m in meant:
        best, bj = None, -1
        for j, r in enumerate(read):
            if j in used:
                continue
            d = sum(op[0] != "same" for op in align(list(m.lower()), list(r["literal"].lower()))) / max(1, len(m))
            if best is None or d < best:
                best, bj = d, j
        if bj >= 0 and best is not None and best <= 0.75:
            used.add(bj); pairs.append((m, read[bj]))
        else:
            pairs.append((m, None))
    return pairs


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("photo"); ap.add_argument("meant"); ap.add_argument("--script", default="en")
    ap.add_argument("--model", default=os.path.join(HERE, "model", "letters.tflite"))
    ap.add_argument("--ppocr", default=os.path.join(HERE, "model", "ppocr"))
    ap.add_argument("--out", default="report.html")
    a = ap.parse_args()
    from report import render
    bgr = cv2.imread(a.photo)
    pr = PageReader(a.model, a.ppocr)
    words = pr.read(bgr, a.script)
    results = []
    for m, r in pair(a.meant.split(), words):
        results.append({"meant": m, "reading": r, "sure": bool(r and r.get("sure")),
                        "findings": compare(m, r, a.script) if r else [{"kind": "missing", "note": "word not found on the page", "letters": []}]})
    open(a.out, "w", encoding="utf-8").write(render(bgr, results, a.script))
    print(json.dumps([{"meant": x["meant"], "read": x["reading"]["literal"] if x["reading"] else None, "sure": x["sure"], "findings": [f["note"] for f in x["findings"]]} for x in results], ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()

"""Builds the training arrays for the letter model.

Sources (all open licences, see README):
  - EMNIST letters (CSV copy): English a-z, adult handwriting, upper and lower case merged.
  - DHCD (UCI Devanagari Handwritten Character Dataset, CC BY 4.0): 36 Hindi consonants.
  - Synthetic handwriting: Akshar's own Letter Trace strokes (Hindi vowels and consonants, English
    letters) and the app's fonts (Noto Sans Devanagari, Lexend), drawn with random wobble, lean,
    thickness and size. This is the only source for the 13 Hindi vowels.

usage: python prep_data.py EMNIST_DIR DHCD_DIR TRACE_JSON_DIR FONT_DIR OUT.npz
"""
import glob, json, os, sys
import numpy as np
import cv2
from PIL import Image, ImageDraw, ImageFont
from hwocr_common import CLASSES, INDEX, DHCD_CHARS, VOWELS, ENGLISH, HINDI, normalise

rng = np.random.default_rng(7)


def load_emnist(path):
    a = np.loadtxt(path, delimiter=",", dtype=np.uint8)
    y = a[:, 0].astype(int) - 1
    imgs = a[:, 1:].reshape(-1, 28, 28).transpose(0, 2, 1)  # EMNIST is stored transposed
    X, Y = [], []
    for im, l in zip(imgs, y):
        n = normalise(im)
        if n is not None:
            X.append(n); Y.append(INDEX["en:" + ENGLISH[l]])
    return np.array(X), np.array(Y)


def load_dhcd(root, part):
    X, Y = [], []
    for i, ch in enumerate(DHCD_CHARS, start=1):
        d = glob.glob(os.path.join(root, part, f"character_{i}_*"))[0]
        for f in sorted(os.listdir(d)):
            im = cv2.imread(os.path.join(d, f), cv2.IMREAD_GRAYSCALE)
            n = normalise(im)
            if n is not None:
                X.append(n); Y.append(INDEX["hi:" + ch])
    return np.array(X), np.array(Y)


def wobble(pts, amt):
    """Smooth random displacement along a polyline (a child's hand is not steady)."""
    n = len(pts)
    if n < 2:
        return pts
    k = max(2, n // 8)
    ctrl = rng.normal(0, amt, (k, 2))
    t = np.linspace(0, k - 1, n)
    off = np.stack([np.interp(t, np.arange(k), ctrl[:, j]) for j in range(2)], 1)
    return pts + off + rng.normal(0, amt * 0.15, pts.shape)


def random_affine(size):
    ang = rng.uniform(-12, 12)
    sc = rng.uniform(0.75, 1.1)
    M = cv2.getRotationMatrix2D((size / 2, size / 2), ang, sc)
    M[0, 1] += rng.uniform(-0.3, 0.3)  # lean
    M[0, 2] += rng.uniform(-6, 6); M[1, 2] += rng.uniform(-6, 6)
    M[1, 1] *= rng.uniform(0.8, 1.2)
    return M


def draw_strokes(strokes, size=96):
    img = np.zeros((size, size), np.uint8)
    th = int(rng.integers(3, 9))
    amt = rng.uniform(0.6, 2.6)
    for s in strokes:
        p = np.array(s, np.float32) * (size * 0.8 / 100) + size * 0.1
        if len(p) == 1:
            cv2.circle(img, tuple(int(v) for v in p[0]), th, 255, -1)
            continue
        p = wobble(p, amt)
        cv2.polylines(img, [p.astype(np.int32).reshape(-1, 1, 2)], False, 255, th, cv2.LINE_AA)
    img = cv2.warpAffine(img, random_affine(size), (size, size))
    return img


def draw_font(ch, font, size=96):
    img = Image.new("L", (size * 2, size * 2), 0)
    d = ImageDraw.Draw(img)
    d.text((size // 2, size // 3), ch, fill=255, font=font)
    a = np.array(img)
    a = cv2.warpAffine(a, random_affine(size * 2), (size * 2, size * 2))
    # elastic wobble
    dx = cv2.GaussianBlur(rng.normal(0, 1, a.shape).astype(np.float32), (0, 0), 9) * 60
    dy = cv2.GaussianBlur(rng.normal(0, 1, a.shape).astype(np.float32), (0, 0), 9) * 60
    yy, xx = np.mgrid[0:a.shape[0], 0:a.shape[1]].astype(np.float32)
    a = cv2.remap(a, xx + dx, yy + dy, cv2.INTER_LINEAR)
    k = int(rng.integers(0, 3))
    if k:
        a = cv2.dilate(a, np.ones((k + 1, k + 1), np.uint8)) if rng.random() < 0.5 else cv2.erode(a, np.ones((2, 2), np.uint8))
    return a


def trace_strokes(trace_dir):
    out = {}
    hi = json.load(open(os.path.join(trace_dir, "all_hindi_letters.json")))["letters"]
    for L in hi:
        out["hi:" + L["char"]] = [s["points"] for s in L["strokes"]]
    en = json.load(open(os.path.join(trace_dir, "english", "lowercase.json")))
    en = en["letters"] if isinstance(en, dict) else en
    for L in en:
        out.setdefault("en:" + L["char"].lower(), [s["points"] for s in L["strokes"]])
    up = json.load(open(os.path.join(trace_dir, "english", "uppercase.json")))
    up = up["letters"] if isinstance(up, dict) else up
    for L in up:
        out["EN:" + L["char"]] = [s["points"] for s in L["strokes"]]
    return out


def synth(trace_dir, font_dir, per_class):
    strokes = trace_strokes(trace_dir)
    deva = ImageFont.truetype(os.path.join(font_dir, "noto_sans_devanagari.ttf"), 72)
    lat = ImageFont.truetype(os.path.join(font_dir, "lexend.ttf"), 72)
    X, Y = [], []
    for c in CLASSES:
        script, ch = c.split(":", 1)
        n = per_class * (3 if c in ["hi:" + v for v in VOWELS] else 1)
        for i in range(n):
            r = rng.random()
            if script == "en" and r < 0.35 and ("EN:" + ch.upper()) in strokes:
                im = draw_strokes(strokes["EN:" + ch.upper()])
            elif r < 0.65 and c in strokes:
                im = draw_strokes(strokes[c])
            else:
                f = deva if script == "hi" else lat
                im = draw_font(ch if script == "hi" or rng.random() < 0.6 else ch.upper(), f)
            nimg = normalise(im)
            if nimg is not None:
                X.append(nimg); Y.append(INDEX[c])
    return np.array(X), np.array(Y)


def main():
    em, dh, tr, fonts, out = sys.argv[1:6]
    parts = {}
    parts["emnist_train"] = load_emnist(os.path.join(em, "train.csv"))
    parts["emnist_test"] = load_emnist(os.path.join(em, "test.csv"))
    parts["dhcd_train"] = load_dhcd(dh, "Train")
    parts["dhcd_test"] = load_dhcd(dh, "Test")
    parts["synth_train"] = synth(tr, fonts, 500)
    parts["synth_test"] = synth(tr, fonts, 60)
    np.savez_compressed(out, **{f"{k}_X": v[0] for k, v in parts.items()}, **{f"{k}_y": v[1] for k, v in parts.items()})
    for k, v in parts.items():
        print(k, v[0].shape)


if __name__ == "__main__":
    main()

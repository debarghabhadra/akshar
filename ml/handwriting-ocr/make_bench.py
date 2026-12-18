"""Builds the dyslexic-style test set: real handwritten letters from people the model never saw in
training (EMNIST test split, DHCD test split), put together into words, with the kinds of mistakes
children with dyslexia often make written in on purpose:

  mirror     one letter written backwards (its image is mirrored)
  reversal   b/d, p/q style swap (English); look-alike swap such as ब/व, भ/म, घ/ध (Hindi)
  order      two neighbouring letters swapped
  missing    a letter left out
  extra      a letter written twice

Each item records the word meant, the letters actually on the page, and the mistakes.
usage: python make_bench.py EMNIST_DIR DHCD_DIR OUT_DIR [N_PER_LANG]
"""
import glob, json, os, sys
import numpy as np
import cv2
from hwocr_common import DHCD_CHARS, NO_MIRROR, INDEX, emnist_holdout_mask

rng = np.random.default_rng(11)
EN_WORDS = "dog bed bad pub dip bud cab nap map sun big pig top cup bus hat red web bag dad bib pod bump stop pond drum frog spin desk bold drip quip help jump milk band plum duck".split()
HI_WORDS = "कमल घर जल नमक बस सरल मटर कलम नल फल हल पल खग रथ वन धन मगर नगर शहर भरत महल चमक गरम नहर बरफ पवन सबक दल छत जग".split()
EN_SWAP = {"b": "d", "d": "b", "p": "q", "q": "p", "n": "u", "u": "n", "m": "w", "w": "m"}
HI_SWAP = {"ब": "व", "व": "ब", "भ": "म", "म": "भ", "घ": "ध", "ध": "घ", "थ": "य", "य": "थ", "ड": "ढ", "ढ": "ड", "ट": "ठ", "ठ": "ट", "ख": "र"}


def load_pools(em_dir, dh_dir):
    en = {}
    a = np.loadtxt(os.path.join(em_dir, "test.csv"), delimiter=",", dtype=np.uint8)
    for row in a:
        en.setdefault(chr(ord('a') + row[0] - 1), []).append(row[1:].reshape(28, 28).T.copy())
    # t-z: the held-out training rows (see hwocr_common.emnist_holdout_mask)
    t = np.loadtxt(os.path.join(em_dir, "train.csv"), delimiter=",", dtype=np.uint8)
    yy = np.array([INDEX["en:" + chr(ord('a') + v - 1)] for v in t[:, 0]])
    for row in t[emnist_holdout_mask(yy)]:
        en.setdefault(chr(ord('a') + row[0] - 1), []).append(row[1:].reshape(28, 28).T.copy())
    hi = {}
    for i, ch in enumerate(DHCD_CHARS, start=1):
        d = glob.glob(os.path.join(dh_dir, "Test", f"character_{i}_*"))[0]
        hi[ch] = [cv2.imread(f, cv2.IMREAD_GRAYSCALE) for f in sorted(glob.glob(d + "/*.png"))]
    return en, hi


def inject(word, script):
    L = list(word)
    kinds = ["none"] * 4 + ["mirror", "reversal", "order", "missing", "extra"]
    k = kinds[rng.integers(len(kinds))]
    mirrored = [False] * len(L)
    swap = EN_SWAP if script == "en" else HI_SWAP
    pos = None
    if k == "mirror":
        cand = [i for i, c in enumerate(L) if f"{script}:{c}" not in NO_MIRROR]
        if not cand: return inject(word, script)
        pos = int(rng.choice(cand)); mirrored[pos] = True
    elif k == "reversal":
        cand = [i for i, c in enumerate(L) if c in swap]
        if not cand: return inject(word, script)
        pos = int(rng.choice(cand)); L[pos] = swap[L[pos]]
    elif k == "order":
        cand = [i for i in range(len(L) - 1) if L[i] != L[i + 1]]
        if not cand: return inject(word, script)
        pos = int(rng.choice(cand)); L[pos], L[pos + 1] = L[pos + 1], L[pos]
    elif k == "missing":
        if len(L) < 3: return inject(word, script)
        pos = int(rng.integers(len(L))); del L[pos]; del mirrored[pos]
    elif k == "extra":
        pos = int(rng.integers(len(L))); L.insert(pos, L[pos]); mirrored.insert(pos, False)
    return L, mirrored, k, pos


def render(letters, mirrored, pools, script):
    H = 72
    pieces = []
    for c, m in zip(letters, mirrored):
        im = pools[c][rng.integers(len(pools[c]))]
        if script == "en":
            ys, xs = np.nonzero(im > 40)
            im = im[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
            h = int(rng.uniform(34, 52)); w = max(4, int(im.shape[1] * h / im.shape[0]))
            im = cv2.resize(im, (w, h))
            gap = int(rng.uniform(3, 12))
            top = int((H - h) / 2 + rng.uniform(-4, 4))
        else:
            ys, xs = np.nonzero(im > 40)
            im = im[:, xs.min():xs.max() + 1]  # keep the head line height as written
            h = int(rng.uniform(52, 62)); w = max(4, int(im.shape[1] * h / im.shape[0]))
            im = cv2.resize(im, (w, h))
            gap = int(rng.uniform(-1, 3))
            top = int((H - h) / 2 + rng.uniform(-2, 2))
        if m:
            im = im[:, ::-1]
        pieces.append((im, gap, max(0, top)))
    W = sum(p[0].shape[1] + max(p[1], 0) for p in pieces) + 24
    canvas = np.zeros((H + 8, W), np.uint8)
    x = 12; boxes = []
    for im, gap, top in pieces:
        h, w = im.shape
        top = min(top, canvas.shape[0] - h)
        canvas[top:top + h, x:x + w] = np.maximum(canvas[top:top + h, x:x + w], im)
        boxes.append([x, top, x + w, top + h])
        x += w + gap
    canvas = canvas[:, : x + 12]
    paper = rng.uniform(205, 245)
    ink = rng.uniform(20, 80)
    img = paper - (canvas.astype(np.float32) / 255.0) * (paper - ink)
    img += rng.normal(0, 6, img.shape)
    img = cv2.GaussianBlur(img, (3, 3), rng.uniform(0.3, 0.9))
    return np.clip(img, 0, 255).astype(np.uint8), boxes


def main():
    em, dh, out = sys.argv[1:4]
    n = int(sys.argv[4]) if len(sys.argv) > 4 else 400
    en, hi = load_pools(em, dh)
    os.makedirs(os.path.join(out, "img"), exist_ok=True)
    items = []
    for script, words, pools in (("en", EN_WORDS, en), ("hi", HI_WORDS, hi)):
        for i in range(n):
            meant = words[rng.integers(len(words))]
            L, mir, kind, pos = inject(meant, script)
            img, boxes = render(L, mir, pools, script)
            name = f"{script}_{i:04d}.png"
            cv2.imwrite(os.path.join(out, "img", name), img)
            items.append({"file": name, "script": script, "meant": meant, "written": "".join(L), "mirrored": mir,
                          "error": kind, "pos": pos, "boxes": boxes})
    json.dump(items, open(os.path.join(out, "bench.json"), "w"), ensure_ascii=False, indent=0)
    print(len(items), "items")


if __name__ == "__main__":
    main()

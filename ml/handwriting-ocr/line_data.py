"""Training lines for the English line reader.

  iam_lines(root)       IAM 3.0 lines (lines.tar + ascii/lines.txt), adult handwriting, CC BY-NC 4.0
  child_lines(...)      made-up lines in a child's style from real handwritten letters (EMNIST,
                        held-out letters excluded): uneven size and spacing, letters that touch or
                        overlap, leaning, a wavy baseline, thin pencil, ruled or squared paper, and
                        misspellings of the kind children with dyslexia make. The text is the
                        letters actually drawn, so the reader learns to read literally.
All images: grey uint8, dark ink on light paper.
"""
import os, re, tarfile, io
import numpy as np
import cv2
from hwocr_common import INDEX, ENGLISH, emnist_holdout_mask

MIRROR = "*"  # written right after a letter whose shape is mirrored (backwards e, s, z ...)
CHARSET = list("abcdefghijklmnopqrstuvwxyz0123456789.,!?'- ") + [MIRROR]
# letters whose mirror image is still a letter or looks the same are never marked
# (b/d, p/q are read as the other letter; o, x, v ... look the same)
MIRRORABLE = set("cefgjkrsz")
MIRROR_P = 0.12
CAPS_P, CAPS_WORD_P, RULE_THROUGH_P = 0.25, 0.15, 0.4  # mixed case and lines written over rules  # share of mirrorable letters flipped in the child-style lines
CH2I = {c: i + 1 for i, c in enumerate(CHARSET)}  # 0 = CTC blank

WORDS = ("the a and is i to it was my he she we you they in on at for of with have has had be been are "
         "school people that this there their when then went want like love it lot more lately think will "
         "leave good but sad teachers very nice great learning dog cat sun big red bed bad dad mum friend "
         "play home book read write said because could would should what where who why your our day night "
         "happy little house tree water food eat come came go going saw see look jump run ran stop pond frog "
         "about after again also always animal another any around asked away back ball before best birthday "
         "brother sister bus but by call can car children class every family fast find first fish from fun "
         "garden girl boy got grow hand help here him her his how just keep kind know last laugh live long "
         "made make many me might morning much must name new next no not now off old once one only open other "
         "out over park party place please pull put rain ready right room round same say sea sleep small some "
         "soon start story street summer take tell than thank them these thing three time today together too "
         "two under until up us use walk warm way well were white wind window winter yes yesterday zoo").split()

EN_SWAP = {"b": "d", "d": "b", "p": "q", "q": "p", "n": "u", "u": "n", "m": "w", "w": "m"}


def misspell(w, rng):
    r = rng.random()
    L = list(w)
    if r < 0.55 or len(L) < 2:
        return w
    k = rng.random()
    i = int(rng.integers(len(L)))
    if k < 0.2 and any(c in EN_SWAP for c in L):
        j = [x for x, c in enumerate(L) if c in EN_SWAP]; i = int(rng.choice(j)); L[i] = EN_SWAP[L[i]]
    elif k < 0.4 and len(L) > 2:
        del L[i]  # left out
    elif k < 0.55:
        L.insert(i, L[i])  # doubled
    elif k < 0.7 and len(L) > 2:
        i = min(i, len(L) - 2); L[i], L[i + 1] = L[i + 1], L[i]  # order
    elif k < 0.85:
        vow = "aeiou"; v = [x for x, c in enumerate(L) if c in vow]
        if v: i = int(rng.choice(v)); L[i] = vow[int(rng.integers(5))]  # vowel swap (grat, scool)
    else:
        L = [c for c in L if not (c in "aeiou" and rng.random() < 0.4)] or L  # dropped vowels (hav, mor)
    return "".join(L)


class LetterPool:
    def __init__(self, npz):
        d = np.load(npz)
        X, y = d["emnist_train_X"], d["emnist_train_y"]
        keep = ~emnist_holdout_mask(y)
        X, y = X[keep], y[keep]
        self.by = {c: X[y == INDEX["en:" + c]] for c in ENGLISH}
        # digits: drawn from the font set is too clean; use a few strokes from letters instead (o, l)
        self.by.update({"0": self.by["o"], "1": self.by["l"]})

    def get(self, c, rng):
        p = self.by.get(c)
        return None if p is None else p[rng.integers(len(p))]


def paper(h, w, rng):
    base = rng.uniform(205, 250)
    img = np.full((h, w), base, np.float32)
    if rng.random() < 0.5:  # squared or ruled paper
        step = int(rng.integers(16, 34)); tone = base - rng.uniform(15, 45)
        off = int(rng.integers(step))
        for y in range(off, h, step):
            img[y:y + 1] = tone
        if rng.random() < 0.6:
            for x in range(off, w, step):
                img[:, x:x + 1] = tone
    img += cv2.GaussianBlur(rng.normal(0, 8, (h, w)).astype(np.float32), (0, 0), 12)
    return img


def child_line(pool, rng, H=64):
    n = int(rng.integers(2, 6))
    words = [misspell(WORDS[rng.integers(len(WORDS))], rng) for _ in range(n)]
    out_text = []
    x = 8; pieces = []
    letter_h = rng.uniform(22, 34)
    for wi, w in enumerate(words):
        caps_word = rng.random() < CAPS_WORD_P
        for c in w:
            im = pool.get(c, rng)
            if im is None:
                continue
            ys, xs = np.nonzero(im > 40)
            im = im[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
            flip = c in MIRRORABLE and rng.random() < MIRROR_P
            if flip:
                im = np.ascontiguousarray(im[:, ::-1])
            out_text.append(c + (MIRROR if flip else ""))
            # capitals mixed in (EMNIST letters are drawn upper or lower case); some words in
            # big capitals throughout, as on the "cat in the hat" page
            tall = c in "bdfhklt" or rng.random() < (0.9 if caps_word else CAPS_P)
            desc = c in "gjpqy"
            h = letter_h * (rng.uniform(1.2, 1.6) if tall else rng.uniform(0.75, 1.05)) * rng.uniform(0.85, 1.2)
            w_ = max(3, int(im.shape[1] * h / im.shape[0] * rng.uniform(0.8, 1.15)))
            im = cv2.resize(im, (w_, max(4, int(h))))
            base = H * 0.72 + rng.normal(0, 2.5) + 3 * np.sin(x / 60.0)
            top = int(base - im.shape[0] + (im.shape[0] * 0.35 if desc else 0))
            pieces.append((im, x, top))
            x += w_ + int(rng.uniform(-4, 6))  # touching and overlapping letters
        x += int(letter_h * rng.uniform(0.5, 1.4))
        if wi < len(words) - 1:
            out_text.append(" ")
    text = "".join(out_text)
    W = x + 8
    ink = np.zeros((H + 24, W + 16), np.uint8)
    for im, px, top in pieces:
        top = int(np.clip(top + 12, 0, ink.shape[0] - im.shape[0])); px = int(max(0, px))
        h, w = im.shape
        w = min(w, ink.shape[1] - px)
        ink[top:top + h, px:px + w] = np.maximum(ink[top:top + h, px:px + w], im[:, :w])
    # lean, thin pencil
    sh = rng.uniform(-0.35, 0.25)
    M = np.float32([[1, sh, -sh * ink.shape[0] / 2], [0, 1, 0]])
    ink = cv2.warpAffine(ink, M, (ink.shape[1], ink.shape[0]))
    if rng.random() < 0.6:
        ink = cv2.erode(ink, np.ones((2, 2), np.uint8))
    if rng.random() < RULE_THROUGH_P:
        # a ruled line the child wrote over: just under the letters or through their feet
        y = int(np.clip(H * 0.72 + 12 + rng.normal(4, 4), 0, ink.shape[0] - 2))
        slope = rng.uniform(-0.02, 0.02)
        x1 = ink.shape[1] - 1
        cv2.line(ink, (0, y), (x1, int(y + slope * x1)), int(rng.uniform(90, 200)), int(rng.integers(1, 3)))
    pg = paper(ink.shape[0], ink.shape[1], rng)
    tone = rng.uniform(20, 110)
    img = pg - (ink.astype(np.float32) / 255.0) * (pg - tone)
    img = cv2.GaussianBlur(img, (3, 3), rng.uniform(0.3, 1.0)) + rng.normal(0, 4, img.shape)
    return np.clip(img, 0, 255).astype(np.uint8), text


def clean_text(t):
    t = t.lower().replace("|", " ").replace(MIRROR, " ")
    t = re.sub(r"\s+", " ", "".join(c if c in CH2I else " " for c in t)).strip()
    return t


def iam_lines(lines_tar, ascii_tar):
    """Yields (line id, grey image, text)."""
    texts = {}
    with tarfile.open(ascii_tar) as t:
        m = [x for x in t.getmembers() if x.name.endswith("lines.txt")][0]
        for line in t.extractfile(m).read().decode("utf-8", "replace").splitlines():
            if line.startswith("#") or not line.strip():
                continue
            p = line.split(" ")
            if p[1] != "ok" and p[1] != "err":
                continue
            texts[p[0]] = (p[1], clean_text(" ".join(p[8:])))
    with tarfile.open(lines_tar) as t:
        for m in t:
            if not m.name.endswith(".png"):
                continue
            lid = os.path.basename(m.name)[:-4]
            if lid not in texts:
                continue
            img = cv2.imdecode(np.frombuffer(t.extractfile(m).read(), np.uint8), cv2.IMREAD_GRAYSCALE)
            if img is not None:
                yield lid, img, texts[lid][1]


class FontPool:
    """Handwriting fonts for made-up training lines (font_line). Pass only the "dev" fonts
    (testpack/make_pages.fonts_for(dir, "dev")): the "test" fonts are kept for scoring."""

    def __init__(self, paths):
        from PIL import ImageFont
        self.paths = list(paths)
        self._cache = {}
        self._IF = ImageFont

    def get(self, rng, size):
        p = self.paths[int(rng.integers(len(self.paths)))]
        k = (p, size)
        if k not in self._cache:
            self._cache[k] = self._IF.truetype(p, size)
        return self._cache[k]


def font_line(fonts, rng, H=64):
    """A child-style line written in a handwriting font, letter by letter with wobble (the same
    writer as testpack/make_pages.py), with misspellings; the text is the letters as drawn
    (lowercase, as the reader reads)."""
    import sys
    sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "testpack"))
    from make_pages import write_line
    n = int(rng.integers(2, 6))
    words = [misspell(WORDS[rng.integers(len(WORDS))], rng) for _ in range(n)]
    if rng.random() < 0.5:
        words[0] = words[0][:1].upper() + words[0][1:]
    size = int(rng.integers(40, 72))
    ink = write_line(fonts.get(rng, size), size, words, rng, 0.0)
    rows = np.nonzero(ink.max(1) > 0.2)[0]
    if len(rows) == 0:
        return None
    ink = ink[max(0, rows[0] - 4): rows[-1] + 5]
    ink = (np.clip(ink, 0, 1) * 255).astype(np.uint8)
    s = H / ink.shape[0] * rng.uniform(0.8, 1.0)
    ink = cv2.resize(ink, (max(8, int(ink.shape[1] * s)), max(8, int(ink.shape[0] * s))), interpolation=cv2.INTER_AREA)
    pad = H + 24 - ink.shape[0]
    ink = cv2.copyMakeBorder(ink, pad // 2, pad - pad // 2, 8, 8, cv2.BORDER_CONSTANT, value=0)
    if rng.random() < 0.4:
        ink = cv2.erode(ink, np.ones((2, 2), np.uint8))
    elif rng.random() < 0.3:
        ink = cv2.dilate(ink, np.ones((2, 2), np.uint8))
    if rng.random() < RULE_THROUGH_P:
        y = int(np.clip(ink.shape[0] * 0.72 + rng.normal(4, 4), 0, ink.shape[0] - 2))
        cv2.line(ink, (0, y), (ink.shape[1] - 1, y), int(rng.uniform(90, 200)), int(rng.integers(1, 3)))
    pg = paper(ink.shape[0], ink.shape[1], rng)
    tone = rng.uniform(20, 120)
    img = pg - (ink.astype(np.float32) / 255.0) * (pg - tone)
    img = cv2.GaussianBlur(img, (3, 3), rng.uniform(0.3, 1.2)) + rng.normal(0, 4, img.shape)
    return np.clip(img, 0, 255).astype(np.uint8), " ".join(words).lower()

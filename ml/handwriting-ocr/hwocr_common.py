"""Shared pieces of the Akshar handwriting reader: the class list and letter normalisation.

Every letter image, from any source, goes through `normalise` so training and reading see the same
thing: ink bright on black, cropped to the ink, longest side 24 px, centred in a 32 x 32 box.
"""
import numpy as np
import cv2

SIZE = 32
INNER = 24

ENGLISH = [chr(c) for c in range(ord('a'), ord('z') + 1)]
# DHCD folder order 1..36 (character_1_ka ... character_36_gya)
DHCD_CHARS = list("कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसह") + ["क्ष", "त्र", "ज्ञ"]
VOWELS = ["अ", "आ", "इ", "ई", "उ", "ऊ", "ऋ", "ए", "ऐ", "ओ", "औ", "अं", "अः"]
HINDI = VOWELS + DHCD_CHARS
CLASSES = ["en:" + c for c in ENGLISH] + ["hi:" + c for c in HINDI]
INDEX = {c: i for i, c in enumerate(CLASSES)}
EN_IDX = [INDEX["en:" + c] for c in ENGLISH]
HI_IDX = [INDEX["hi:" + c] for c in HINDI]

# Letters whose left-right mirror looks the same (or is another letter): no "written backwards" label.
# EMNIST letters merges upper and lower case, so both cases count.
NO_MIRROR = set("en:" + c for c in "bdpqilovwxhmntuay") | {"hi:ठ", "hi:ण"}

FORMS = ["normal", "reversed", "corrected"]


def normalise(img, ink_bright=True, thresh=None):
    """uint8 grey image -> uint8 32x32, ink bright. Returns None if there is no ink."""
    g = img if ink_bright else 255 - img
    if thresh is None:
        t, _ = cv2.threshold(g, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
        thresh = max(t, 40)
    ys, xs = np.nonzero(g > thresh)
    if len(xs) < 3:
        return None
    crop = g[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    h, w = crop.shape
    s = INNER / max(h, w)
    nh, nw = max(1, round(h * s)), max(1, round(w * s))
    crop = cv2.resize(crop, (nw, nh), interpolation=cv2.INTER_AREA)
    out = np.zeros((SIZE, SIZE), np.uint8)
    y0, x0 = (SIZE - nh) // 2, (SIZE - nw) // 2
    out[y0:y0 + nh, x0:x0 + nw] = crop
    m = out.max()
    if m > 0:
        out = (out.astype(np.float32) * (255.0 / m)).clip(0, 255).astype(np.uint8)
    return out


# The EMNIST test file we could get stops at "s". For t-z the last 400 training samples of each
# letter are kept out of training and used for testing instead.
HOLDOUT_LETTERS = "tuvwxyz"
HOLDOUT_PER_LETTER = 400


def emnist_holdout_mask(y):
    """Boolean mask over the EMNIST training rows (class indices y) that are kept out of training."""
    y = np.asarray(y)
    m = np.zeros(len(y), bool)
    for c in HOLDOUT_LETTERS:
        idx = np.nonzero(y == INDEX["en:" + c])[0]
        m[idx[-HOLDOUT_PER_LETTER:]] = True
    return m

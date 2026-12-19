"""Child-style print lines drawn from handwriting fonts (Google Fonts, OFL/Apache): each letter
rendered alone, distorted, then laid out like a child's line (uneven size, baseline, spacing,
capitals mixed in, misspellings). Labels are the letters drawn, lower case."""
import glob, os
import numpy as np, cv2
from PIL import Image, ImageDraw, ImageFont
from line_data import WORDS, misspell, paper

# The 36 fonts used (OFL or Apache 2.0, from github.com/google/fonts) are not committed: put the
# .ttf files in FONT_DIR. Six are kept for scoring only (VAL_FONTS).
FONT_DIR = os.environ.get("FONT_DIR", os.path.join(os.path.dirname(os.path.abspath(__file__)), "data", "fonts"))
FONTS = sorted(glob.glob(os.path.join(FONT_DIR, "*.ttf")))
VAL_FONTS = {"Kalam-Light.ttf", "Neucha.ttf", "Schoolbell-Regular.ttf", "ReenieBeanie.ttf", "Sriracha-Regular.ttf", "Sunshiney-Regular.ttf"}
CHARS = "abcdefghijklmnopqrstuvwxyz0123456789.,!?'-"

def _glyph(font, ch):
    im = Image.new("L", (160, 160), 0); d = ImageDraw.Draw(im)
    d.text((30, 20), ch, font=font, fill=255)
    a = np.array(im); ys, xs = np.nonzero(a > 60)
    if len(ys) == 0: return None
    return a[ys.min():ys.max() + 1, xs.min():xs.max() + 1], (ys.min() - 20)  # crop, top offset from the text origin

class FontPool:
    def __init__(self, val=False):
        self.g = {}; self.fonts = []
        for f in FONTS:
            if (os.path.basename(f) in VAL_FONTS) != val: continue
            font = ImageFont.truetype(f, 72)
            ref = _glyph(font, "x")
            if ref is None: continue
            xh = ref[0].shape[0]; base = ref[1] + xh  # baseline from 'x'
            fg = {}; self.fonts.append(fg)
            for ch in CHARS + CHARS[:26].upper():
                r = _glyph(font, ch)
                if r is None or r[0].shape[0] < 3: continue
                im, top = r
                # in x-heights: top relative to baseline, height
                fg[ch] = (im, (top - base) / xh, im.shape[0] / xh)
                self.g.setdefault(ch, []).append(fg[ch])

    def get(self, ch, rng, font=None):
        if font is not None and rng.random() > 0.08 and ch in self.fonts[font]:
            return self.fonts[font][ch]
        c = self.g.get(ch)
        return None if not c else c[rng.integers(len(c))]

def distort(im, rng):
    h, w = im.shape
    if rng.random() < 0.7:  # elastic wobble
        a = rng.uniform(0.3, 1.2); s = rng.uniform(5, 9)
        dx = cv2.GaussianBlur(rng.uniform(-1, 1, (h, w)).astype(np.float32), (0, 0), s) * a * s
        dy = cv2.GaussianBlur(rng.uniform(-1, 1, (h, w)).astype(np.float32), (0, 0), s) * a * s
        X, Y = np.meshgrid(np.arange(w, dtype=np.float32), np.arange(h, dtype=np.float32))
        im = cv2.remap(im, X + dx, Y + dy, cv2.INTER_LINEAR, borderValue=0)
    ang = rng.normal(0, 4)
    M = cv2.getRotationMatrix2D((w / 2, h / 2), ang, 1.0)
    pad = int(0.2 * max(h, w)) + 2
    im = cv2.copyMakeBorder(im, pad, pad, pad, pad, cv2.BORDER_CONSTANT, value=0)
    M[0, 2] += pad; M[1, 2] += pad
    im = cv2.warpAffine(im, M, (im.shape[1], im.shape[0]))
    ys, xs = np.nonzero(im > 40)
    return im[ys.min():ys.max() + 1, xs.min():xs.max() + 1] if len(ys) else im

def words_text(rng):
    n = int(rng.integers(2, 7))
    return [misspell(WORDS[rng.integers(len(WORDS))], rng) for _ in range(n)]

CAPS_WORD_P = 0.0; LOWRES_P = 0.0
def font_line(pool, rng, H=64, Z_AS_2=0.15, CAPS_P=0.03, CAPS_START=0.3, STRAY_P=0.25):
    words = words_text(rng)
    xh = rng.uniform(14, 24)  # x-height in px
    x = 8; pieces = []; text = []
    stroke = int(rng.integers(-1, 3)); font = int(rng.integers(len(pool.fonts)))
    for wi, w in enumerate(words):
        caps = rng.random() < CAPS_WORD_P
        for ci, c in enumerate(w):
            src = c
            if c == "z" and rng.random() < Z_AS_2: src = "2"
            elif c.isalpha() and (caps or rng.random() < CAPS_P or (ci == 0 and rng.random() < CAPS_START)): src = c.upper()
            r = pool.get(src, rng, font)
            if r is None: continue
            im, top, hh = r
            k = xh * rng.uniform(0.9, 1.12) / max(1.0, im.shape[0] / hh)  # scale so x-height ~ xh
            im = cv2.resize(im, (max(2, int(im.shape[1] * k * rng.uniform(0.85, 1.15))), max(2, int(im.shape[0] * k))))
            im = distort(im, rng)
            base = H * 0.68 + rng.normal(0, xh * 0.08) + xh * 0.15 * np.sin(x / (8 * xh))
            ty = int(base + top * xh * rng.uniform(0.9, 1.1))
            pieces.append((im, x, ty)); text.append(c)
            x += im.shape[1] + int(xh * rng.uniform(0.05, 0.45))
        if wi < len(words) - 1:
            x += int(xh * rng.uniform(0.6, 1.6)); text.append(" ")
    W = x + 8
    ink = np.zeros((H + 24, W + 16), np.uint8)
    for im, px, top in pieces:
        top = int(np.clip(top + 12, 0, ink.shape[0] - im.shape[0])); h, w = im.shape
        w = min(w, ink.shape[1] - px)
        ink[top:top + h, px:px + w] = np.maximum(ink[top:top + h, px:px + w], im[:, :w])
    if stroke > 0: ink = cv2.dilate(ink, np.ones((stroke + 1, stroke + 1), np.uint8))
    elif stroke < 0: ink = cv2.erode(ink, np.ones((2, 2), np.uint8))
    sh = rng.uniform(-0.3, 0.2)
    M = np.float32([[1, sh, -sh * ink.shape[0] / 2], [0, 1, 0]])
    ink = cv2.warpAffine(ink, M, (ink.shape[1], ink.shape[0]))
    if rng.random() < STRAY_P:  # a stray pen mark or dot that is not a letter (label unchanged)
        y = int(rng.integers(ink.shape[0] * 3 // 4, ink.shape[0])); x0 = int(rng.integers(0, ink.shape[1]))
        cv2.line(ink, (x0, y), (x0 + int(rng.integers(-6, 6)), y - int(rng.integers(3, 10))), 200, 1)
    pg = paper(ink.shape[0], ink.shape[1], rng)
    tone = rng.uniform(15, 120)
    img = pg - (ink.astype(np.float32) / 255.0) * (pg - tone)
    if rng.random() < 0.5:  # uneven light
        img *= np.linspace(rng.uniform(0.6, 1.0), rng.uniform(0.85, 1.0), img.shape[1])[None]
    img = cv2.GaussianBlur(img, (3, 3), rng.uniform(0.3, 1.2)) + rng.normal(0, 4, img.shape)
    out = np.clip(img, 0, 255).astype(np.uint8)
    if rng.random() < LOWRES_P:  # a small or soft photo: lose detail, then back to size
        f = rng.uniform(0.3, 0.6); sm = cv2.resize(out, None, fx=f, fy=f, interpolation=cv2.INTER_AREA)
        out = cv2.resize(sm, (out.shape[1], out.shape[0]), interpolation=cv2.INTER_LINEAR)
    if rng.random() < 0.3:
        q = int(rng.integers(25, 80)); out = cv2.imdecode(cv2.imencode(".jpg", out, [cv2.IMWRITE_JPEG_QUALITY, q])[1], 0)
    return out, "".join(text)

if __name__ == "__main__":
    rng = np.random.default_rng(0); p = FontPool()
    print(len(FONTS), {k: len(v) for k, v in list(p.g.items())[:5]})
    tiles = []
    for i in range(10):
        im, t = font_line(p, rng); print(t); tiles.append(cv2.resize(im, (int(im.shape[1] * 88 / im.shape[0]), 88)))
    W = max(t.shape[1] for t in tiles)
    cv2.imwrite("font_lines_sample.png", np.vstack([np.pad(t, ((0, 0), (0, W - t.shape[1])), constant_values=255) for t in tiles]))

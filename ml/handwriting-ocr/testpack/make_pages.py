"""Made-up photos of children's handwritten pages for scoring Show Ollie my writing offline.

Each page is one dictation sheet (sheets.json: the misspellings are planned, so the truth is
exact), written in a handwriting font the line reader never trained on, letter by letter with a
child's wobble (lean, size, baseline, spacing, a backwards letter now and then), on plain or ruled
paper, then "photographed": lines that slope and curve, the sheet turned and in perspective on a
desk, uneven light and shadow, blur, noise and JPEG.

  python make_pages.py sheets.json FONT_DIR OUT_DIR N [--seed 1] [--split dev|test]

Fonts are split in two (sorted by name, every third font is "test"): tune on dev pages, report on
test pages, so the scores aren't tuned to the fonts they are reported on.
Writes OUT_DIR/page_NNN.jpg and OUT_DIR/page_NNN.json ({"lines": [[[written, meant], ...]], "meta": {...}}).
"""
import argparse, glob, json, os
import numpy as np
import cv2
from PIL import Image, ImageDraw, ImageFont

MIRRORABLE = set("cefgjkrsz")
NOT_HANDWRITING = {"Sniglet", "PermanentMarker", "Itim"}  # too clean or too bold to stand for a child


def fonts_for(font_dir, split):
    fs = sorted(f for f in glob.glob(os.path.join(font_dir, "*.ttf")) if os.path.basename(f)[:-4] not in NOT_HANDWRITING)
    test = [f for i, f in enumerate(fs) if i % 3 == 2]
    return test if split == "test" else [f for f in fs if f not in test]


def glyph(font, ch, size, rng, mirror):
    """Ink mask (float 0..1) of one letter with a child's wobble, and its advance and baseline."""
    pad = size
    im = Image.new("L", (size * 3, size * 3), 0)
    d = ImageDraw.Draw(im)
    d.text((pad, pad), ch, font=font, fill=255)
    a = np.asarray(im, np.float32) / 255.0
    adv0 = max(1, int(round(font.getlength(ch))))
    if mirror:  # flip the letter in its own place
        a[:, pad:pad + adv0] = a[:, pad:pad + adv0][:, ::-1].copy()
    # lean, squash and grow each letter a little, about the middle of its baseline
    ang = rng.normal(0, 4.0); sy = rng.uniform(0.85, 1.2); sx = rng.uniform(0.9, 1.12)
    px, py = pad + adv0 / 2, pad + font.getmetrics()[0]
    R = cv2.getRotationMatrix2D((0, 0), ang, 1.0)
    A = R[:, :2] @ np.diag([sx, sy])
    M = np.hstack([A, (np.array([px, py]) - A @ np.array([px, py]))[:, None]])
    a = cv2.warpAffine(a, M, (a.shape[1], a.shape[0]))
    adv = font.getlength(ch) * sx
    return a, adv


def write_line(font, size, words, rng, mirror_p):
    """One written line as an ink mask, baseline at y = 2*size; returns mask and the letters drawn."""
    W = int(size * (sum(len(w) for w in words) * 1.1 + len(words) * 2.2) + 4 * size)
    H = size * 4
    canvas = np.zeros((H, W), np.float32)
    x = size * 0.5
    base_wave = rng.uniform(0, 2 * np.pi); wave_amp = rng.uniform(0, 0.12) * size; wave_len = rng.uniform(4, 12) * size
    for wi, w in enumerate(words):
        for ch in w:
            mirror = ch.lower() in MIRRORABLE and rng.random() < mirror_p
            g, adv = glyph(font, ch, size, rng, mirror)
            dy = int(rng.normal(0, 0.06 * size) + wave_amp * np.sin(base_wave + x / wave_len * 2 * np.pi))
            y0 = int(2 * size - size - font.getmetrics()[0]) + dy  # glyph's baseline lands on y = 2*size
            x0 = int(x) - size
            ys, xs = slice(max(0, y0), min(H, y0 + g.shape[0])), slice(max(0, x0), min(W, x0 + g.shape[1]))
            gy0, gx0 = ys.start - y0, xs.start - x0
            canvas[ys, xs] = np.maximum(canvas[ys, xs], g[gy0:gy0 + (ys.stop - ys.start), gx0:gx0 + (xs.stop - xs.start)])
            x += adv * rng.uniform(0.85, 1.15) + rng.normal(0, 0.04 * size)
        x += size * rng.uniform(0.45, 1.5)  # children space words very unevenly
    cols = np.nonzero(canvas.max(0) > 0.2)[0]
    return canvas[:, : int(cols[-1] + size) if len(cols) else W]


def paper(h, w, rng, ruled, spacing, top):
    base = rng.uniform(225, 252)
    tint = np.array([base, base - rng.uniform(0, 8), base - rng.uniform(0, 18)])  # white to cream (RGB)
    img = np.ones((h, w, 3), np.float32) * tint
    img += cv2.GaussianBlur(rng.normal(0, 6, (h, w)).astype(np.float32), (0, 0), 6)[..., None]
    if ruled:
        rule = np.array([150, 170, 210]) if rng.random() < 0.7 else np.array([170, 170, 170])
        for y in np.arange(top, h, spacing):
            y = int(y)
            img[y:y + 2] = img[y:y + 2] * 0.4 + rule * 0.6
        if rng.random() < 0.5:
            x = int(w * 0.1); img[:, x:x + 2] = img[:, x:x + 2] * 0.4 + np.array([220, 120, 120]) * 0.6
    return img


def desk(h, w, rng):
    kind = rng.integers(3)
    if kind == 0:  # dark table
        col = rng.uniform(20, 70, 3)
    elif kind == 1:  # wood
        col = np.array([rng.uniform(90, 150), rng.uniform(60, 100), rng.uniform(30, 60)])
    else:  # grey / bedsheet
        col = rng.uniform(110, 180) * np.ones(3)
    img = np.ones((h, w, 3), np.float32) * col
    streak = cv2.GaussianBlur(rng.normal(0, 25, (h, w // 8 + 1)).astype(np.float32), (0, 0), 3)
    img += cv2.resize(streak, (w, h))[..., None] * (0.6 if kind == 1 else 0.2)
    return img


def make_page(sheet, font_path, rng, hard):
    size = int(rng.uniform(34, 60))  # glyph size on the sheet (px); letters end up 12-30 px high in the photo
    font = ImageFont.truetype(font_path, size)
    mirror_p = rng.uniform(0, 0.08)
    lines = [write_line(font, size, [w for w, _ in L], rng, mirror_p) for L in sheet["lines"]]
    spacing = int(size * rng.uniform(1.7, 2.6))
    PW = int(max(l.shape[1] for l in lines) + size * rng.uniform(1.5, 4))
    PH = int(spacing * (len(lines) + rng.uniform(1.5, 5)))
    PW, PH = max(PW, int(PH * 0.7)), max(PH, int(PW * 0.6))
    ruled = rng.random() < 0.45
    top = int(spacing * rng.uniform(0.8, 1.6))
    img = paper(PH, PW, rng, ruled, spacing, top)
    ink = np.zeros((PH, PW), np.float32)
    slope = rng.normal(0, 4 if hard else 1.2)  # degrees, the whole page written sloping
    for i, L in enumerate(lines):
        y_base = top + i * spacing - (0 if not ruled else int(rng.uniform(0, 0.15) * size))
        x0 = int(size * rng.uniform(0.6, 2.0))
        ls = slope + rng.normal(0, 1.5 if hard else 0.5)
        bend = rng.normal(0, 0.25 if hard else 0.05) * size  # the line sags or rises in the middle
        h, w = L.shape
        mx = np.arange(w, dtype=np.float32)[None].repeat(h, 0)
        my = np.arange(h, dtype=np.float32)[:, None].repeat(w, 1)
        off = np.tan(np.radians(ls)) * mx[0] + bend * np.sin(np.pi * mx[0] / max(1, w))
        # place the line with its baseline (y = 2*size inside L) at y_base, bent by off
        for xx in range(0, w, 4):
            seg = L[:, xx:xx + 4]
            yy = int(y_base - 2 * size + off[xx])
            ys, xs = max(0, yy), x0 + xx
            ye, xe = min(PH, yy + h), min(PW, xs + seg.shape[1])
            if ye <= ys or xe <= xs:
                continue
            ink[ys:ye, xs:xe] = np.maximum(ink[ys:ye, xs:xe], seg[ys - yy:ye - yy, : xe - xs])
    pencil = rng.random() < 0.5
    if pencil:
        tone = np.array([rng.uniform(70, 120)] * 3)
        tex = np.clip(rng.normal(1, 0.25, ink.shape), 0.3, 1.2).astype(np.float32)
        ink = ink * tex * rng.uniform(0.6, 0.9)
    else:
        tone = np.array([20, 30, rng.uniform(60, 120)]) if rng.random() < 0.6 else np.array([25, 25, 25])
    img = img * (1 - ink[..., None]) + tone * ink[..., None]
    meta = {"font": os.path.basename(font_path)[:-4], "size": size, "ruled": bool(ruled), "pencil": bool(pencil),
            "slope": round(float(slope), 1), "hard": bool(hard)}
    return np.clip(img, 0, 255).astype(np.uint8), meta


def photograph(page, rng, hard, out_long=2048):
    ph, pw = page.shape[:2]
    if rng.random() < (0.15 if hard else 0.35):  # a flat, straight photo filling the frame
        scale = out_long / max(ph, pw)
        img = cv2.resize(page, (int(pw * scale), int(ph * scale)), interpolation=cv2.INTER_AREA).astype(np.float32)
        meta = {"desk": False}
    else:
        OH, OW = out_long, int(out_long * 0.75)
        fill = rng.uniform(0.55, 0.9)
        s = fill * min(OW / pw, OH / ph)
        cx, cy = OW / 2 + rng.normal(0, OW * 0.04), OH / 2 + rng.normal(0, OH * 0.04)
        ang = np.radians(rng.normal(0, 8 if hard else 3))
        corners = np.array([[-pw / 2, -ph / 2], [pw / 2, -ph / 2], [pw / 2, ph / 2], [-pw / 2, ph / 2]]) * s
        R = np.array([[np.cos(ang), -np.sin(ang)], [np.sin(ang), np.cos(ang)]])
        dst = corners @ R.T + [cx, cy]
        dst += rng.normal(0, (0.04 if hard else 0.015) * OW, dst.shape)  # perspective
        M = cv2.getPerspectiveTransform(np.float32([[0, 0], [pw, 0], [pw, ph], [0, ph]]), np.float32(dst))
        bg = desk(OH, OW, rng)
        warped = cv2.warpPerspective(page, M, (OW, OH), flags=cv2.INTER_AREA).astype(np.float32)
        mask = cv2.warpPerspective(np.ones((ph, pw), np.float32), M, (OW, OH))
        img = bg * (1 - mask[..., None]) + warped * mask[..., None]
        meta = {"desk": True}
    h, w = img.shape[:2]
    # light: a soft gradient, sometimes a hand or phone shadow
    gx, gy = np.meshgrid(np.linspace(-1, 1, w), np.linspace(-1, 1, h))
    th = rng.uniform(0, 2 * np.pi)
    light = 1 - rng.uniform(0.05, 0.35 if hard else 0.2) * (0.5 + 0.5 * (np.cos(th) * gx + np.sin(th) * gy))
    if rng.random() < (0.5 if hard else 0.2):
        c = (rng.uniform(-1, 1), rng.uniform(-1, 1)); r = rng.uniform(0.3, 0.8)
        d = np.sqrt((gx - c[0]) ** 2 + (gy - c[1]) ** 2)
        light *= 1 - rng.uniform(0.15, 0.4) * cv2.GaussianBlur((d < r).astype(np.float32), (0, 0), w * 0.05)
        meta["shadow"] = True
    img = img * light[..., None] * rng.uniform(0.8, 1.05)
    sigma = rng.uniform(0.3, 1.6 if hard else 0.9)
    img = cv2.GaussianBlur(img, (0, 0), sigma)
    img += rng.normal(0, rng.uniform(2, 6), img.shape)
    img = np.clip(img, 0, 255).astype(np.uint8)
    q = int(rng.uniform(55, 90))
    ok, enc = cv2.imencode(".jpg", img[..., ::-1], [cv2.IMWRITE_JPEG_QUALITY, q])
    meta.update({"blur": round(float(sigma), 2), "jpeg": q})
    return enc, meta


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("sheets"); ap.add_argument("fonts"); ap.add_argument("out"); ap.add_argument("n", type=int)
    ap.add_argument("--seed", type=int, default=1); ap.add_argument("--split", default="dev")
    a = ap.parse_args()
    rng = np.random.default_rng(a.seed)
    sheets = json.load(open(a.sheets))
    fonts = fonts_for(a.fonts, a.split)
    os.makedirs(a.out, exist_ok=True)
    for k in range(a.n):
        sheet = sheets[k % len(sheets)]
        hard = k % 2 == 1
        page, meta = make_page(sheet, fonts[int(rng.integers(len(fonts)))], rng, hard)
        enc, m2 = photograph(page, rng, hard)
        meta.update(m2); meta["sheet"] = sheet["sheet"]
        name = os.path.join(a.out, "page_%03d" % k)
        enc.tofile(name + ".jpg")
        json.dump({"lines": sheet["lines"], "meta": meta}, open(name + ".json", "w"))
    print(a.n, "pages in", a.out, "fonts:", ", ".join(os.path.basename(f)[:-4] for f in fonts))


if __name__ == "__main__":
    main()

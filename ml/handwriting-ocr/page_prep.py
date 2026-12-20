"""Python twin of the app's PagePrep.kt (Prabhat's page clean-up, PR 30), line for line, so the
offline scores measure what the phone does:
  1. find the paper (largest bright shape), paint everything outside it paper colour, crop to it,
  2. flatten the light (divide by the page's own blurred brightness),
  3. turn the page so its lines are level (the angle where rows of ink are tightest).
The app reads both the photo as taken and this cleaned page and keeps the more confident reading
(app_reader.read_page does the same).
"""
import math
import os
import numpy as np
import cv2

MAX_ANGLE, STEP, TURN_GAIN, MIN_TURN = 20.0, 0.5, 1.05, 1.0


def prepare(grey):
    cropped = crop_to_paper(grey)
    out = flatten_light(cropped if cropped is not None else grey)
    # word-sized ink only: a shadow edge or the paper's edge left in the crop can't set the angle
    # (all the ink settles the angle more finely, so it is used unless the two disagree a lot)
    angle = skew_angle(out)
    if WORD_SKEW:
        words = best_angle(*ink_points(out))
        if abs(words - angle) > SKEW_DISAGREE:
            angle = words
    if abs(angle) >= MIN_TURN:
        out = rotate(out, angle)
    return out


def crop_to_paper(grey):
    h, w = grey.shape
    s = min(1.0, 1000.0 / max(h, w))
    small = cv2.resize(grey, (max(1, int(w * s)), max(1, int(h * s))), interpolation=cv2.INTER_AREA)
    blur = cv2.GaussianBlur(small, (5, 5), 0)
    _, b = cv2.threshold(blur, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
    cs, _ = cv2.findContours(b, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    if not cs:
        return None
    best = max(cs, key=cv2.contourArea)
    frac = cv2.contourArea(best) / float(small.shape[0] * small.shape[1])
    if frac < 0.10 or frac > 0.97:
        return None
    m = np.zeros(small.shape, np.uint8)
    cv2.drawContours(m, [best], -1, 255, -1)
    k = max(3, int(0.015 * min(small.shape)))
    m = cv2.erode(m, cv2.getStructuringElement(cv2.MORPH_RECT, (k, k)))
    mask = cv2.resize(m, (w, h), interpolation=cv2.INTER_NEAREST)
    x, y, bw, bh = cv2.boundingRect(mask)
    if bw < 16 or bh < 16:
        return None
    vals = grey[mask != 0]
    hist = np.bincount(vals, minlength=256)
    paper = int(np.searchsorted(np.cumsum(hist) * 2, hist.sum()))
    crop = grey[y:y + bh, x:x + bw].copy()
    crop[mask[y:y + bh, x:x + bw] == 0] = paper
    return crop


def flatten_light(grey):
    k = max(15, (int(0.04 * max(grey.shape)) // 2) * 2 + 1)
    el = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (k, k))
    bg = cv2.morphologyEx(grey, cv2.MORPH_CLOSE, el)
    bg = cv2.GaussianBlur(bg, (0, 0), k / 4).astype(np.float32)
    bg = np.maximum(bg, 1.0)
    f = grey.astype(np.float32) * 235.0 / bg
    return np.clip(np.round(f), 0, 255).astype(np.uint8)


def skew_angle(grey):
    h, w = grey.shape
    s = min(1.0, 800.0 / max(h, w))
    small = cv2.resize(grey, (max(1, int(w * s)), max(1, int(h * s))), interpolation=cv2.INTER_AREA)
    small = cv2.GaussianBlur(small, (3, 3), 0)
    _, ink = cv2.threshold(small, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    ys, xs = np.nonzero(ink)
    return best_angle(xs, ys, ink.shape[1], ink.shape[0])


def best_angle(xs, ys, w, h):
    if len(xs) == 0:
        return 0.0
    cx, cy = w / 2.0, h / 2.0
    span = (w + h) * 2 + 4
    xs = np.asarray(xs, np.float64); ys = np.asarray(ys, np.float64)

    def score(deg):
        r = math.radians(deg)
        y = -(xs - cx) * math.sin(r) + (ys - cy) * math.cos(r) + cy
        k = np.clip(np.floor(y + 0.5).astype(np.int64) + span // 4, 0, span - 1)
        rows = np.bincount(k, minlength=span).astype(np.float64)
        return float((rows * rows).sum())

    flat = score(0.0)
    best, best_s = 0.0, flat
    a = -MAX_ANGLE
    while a <= MAX_ANGLE + 1e-9:
        sc = score(a)
        if sc > best_s:
            best_s, best = sc, a
        a += STEP
    return best if abs(best) >= MIN_TURN and best_s > TURN_GAIN * flat else 0.0


def rotate(grey, deg):
    h, w = grey.shape
    paper = int(np.percentile(grey, 90))
    m = cv2.getRotationMatrix2D((w / 2.0, h / 2.0), deg, 1.0)
    r = math.radians(deg)
    nw = int(h * abs(math.sin(r)) + w * abs(math.cos(r)))
    nh = int(h * abs(math.cos(r)) + w * abs(math.sin(r)))
    m[0, 2] += nw / 2.0 - w / 2.0
    m[1, 2] += nh / 2.0 - h / 2.0
    return cv2.warpAffine(grey, m, (nw, nh), flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_CONSTANT, borderValue=paper)


def score(words):
    """How good a page reading is (PagePrep.score): sure letters +1, very unsure -0.5."""
    s = 0.0
    for w in words:
        for l in w["letters"]:
            s += 1.0 if l["p"] >= 0.9 else (-0.5 if l["p"] < 0.5 else 0.0)
    return s


# ---- v2 paper finder (19 Dec): follows the paper through soft shadows ----
GROW_SIDE = 400      # the photo is shrunk to this many pixels on its long side to find the paper
GROW_STEP = 4        # neighbouring paper pixels differ by at most this much (a shadow fades slowly; the paper's edge is a jump)
GROW_FLOOR = 0.45    # and are at least this share of the brightest paper (a dark desk never joins)


def paper_mask_grow(grey):
    """Mask (full size, 0/255) of the sheet found by growing from its brightest part across
    smooth changes only, so a shadow across the page stays paper and the desk does not join;
    None when no clear sheet is found."""
    h, w = grey.shape
    s = GROW_SIDE / max(h, w)
    sw, sh = max(1, int(w * s)), max(1, int(h * s))
    small = cv2.resize(grey, (sw, sh), interpolation=cv2.INTER_AREA)
    k = max(3, int(0.03 * max(sw, sh)) | 1)
    small = cv2.morphologyEx(small, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (k, k)))  # ink and rules filled in
    small = cv2.medianBlur(small, 5)
    blur = cv2.GaussianBlur(small, (0, 0), max(sw, sh) / 20)
    sy, sx = np.unravel_index(int(np.argmax(blur)), blur.shape)
    seed_v = int(small[sy, sx])
    floor = GROW_FLOOR * seed_v
    v = small.astype(np.int32)
    mask = np.zeros((sh, sw), np.uint8)
    mask[sy, sx] = 1
    stack = [(sy, sx)]
    while stack:
        y, x = stack.pop()
        c = v[y, x]
        for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
            if 0 <= ny < sh and 0 <= nx < sw and not mask[ny, nx]:
                n = v[ny, nx]
                if abs(n - c) <= GROW_STEP and n >= floor:
                    mask[ny, nx] = 1
                    stack.append((ny, nx))
    frac = mask.mean()
    if frac > 0.97:
        return "whole"  # the sheet fills the photo: nothing to cut away
    if frac < 0.10:
        return None
    # fill holes (big blots of ink, a sticker) and smooth the edge
    m = (mask * 255).astype(np.uint8)
    cs, _ = cv2.findContours(m, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    m = np.zeros_like(m)
    cv2.drawContours(m, [max(cs, key=cv2.contourArea)], -1, 255, -1)
    e = max(3, int(0.015 * min(sw, sh)))
    m = cv2.erode(m, cv2.getStructuringElement(cv2.MORPH_RECT, (e, e)))
    return cv2.resize(m, (w, h), interpolation=cv2.INTER_NEAREST)


def crop_with_mask(grey, mask):
    x, y, bw, bh = cv2.boundingRect(mask)
    if bw < 16 or bh < 16:
        return None
    vals = grey[mask != 0]
    hist = np.bincount(vals, minlength=256)
    paper = int(np.searchsorted(np.cumsum(hist) * 2, hist.sum()))
    crop = grey[y:y + bh, x:x + bw].copy()
    crop[mask[y:y + bh, x:x + bw] == 0] = paper
    return crop


def crop_to_paper2(grey):
    m = paper_mask_grow(grey)
    if isinstance(m, str):
        return None
    if m is None:
        return crop_to_paper(grey)
    if PERSPECTIVE:
        q = paper_quad(m)
        if q is not None:
            return flatten_quad(grey, q)
    return crop_with_mask(grey, m)


# ---- v4 (20 Dec): a flat page photographed at a slant (the far edge looks shorter) ----
# When the grown paper is clearly four-sided with all four corners inside the photo, the page is
# stretched back into a rectangle. Anything less certain (a corner hidden, a torn or bent edge,
# a page that is already square on) keeps the plain crop.
PERSPECTIVE = os.environ.get("PERSP", "1") == "1"
QUAD_FILL = 0.92     # the four corners must hold this much of the paper's outline
QUAD_EDGE = 0.01     # a corner this close to the photo's edge (fraction of side) may be the photo's corner
QUAD_SLANT = 3.0     # degrees off square (or 4% side difference) before it is worth stretching


def order_corners(pts):
    """tl, tr, br, bl."""
    pts = np.asarray(pts, np.float64).reshape(4, 2)
    s = pts.sum(1); d = pts[:, 1] - pts[:, 0]
    return np.array([pts[np.argmin(s)], pts[np.argmin(d)], pts[np.argmax(s)], pts[np.argmax(d)]])


def paper_quad(mask):
    """The paper's four corners (tl, tr, br, bl) when it is a clean slanted quadrilateral, else None."""
    h, w = mask.shape
    cs, _ = cv2.findContours(mask, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    if not cs:
        return None
    c = max(cs, key=cv2.contourArea)
    area = cv2.contourArea(c)
    if area < 0.15 * h * w:
        return None
    hull = cv2.convexHull(c)
    q = cv2.approxPolyDP(hull, 0.02 * cv2.arcLength(hull, True), True)
    if len(q) != 4 or not cv2.isContourConvex(q):
        return None
    if area < QUAD_FILL * cv2.contourArea(q):
        return None  # torn, bent or partly hidden: not a clean four-sided page
    q = order_corners(q)
    mx, my = QUAD_EDGE * w, QUAD_EDGE * h
    for x, y in q:
        if x <= mx or x >= w - 1 - mx or y <= my or y >= h - 1 - my:
            return None  # the page runs off the photo there: that corner is not the page's
    def ang(a, b, c_):
        v1, v2 = a - b, c_ - b
        return math.degrees(math.acos(np.clip(np.dot(v1, v2) / (np.linalg.norm(v1) * np.linalg.norm(v2) + 1e-9), -1, 1)))
    off = max(abs(90 - ang(q[k - 1], q[k], q[(k + 1) % 4])) for k in range(4))
    side = [np.linalg.norm(q[(k + 1) % 4] - q[k]) for k in range(4)]
    ratio = min(side[0], side[2]) / max(side[0], side[2]), min(side[1], side[3]) / max(side[1], side[3])
    if off < QUAD_SLANT and min(ratio) > 0.96:
        return None  # already square on: the crop and turn handle it
    return q


def flatten_quad(grey, q):
    """The page inside corners q (tl, tr, br, bl) stretched to a rectangle as long as its longer sides."""
    tl, tr, br, bl = q
    W = int(round(max(np.linalg.norm(tr - tl), np.linalg.norm(br - bl))))
    H = int(round(max(np.linalg.norm(bl - tl), np.linalg.norm(br - tr))))
    dst = np.array([[0, 0], [W - 1, 0], [W - 1, H - 1], [0, H - 1]], np.float32)
    M = cv2.getPerspectiveTransform(q.astype(np.float32), dst)
    return cv2.warpPerspective(grey, M, (W, H), flags=cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE)


def prepare2(grey):
    cropped = crop_to_paper2(grey)
    out = flatten_light(cropped if cropped is not None else grey)
    # word-sized ink only: a shadow edge or the paper's edge left in the crop can't set the angle
    # (all the ink settles the angle more finely, so it is used unless the two disagree a lot)
    angle = skew_angle(out)
    if WORD_SKEW:
        words = best_angle(*ink_points(out))
        if abs(words - angle) > SKEW_DISAGREE:
            angle = words
    if abs(angle) >= MIN_TURN:
        out = rotate(out, angle)
    return out


# ---- v3 (19 Dec night): pages photographed turned (sideways, or at 30-60°) ----
# The team's first real sheets were often shot with the page turned a quarter or at a steep
# slant; the level-lines search only looked 20° each way. Here the search covers every angle
# (lines are lines whichever way round), and a sideways page is read both ways round.
WIDE_STEP = 1.0
SKEW_DISAGREE = 5.0
WORD_SKEW = os.environ.get("WORDSKEW", "1") == "1"


def best_angle_wide(xs, ys, w, h):
    """Angle in [-90, 90) whose turn packs the ink into the tightest rows (coarse 1°, then 0.25°)."""
    if len(xs) == 0:
        return 0.0
    cx, cy = w / 2.0, h / 2.0
    span = (w + h) * 2 + 4
    xs = np.asarray(xs, np.float64); ys = np.asarray(ys, np.float64)

    def score(deg):
        r = math.radians(deg)
        y = -(xs - cx) * math.sin(r) + (ys - cy) * math.cos(r) + cy
        k = np.clip(np.floor(y + 0.5).astype(np.int64) + span // 4, 0, span - 1)
        rows = np.bincount(k, minlength=span).astype(np.float64)
        return float((rows * rows).sum())

    flat = score(0.0)
    best, best_s = 0.0, flat
    a = -90.0
    while a < 90.0 - 1e-9:
        sc = score(a)
        if sc > best_s:
            best_s, best = sc, a
        a += WIDE_STEP
    c = best
    for k in range(-4, 5):
        a = c + k * 0.25
        sc = score(a)
        if sc > best_s:
            best_s, best = sc, a
    if best >= 90.0:
        best -= 180.0
    return best if abs(best) >= MIN_TURN and best_s > TURN_GAIN * flat else 0.0


def ink_points(grey):
    h, w = grey.shape
    s = min(1.0, 800.0 / max(h, w))
    small = cv2.resize(grey, (max(1, int(w * s)), max(1, int(h * s))), interpolation=cv2.INTER_AREA)
    small = cv2.GaussianBlur(small, (3, 3), 0)
    _, ink = cv2.threshold(small, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    # only word-sized ink: the paper's edge, the desk, rules and margins are long straight shapes
    # that would pull the angle to themselves (a page edge down one side reads as "sideways")
    n, lab, st, _ = cv2.connectedComponentsWithStats(ink, 8)
    big = max(ink.shape)
    keep = np.zeros(n, bool)
    for i in range(1, n):
        if max(st[i][2], st[i][3]) < BIG_SHAPE * big:
            keep[i] = True
    ys, xs = np.nonzero(keep[lab])
    return xs, ys, ink.shape[1], ink.shape[0]


BIG_SHAPE = 0.25  # an ink shape longer than this share of the page is not a word


def flat_page(grey):
    """The sheet cropped out (shadow-following finder) with flat light, not yet turned."""
    cropped = crop_to_paper2(grey)
    return flatten_light(cropped if cropped is not None else grey)


def turned_pages(grey):
    """[(name, page)] to read for a photo whose lines are steep: the page turned level, and for a
    sideways page also the other way round (which way up it was is not known from the lines)."""
    flat = flat_page(grey)
    a = best_angle_wide(*ink_points(flat))
    def level(deg):
        page = rotate(flat, deg) if abs(deg) >= MIN_TURN else flat
        fine = skew_angle(page)  # the small-turn search on all the ink settles the last degree
        return rotate(page, fine) if abs(fine) >= MIN_TURN else page
    out = [("turned", level(a))]
    if abs(a) > 45:
        out.append(("turned other way", level(a + 180.0 if a < 0 else a - 180.0)))
    return a, out

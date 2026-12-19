"""Finds handwritten text lines on a page by grouping ink blobs, not by boxes, so a line's crop
holds only its own ink (children's lines crowd and cross each other).

  find_lines(grey) -> list of {"box": (x0,y0,x1,y1), "image": grey crop with only this line's ink}
"""
import numpy as np
import cv2


# Children space words widely (up to 4 letter heights on the "my weekend" page): blobs chain
# across gaps of up to CHAIN_GAP letter heights, and line pieces at the same height join across
# up to JOIN_GAP.
CHAIN_GAP, JOIN_GAP = 3.5, 8.0
import math
import os
VERTICAL_RULES = os.environ.get("VRULES", "1") == "1"


def ink_mask(grey):
    g = cv2.GaussianBlur(grey, (3, 3), 0)
    t, b = cv2.threshold(g, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    # drop ruled / squared paper lines: long thin runs
    h, w = b.shape
    for k in ((max(25, w // 12), 1), (1, max(25, h // 12))):
        lines = cv2.morphologyEx(b, cv2.MORPH_OPEN, cv2.getStructuringElement(cv2.MORPH_RECT, k))
        b = cv2.subtract(b, lines)
    # sloping rules that the straight opening above misses: long, nearly flat straight lines
    segs = cv2.HoughLinesP(b, 1, np.pi / 360, threshold=max(40, w // 8), minLineLength=w // 4, maxLineGap=max(4, w // 150))
    if segs is not None:
        for x1, y1, x2, y2 in np.asarray(segs).reshape(-1, 4):
            if abs(y2 - y1) <= 0.12 * abs(x2 - x1):
                cv2.line(b, (int(x1), int(y1)), (int(x2), int(y2)), 0, 3)
    # margin rules that lean a little once the page is turned level: long, nearly upright lines
    # (a quarter of the page high; no letter is that tall)
    if VERTICAL_RULES:
        segs = cv2.HoughLinesP(b, 1, np.pi / 360, threshold=max(40, h // 8), minLineLength=h // 4, maxLineGap=max(4, h // 150))
        if segs is not None:
            for x1, y1, x2, y2 in np.asarray(segs).reshape(-1, 4):
                if abs(x2 - x1) <= 0.12 * abs(y2 - y1):
                    cv2.line(b, (int(x1), int(y1)), (int(x2), int(y2)), 0, 3)
    # what is left of the rules after letters cut them: thin dashes along a row or column.
    # A piece is dropped when it is much thinner than the letters and at least 3 times as long.
    n, lab, st, _ = cv2.connectedComponentsWithStats(b, 8)
    if n > 2:
        hs = st[1:, 3]; big = hs[hs >= np.percentile(hs, 50)]
        lh = float(np.median(big)) if len(big) else 10.0
        thin = max(3, int(round(0.15 * lh)))
        drop = np.zeros(n, bool)
        for i in range(1, n):
            x, y, w_, h_, a = st[i]
            if (h_ <= thin and w_ >= 3 * h_) or (w_ <= thin and h_ >= 3 * w_ and h_ > 1.5 * lh):
                drop[i] = True
        # a margin rule broken by the letters: thin upright pieces stacked at one x
        upr = [i for i in range(1, n) if not drop[i] and st[i][2] <= thin and st[i][3] >= 2 * st[i][2]]
        for i in upr:
            same = [j for j in upr if abs((st[j][0] + st[j][2] / 2) - (st[i][0] + st[i][2] / 2)) <= 3]
            if len(same) >= 3:
                drop[i] = True
        b[drop[lab]] = 0
    if PAGE_MARKS:
        b = remove_page_marks(b)
    return b


PAGE_MARKS = os.environ.get("MARKS", "1") == "1"
BIG_SHAPE = 3.5  # no handwritten letter is taller than this many letter heights
DOT_CHAIN = 6.0  # dotted / dashed rules: small marks chained over at least this many letter heights


def letter_height(st):
    """Typical letter height from component stats, ignoring dots and dashes (they can outnumber letters)."""
    if len(st) < 2:
        return 10.0
    area = st[1:, 4]
    keep = area >= max(20, 0.05 * np.percentile(area, 99))
    hs = st[1:, 3][keep]
    return float(np.median(hs)) if len(hs) else 10.0


def remove_page_marks(b):
    """Takes out what the notebook printed: dotted and dashed rules (rows or columns of small marks)
    and tick boxes (hollow squares stacked in a column). Letters are never part of these: only small
    marks in long straight chains and squares repeated down the page go."""
    n, lab, st, _ = cv2.connectedComponentsWithStats(b, 8)
    if n < 4:
        return b
    lh = letter_height(st)
    drop = np.zeros(n, bool)
    # small marks: dots and short dashes
    small = np.zeros(n, bool)
    for i in range(1, n):
        x, y, w_, h_, a = st[i]
        if max(w_, h_) <= 0.8 * lh and min(w_, h_) <= 0.3 * lh:
            small[i] = True
    idx = np.nonzero(small)[0]
    if len(idx) >= 5:
        cx = st[idx, 0] + st[idx, 2] / 2.0; cy = st[idx, 1] + st[idx, 3] / 2.0
        gap = 3.0 * lh  # a rule can run under a word: hop over it
        for horiz in (True, False):
            parent = list(range(len(idx)))

            def find(k):
                while parent[k] != k:
                    parent[k] = parent[parent[k]]; k = parent[k]
                return k
            for a in range(len(idx)):
                dx = np.abs(cx - cx[a]); dy = np.abs(cy - cy[a])
                along, across = (dx, dy) if horiz else (dy, dx)
                near = np.nonzero((along <= gap) & (across <= 0.08 * along + 0.1 * lh))[0]
                for c in near:
                    if c != a:
                        parent[find(c)] = find(a)
            groups = {}
            for k in range(len(idx)):
                groups.setdefault(find(k), []).append(k)
            for g in groups.values():
                if len(g) < 5:
                    continue
                u, v = (cx[g], cy[g]) if horiz else (cy[g], cx[g])
                if u.max() - u.min() < DOT_CHAIN * lh:
                    continue
                # a chain can pick up a stray speck or two: fit, keep the marks on the line, fit again
                g = np.array(g)
                for _ in range(3):
                    fit = np.polyfit(u, v, 1)
                    on = np.abs(np.polyval(fit, u) - v) <= 0.15 * lh
                    if on.all() or on.sum() < 5:
                        break
                    g, u, v = g[on], u[on], v[on]
                if (len(g) >= 5 and u.max() - u.min() >= DOT_CHAIN * lh and abs(fit[0]) <= 0.35
                        and np.abs(np.polyval(fit, u) - v).max() <= 0.15 * lh):
                    drop[idx[g]] = True
    # paper edges, folds and shadows show up as very tall shapes; printed rules as long flat strokes
    for i in range(1, n):
        x, y, w_, h_, a = st[i]
        if h_ > BIG_SHAPE * lh or (w_ >= 4 * lh and h_ <= 0.35 * lh):
            drop[i] = True
    # tick boxes: hollow, square, about a letter or two high, three or more in a column
    boxes = []
    for i in range(1, n):
        x, y, w_, h_, a = st[i]
        if 0.5 * lh <= h_ <= 2.5 * lh and 0.75 <= w_ / max(1, h_) <= 1.33 and a < 0.45 * w_ * h_:
            m = (lab[y:y + h_, x:x + w_] == i).astype(np.uint8)
            cs, _ = cv2.findContours(m, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
            hull = cv2.contourArea(cv2.convexHull(max(cs, key=cv2.contourArea))) if cs else 0
            inner = m[h_ // 4: h_ - h_ // 4, w_ // 4: w_ - w_ // 4]
            if hull >= 0.85 * w_ * h_ and inner.mean() < 0.05:
                boxes.append(i)
    for i in boxes:
        cx = st[i][0] + st[i][2] / 2
        col = [j for j in boxes if abs(st[j][0] + st[j][2] / 2 - cx) <= 0.6 * st[i][2]]
        if len(col) >= 3:
            drop[i] = True
    b = b.copy()
    b[drop[lab]] = 0
    return b


LINE_LEVEL = os.environ.get("LINELEVEL", "0") == "1"
LINE_MIN_DEG = 3.0   # lines sloping less than this are read as they are


def level_line(crop, ids, st, mid, x0, y0, paper):
    """Each line set level on its own: on a page photographed at a slant, or bowing a little,
    lines lean by different amounts, so one turn for the whole page can't level them all.
    The slope comes from the middles of the line's letters; the crop is sheared (letters stay
    upright) rather than turned."""
    if len(ids) < 3:
        return crop
    xs = np.array([st[i][0] + st[i][2] / 2.0 for i in ids]); ys = np.array([mid(i) for i in ids])
    wts = np.array([float(st[i][4]) for i in ids])
    if xs.max() - xs.min() < 1:
        return crop
    a = np.polyfit(xs, ys, 1, w=np.sqrt(wts))[0]
    if abs(math.degrees(math.atan(a))) < LINE_MIN_DEG or abs(a) > 0.35:
        return crop
    h, w = crop.shape
    lift = abs(a) * w
    M = np.float32([[1, 0, 0], [-a, 1, lift if a > 0 else 0.0]])
    return cv2.warpAffine(crop, M, (w, int(math.ceil(h + lift))), flags=cv2.INTER_LINEAR,
                          borderMode=cv2.BORDER_CONSTANT, borderValue=int(paper))


def find_lines(grey, min_area_frac=0.00002):
    b = ink_mask(grey)
    H, W = b.shape
    n, lab, st, cen = cv2.connectedComponentsWithStats(b, 8)
    comps = [i for i in range(1, n) if st[i][4] >= max(8, min_area_frac * H * W)]
    if not comps:
        return []
    hs = np.array([st[i][3] for i in comps])
    lh = float(np.median(hs[hs > np.percentile(hs, 25)]))  # typical letter height
    # Chain blobs into lines: a blob joins its nearest neighbour to the left when that one is
    # close sideways and its middle is at about the same height (lines may slope gently).
    # long flat pieces (bits of a ruled line) are not letters: they are placed like dots
    big = [i for i in comps if st[i][3] >= 0.45 * lh or (st[i][2] >= 0.45 * lh and st[i][3] >= 0.25 * lh)]
    small = [i for i in comps if i not in big]
    def mid(i):
        return st[i][1] + st[i][3] / 2 if st[i][3] < 1.8 * lh else st[i][1] + st[i][3] - 0.6 * lh
    parent = {i: i for i in big}
    def find(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]; i = parent[i]
        return i
    order = sorted(big, key=lambda i: st[i][0])
    for i in order:
        xi = st[i][0]; best, bd = None, None
        for j in order:
            if j == i:
                continue
            right_j = st[j][0] + st[j][2]
            if st[j][0] >= xi or xi - right_j > CHAIN_GAP * lh:
                continue
            dy = abs(mid(i) - mid(j))
            if dy > 0.55 * lh:
                continue
            d = max(0, xi - right_j) + 2 * dy
            if bd is None or d < bd:
                best, bd = j, d
        if best is not None:
            parent[find(i)] = find(best)
    groups = {}
    for i in big:
        groups.setdefault(find(i), []).append(i)
    # dots, apostrophes and other small marks go to the line just below or around them
    for i in small:
        cx, cy = st[i][0] + st[i][2] / 2, st[i][1] + st[i][3] / 2
        best, bd = None, None
        for g, ids in groups.items():
            x0 = min(st[k][0] for k in ids); x1 = max(st[k][0] + st[k][2] for k in ids)
            if cx < x0 - lh or cx > x1 + lh:
                continue
            ym = np.mean([mid(k) for k in ids])
            d = abs(cy + 0.3 * lh - ym)
            if bd is None or d < bd:
                best, bd = g, d
        if best is not None and bd < 1.2 * lh:
            groups[best].append(i)
    # tiny groups (a lone blob) join the nearest line if one is close
    lines = sorted(groups.values(), key=lambda ids: np.mean([mid(k) for k in ids]))
    merged = []
    for ids in lines:
        if len(ids) <= 1 and merged:
            ym = np.mean([mid(k) for k in ids])
            near = min(merged, key=lambda m: abs(np.mean([mid(k) for k in m]) - ym))
            if abs(np.mean([mid(k) for k in near]) - ym) < 1.0 * lh:
                near.extend(ids); continue
        merged.append(list(ids))
    # join pieces of one line that a wide gap or a tall letter split apart
    changed = True
    while changed:
        changed = False
        for A in merged:
            for B in merged:
                if A is B:
                    continue
                # measured on letter-sized blobs only, so a stray dash doesn't block the join
                ka = [k for k in A if st[k][3] >= 0.45 * lh] or A; kb = [k for k in B if st[k][3] >= 0.45 * lh] or B
                ax1 = max(st[k][0] + st[k][2] for k in ka); bx0 = min(st[k][0] for k in kb)
                if bx0 < ax1 - 1.2 * lh or bx0 - ax1 > JOIN_GAP * lh:
                    continue
                ra = max((k for k in A if st[k][3] >= 0.45 * lh), key=lambda k: st[k][0] + st[k][2], default=None)
                lb = min((k for k in B if st[k][3] >= 0.45 * lh), key=lambda k: st[k][0], default=None)
                if ra is None or lb is None or abs(mid(ra) - mid(lb)) > 1.0 * lh:
                    continue
                A.extend(B); merged.remove(B); changed = True
                break
            if changed:
                break
    merged.sort(key=lambda ids: np.mean([mid(k) for k in ids]))
    groups = {k: v for k, v in enumerate(merged)}
    peaks = list(groups.keys())
    out = []
    for p in peaks:
        ids = groups[p]
        if not ids:
            continue
        x0 = min(st[i][0] for i in ids); y0 = min(st[i][1] for i in ids)
        x1 = max(st[i][0] + st[i][2] for i in ids); y1 = max(st[i][1] + st[i][3] for i in ids)
        if sum(st[i][4] for i in ids) < 0.01 * sum(st[j][4] for j in comps):
            continue
        mask = np.isin(lab[y0:y1, x0:x1], ids)
        paper = int(np.percentile(grey, 90))
        crop = np.full((y1 - y0, x1 - x0), paper, np.uint8)
        crop[mask] = grey[y0:y1, x0:x1][mask]
        if LINE_LEVEL:
            crop = level_line(crop, [i for i in ids if i in parent], st, mid, x0, y0, paper)
        pad = int(0.25 * lh)
        crop = cv2.copyMakeBorder(crop, pad, pad, pad, pad, cv2.BORDER_CONSTANT, value=paper)
        out.append({"box": (x0, y0, x1, y1), "image": crop, "letter_h": lh})
    return out

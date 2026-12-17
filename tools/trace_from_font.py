#!/usr/bin/env python3
"""
Redraws chosen Letter Trace cards in app/src/main/assets/trace/letters.json from the app's own
Devanagari font (res/font/noto_sans_devanagari.ttf), so the grey template matches the real
letter the child sees everywhere else in the app.

Used for the joined letters whose hand-drawn strokes did not match the printed letter
(ह्म, ह्य, ह्न, श्व, श्च, ष्ट, ष्ठ, …). Every other card is left exactly as it is.

How: the letter is rendered with complex shaping (Pillow + raqm), its head line (shirorekha) is
taken off and drawn as one left-to-right stroke, the rest is thinned to centre lines
(scikit-image), cut into strokes at junctions, rejoined where a line runs straight on, and put
in the same order as the other cards: body strokes left to right, then vertical stems, then the
head line. Strokes start at their upper (or left) end. Same box and lines as the hindi set
(head line y=30, base y=76).

    python3 tools/trace_from_font.py ह्म ह्य ह्न श्व श्च ष्ट ष्ठ

Build-time only (needs Pillow with raqm, numpy, scikit-image); nothing here ships in the app.
"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont
from skimage.measure import label
from skimage.morphology import skeletonize

ROOT = Path(__file__).resolve().parent.parent
ASSET = ROOT / "app/src/main/assets/trace/letters.json"
FONT = ROOT / "app/src/main/res/font/noto_sans_devanagari.ttf"
HEAD, BASE = 30.0, 76.0
PX = 400  # font size for rendering


def render(text):
    font = ImageFont.truetype(str(FONT), PX, layout_engine=ImageFont.Layout.RAQM)
    im = Image.new("L", (PX * 4, PX * 3), 0)
    ImageDraw.Draw(im).text((PX // 2, PX // 2), text, font=font, fill=255, language="hi")
    return np.array(im) > 127


def head_band(mask):
    """Rows of the head line: the top rows where ink runs across most of the letter."""
    ys, xs = np.nonzero(mask)
    width = xs.max() - xs.min() + 1
    rows = [y for y in range(ys.min(), ys.min() + PX // 3) if mask[y].sum() > 0.45 * width]
    if not rows:
        return None
    top = rows[0]
    band = [top]
    for y in range(top + 1, ys.max()):
        if mask[y].sum() > 0.45 * width:
            band.append(y)
        else:
            break
    return band[0], band[-1]


def scale_from_ka():
    """Pixels to box units: क's head line at y=30 and its foot at y=76, like the hindi set."""
    m = render("क")
    h0, h1 = head_band(m)
    ys, _ = np.nonzero(m)
    return (BASE - HEAD) / (ys.max() - (h0 + h1) / 2)


NB = [(-1, -1), (-1, 0), (-1, 1), (0, -1), (0, 1), (1, -1), (1, 0), (1, 1)]


def graph(skel):
    """The skeleton as edges (pixel paths) between junctions and ends. Touching junction pixels
    count as one junction, so a thick crossing gives no one-pixel edges."""
    pts = set(zip(*np.nonzero(skel)))
    deg = {p: sum((p[0] + dy, p[1] + dx) in pts for dy, dx in NB) for p in pts}
    junction = {p for p in pts if deg[p] >= 3}
    # junction clusters -> one representative pixel each
    rep = {}
    for p in junction:
        if p in rep:
            continue
        stack, members = [p], []
        rep[p] = p
        while stack:
            q = stack.pop()
            members.append(q)
            for dy, dx in NB:
                r = (q[0] + dy, q[1] + dx)
                if r in junction and r not in rep:
                    rep[r] = p
                    stack.append(r)
        cy = sum(m[0] for m in members) / len(members)
        cx = sum(m[1] for m in members) / len(members)
        centre = min(members, key=lambda m: (m[0] - cy) ** 2 + (m[1] - cx) ** 2)
        for m in members:
            rep[m] = centre
    ends = {p for p in pts if deg[p] <= 1}
    edges, used = [], set()
    starts = [(p, rep[p]) for p in junction] + [(p, p) for p in ends]
    for start, node in starts:
        for dy, dx in NB:
            q = (start[0] + dy, start[1] + dx)
            if q not in pts or q in junction or q in used:
                continue
            path = [node, q]
            used.add(q)
            prev, cur = start, q
            while True:
                if cur in ends:
                    break
                nxt = [(cur[0] + a, cur[1] + b) for a, b in NB if (cur[0] + a, cur[1] + b) in pts and (cur[0] + a, cur[1] + b) != prev]
                jn = [r for r in nxt if r in junction]
                if jn:
                    path.append(rep[jn[0]])
                    break
                nxt = [r for r in nxt if r not in used]
                if not nxt:
                    break
                nxt.sort(key=lambda r: abs(r[0] - cur[0]) + abs(r[1] - cur[1]))
                prev, cur = cur, nxt[0]
                used.add(cur)
                path.append(cur)
            if len(path) >= 2:
                edges.append(path)
    # rings with no junction or end (an o on its own)
    rest = pts - used - junction - ends
    while rest:
        start = next(iter(rest))
        path, cur = [start], start
        rest.discard(start)
        while True:
            nxt = [(cur[0] + a, cur[1] + b) for a, b in NB if (cur[0] + a, cur[1] + b) in rest]
            if not nxt:
                break
            cur = nxt[0]
            rest.discard(cur)
            path.append(cur)
        if len(path) > 5:
            edges.append(path + [path[0]])
    return edges


def length(path):
    return sum(math.dist(a, b) for a, b in zip(path, path[1:]))


def direction(path, at_start, reach=12):
    """Unit vector pointing out of the path from one of its ends."""
    seg = path[: reach + 1] if at_start else path[::-1][: reach + 1]
    dy, dx = seg[-1][0] - seg[0][0], seg[-1][1] - seg[0][1]
    n = math.hypot(dy, dx) or 1
    return dy / n, dx / n


def prune(edges, min_len):
    """Removes short spurs (a skeleton's whiskers at corners), a few times over."""
    for _ in range(3):
        ends = {}
        for e in edges:
            for p in (e[0], e[-1]):
                ends[p] = ends.get(p, 0) + 1
        keep = []
        for e in edges:
            free = ends[e[0]] == 1 or ends[e[-1]] == 1
            joined = ends[e[0]] > 1 or ends[e[-1]] > 1
            if free and joined and length(e) < min_len:
                continue
            keep.append(e)
        if len(keep) == len(edges):
            break
        edges = keep
    return edges


def drop_bridges(edges, max_len):
    """Very short edges between two junctions are blobs where thick lines meet: fold them away."""
    for _ in range(5):
        ends = {}
        for e in edges:
            for p in (e[0], e[-1]):
                ends[p] = ends.get(p, 0) + 1
        short = [e for e in edges if length(e) < max_len and ends[e[0]] > 1 and ends[e[-1]] > 1 and e[0] != e[-1]]
        if not short:
            return edges
        b = short[0]
        a, z = b[0], b[-1]
        rest = [e for e in edges if e is not b]
        # move every edge that ended at z so it ends at a (with the bridge's pixels)
        moved = []
        for e in rest:
            if e[0] == z:
                e = b + e[1:]
            if e[-1] == z:
                e = e + b[::-1][1:]
            moved.append(e)
        edges = moved
    return edges


def join_straight(edges, min_turn=95):
    """At each junction, joins pairs of edges that run on nearly straight (turn > min_turn deg)."""
    changed = True
    while changed:
        changed = False
        at = {}
        for i, e in enumerate(edges):
            at.setdefault(e[0], []).append((i, True))
            at.setdefault(e[-1], []).append((i, False))
        for node, inc in at.items():
            if len(inc) < 2:
                continue
            best = None
            for a in range(len(inc)):
                for b in range(a + 1, len(inc)):
                    (i, si), (j, sj) = inc[a], inc[b]
                    if i == j:
                        continue
                    u = direction(edges[i], si)
                    v = direction(edges[j], sj)
                    ang = math.degrees(math.acos(max(-1, min(1, u[0] * v[0] + u[1] * v[1]))))
                    if ang >= min_turn and (best is None or ang > best[0]):
                        best = (ang, i, si, j, sj)
            if best:
                _, i, si, j, sj = best
                a = edges[i][::-1] if si else edges[i]  # a ends at node
                b = edges[j] if sj else edges[j][::-1]  # b starts at node
                merged = a + b[1:]
                edges = [e for k, e in enumerate(edges) if k not in (i, j)] + [merged]
                changed = True
                break
    return edges


def no_backtrack(path, within=40):
    """Cuts out places where a joined path runs back over itself (a bridge folded in twice)."""
    out = []
    for p in path:
        for k in range(len(out) - 1, max(-1, len(out) - within), -1):
            if math.dist(out[k], p) <= 1.5 and k < len(out) - 2:
                del out[k + 1:]
                break
        out.append(p)
    return out


def rejoin_at_head(strokes):
    """A line that crosses the head line (the loop of श) was cut there: join the pieces again."""
    def near(p, q):
        return math.dist(p, q) <= 1.5 and abs(p[1] - HEAD) < 1.5
    changed = True
    while changed:
        changed = False
        body = [k for k, st in enumerate(strokes) if st["role"] == "body"]
        for a in body:
            for b in body:
                if a == b:
                    continue
                pa, pb = strokes[a]["points"], strokes[b]["points"]
                for ra in (False, True):
                    for rb in (False, True):
                        x = pa[::-1] if ra else pa
                        y = pb[::-1] if rb else pb
                        if near(x[-1], y[0]):
                            merged = x + y[1:]
                            if merged[-1][1] < merged[0][1] - 1 or (abs(merged[-1][1] - merged[0][1]) <= 1 and merged[-1][0] < merged[0][0]):
                                merged = merged[::-1]
                            strokes = [st for k, st in enumerate(strokes) if k not in (a, b)] + [{"role": "body", "points": merged}]
                            changed = True
                            break
                    if changed:
                        break
                if changed:
                    break
            if changed:
                break
    return strokes


def resample(path, step):
    out = [path[0]]
    acc = 0.0
    for a, b in zip(path, path[1:]):
        d = math.dist(a, b)
        acc += d
        if acc >= step:
            out.append(b)
            acc = 0.0
    if out[-1] != path[-1]:
        out.append(path[-1])
    return out


def strokes_for(text, s):
    mask = render(text)
    band = head_band(mask)
    ys, xs = np.nonzero(mask)
    cx = (xs.min() + xs.max()) / 2
    if band:
        hy = (band[0] + band[1]) / 2
    else:
        hy = ys.min()

    def to_box(y, x):
        return [round(50 + (x - cx) * s, 2), round(HEAD + (y - hy) * s, 2)]

    body = mask.copy()
    head = None
    if band:
        row = mask[band[0]:band[1] + 1].any(axis=0)
        hx = np.nonzero(row)[0]
        head = [to_box(hy, hx.min() + 6), to_box(hy, hx.max() - 6)]
        # Lift the head line off, except where a line rises above it (श's loop), so that line
        # stays in one piece.
        above = mask[max(0, band[0] - 4)]
        cols = np.nonzero(~above)[0]
        body[band[0]:band[1] + 1, cols] = False
    labels = label(body, connectivity=2)
    area = np.bincount(labels.ravel())
    skel = skeletonize(body)
    edges = graph(skel)
    size = ys.max() - ys.min()
    edges = prune(edges, size * 0.08)
    edges = drop_bridges(edges, size * 0.06)
    edges = prune(edges, size * 0.08)
    edges = join_straight(edges)
    # a dot is ink on its own: an edge whose ends touch nothing else
    ends = {}
    for e in edges:
        for p in (e[0], e[-1]):
            ends[p] = ends.get(p, 0) + 1
    strokes = []
    for e in edges:
        if length(e) < size * 0.03 and not (ends[e[0]] == 1 and ends[e[-1]] == 1):
            continue
        if length(e) < size * 0.08 and ends[e[0]] == 1 and ends[e[-1]] == 1:
            # A dot (nukta, bindu) is a small blob of ink on its own: one point. A short loose
            # piece that belongs to a bigger part is a thinning leftover and is dropped.
            y, x = e[len(e) // 2]
            if body.sum() * 0.08 > area[labels[y, x]] > 400:
                strokes.append({"role": "dot", "points": [to_box(y, x)]})
            continue
        if length(e) < size * 0.12:
            continue  # a tiny tail where thick lines meet, not a stroke of its own
        e = no_backtrack(e)
        # stems and lines that met the head line reach up to it
        if band and e[0][0] <= band[1] + 8:
            e = [(int(hy), e[0][1])] + e
        if band and e[-1][0] <= band[1] + 8:
            e = e + [(int(hy), e[-1][1])]
        # start at the upper end (or the left end of a flat stroke)
        (y0, x0), (y1, x1) = e[0], e[-1]
        if y1 < y0 - size * 0.05 or (abs(y1 - y0) <= size * 0.05 and x1 < x0):
            e = e[::-1]
        pts = [to_box(y, x) for y, x in resample(e, 2.0 / s)]
        yr = max(p[1] for p in pts) - min(p[1] for p in pts)
        xr = max(p[0] for p in pts) - min(p[0] for p in pts)
        stem = xr < 4 and yr > 25
        strokes.append({"role": "stem" if stem else "body", "points": pts})
    strokes = rejoin_at_head(strokes)
    covered = {labels[y, x] for e in edges for y, x in e}
    for comp in range(1, len(area)):
        if comp not in covered and area[comp] < body.sum() * 0.08 and area[comp] > 400:
            yy, xx = np.nonzero(labels == comp)
            strokes.append({"role": "dot", "points": [to_box(yy.mean(), xx.mean())]})
    order = lambda st: (st["role"] == "stem", min(p[0] for p in st["points"]))
    strokes.sort(key=order)
    if head:
        strokes.append({"role": "shirorekha", "points": head})
    return spaced(strokes)


def spaced(strokes, gap=12):
    """No stroke may start within [gap] box units of where the one before it ends: the app's
    follower would take the end of one stroke as the start of the next and count that ink
    against it. Such a stroke swaps places with the next one that starts far enough away."""
    out = list(strokes)
    for i in range(1, len(out)):
        def ok(k, at):
            a, b = out[at - 1]["points"][-1], out[k]["points"][0]
            return math.dist(a, b) >= gap or out[at - 1]["role"] == "dot"
        if ok(i, i):
            continue
        for k in range(i + 1, len(out)):
            if ok(k, i):
                out.insert(i, out.pop(k))
                break
    return out


def main(letters):
    data = json.loads(ASSET.read_text(encoding="utf-8"))
    s = scale_from_ka()
    done = []
    for st in data["sets"]:
        if st.get("lang") != "hi":
            continue
        for card in st["cards"]:
            if card["text"] in letters:
                card["strokes"] = strokes_for(card["text"], s)
                card["source"] = "font"
                done.append(card["text"])
    missing = [l for l in letters if l not in done]
    if missing:
        sys.exit(f"not in letters.json: {missing}")
    for st in data["sets"]:
        for card in st["cards"]:
            for stroke in card["strokes"]:
                for x, y in stroke["points"]:
                    if not (0 <= x <= 100 and 0 <= y <= 100):
                        sys.exit(f"{card['text']}: point {x},{y} outside the box")
    ASSET.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print("redrawn:", " ".join(done))


if __name__ == "__main__":
    main(sys.argv[1:])

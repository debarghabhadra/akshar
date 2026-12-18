"""Photo clean-up before line finding (the Python twin of app data/handwriting/PagePrep.kt): keep
only the sheet, even out uneven light, turn it level. Real page 18 Dec: 2 of 10 words right to 8 of 10."""
import cv2, numpy as np
def paper_mask(grey):
    """Largest bright region (the sheet), as a filled convex hull; None if it fills almost all the photo."""
    h, w = grey.shape
    s = 600 / max(h, w)
    g = cv2.GaussianBlur(cv2.resize(grey, (int(w*s), int(h*s)), interpolation=cv2.INTER_AREA), (9, 9), 0)
    _, b = cv2.threshold(g, 0, 255, cv2.THRESH_BINARY + cv2.THRESH_OTSU)
    b = cv2.morphologyEx(b, cv2.MORPH_CLOSE, np.ones((15, 15), np.uint8))  # close over the writing
    n, lab, st, _ = cv2.connectedComponentsWithStats(b, 8)
    if n < 2: return None, 0
    i = 1 + int(np.argmax(st[1:, cv2.CC_STAT_AREA]))
    a = st[i, cv2.CC_STAT_AREA]
    if a < 0.12 * g.size or a > 0.9 * g.size: return None, 0
    # the sheet must be clearly brighter than what is around it
    if g[lab == i].mean() - g[lab != i].mean() < 40: return None, 0
    cs, _ = cv2.findContours((lab == i).astype(np.uint8) * 255, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
    c = max(cs, key=cv2.contourArea)
    hull = cv2.convexHull(c)
    m = np.zeros(g.shape, np.uint8); cv2.fillConvexPoly(m, hull, 255)
    m = cv2.erode(m, np.ones((9, 9), np.uint8))
    box = cv2.boxPoints(cv2.minAreaRect(c))
    edges = [box[(k + 1) % 4] - box[k] for k in range(4)]
    e = max(edges, key=lambda v: abs(v[0]) - abs(v[1]))  # the most level edge
    ang = float(np.degrees(np.arctan2(e[1], e[0])))
    if ang > 90: ang -= 180
    if ang < -90: ang += 180
    if abs(ang) > 30: ang = 0.0
    return cv2.resize(m, (w, h), interpolation=cv2.INTER_NEAREST), ang

def clean(grey):
    m, ang = paper_mask(grey)
    if m is None: return grey
    h, w = grey.shape
    k = max(15, (min(h, w) // 20) | 1)
    bg = cv2.GaussianBlur(cv2.morphologyEx(grey, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (k, k))), (0, 0), k / 3)
    sel = bg[m > 0]
    out = grey.copy()
    if np.percentile(sel, 95) - np.percentile(sel, 5) > 30:
        out = np.clip(grey.astype(np.float32) / np.maximum(bg, 1) * 235, 0, 255).astype(np.uint8)
    paper = int(np.percentile(out[m > 0], 90))
    out = np.where(m > 0, out, paper).astype(np.uint8)
    if abs(ang) > 1:
        R = cv2.getRotationMatrix2D((w / 2, h / 2), ang, 1)
        out = cv2.warpAffine(out, R, (w, h), borderValue=paper)
        m = cv2.warpAffine(m, R, (w, h), flags=cv2.INTER_NEAREST)
    ys, xs = np.nonzero(m)
    return out[ys.min():ys.max() + 1, xs.min():xs.max() + 1]

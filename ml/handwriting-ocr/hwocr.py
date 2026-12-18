"""Akshar handwriting reader: reads a child's handwritten word letter by letter, literally, and
says where it differs from the word they meant.

Pieces:
  LetterModel   our small CNN (train.py): which letter + is it written backwards (mirror).
  PaddleReader  PP-OCRv5 mobile recogniser (Apache 2.0), Devanagari or English, for a whole word.
  segment       splits a word image into letters (Hindi: lifts the shirorekha first).
  read_word     runs both and returns the letters with boxes, confidence and mirror flags.
  compare       lines up the meant word with what was written and names each difference.

Everything is offline. Images are numpy uint8 grey, dark ink on light paper.
"""
import json, os, unicodedata
import numpy as np
import cv2
from hwocr_common import CLASSES, EN_IDX, HI_IDX, NO_MIRROR, FORMS, normalise

INDEX_SET = set(CLASSES)

HERE = os.path.dirname(os.path.abspath(__file__))


# ----------------------------------------------------------------------------- letter model
class LetterModel:
    def __init__(self, path):
        if path.endswith(".tflite"):
            import tensorflow as tf
            self.it = tf.lite.Interpreter(model_path=path)
            self.it.allocate_tensors()
            self.inp = self.it.get_input_details()[0]
            outs = self.it.get_output_details()
            # the char output has len(CLASSES) columns, the form output 3
            self.outs = sorted(outs, key=lambda o: -o["shape"][-1])
            self.keras = None
        else:
            import tensorflow as tf
            self.keras = tf.keras.models.load_model(path)

    def predict(self, imgs):
        """imgs: (N,32,32) uint8 ink bright -> (char probs (N,C), form probs (N,3))."""
        x = np.asarray(imgs, np.float32)[..., None]
        if self.keras is not None:
            c, f = self.keras.predict(x, verbose=0, batch_size=256)
            return c, f
        cs, fs = [], []
        for im in x:
            self.it.set_tensor(self.inp["index"], im[None].astype(self.inp["dtype"]))
            self.it.invoke()
            cs.append(self.it.get_tensor(self.outs[0]["index"])[0])
            fs.append(self.it.get_tensor(self.outs[1]["index"])[0])
        return np.array(cs), np.array(fs)


# ----------------------------------------------------------------------------- PP-OCR reader
class PaddleReader:
    """PP-OCRv5 mobile text-line recogniser (CTC). Input height 48."""

    def __init__(self, model, dict_path):
        import onnxruntime as ort
        self.s = ort.InferenceSession(model, providers=["CPUExecutionProvider"])
        lines = [l.rstrip("\n") for l in open(dict_path, encoding="utf-8")]
        n_out = self.s.get_outputs()[0].shape[-1]
        if len(lines) + 2 > n_out and lines and lines[0] == "":
            lines = lines[1:]  # some copies of the dict start with an empty line
        self.chars = ["<blank>"] + lines + [" "]
        # The phone runs the same model converted to TFLite (onnx2tf), on line widths rounded to 8.
        self.tfl = None
        if os.environ.get("PPOCR_TFLITE"):
            from ai_edge_litert.interpreter import Interpreter, OpResolverType
            self.tfl = Interpreter(os.environ["PPOCR_TFLITE"], experimental_op_resolver_type=OpResolverType.BUILTIN_WITHOUT_DEFAULT_DELEGATES)
        self.round8 = self.tfl is not None or os.environ.get("PP_ROUND8") == "1"

    def width(self, h, w):
        nw = max(16, int(round(w * 48 / h)))
        return max(16, int(round(nw / 8)) * 8) if self.round8 else nw

    def run(self, x):
        """x: (1,3,48,W) float32 normalised -> (T, classes) probabilities."""
        if self.tfl is None:
            return self.s.run(None, {self.s.get_inputs()[0].name: x})[0][0]
        d = self.tfl.get_input_details()[0]
        self.tfl.resize_tensor_input(d["index"], [1, 48, x.shape[3], 3]); self.tfl.allocate_tensors()
        self.tfl.set_tensor(d["index"], np.ascontiguousarray(x.transpose(0, 2, 3, 1))); self.tfl.invoke()
        return self.tfl.get_tensor(self.tfl.get_output_details()[0]["index"])[0]

    def read(self, img):
        """img: grey uint8, dark ink on light. Returns (text, mean confidence)."""
        t, c, _ = self.read_positions(img)
        return t, c

    def read_positions(self, img):
        """Like read, plus one (char, prob, x centre in img pixels) per character read."""
        h, w = img.shape
        nw = self.width(h, w)
        im = cv2.resize(img, (nw, 48))
        im = cv2.cvtColor(im, cv2.COLOR_GRAY2BGR).astype(np.float32) / 255.0
        im = (im - 0.5) / 0.5
        x = im.transpose(2, 0, 1)[None]
        p = self.run(x)
        idx = p.argmax(1); conf = p.max(1)
        out, cs, xs, prev = [], [], [], 0
        step = w / len(idx)
        for t, (i, c) in enumerate(zip(idx, conf)):
            if i != prev and i != 0:
                ch = self.chars[i] if i < len(self.chars) else ""
                out.append(ch); cs.append(float(c)); xs.append((t + 0.5) * step)
            prev = i
        return "".join(out), float(np.mean(cs)) if cs else 0.0, list(zip(out, cs, xs))


# ----------------------------------------------------------------------------- segmentation
def binarise(img):
    g = cv2.GaussianBlur(img, (3, 3), 0)
    _, b = cv2.threshold(g, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    return b  # ink = 255


def _merge_columns(boxes, min_overlap=0.5):
    """Merge boxes that overlap a lot left-to-right (i and its dot, a letter and its matra)."""
    boxes = sorted(boxes, key=lambda b: b[0])
    out = []
    for b in boxes:
        if out:
            a = out[-1]
            ov = min(a[2], b[2]) - max(a[0], b[0])
            if ov > min_overlap * min(a[2] - a[0], b[2] - b[0]):
                out[-1] = (min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3]))
                continue
        out.append(b)
    return out


HI_MERGE = [1.1, 0.6]  # tuned on the first half of the test words (dev half)


def _merge_hindi(boxes, letter_h):
    """After the head line is lifted, one Hindi letter often falls into pieces (the stem of ग, the
    two parts of ख). Join neighbours while the joined piece is no wider than one letter."""
    target = HI_MERGE[0] * letter_h
    boxes = list(boxes)
    changed = True
    while changed and len(boxes) > 1:
        changed = False
        best, bi = None, -1
        for i in range(len(boxes) - 1):
            a, b = boxes[i], boxes[i + 1]
            w = max(a[2], b[2]) - min(a[0], b[0])
            narrow = min(a[2] - a[0], b[2] - b[0])
            if w <= target and narrow < HI_MERGE[1] * target:
                if best is None or w < best:
                    best, bi = w, i
        if bi >= 0:
            a, b = boxes[bi], boxes[bi + 1]
            boxes[bi:bi + 2] = [(min(a[0], b[0]), min(a[1], b[1]), max(a[2], b[2]), max(a[3], b[3]))]
            changed = True
    return boxes


def shirorekha_row(ink):
    """Row band of the Hindi head line: the densest ink rows in the top 60 % of the word."""
    rows = (ink > 0).sum(1)
    h = len(rows)
    top = rows[: max(1, int(h * 0.6))]
    r = int(top.argmax())
    if top[r] < 0.5 * ink.shape[1] * 0.6:
        return None
    lo = r
    while lo > 0 and rows[lo - 1] > 0.5 * rows[r]:
        lo -= 1
    hi = r
    while hi < h - 1 and rows[hi + 1] > 0.5 * rows[r]:
        hi += 1
    return lo, hi


def segment(img, script):
    """Letter boxes (x0, y0, x1, y1), left to right, in img coordinates."""
    ink = binarise(img)
    work = ink.copy()
    head = None
    if script == "hi":
        head = shirorekha_row(ink)
        if head is not None:
            work[max(0, head[0] - 1): head[1] + 2] = 0
    n, lab, st, _ = cv2.connectedComponentsWithStats(work, 8)
    H = img.shape[0]
    boxes = []
    for i in range(1, n):
        x, y, w, h, a = st[i]
        if a < max(6, H * H * 0.0015):
            continue
        boxes.append((x, y, x + w, y + h))
    boxes = _merge_columns(boxes, 0.35 if script == "hi" else 0.5)
    if script == "hi" and len(boxes) > 1:
        boxes = _merge_hindi(boxes, H if head is None else (max(b[3] for b in boxes) - head[0]))
    # Split boxes that are much wider than the typical letter (two letters touching).
    if boxes:
        widths = sorted(b[2] - b[0] for b in boxes)
        typical = widths[len(widths) // 2]
        heights = [b[3] - b[1] for b in boxes]
        ref = max(typical, 0.55 * np.median(heights))
        split = []
        for b in boxes:
            w = b[2] - b[0]
            k = int(round(w / ref)) if w > 1.6 * ref else 1
            if k <= 1:
                split.append(b); continue
            cols = (work[b[1]:b[3], b[0]:b[2]] > 0).sum(0).astype(float)
            cuts = [b[0]]
            for j in range(1, k):
                c = int(w * j / k); lo, hi = max(1, c - w // (3 * k)), min(w - 1, c + w // (3 * k))
                cuts.append(b[0] + lo + int(np.argmin(cols[lo:hi])))
            cuts.append(b[2])
            for x0, x1 in zip(cuts, cuts[1:]):
                split.append((x0, b[1], x1, b[3]))
        boxes = split
    if script == "hi" and head is not None:
        # give each letter its piece of the head line back, as handwritten letters have it
        boxes = [(x0, min(y0, head[0]), x1, y1) for x0, y0, x1, y1 in boxes]
    return boxes


STROKE_TARGET = 3.0  # median stroke width of the training letters at 32 px is 2.8-3.4


def stroke_width(c):
    b = (c > 100).astype(np.uint8)
    a = int(b.sum())
    if a == 0:
        return 0.0
    cnts, _ = cv2.findContours(b, cv2.RETR_LIST, cv2.CHAIN_APPROX_NONE)
    return 2.0 * a / max(1.0, sum(cv2.arcLength(x, True) for x in cnts))


def crop_letter(img, box, ink=None):
    """The letter in box, normalised. Thin pencil is thickened to the training letters' stroke
    width: a photo of a child's pencil letter is much thinner than EMNIST's, and the model then
    reads e as g and a as d."""
    x0, y0, x1, y1 = box
    ink = binarise(img) if ink is None else ink
    c = normalise(ink[y0:y1, x0:x1], ink_bright=True, thresh=127)
    if c is None:
        return None
    k = 0
    while stroke_width(c) < STROKE_TARGET and k < 3:
        c = cv2.GaussianBlur(cv2.dilate(c, np.ones((2, 2), np.uint8)), (3, 3), 0)
        k += 1
    return c


# ----------------------------------------------------------------------------- reading
def _label(i):
    return CLASSES[i].split(":", 1)[1]


def read_word(img, script, model, paddle=None):
    """Reads one handwritten word. Returns a dict with the literal letters and Paddle's reading."""
    ink = binarise(img)
    boxes = segment(img, script)
    crops, keep = [], []
    for b in boxes:
        c = crop_letter(img, b, ink)
        if c is not None:
            crops.append(c); keep.append(b)
    letters = []
    if crops:
        cp, fp = model.predict(np.array(crops))
        allowed = EN_IDX if script == "en" else HI_IDX
        mask = np.zeros(cp.shape[1], bool); mask[allowed] = True
        cp = np.where(mask, cp, 0); cp = cp / cp.sum(1, keepdims=True)
        for b, c, f in zip(keep, cp, fp):
            order = np.argsort(-c)[:3]
            best = CLASSES[order[0]]
            rev = float(f[1]) if best not in NO_MIRROR else 0.0
            letters.append({"box": [int(v) for v in b], "letter": _label(order[0]), "p": float(c[order[0]]),
                            "alts": [(_label(i), float(c[i])) for i in np.argsort(-c)[:5]],
                            "reversed": rev, "corrected": float(f[2])})
    out = {"letters": letters, "literal": "".join(l["letter"] for l in letters)}
    if paddle is not None:
        out["paddle"], out["paddle_conf"] = paddle.read(img)
    return out


DEVANAGARI_SIGNS = set("ािीुूृेैोौंःँ़्")


def base_groups(chars, script):
    """Groups Paddle's characters into written letters: a Hindi letter carries its matras and halant."""
    groups = []
    for ch, p, x in chars:
        if script == "en" and not ch.isalpha():
            continue
        if script == "hi" and not ("\u0900" <= ch <= "\u097f"):
            continue
        if script == "hi" and groups and (ch in DEVANAGARI_SIGNS or groups[-1]["text"].endswith("्")):
            groups[-1]["text"] += ch; groups[-1]["xs"].append(x)
            continue
        groups.append({"text": ch.lower() if script == "en" else ch, "p": p, "xs": [x]})
    return groups


def read_word_hybrid(img, script, model, paddle, trust=0.85):
    """Paddle reads the word and says where each letter is; our model then re-reads each letter
    literally and checks whether it is written backwards. Where our model is sure (>= trust) and
    disagrees, its letter wins; Hindi matras come from Paddle."""
    text, conf, chars = paddle.read_positions(img)
    groups = base_groups(chars, script)
    ink = binarise(img)
    boxes = segment(img, script)
    own_boxes = len(boxes) == len(groups)
    if len(boxes) != len(groups) and groups:
        # cut between Paddle's letter centres
        centres = [float(np.mean(g["xs"][:1])) for g in groups]
        cols = np.nonzero((ink > 0).sum(0))[0]
        x_lo, x_hi = (int(cols.min()), int(cols.max()) + 1) if len(cols) else (0, img.shape[1])
        cuts = [x_lo] + [int((a + b) / 2) for a, b in zip(centres, centres[1:])] + [x_hi]
        boxes = [(cuts[i], 0, max(cuts[i] + 1, cuts[i + 1]), img.shape[0]) for i in range(len(groups))]
    crops, keep = [], []
    for b in boxes:
        c = crop_letter(img, b, ink)
        crops.append(c if c is not None else np.zeros((32, 32), np.uint8)); keep.append(b)
    letters = []
    if crops:
        cp, fp = model.predict(np.array(crops))
        allowed = EN_IDX if script == "en" else HI_IDX
        mask = np.zeros(cp.shape[1], bool); mask[allowed] = True
        cp = np.where(mask, cp, 0); cp = cp / np.maximum(cp.sum(1, keepdims=True), 1e-9)
        for k, (b, c, f) in enumerate(zip(keep, cp, fp)):
            i = int(np.argmax(c)); ours = _label(i)
            g = groups[k] if k < len(groups) else None
            base = g["text"][0] if g else None
            signs = g["text"][1:] if g and script == "hi" else ""
            # our model knows only single letters (and क्ष, त्र, ज्ञ); keep Paddle's when it read something else
            if g is None:
                letter, src = ours, "ours"
            elif own_boxes and c[i] >= trust and ours != base and ("hi:" + base in INDEX_SET or "en:" + base in INDEX_SET):
                letter, src = ours, "ours"
            else:
                letter, src = base, "paddle"
            best = ("en:" if script == "en" else "hi:") + letter
            rev = float(f[1]) if best not in NO_MIRROR else 0.0
            top = np.argsort(-c)[:5]
            letters.append({"box": [int(v) for v in b], "letter": letter + signs, "p": float(c[i]), "ours": ours,
                            "alts": [(_label(t), float(c[t])) for t in top],
                            "paddle": g["text"] if g else "", "src": src, "reversed": rev, "corrected": float(f[2])})
    return {"letters": letters, "literal": "".join(l["letter"] for l in letters), "paddle": text, "paddle_conf": conf}


# ----------------------------------------------------------------------------- comparing
EN_LOOKALIKE = {frozenset(p) for p in ["bd", "pq", "bp", "dq", "nu", "mw", "ij", "ft", "hn", "ae", "sz", "gq", "ce", "vw", "il", "oa", "ec"]}
EN_REVERSAL = {frozenset(p) for p in ["bd", "pq", "bp", "dq", "sz", "nu", "mw"]}
HI_LOOKALIKE = {frozenset(p) for p in ["बव", "भम", "घध", "मभ", "पष", "खरव", "थय", "दड", "ढड", "टठ", "डड़", "ढढ़", "उऊ", "इई", "एऐ", "ओऔ", "नन", "गम", "यप", "धघ", "छद", "लन", "सम", "शस", "षप"]}
MATRAS = set("ािीुूृेैोौंःँ़्")
MATRA_PAIRS = {frozenset(p) for p in ["िी", "ुू", "ेै", "ोौ", "ंँ", "ाो"]}
MATRA_NAME = {"ा": "aa (ा)", "ि": "short i (ि)", "ी": "long ii (ी)", "ु": "short u (ु)", "ू": "long uu (ू)", "ृ": "ri (ृ)",
              "े": "e (े)", "ै": "ai (ै)", "ो": "o (ो)", "ौ": "au (ौ)", "ं": "bindu (ं)", "ः": "visarga (ः)", "ँ": "chandrabindu (ँ)",
              "़": "nukta (़)", "्": "halant (्)"}


def units(word, script):
    """Comparable units: letters for English, Unicode code points for Hindi (so matras are their own units)."""
    w = unicodedata.normalize("NFC", word.strip())
    return list(w.lower()) if script == "en" else list(w)


def align(a, b):
    """Levenshtein with adjacent transposition; returns list of (op, a_unit, b_unit, a_index, b_index)."""
    n, m = len(a), len(b)
    D = np.zeros((n + 1, m + 1), int); D[:, 0] = range(n + 1); D[0, :] = range(m + 1)
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            D[i, j] = min(D[i - 1, j] + 1, D[i, j - 1] + 1, D[i - 1, j - 1] + (a[i - 1] != b[j - 1]))
            if i > 1 and j > 1 and a[i - 1] == b[j - 2] and a[i - 2] == b[j - 1] and a[i - 1] != a[i - 2]:
                D[i, j] = min(D[i, j], D[i - 2, j - 2] + 1)
    ops, i, j = [], n, m
    while i > 0 or j > 0:
        if i > 1 and j > 1 and a[i - 1] == b[j - 2] and a[i - 2] == b[j - 1] and a[i - 1] != a[i - 2] and D[i, j] == D[i - 2, j - 2] + 1:
            ops.append(("swap", a[i - 2] + a[i - 1], b[j - 2] + b[j - 1], i - 2, j - 2)); i -= 2; j -= 2
        elif i > 0 and j > 0 and D[i, j] == D[i - 1, j - 1] + (a[i - 1] != b[j - 1]):
            ops.append(("same" if a[i - 1] == b[j - 1] else "sub", a[i - 1], b[j - 1], i - 1, j - 1)); i -= 1; j -= 1
        elif i > 0 and D[i, j] == D[i - 1, j] + 1:
            ops.append(("miss", a[i - 1], "", i - 1, j)); i -= 1
        else:
            ops.append(("extra", "", b[j - 1], i, j - 1)); j -= 1
    return ops[::-1]


def classify(op, script):
    """Turns one alignment step into a parent-friendly kind and note."""
    kind, a, b = op[0], op[1], op[2]
    if kind == "same":
        return None
    if kind == "swap":
        return ("order", f"wrote \"{b}\" for \"{a}\": two letters swapped places")
    if script == "hi":
        am, bm = a in MATRAS, b in MATRAS
        if kind == "sub" and am and bm:
            if frozenset(a + b) in MATRA_PAIRS:
                return ("matra", f"used the {MATRA_NAME.get(b, b)} matra for {MATRA_NAME.get(a, a)} (short and long sound mixed up)")
            return ("matra", f"used the {MATRA_NAME.get(b, b)} matra for {MATRA_NAME.get(a, a)}")
        if kind == "miss" and am:
            return ("matra", f"left out the {MATRA_NAME.get(a, a)} matra")
        if kind == "extra" and bm:
            return ("matra", f"added a {MATRA_NAME.get(b, b)} matra")
        if kind == "sub":
            if any(a in s and b in s for s in HI_LOOKALIKE):
                return ("lookalike", f"wrote {b} for {a}: letters that look alike")
            return ("letter", f"wrote {b} for {a}")
    else:
        if kind == "sub":
            if frozenset(a + b) in EN_REVERSAL:
                return ("reversal", f"wrote \"{b}\" for \"{a}\": a flipped or turned letter")
            if frozenset(a + b) in EN_LOOKALIKE:
                return ("lookalike", f"wrote \"{b}\" for \"{a}\": letters that look alike")
            return ("letter", f"wrote \"{b}\" for \"{a}\"")
    if kind == "miss":
        return ("missing", f"left out \"{a}\"")
    return ("extra", f"added \"{b}\"")


def benefit_of_doubt(meant, reading, script, ratio):
    """Where a letter differs from the meant one but our model found the meant letter almost as
    likely (>= ratio x the letter it picked), read it as the meant letter. A fair try is not
    reported as a mistake; a clear difference still is (same idea as the app's HandwritingRecognizer)."""
    if ratio is None:
        return reading
    want = units(meant, script)
    letters = [dict(l) for l in reading["letters"]]
    lit = []; owner = []
    for k, l in enumerate(letters):
        for u in units(l["letter"], script):
            lit.append(u); owner.append(k)
    for op in align(want, lit):
        if op[0] != "sub":
            continue
        k = owner[op[4]]
        l = letters[k]
        alts = dict(l.get("alts") or [])
        if not alts:
            continue
        top = max(alts.values())
        if alts.get(op[1], 0.0) >= ratio * top:
            l["letter"] = l["letter"].replace(op[2], op[1], 1)
            l["doubt"] = True
    out = dict(reading); out["letters"] = letters
    out["literal"] = "".join(l["letter"] for l in letters)
    return out


def compare(meant, reading, script, mirror_threshold=0.95, ratio=0.1):  # tuned on the dev half (tune.py)
    """meant: the word the child meant. reading: read_word's result.
    Returns a list of findings, each with kind, note and the letter boxes it points at."""
    reading = benefit_of_doubt(meant, reading, script, ratio)
    findings = []
    lit_units = [] ; owner = []
    for k, l in enumerate(reading["letters"]):
        for u in units(l["letter"], script):
            lit_units.append(u); owner.append(k)
    for op in align(units(meant, script), lit_units):
        c = classify(op, script)
        if c is None:
            continue
        j = op[4]
        boxes = []
        if op[0] in ("sub", "extra", "swap") and j < len(owner):
            boxes = sorted({owner[j]} | ({owner[j + 1]} if op[0] == "swap" and j + 1 < len(owner) else set()))
        elif op[0] == "miss":
            boxes = [owner[min(j, len(owner) - 1)]] if owner else []
        findings.append({"kind": c[0], "note": c[1], "letters": boxes})
    for k, l in enumerate(reading["letters"]):
        if l["reversed"] >= mirror_threshold:
            findings.append({"kind": "reversal", "note": f"\"{l['letter']}\" is written backwards (mirror image)", "letters": [k]})
    return findings


def read_word_akshar(img, script, model, paddle):
    """The reader to use. English: the hybrid (PP-OCRv5 places the letters, our model re-reads them).
    Hindi: our letter model on its own (it beat PP-OCRv5 and the hybrid on Hindi handwriting).
    `sure` is True when our model and PP-OCRv5, reading independently, agree on every letter;
    then the differences can be shown as they are. Otherwise the grown-up is asked to check the word."""
    ours = read_word(img, script, model)
    ptxt, pconf, chars = paddle.read_positions(img)
    main = read_word_hybrid(img, script, model, paddle) if script == "en" else ours
    pl = "".join(g["text"] for g in base_groups(chars, script))
    main["sure"] = units(ours["literal"], script) == units(pl, script)
    main["paddle"] = pl
    main["ours_alone"] = ours["literal"]
    return main

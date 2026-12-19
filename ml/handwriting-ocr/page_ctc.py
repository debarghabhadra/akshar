"""English page reader built on whole lines: find the written lines (page_lines.find_lines),
read each line with the CTC line reader (line_model.LineReader), and cut words at the spaces
the line reader writes. Each word comes back in the same shape as hwocr.read_word, so
hwocr.compare and report.py work on it unchanged.

usage: python page_ctc.py PHOTO LINES_MODEL [LETTER_MODEL]   (prints the words line by line)
"""
import os
import sys
import numpy as np
import cv2
from page_lines import find_lines
from line_model import LineReader
from line_data import MIRROR

GAP_KEEP = 0.4  # see _fix_spaces
SPACE_SURE = 0.85  # a space read at least this confidently is kept even on a small gap (tuned leaving one page out)
SURE_P = 0.9  # every letter of a word at least this confident -> "sure"
MIRROR_MIN = 0.5  # mirror mark confidence needed to report a backwards letter


# Tuned on 250 lines from IAM's validation writers (not on any child's page): CER 6.7% -> 5.7%.
SUB_MARGIN, DROP_BELOW, INSERT_ABOVE = 0.0, 0.3, 0.8
LEAD_COVER = 0.6
AGREE_BOOST = False  # tried: more words count as sure on the pages, but the test words got 1 confident false alarm
LEAD_MARGIN = -0.1  # leader per line; tuned leaving one real page out at a time (see README)


def combine(ours, paddle):
    """Picks which reader leads on this line: the one more confident on average. Our reader is
    stronger on clean separate letters, PP-OCRv5 on real children's pages; their own confidence
    tells them apart line by line. The other reader then corrects the leader letter by letter."""
    mo = sum(p for _, p, _ in ours) / max(1, len(ours)); mp = sum(p for _, p, _ in paddle) / max(1, len(paddle))
    # PP-OCRv5 sometimes stops early on a long line ("the e.WOS" for a whole line): it leads only
    # when it read at least LEAD_COVER of the letters ours did
    if paddle and mp > mo + LEAD_MARGIN and len(paddle) >= LEAD_COVER * len(ours):
        led = _vote(paddle, [o for o in ours if o[0] != "*"])
        # keep our mirror marks: each goes right after the letter it follows on the page
        for m in (o for o in ours if o[0] == "*"):
            k = max((i for i, l in enumerate(led) if l[2] <= m[2]), default=None)
            if k is not None:
                led.insert(k + 1, m)
        return led
    return _vote(ours, paddle)


def _vote(ours, paddle):
    """Letter by letter vote between our line reader and PP-OCRv5 on the same line: where they
    differ, keep the more confident letter; drop our unsure extra letters; add PP-OCRv5's letter
    only when it is very sure. Neither reader uses a dictionary, so no spelling gets corrected."""
    from hwocr import align
    oc = [c for c, _, _ in ours]; pc = [c for c, _, _ in paddle]
    out = []
    for op in align(oc, pc):
        k, i, j = op[0], op[3], op[4]
        if k == "same":
            c, po, x = ours[i]
            # both readers agree on this letter: its confidence is that at least one is right
            out.append((c, 1 - (1 - po) * (1 - paddle[j][1]), x) if AGREE_BOOST and c != " " else ours[i])
        elif k == "sub":
            out.append(paddle[j] if paddle[j][1] > ours[i][1] + SUB_MARGIN else ours[i])
        elif k == "swap":
            out += ours[i:i + 2]
        elif k == "miss":
            if ours[i][1] >= DROP_BELOW or ours[i][0] == "*":
                out.append(ours[i])
        elif paddle[j][1] >= INSERT_ABOVE:
            out.append(paddle[j])
    return out


RUN_MIN_ZIPF = 3.5  # a piece of 4+ letters must be at least this common (wordfreq Zipf scale)
RUN_SHORT = {"a", "i"}  # two-letter pieces ("be us") split misspellings apart too easily
RUN_SPLIT_COST = 3.0
SPLIT_PENALTY = 16.0  # split run-together words with the meant-word guesser (None = off); see README
SPLIT_RUN_TOGETHER = False  # off: helped "my weekend" (+3 words) but cost the first real page a word


def split_run_together(letters):
    """Children often write words with no space between them ("thecatinthehat"). When a word read
    is not itself a common word but splits completely into common words, split it. A misspelt
    word ("dislecsey") doesn't split into common words, so it stays whole."""
    from wordfreq import zipf_frequency
    w = "".join(l["letter"] for l in letters)
    if len(w) < 4 or not w.isalpha() or zipf_frequency(w, "en") >= RUN_MIN_ZIPF:
        return [letters]
    n = len(w)
    best = [None] * (n + 1); best[0] = (0.0, [])
    for i in range(1, n + 1):
        for j in range(max(0, i - 12), i):
            if best[j] is None:
                continue
            piece = w[j:i]
            if len(piece) <= 2 and piece not in RUN_SHORT:
                continue
            z = zipf_frequency(piece, "en")
            if z < (4.0 if len(piece) == 3 else RUN_MIN_ZIPF):
                continue
            sc = best[j][0] + z - RUN_SPLIT_COST  # each extra word costs: prefer fewer, longer words
            if best[i] is None or sc > best[i][0]:
                best[i] = (sc, best[j][1] + [(j, i)])
    if best[n] is None or len(best[n][1]) < 2:
        return [letters]
    return [letters[a:b] for a, b in best[n][1]]


PADDLE_TTA = os.environ.get("PADDLE_TTA") == "1"  # also read the line 5 ways with PP-OCRv5 and average its letter probabilities


def paddle_positions(P, img, tta):
    """PaddleReader.read_positions, optionally averaged over the same 5 readings as our model."""
    if not tta:
        return P.read_positions(img)[2]
    from line_model import variants
    h, w = img.shape
    nw = max(16, int(round(w * 48 / h)))
    acc = None
    for v in [img] + variants(img):
        im = cv2.resize(v, (nw, 48))
        im = (cv2.cvtColor(im, cv2.COLOR_GRAY2BGR).astype(np.float32) / 255.0 - 0.5) / 0.5
        p = P.s.run(None, {P.s.get_inputs()[0].name: im.transpose(2, 0, 1)[None]})[0][0]
        acc = p if acc is None else acc + p
    acc /= 5
    idx = acc.argmax(1); conf = acc.max(1)
    out, prev, step = [], 0, w / len(idx)
    for t, (i, c) in enumerate(zip(idx, conf)):
        if i != prev and i != 0:
            out.append((P.chars[i] if i < len(P.chars) else "", float(c), (t + 0.5) * step))
        prev = i
    return out


class CtcPageReader:
    def __init__(self, lines_model, letter_model=None, tta=True, ppocr_dir=None, mirror_model=None):
        self.lr = LineReader(lines_model)
        # a second line model trained with the mirror mark: used only to spot backwards letters,
        # so the letters themselves are still read by the main model (no score on them changes)
        self.mirror = LineReader(mirror_model) if mirror_model else None
        self._guesser = None
        self.tta = tta
        self.paddle = None
        if ppocr_dir:  # a second opinion on each line (see combine)
            import os
            from hwocr import PaddleReader
            self.paddle = PaddleReader(os.path.join(ppocr_dir, "en_PP-OCRv5_mobile_rec_infer.onnx"),
                                       os.path.join(ppocr_dir, "ppocrv5_en_dict.txt"))
        self.letters = None
        if letter_model:  # optional: our letter model looks for mirror-image letters
            from hwocr import LetterModel
            self.letters = LetterModel(letter_model)

    def read_line(self, img, box=(0, 0, 0, 0), letter_h=None):
        text, chars = self.lr.read(img, tta=self.tta)
        if self.mirror is not None:
            chars = [c for c in chars if c[0] != MIRROR]
            _, mch = self.mirror.read(img, tta=self.tta)
            for k, (c, p, x) in enumerate(mch):
                if c != MIRROR or k == 0:
                    continue
                letter, p_l, x_l = mch[k - 1]
                if not letter.isalpha():
                    continue
                # the main model usually misreads a backwards letter (a backwards c looks like d),
                # so the mirror model's letter replaces the main reading's letter at that spot
                near = min(range(len(chars)), key=lambda i: abs(chars[i][2] - x_l), default=None)
                if near is not None and abs(chars[near][2] - x_l) < 0.6 * (letter_h or img.shape[0] * 0.5):
                    chars[near] = (letter, p_l, chars[near][2])
                    chars.insert(near + 1, (MIRROR, p, chars[near][2] + 1e-3))
        if self.paddle is not None:
            from line_data import CH2I
            pch = paddle_positions(self.paddle, img, PADDLE_TTA)
            chars = combine(chars, [(c.lower(), p, x) for c, p, x in pch if c.lower() in CH2I])
        words, cur, sp, last_sp = [], [], [], 0.0
        for c, p, x in chars + [(" ", 1.0, None)]:
            if c == " ":
                if cur:
                    words.append(cur); sp.append(last_sp)
                cur = []; last_sp = float(p)
            else:
                cur.append((c, p, x))
        h = img.shape[0]
        lh = letter_h or h * 0.5
        words = self._fix_spaces(img, words, lh, sp)
        out = []
        for wc in words:
            letters = []
            for c, p, x in wc:
                if c == MIRROR:  # the line reader saw the letter before it written backwards
                    if letters:
                        if p >= MIRROR_MIN:
                            letters[-1]["reversed"] = 1.0
                            letters[-1]["form"] = "reversed"
                    continue
                letters.append({"letter": c, "p": round(float(p), 3), "reversed": 0.0, "form": "normal",
                                "box": (int(x - 0.3 * lh), 0, int(x + 0.3 * lh), h)})
            if not letters:
                continue
            for part in self._split(letters):
                out.append(self._word(img, part, box, h, lh))
        return out

    def _split(self, letters):
        if SPLIT_RUN_TOGETHER:
            return split_run_together(letters)
        w = "".join(l["letter"] for l in letters)
        if SPLIT_PENALTY is None or len(w) < 6 or not w.isalpha():
            return [letters]
        if self._guesser is None:
            from spell_guess import Guesser
            import os
            self._guesser = Guesser(os.path.join(os.path.dirname(os.path.abspath(__file__)), "model", "spell_costs.json"))
        out, i = [], 0
        for n in self._guesser.split(w, SPLIT_PENALTY):
            out.append(letters[i:i + n]); i += n
        return out

    def _word(self, img, letters, box, h, lh):
        xs = [(l["box"][0] + l["box"][2]) / 2 for l in letters]
        x0 = max(0, int(min(xs) - 0.5 * lh)); x1 = min(img.shape[1], int(max(xs) + 0.5 * lh))
        if self.letters is not None and not any(l["reversed"] for l in letters):
            self._mirror(img, letters, x0, x1)
        conf = float(min(l["p"] for l in letters))
        return {"literal": "".join(l["letter"] for l in letters), "letters": letters, "conf": round(conf, 3),
                "sure": conf >= SURE_P, "box": (box[0] + x0, box[1], box[0] + x1, box[1] + h)}

    def _fix_spaces(self, img, words, lh, sp=None):
        """Children space letters unevenly. A space the line reader wrote is kept only when the
        paper between the two words is really empty for at least GAP_KEEP letter heights; the
        synthetic child lines it was trained on put 0.5 to 1.4 letter heights between words and
        under 0.2 between letters, so 0.4 sits between the two."""
        sp = sp if sp is not None else [0.0] * len(words)
        keep = [i for i, w in enumerate(words) if any(c.isalnum() for c, _, _ in w)]  # drop lone marks
        words = [words[i] for i in keep]; sp = [sp[i] for i in keep]
        if len(words) < 2:
            return words
        _, b = cv2.threshold(cv2.GaussianBlur(img, (3, 3), 0), 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
        col = b.sum(0) > 0
        out = [words[0]]
        for w, s_p in zip(words[1:], sp[1:]):
            a, z = int(out[-1][-1][2]), int(w[0][2])
            run = best = 0
            for v in col[max(0, a):max(a, z)]:
                run = 0 if v else run + 1
                best = max(best, run)
            if best >= GAP_KEEP * lh or s_p >= SPACE_SURE:  # a gap on paper, or a space read with confidence
                out.append(w)
            else:
                out[-1] = out[-1] + w
        return out

    def _mirror(self, img, letters, x0, x1):
        """Our letter model checks each letter for a mirror image. It needs the letters cut
        apart, so this only runs when our segmenter finds as many letters as the line reader."""
        from hwocr import segment, crop_letter, binarise, EN_IDX, NO_MIRROR, CLASSES
        word = img[:, x0:x1]
        if word.shape[1] < 4:
            return
        boxes = sorted(segment(word, "en"), key=lambda b: b[0])
        if len(boxes) != len(letters):
            return
        ink = binarise(word)
        crops = [crop_letter(word, b, ink) for b in boxes]
        if any(c is None for c in crops):
            return
        cp, fp = self.letters.predict(np.array(crops))
        mask = np.zeros(cp.shape[1], bool); mask[EN_IDX] = True
        cp = np.where(mask, cp, 0)
        for l, b, c, f in zip(letters, boxes, cp, fp):
            best = CLASSES[int(np.argmax(c))]
            l["box"] = (x0 + int(b[0]), int(b[1]), x0 + int(b[2]), int(b[3]))
            # trust the mirror score only when our model agrees on which letter it is
            if best == "en:" + l["letter"] and best not in NO_MIRROR:
                l["reversed"] = float(f[1])

    def read(self, bgr_or_grey, gate=True):
        grey = bgr_or_grey if bgr_or_grey.ndim == 2 else cv2.cvtColor(bgr_or_grey, cv2.COLOR_BGR2GRAY)
        self.lines = find_lines(grey)
        res = [self.read_line(L["image"], L["box"], L["letter_h"]) for L in self.lines]
        return noise_gate(self.lines, res) if gate else res


# Lines that are not writing (NoiseGate.kt in the app does the same). Tuned on rae's real pages and
# harder copies of them (shadow, blur, crooked on a dark desk): invented words 10 -> 1 on the zoo
# photo's copies, and no real page lost a word.
GATE_FAINT = 0.5  # a line whose ink is lighter than ink + FAINT x (paper - ink) is a shadow or an edge
GATE_MIN_CONTRAST = 40  # pages with less contrast than this are left alone
GATE_LONE_MAX = 2  # a line holding one unsure word of at most this many letters is a stray mark


def noise_gate(lines, res):
    """Drops lines that are shadows, paper edges or stray marks rather than writing."""
    if not lines:
        return res
    st = []
    for L in lines:
        b = cv2.GaussianBlur(L["image"], (3, 3), 0)
        st.append((float(np.percentile(b, 1)), float(np.median(b))))
    writing = [s[0] for s, r in zip(st, res) if len(r) >= 2] or [s[0] for s in st]
    ink = float(np.median(writing)); paper = float(np.median([s[1] for s in st]))
    out = []
    for r, (d, _) in zip(res, st):
        if paper - ink > GATE_MIN_CONTRAST and d > ink + GATE_FAINT * (paper - ink):
            out.append([])
        elif len(r) == 1 and not r[0]["sure"] and sum(c.isalpha() for c in r[0]["literal"]) <= GATE_LONE_MAX:
            out.append([])
        else:
            out.append(r)
    return out


if __name__ == "__main__":
    r = CtcPageReader(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else None)
    for line in r.read(cv2.imread(sys.argv[1])):
        print(" ".join(f"{w['literal']}{'' if w['sure'] else '?'}" for w in line))

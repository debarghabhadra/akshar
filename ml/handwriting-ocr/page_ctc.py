"""English page reader built on whole lines: find the written lines (page_lines.find_lines),
read each line with the CTC line reader (line_model.LineReader), and cut words at the spaces
the line reader writes. Each word comes back in the same shape as hwocr.read_word, so
hwocr.compare and report.py work on it unchanged.

usage: python page_ctc.py PHOTO LINES_MODEL [LETTER_MODEL]   (prints the words line by line)
"""
import sys
import numpy as np
import cv2
from page_lines import find_lines
from line_model import LineReader

GAP_KEEP = 0.4  # see _fix_spaces
SURE_P = 0.9  # every letter of a word at least this confident -> "sure" (tuned on the bench dev half)


class CtcPageReader:
    def __init__(self, lines_model, letter_model=None):
        self.lr = LineReader(lines_model)
        self.letters = None
        if letter_model:  # optional: our letter model looks for mirror-image letters
            from hwocr import LetterModel
            self.letters = LetterModel(letter_model)

    def read_line(self, img, box=(0, 0, 0, 0), letter_h=None):
        text, chars = self.lr.read(img)
        words, cur = [], []
        for c, p, x in chars + [(" ", 1.0, None)]:
            if c == " ":
                if cur:
                    words.append(cur)
                cur = []
            else:
                cur.append((c, p, x))
        h = img.shape[0]
        lh = letter_h or h * 0.5
        words = self._fix_spaces(img, words, lh)
        out = []
        for wc in words:
            xs = [x for _, _, x in wc]
            x0 = max(0, int(min(xs) - 0.5 * lh)); x1 = min(img.shape[1], int(max(xs) + 0.5 * lh))
            letters = [{"letter": c, "p": round(float(p), 3), "reversed": 0.0, "form": "normal",
                        "box": (int(x - 0.3 * lh), 0, int(x + 0.3 * lh), h)} for c, p, x in wc]
            if self.letters is not None:
                self._mirror(img, letters, x0, x1)
            lit = "".join(l["letter"] for l in letters)
            conf = float(min(l["p"] for l in letters))
            out.append({"literal": lit, "letters": letters, "conf": round(conf, 3),
                        "sure": conf >= SURE_P,
                        "box": (box[0] + x0, box[1], box[0] + x1, box[1] + h)})
        return out

    def _fix_spaces(self, img, words, lh):
        """Children space letters unevenly. A space the line reader wrote is kept only when the
        paper between the two words is really empty for at least GAP_KEEP letter heights; the
        synthetic child lines it was trained on put 0.5 to 1.4 letter heights between words and
        under 0.2 between letters, so 0.4 sits between the two."""
        words = [w for w in words if any(c.isalnum() for c, _, _ in w)]
        if len(words) < 2:
            return words
        _, b = cv2.threshold(cv2.GaussianBlur(img, (3, 3), 0), 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
        col = b.sum(0) > 0
        out = [words[0]]
        for w in words[1:]:
            a, z = int(out[-1][-1][2]), int(w[0][2])
            run = best = 0
            for v in col[max(0, a):max(a, z)]:
                run = 0 if v else run + 1
                best = max(best, run)
            if best >= GAP_KEEP * lh:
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

    def read(self, bgr_or_grey):
        grey = bgr_or_grey if bgr_or_grey.ndim == 2 else cv2.cvtColor(bgr_or_grey, cv2.COLOR_BGR2GRAY)
        self.lines = find_lines(grey)
        return [self.read_line(L["image"], L["box"], L["letter_h"]) for L in self.lines]


if __name__ == "__main__":
    r = CtcPageReader(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else None)
    for line in r.read(cv2.imread(sys.argv[1])):
        print(" ".join(f"{w['literal']}{'' if w['sure'] else '?'}" for w in line))

"""The app's page reader (HandwritingReader.read) in Python, for scoring offline what the phone
does: read the photo as taken and the cleaned page (page_prep), keep the reading with more
confident letters, put 0/1/5 inside words back as o/l/s, drop numbers and marks.

  r = AppReader(); words = r.read(grey)   # [{"written", "sure", "line", "backwards"}]
env: PPOCR (dir with en_PP-OCRv5_mobile_rec_infer.onnx + ppocrv5_en_dict.txt), LINES, MIRROR
"""
import os
import page_prep
from page_lines import find_lines
from page_ctc import CtcPageReader

HERE = os.path.dirname(os.path.abspath(__file__))
DIGIT_AS_LETTER = {"0": "o", "1": "l", "5": "s"}


def fix_digits(letters):
    latin = sum(1 for l in letters if "a" <= l["letter"] <= "z")
    swappable = sum(1 for l in letters if l["letter"] in DIGIT_AS_LETTER)
    if swappable == 0 or latin < 1 or swappable > latin + 1 or len(letters) < 2:
        return letters
    return [dict(l, letter=DIGIT_AS_LETTER.get(l["letter"], l["letter"])) for l in letters]


class AppReader:
    def __init__(self, ppocr_dir=None, lines=None, mirror=None, finder=None):
        self.r = CtcPageReader(lines or os.environ.get("LINES", os.path.join(HERE, "model/lines.tflite")), None, tta=True,
                               ppocr_dir=ppocr_dir or os.environ.get("PPOCR"),
                               mirror_model=mirror or os.environ.get("MIRROR", os.path.join(HERE, "model/lines_mirror.tflite")))
        self.finder = finder or find_lines
        mode = os.environ.get("PREP", "1")
        self.preps = {"1": [page_prep.prepare], "2": [page_prep.prepare2], "12": [page_prep.prepare, page_prep.prepare2]}[mode]

    def read_page_raw(self, grey):
        out = []
        for n, L in enumerate(self.finder(grey)):
            for w in self.r.read_line(L["image"], letter_h=L["letter_h"]):
                out.append((n, w))
        return out

    def read(self, grey, clean=True):
        words = self.read_page_raw(grey); how = "as taken"
        self.cands = {"as taken": words}
        if clean:
            best = page_prep.score([w for _, w in words])
            for k, prep in enumerate(self.preps):
                try:
                    cleaned = self.read_page_raw(prep(grey))
                except Exception as e:  # the app logs and carries on with the photo as taken
                    print("page clean-up stopped:", e); continue
                self.cands["cleaned%d" % (k + 1)] = cleaned
                sc = page_prep.score([w for _, w in cleaned])
                if sc > best:
                    words, how, best = cleaned, "cleaned%d" % (k + 1), sc
        out = []
        for n, w in words:
            letters = fix_digits(w["letters"])
            if not any(l["letter"].isalpha() for l in letters):
                continue
            keep = [l for l in letters if l["letter"].isalpha()]
            out.append({"written": "".join(l["letter"] for l in keep), "sure": w["sure"], "line": n,
                        "backwards": [i for i, l in enumerate(keep) if l["reversed"]]})
        self.how = how
        return out

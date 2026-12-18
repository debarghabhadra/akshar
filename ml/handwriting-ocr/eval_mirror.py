"""How well the line reader catches backwards letters, on child-style lines made from EMNIST *test*
letters (writers never seen in training). Each mirrorable letter (c e f g j k r s z) is flipped
with the same chance as in training.
  caught       flipped letters that got the mirror mark
  false_marks  letters written the right way round that got the mark anyway (per mirrorable letter)
usage: python eval_mirror.py LETTERS.npz LINES_MODEL [N_LINES]
"""
import json, sys
import numpy as np
from line_data import LetterPool, child_line, MIRROR, MIRRORABLE
from line_model import LineReader
from hwocr import align
from hwocr_common import INDEX, ENGLISH


class TestPool(LetterPool):
    def __init__(self, npz):
        d = np.load(npz)
        X, y = d["emnist_test_X"], d["emnist_test_y"]
        self.by = {c: X[y == INDEX["en:" + c]] for c in ENGLISH}
        self.by = {c: v for c, v in self.by.items() if len(v)}
        self.by.update({"0": self.by["o"], "1": self.by["l"]})


def marks(text):
    """[(letter, mirrored)] for the letters of a text with mirror marks."""
    out = []
    for c in text:
        if c == MIRROR:
            if out:
                out[-1] = (out[-1][0], True)
        elif c.isalpha():
            out.append((c, False))
    return out


def main():
    npz, model = sys.argv[1:3]
    n = int(sys.argv[3]) if len(sys.argv) > 3 else 400
    rng = np.random.default_rng(11)
    pool = TestPool(npz)
    r = LineReader(model)
    flipped = caught = upright = false = 0
    for _ in range(n):
        img, text = child_line(pool, rng)
        t, p = marks(text), marks(r.read(img, tta=True)[0])
        for op in align([c for c, _ in t], [c for c, _ in p]):
            if op[0] not in ("same", "sub"):
                continue
            (tc, tm), (_, pm) = t[op[3]], p[op[4]]
            if tc not in MIRRORABLE:
                continue
            if tm:
                flipped += 1; caught += pm
            else:
                upright += 1; false += pm
    res = {"lines": n, "flipped": flipped, "caught": round(caught / max(1, flipped), 3),
           "upright": upright, "false_marks": round(false / max(1, upright), 4)}
    print(json.dumps(res))


if __name__ == "__main__":
    main()

"""Parent report for free writing (the app doesn't know what the child meant to write).
Photo -> lines (page_lines) -> letters as written (CTC line reader) -> the meant word, guessed
(spell_guess, trained on real children's spelling mistakes) -> differences (hwocr.compare) -> report.
The reader never corrects spelling; only the guess fills the "Maybe meant" side.

usage: python free_report.py PHOTO LINES_MODEL SPELL_COSTS.json OUT.html [LETTER_MODEL]
"""
import sys
import cv2
from page_ctc import CtcPageReader
from spell_guess import Guesser
from hwocr import compare
import report


def read_free(bgr, reader, guesser):
    grey = cv2.cvtColor(bgr, cv2.COLOR_BGR2GRAY) if bgr.ndim == 3 else bgr
    results = []
    for line in reader.read(grey):
        for w in line:
            lit = w["literal"]
            letters_only = "".join(c for c in lit if c.isalpha())
            if not letters_only:  # numbers and marks: nothing to compare
                continue
            alts = guesser.guess(letters_only)
            meant = alts[0] if alts else letters_only
            # compare() works on letters: drop the reader's punctuation from the reading
            keep = [l for l in w["letters"] if l["letter"].isalpha()]
            rd = dict(w, letters=keep, literal="".join(l["letter"] for l in keep))
            results.append({"meant": meant, "alts": alts, "guessed": True, "reading": rd,
                            "findings": compare(meant, rd, "en"), "sure": w["sure"]})
    return grey, results


def main():
    photo, lines_model, costs, out = sys.argv[1:5]
    letter_model = sys.argv[5] if len(sys.argv) > 5 else None
    bgr = cv2.imread(photo)
    grey, results = read_free(bgr, CtcPageReader(lines_model, letter_model), Guesser(costs))
    open(out, "w").write(report.render(grey, results, "en"))
    for r in results:
        print(f"{r['reading']['literal']:>12} -> {r['meant']:<12} {'' if r['sure'] else '(check)'} {[f['kind'] for f in r['findings']]}")


if __name__ == "__main__":
    main()

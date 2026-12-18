"""Scores the line-based English reader (page_ctc.py) on a real page, with the same measures as
eval_page.py, so the two can be compared side by side.
usage: python eval_page_ctc.py PHOTO TRUTH.json LINES_MODEL [LETTER_MODEL] [SPELL_COSTS.json] [OUT.json]
With SPELL_COSTS it also scores free writing end to end: the meant word guessed from what was read.
"""
import json, sys
import cv2
from page_ctc import CtcPageReader
from eval_page import norm_words, wer_cer
from hwocr import align, compare


def main():
    spell = next((a for a in sys.argv[3:] if a.endswith(".json") and "spell" in a), None)
    args = [a for a in sys.argv[1:] if not a.endswith(".json") or a == sys.argv[2]]
    photo, truth_p, lines_model = args[:3]
    letter_model = args[3] if len(args) > 3 else None
    out = sys.argv[-1] if sys.argv[-1].endswith(".json") and sys.argv[-1] not in (truth_p, spell) else None
    truth = json.load(open(truth_p))["lines"]
    flat = [(w, m) for l in truth for w, m in l]
    tw = [w for w, _ in flat]
    import os
    r = CtcPageReader(lines_model, letter_model, ppocr_dir=os.environ.get("PPOCR"), mirror_model=os.environ.get("MIRROR"))
    lines = r.read(cv2.imread(photo))
    words = [w for l in lines for w in l]
    rw = [w["literal"] for w in words]
    wa, cer = wer_cer(tw, [x for w in rw for x in norm_words(w)])
    res = {"truth_lines": len(truth), "truth_words": len(tw), "lines_found": len(lines),
           "word_boxes": len(words), "word_accuracy": round(wa, 3), "cer": round(cer, 3),
           "text": " / ".join(" ".join(w["literal"] for w in l) for l in lines)}
    # lines: a found line is right when its words line up with one truth line better than any other
    res["lines_right"] = sum(1 for i in range(min(len(lines), len(truth)))
                             if _best_line(lines[i], truth) == i)
    pairs = {}
    for op in align(tw, rw):
        if op[0] in ("same", "sub"):
            pairs[op[3]] = op[4]
    mis = [i for i, (w, m) in enumerate(flat) if m is not None and w != m]
    ok = [i for i, (w, m) in enumerate(flat) if m is not None and w == m]

    def flagged(i):
        j = pairs.get(i)
        return j is not None and bool(compare(flat[i][1], words[j], "en"))
    res["words_with_own_box"] = len(pairs)
    res["misspelt_words"] = len(mis); res["misspelt_flagged"] = sum(map(flagged, mis))
    res["right_words"] = len(ok); res["right_words_flagged"] = sum(map(flagged, ok))
    inv = {j: i for i, j in pairs.items()}
    sure = [j for j, w in enumerate(words) if w["sure"]]
    res["sure_words"] = len(sure)
    res["sure_words_read_right"] = sum(1 for j in sure if j in inv and tw[inv[j]] == words[j]["literal"])
    if spell:
        from spell_guess import Guesser
        g = Guesser(spell)
        gm = {}
        for i, j in pairs.items():
            lit = "".join(c for c in words[j]["literal"] if c.isalpha())
            gm[i] = (g.guess(lit) or [lit]) if lit else [""]
        scored_ = [i for i, (w, m) in enumerate(flat) if m is not None and w.isalpha()]
        res["free_writing"] = {
            "words": len(scored_),
            "meant_guessed_right": sum(i in gm and gm[i][0] == flat[i][1] for i in scored_),
            "meant_in_top3": sum(i in gm and flat[i][1] in gm[i] for i in scored_),
            "misspelt_flagged": sum(i in gm and bool(compare(gm[i][0], words[pairs[i]], "en")) for i in mis),
            "right_words_flagged": sum(i in gm and bool(compare(gm[i][0], words[pairs[i]], "en")) for i in ok),
            "guesses": {flat[i][0]: gm[i] for i in scored_ if i in gm}}
    print(json.dumps(res, indent=1, ensure_ascii=False))
    if out:
        json.dump(res, open(out, "w"), indent=1, ensure_ascii=False)


def _best_line(line, truth):
    lw = [w["literal"] for w in line]
    best, bi = -1, None
    for i, t in enumerate(truth):
        s = sum(op[0] == "same" for op in align([w for w, _ in t], lw)) + \
            sum(op[0] == "same" for op in align(list("".join(w for w, _ in t)), list("".join(lw)))) / 100
        if s > best:
            best, bi = s, i
    return bi


if __name__ == "__main__":
    main()

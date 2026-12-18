"""Scoreboard: every reader on every real page, same lines, same scoring.
Lines come from page_lines.find_lines for every reader, so the comparison is about reading.
Scores are against the letters actually written (eval_page.wer_cer): words read exactly and
character error rate.
usage: python scoreboard.py OUT.json PAGE.png:TRUTH.json [PAGE:TRUTH ...]
env: PPOCR=model dir, TROCR=TrOCR dir, LINES=line model (default model/lines.tflite)
"""
import json, os, sys
import cv2
from eval_page import norm_words, wer_cer
from page_lines import find_lines


def readers():
    R = {}
    from page_ctc import CtcPageReader
    lines = os.environ.get("LINES", "model/lines.tflite")
    pp = os.environ.get("PPOCR")
    ak = CtcPageReader(lines, None, tta=True, ppocr_dir=pp, mirror_model=os.environ.get("MIRROR"))
    R["Akshar (line reader x5 + PP-OCRv5 vote)"] = lambda img, lh=None: " ".join(w["literal"] for w in ak.read_line(img, letter_h=lh))
    plain = CtcPageReader(lines, None, tta=False)
    R["Akshar line reader alone"] = lambda img, lh=None: " ".join(w["literal"] for w in plain.read_line(img, letter_h=lh))
    if pp:
        from hwocr import PaddleReader
        P = PaddleReader(os.path.join(pp, "en_PP-OCRv5_mobile_rec_infer.onnx"), os.path.join(pp, "ppocrv5_en_dict.txt"))
        R["PP-OCRv5 mobile"] = lambda img: P.read(img)[0]
    if os.environ.get("TROCR"):
        from trocr_reader import TrocrReader
        T = TrocrReader(os.environ["TROCR"])
        R["TrOCR small handwritten"] = lambda img: T.read(img, max_len=48)
    if os.environ.get("HTRCONV"):
        from htrconv_reader import HtrConvReader
        H = HtrConvReader(os.environ["HTRCONV"])
        R["HTR-ConvText (IAM)"] = H.read
    return R


def main():
    out = sys.argv[1]
    R = readers()
    res = {}
    for spec in sys.argv[2:]:
        photo, truth = spec.split(":")
        name = os.path.splitext(os.path.basename(photo))[0]
        tw = [w for l in json.load(open(truth))["lines"] for w, _ in l]
        lines = find_lines(cv2.imread(photo, cv2.IMREAD_GRAYSCALE))
        res[name] = {}
        for rn, f in R.items():
            # our reader gets the page's letter height, as page reading gives it
            words = [x for L in lines for x in norm_words(f(L["image"], L["letter_h"]) if rn.startswith("Akshar") else f(L["image"]))]
            wa, cer = wer_cer(tw, words)
            res[name][rn] = {"word_accuracy": round(wa, 3), "cer": round(cer, 3)}
            print(name, "|", rn, "|", res[name][rn], flush=True)
    json.dump(res, open(out, "w"), indent=1)


if __name__ == "__main__":
    main()

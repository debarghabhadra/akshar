"""Copies the English handwriting reader into the Android app and writes the test fixtures that
check the app's Kotlin port gives the same words as this Python reader.

  app/src/main/assets/handwriting/   lines.tflite, lines_mirror.tflite, ppocr_en_rec.onnx,
                                      ppocr_en_dict.txt, spell_costs.tsv, lexicon.tsv
  app/src/test/resources/handwriting/ lines.txt (model outputs per line -> words read),
                                      spell.tsv (meant-word guesses and splits), metaphone.tsv
Plain text, so the app needs no JSON library to read them.

Fixture lines come only from made-up test pages (EMNIST letters, make_bench.py / make_demo.py),
never from a real child's page.

usage: python export_app.py BENCH_DIR PPOCR_DIR APP_DIR
"""
import json, os, random, shutil, sys
import numpy as np
import cv2
import jellyfish
from wordfreq import top_n_list, zipf_frequency
import page_ctc
from page_ctc import CtcPageReader
from page_lines import find_lines
from line_data import CHARSET, CH2I
from spell_guess import Guesser

HERE = os.path.dirname(os.path.abspath(__file__))


def r6(a):
    return [round(float(v), 6) for v in a]


def line_fixture(r, img, letter_h, name):
    P, w = r.lr.read_probs(img, tta=True)
    M, mw = r.mirror.read_probs(img, tta=True)
    pch = r.paddle.read_positions(img)[2]
    _, b = cv2.threshold(cv2.GaussianBlur(img, (3, 3), 0), 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
    words = r.read_line(img, (0, 0, 0, 0), letter_h)
    return {
        "name": name, "width": int(img.shape[1]), "height": int(img.shape[0]), "letter_h": letter_h,
        "main": {"w": int(w), "probs": [r6(row) for row in P]},
        "mirror": {"w": int(mw), "probs": [r6(row) for row in M]},
        "paddle": [[c, round(float(p), 6), round(float(x), 4)] for c, p, x in pch],
        "ink_cols": "".join("1" if v else "0" for v in (b.sum(0) > 0)),
        "words": [{"literal": x["literal"], "conf": x["conf"], "sure": x["sure"],
                   "reversed": [i for i, l in enumerate(x["letters"]) if l["reversed"] >= page_ctc.MIRROR_MIN]}
                  for x in words],
    }


def main():
    bench, ppocr, app = sys.argv[1:4]
    assets = os.path.join(app, "src/main/assets/handwriting")
    tests = os.path.join(app, "src/test/resources/handwriting")
    os.makedirs(assets, exist_ok=True); os.makedirs(tests, exist_ok=True)
    model = os.path.join(HERE, "model")
    shutil.copy(os.path.join(model, "lines.tflite"), assets)
    shutil.copy(os.path.join(model, "lines_mirror.tflite"), assets)
    sc = json.load(open(os.path.join(model, "spell_costs.json")))
    with open(os.path.join(assets, "spell_costs.tsv"), "w") as f:
        f.write("# Edit costs learnt from the Birkbeck spelling error corpora (R. Mitton); see train_spell.py\n")
        for k, v in sc["weights"].items():
            f.write(f"weight:{k}\t{v}\n")
        for k, v in sorted(sc["costs"].items()):
            f.write(f"{k}\t{v}\n")
    shutil.copy(os.path.join(ppocr, "en_PP-OCRv5_mobile_rec_infer.onnx"), os.path.join(assets, "ppocr_en_rec.onnx"))
    shutil.copy(os.path.join(ppocr, "ppocrv5_en_dict.txt"), os.path.join(assets, "ppocr_en_dict.txt"))
    # the guesser's word list, in wordfreq's order, with Zipf frequency and sound key
    words = [w for w in top_n_list("en", 50000) if w.isalpha()]
    with open(os.path.join(assets, "lexicon.tsv"), "w") as f:
        for w in words:
            f.write(f"{w}\t{zipf_frequency(w, 'en')}\t{jellyfish.metaphone(w)}\n")
    with open(os.path.join(tests, "charset.txt"), "w") as f:
        f.write("\n".join(CHARSET))

    r = CtcPageReader(os.path.join(model, "lines.tflite"), ppocr_dir=ppocr, mirror_model=os.path.join(model, "lines_mirror.tflite"))
    lines = []
    page = cv2.imread(os.path.join(HERE, "demo/page_en.png"), cv2.IMREAD_GRAYSCALE)
    for k, L in enumerate(find_lines(page)):
        lines.append(line_fixture(r, L["image"], L["letter_h"], f"demo line {k}"))
    items = [x for x in json.load(open(os.path.join(bench, "bench.json"))) if x["script"] == "en" and int(x["file"][3:7]) >= 200]
    by_err = {}
    for x in items:
        by_err.setdefault(x["error"], []).append(x)
    for err, xs in sorted(by_err.items()):
        for x in xs[:3]:
            img = cv2.imread(os.path.join(bench, "img", x["file"]), cv2.IMREAD_GRAYSCALE)
            lines.append(line_fixture(r, img, None, f"bench {x['file']} ({err})"))
    with open(os.path.join(tests, "lines.txt"), "w") as f:
        for L in lines:
            f.write(f"LINE\t{L['name']}\nSIZE\t{L['width']}\t{L['height']}\t{L['letter_h'] if L['letter_h'] else -1}\n")
            for key in ("main", "mirror"):
                P = L[key]["probs"]
                f.write(f"{key.upper()}\t{L[key]['w']}\t{len(P)}\t{len(P[0])}\n")
                for row in P:
                    f.write(" ".join(f"{v:g}" for v in row) + "\n")
            f.write(f"PADDLE\t{len(L['paddle'])}\n")
            for c, p, x in L["paddle"]:
                f.write(f"{ord(c) if c else -1}\t{p}\t{x}\n")
            f.write(f"INK\t{L['ink_cols']}\nWORDS\t{len(L['words'])}\n")
            for w in L["words"]:
                f.write(f"{w['literal']}\t{w['conf']}\t{int(w['sure'])}\t{','.join(map(str, w['reversed'])) or '-'}\n")
            f.write("END\n")

    g = Guesser(os.path.join(model, "spell_costs.json"))
    probe = sorted({x["written"] for x in items})[:60] + ["thecatinthehat", "iwentto", "dislecsey", "becos", "frend", "wos", "sed", "skool"]
    spell = [{"written": w, "guess": g.guess(w), "best": list(g.best_score(w)),
              "split": g.split(w, page_ctc.SPLIT_PENALTY) if len(w) >= 6 else None} for w in probe if w.isalpha()]
    with open(os.path.join(tests, "spell.tsv"), "w") as f:
        for x in spell:
            f.write(f"{x['written']}\t{','.join(x['guess'])}\t{x['best'][0]}\t{x['best'][1]}\t{','.join(map(str, x['split'])) if x['split'] else '-'}\n")
    random.seed(1)
    sample = random.sample(words, 400) + probe
    with open(os.path.join(tests, "metaphone.tsv"), "w") as f:
        for w in sample:
            f.write(f"{w}\t{jellyfish.metaphone(w)}\n")
    print(len(lines), "lines,", len(spell), "spell cases")


if __name__ == "__main__":
    main()

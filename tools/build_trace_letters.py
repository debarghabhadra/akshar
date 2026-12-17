#!/usr/bin/env python3
"""Builds app/src/main/assets/trace/letters.json for Letter Trace.

Source: the "hindi-letter-tracing" data set (schema 1.2.0), folder json/ of that project.
Usage:  python3 tools/build_trace_letters.py <path to hindi-letter-tracing/json>

Keeps only what the app needs: each card's text, group and stroke centre lines (evenly
resampled points, 0..100 box). Three sets:
  hindi    all_hindi_letters.json   76 letters (vowels, consonants, conjuncts, flaps, juktakhor)
  matras   matras.json              the 15 ready-made matra syllables (examplePaired: का, कि, ...)
  capitals english/uppercase.json   A-Z, moved onto the app's notebook lines (TracePaths)
"""
import json
import os
import sys

FORMAT = "akshar-trace-letters-v1"
# App notebook lines (TracePaths.TOP / BASE), in the same 0..100 box.
APP_TOP, APP_BASE = 12.0, 80.0


def strokes_of(item, fit=None):
    out = []
    for s in item["strokes"]:
        pts = [[float(x), float(y)] for x, y in s["points"]]
        if fit:
            pts = [fit(p) for p in pts]
        if len(pts) == 1:  # a dot: touching it is enough
            pts = [pts[0], pts[0]]
        out.append({"role": s.get("role") or "body", "points": [[round(x, 2), round(y, 2)] for x, y in pts]})
    return out


def main(src):
    with open(os.path.join(src, "all_hindi_letters.json"), encoding="utf-8") as f:
        hindi = json.load(f)
    with open(os.path.join(src, "matras.json"), encoding="utf-8") as f:
        matras = json.load(f)
    with open(os.path.join(src, "english", "uppercase.json"), encoding="utf-8") as f:
        upper = json.load(f)
    assert hindi.get("schemaVersion") == "1.2.0", hindi.get("schemaVersion")

    g = hindi["coordinateSystem"]
    hindi_cards = [{"text": L["char"], "group": L["category"], "strokes": strokes_of(L)} for L in hindi["letters"]]
    for L in hindi["letters"]:
        gg = L.get("guides") or {}
        assert (gg.get("shirorekhaY"), gg.get("baselineY")) == (g["shirorekhaY"], g["baselineY"]), L["char"]

    matra_cards = []
    for m in matras["matras"]:
        ex = m["examplePaired"]
        matra_cards.append({"text": ex["char"], "group": "matra", "strokes": strokes_of(ex)})

    cap_cards = []
    for L in upper["letters"]:
        gg = L["guides"]
        k = (APP_BASE - APP_TOP) / (gg["baselineY"] - gg["capY"])

        def fit(p, gg=gg, k=k):
            return [50.0 + (p[0] - 50.0) * k, APP_TOP + (p[1] - gg["capY"]) * k]

        card = {"text": L["char"], "group": "capital", "strokes": strokes_of(L, fit)}
        for s in card["strokes"]:
            for x, y in s["points"]:
                assert 2.0 <= x <= 98.0 and 2.0 <= y <= 98.0, (L["char"], x, y)
        cap_cards.append(card)

    out = {
        "format": FORMAT,
        "source": "hindi-letter-tracing schema 1.2.0 (all_hindi_letters.json, matras.json, english/uppercase.json)",
        "box": 100,
        "sets": [
            {"id": "hindi", "lang": "hi", "lines": {"headline": g["shirorekhaY"], "base": g["baselineY"]}, "cards": hindi_cards},
            {"id": "matras", "lang": "hi", "lines": {"headline": g["shirorekhaY"], "base": g["baselineY"]}, "cards": matra_cards},
            {"id": "capitals", "lang": "en", "lines": "notebook", "cards": cap_cards},
        ],
    }
    dst = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "trace", "letters.json")
    with open(dst, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    print(f"wrote {os.path.normpath(dst)}: {len(hindi_cards)} Hindi, {len(matra_cards)} matras, {len(cap_cards)} capitals")


if __name__ == "__main__":
    main(sys.argv[1])

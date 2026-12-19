"""sheets_src.txt -> sheets.json: [{"sheet": n, "lines": [[[written, meant], ...], ...]}]."""
import json, sys
src, out = sys.argv[1], sys.argv[2]
sheets, cur = [], None
for raw in open(src, encoding="utf-8"):
    line = raw.strip()
    if not line or (line.startswith("#") and not line.startswith("## ")):
        continue
    if line.startswith("## "):
        cur = {"sheet": int(line[3:]), "lines": []}; sheets.append(cur); continue
    w, m = [s.strip().split() for s in line.split("|")]
    if len(w) != len(m):  # words run together: pair by position after merging (kept as one written word)
        pairs, j = [], 0
        for x in w:
            if j + 1 < len(m) and x.lower() == (m[j] + m[j + 1]).lower()[:len(x)] and len(x) > len(m[j]) + 1:
                pairs.append([x, m[j] + " " + m[j + 1]]); j += 2
            else:
                pairs.append([x, m[j]]); j += 1
        assert j == len(m), line
    else:
        pairs = [[a, b] for a, b in zip(w, m)]
    cur["lines"].append(pairs)
json.dump(sheets, open(out, "w"), indent=1, ensure_ascii=False)
n = sum(len(p) for s in sheets for p in s["lines"]); bad = sum(a.lower() != b.lower() for s in sheets for l in s["lines"] for a, b in l)
print(len(sheets), "sheets,", n, "words,", bad, "misspelt")

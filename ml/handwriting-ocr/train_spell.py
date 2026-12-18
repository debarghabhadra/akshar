"""Trains the meant-word guesser (spell_guess.py) on real spelling mistakes.

Data (Birkbeck spelling error corpora, R. Mitton, free for research; GitHub copies):
  holbrook-missp.dat  mistakes from schoolchildren's free writing (Holbrook): the closest match to
                      our children. Split by the meant word: 30% test, 15% dev, the rest train.
  missp.dat           the larger merged Birkbeck list (children's and adults' mistakes); used for
                      training only, minus every meant word in the Holbrook test and dev sets.
Training:
  1. Edit costs: align each pair with the current costs, count substitutions, insertions,
     deletions and swaps, set each cost to -log P (smoothed); repeat 3 times.
  2. The weights of word frequency, sound-alike and keep-if-real-word are picked on dev.
Writes spell_costs.json next to the model files.
usage: python train_spell.py HOLBROOK.dat MISSP.dat OUT.json
"""
import json, math, random, sys
from collections import Counter
import jellyfish
from rapidfuzz.distance import Levenshtein
from wordfreq import top_n_list, zipf_frequency

AL = "abcdefghijklmnopqrstuvwxyz"
E = "^"  # empty side of an insertion/deletion


def load_dollar(p):
    pairs, cur = [], None
    for l in open(p, encoding="latin-1"):
        l = l.strip()
        if not l:
            continue
        if l.startswith("$"):
            cur = l[1:].lower(); continue
        w = l.split()[0].lower()
        if cur and cur.isalpha() and w.isalpha() and w != cur:
            pairs.append((w, cur))
    return pairs


def load_colon(p):
    pairs = []
    for l in open(p, encoding="latin-1"):
        if ":" not in l:
            continue
        a, b = l.split(":", 1)
        a = a.strip().lower()
        if not a.isalpha():
            continue
        for w in b.split():
            w = w.lower()
            if w.isalpha() and w != a:
                pairs.append((w, a))
    return pairs


class Costs:
    def __init__(self, table=None):
        self.t = table or {}

    def sub(self, a, b):
        return 0.0 if a == b else self.t.get(a + b, 3.0)

    def ins(self, b):  # letter in the word, missing from what was written
        return self.t.get(E + b, 3.0)

    def dele(self, a):  # letter written but not in the word
        return self.t.get(a + E, 3.0)

    def swap(self, a, b):
        return self.t.get("~", 2.0)

    def align(self, w, c, cap=99.0, ops=False):
        n, m = len(w), len(c)
        D = [[0.0] * (m + 1) for _ in range(n + 1)]
        B = [[None] * (m + 1) for _ in range(n + 1)] if ops else None
        for i in range(1, n + 1):
            D[i][0] = D[i - 1][0] + self.dele(w[i - 1])
            if ops: B[i][0] = ("d", w[i - 1])
        for j in range(1, m + 1):
            D[0][j] = D[0][j - 1] + self.ins(c[j - 1])
            if ops: B[0][j] = ("i", c[j - 1])
        for i in range(1, n + 1):
            lo = 1e9
            for j in range(1, m + 1):
                best = D[i - 1][j - 1] + self.sub(w[i - 1], c[j - 1]); op = ("s", w[i - 1], c[j - 1])
                x = D[i - 1][j] + self.dele(w[i - 1])
                if x < best: best, op = x, ("d", w[i - 1])
                x = D[i][j - 1] + self.ins(c[j - 1])
                if x < best: best, op = x, ("i", c[j - 1])
                if i > 1 and j > 1 and w[i - 1] == c[j - 2] and w[i - 2] == c[j - 1] and w[i - 1] != w[i - 2]:
                    x = D[i - 2][j - 2] + self.swap(w[i - 2], w[i - 1])
                    if x < best: best, op = x, ("t",)
                D[i][j] = best
                if ops: B[i][j] = op
                lo = min(lo, best)
            if lo > cap:
                return cap + 1, []
        if not ops:
            return D[n][m], []
        out, i, j = [], n, m
        while i > 0 or j > 0:
            op = B[i][j]; out.append(op)
            if op[0] == "s": i, j = i - 1, j - 1
            elif op[0] == "d": i -= 1
            elif op[0] == "i": j -= 1
            else: i, j = i - 2, j - 2
        return D[n][m], out


def fit_costs(pairs, iters=3):
    """Noisy channel: cost of each edit = -log P(edit | the letter meant), learnt from the pairs.
    Table keys match Costs: written+meant for a substitution, "^"+meant for a letter left out,
    written+"^" for an extra letter, "~" for two swapped neighbours."""
    C = Costs()
    for it in range(iters):
        cnt = Counter(); seen = Counter()
        for w, c in pairs:
            for ch in c:
                seen[ch] += 1
            seen[E] += len(c) + 1  # places where an extra letter could go
            seen["~"] += max(0, len(c) - 1)
            _, ops = C.align(w, c, ops=True)
            for op in ops:
                if op[0] == "s" and op[1] != op[2]:
                    cnt[op[1] + op[2]] += 1
                elif op[0] == "d":
                    cnt[op[1] + E] += 1
                elif op[0] == "i":
                    cnt[E + op[1]] += 1
                elif op[0] == "t":
                    cnt["~"] += 1
        t = {}
        for m in AL:
            for x in AL:
                if x != m:
                    t[x + m] = round(-math.log((cnt[x + m] + 0.1) / (seen[m] + 2.6)), 3)
            t[E + m] = round(-math.log((cnt[E + m] + 0.1) / (seen[m] + 2.6)), 3)
        for x in AL:
            t[x + E] = round(-math.log((cnt[x + E] + 0.1) / (seen[E] + 2.6)), 3)
        t["~"] = round(-math.log((cnt["~"] + 0.1) / (seen["~"] + 1)), 3)
        C = Costs(t)
    return C


class Lexicon:
    def __init__(self, n=50000):
        self.words = [w for w in top_n_list("en", n) if w.isalpha()]
        self.freq = {w: zipf_frequency(w, "en") for w in self.words}
        self.snd = {w: jellyfish.metaphone(w) for w in self.words}
        self.by_snd = {}
        for w, s in self.snd.items():
            self.by_snd.setdefault(s, []).append(w)

    def candidates(self, w, k=4):
        out = {c for c in self.words if abs(len(c) - len(w)) <= k and Levenshtein.distance(w, c, score_cutoff=k) <= k}
        out |= set(self.by_snd.get(jellyfish.metaphone(w), []))
        return out


def scored(C, lex, w, cands):
    """(edit cost, candidate) for every candidate: the slow part, done once per word."""
    return [(C.align(w, c, cap=40)[0], c) for c in cands]


def rank(lex, w, sc, wf, ws, wo):
    snd = jellyfish.metaphone(w)
    out = sorted((d - wf * lex.freq.get(c, 0) - (ws if lex.snd.get(c) == snd else 0)
                  - (wo if c == w and lex.freq.get(c, 0) >= 3 else 0), c) for d, c in sc)
    return [c for _, c in out]


def evaluate(C, lex, items, wf, ws, wo, cache):
    top1 = top3 = 0
    for w, m in items:
        cands = cache.setdefault(w, lex.candidates(w, 4))
        key = (id(C), w)
        if key not in cache:
            cache[key] = scored(C, lex, w, cands)
        r = rank(lex, w, cache[key], wf, ws, wo)
        top1 += bool(r) and r[0] == m; top3 += m in r[:3]
    return top1 / len(items), top3 / len(items)


def main():
    hol, mis, out = sys.argv[1:4]
    random.seed(0)
    H = load_dollar(hol)
    lex = Lexicon()
    meant = sorted({m for _, m in H}); random.shuffle(meant)
    test_m = set(meant[:int(0.3 * len(meant))]); dev_m = set(meant[int(0.3 * len(meant)):int(0.45 * len(meant))])
    inlex = lambda p: p[1] in lex.freq
    test = [p for p in H if p[1] in test_m and inlex(p)]
    dev = [p for p in H if p[1] in dev_m and inlex(p)]
    # children write most words right: dev also holds each meant word spelt right, so the guesser
    # learns to leave a real word alone (otherwise "sad" becomes "said")
    dev_ok = [(m, m) for m in sorted(dev_m) if m in lex.freq]
    test_ok = [(m, m) for m in sorted(test_m) if m in lex.freq]
    train = [p for p in H if p[1] not in test_m | dev_m] + [p for p in load_colon(mis) if p[1] not in test_m | dev_m]
    reach = sum(m in lex.candidates(w, 4) for w, m in test) / len(test)
    print(json.dumps({"test_meant_among_candidates": round(reach, 3)}), flush=True)
    print(json.dumps({"train_pairs": len(train), "dev": len(dev), "test": len(test)}), flush=True)
    cache = {}
    base = Costs()  # untrained: every edit costs the same
    res = {"untrained_dev": evaluate(base, lex, dev, 0.2, 1.0, 0.8, cache)}
    C = fit_costs(train)
    best = None
    for wf in (0.6, 1.0, 1.5, 2.0, 3.0):
        for ws in (0.0, 1.0, 2.0, 4.0):
            for wo in (0.0, 1.0, 2.0, 4.0, 6.0):
                a = evaluate(C, lex, dev, wf, ws, wo, cache)
                k = evaluate(C, lex, dev_ok, wf, ws, wo, cache)[0]
                if best is None or a[0] + k > best[0]:
                    best = (a[0] + k, a, k, wf, ws, wo)
    _, (dev1, dev3), dev_kept, wf, ws, wo = best
    res.update({"dev_top1": dev1, "dev_top3": dev3, "dev_right_words_kept": dev_kept,
                "test_right_words_kept": evaluate(C, lex, test_ok, wf, ws, wo, cache)[0], "weights": {"freq": wf, "sound": ws, "own": wo},
                "untrained_test": evaluate(base, lex, test, 0.2, 1.0, 0.8, cache),
                "test_top1_top3": evaluate(C, lex, test, wf, ws, wo, cache)})
    print(json.dumps(res), flush=True)
    json.dump({"costs": C.t, "weights": {"freq": wf, "sound": ws, "own": wo}, "scores": res,
               "source": "Birkbeck spelling error corpora (Holbrook children's writing + missp.dat), R. Mitton"},
              open(out, "w"), indent=0)


if __name__ == "__main__":
    main()

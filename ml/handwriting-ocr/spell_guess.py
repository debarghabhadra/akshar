"""Guesses the word a child meant from the letters they wrote, for free writing where the app
doesn't know the text. Runs after the reader, never inside it: the reader keeps the letters as
written, and the guess only fills in the "meant" side of the parent report.

Offline: a frequency word list (wordfreq) and the edit costs learnt by train_spell.py from real
spelling mistakes (noisy channel: what letters children write in place of the ones they mean).
The parent sees it as "Maybe meant: ..." with up to two other options, never as a fact.

usage: python spell_guess.py COSTS.json WORD [WORD ...]
"""
import json, sys
from functools import lru_cache
import jellyfish
from train_spell import Costs, Lexicon, scored, rank


class Guesser:
    def __init__(self, costs_json, n_words=50000):
        d = json.load(open(costs_json))
        self.C = Costs(d["costs"])
        self.w = d["weights"]
        self.lex = Lexicon(n_words)

    @lru_cache(maxsize=4096)
    def guess(self, written, k=3):
        """Up to k likely meant words, best first."""
        w = "".join(c for c in written.lower() if c.isalpha())
        if not w:
            return []
        sc = scored(self.C, self.lex, w, self.lex.candidates(w, 4))
        if not sc:
            return [w]
        return rank(self.lex, w, sc, self.w["freq"], self.w["sound"], self.w["own"])[:k]


    @lru_cache(maxsize=65536)
    def best_score(self, w):
        """(edit cost from w to the meant word the guesser picks, that word)."""
        sc = scored(self.C, self.lex, w, self.lex.candidates(w, min(4, max(1, len(w) // 2))))
        if not sc:
            return 99.0, None
        top = rank(self.lex, w, sc, self.w["freq"], self.w["sound"], self.w["own"])[0]
        return dict((c, d) for d, c in sc)[top], top

    def split(self, written, penalty):
        """Splits letters written with no spaces into the words most likely meant, allowing for
        misspelt pieces: "thecotinthe" -> the / cot / in / the. Returns piece lengths; [len] if
        one word explains it better than any split (each extra word costs `penalty`)."""
        w = written.lower()
        n = len(w)
        best = [None] * (n + 1); best[0] = (0.0, [])
        for i in range(1, n + 1):
            for j in range(max(0, i - 14), i):
                if best[j] is None:
                    continue
                piece = w[j:i]
                if len(piece) == 1 and piece not in ("a", "i"):
                    continue
                if len(piece) == 2 and self.lex.freq.get(piece, 0) < 5.0:  # only common 2-letter words
                    continue
                sc = best[j][0] + self.best_score(piece)[0] + (penalty if j > 0 else 0)
                if best[i] is None or sc < best[i][0]:
                    best[i] = (sc, best[j][1] + [i - j])
        return best[n][1] if best[n] else [n]


if __name__ == "__main__":
    g = Guesser(sys.argv[1])
    for w in sys.argv[2:]:
        print(w, "->", g.guess(w))

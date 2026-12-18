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


if __name__ == "__main__":
    g = Guesser(sys.argv[1])
    for w in sys.argv[2:]:
        print(w, "->", g.guess(w))

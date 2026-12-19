#!/usr/bin/env python3
"""Lists every fixed line the app speaks that gets a recorded clip.

Reads the Kotlin sources (guides, word lists, Quick Check) and prints TSV: lang, kind, text.
Single letters and aksharas are left out on purpose: they stay on the built-in voice.
Usage: python3 tools/voice/lines.py > tools/voice/lines.tsv
"""
import re, sys, pathlib

ROOT = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/java/com/aksharlens"
src = lambda p: (ROOT / p).read_text(encoding="utf-8")
DEV = re.compile(r"[\u0900-\u097F]")

def lang_of(t): return "hi" if DEV.search(t) else "en"

def strings(block): return re.findall(r'"((?:[^"\\]|\\.)*)"', block)

def section(text, start, end_pat=r"\n\s*\)\s*\n|\n\s*\)\.distinct"):
    i = text.index(start)
    m = re.search(end_pat, text[i:])
    return text[i:i + (m.end() if m else len(text))]

rows = []
def add(lang, kind, t):
    t = t.replace('\\"', '"').strip()
    if t and (lang, t) not in {(r[0], r[2]) for r in rows}:
        rows.append((lang, kind, t))

# Letters (left out).
cur = src("data/progress/Curriculum.kt")
letters = set(strings(section(cur, "val hindiVowels"))) | set(strings(section(cur, "val hindiConsonants")))

# 1. Guides for the child (grown-up guides are never read aloud).
guide = src("ui/guide/GuideContent.kt")
for feat in re.split(r"\n    (?=[A-Z_]+\()", guide)[1:]:
    if "forGrownUps = true" in feat:
        continue
    for en, hi in re.findall(r'Say\("((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\)', feat):
        add("en", "guide", en); add("hi", "guide", hi)

# 2. Words: Quick Check, starter words, sound words, grade words and rhymes.
words = []
qc = src("data/screening/BundledScreeningContent.kt")
for line in qc.splitlines():
    if "item(Lang." in line and "fun item" not in line:
        s = strings(line)
        words += [s[2]] + s[3:]  # spoken prompt + option labels (s[0]=id, s[1]=prompt)
words += strings(section(cur, "val starterWords", r"\n    \)\n"))
for lst in re.findall(r"listOf\(([^)]*)\)", section(cur, "val soundWords", r"\n    \)\n")):
    words += strings(lst)
gw = src("data/progress/GradeWords.kt")
words += strings(section(gw, "val hindi:")) + strings(section(gw, "val english:"))
words += strings(section(gw, "val rhymes", r"\n    \)\n"))
for w in words:
    if re.fullmatch(r"[a-z]{2}-\w+", w): continue
    if w in letters or len(w) < 2: continue
    add(lang_of(w), "word", w)

# 3. Everyday English words (Dolch sight words and common nouns): lessons and the lens often say them.
cw = src("data/progress/CommonWords.kt")
for w in cw.split('"""')[1].split():
    if len(w) >= 2: add("en", "common", w)

# 4. Letters and syllables: English letter names, Hindi vowels and consonants, and every consonant with each
#    matra (barakhadi). Letter Trace, the letter and matra games, and the coloured parts of a word use these.
for l in strings(section(cur, "val englishLetters", r"\n")) or [chr(c) for c in range(ord("a"), ord("z") + 1)]:
    add("en", "letter", l)
vowels = strings(section(cur, "val hindiVowels", r"\n"))
consonants = strings(section(cur, "val hindiConsonants"))
for l in vowels + ["अं", "अः"] + consonants + ["श्र"]:
    add("hi", "letter", l)
MATRAS = ["\u093e", "\u093f", "\u0940", "\u0941", "\u0942", "\u0947", "\u0948", "\u094b", "\u094c", "\u0902"]
for c in consonants:
    for m in MATRAS:
        add("hi", "syllable", c + m)

# 5. Teach Ollie example sentences for the everyday words (TeachWords.EXAMPLES; the longer MORE list stays on the
#    built-in voice to save credits).
teach = src("ui/teach/TeachOllieScreen.kt")
block = teach[teach.index("val EXAMPLES"):teach.index("/** Small, common")]
for w, sentence in re.findall(r'"((?:[^"\\]|\\.)*)" to "((?:[^"\\]|\\.)*)"', block):
    add(lang_of(sentence), "sentence", sentence)

for r in rows: print("\t".join(r))

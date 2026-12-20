# Akshar handwriting reader (standalone prototype)

Reads a child's handwritten Hindi or English words **letter by letter, as written**, and says where
the writing differs from the word the child meant: letters written backwards, b/d-style swaps,
letters in a different order, left out or added, and (Hindi, through PP-OCRv5) matras. It is the
engine for a future "where the writing differed" part of the parent report.

**Now partly in the app.** The app's "Show Ollie my writing" uses the trained letter models (`app/src/main/assets/letters/`) and the PP-OCRv5 English recogniser (`app/src/main/assets/handwriting/ppocr_en_rec.onnx`) through `data/handwriting/HandwritingReader.kt`. This folder is the Python prototype and training code; it runs offline.

## What is in it

| Piece | What it does |
|---|---|
| `model/letters.tflite` (835 KB) | Our letter model: a small CNN, 26 English + 49 Hindi letters, plus a "normal / written backwards / written over" output, fine-tuned on the Zenodo children's letters. `letters_v1_no_zenodo.tflite` is the model before that fine-tune. int8 weights, 0.14 ms per letter on a laptop CPU. Matches the float model on 1,000 of 1,000 test letters. |
| PP-OCRv5 mobile (Apache 2.0) | PaddleOCR's text detector and its Devanagari and English recognisers, about 20 MB together. Not committed; see "Getting the PP-OCRv5 files". |
| `hwocr.py` | Letter splitting (Hindi: lifts the shirorekha first), the readers, and `compare`, which lines up the meant word with what was written and names each difference. |
| `page.py` | Whole photo: finds words with the PP-OCRv5 detector, reads each, pairs them with the meant words, writes the report. |
| `report.py` | The parent report page (Warm Cream, Soft Coral, "This is not a diagnosis"). |
| `train.py`, `prep_data.py` | Training. |
| `make_bench.py`, `bench.py`, `tune.py`, `eval_letters.py` | The dyslexic-style test set and scoring. |
| `prep_zenodo.py`, `eval_zenodo.py`, `trocr_reader.py` | Zenodo children's letters (fine-tune and scoring) and TrOCR for comparison. |

The reader used is `read_word_akshar`: for **English**, PP-OCRv5 places the letters and our model
re-reads each one literally and checks if it is backwards; for **Hindi**, our model alone (it beat
PP-OCRv5 on Hindi handwriting). Each word is marked **sure** when our model and PP-OCRv5, reading
independently, agree on every letter. Sure words go straight into the report; the rest go under
"Please check these words" with Ollie's best guess, like the app's existing grown-up check.

## Results

### Single letters, from writers the model never saw

| Set | Letters | Letter read right | Backwards letter caught | Upright letter called backwards |
|---|---|---|---|---|
| English (EMNIST, unseen writers a–s, held-out t–z) | 17,600 | 93.5% | 96.9% | 2.4% |
| Hindi consonants (DHCD test) | 10,800 | 98.2% | 99.8% | 0.6% |
| Hindi vowels (synthetic, see limits) | 2,340 | 99.1% | 99.8% | 0.2% |

b was read as d on 0.25% of b's; p as q on none.

### Words with dyslexic-style mistakes (held-back half: 200 English + 200 Hindi words)

Words built from real handwritten letters of unseen writers, with mistakes put in: one letter
mirrored, b/d-style swaps (ब/व, भ/म, घ/ध in Hindi), two letters swapped, a letter left out or
written twice; about 45% written just as meant. "Mistake found" = the right kind of mistake was
reported; "false alarm" = a mistake was reported on a word written just as meant.

| Reader | Words read exactly | Mistake found | False alarm | Mistake hidden (read as the meant word) | ms per word |
|---|---|---|---|---|---|
| English: PP-OCRv5 alone | 61% | 77% | 29% | 0.9% | 6 |
| English: our model alone | 51% | 88% | 27% | 0% | 59 |
| **English: Akshar reader (hybrid)** | **65%** | **84%** | **16%** | 0.9% | 129 |
| Hindi: PP-OCRv5 alone | 38% | 61% | 56% | 2.7% | 5 |
| **Hindi: Akshar reader (our model)** | **68%** | **91%** | **22%** | **0%** | 65 |

Backwards (mirrored) letters inside words: PP-OCRv5 never reports them (0%); our model catches
91% in Hindi and 50% in English (English is harder because many letters look the same mirrored).

**Sure words only** (both readers agree): 35% of English and 30% of Hindi words. On those, every
mistake was found (100%) and there were **no false alarms (0%)**, and 98–99% were read exactly.
The other words go to "Please check".

PP-OCRv5 rarely "fixes" a child's mistake into the meant word (it reads characters without a word
list), which is why it was the right existing model to build on. TrOCR, which decodes whole word
pieces, could not be tested yet.

Full numbers: `results_letters.json`, `results_bench.json`.

### A longer training run did not help where it counts

Six more epochs at a lower learning rate (`train.py --resume`) lifted single letters a little
(English 93.7%, Hindi consonants 98.8%) but made English words worse (63.5% read exactly, 18.8%
false alarms, 25% of mirrored letters caught) and Hindi mistake-finding slightly worse (88.8%).
So `model/letters.tflite` stays the 8-epoch model.

## Update 18 Dec: real children's letters (Zenodo) and TrOCR

### Zenodo children's letters

The Zenodo set (record 14852659, CC BY 4.0) cuts into 165,032 letters from Malaysian primary
pupils, labelled normal, reversal or corrected. Scores are on its `val` split, after removing
every val letter that looks the same as a train letter at 8×8 (37,283 letters kept of 52,126;
the set reuses source letters, so 13% of val letters were exact copies of train letters).

| Model | Reversed letters caught | Normal letters called reversed | Normal / reversed / corrected told apart |
|---|---|---|---|
| Before (trained without Zenodo) | 81.8% | 17.7% | 59.9% (it had never seen "corrected") |
| **After fine-tuning on Zenodo train (3 epochs)** | **96.4%** | **9.3%** | **87.4%** |

After fine-tuning, 77% of "corrected" (written over) letters are recognised as such. Letter
reading did not change (English 93.3%, Hindi consonants 98.4%).

On the word test the fine-tuned model is about the same: English 63% read exactly, 84% of mistakes
found, 20% false alarms; Hindi 70.5%, 87%, 23%. Sure words still have no false alarms. Mirrored
letters inside Hindi words are caught less often (74% against 91%), because the model is now
stricter about calling a letter backwards. Since real children's letters are what matter, the
fine-tuned model is now the default.

### TrOCR small handwritten (English only)

Added to the word test (`bench.py ... TROCR_DIR`), int8 ONNX, held-back 200 English words:

| Reader | Words read exactly | Mistake found | False alarm | Mistake hidden | ms per word |
|---|---|---|---|---|---|
| TrOCR small | 50.5% | 74% | 29% | **3.7%** | 334 |
| PP-OCRv5 | 61% | 77% | 29% | 0.9% | 12 |
| Akshar reader | 64.5% | 84% | 18% | 0.9% | 32 |

TrOCR is slower, bigger (63 MB), English only, and the most likely to turn a child's mistake back
into the meant word (it decodes word pieces, not letters). It is not worth adding.

## Update 18 Dec: first real page (a dyslexic child's English paragraph)

rae shared a photo of a real page ("Oakhill is a grat scoll fore peopol that hav dislecsey ...",
9 lines, 41 words, 24 of them misspelt). The page is not in the repo. We transcribed it by
hand (kept in the project files as `real_page1_transcription.json`, not in the repo); a few words are uncertain. Scores against the
letters actually on the page, whole page in reading order:

| Reader | Words read exactly | Character error rate |
|---|---|---|
| **PP-OCRv5 alone, reading whole lines** | **26.8%** | **34.2%** |
| PP-OCRv5 alone, per word box | 22.0% | 34.9% |
| Akshar reader (our model + PP-OCRv5) | 17.1% | 41.1% |
| Our letter model alone | 7.3% | 103% |
| TrOCR small, reading whole lines | 7.3% | 66.4% |

Parsing: 10 lines found for 9 (two crowded lines that interleave were split oddly); 38 word boxes
for 41 words, with several words run together ("lotmorisle", "thinsthet") and a few bits of
neighbouring lines read as words.

Flags: 21 of the 24 misspelt words were flagged (88%), but so were 10 of the 16 words written
correctly (63%), mostly because the letters were misread. Only 3 words were "sure".

What this shows:
- **The synthetic word test overstated real-page accuracy by a lot.** Real children's letters
  touch, lean and vary in size; our letter splitter cuts them wrongly, and our model, trained on
  separate letters, then misreads them (it read most of this child's e's as g). PP-OCRv5, which
  reads whole lines, copes best but still gets only about a quarter of words exactly.
- **TrOCR rewrote the child's spelling** ("grat" became "great", "i hav bin" became "i have been",
  "Oakhill" became "downhill"), which would hide exactly what the report needs to show.
- Two fixes from this page are in: thin pencil letters are thickened to the training stroke width
  before reading (CER 42.5% to 41.1%), and our model no longer overrides PP-OCRv5 or calls a
  letter backwards on letters cut between PP-OCRv5's letter positions.
- Before this can go in front of parents: train on real children's lines (joined letters), and
  fine-tune PP-OCRv5's recogniser on them; collect 30–50 consented pages. Until then every word
  must go through the grown-up check, as the app does today.

## Update 18 Dec (later): English line reader trained on real handwriting, and a meant-word guesser

English only, as asked. Three new pieces, all offline:

1. **Line finder** (`page_lines.py`). Groups ink into lines by chaining blobs left to right and
   cuts each line out with only its own ink, so crowded lines that interleave stay apart.
2. **Line reader** (`line_model.py`, `train_lines.py`, `model/lines.tflite`, 1.4 MB, about 13 ms
   a word on a laptop CPU). A CRNN (CNN + 2 BiLSTM + CTC) that reads a whole line, so it never
   has to cut joined letters apart. Lowercase letters, digits and `.,!?'-`. Trained on:
   - IAM handwriting lines (U. Bern, 3.0 on Zenodo, CC BY-NC 4.0): 6,161 lines from the official
     writer-independent training set. The test set writers are kept apart for scoring.
   - Child-style lines made fresh every epoch from EMNIST training letters: uneven size and
     baseline, touching letters, lean, thin pencil, ruled paper, and typical misspellings.
   Its words come from the spaces it reads, kept only where the paper between them is really
   empty (`page_ctc.py`). It never corrects spelling: there is no dictionary inside it.
3. **Meant-word guesser** (`spell_guess.py`, `train_spell.py`, `model/spell_costs.json`). For free
   writing, where the app doesn't know what the child meant. A noisy-channel speller: a 50,000
   word frequency list (wordfreq) plus edit costs learnt from about 30,000 real misspellings in
   the Birkbeck spelling error corpora (R. Mitton), including the Holbrook corpus of
   schoolchildren's free writing. It runs after the reader, never inside it, and the report shows
   it as "Maybe meant: *great*, or grant / grade", never as fact. `free_report.py` makes the parent
   report for a photo of free writing.

### Results

Line reader on unseen IAM writers: 10.3% character error. On held-out child-style lines: 3.2%.

**rae's real page** (9 lines, 41 words; the transcription is in the project files, not in the repo):

| Reader | Lines found | Word boxes | Words read exactly | Character error |
|---|---|---|---|---|
| **New line reader (`lines.tflite`)** | **9 of 9** | **41 for 41** | **26.8%** | 34.9% |
| PP-OCRv5 alone, whole lines | 9 (with the new finder) | — | 26.8% | **34.2%** |
| Old Akshar reader | 10 for 9 | 38 for 41 | 17.1% | 41.1% |

Flags: 21 of 24 misspelt words flagged, 10 of 16 right words flagged anyway (misreadings).
`results_real_page1_lines.json` has the details. One page is a small sample: one word is 2.4 points.

**Dyslexic-style test words** (held-back half, 200 English words; letters never seen in training):

| Reader | Words read exactly | Char error | Mistakes found | False alarms | Sure words |
|---|---|---|---|---|---|
| **New line reader** | **69.5%** | **10.6%** | **88%** | 20% | 51% of words: 98% found, 6% false alarms |
| Akshar (v3) | 63% | 15% | 84% | 20% | 30–35% |
| PP-OCRv5 | 61% | 15.8% | 77% | 29% | — |

The line reader does not yet catch a single mirrored letter inside a word (0 of 8 "mirror" words):
the mirror check needs our letter splitter to agree on the letter count, which it rarely does.
Swapped letters inside words (b/d, p/q) are caught 97% of the time, because they change the letters.

**Meant-word guesser**, scored on Holbrook children's mistakes whose meant words were never used in
training (442 mistakes):

| | First guess right | Meant word in top 3 | Right words left alone |
|---|---|---|---|
| **Trained** | **36%** | **60%** | **100%** |
| Same guesser, untrained (all edits cost the same) | 28% | 49% | — |

On rae's page, from the true letters: 12 of 24 misspelt words guessed right first time, 16 in the
top 3, and 14 of 15 right words left alone (it changed the name "Oakhill" to "oakville"). End to end
from the photo (reader, then guesser): 11 of 39 words get the right meant word, 15 in the top 3.
Real-word slips ("bin" for "been", "sad" kept) need the words around them, which it doesn't use yet.

### What this means

Parsing is now right on this page (every line and the right number of words). Reading the letters
is the limit: about a third of letters on a real child's page are still misread, so most words go to
"Please check these words". Next: real children's lines to train on (consented pages, 30–50),
fine-tuning on them, and the words around each word for the guesser.

## Update 18 Dec (afternoon): on par with PP-OCRv5, backwards letters, two more real pages

rae shared two more real pages ("My weekend" on ruled notebook paper, and a hard "cat in the hat"
page written mostly without spaces). With the first page that makes three; they are used only for
testing. The truth for each was typed by hand from the photo (kept in the project files).

What changed (each kept only if no page and no test score got worse):
- **Line finder** removes ruled lines (straight, sloping, and margin rules broken by letters) and
  joins words spaced far apart. "My weekend": 10 of 10 lines (was 16); cat page 9 for 8 (was 12).
- **Reading each line 5 ways** (lean left/right, thicker/thinner) and averaging: IAM CER 8.5% to 7.9%.
- **Vote with PP-OCRv5, line by line**: the reader that is more confident on a line leads (PP-OCRv5
  only if it read most of the line), the other corrects it letter by letter. Settings were tuned
  leaving one real page out at a time, plus the dev half of the test words.
- A space read with confidence is kept even where the gap on paper is small.
- **Backwards letters**: a second line model (`model/lines_mirror.tflite`) was trained to write a
  mirror mark after a letter drawn backwards (c e f g j k r s z; b/d and p/q are read as the other
  letter). It is used only to spot backwards letters; the main model still reads the letters.
  On child-style lines from unseen writers: 87% of backwards letters caught, 0.1% false marks.
- Tried and dropped: splitting run-together words with a word list (cost the first page a word);
  using the mirror model as the reader, or averaging both models (each made a page or the test
  words worse).

Scoreboard (`scoreboard.py`, `results_scoreboard.json`): same lines for every reader, words read
exactly / character error, against the letters actually written.

| Reader | First page | My weekend | Cat (large) | Cat (small) | Test words (200) |
|---|---|---|---|---|---|
| **Akshar** | **41.5% / 23.3%** | **68.8% / 11.0%** | **21.6%** / 34.4% | **21.6% / 30.4%** | **75.0% / 8.8%** |
| PP-OCRv5 mobile | 39.0% / 23.3% | 64.6% / 13.6% | **21.6% / 32.0%** | **21.6% / 30.4%** | 61% / 15.8% |
| TrOCR small | 22.0% / 39.0% | 56.2% / 22.7% | 16.2% / 52.0% | 29.7% / 42.4% | 50.5% / — |

Test words: mistakes found 94% (PP-OCRv5 77%), false alarms 18% (PP-OCRv5 29%), backwards letters
inside a word found 4 of 8 (PP-OCRv5 and TrOCR: 0). The cat page is still a little behind
PP-OCRv5 on letters (34.4% vs 32.0% on the large photo): big capitals, words written over the
ruled line, and almost no spaces. (An earlier version of this table gave the weekend page 70.8%:
the scoreboard was not passing the page's letter height to our reader as page reading does.)

Later the same afternoon:
- **Run-together words** are split with the meant-word guesser when the pieces explain the letters
  much better than one word (`SPLIT_PENALTY`): cat page +2 words, nothing else changed. Kept.
- **Phone speed**: about 12 ms per read of a line for each line model and 47 ms for PP-OCRv5 on one
  laptop core, so about 170 ms a line with 5 readings of each model, about 2 s for a 10-line page.
  Models: `lines.tflite` 1.4 MB, `lines_mirror.tflite` 1.4 MB, PP-OCRv5 rec 7.7 MB.
- Tried and dropped (a score got worse): counting letters both readers agree on as surer (1 more
  confident false alarm on the test words); a line model retrained with mixed capitals and lines
  written over the rule (test words 75.5%, but the first page lost 2 words and the small cat photo 4).
- Tried and dropped, evening round: PP-OCRv5 reading each line 5 ways too (weekend 75.0%, but the
  small cat photo fell from 21.6% to 10.8%); the line model fine-tuned 6 more epochs with more IAM
  weight (cat close-up 32.4% and test words 75.5%, but the first page lost a word and the cat photos'
  letter error went up); that model averaged with the current one (first page 43.9% / 19.9% letter
  error, but the weekend page lost 2 words and test words fell to 73.0%).
- For comparison, HTR-ConvText (a 66M-parameter research reader trained on IAM, `htrconv_reader.py`)
  scores page1 48.8% / 19.2%, weekend 68.8% / 15.6%, cat 10.8% on both photos, test words 20%. Ours
  is level or ahead everywhere except page1, where it is 3 words behind.

## Update 19 Dec (evening): scoring what the phone does, and a paper finder that follows shadows

`app_reader.py` reads a photo the way the app's `HandwritingReader` does (as taken plus the
cleaned pages, most confident reading kept); `page_prep.py` is a line-for-line twin of the app's
`PagePrep.kt`. `score_pack.py` scores it on folders of photos with truth files.

Test pack (`testpack/`): 12 dictation sheets with planned misspellings (`sheets_src.txt`, 241 words,
54 misspelt; printed for the team as a PDF in the project files) and `make_pages.py`, which writes
them in handwriting fonts with a child's wobble and "photographs" them (slope, curve, desk,
perspective, shadow, blur, JPEG). 20 fonts are "dev" (for tuning), 10 are "test" (for reporting).
Made-up pages are easier than real children's pages (75% vs 22-69% before), so these numbers show
direction, not the real-page level.

Two fixes, both in the app too:
- **Paper finder that follows shadows** (`PagePrep.prepare2`): grows from the brightest part of the
  sheet across gentle changes only. The first finder used one brightness cut-off, so a shadow across
  the page cut the shadowed half away, and a sheet filling the photo got half of it painted over.
  The app now reads three pages (as taken, first clean-up, second) and keeps the most confident.
- **Margin rules** that lean once the page is turned level are removed (long, nearly upright lines).

| 48 test pages (unseen fonts) | Before | After |
|---|---|---|
| Words read exactly as written | 80.0% | **88.5%** |
| ... on hard photos (shadow, slope, desk) | 71.7% | **83.1%** |
| Letter error | 14.3% | **6.0%** |
| Misspellings kept as written | 69.3% | **78.3%** |
| Misspellings hidden (read as the right word) | 0.9% | 0.5% |
| Correct words read correctly | 83.0% | **91.4%** |

11 pages better, 1 page one word worse (the most-confident pick chose the wrong page; the best of
the three readings would have scored 86.7% on dev vs 85.7% picked). Dev pages: 76.9% to 85.7%.
The zoo photo stays at 7 of 10. Real children's pages are not in this session; the team's
dictation-sheet photos (Developer mode › Writing reader check) are the next check.
## Update 19 Dec: the reader stops inventing words

rae photographed a short page ("I liek goeng to tha zoo. My mathar likez c?anby") with the phone,
and the app came back with words that are not there ("zuc", "viker", "ifiaribiy"). That APK was
built before the photo clean-up (crop to the paper, flatten the light, level the lines: PagePrep,
PR 30) was merged. With it, today's reader reads the photo as "i liek goeng to tha zoo / my mathar
liker clanby" (8 of 10 words exactly, none invented).

What was still inventing words: shadows, the paper's edge, the desk and stray pen marks, read as
short words ("i i n", "cyai ismmt"). New in both readers (`noise_gate` in `page_ctc.py`,
`NoiseGate.kt` in the app), run on every page reading:
- a line whose darkest ink is much fainter than the page's writing (lighter than ink + 0.5 x
  (paper - ink), where ink is the median over lines with two or more words) is not writing;
- a line holding one short word (at most 2 letters) that the reader is unsure of is a stray mark.

Whole-photo check (`eval_e2e.py`, reads like the app: photo as taken and cleaned, best kept). Pages:
the zoo photo, first page, weekend, both cat photos, each also photographed crooked on a dark desk
(3 seeds); the zoo photo also with a shadow, blur, perspective, low contrast, small, JPEG:

| | Invented words, zoo photo copies (8) | Words exact (mean, real pages x 4) | Letter error | Invented words (real pages) |
|---|---|---|---|---|
| Before | 10 | 40.8% | 24.1% | 29 |
| **With the gate** | **1** | **40.8%** | **24.0%** | **27** |

No real page lost a word. (The real pages' "invented" count is mostly words read in two pieces, such
as "sat urday", and the typed heading on the cat page; it is not the gate's target.)

### Fine-tuning on child-style print: tried, not shipped

The training sets (IAM, the Zenodo children's letters, EMNIST) could not be downloaded in the
session that did this, so the line model was fine-tuned on child-style print lines drawn from 36
handwriting fonts (Google Fonts, OFL/Apache; `font_lines.py`: one font per line, letters wobbled
and resized, uneven baseline and spacing, capitals, z written like 2, misspellings, stray marks,
soft photos). The shipped `.keras` file is not in the repo, so `finetune_recover.py` rebuilds a
trainable model from `lines.tflite` (re-exported, it reads every page exactly as the shipped model).
`finetune_fonts.py` trains with L2-SP towards the starting weights.

On 6 held-out fonts, letter error fell from 8.4% to 3.8%, and on the real pages it fell too (first
page 23.3% to 21.9%, weekend 13.1% to 11.5%, cat 32.8% to 27.8%). But every run and every blend
with the original lost whole words on some page (small cat photo 20.9% to 15-19% in all of them,
zoo 81% to 76-80%, first page 45.7% to 42-43% in some), so by the rule that nothing may get worse, `lines.tflite` is
unchanged. Next: fine-tune with IAM lines replayed (and the Zenodo children's letters as child
lines), which needs zenodo.org; then re-score with `eval_e2e.py`.

## Limits (read these before trusting the numbers)

- **No real dyslexic children's words yet.** The test words are real handwriting by unseen adults
  and students (EMNIST, DHCD), put together into words with typical dyslexic mistakes. That shows
  whether the reader keeps the mistakes, but children's pages will be messier.
- **Zenodo letters are real, but its lines are made up**, and its train and val splits share source
  letters (handled as described above). Its letters are Latin only.
- **The two Mendeley datasets** (children's letters labelled dyslexic / not; dysgraphia samples)
  sit behind a browser check and need a manual download.
- **Hindi vowels** were trained and tested only on synthetic handwriting (Akshar's own trace
  strokes and font, wobbled). No open handwritten Hindi vowel set was reachable.
- **Hindi matras** are read only by PP-OCRv5; our model reads base letters. The Hindi test words have
  no matras, so matra mistakes are not scored yet.
- Letter splitting is the main source of false alarms (two letters touching, a letter in pieces).
- The demo pages in `demo/` are test words laid out on a page, not photos.

## Getting the PP-OCRv5 files

From PaddleOCR's PP-OCRv5 release (Apache 2.0), via
`github.com/PT-Perkasa-Pilar-Utama/ppu-paddle-ocr-models` (git LFS):

```
d7fe3ea7…c7924  detection/PP-OCRv5_mobile_det_infer.onnx
932e2d53…1f3ce  recognition/multi/devanagari/v5/devanagari_PP-OCRv5_mobile_rec_infer.onnx
1081b104…124bf  recognition/multi/en/v5/en_PP-OCRv5_mobile_rec_infer.onnx
4bfb5fc5…46cfe  recognition/multi/devanagari/v5/ppocrv5_devanagari_dict.txt (starts with an empty line; the reader drops it)
c60d46e9…1a0a1b recognition/multi/en/v5/ppocrv5_en_dict.txt
```

Put them in `model/ppocr/`.

## Reproduce

```bash
pip install tensorflow-cpu opencv-python-headless onnxruntime pillow numpy
python prep_data.py EMNIST_DIR DHCD_DIR TRACE_JSON_DIR app/src/main/res/font letters.npz
python train.py letters.npz out/ --epochs 8          # about 30 min on 4 CPU cores
python export.py out/ letters.npz
python eval_letters.py out/letters.keras letters.npz
python make_bench.py EMNIST_DIR DHCD_DIR bench/ 400
python bench.py bench/ out/letters.keras model/ppocr bench_out.json
python page.py photo.png "dog bed sun" --script en --out report.html
```

`EMNIST_DIR` holds `train.csv` and `test.csv` (EMNIST letters as CSV; the copy used has a test file
that stops at "s", so t–z are tested on 400 held-out training letters each). `DHCD_DIR` is the UCI
Devanagari Handwritten Character Dataset (`Train/`, `Test/`). `TRACE_JSON_DIR` is `json/` from
`letter-tracing/hindi-letter-tracing-fixed.zip`.

## Licences and credits

- EMNIST: Cohen et al. 2017, from NIST Special Database 19 (public domain US government data).
- DHCD: Acharya, Pant and Gyawali 2015, UCI, CC BY 4.0.
- PaddleOCR PP-OCRv5: Apache 2.0.
- IAM Handwriting Database 3.0 (Marti and Bunke, U. Bern), CC BY-NC 4.0: the line reader's weights
  are derived from it, so they are for non-commercial use unless retrained without IAM.
- Birkbeck spelling error corpora (R. Mitton), free for research; wordfreq (Apache 2.0 code,
  CC BY-SA 4.0 data) for the word list.
- Our letter model's weights are derived from the above.

## Next steps

1. ~~Zenodo and TrOCR~~ done 18 Dec.
2. Collect 30–50 real children's pages (with consent) and score on them.
3. Hindi words with matras in the test set.
4. Port to the app: the TFLite model and Kotlin versions of `segment` and `compare`, behind the
   existing grown-up check in Show Ollie my writing.

## Update 19 Dec (late): page marks

`page_lines.remove_page_marks` (env `MARKS=1`, default; Kotlin `PageMarks`) takes out dotted/dashed
rules, tick boxes, paper edges and long flat rule pieces before lines are found.
`page_prep.prepare2` deskews on word-sized ink when it disagrees with all ink by more than 5°.

| Set (offline, phone pipeline) | before | after |
|---|---|---|
| Nandini's 13 real sheets (notebook, dotted rules, tick boxes) | 37.6% | 54.8% |
| Prabhat's 12 real sheets | 68.5% | 70.5% |
| 48 practice pages, unseen fonts | 88.5% | 89.2% |
| Zoo photo | 7/10 | 7/10 |

## Update 20 Dec: flat-page perspective

`page_prep.paper_quad` / `flatten_quad` (env `PERSP=1`, Kotlin `PagePrep.paperQuad`): when the grown
paper is a clean quadrilateral (fills ≥92% of its 4-corner shape, no corner within 1% of the photo
edge, ≥3° off square or ≥4% side difference) the page is warped to a rectangle. Practice pages
89.2% → 90.4% (hard 84.6% → 86.7%). Nandini 54.8% and Prabhat 70.5% unchanged: their photos never
show all four corners. `page_lines.level_line` (env `LINELEVEL=1`, off) shears each line level on
its own; it lost 1-2 points on the real sheets, so it stays off.

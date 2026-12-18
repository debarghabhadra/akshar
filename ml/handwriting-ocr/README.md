# Akshar handwriting reader (standalone prototype)

Reads a child's handwritten Hindi or English words **letter by letter, as written**, and says where
the writing differs from the word the child meant: letters written backwards, b/d-style swaps,
letters in a different order, left out or added, and (Hindi, through PP-OCRv5) matras. It is the
engine for a future "where the writing differed" part of the parent report.

**Not in the app yet.** Nothing under `app/` changed. Everything here is Python and runs offline.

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
9 lines, 41 words, 24 of them misspelt). The page is not in the repo. Claude transcribed it by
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
- Our letter model's weights are derived from the above.

## Next steps

1. ~~Zenodo and TrOCR~~ done 18 Dec.
2. Collect 30–50 real children's pages (with consent) and score on them.
3. Hindi words with matras in the test set.
4. Port to the app: the TFLite model and Kotlin versions of `segment` and `compare`, behind the
   existing grown-up check in Show Ollie my writing.

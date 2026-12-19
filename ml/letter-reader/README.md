# Letter reader (Write what you hear)

Trains the on-device letter readers bundled in `app/src/main/assets/letters/`. Everything runs
offline on the phone; these scripts only run on a computer.

| Model | Input | Output | Data |
| --- | --- | --- | --- |
| `letter_picture.tflite` | 28x28 box picture (`LetterRaster.kt` = `render.py`) | a..z + not a letter | EMNIST byclass letters (case merged) + finger-style synthetic letters from the stroke guides + scribbles |
| `letter_path.tflite` | 64 path points + ln(w/h) (`LetterPoints.kt` = `points.py`) | a..z + not a letter | EMNIST skeletons + the same synthetic letters |
| `hindi_akshara.tflite` | 28x28 box picture | base letter (50 + not a letter) and matra (11) | UCI Devanagari Handwritten Character Dataset, with matras from the Letter Trace strokes drawn on, + synthetic aksharas from `assets/trace/letters.json` |

Steps (Python 3 with tensorflow-cpu, numpy, pillow, scipy, scikit-image):

1. Put EMNIST (`gzip.zip` from biometrics.nist.gov, unzipped) in `data/emnist/gzip/` and the
   Devanagari set (archive.ics.uci.edu dataset 389) in `data/dhcd/`. Make `work/`.
2. `python load.py` (EMNIST letters), `python synth.py 1500`, `python prep_points.py`, `python hindi_prep.py`.
3. `python train_cnn.py 6`, `python train_path.py 8`, `python train_hindi.py 10`.
4. `python eval_emnist.py 20000` and `python analyse.py` for the numbers; `python convert.py` writes the .tflite files.

`app/src/test/resources/letters/parity.txt` checks that the Kotlin drawing and points match these scripts.
Decision rules (when the meant letter counts) live in `LetterDecision.kt` and `HindiAkshara`, mirrored in `evaluate.py`.

# Fine-tuning the line reader on Colab

Open `train_line_reader.ipynb` in Colab (File › Upload notebook, or open it from GitHub), pick a
T4 GPU runtime and run the cells in order. Everything it needs is described in its first cell.

What it trains: the shipped `lines.tflite`, rebuilt as a trainable model (`finetune_recover.py`,
from rae's PR 36), trained 4 more epochs at a low learning rate on IAM lines (replayed), EMNIST
child-style lines and handwriting-font child-style lines (`line_data.font_line`, 20 "dev" fonts;
the 10 "test" fonts are never trained on). `--no-mirror` keeps the main reader's 44 outputs, so
the app needs no other change.

Why IAM is replayed this time: a fine-tune on font lines alone (19 Dec, PR 36's README) cut letter
error on held-out fonts from 8.4% to 3.8% but lost whole words on some real pages, so it was not
shipped.

Gate before it goes in the app (Claude runs this when you send `lines_v2.tflite`):
1. Made-up test pages (`score_pack.py`, test fonts): better than the current reader.
2. Every real page we have (the zoo photo, rae's pages, the team's dictation-sheet photos): no
   page loses a word.
3. On the phone: Developer mode › Writing reader check on the same photos agrees.

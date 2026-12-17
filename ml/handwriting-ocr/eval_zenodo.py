"""Scores the written-backwards head on the Zenodo children's letters (prep_zenodo.py output).
usage: python eval_zenodo.py MODEL zenodo.npz"""
import json, sys
import numpy as np
from hwocr import LetterModel
m = LetterModel(sys.argv[1]); z = np.load(sys.argv[2])
X, f = z["val_X"], z["val_form"]
_, fp = m.predict(X)
pred = fp.argmax(1)
cm = np.zeros((3, 3), int)
for a, b in zip(f, pred):
    cm[a, b] += 1
rev = f == 1
out = {"n": int(len(f)), "accuracy_3way": round(float(np.mean(pred == f)), 4),
       "reversal_recall": round(float(np.mean(pred[rev] == 1)), 4) if rev.any() else None,
       "reversal_precision": round(float(np.mean(f[pred == 1] == 1)), 4) if (pred == 1).any() else None,
       "confusion_rows_true_normal_reversal_corrected": cm.tolist()}
print(json.dumps(out, indent=1))

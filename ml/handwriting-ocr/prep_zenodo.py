"""Turns the Zenodo Synthetic Dyslexia Handwriting Dataset (record 14852659, CC BY 4.0, YOLO format)
into letter crops labelled normal / reversed / corrected, for train.py (fine-tuning the
written-backwards head) and eval_zenodo.py.

The images are lines of children's letters, light ink on black; boxes are YOLO
(class cx cy w h, relative). Class names come from the dataset's data.yaml
(Normal, Reversal, Corrected).
usage: python prep_zenodo.py EXTRACTED_DIR OUT.npz
"""
import glob, os, re, sys
import numpy as np
import cv2
from hwocr_common import normalise

root, out = sys.argv[1:3]
yaml = (glob.glob(os.path.join(root, "**", "data.yaml"), recursive=True) + glob.glob(os.path.join(root, "**", "*.yaml"), recursive=True))[0]
names = re.findall(r"names:\s*\[(.*?)\]", open(yaml).read(), re.S)
names = [n.strip(" '\"\n") for n in names[0].split(",")] if names else re.findall(r"^\s*\d+:\s*(\S+)", open(yaml).read(), re.M)
FORM = {"normal": 0, "reversal": 1, "reversed": 1, "corrected": 2}
cls_form = [FORM[n.lower()] for n in names]
print("classes", names)
res = {}
for split in ("train", "val", "test"):
    imgs = sorted(glob.glob(os.path.join(root, "**", "images", split, "*.*"), recursive=True))
    X, F = [], []
    for p in imgs:
        lab = re.sub(r"[/\\]images[/\\]", os.sep + "labels" + os.sep, p).rsplit(".", 1)[0] + ".txt"
        if not os.path.exists(lab):
            continue
        im = cv2.imread(p, cv2.IMREAD_GRAYSCALE)
        H, W = im.shape
        bright = im.mean() < 128  # light letters on a dark background
        for line in open(lab):
            v = line.split()
            if len(v) < 5:
                continue
            c, cx, cy, w, h = int(v[0]), *map(float, v[1:5])
            x0, x1 = int((cx - w / 2) * W), int((cx + w / 2) * W)
            y0, y1 = int((cy - h / 2) * H), int((cy + h / 2) * H)
            crop = im[max(0, y0):y1, max(0, x0):x1]
            if crop.size == 0:
                continue
            n = normalise(crop, ink_bright=bright)
            if n is not None:
                X.append(n); F.append(cls_form[c])
    if X:
        res[split] = (np.array(X), np.array(F))
        print(split, len(X), np.bincount(F, minlength=3))
if "val" not in res and "test" in res:
    res["val"] = res.pop("test")
np.savez_compressed(out, **{f"{k}_X": v[0] for k, v in res.items()}, **{f"{k}_form": v[1] for k, v in res.items()})

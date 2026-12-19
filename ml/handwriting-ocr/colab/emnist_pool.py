"""Builds the small letters.npz that train_lines.py's LetterPool needs (EMNIST letters, training
part only) straight from NIST's EMNIST download, so Colab doesn't need the full letter-model data.

  python colab/emnist_pool.py gzip.zip letters_pool.npz
gzip.zip: https://biometrics.nist.gov/cs_links/EMNIST/gzip.zip (about 560 MB)
"""
import gzip, os, sys, zipfile
import numpy as np
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
from hwocr_common import INDEX, ENGLISH, normalise


def idx(z, name):
    raw = gzip.decompress(z.read(name))
    if name.endswith("labels-idx1-ubyte.gz"):
        return np.frombuffer(raw, np.uint8, offset=8)
    n, r, c = np.frombuffer(raw, ">i4", 3, 4)
    return np.frombuffer(raw, np.uint8, offset=16).reshape(n, r, c)


def main():
    src, out = sys.argv[1:3]
    z = zipfile.ZipFile(src)
    names = {os.path.basename(n): n for n in z.namelist()}
    imgs = idx(z, names["emnist-letters-train-images-idx3-ubyte.gz"]).transpose(0, 2, 1)  # EMNIST is stored transposed
    labels = idx(z, names["emnist-letters-train-labels-idx1-ubyte.gz"]).astype(int) - 1
    X, Y = [], []
    for im, l in zip(imgs, labels):
        n = normalise(im)
        if n is not None:
            X.append(n); Y.append(INDEX["en:" + ENGLISH[l]])
    np.savez_compressed(out, emnist_train_X=np.array(X), emnist_train_y=np.array(Y))
    print(len(X), "letters ->", out)


if __name__ == "__main__":
    main()

"""Trains the letter model: one small CNN, two outputs.

  char: which letter (26 English + 49 Hindi), read literally (no word guessing).
  form: normal / reversed (mirror-written) / corrected (written over).

"reversed" is learned two ways: by mirroring letters whose mirror is not itself or another letter
(see NO_MIRROR), and, when given, from the Zenodo children's letters labelled Normal / Reversal /
Corrected. Images are never flipped otherwise (a flip turns b into d).

usage: python train.py letters.npz OUT_DIR [zenodo_letters.npz] [--epochs N]
"""
import argparse, json, os, time
import numpy as np
import cv2
import tensorflow as tf
from hwocr_common import CLASSES, INDEX, NO_MIRROR, FORMS, SIZE, emnist_holdout_mask

rng = np.random.default_rng(1)
MIRRORABLE = np.array([c not in NO_MIRROR for c in CLASSES])


def augment(X):
    out = np.empty_like(X)
    for i, im in enumerate(X):
        ang = rng.uniform(-10, 10); sc = rng.uniform(0.85, 1.1)
        M = cv2.getRotationMatrix2D((SIZE / 2, SIZE / 2), ang, sc)
        M[0, 1] += rng.uniform(-0.2, 0.2)
        M[0, 2] += rng.uniform(-2, 2); M[1, 2] += rng.uniform(-2, 2)
        a = cv2.warpAffine(im, M, (SIZE, SIZE))
        r = rng.random()
        if r < 0.15:
            a = cv2.dilate(a, np.ones((2, 2), np.uint8))
        elif r < 0.25:
            a = cv2.erode(a, np.ones((2, 2), np.uint8))
        out[i] = a
    return out


def model(n_char):
    inp = tf.keras.Input((SIZE, SIZE, 1))
    x = tf.keras.layers.Rescaling(1 / 255.0)(inp)
    for f in (32, 64, 128):
        x = tf.keras.layers.Conv2D(f, 3, padding="same", use_bias=False)(x)
        x = tf.keras.layers.BatchNormalization()(x)
        x = tf.keras.layers.ReLU()(x)
        x = tf.keras.layers.Conv2D(f, 3, padding="same", use_bias=False)(x)
        x = tf.keras.layers.BatchNormalization()(x)
        x = tf.keras.layers.ReLU()(x)
        x = tf.keras.layers.MaxPool2D()(x)
    x = tf.keras.layers.Flatten()(x)
    x = tf.keras.layers.Dropout(0.3)(x)
    x = tf.keras.layers.Dense(256, activation="relu")(x)
    x = tf.keras.layers.Dropout(0.3)(x)
    char = tf.keras.layers.Dense(n_char, activation="softmax", name="char")(x)
    form = tf.keras.layers.Dense(len(FORMS), activation="softmax", name="form")(x)
    return tf.keras.Model(inp, [char, form])


def epoch_arrays(X, y, form, zen):
    Xa = augment(X)
    f = form.copy()
    # Mirror a quarter of the mirrorable letters and call them reversed.
    flip = (rng.random(len(y)) < 0.25) & MIRRORABLE[y] & (f == 0)
    Xa[flip] = Xa[flip][:, :, ::-1]
    f[flip] = 1
    cw = np.ones(len(y), np.float32)
    fw = np.where(MIRRORABLE[y], 1.0, 0.0).astype(np.float32)  # symmetric letters say nothing about form
    if zen is not None:
        zX, zf = zen
        Xa = np.concatenate([Xa, augment(zX)]); y = np.concatenate([y, np.zeros(len(zf), int)])
        f = np.concatenate([f, zf]); cw = np.concatenate([cw, np.zeros(len(zf), np.float32)])
        fw = np.concatenate([fw, np.full(len(zf), 2.0, np.float32)])  # real children's letters count double
    return Xa[..., None], y, f, cw, fw


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("data"); ap.add_argument("out"); ap.add_argument("zenodo", nargs="?")
    ap.add_argument("--epochs", type=int, default=12)
    ap.add_argument("--resume", help="continue from this .keras model at a lower learning rate")
    a = ap.parse_args()
    d = np.load(a.data)
    keep = ~emnist_holdout_mask(d["emnist_train_y"])
    X = np.concatenate([d["emnist_train_X"][keep], d["dhcd_train_X"], d["synth_train_X"]])
    y = np.concatenate([d["emnist_train_y"][keep], d["dhcd_train_y"], d["synth_train_y"]])
    form = np.zeros(len(y), int)
    zen = zen_val = None
    if a.zenodo:
        z = np.load(a.zenodo)
        zen = (z["train_X"], z["train_form"])
        zen_val = (z["val_X"], z["val_form"])
    m = tf.keras.models.load_model(a.resume) if a.resume else model(len(CLASSES))
    if not a.resume:
      m.compile(optimizer=tf.keras.optimizers.Adam(1e-3),
              loss=["sparse_categorical_crossentropy", "sparse_categorical_crossentropy"],
              loss_weights=[1.0, 0.5],
              weighted_metrics=[["accuracy"], ["accuracy"]])
    sched = (lambda e: 2.5e-4 * (0.5 ** (e // 3))) if a.resume else (lambda e: 1e-3 * (0.5 ** (e // 4)))
    os.makedirs(a.out, exist_ok=True)
    for e in range(a.epochs):
        t = time.time()
        m.optimizer.learning_rate.assign(sched(e))
        Xa, ya, fa, cw, fw = epoch_arrays(X, y, form, zen)
        p = rng.permutation(len(ya))
        h = m.fit(Xa[p], (ya[p], fa[p]), sample_weight=(cw[p], fw[p]),
                  batch_size=256, epochs=1, verbose=0)
        print(f"epoch {e + 1}/{a.epochs} {time.time() - t:.0f}s " + " ".join(f"{k}={v[-1]:.4f}" for k, v in h.history.items()), flush=True)
        m.save(os.path.join(a.out, "letters.keras"))
    json.dump({"classes": CLASSES, "forms": FORMS, "size": SIZE}, open(os.path.join(a.out, "labels.json"), "w"), ensure_ascii=False, indent=1)


if __name__ == "__main__":
    main()

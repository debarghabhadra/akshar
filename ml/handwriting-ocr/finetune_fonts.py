"""Fine-tunes the line reader (recovered with finetune_recover.py) on child-style print lines
from handwriting fonts (font_lines.py). L2-SP keeps the weights near the starting model, since IAM
could not be replayed in the session that wrote this. Tried 19 Dec; not shipped (README).
usage: python finetune_fonts.py START.keras OUT_DIR [--epochs 4 --n 8000 --lr 1e-4 --l2sp 1e-3]"""
import argparse, json, os, sys, time
import numpy as np, tensorflow as tf, cv2
from line_model import prep_line, decode, LW
from line_data import CH2I
from hwocr import align
from font_lines import FontPool, font_line
from train_lines import augment_line

ap = argparse.ArgumentParser()
ap.add_argument("init"); ap.add_argument("out")
ap.add_argument("--epochs", type=int, default=3); ap.add_argument("--n", type=int, default=8000)
ap.add_argument("--lr", type=float, default=1e-4); ap.add_argument("--l2sp", type=float, default=1e-3)
ap.add_argument("--freeze_cnn", type=int, default=0)
ap.add_argument("--caps_word", type=float, default=0.0); ap.add_argument("--lowres", type=float, default=0.0)
a = ap.parse_args()
rng = np.random.default_rng(7)
import font_lines; font_lines.CAPS_WORD_P = a.caps_word; font_lines.LOWRES_P = a.lowres
tr, va = FontPool(False), FontPool(True)
val = [font_line(va, np.random.default_rng(99 + i)) for i in range(300)]
model = tf.keras.models.load_model(a.init, compile=False)
n_cls = model.output_shape[-1]
def enc(t): return [CH2I[c] for c in t if c in CH2I and CH2I[c] < n_cls]
convs = [l for l in model.layers if isinstance(l, tf.keras.layers.Conv2D)]
for l in convs[:a.freeze_cnn]: l.trainable = False
tv = model.trainable_variables
anc = {v.path if hasattr(v, "path") else v.name: tf.constant(v.numpy()) for v in model.weights}
opt = tf.keras.optimizers.Adam(a.lr)

def cer(items):
    tot = err = 0
    for s in range(0, len(items), 50):
        ch = items[s:s + 50]
        X = np.stack([prep_line(i)[0] for i, _ in ch]); W = [prep_line(i)[1] for i, _ in ch]
        out = decode(model(X, training=False), W)
        for (img, t), (p, _) in zip(ch, out):
            tot += len(t); err += sum(op[0] != "same" for op in align(list(t), list(p)))
    return err / max(1, tot)

@tf.function(reduce_retracing=True)
def step(x, labels, label_len, logit_len):
    with tf.GradientTape() as tape:
        lg = model(x, training=True)
        loss = tf.reduce_mean(tf.nn.ctc_loss(labels, lg, label_len, logit_len, logits_time_major=False, blank_index=0))
        reg = tf.add_n([tf.reduce_sum(tf.square(v - anc[v.path if hasattr(v, "path") else v.name])) for v in tv])
        total = loss + a.l2sp * reg
    g = tape.gradient(total, tv); g, _ = tf.clip_by_global_norm(g, 5.0)
    opt.apply_gradients(zip(g, tv)); return loss

print("start val cer", round(cer(val), 4), flush=True)
os.makedirs(a.out, exist_ok=True)
for e in range(a.epochs):
    t0 = time.time(); opt.learning_rate.assign(a.lr * (1.0, 0.5, 0.25, 0.1, 0.1)[min(e, 4)])
    items = [font_line(tr, rng) for _ in range(a.n)]
    idx = rng.permutation(len(items)); losses = []
    for s in range(0, len(idx), 32):
        X, Y, Wd = [], [], []
        for i in idx[s:s + 32]:
            img, t = items[i]
            x, w = prep_line(augment_line(img))
            y = enc(t)
            if not y or len(y) > w // 4 - 2: continue
            X.append(x); Y.append(y)
        if not X: continue
        L = max(len(y) for y in Y); lab = np.zeros((len(Y), L), np.int32)
        for i, y in enumerate(Y): lab[i, :len(y)] = y
        losses.append(float(step(tf.constant(np.stack(X)), tf.constant(lab), tf.constant([len(y) for y in Y], tf.int32), tf.constant([LW // 4] * len(Y), tf.int32))))
    print(json.dumps({"epoch": e + 1, "loss": round(float(np.mean(losses)), 3), "val_cer": round(cer(val), 4), "secs": int(time.time() - t0)}), flush=True)
    model.save(os.path.join(a.out, f"e{e+1}.keras"))

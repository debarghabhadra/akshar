"""Trains the English line reader on IAM lines and child-style lines.
usage: python train_lines.py letters.npz OUT_DIR [IAM_LINES_TAR IAM_ASCII_TAR SPLIT_ZIP] [--epochs N] [--child N]
       [--fonts FONT_DIR --font-lines N]   adds lines in handwriting fonts (dev fonts only; see colab/README.md)"""
import argparse, json, os, time, zipfile
import numpy as np
import cv2
import tensorflow as tf
from line_data import LetterPool, child_line, iam_lines, CH2I, CHARSET
from line_model import build, prep_line, decode, LW
from hwocr import align

rng = np.random.default_rng(3)


def augment_line(img):
    h, w = img.shape
    sh = rng.uniform(-0.25, 0.25)
    M = np.float32([[1, sh, -sh * h / 2], [0, rng.uniform(0.9, 1.1), 0]])
    a = cv2.warpAffine(img, M, (w, h), borderMode=cv2.BORDER_REPLICATE)
    if rng.random() < 0.3:
        a = cv2.erode(a, np.ones((2, 2), np.uint8)) if rng.random() < 0.5 else cv2.dilate(a, np.ones((2, 2), np.uint8))
    return a


def encode(text):
    return [CH2I[c] for c in text if c in CH2I]


def batches(items, bs, aug):
    idx = rng.permutation(len(items))
    for s in range(0, len(idx), bs):
        X, Y, W = [], [], []
        for i in idx[s:s + bs]:
            img, t = items[i]
            x, w = prep_line(augment_line(img) if aug else img)
            if len(t) == 0 or len(t) > w // 4 - 2:
                continue
            X.append(x); Y.append(encode(t)); W.append(w)
        if X:
            yield np.stack(X), Y, W


def cer(model, items, n=400):
    tot = err = 0
    for s in range(0, min(n, len(items)), 64):
        chunk = items[s:min(n, s + 64)]
        X = np.stack([prep_line(i)[0] for i, _ in chunk]); W = [prep_line(i)[1] for i, _ in chunk]
        out = decode(model(X, training=False), W)
        for (img, t), (p, _) in zip(chunk, out):
            tot += len(t); err += sum(op[0] != "same" for op in align(list(t), list(p)))
    return err / max(1, tot)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("letters"); ap.add_argument("out"); ap.add_argument("iam", nargs="*")
    ap.add_argument("--epochs", type=int, default=10); ap.add_argument("--child", type=int, default=20000)
    ap.add_argument("--resume"); ap.add_argument("--lr", type=float, default=1e-3)
    ap.add_argument("--fonts", help="handwriting font folder: adds font_line() lines (dev fonts only)")
    ap.add_argument("--font-lines", type=int, default=8000)
    ap.add_argument("--no-mirror", action="store_true", help="main reader: no backwards-letter mark (keeps the shipped 44 outputs)")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    if a.no_mirror:
        import line_data
        line_data.MIRROR_P = 0.0
    pool = LetterPool(a.letters)
    child = [child_line(pool, rng) for _ in range(a.child)]
    child_val = [child_line(pool, rng) for _ in range(400)]
    fonts = None
    if a.fonts:
        import sys
        sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "testpack"))
        from make_pages import fonts_for
        from line_data import FontPool, font_line
        fonts = FontPool(fonts_for(a.fonts, "dev"))
        make_font = lambda k: [x for x in (font_line(fonts, rng) for _ in range(k)) if x is not None]
        font_val = make_font(400)
        print("font lines from", len(fonts.paths), "dev fonts", flush=True)
    iam_tr, iam_va = [], []
    if a.iam:
        lines_tar, ascii_tar, split_zip = a.iam
        z = zipfile.ZipFile(split_zip)
        names = {n: z.read(n).decode().split() for n in z.namelist() if n.endswith(".txt")}
        test_ids = set(sum((v for k, v in names.items() if "test" in k.lower()), []))
        train_ids = set(sum((v for k, v in names.items() if "trainset" in k.lower()), []))
        for lid, img, t in iam_lines(lines_tar, ascii_tar):
            if lid not in test_ids and lid not in train_ids:
                continue  # validation writers and unlisted lines stay out of both
            h, w = img.shape  # keep memory small: height 64 is plenty for a 40 px input
            img = cv2.resize(img, (max(8, int(w * 64 / h)), 64), interpolation=cv2.INTER_AREA)
            (iam_va if lid in test_ids else iam_tr).append((img, t))
        print("IAM", len(iam_tr), "train", len(iam_va), "held out", flush=True)
    model = tf.keras.models.load_model(a.resume, compile=False) if a.resume else build()
    if model.output_shape[-1] < len(CHARSET) + 1 and not a.no_mirror:  # new symbols (the mirror mark): grow the last layer
        old = model
        if any(isinstance(l, tf.keras.layers.BatchNormalization) for l in old.layers):
            model = build()
        else:  # recovered from the shipped TFLite (finetune_recover.py): batch norm already folded
            from finetune_recover import build_folded
            model = build_folded(len(CHARSET) + 1)
        for lo, ln in zip(old.layers[:-1], model.layers[:-1]):
            ln.set_weights(lo.get_weights())
        W, b = old.layers[-1].get_weights()
        W2, b2 = model.layers[-1].get_weights()
        W2[:, :W.shape[1]] = W; b2[:b.shape[0]] = b; b2[b.shape[0]:] = b[1:].min()
        model.layers[-1].set_weights([W2, b2])
        print("grew output", W.shape[1], "->", W2.shape[1], flush=True)
    opt = tf.keras.optimizers.Adam(1e-3)

    @tf.function(reduce_retracing=True)
    def step(x, labels, label_len, logit_len):
        with tf.GradientTape() as tape:
            lg = model(x, training=True)
            loss = tf.reduce_mean(tf.nn.ctc_loss(labels, lg, label_len, logit_len, logits_time_major=False, blank_index=0))
        g = tape.gradient(loss, model.trainable_variables)
        g, _ = tf.clip_by_global_norm(g, 5.0)
        opt.apply_gradients(zip(g, model.trainable_variables))
        return loss

    hist = []
    for e in range(a.epochs):
        t0 = time.time()
        opt.learning_rate.assign(a.lr if e < a.epochs * 0.6 else a.lr * 0.3 if e < a.epochs * 0.85 else a.lr * 0.1)
        if e > 0:  # fresh child lines every epoch
            child = [child_line(pool, rng) for _ in range(a.child)]
        items = child + iam_tr + (make_font(a.font_lines) if fonts else [])
        losses = []
        for X, Y, W in batches(items, 32, True):
            L = max(len(y) for y in Y)
            lab = np.zeros((len(Y), L), np.int32)
            for i, y in enumerate(Y):
                lab[i, :len(y)] = y
            losses.append(float(step(tf.constant(X), tf.constant(lab), tf.constant([len(y) for y in Y], tf.int32),
                                     tf.constant([LW // 4] * len(Y), tf.int32))))
        r = {"epoch": e + 1, "loss": round(float(np.mean(losses)), 3), "child_cer": round(cer(model, child_val), 4),
             "secs": int(time.time() - t0)}
        if iam_va:
            r["iam_cer"] = round(cer(model, iam_va), 4)
        if fonts:
            r["font_cer"] = round(cer(model, font_val), 4)
        print(json.dumps(r), flush=True); hist.append(r)
        model.save(os.path.join(a.out, "lines.keras"))
    json.dump(hist, open(os.path.join(a.out, "history.json"), "w"), indent=1)


if __name__ == "__main__":
    main()

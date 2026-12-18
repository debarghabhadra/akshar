"""English line reader: small CNN + BiLSTM + CTC, letter by letter, no word list (so a child's
spelling is kept as written). Input: a text line, grey, dark on light, any width."""
import warnings
import numpy as np
import cv2
import tensorflow as tf
from line_data import CHARSET

LH, LW = 40, 480  # line height and max width fed to the model


def prep_line(img):
    """grey line -> float32 (LH, LW, 1), ink bright, contrast stretched, left aligned; returns (x, width)."""
    g = img.astype(np.float32)
    lo, hi = np.percentile(g, 2), np.percentile(g, 98)
    g = np.clip((hi - g) / max(1.0, hi - lo), 0, 1)
    h, w = g.shape
    nw = max(8, min(LW, int(round(w * LH / h))))
    g = cv2.resize(g, (nw, LH), interpolation=cv2.INTER_AREA)
    out = np.zeros((LH, LW, 1), np.float32)
    out[:, :nw, 0] = g
    return out, nw


def build(n_classes=len(CHARSET) + 1):
    inp = tf.keras.Input((LH, LW, 1))
    x = inp
    for f, pool in ((32, (2, 2)), (64, (2, 2)), (96, (2, 1)), (128, (2, 1))):
        x = tf.keras.layers.Conv2D(f, 3, padding="same", use_bias=False)(x)
        x = tf.keras.layers.BatchNormalization()(x)
        x = tf.keras.layers.ReLU()(x)
        x = tf.keras.layers.Conv2D(f, 3, padding="same", use_bias=False)(x)
        x = tf.keras.layers.BatchNormalization()(x)
        x = tf.keras.layers.ReLU()(x)
        x = tf.keras.layers.MaxPool2D(pool)(x)
    # (LH/16, LW/4, 128) -> sequence over width
    x = tf.keras.layers.Permute((2, 1, 3))(x)
    x = tf.keras.layers.Reshape((LW // 4, (LH // 16) * 128))(x)
    x = tf.keras.layers.Dense(192, activation="relu")(x)
    x = tf.keras.layers.Dropout(0.2)(x)
    x = tf.keras.layers.Bidirectional(tf.keras.layers.LSTM(128, return_sequences=True, dropout=0.2))(x)
    x = tf.keras.layers.Bidirectional(tf.keras.layers.LSTM(128, return_sequences=True, dropout=0.2))(x)
    out = tf.keras.layers.Dense(n_classes)(x)  # logits, blank = 0
    return tf.keras.Model(inp, out)


def decode(logits, widths=None):
    """Greedy CTC. logits (N, T, C). Returns [(text, [(char, prob, t), ...]), ...]."""
    p = tf.nn.softmax(logits, -1).numpy()
    res = []
    for k, q in enumerate(p):
        T = q.shape[0] if widths is None else min(q.shape[0], int(np.ceil(widths[k] / 4)) + 1)
        idx = q[:T].argmax(1); conf = q[:T].max(1)
        chars, prev = [], 0
        for t, (i, c) in enumerate(zip(idx, conf)):
            if i != prev and i != 0:
                chars.append((CHARSET[i - 1], float(c), t))
            prev = i
        res.append(("".join(c for c, _, _ in chars), chars))
    return res


class _One:
    def __init__(self, path):
        self.m = tf.keras.models.load_model(path, compile=False) if path.endswith(".keras") else None
        if self.m is None:
            self.it = tf.lite.Interpreter(model_path=path); self.it.allocate_tensors()
            self.i0 = self.it.get_input_details()[0]; self.o0 = self.it.get_output_details()[0]

    def logits(self, x):
        if self.m is not None:
            return self.m(x[None], training=False).numpy()
        self.it.set_tensor(self.i0["index"], x[None]); self.it.invoke()
        return self.it.get_tensor(self.o0["index"])


class LineReader:
    """One line model, or several joined with "+" (their letter probabilities are averaged; the
    mirror mark comes from the models that have it)."""

    def __init__(self, path):
        self.models = [_One(p) for p in path.split("+")]

    def probs(self, img):
        x, w = prep_line(img)
        C = len(CHARSET) + 1
        ps = []
        for m in self.models:
            p = tf.nn.softmax(m.logits(x), -1).numpy()[0]
            if p.shape[-1] < C:
                p = np.concatenate([p, np.full((p.shape[0], C - p.shape[-1]), np.nan, np.float32)], -1)
            ps.append(p)
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", RuntimeWarning)  # a column no model has: all NaN
            P = np.nan_to_num(np.nanmean(np.stack(ps), 0))
        return P / P.sum(-1, keepdims=True), w

    def read_probs(self, img, tta=False):
        """Letter probabilities (T, C) for the line, averaged over the TTA readings, and the width used."""
        p, w = self.probs(img)
        if tta:
            for v in variants(img):
                p = p + self.probs(v)[0]
            p = p / (1 + len(variants(img, count_only=True)))
        return p, w

    def read(self, img, tta=False):
        """tta: also read the line leaning left and right, thicker and thinner, and average the
        letter probabilities. The variants keep the line's width, so time steps line up."""
        p, w = self.read_probs(img, tta)
        text, chars = decode(np.log(p + 1e-9)[None], [w])[0]
        # t (time step) -> x in the original image
        scale = img.shape[1] / w
        return text.strip(), [(c, p, (t + 0.5) * 4 * scale) for c, p, t in chars]


def variants(img, count_only=False):
    if count_only:
        return range(4)
    h, w = img.shape
    paper = int(np.percentile(img, 90))
    out = []
    for sh in (-0.15, 0.15):
        M = np.float32([[1, sh, -sh * h / 2], [0, 1, 0]])
        out.append(cv2.warpAffine(img, M, (w, h), borderMode=cv2.BORDER_CONSTANT, borderValue=paper))
    out.append(cv2.erode(img, np.ones((2, 2), np.uint8)))   # dark ink grows: thicker strokes
    out.append(cv2.dilate(img, np.ones((2, 2), np.uint8)))  # thinner strokes
    return out

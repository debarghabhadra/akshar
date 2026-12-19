"""Rebuilds a trainable Keras line model from a shipped TFLite line model, so the reader can be
fine-tuned without the original .keras file (not in the repo). Batch norm is already folded into
the conv biases; int8 weights are dequantised. Exported back with Optimize.DEFAULT (export_tflite)
it reads the real pages exactly as the shipped model.
usage: python finetune_recover.py model/lines.tflite OUT.keras [LINE.png ...]   (checks outputs on the lines)
       python finetune_recover.py --export IN.keras OUT.tflite"""
import sys, numpy as np, tflite, tensorflow as tf
from line_model import LH, LW

def tensors(path):
    buf = open(path, "rb").read(); m = tflite.Model.GetRootAsModel(buf, 0); out = {}
    for s in range(m.SubgraphsLength()):
        g = m.Subgraphs(s)
        for t in range(g.TensorsLength()):
            T = g.Tensors(t); b = m.Buffers(T.Buffer())
            if b.DataLength() == 0: continue
            shape = T.ShapeAsNumpy() if T.ShapeLength() else np.array([])
            raw = b.DataAsNumpy().tobytes()
            if T.Type() == 9:
                q = np.frombuffer(raw, np.int8).reshape(shape).astype(np.float32)
                sc = T.Quantization().ScaleAsNumpy()
                arr = q * sc.reshape([-1] + [1] * (q.ndim - 1))
            elif T.Type() == 0:
                arr = np.frombuffer(raw, np.float32).reshape(shape)
            else: continue
            out[T.Name().decode()] = arr
    return out

def build_folded(n_classes, drop=0.2):
    inp = tf.keras.Input((LH, LW, 1)); x = inp
    for f, pool in ((32, (2, 2)), (64, (2, 2)), (96, (2, 1)), (128, (2, 1))):
        for _ in range(2):
            x = tf.keras.layers.Conv2D(f, 3, padding="same", activation="relu")(x)
        x = tf.keras.layers.MaxPool2D(pool)(x)
    x = tf.keras.layers.Permute((2, 1, 3))(x)
    x = tf.keras.layers.Reshape((LW // 4, (LH // 16) * 128))(x)
    x = tf.keras.layers.Dense(192, activation="relu")(x)
    x = tf.keras.layers.Dropout(drop)(x)
    x = tf.keras.layers.Bidirectional(tf.keras.layers.LSTM(128, return_sequences=True, dropout=drop))(x)
    x = tf.keras.layers.Bidirectional(tf.keras.layers.LSTM(128, return_sequences=True, dropout=drop))(x)
    out = tf.keras.layers.Dense(n_classes)(x)
    return tf.keras.Model(inp, out)

def recover(path):
    T = tensors(path)
    def find(*keys, shape=None):
        c = [k for k in T if all(s in k for s in keys) and (shape is None or T[k].shape == tuple(shape))]
        assert len(c) == 1, (keys, c); return T[c[0]]
    n_classes = find("dense_1/Tensordot/MatMul").shape[0]
    m = build_folded(n_classes)
    convs = [l for l in m.layers if isinstance(l, tf.keras.layers.Conv2D)]
    for i, l in enumerate(convs):
        bn = "batch_normalization" + ("" if i == 0 else f"_{i}")
        cv = "conv2d" + ("" if i == 0 else f"_{i}")
        W = [T[k] for k in T if k.startswith(f"functional/{bn}/batchnorm/mul_1;functional/{cv}/convolution") and T[k].ndim == 4]
        assert len(W) == 1, (i, len(W)); W = W[0]
        relu = "re_lu" + ("" if i == 0 else f"_{i}")
        b = [T[k] for k in T if k.startswith(f"functional/{relu}/Relu;") and T[k].ndim == 1]
        assert len(b) == 1, (i, len(b))
        l.set_weights([W.transpose(1, 2, 3, 0), b[0]])
    dense = [l for l in m.layers if isinstance(l, tf.keras.layers.Dense)]
    dense[0].set_weights([find("functional/dense/Tensordot/MatMul").T, find("functional/dense/BiasAdd/ReadVariableOp")])
    dense[1].set_weights([find("dense_1/Tensordot/MatMul").T, find("dense_1/BiasAdd/ReadVariableOp")])
    bis = [l for l in m.layers if isinstance(l, tf.keras.layers.Bidirectional)]
    for bi, pre in zip(bis, ["bidirectional/", "bidirectional_1/"]):
        ws = []
        for d in ("forward", "backward"):
            lay = f"{pre}{d}_lstm" + ("_1" if pre.endswith("_1/") else "")
            K = [T[x] for x in T if x.startswith("functional/" + lay + "/while/lstm_cell/MatMul") and not x.endswith("MatMul_1")]
            R = [T[x] for x in T if x == "functional/" + lay + "/while/lstm_cell/MatMul_1"]
            B = [T[x] for x in T if x.startswith("functional/" + lay + "/while/lstm_cell/BiasAdd")]
            assert len(K) == 1 and len(R) == 1 and len(B) == 1, (lay, len(K), len(R), len(B))
            ws += [K[0].T, R[0].T, B[0]]
        bi.set_weights(ws)
    return m

def export_tflite(keras_path, out):
    """Same converter settings as the shipped models: fixed 1 x LH x LW input, int8 weights."""
    import tempfile
    m = tf.keras.models.load_model(keras_path, compile=False)
    e = build_folded(m.output_shape[-1], drop=0.0); e.set_weights(m.get_weights())
    d = tempfile.mkdtemp()
    e.export(d, input_signature=[tf.TensorSpec([1, LH, LW, 1], tf.float32)])
    c = tf.lite.TFLiteConverter.from_saved_model(d); c.optimizations = [tf.lite.Optimize.DEFAULT]
    open(out, "wb").write(c.convert())


if __name__ == "__main__":
    if sys.argv[1] == "--export":
        export_tflite(sys.argv[2], sys.argv[3]); sys.exit()
    import cv2
    from line_model import prep_line
    m = recover(sys.argv[1])
    it = tf.lite.Interpreter(model_path=sys.argv[1]); it.allocate_tensors()
    i0 = it.get_input_details()[0]; o0 = it.get_output_details()[0]
    for f in sys.argv[3:]:
        x, w = prep_line(cv2.imread(f, 0))
        it.set_tensor(i0["index"], x[None]); it.invoke(); a = it.get_tensor(o0["index"])
        b = m(x[None], training=False).numpy()
        print(f, "largest logit difference", np.abs(a - b).max(), "same letter at", (a.argmax(-1) == b.argmax(-1)).mean())
    m.save(sys.argv[2])

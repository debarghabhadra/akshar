"""Turns the trained line reader (lines.keras) into the phone's lines.tflite: same input as the
app expects (1 x 40 x 480 x 1, float), int8 weights, and checks it reads like the Keras model.

  python colab/export_lines.py out/lines.keras lines_v2.tflite
"""
import sys
import numpy as np
import tensorflow as tf

src, dst = sys.argv[1:3]
m = tf.keras.models.load_model(src, compile=False)
f = tf.function(lambda x: m(x, training=False)).get_concrete_function(tf.TensorSpec([1, 40, 480, 1], tf.float32))
c = tf.lite.TFLiteConverter.from_concrete_functions([f], m)
c.optimizations = [tf.lite.Optimize.DEFAULT]
open(dst, "wb").write(c.convert())
it = tf.lite.Interpreter(model_path=dst); it.allocate_tensors()
i0, o0 = it.get_input_details()[0], it.get_output_details()[0]
assert list(i0["shape"]) == [1, 40, 480, 1], i0["shape"]
x = np.random.default_rng(0).uniform(0, 1, (5, 40, 480, 1)).astype(np.float32)
agree = []
for xi in x:
    it.set_tensor(i0["index"], xi[None]); it.invoke()
    agree.append(np.mean(it.get_tensor(o0["index"])[0].argmax(-1) == m(xi[None], training=False).numpy()[0].argmax(-1)))
print(dst, "output", o0["shape"], "| int8 agrees with Keras on", round(float(np.mean(agree)), 3), "of steps")

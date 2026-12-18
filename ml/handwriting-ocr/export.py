"""Exports the Keras letter model to TFLite (float32 and dynamic-range int8) and checks they agree.
usage: python export.py MODEL_DIR"""
import os, sys, time
import numpy as np
import tensorflow as tf

d = sys.argv[1]
m = tf.keras.models.load_model(os.path.join(d, "letters.keras"))
for name, opt in (("letters_f32.tflite", None), ("letters.tflite", [tf.lite.Optimize.DEFAULT])):
    c = tf.lite.TFLiteConverter.from_keras_model(m)
    if opt:
        c.optimizations = opt
    open(os.path.join(d, name), "wb").write(c.convert())
    print(name, os.path.getsize(os.path.join(d, name)) // 1024, "KB")
data = np.load(sys.argv[2]) if len(sys.argv) > 2 else None
if data is not None:
    x = np.concatenate([data["dhcd_test_X"][:500], data["emnist_test_X"][:500]])[..., None].astype(np.float32)
    ref = m.predict(x, verbose=0)[0].argmax(1)
    it = tf.lite.Interpreter(model_path=os.path.join(d, "letters.tflite")); it.allocate_tensors()
    i0 = it.get_input_details()[0]; outs = sorted(it.get_output_details(), key=lambda o: -o["shape"][-1])
    got = []; t = time.time()
    for im in x:
        it.set_tensor(i0["index"], im[None]); it.invoke(); got.append(it.get_tensor(outs[0]["index"])[0].argmax())
    print("int8 agrees with float on", np.mean(np.array(got) == ref), "of letters;", round((time.time() - t) / len(x) * 1000, 2), "ms per letter on this CPU")

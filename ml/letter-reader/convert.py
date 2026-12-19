import tensorflow as tf,sys,numpy as np
for src,dst in [('./work/cnn.keras','letter_picture.tflite'),('./work/path.keras','letter_path.tflite'),('./work/hindi.keras','hindi_akshara.tflite')]:
    m=tf.keras.models.load_model(src)
    conv=tf.lite.TFLiteConverter.from_keras_model(m)
    conv.optimizations=[tf.lite.Optimize.DEFAULT]; conv.target_spec.supported_types=[tf.float16]
    b=conv.convert(); open(f'../../app/src/main/assets/letters/{dst}','wb').write(b); print(dst,len(b))
    it=tf.lite.Interpreter(model_content=b); it.allocate_tensors()
    i=it.get_input_details()[0]; print(i['shape'],[o['shape'] for o in it.get_output_details()])
    x=np.random.rand(*i['shape']).astype(np.float32); it.set_tensor(i['index'],x); it.invoke()
    k=m.predict(x,verbose=0); k=k if isinstance(k,list) else [k]
    for o in it.get_output_details():
        t=it.get_tensor(o['index']); print('max abs diff',min(np.abs(t-kk).max() for kk in k if kk.shape==t.shape))

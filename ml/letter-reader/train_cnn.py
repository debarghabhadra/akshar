import numpy as np, tensorflow as tf, sys, math
tf.random.set_seed(1); np.random.seed(1)
E=np.load('./work/emnist_letters.npz'); S=np.load('./work/synth.npz')
Xe=E['Xtr'].astype(np.float32)/255.; ye=E['ytr']
Xs,ys=S['X'],S['y']
# hold out 10% synth
idx=np.random.permutation(len(Xs)); cut=len(Xs)//10
Xsv,ysv=Xs[idx[:cut]],ys[idx[:cut]]; Xs,ys=Xs[idx[cut:]],ys[idx[cut:]]
# oversample synth x4 so finger-like ink and scribbles carry weight
X=np.concatenate([Xe]+[Xs]*4)[...,None].astype(np.float16); y=np.concatenate([ye]+[ys]*4); del Xe
Xte=(E['Xte'].astype(np.float32)/255.)[...,None]; yte=E['yte']
NC=27
def aug(x,y):
    x=tf.cast(x,tf.float32)
    b=tf.shape(x)[0]
    ang=tf.random.uniform([b],-0.2,0.2); sh=tf.random.uniform([b],-0.3,0.3)
    sx=tf.random.uniform([b],0.8,1.15); sy=tf.random.uniform([b],0.8,1.15)
    tx=tf.random.uniform([b],-2,2); ty=tf.random.uniform([b],-2,2)
    c,s=tf.cos(ang),tf.sin(ang)
    a0=c/sx; a1=(-s+sh)/sx; b0=s/sy; b1=c/sy
    cx=14.;cy=14.
    a2=cx-a0*cx-a1*cy+tx; b2=cy-b0*cx-b1*cy+ty
    T=tf.stack([a0,a1,a2,b0,b1,b2,tf.zeros([b]),tf.zeros([b])],1)
    x=tf.raw_ops.ImageProjectiveTransformV3(images=x,transforms=T,output_shape=[28,28],fill_value=0.,interpolation='BILINEAR')
    # random thicken / thin
    r=tf.random.uniform([b,1,1,1])
    thick=tf.nn.max_pool2d(x,2,1,'SAME'); thin=-tf.nn.max_pool2d(-x,2,1,'SAME')
    x=tf.where(r<0.25,thick,tf.where(r>0.85,thin,x))
    return x,y
ds=tf.data.Dataset.from_tensor_slices((X,y)).shuffle(50000).batch(256).map(aug,num_parallel_calls=4).prefetch(4)
def block(x,f):
    x=tf.keras.layers.Conv2D(f,3,padding='same',use_bias=False)(x);x=tf.keras.layers.BatchNormalization()(x);x=tf.keras.layers.ReLU()(x)
    x=tf.keras.layers.Conv2D(f,3,padding='same',use_bias=False)(x);x=tf.keras.layers.BatchNormalization()(x);x=tf.keras.layers.ReLU()(x)
    return x
inp=tf.keras.Input((28,28,1))
x=block(inp,32);x=tf.keras.layers.MaxPool2D()(x)
x=block(x,64);x=tf.keras.layers.MaxPool2D()(x)
x=block(x,128);x=tf.keras.layers.GlobalAveragePooling2D()(x)
x=tf.keras.layers.Dropout(0.3)(x);x=tf.keras.layers.Dense(256,activation='relu')(x);x=tf.keras.layers.Dropout(0.3)(x)
out=tf.keras.layers.Dense(NC,activation='softmax')(x)
m=tf.keras.Model(inp,out)
import os
if os.environ.get('RESUME'): m=tf.keras.models.load_model('./work/cnn.keras')
print('params',m.count_params())
EP=int(sys.argv[1]) if len(sys.argv)>1 else 6
steps=math.ceil(len(X)/256)
lr=tf.keras.optimizers.schedules.CosineDecay(float(os.environ.get('LR','2e-3')),EP*steps)
m.compile(optimizer=tf.keras.optimizers.Adam(lr),loss='sparse_categorical_crossentropy',metrics=['accuracy'])
class P(tf.keras.callbacks.Callback):
    def on_train_batch_end(self,b,logs=None):
        if b%300==0: print('step',b,'/',steps,{k:round(float(v),4) for k,v in logs.items()},flush=True)
    def on_epoch_end(self,e,logs=None): print('EPOCH',e,{k:round(float(v),4) for k,v in logs.items()},flush=True); self.model.save('./work/cnn.keras')
m.fit(ds,epochs=EP,validation_data=(Xte[:20000],yte[:20000]),verbose=0,callbacks=[P()])
print('synth holdout',m.evaluate(Xsv[...,None],ysv,verbose=0))
m.save('./work/cnn.keras')

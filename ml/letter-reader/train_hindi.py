import numpy as np, tensorflow as tf, sys, math
tf.random.set_seed(3)
D=np.load('./work/hindi.npz')
X=D['Xtr'][...,None].astype(np.float16); B=D['btr']; Mt=D['mtr']
NB=int(B.max())+1; NM=11
def aug(x,y):
    x=tf.cast(x,tf.float32); b=tf.shape(x)[0]
    ang=tf.random.uniform([b],-0.15,0.15); sh=tf.random.uniform([b],-0.25,0.25)
    sx=tf.random.uniform([b],0.85,1.15); sy=tf.random.uniform([b],0.85,1.15)
    tx=tf.random.uniform([b],-1.5,1.5); ty=tf.random.uniform([b],-1.5,1.5)
    c,s=tf.cos(ang),tf.sin(ang); a0=c/sx; a1=(-s+sh)/sx; b0=s/sy; b1=c/sy
    a2=14-a0*14-a1*14+tx; b2=14-b0*14-b1*14+ty
    T=tf.stack([a0,a1,a2,b0,b1,b2,tf.zeros([b]),tf.zeros([b])],1)
    x=tf.raw_ops.ImageProjectiveTransformV3(images=x,transforms=T,output_shape=[28,28],fill_value=0.,interpolation='BILINEAR')
    r=tf.random.uniform([b,1,1,1]); thick=tf.nn.max_pool2d(x,2,1,'SAME'); thin=-tf.nn.max_pool2d(-x,2,1,'SAME')
    return tf.where(r<0.25,thick,tf.where(r>0.85,thin,x)),y
ds=tf.data.Dataset.from_tensor_slices((X,{'base':B,'matra':Mt})).shuffle(40000).batch(256).map(aug).prefetch(2)
def block(x,f):
    for _ in range(2):
        x=tf.keras.layers.Conv2D(f,3,padding='same',use_bias=False)(x);x=tf.keras.layers.BatchNormalization()(x);x=tf.keras.layers.ReLU()(x)
    return x
inp=tf.keras.Input((28,28,1))
x=block(inp,32);x=tf.keras.layers.MaxPool2D()(x);x=block(x,64);x=tf.keras.layers.MaxPool2D()(x);x=block(x,128)
x=tf.keras.layers.GlobalAveragePooling2D()(x);x=tf.keras.layers.Dropout(0.3)(x);x=tf.keras.layers.Dense(256,activation='relu')(x);x=tf.keras.layers.Dropout(0.3)(x)
ob=tf.keras.layers.Dense(NB,activation='softmax',name='base')(x); om=tf.keras.layers.Dense(NM,activation='softmax',name='matra')(x)
m=tf.keras.Model(inp,[ob,om])
EP=int(sys.argv[1]) if len(sys.argv)>1 else 8; steps=math.ceil(len(X)/256)
m.compile(optimizer=tf.keras.optimizers.Adam(tf.keras.optimizers.schedules.CosineDecay(2e-3,EP*steps)),loss={'base':'sparse_categorical_crossentropy','matra':'sparse_categorical_crossentropy'},metrics={'base':['accuracy'],'matra':['accuracy']})
class P(tf.keras.callbacks.Callback):
    def on_epoch_end(self,e,logs=None): print('EPOCH',e,{k:round(float(v),4) for k,v in logs.items()},flush=True); self.model.save('./work/hindi.keras')
m.fit(ds,epochs=EP,validation_data=(D['Xte'][...,None],{'base':D['bte'],'matra':D['mte']}),verbose=0,callbacks=[P()])

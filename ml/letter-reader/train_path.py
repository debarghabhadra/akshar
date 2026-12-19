import numpy as np, tensorflow as tf, sys, math
tf.config.threading.set_intra_op_parallelism_threads(1); tf.config.threading.set_inter_op_parallelism_threads(1)
tf.random.set_seed(2); np.random.seed(2)
D=np.load('./work/points.npz')
idx=np.random.permutation(len(D['Ps'])); cut=len(idx)//10
Ps,As,ys=D['Ps'][idx],D['As'][idx],D['ys'][idx]
P=np.concatenate([D['Ptr']]+[Ps[cut:]]*4); A=np.concatenate([D['Atr']]+[As[cut:]]*4); y=np.concatenate([D['ytr']]+[ys[cut:]]*4)
def pack(P,A): return np.concatenate([P.reshape(len(P),-1),A[:,None]],1).astype(np.float32)
X=pack(P,A); Xte=pack(D['Pte'],D['Ate']); yte=D['yte']; Xsv=pack(Ps[:cut],As[:cut]); ysv=ys[:cut]
N=64
def aug(x,y):
    b=tf.shape(x)[0]
    pts=tf.reshape(x[:,:2*N],[b,N,2]); a=x[:,2*N:]
    ang=tf.random.uniform([b],-0.2,0.2); sh=tf.random.uniform([b],-0.3,0.3); s=tf.random.uniform([b,2],0.8,1.2)
    c,sn=tf.cos(ang),tf.sin(ang)
    M=tf.stack([tf.stack([c,-sn+sh],1),tf.stack([sn,c],1)],1)*s[:,:,None]
    pts=tf.einsum('bij,bnj->bni',M,pts)+tf.random.normal([b,N,2],0,0.02)
    # refit into -1..1
    mn=tf.reduce_min(pts,1,keepdims=True); mx=tf.reduce_max(pts,1,keepdims=True); wh=mx-mn; sc=tf.reduce_max(wh,2,keepdims=True)
    pts=(pts-mn+(sc-wh)/2)/sc*2-1
    a=tf.math.log(tf.maximum(wh[:,0,0],1e-3)/tf.maximum(wh[:,0,1],1e-3))[:,None]
    return tf.concat([tf.reshape(pts,[b,2*N]),a],1),y
ds=tf.data.Dataset.from_tensor_slices((X,y)).shuffle(100000).batch(256).map(aug).prefetch(2)
inp=tf.keras.Input((2*N+1,))
pts=tf.keras.layers.Reshape((N,2))(inp[:,:2*N]); a=inp[:,2*N:]
# point features + neighbourhood context: pairwise distance histogram via learned MLP on (p, p - centroid)
h=tf.keras.layers.Dense(64,activation='relu')(pts)
h=tf.keras.layers.Dense(128,activation='relu')(h)
g=tf.keras.layers.GlobalMaxPooling1D()(h)
h2=tf.keras.layers.Concatenate()([h,tf.keras.layers.RepeatVector(N)(g)])
h2=tf.keras.layers.Dense(128,activation='relu')(h2); h2=tf.keras.layers.Dense(256,activation='relu')(h2)
g2=tf.keras.layers.Concatenate()([tf.keras.layers.GlobalMaxPooling1D()(h2),tf.keras.layers.GlobalAveragePooling1D()(h2),a])
z=tf.keras.layers.Dense(256,activation='relu')(g2); z=tf.keras.layers.Dropout(0.3)(z)
out=tf.keras.layers.Dense(27,activation='softmax')(z)
m=tf.keras.Model(inp,out); print('params',m.count_params(),flush=True)
EP=int(sys.argv[1]) if len(sys.argv)>1 else 8; steps=math.ceil(len(X)/256)
m.compile(tf.keras.optimizers.Adam(tf.keras.optimizers.schedules.CosineDecay(2e-3,EP*steps)),'sparse_categorical_crossentropy',metrics=['accuracy'])
class Pc(tf.keras.callbacks.Callback):
    def on_epoch_end(self,e,logs=None): print('EPOCH',e,{k:round(float(v),4) for k,v in logs.items()},flush=True); self.model.save('./work/path.keras')
m.fit(ds,epochs=EP,validation_data=(Xte[:20000],yte[:20000]),verbose=0,callbacks=[Pc()])
print('synth holdout',m.evaluate(Xsv,ysv,verbose=0))

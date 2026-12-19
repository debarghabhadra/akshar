import numpy as np,tensorflow as tf,sys
sys.path.insert(0,'.')
from evaluate import decide,C,LOOK
E=np.load('./work/emnist_letters.npz'); Pd=np.load('./work/points.npz'); S=np.load('./work/synth.npz')
n=int(sys.argv[1]) if len(sys.argv)>1 else 20000
rng=np.random.default_rng(0); idx=rng.choice(len(E['yte']),n,replace=False)
X=E['Xte'][idx].astype(np.float32)/255.; y=E['yte'][idx]
pic=tf.keras.models.load_model('./work/cnn.keras'); pth=tf.keras.models.load_model('./work/path.keras')
a=pic.predict(X[...,None],verbose=0,batch_size=512)
f=np.concatenate([Pd['Pte'][idx].reshape(n,-1),Pd['Ate'][idx][:,None]],1)
b=pth.predict(f,verbose=0,batch_size=512)
for name,p in [('picture',a),('path',b),('both .6',.6*a+.4*b),('both .75',.75*a+.25*b)]:
    top=(p[:,:26].argmax(1)==y).mean()
    acc=np.mean([decide(p[i],C[y[i]])==C[y[i]] for i in range(n)])
    # swaps: expected the look-alike partner of what was written
    pairs={a_:b_ for a_,b_ in LOOK}; pairs.update({b_:a_ for a_,b_ in LOOK})
    sw=[i for i in range(n) if C[y[i]] in pairs]
    caught=np.mean([decide(p[i],pairs[C[y[i]]])!=pairs[C[y[i]]] for i in sw])
    others=rng.integers(0,26,n); m=others!=y
    fa=np.mean([decide(p[i],C[others[i]])==C[others[i]] for i in np.nonzero(m)[0]])
    print(f'{name}: open read {top:.4f} | meant letter counts {acc:.4f} | swaps caught {caught:.4f} | other letter wrongly counted {fa:.4f}',flush=True)

import numpy as np,tensorflow as tf,sys,collections
sys.path.insert(0,'.')
from evaluate import decide,C
E=np.load('./work/emnist_letters.npz'); Pd=np.load('./work/points.npz')
n=20000; rng=np.random.default_rng(0); idx=rng.choice(len(E['yte']),n,replace=False)
X=E['Xte'][idx].astype(np.float32)/255.; y=E['yte'][idx]
a=tf.keras.models.load_model('./work/cnn.keras').predict(X[...,None],verbose=0,batch_size=512)
b=tf.keras.models.load_model('./work/path.keras').predict(np.concatenate([Pd['Pte'][idx].reshape(n,-1),Pd['Ate'][idx][:,None]],1),verbose=0,batch_size=512)
np.savez('./work/probs_emnist.npz',a=a,b=b,y=y,idx=idx)
p=.6*a+.4*b
fails=collections.Counter()
for i in range(n):
    d=decide(p[i],C[y[i]])
    if d!=C[y[i]]: fails[(C[y[i]],d)]+=1
print('miss',fails.most_common(15))
fa=collections.Counter()
for i in range(n):
    for e in range(26):
        if e!=y[i] and decide(p[i],C[e])==C[e]: fa[(C[y[i]],C[e])]+=1
print('false accept (written, meant)',fa.most_common(20), sum(fa.values())/(n*25))
for am in [.05,.1,.15,.2,.3]:
    acc=np.mean([decide(p[i],C[y[i]],acceptMin=am)==C[y[i]] for i in range(n)])
    f=sum(1 for i in range(0,n,4) for e in range(26) if e!=y[i] and decide(p[i],C[e],acceptMin=am)==C[e])/(n/4*25)
    print(am,round(acc,4),round(f,4))

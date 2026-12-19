import numpy as np,sys
sys.path.insert(0,'.')
from points import from_image, from_strokes
from synth import G,G_ALT,augment,scribble
from multiprocessing import Pool
E=np.load('./work/emnist_letters.npz')
def work(args):
    X,seed=args; rng=np.random.default_rng(seed); P=[];A=[]
    for im in X:
        p,a=from_image(im/255.,rng); P.append(p);A.append(a)
    return np.array(P,np.float32),np.array(A,np.float32)
if __name__=='__main__':
    out={}
    for split in ['tr','te']:
        X=E['X'+split]; chunks=np.array_split(X,32)
        with Pool(2) as pool: R=pool.map(work,[(c,i) for i,c in enumerate(chunks)])
        out['P'+split]=np.concatenate([r[0] for r in R]); out['A'+split]=np.concatenate([r[1] for r in R]); out['y'+split]=E['y'+split]
        print(split,out['P'+split].shape,flush=True)
    rng=np.random.default_rng(7);P=[];A=[];y=[]
    for li,l in enumerate(sorted(G)):
        shapes=[G[l]]+G_ALT.get(l,[])
        for i in range(1500):
            p,a=from_strokes(augment(shapes[i%len(shapes)],rng));P.append(p);A.append(a);y.append(li)
    for i in range(3000):
        p,a=from_strokes(augment(scribble(rng),rng));P.append(p);A.append(a);y.append(26)
    out['Ps']=np.array(P,np.float32);out['As']=np.array(A,np.float32);out['ys']=np.array(y)
    np.savez_compressed('./work/points.npz',**out); print('done')

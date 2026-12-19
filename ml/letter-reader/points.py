"""Point-set view of a letter for the path reader. Must match LetterPoints.kt."""
import numpy as np, math
N=64
def normalise(P):
    P=np.asarray(P,np.float32)
    x0,y0=P.min(0); x1,y1=P.max(0); w=max(x1-x0,1e-4); h=max(y1-y0,1e-4); s=max(w,h)
    Q=np.stack([(P[:,0]-x0+(s-w)/2)/s,(P[:,1]-y0+(s-h)/2)/s],1)*2-1
    return Q, math.log(w/h)
def from_strokes(strokes):
    """Even spacing along the path (pen-up gaps skipped), like Ink.resample but exactly N points."""
    segs=[s for s in strokes if len(s)>0]
    lens=[sum(math.hypot(b[0]-a[0],b[1]-a[1]) for a,b in zip(s,s[1:])) for s in segs]
    T=sum(lens)
    pts=[]
    if T<=1e-9: pts=[segs[0][0]]*N
    else:
        # cumulative positions along the concatenated path
        targets=[(i+0.5)*T/N for i in range(N)]
        acc=0.;ti=0
        for s,L in zip(segs,lens):
            if len(s)==1: continue
            d0=acc
            for a,b in zip(s,s[1:]):
                l=math.hypot(b[0]-a[0],b[1]-a[1])
                while ti<N and targets[ti]<=d0+l:
                    t=0 if l<=0 else (targets[ti]-d0)/l
                    pts.append((a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t)); ti+=1
                d0+=l
            acc+=L
        while len(pts)<N: pts.append(segs[-1][-1])
        # dots (single points) are added as extra points replacing the last ones
        dots=[s[0] for s in segs if len(s)==1]
        for k,d in enumerate(dots[:4]):
            for j in range(4): pts[N-1-(k*4+j)]=d
    return normalise(pts)
def from_image(img,rng):
    from skimage.morphology import skeletonize
    sk=skeletonize(img>0.5)
    ys,xs=np.nonzero(sk)
    if len(xs)<2: ys,xs=np.nonzero(img>0.3)
    if len(xs)==0: return np.zeros((N,2),np.float32),0.
    idx=rng.choice(len(xs),N,replace=len(xs)<N)
    P=np.stack([xs[idx]+rng.uniform(-.5,.5,N),ys[idx]+rng.uniform(-.5,.5,N)],1)
    return normalise(P)

"""Stroke -> 28x28 renderer. Must match LetterRaster.kt exactly."""
import numpy as np
SIZE=28; PAD=2; SS=3
_sub=(np.arange(SIZE*SS)+0.5)/SS
GX,GY=np.meshgrid(_sub,_sub)
def render(strokes,radius=1.7):
    pts=[p for s in strokes for p in s]
    if len(pts)==0: return np.zeros((SIZE,SIZE),np.float32)
    xs=[p[0] for p in pts]; ys=[p[1] for p in pts]
    x0,x1,y0,y1=min(xs),max(xs),min(ys),max(ys)
    w=max(x1-x0,1e-6);h=max(y1-y0,1e-6);s=max(w,h)
    inner=SIZE-2*PAD-2*radius
    k=inner/s
    ox=(SIZE-w*k)/2;oy=(SIZE-h*k)/2
    if s<1e-5: k=0; ox=oy=SIZE/2
    d2=np.full(GX.shape,1e9)
    for st in strokes:
        if not st: continue
        P=np.array([((x-x0)*k+ox,(y-y0)*k+oy) for x,y in st],np.float64)
        if len(P)==1: P=np.vstack([P,P])
        for a,b in zip(P[:-1],P[1:]):
            dx,dy=b-a; L=dx*dx+dy*dy
            t=np.zeros_like(GX) if L<1e-12 else np.clip(((GX-a[0])*dx+(GY-a[1])*dy)/L,0,1)
            px=a[0]+t*dx-GX; py=a[1]+t*dy-GY
            d2=np.minimum(d2,px*px+py*py)
    m=(d2<=radius*radius).astype(np.float32)
    return m.reshape(SIZE,SS,SIZE,SS).mean((1,3))

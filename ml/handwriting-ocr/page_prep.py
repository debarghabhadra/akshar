"""Python port of the app's PagePrep.kt (crop to the paper, flatten the light, level the lines), so
whole photos can be read here the way the phone reads them. Used by eval_e2e.py."""
import numpy as np, cv2, math
def crop_to_paper(g):
    h,w=g.shape; s=min(1.0,1000.0/max(h,w))
    small=cv2.resize(g,(max(1,int(w*s)),max(1,int(h*s))),interpolation=cv2.INTER_AREA)
    blur=cv2.GaussianBlur(small,(5,5),0)
    _,b=cv2.threshold(blur,0,255,cv2.THRESH_BINARY+cv2.THRESH_OTSU)
    cs,_=cv2.findContours(b,cv2.RETR_EXTERNAL,cv2.CHAIN_APPROX_SIMPLE)
    if not cs: return None
    best=max(cs,key=cv2.contourArea); frac=cv2.contourArea(best)/(small.shape[0]*small.shape[1])
    if frac<0.10 or frac>0.97: return None
    m=np.zeros_like(small); cv2.drawContours(m,[best],-1,255,-1)
    k=max(3,int(0.015*min(small.shape))); m=cv2.erode(m,np.ones((k,k),np.uint8))
    mask=cv2.resize(m,(w,h),interpolation=cv2.INTER_NEAREST)
    x,y,bw,bh=cv2.boundingRect(mask)
    paper=int(np.median(g[mask>0]))
    out=np.where(mask>0,g,paper).astype(np.uint8)
    return out[y:y+bh,x:x+bw]
def flatten(g):
    k=max(15,(int(0.04*max(g.shape))//2)*2+1)
    bg=cv2.morphologyEx(g,cv2.MORPH_CLOSE,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(k,k)))
    bg=cv2.GaussianBlur(bg,(0,0),k/4).astype(np.float32)
    return np.clip(g.astype(np.float32)/np.maximum(bg,1)*235,0,255).astype(np.uint8)
def best_angle(xs,ys,w,h,MAX=20,STEP=0.5):
    cx,cy=w/2,h/2; span=(w+h)*2+4
    def score(d):
        r=math.radians(d); y=-(xs-cx)*math.sin(r)+(ys-cy)*math.cos(r)+cy
        k=np.clip(np.round(y).astype(int)+span//4,0,span-1)
        return float((np.bincount(k,minlength=span).astype(float)**2).sum())
    flat=score(0);best=0;bs=flat
    for a in np.arange(-MAX,MAX+1e-9,STEP):
        s=score(a)
        if s>bs: bs=s;best=a
    return best if abs(best)>=1 and bs>1.05*flat else 0.0
def skew(g):
    h,w=g.shape;s=min(1.0,800/max(h,w))
    sm=cv2.resize(g,(max(1,int(w*s)),max(1,int(h*s))),interpolation=cv2.INTER_AREA)
    sm=cv2.GaussianBlur(sm,(3,3),0)
    _,ink=cv2.threshold(sm,0,255,cv2.THRESH_BINARY_INV+cv2.THRESH_OTSU)
    ys,xs=np.nonzero(ink)
    return best_angle(xs.astype(float),ys.astype(float),ink.shape[1],ink.shape[0])
def rotate(g,d):
    h,w=g.shape; paper=float(np.percentile(g,90))
    M=cv2.getRotationMatrix2D((w/2,h/2),d,1.0); r=math.radians(d)
    nw=int(h*abs(math.sin(r))+w*abs(math.cos(r))); nh=int(h*abs(math.cos(r))+w*abs(math.sin(r)))
    M[0,2]+=nw/2-w/2; M[1,2]+=nh/2-h/2
    return cv2.warpAffine(g,M,(nw,nh),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_CONSTANT,borderValue=paper)
def prepare(g):
    c=crop_to_paper(g); out=flatten(c if c is not None else g)
    a=skew(out)
    if abs(a)>=1: out=rotate(out,a)
    return out

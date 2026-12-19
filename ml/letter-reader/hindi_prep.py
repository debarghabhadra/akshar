"""Hindi training data: base letter (vowel/consonant/conjunct) + matra, as 28x28 pictures."""
import json,glob,os,re,math,numpy as np,sys
sys.path.insert(0,'.')
from render import render
from synth import augment, scribble
from PIL import Image
D=json.load(open('../../app/src/main/assets/trace/letters.json'))
sets={s['id']:s for s in D['sets']}
def strokes(c): return [[(p[0]/100,p[1]/100) for p in st['points']] for st in c['strokes']]
H={c['text']:strokes(c) for c in sets['hindi']['cards']}
M={c['text']:strokes(c) for c in sets['matras']['cards']}
VOWELS=['अ','आ','इ','ई','उ','ऊ','ऋ','ए','ऐ','ओ','औ']
DHCD_NAMES={'ka':'क','kha':'ख','ga':'ग','gha':'घ','kna':'ङ','cha':'च','chha':'छ','ja':'ज','jha':'झ','yna':'ञ','taamatar':'ट','thaa':'ठ','daa':'ड','dhaa':'ढ','adna':'ण','tabala':'त','tha':'थ','da':'द','dha':'ध','na':'न','pa':'प','pha':'फ','ba':'ब','bha':'भ','ma':'म','yaw':'य','ra':'र','la':'ल','waw':'व','motosaw':'श','petchiryakha':'ष','patalosaw':'स','ha':'ह','chhya':'क्ष','tra':'त्र','gya':'ज्ञ'}
CONS=list(DHCD_NAMES.values())
BASES=VOWELS+CONS+['श्र','ड़','ढ़']
MATRAS=['','ा','ि','ी','ु','ू','ृ','े','ै','ो','ौ']
NOT=len(BASES)  # extra base class: not a letter
def matra_strokes(m):
    """Matra strokes from the क example, in the 0..1 box, plus क's x-span there."""
    k=H['क']; ex=M['क'+m]
    def same(a,b): return len(a)==len(b) and all(abs((b[i][0]-a[i][0])-(b[0][0]-a[0][0]))<.002 and abs(b[i][1]-a[i][1])<.002 for i in range(len(a)))
    def shift(a,b): return (b[0][0]-a[0][0]) if same(a,b) else None
    body=max(k,key=len)  # the body stroke is unique to the letter
    dx=next(shift(body,s) for s in ex if shift(body,s) is not None)
    inK=[any(shift(kb,s) is not None and abs(shift(kb,s)-dx)<.002 for kb in k) for s in ex]
    kpart=[s for s,f in zip(ex,inK) if f]; rest=[s for s,f in zip(ex,inK) if not f]
    # drop the head line from the matra (flat, wide, at the top)
    top=min(p[1] for s in ex for p in s)
    rest=[s for s in rest if not (max(p[1] for p in s)-min(p[1] for p in s)<.02 and max(p[0] for p in s)-min(p[0] for p in s)>.25)]
    kx0=min(p[0] for s in kpart for p in s); kx1=max(p[0] for s in kpart for p in s)
    return rest,kx0,kx1
MS={m:matra_strokes(m) for m in MATRAS if m}
def place(m,cx0,cx1):
    rest,kx0,kx1=MS[m]; kw=max(kx1-kx0,1e-3); cw=cx1-cx0
    def mx(x): return x-kx0+cx0 if x<=kx0 else (x-kx1+cx1 if x>=kx1 else cx0+(x-kx0)*cw/kw)
    return [[(mx(x),y) for x,y in s] for s in rest]
def compose_strokes(base,m):
    b=H[base]
    if not m: return b
    xs=[p[0] for s in b for p in s]
    out=b+place(m,min(xs),max(xs))
    # head line across everything
    top=min(p[1] for s in b for p in s); ax=[p[0] for s in out for p in s]
    return out+[[(min(ax),top),(max(ax),top)]]
def fit28(img):
    """A white-on-black ink picture (any size) -> 28x28 EMNIST-style framing."""
    a=np.asarray(img,np.float32)/255.
    ys,xs=np.nonzero(a>0.2)
    if len(xs)==0: return np.zeros((28,28),np.float32)
    a=a[ys.min():ys.max()+1,xs.min():xs.max()+1]
    h,w=a.shape; s=max(h,w); pad=np.zeros((s,s),np.float32); pad[(s-h)//2:(s-h)//2+h,(s-w)//2:(s-w)//2+w]=a
    im=Image.fromarray((pad*255).astype(np.uint8)).resize((24,24),Image.BILINEAR)
    out=np.zeros((28,28),np.float32); out[2:26,2:26]=np.asarray(im,np.float32)/255.; return out
def dhcd_with_matra(path,m,rng):
    a=np.asarray(Image.open(path).convert('L'),np.float32)  # 32x32, white ink
    big=np.asarray(Image.fromarray(a.astype(np.uint8)).resize((128,128),Image.BILINEAR),np.float32)/255.
    if m:
        ys,xs=np.nonzero(big>0.3)
        cx0,cx1,cy0,cy1=xs.min(),xs.max(),ys.min(),ys.max()
        # trace box: head line y=.30, base y=.76 -> the consonant's top and bottom
        sy=(cy1-cy0)/0.46
        mst=place(m,0.3,0.7)  # placeholder span, remapped below
        rest,kx0,kx1=MS[m]
        cw=(cx1-cx0)/sy  # consonant width in trace units
        mst=place(m,kx0,kx0+cw)
        pts=[[((x-kx0)*sy+cx0,(y-0.30)*sy+cy0) for x,y in s] for s in mst]
        pts=augment_small(pts,rng)
        allp=[p for s in pts for p in s]
        X0=min(0,min(p[0] for p in allp)-4);X1=max(128,max(p[0] for p in allp)+4);Y0=min(0,min(p[1] for p in allp)-4);Y1=max(128,max(p[1] for p in allp)+4)
        W=int(X1-X0)+1;Hh=int(Y1-Y0)+1
        canvas=np.zeros((Hh,W),np.float32); canvas[int(-Y0):int(-Y0)+128,int(-X0):int(-X0)+128]=big
        from PIL import ImageDraw
        im=Image.fromarray((canvas*255).astype(np.uint8)); d=ImageDraw.Draw(im)
        wpx=int(rng.uniform(7,11))
        for s in pts:
            q=[(x-X0,y-Y0) for x,y in s]
            if len(q)>1: d.line(q,fill=255,width=wpx,joint='curve')
            for p in (q[0],q[-1]): d.ellipse([p[0]-wpx/2,p[1]-wpx/2,p[0]+wpx/2,p[1]+wpx/2],fill=255)
        # extend head line over a matra that sticks out sideways
        ax=[p[0]-X0 for s in pts for p in s]+[cx0-X0,cx1-X0]
        d.line([(min(ax),cy0-Y0+2),(max(ax),cy0-Y0+2)],fill=255,width=wpx)
        return fit28(im)
    return fit28(Image.fromarray((big*255).astype(np.uint8)))
def augment_small(pts,rng):
    dx,dy=rng.normal(0,3,2)
    return [[(x+dx+rng.normal(0,.8),y+dy+rng.normal(0,.8)) for x,y in s] for s in pts]
def make(split,n_dhcd_per,n_synth_per,seed):
    rng=np.random.default_rng(seed); X=[];yb=[];ym=[]
    root=f'./data/dhcd/DevanagariHandwrittenCharacterDataset/{split}'
    for name,ch in DHCD_NAMES.items():
        d=[p for p in glob.glob(f'{root}/character_*_{name}/*.png') if re.search(rf'character_\d+_{name}/',p)]
        rng.shuffle(d)
        for i,p in enumerate(d[:n_dhcd_per]):
            m=MATRAS[rng.integers(0,len(MATRAS))] if rng.random()<0.6 else ''
            X.append(dhcd_with_matra(p,m,rng)); yb.append(BASES.index(ch)); ym.append(MATRAS.index(m))
    for b in BASES:
        if b not in H: continue
        for i in range(n_synth_per):
            m='' if (b in VOWELS or rng.random()<0.35) else MATRAS[rng.integers(1,len(MATRAS))]
            st=augment(compose_strokes(b,m),rng)
            X.append(render(st,rng.uniform(1.0,2.0))); yb.append(BASES.index(b)); ym.append(MATRAS.index(m))
    for i in range(n_synth_per*6):
        X.append(render(augment(scribble(rng),rng),rng.uniform(1.0,2.0))); yb.append(NOT); ym.append(0)
    return np.array(X,np.float32),np.array(yb),np.array(ym)
if __name__=='__main__':
    print(len(BASES),'bases',len(MATRAS),'matras',[b for b in BASES if b not in H])
    Xtr,btr,mtr=make('Train',1700,800,1); print('train',Xtr.shape,flush=True)
    Xte,bte,mte=make('Test',300,100,2); print('test',Xte.shape)
    np.savez_compressed('./work/hindi.npz',Xtr=Xtr,btr=btr,mtr=mtr,Xte=Xte,bte=bte,mte=mte)

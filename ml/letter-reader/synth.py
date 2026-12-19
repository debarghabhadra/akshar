import re,math,numpy as np,sys
sys.path.insert(0,'.')
from render import render
src=open('../../app/src/main/java/com/aksharlens/ui/practise/trace/TraceGuides.kt').read()
G={}
for m in re.finditer(r'"([a-z])" to listOf\((.*?)\n        \),',src,re.S):
    G[m.group(1)]=[[ (a,b) for a,b in zip(*[iter([float(v) for v in re.findall(r'[-\d.]+',s)])]*2)] for s in re.findall(r's\(([^)]*)\)',m.group(2))]
G_ALT={'a':[[[(0.15,0.22),(0.3,0.07),(0.5,0.02),(0.7,0.07),(0.82,0.2),(0.85,0.4),(0.85,0.7),(0.87,0.9),(0.95,1)],[(0.85,0.48),(0.6,0.48),(0.35,0.53),(0.15,0.65),(0.08,0.8),(0.15,0.93),(0.35,0.99),(0.6,0.95),(0.85,0.82)]]]}
def densify(st,n=6):
    o=[]
    for a,b in zip(st,st[1:]):
        for i in range(n): o.append((a[0]+(b[0]-a[0])*i/n,a[1]+(b[1]-a[1])*i/n))
    return o+[st[-1]]
def wobble(st,rng,amp):
    st=densify(st); n=len(st)
    if n<3: return st
    f=rng.uniform(1,4); ph=rng.uniform(0,6.3,2)
    return [(x+amp*math.sin(f*i/n*6.28+ph[0])+rng.normal(0,amp*0.25),y+amp*math.sin(f*i/n*6.28+ph[1])+rng.normal(0,amp*0.25)) for i,(x,y) in enumerate(st)]
def augment(strokes,rng):
    sl=rng.uniform(-0.25,0.3); sx=rng.uniform(0.75,1.3); rot=rng.uniform(-0.2,0.2)
    c,s=math.cos(rot),math.sin(rot); out=[]
    for st in strokes:
        dx,dy=rng.normal(0,0.04,2)
        st=[(x+dx,y+dy) for x,y in st]
        # overshoot/undershoot ends
        st=wobble(st,rng,rng.uniform(0.005,0.03))
        st=[((x-(y-.5)*sl)*sx,y) for x,y in st]
        out.append([(x*c-y*s,x*s+y*c) for x,y in st])
    return out
def scribble(rng):
    kind=rng.integers(0,5)
    if kind==0:  # zigzag
        n=rng.integers(4,10); return [[(i/n,float(rng.uniform(0,1)) if i%2 else float(rng.uniform(0,.3))) for i in range(n+1)]]
    if kind==1:  # spiral / circles over and over
        t=np.linspace(0,rng.uniform(3,6)*6.28,120); r=np.linspace(.1,.5,120)*rng.uniform(.6,1)
        return [list(zip(.5+r*np.cos(t)+t*rng.uniform(0,.02),.5+r*np.sin(t)))]
    if kind==2:  # random walk
        p=np.cumsum(rng.normal(0,.1,(rng.integers(30,80),2)),0); return [list(map(tuple,p))]
    if kind==3:  # many random strokes
        return [[tuple(rng.uniform(0,1,2)),tuple(rng.uniform(0,1,2))] for _ in range(rng.integers(4,9))]
    # wavy line
    t=np.linspace(0,1,60); return [list(zip(t,.5+.15*np.sin(t*rng.uniform(10,30))))]
def make(n_per,seed=0):
    rng=np.random.default_rng(seed); X=[];y=[]
    letters=sorted(G)
    for li,l in enumerate(letters):
        shapes=[G[l]]+G_ALT.get(l,[])
        for i in range(n_per):
            st=augment(shapes[i%len(shapes)],rng)
            X.append(render(st,rng.uniform(1.2,2.3)));y.append(li)
    for i in range(n_per*2):
        X.append(render(augment(scribble(rng),rng),rng.uniform(1.2,2.3)));y.append(26)
    return np.array(X,np.float32),np.array(y)
if __name__=='__main__':
    print(sorted(G), len(G))
    X,y=make(int(sys.argv[1]) if len(sys.argv)>1 else 400)
    np.savez_compressed('./work/synth.npz',X=X,y=y); print(X.shape)
    for i in [0,400*6,400*26+3]:
        print('\n'.join(''.join('#' if v>.5 else ('+' if v>.1 else '.') for v in r) for r in X[i]),y[i])

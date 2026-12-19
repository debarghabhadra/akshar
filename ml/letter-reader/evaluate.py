"""Evaluate both readers + decision rules. Real ink: L1 lines from the Collect letters page."""
import numpy as np, tensorflow as tf, sys, json
sys.path.insert(0,'.')
from render import render
from points import from_strokes
C=[chr(97+i) for i in range(26)]+['#']
LOOK={('b','d'),('p','q'),('m','w'),('n','u')}
def swap(a,b): return (a,b) in LOOK or (b,a) in LOOK
def decide(p,e,acceptMin=.10,otherRatio=6,otherMin=.70,swapRatio=1.5,scribbleMin=.5):
    order=np.argsort(-p); top=order[0]; tl=[i for i in order if i<26][0]
    if C[top]=='#' and p[top]>=scribbleMin: return None
    ei=C.index(e)
    if tl==ei: return e
    pe,pt=p[ei],p[tl]
    if swap(e,C[tl]) and pt>=swapRatio*pe: return C[tl]
    if pt>=otherMin and pt>=otherRatio*pe: return C[tl]
    if pe>=acceptMin: return e
    return None
def load_models():
    pic=tf.keras.models.load_model('./work/cnn.keras'); pth=tf.keras.models.load_model('./work/path.keras'); return pic,pth
def probs(models,strokes_list,w=0.6):
    pic,pth=models
    imgs=np.array([[render(s,r) for r in (1.4,1.7,2.1)] for s in strokes_list],np.float32)
    a=pic.predict(imgs.reshape(-1,28,28,1),verbose=0).reshape(len(strokes_list),3,27).mean(1)
    f=[]
    for s in strokes_list:
        P,A=from_strokes(s); f.append(np.concatenate([P.reshape(-1),[A]]))
    b=pth.predict(np.array(f,np.float32),verbose=0)
    return w*a+(1-w)*b,a,b
def parse_L1(text):
    out=[]
    for line in text.splitlines():
        parts=line.strip().split('\t')
        if len(parts)!=4 or parts[0]!='L1': continue
        strokes=[[tuple(map(float,p.split(','))) for p in st.strip().split(' ') if ',' in p] for st in parts[3].split('|') if st.strip()]
        out.append((parts[1],strokes))
    return out

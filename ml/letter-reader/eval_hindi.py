import numpy as np,tensorflow as tf,sys
sys.path.insert(0,'.')
D=np.load('./work/hindi.npz')
VOWELS=['अ','आ','इ','ई','उ','ऊ','ऋ','ए','ऐ','ओ','औ']
CONS=['क','ख','ग','घ','ङ','च','छ','ज','झ','ञ','ट','ठ','ड','ढ','ण','त','थ','द','ध','न','प','फ','ब','भ','म','य','र','ल','व','श','ष','स','ह','क्ष','त्र','ज्ञ']
BASES=VOWELS+CONS+['श्र','ड़','ढ़']; MATRAS=['','ा','ि','ी','ु','ू','ृ','े','ै','ो','ौ']
LOOK={('घ','ध'),('भ','म'),('ब','व'),('प','ष'),('थ','य')}; MP=[('ि','ी'),('ु','ू'),('े','ै'),('ो','ौ')]
def pick(p,meant,swap,am=.1,ratio=6,omin=.7,sr=1.5):
    top=int(np.argmax(p))
    if top==meant: return meant
    pe,pt=p[meant],p[top]
    if swap(top) and pt>=sr*pe: return top
    if pt>=omin and pt>=ratio*pe: return top
    if pe>=am: return meant
    return None
def decide(pb,pm,b,m):
    if pb[len(BASES)]>=.5 and pb[len(BASES)]==pb.max(): return None
    bb=pick(pb[:len(BASES)+1],b,lambda o: o<len(BASES) and ((BASES[b],BASES[o]) in LOOK or (BASES[o],BASES[b]) in LOOK))
    if bb is None: return None
    pair=[q for q in MP if MATRAS[m] in q]
    mm=pick(pm,m,lambda o: o==0 or (pair and MATRAS[o] in pair[0]))
    if mm is None: return None
    if BASES[bb] in VOWELS: mm=0
    return (bb,mm)
m=tf.keras.models.load_model('./work/hindi.keras')
X=D['Xte']; B=D['bte']; M=D['mte']
pb,pm=m.predict(X[...,None],verbose=0,batch_size=512)
real=np.arange(len(B))<36*300  # first part of the test set = DHCD test writers
letters=B<len(BASES)
def rate(mask):
    ok=[decide(pb[i],pm[i],B[i],M[i])==(B[i],(0 if BASES[B[i]] in VOWELS else M[i])) for i in np.nonzero(mask)[0]]; return np.mean(ok),len(ok)
print('base open read',np.mean(pb[letters].argmax(1)==B[letters]),'matra open read',np.mean(pm[letters].argmax(1)==M[letters]))
print('meant akshara counts: real-hand consonants',rate(real&letters),'synthetic',rate(~real&letters))
# short/long matra swaps caught: meant the partner matra
sw=[i for i in np.nonzero(letters&(M>0))[0] if any(MATRAS[M[i]] in q for q in MP)]
c=np.mean([decide(pb[i],pm[i],B[i],MATRAS.index([x for x in [q for q in MP if MATRAS[M[i]] in q][0] if x!=MATRAS[M[i]]][0]))!=(B[i],MATRAS.index([x for x in [q for q in MP if MATRAS[M[i]] in q][0] if x!=MATRAS[M[i]]][0])) for i in sw])
print('short/long matra swap caught',c,len(sw))
mi=[i for i in np.nonzero(letters&(M==0))[0] if BASES[B[i]] not in VOWELS]
print('left-out matra caught',np.mean([decide(pb[i],pm[i],B[i],2)!=(B[i],2) for i in mi]),len(mi))
lk={a:b for a,b in LOOK}; lk.update({b:a for a,b in LOOK})
ls=[i for i in np.nonzero(letters)[0] if BASES[B[i]] in lk]
print('look-alike letter swap caught',np.mean([decide(pb[i],pm[i],BASES.index(lk[BASES[B[i]]]),M[i])!=(BASES.index(lk[BASES[B[i]]]),M[i]) for i in ls]),len(ls))
sc=np.nonzero(~letters)[0]; print('scribbles not accepted',np.mean([decide(pb[i],pm[i],0,0) is None for i in sc]),len(sc))

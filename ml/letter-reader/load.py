import gzip,numpy as np
def idx(p):
    with gzip.open(p) as f: d=f.read()
    if d[2]==8 and d[3]==3:
        n=int.from_bytes(d[4:8],'big');return np.frombuffer(d,np.uint8,offset=16).reshape(n,28,28).transpose(0,2,1)
    return np.frombuffer(d,np.uint8,offset=8)
def letters(split):
    X=idx(f'./data/emnist/gzip/emnist-byclass-{split}-images-idx3-ubyte.gz');y=idx(f'./data/emnist/gzip/emnist-byclass-{split}-labels-idx1-ubyte.gz')
    m=y>=10; X=X[m]; y=y[m]; y=np.where(y>=36,y-36,y-10)  # case merged a-z
    return X,y.astype(np.int64)
if __name__=='__main__':
    X,y=letters('train');print(X.shape,np.bincount(y))
    np.savez_compressed('./work/emnist_letters.npz',Xtr=X,ytr=y,**dict(zip(['Xte','yte'],letters('test'))))
    # stroke width estimate
    b=(X[:2000]>128)
    from scipy.ndimage import binary_erosion
    print('ink px mean',b.sum((1,2)).mean())
    for i in range(3):
        print('\n'.join(''.join('#' if v>128 else ('+' if v>40 else '.') for v in r) for r in X[i]),y[i])

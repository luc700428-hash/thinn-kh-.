"""Turns ten-minute radar (ref/*.npz) and gauges (gau/*.pkl) into set.npz: what was known at each gauge, without the
gauge itself, and what it then measured. Build now.c first: gcc -O3 -march=native -ffast-math -shared -fPIC -o now.so now.c -lm"""
import numpy as np,pickle,glob,ctypes,datetime as D,os,sys,time
from numpy.ctypeslib import ndpointer as P
c=ctypes.CDLL('./now.so'); F=ctypes.c_float; fa=P(np.float32,flags='C'); 
c.motion.argtypes=[P(np.int8,flags='C'),ctypes.c_int,ctypes.c_int,fa,fa,fa,fa]
c.features.argtypes=[P(np.int8,flags='C'),ctypes.c_int,fa,fa,ctypes.c_int,ctypes.c_int,fa,fa,ctypes.c_int,fa,fa,fa,fa,ctypes.c_int,fa,fa]
STEP=12; LE=np.array([10,20,30,40,60,80,100,120],np.float32)
def key(t): return t.strftime('%Y%m%d%H%M')
def frame(t):
    n='ref/'+key(t)+'.npz'
    if not os.path.exists(n): return None
    q=np.load(n)['q']; return q[200:680,240:720]      # 20.5..26.5 N, 118..124 E
def gauges():
    fs=sorted(glob.glob('gau/*.pkl')); T=[D.datetime.strptime(f[4:16],'%Y%m%d%H%M') for f in fs]; ids={}; rows=[]
    for f in fs:
        r=pickle.load(open(f,'rb')); rows.append(r)
        for x in r: ids.setdefault(x[0],(len(ids),x[2],x[3]))
    S=len(ids); A=np.full((len(T),S),np.nan,np.float32); B=np.full((len(T),S),np.nan,np.float32)
    for k,(t,r) in enumerate(zip(T,rows)):
        hm=t.strftime('%H:%M')
        for x in r:
            if x[4]==hm:
                if x[5]>=0: A[k,ids[x[0]][0]]=x[5]
                if x[6]>=0: B[k,ids[x[0]][0]]=x[6]
    la=np.array([v[1] for v in ids.values()]); lo=np.array([v[2] for v in ids.values()]); return T,A,B,la,lo,list(ids)
def cell(la,lo): return ((lo-.0084-118)/.0125).astype(np.float32), ((la+.0017-20.5)/.0125).astype(np.float32)
def flow(fr):
    n=480//STEP; V=[np.zeros(n*n,np.float32) for _ in range(3)]; G=np.zeros(2,np.float32); c.motion(np.ascontiguousarray(fr),len(fr),STEP,V[0],V[1],V[2],G); return V,G
def feats(fr,V,sx,sy,gx,gy,g10,g60,leads=LE):
    o=np.zeros((len(sx),len(leads),24),np.float32); c.features(np.ascontiguousarray(fr),len(fr),V[0],V[1],STEP,len(sx),sx,sy,len(gx),gx,gy,g10,g60,len(leads),leads,o); return o
if __name__=='__main__':
    T,A,B,la,lo,ids=gauges(); ix={t:i for i,t in enumerate(T)}; print(len(T),A.shape,np.nanmean(A>=.5)); X=[];Y=[];M=[]; s=time.time(); rng=np.random.default_rng(1); gx,gy=cell(la,lo)
    every=int(sys.argv[1]) if len(sys.argv)>1 else 2
    for i,t in enumerate(T[::every]):
        i0=ix[t]; fr=[frame(t-D.timedelta(minutes=10*k)) for k in range(4)]
        if any(f is None for f in fr) or i0+15>=len(T) or T[i0+15]-t!=D.timedelta(minutes=150): continue
        fr=np.stack(fr); V,G=flow(fr); ok=~np.isnan(A[i0])&~np.isnan(B[i0]); gi=np.where(ok)[0]; pick=np.sort(rng.choice(gi,min(350,len(gi)),replace=False))
        x=feats(fr,V,gx[pick],gy[pick],gx[gi],gy[gi],A[i0,gi],B[i0,gi])
        fut=A[i0-1:i0+16][:,pick]   # index 1 = now
        X.append(x); Y.append(fut.T); M.append(np.c_[np.full(len(pick),i0),pick])
        if i%100==0: print(t,G,round(time.time()-s,1),flush=True)
    np.savez('set.npz',X=np.concatenate(X),Y=np.concatenate(Y),M=np.concatenate(M)); print(sum(len(x) for x in X),time.time()-s)

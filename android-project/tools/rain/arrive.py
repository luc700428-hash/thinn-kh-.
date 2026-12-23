import pickle; from fast import *
rng=np.random.default_rng(0); out={}
def look(q,x,y,r=1): # share >=18 in a 3x3 round each point
    xi=np.clip(np.round(x).astype(int),2,477); yi=np.clip(np.round(y).astype(int),2,477); return sum((q[yi+b,xi+a]>=18) for a in (-1,0,1) for b in (-1,0,1))/9
rows=[]
for s in SITE:
    ts=[a[0] for a in FR[s]]; px=((SITE[s][0]-118)/.0125+rng.uniform(-70,70,1500)); py=((SITE[s][1]-20.5)/.0125+rng.uniform(-64,64,1500)); hist=np.array([look(G[(s,t)],px,py) for t in ts]); seen=np.array([G[(s,ts[0])][np.round(py).astype(int),np.round(px).astype(int)]>-128])[0]
    for i in range(12,len(ts)-28,4):
        now=ts[i]+D.timedelta(minutes=3); t=(now-D.timedelta(minutes=7)); t=t.replace(minute=t.minute//10*10,second=0); fr=[frame(t-D.timedelta(minutes=10*j)) for j in range(4)]
        if any(f is None for f in fr): continue
        V,_=flow(np.stack(fr)); lead=np.array([(ts[i+k]-now).total_seconds()/60 for k in range(2,28)]); true=hist[i+2:i+28]>=.5; dry=(hist[i-1:i+2]<.2).all(0)&seen
        first=np.where(true.any(0),lead[true.argmax(0)],99)
        # what the moved pictures say: nearest echo of 18 dBZ or more on its way
        mins=np.arange(0,46,1.); 
        for nm,q,age in (('mosaic',fr[0],(now-t).total_seconds()/60),('fast',G[(s,ts[i])],3.)):
            hit=np.full(len(px),99.)
            X=np.zeros((2,len(px))); X[0]=px; X[1]=py; m=np.float32
            fxv=V[0].reshape(40,40); fyv=V[1].reshape(40,40); import cv2
            U=fx(V[0]); W=fx(V[1]); x=px.copy(); y=py.copy()
            def st(x,y,d): xi=np.clip(x,0,479).astype(int); yi=np.clip(y,0,479).astype(int); return x-U[yi,xi]*d/10,y-W[yi,xi]*d/10
            for _ in range(int(age)): x,y=st(x,y,1)
            run=np.zeros(len(px))
            for mm in mins: ok=look(q,x,y)>=.5; hit=np.where((hit==99)&ok,mm,hit); x,y=st(x,y,1)
            sel=dry&(hit>=5)&(hit<=45); rows+= [(nm,h,f) for h,f in zip(hit[sel],first[sel])]
import collections
for nm in ('mosaic','fast'):
    for a,b in ((5,15),(15,30),(30,45)):
        r=np.array([(h,f) for n_,h,f in rows if n_==nm and a<=h<b]); 
        if len(r)==0: continue
        came=r[:,1]<99; e=np.abs(r[:,1]-r[:,0]); print(nm,f'said in {a}-{b} min: n {len(r)}, echo came within 55 min {came.mean():.2f}; of all: within 5 min {(e<=5).mean():.2f}, 10 min {(e<=10).mean():.2f}, 20 min {(e<=20).mean():.2f} | of those that came: 5 min {(e[came]<=5).mean():.2f}, 10 min {(e[came]<=10).mean():.2f}, 20 {(e[came]<=20).mean():.2f}')

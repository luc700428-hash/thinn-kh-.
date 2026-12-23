import pickle,cv2; from data import *; from rrd import SITE,togrid,levels
FR,G=pickle.load(open('rr.pkl','rb')); n=40; ys,xs=np.mgrid[0:480,0:480].astype(np.float32)
def fx(V): return cv2.resize(V.reshape(n,n),(480,480))
def move(q,U,Vv,mins):
    mx,my=xs.copy(),ys.copy(); k=max(1,int(round(abs(mins)/5)))
    for _ in range(k): u=cv2.remap(U,mx,my,1); v=cv2.remap(Vv,mx,my,1); mx-=u*mins/10/k; my-=v*mins/10/k
    return cv2.remap(q,mx,my,1,borderValue=-10)
def rr(s,t): return min(FR[s],key=lambda a:abs((a[0]-t).total_seconds()))[0]
yy,xx=np.mgrid[0:480,0:480]; tot={}
for k in (range(0,33) if __name__=="__main__" else []):
    t=D.datetime(2026,12,23,8,0)+D.timedelta(minutes=10*k); fr=[frame(t-D.timedelta(minutes=10*j)) for j in range(4)]; fu={L:frame(t+D.timedelta(minutes=L)) for L in (10,20,30)}
    if any(f is None for f in fr+list(fu.values())): continue
    V,_=flow(np.stack(fr)); U,Vv=fx(V[0]),fx(V[1]); q=np.maximum(fr[0],-10).astype(np.float32)
    up=move(q,U,Vv,6); 
    for wgt in (.5,1.):
        cor=np.zeros((480,480),np.float32); cnt=np.zeros((480,480),np.float32)
        for s in SITE:
            a=G[(s,rr(s,t))]; b=G[(s,rr(s,t+D.timedelta(minutes=6)))]; ok=(a>-128)&(b>-128); r=np.hypot((118+.0125*xx-SITE[s][0])*101.6,(20.5+.0125*yy-SITE[s][1])*110.6); w=ok*np.clip((120-r)/40,0,1); A0=move(np.maximum(a,-10).astype(np.float32),U,Vv,6); B0=np.maximum(b,-10).astype(np.float32); d=cv2.GaussianBlur(B0-A0,(0,0),1.2); cor+=w*d; cnt+=w
        up2=np.where(cnt>0,up+wgt*cor/np.maximum(cnt,1),up); cov=cnt>.3
        for L in (10,20,30):
            o=fu[L]>=18
            for nm,x in (('mosaic only',move(up,U,Vv,L-6)),(f'with fast radar {wgt}',move(up2,U,Vv,L-6))): p=x>=18; z=tot.setdefault((L,nm),np.zeros(3)); z+=[(p&o&cov).sum(),(p&~o&cov).sum(),(~p&o&cov).sum()] if not (nm=='mosaic only' and wgt==1.) else 0
for k,v in sorted(tot.items()): print(k,round(v[0]/v.sum(),3))

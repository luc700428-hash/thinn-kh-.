import fit,ref,sys;from fit import *;from ev2 import cmax
P=(8,.3)
ref.fit.feats=None
def setf():
    fit.feats=lambda M,R,H,p:np.c_[np.ones_like(M),M-5.5,np.log10(base(M,R,H,p)/60),(M-5.5)*np.log10(base(M,R,H,p)/60),(base(M,R,H,p)-60)/100,(np.minimum(H,120)-20)/50]
setf();nS=len(sts);nE=len(ev);la=np.array([e['lat'] for e in ev]);lo_=np.array([e['lon'] for e in ev]);dep=np.array([e['h'] for e in ev]);mag=np.array([e['m'] for e in ev])
def expect(mu,sg=.62):
    a=(lo-mu)/sg;c=(hi-mu)/sg;Z=np.maximum(norm.cdf(c)-norm.cdf(a),1e-9);return mu+np.clip(sg*(norm.pdf(a)-norm.pdf(c))/Z,-3,3)
def mats(tr,b,s,v,X):
    m0=X@b+s[S];y=expect(m0+v[E]);r=y-m0;MR=np.full((nE,nS),np.nan);MR[E[tr],S[tr]]=r[tr];return m0,MR
def km2(i,j):return np.hypot((la[i]-la[j])*111,(lo_[i]-lo_[j])*101)
def corr(e,pool,MR,LX,LD,LM,lam):
    w=np.exp(-(km2(e,pool)/LX)**2-(((dep[e]-dep[pool]))/LD)**2-((mag[e]-mag[pool])/LM)**2);A=MR[pool];ok=~np.isnan(A);W=w[:,None]*ok;return np.nansum(np.where(ok,A,0)*W,0)/(W.sum(0)+lam)
if __name__=='__main__':
    rng=np.random.default_rng(1);fold=rng.permutation(nE)%6;K=[]
    for f in range(6):
        tr=np.where(fold[E]!=f)[0];b,s,v,sg,X=em(tr,P);K.append(mats(tr,b,s,v,X))
    def cv(par,name):
        mu=np.zeros(len(M))
        for f in range(6):
            m0,MR=K[f];pool=np.where(fold!=f)[0]
            for e in np.where(fold==f)[0]:
                q=E==e;mu[q]=m0[q]+(corr(e,pool,MR,*par)[S[q]] if par else 0)
        err=np.where(G>0,mu-(np.clip(lo,-1,6.8)+np.clip(hi,0,7))/2,0);print(name,par,'station rms',round(np.sqrt(np.mean(err[G>0]**2)),3));return mu
    m=cv(None,'base');report(cmax(m,.55,.6),'base')
    best=None
    for par in((30,15,1.5,1.),(40,15,1.5,1.),(40,20,2,1.),(60,15,1.5,1.),(60,25,2,2.),(25,12,1.5,.7),(40,12,2,.7)):
        m=cv(par,'path');report(cmax(m,.5,.6),'path')
    # with the first stations telling, on top
    m=cv((40,15,1.5,1.),'path');obs=(np.clip(lo,-1,7)+np.clip(hi,-1,7.2))/2
    for e in range(nE):
        w=np.where(E==e)[0];w=w[np.argsort(np.hypot(R[w],H[w]))];n=w[:15];d=np.where(G[n]==0,np.minimum(.2-m[n],0),obs[n]-m[n]);m[w]+=np.clip(np.clip(d,-2,2).sum()/(len(n)+3.3),-.3,1.5)
    report(cmax(m,.5,.6),'live')

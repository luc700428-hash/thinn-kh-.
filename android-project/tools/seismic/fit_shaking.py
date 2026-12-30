import json,numpy as np
from scipy.stats import norm
A=np.load('rows.npy');ev=json.load(open('evs.json'));sts=json.load(open('sts.json'))
E,S,M,R,H,G=A.T;E=E.astype(int);S=S.astype(int);G=G.astype(int);yr=np.array([int(e['id'].split('-')[1])*100+int(e['id'].split('-')[2][:2]) for e in ev])
LO=np.array([-9,.5,1.5,2.5,3.5,4.5,5,5.5,6,6.5]);HI=np.array([.5,1.5,2.5,3.5,4.5,5,5.5,6,6.5,12.])
lo=LO[G].copy();hi=HI[G].copy();old=yr[E]<202001;hi[old&(G==5)]=5.5;lo[old&(G==7)]=5.5;hi[old&(G==7)]=6.5;hi[old&(G==6)]=6.5
def grade(x):return np.searchsorted([.5,1.5,2.5,3.5,4.5,5,5.5,6,6.5],x,'right')
def base(M,R,H,p):
    # near-source saturation that grows with the size of the rupture
    r=np.sqrt(R**2+H**2+(p[0]*10**(p[1]*(M-6)))**2);return r
def feats(M,R,H,p):
    r=base(M,R,H,p);D=np.minimum(H,120)
    return np.c_[np.ones_like(M),M-5.5,np.log10(r/60),(M-5.5)*np.log10(r/60),(r-60)/100,(D-20)/50,np.maximum(M-6.2,0)]
def em(tr,p,it=25,lamS=1.5,lamE=1.5,evt=True):
    X=feats(M,R,H,p);k=X.shape[1];nS=len(sts);nE=len(ev);b=np.zeros(k);b[:3]=[2.5,2,-3.4];s=np.zeros(nS);v=np.zeros(nE);sg=.6;t=tr
    for q in range(it):
        mu=X[t]@b+s[S[t]]+v[E[t]];a=(lo[t]-mu)/sg;c=(hi[t]-mu)/sg;Z=np.maximum(norm.cdf(c)-norm.cdf(a),1e-12);d=(norm.pdf(a)-norm.pdf(c))/Z
        y=mu+sg*d;far=Z<=1e-11;y=np.where(far,np.clip(mu,lo[t],hi[t]),y)
        for _ in range(4):
            y0=y-s[S[t]]-v[E[t]];b=np.linalg.solve(X[t].T@X[t]+1e-3*np.eye(k),X[t].T@y0)
            f=y-X[t]@b;s=np.bincount(S[t],f-v[E[t]],nS)/(np.bincount(S[t],minlength=nS)+lamS*4);v=np.bincount(E[t],f-s[S[t]],nE)/(np.bincount(E[t],minlength=nE)+lamE)
        vv=1+(a*norm.pdf(np.clip(a,-9,9))-c*norm.pdf(np.clip(c,-9,9)))/Z-d**2
        sg=np.sqrt(np.clip(np.mean((y-X[t]@b-s[S[t]]-v[E[t]])**2)+sg**2*np.clip(np.mean(np.clip(vv,0,1)),.02,1),.05,1))
    return b,s,v,sg,X
C=np.array([c[2] for c in sts]);cn=sorted(set(C))
def counties(mu,which,shift=0.):
    out=[]
    for e in which:
        q=np.where(E==e)[0]
        for c in cn:
            z=q[C[S[q]]==c]
            if len(z):out.append((e,c,mu[z].max()+shift,G[z].max(),M[z[0]]))
    return out
def report(rows,name):
    P=grade(np.array([r[2] for r in rows]));T=np.array([r[3] for r in rows]);m=np.array([r[4] for r in rows]);oldy=np.array([yr[r[0]]<202001 for r in rows]);P=np.where(oldy&(P==6),5,P);P=np.where(oldy&(P==8),7,P)
    for lab,w in(('all',(T>0)|(P>0)),('real>=3',T>=3),('real>=4',T>=4),('real>=5',T>=5),('M>=6',(m>=6)&((T>0)|(P>0)))):
        d=P[w]-T[w];print(f'{name:9s} {lab:8s} n {w.sum():5d} exact {np.mean(d==0)*100:4.0f}% within1 {np.mean(abs(d)<=1)*100:4.0f}% too low>=2 {np.mean(d<=-2)*100:4.1f}% too high>=2 {np.mean(d>=2)*100:4.1f}%  mean {d.mean():+.2f}')
if __name__=='__main__':
    r0=np.maximum(np.hypot(R,H),10);cur=2*np.log10(1.657*np.exp(1.533*np.minimum(M,7.5))*r0**-1.607)+.7
    rng=np.random.default_rng(1);fold=rng.permutation(len(ev))%6
    report(counties(cur,range(len(ev))),'now')
    for p in((8,.3),(8,.45),(12,.4),(5,.5)):
        mu=np.zeros(len(M));sgs=[]
        for f in range(6):
            tr=np.where(fold[E]!=f)[0];b,s,v,sg,X=em(tr,p);te=fold[E]==f;mu[te]=(X@b+s[S])[te];sgs.append(sg)
        print(p,'sigma',np.round(np.mean(sgs),3),'event sd',np.round(np.std(v[v!=0]),2));report(counties(mu,range(len(ev))),'new')
    np.save('mu.npy',mu);print(b)

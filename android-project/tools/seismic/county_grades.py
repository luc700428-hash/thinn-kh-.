from fit import *
def cmax(mu,sg,q):
    out=[];gx=np.linspace(-3,8,551)
    for e in range(len(ev)):
        w=np.where(E==e)[0];cc=C[S[w]]
        for c in np.unique(cc):
            z=w[cc==c];F=norm.cdf((gx[:,None]-mu[z][None])/sg).prod(1);x=np.interp(q,F,gx);out.append((e,c,x,G[z].max(),M[z[0]]))
    return out
rng=np.random.default_rng(1);fold=rng.permutation(len(ev))%6;mu=np.zeros(len(M));p=(8,.45);SS={}
for f in range(6):
    b,s,v,sg,X=em(np.where(fold[E]!=f)[0],p);te=fold[E]==f;mu[te]=(X@b+s[S])[te]
print('sigma',sg)
for w in(.45,.55):
    for q in(.4,.5,.6):print('within sd',w,'q',q);report(cmax(mu,w,q),'new')
# with the first stations that have already felt it (the 8 nearest) telling how strong this one is
obs=(np.clip(lo,-1,7)+np.clip(hi,-1,7.2))/2;obs[G==0]=np.nan
for K in(4,8,15):
    m2=mu.copy()
    for e in range(len(ev)):
        w=np.where(E==e)[0];w=w[np.argsort(np.hypot(R[w],H[w]))];n=w[:K];d=obs[n]-mu[n];d=np.where(np.isnan(d),np.minimum(0.2-mu[n],0),d);t=np.sum(d)/(len(d)+.40/.33**2*.9);m2[w]+=t
    print('after the nearest',K);
    res=[r for r in cmax(m2,.5,.5)];report(res,'live')

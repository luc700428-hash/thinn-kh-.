import fit;from fit import *
from ev2 import cmax
import sys
def run(p,last):
    fit.feats=lambda M,R,H,p:(lambda X:X if last else X[:,:-1])(np.c_[np.ones_like(M),M-5.5,np.log10(base(M,R,H,p)/60),(M-5.5)*np.log10(base(M,R,H,p)/60),(base(M,R,H,p)-60)/100,(np.minimum(H,120)-20)/50,np.maximum(M-6.2,0)])
    rng=np.random.default_rng(1);fold=rng.permutation(len(ev))%6;mu=np.zeros(len(M))
    for f in range(6):
        b,s,v,sg,X=em(np.where(fold[E]!=f)[0],p);te=fold[E]==f;mu[te]=(X@b+s[S])[te]
    b,s,v,sg,X=em(np.arange(len(M)),p);g=[]
    for h in(5.,20.,60.,100.):
        for r in(0.,20,50,100,200,400):
            m=np.arange(3,8.01,.1);x=fit.feats(m,np.full(len(m),r),np.full(len(m),h),p)@b;g.append(np.diff(x).min()*10)
    print('=====',p,last,'least growth per magnitude',round(min(g),2),np.round(b,4));report(cmax(mu,.55,.6),'cv');return b,s
if __name__=='__main__':
    for p in((8,.45),(8,.3),(6,.3),(6,.2),(10,.2)):
        for last in(True,False):run(p,last)

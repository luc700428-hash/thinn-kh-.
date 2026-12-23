"""Fits the two small nets of RainNowcast on set.npz (data.py) and writes net.npz and net_radar.npz.
Skill is measured by day: `python3 final.py check` leaves out every third day in turn."""
import sys,warnings; import numpy as np; warnings.filterwarnings('ignore')
from sklearn.neural_network import MLPClassifier
lg=lambda p: np.log(p/(1-p))
def phi(x):
    a0,f12,f18,f24,f32,c0,tr,lgw,en,hn,eff,dr,c18,L,eff2,dr2,am,am6,n1,n16,zl,fl,e0,e18=[x[:,i] for i in range(24)]; s=np.sqrt
    return np.c_[s(a0),f12,f18,f24,f32,s(c0),tr,s(lgw),s(en),s(hn),lg(np.clip(eff,.02,.98)),lg(np.clip(dr,.005,.9)),c18,lg(np.clip(eff2,.02,.98)),lg(np.clip(dr2,.005,.9)),np.log1p(3*am),np.log1p(am6),s(n1),s(n16),s(zl),fl,s(e0),e18,L/60]
RADAR=[0,1,2,3,4,5,6,12,19,20,21,22,23]; LEADS=[10,20,30,40,60,80,100,120]
def table():
    z=np.load('set.npz'); X=z['X']; Y=np.nan_to_num(z['Y']); F=np.concatenate([phi(X[:,i]) for i in range(8)])
    # rain at a gauge: a tip (0.5 mm) within twenty minutes either side
    return F,np.concatenate([Y[:,L//10:L//10+4].sum(1)>=.5 for L in LEADS]),np.tile(z['M'][:,0]//144,8),np.repeat(LEADS,len(X))
def net(size,it): return MLPClassifier(size,activation='tanh',alpha=.02,batch_size=4096,learning_rate_init=.003,max_iter=it,random_state=1)
if __name__=='__main__':
    F,y,day,lead=table()
    if 'check' in sys.argv:
        p=np.zeros(len(y))
        for k in range(3): te=day%3==k; mu=F[~te].mean(0); sd=F[~te].std(0)+1e-6; p[te]=net((20,10),12).fit((F[~te]-mu)/sd,y[~te]).predict_proba((F[te]-mu)/sd)[:,1]
        for L in LEADS:
            q=lead==L
            for t in (.36,.5): s=p[q]>=t; print(L,'min, said from',t,'right',round(y[q][s].mean(),2),'caught',round(s[y[q]].mean(),2))
    else:
        for name,cols,size in (('net.npz',list(range(24)),(20,10)),('net_radar.npz',RADAR,(14,8))):
            G=F[:,cols]; mu=G.mean(0); sd=G.std(0)+1e-6; n=net(size,20).fit((G-mu)/sd,y); np.savez(name,mu=mu,sd=sd,w0=n.coefs_[0],w1=n.coefs_[1],w2=n.coefs_[2],b0=n.intercepts_[0],b1=n.intercepts_[1],b2=n.intercepts_[2])

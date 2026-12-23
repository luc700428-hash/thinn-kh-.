"""Old answer and new at the same places and times. same.npy: per case time, place, the twelve chances (10 to 120 min),
the nine quarter hours of the 15-minute forecast, whether the old gauge rule said rain, and sixteen ten-minute amounts
of the gauge itself (never shown to either)."""
import numpy as np
R=np.load('same.npy'); p=R[:,2:14]; mm=R[:,14:23]; ob=R[:,23]>0; w=R[:,24:]   # w[0] ends at radar time, w[1] at now
def sc(n,q,y): h=(q&y).sum(); f=(q&~y).sum(); m=(~q&y).sum(); print(f'{n:40s} right when it says rain {h/max(1,h+f):.2f} | caught {h/max(1,h+m):.2f} | CSI {h/(h+f+m):.2f}')
y=w[:,0:4].sum(1)>=.5; print('NOW'); sc('old',(mm[:,0]>=.2)|ob,y); sc('new p>=.36',p[:,0]>=.36,y); sc('new p>=.5',p[:,0]>=.5,y); sc('new p>=.6',p[:,0]>=.6,y)
y2=w[:,:].sum(1)<.1; q=((mm[:,0]>=.2)|ob); print('says raining though not one drop in 3 h around: old',(q&y2).sum(),'new',((p[:,0]>=.5)&y2).sum(),'of',len(y))
print('WITHIN THE HOUR'); y=w[:,1:7].sum(1)>=.5; sc('old',(mm[:,:4]>=.2).any(1)|ob,y); sc('new',p[:,0:6].max(1)>=.4,y); sc('new .5',p[:,0:6].max(1)>=.5,y)
print('dry now, starts within the hour'); d=w[:,0:3].sum(1)<.1; y=w[:,3:8].sum(1)>=.5; o=(mm[:,1:5]>=.2).any(1); sc('old',o[d],y[d]); sc('new .3',(p[d][:,1:7].max(1)>=.3),y[d]); sc('new .4',(p[d][:,1:7].max(1)>=.4),y[d])
from sklearn.linear_model import LogisticRegression
lg=lambda p:np.log(np.clip(p,.001,.999)/(1-np.clip(p,.001,.999)))
for L in (0,3,5,8,11):
    y=w[:,L:L+4].sum(1)>=.5; m=np.sqrt(mm[:,min(8,round((L*10)/15))]); m2=np.sqrt(mm.max(1)); k=(R[:,0]//144).astype(int)%2; o=np.zeros(len(y)); 
    for a in (0,1): t=k!=a; q=LogisticRegression().fit(np.c_[lg(p[t,L]),m[t],m2[t]],y[t]); o[k==a]=q.predict_proba(np.c_[lg(p[k==a,L]),m[k==a],m2[k==a]])[:,1]
    c=lambda pp:max(((pp>=t)&y).sum()/((pp>=t)|y).sum() for t in np.arange(.1,.7,.02)); print('lead',L*10+10,'new',round(c(p[:,L]),3),'new+model',round(c(o),3),'brier',round(((p[:,L]-y)**2).mean(),4),round(((o-y)**2).mean(),4),q.coef_)

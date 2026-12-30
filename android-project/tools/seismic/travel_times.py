"""First arrivals through the CWB 1-D model (Chen 1995, in EPS 57, 809-823, Table 1): direct rays and head waves, flat layers."""
import numpy as np
TOP=np.array([0,2,4,9,13,17,25,30,35,50,70,90],float);VP=np.array([3.48,4.48,5.25,5.83,6.21,6.41,6.83,7.29,7.77,8.05,8.16,8.34]);VS=VP/1.73
def table(V,h,X):
    """Seconds from depth h to surface distances X (km)."""
    n=int(np.searchsorted(TOP,h,'right')-1);best=np.full(len(X),np.inf)
    th=[(TOP[i+1]-TOP[i]) for i in range(n)]+[h-TOP[n]];v=V[:n+1];th=np.array(th)
    # direct, by ray parameter
    if h<=0: best=np.minimum(best,X/V[0])
    else:
        vm=v[th>0].max();u=1-np.logspace(0,-9,4000);p=u/vm;c=np.sqrt(np.maximum(1-(p[:,None]*v)**2,1e-18));x=(th*p[:,None]*v/c).sum(1);t=(th/(v*c)).sum(1)
        best=np.minimum(best,np.interp(X,x,t,right=np.inf)) ; far=X>x[-1];best[far]=np.minimum(best[far],t[-1]+(X[far]-x[-1])/vm)
    # refracted along the top of a deeper layer m
    for m in range(n+1,len(TOP)):
        vm=V[m]
        if (V[:m]>=vm).any():continue
        down=np.array([0.]*m);
        for i in range(m):
            full=TOP[i+1]-TOP[i];down[i]=full if i>n else (TOP[n+1]-h if i==n else 0)
        up=np.array([TOP[i+1]-TOP[i] for i in range(m)]);s=down+up;q=np.sqrt(1-(V[:m]/vm)**2)
        xc=(s*(V[:m]/vm)/q).sum();t0=(s*q/V[:m]).sum();tt=t0+X/vm;best=np.where(X>=xc,np.minimum(best,tt),best)
    return best
if __name__=='__main__':
    X=np.array([0,10,30,60,100,150,200,300,400.])
    for h in(0,5,10,20,40,80):print(h,np.round(table(VS,h,X),1),np.round(table(VP,h,X),1))

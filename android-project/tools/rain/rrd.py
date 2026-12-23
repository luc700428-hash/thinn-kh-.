import numpy as np,glob,datetime as D,math
from PIL import Image; from dec import LV
SITE={'RCSL':(121.40,25.00),'RCNT':(120.58,24.14),'RCLY':(120.38,22.53)}
KEYS=np.array(sorted(LV)); VALS=np.array([LV[k] for k in KEYS])
def levels(path):
    a=np.array(Image.open(path).convert('RGB')).astype(np.int32); key=(a[...,0]<<16)|(a[...,1]<<8)|a[...,2]; i=np.clip(np.searchsorted(KEYS,key),0,65); lv=np.where(KEYS[i]==key,VALS[i],-2)
    r,g,b=a[...,0],a[...,1],a[...,2]; grey=(np.abs(r-g)<=2)&(np.abs(g-b)<=2); lv[(lv==-2)&grey&(r>=222)]=-1                    # sea and land, seen
    lv[(lv==-2)&~grey&(b>r+2)&(r>195)&(b-r<18)]=-3                                                                             # sectors it cannot see
    return lv
def togrid(lv,site,scale=.3008):
    lo0,la0=SITE[site]; j,i=np.mgrid[0:480,0:480]; lon=118+.0125*i; lat=20.5+.0125*j; x=(lon-lo0)*111.32*np.cos(np.radians((lat+la0)/2)); y=(lat-la0)*110.6; r=np.hypot(x,y); px=np.floor(500+x/scale).astype(int); py=np.floor(500-y/scale).astype(int); ok=(r<146)&(px>1)&(py>1)&(px<998)&(py<998)
    g=np.full((480,480),-128,int); P=np.stack([lv[np.clip(py+b,0,999),np.clip(px+a,0,999)] for a in (-1,0,1) for b in (-1,0,1)]); e=(P>=0).sum(0); n=(P==-1).sum(0); u=(P==-3).sum(0); m=np.where(P>=0,P,0).sum(0)/np.maximum(e,1)
    v=np.where((e>=n)&(e>=u)&(e>0),np.round(m),np.where(n>=u,np.where(n>0,-127,-126),-128)); g=np.where(ok,v,-128).astype(int)
    leg=((lon-lo0)*0+px>930)&(py>680)|(px<170)&(py>880)|(px>770)&(py<150)|(px<330)&(py<45); g[ok&leg]=-128; g[g==-126]=-127; return g.astype(np.int8),r
if __name__=='__main__':
    from data import frame
    for s in SITE:
        f=min(glob.glob(f'rr/{s}_*.png'),key=lambda f:abs((D.datetime.strptime(f[8:22],'%Y%m%d%H%M%S')-D.datetime(2026,12,23,12,46)).total_seconds())); lv=levels(f); q=frame(D.datetime(2026,12,23,12,50)).astype(int)
        for sc in (.297,.3,.303,.306):
            g,r=togrid(lv,s,sc); m=(g>-128)&(r<100); a=g>=10; b=q>=10; print(s,f[8:22],sc,'seen share',round((g[r<146]>-128).mean(),2),'IoU',round((a&b&m).sum()/max(1,((a|b)&m).sum()),3),'bias dBZ',round((g[a&b&m]-q[a&b&m]).mean(),1), 'radar',(a&m).sum(),'mosaic',(b&m).sum())

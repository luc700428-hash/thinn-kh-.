import numpy as np,datetime as D
from PIL import Image
BAR=[(0,255,255),(0,236,255),(0,218,255),(0,200,255),(0,182,255),(0,163,255),(0,145,255),(0,127,255),(0,109,255),(0,91,255),(0,72,255),(0,54,255),(0,36,255),(0,18,255),(0,0,255),(0,255,0),(0,244,0),(0,233,0),(0,222,0),(0,211,0),(0,200,0),(0,190,0),(0,180,0),(0,170,0),(0,160,0),(0,150,0),(51,171,0),(102,192,0),(153,213,0),(204,234,0),(255,255,0),(255,244,0),(255,233,0),(255,222,0),(255,211,0),(255,200,0),(255,184,0),(255,168,0),(255,152,0),(255,136,0),(255,120,0),(255,96,0),(255,72,0),(255,48,0),(255,24,0),(255,0,0),(244,0,0),(233,0,0),(222,0,0),(211,0,0),(200,0,0),(190,0,0),(180,0,0),(170,0,0),(160,0,0),(150,0,0),(171,0,51),(192,0,102),(213,0,153),(234,0,204),(255,0,255),(234,0,255),(213,0,255),(192,0,255),(171,0,255),(150,0,255)]
LV={(r<<16)|(g<<8)|b:i for i,(r,g,b) in enumerate(BAR)}; assert len(LV)==66
def decode(a):
    key=(a[...,0]<<16)|(a[...,1]<<8)|a[...,2]; lv=np.full(key.shape,-2,int)     # -2 printed ink, -1 nothing
    for k,v in LV.items(): lv[key==k]=v
    lv[(key==0xffffff)|(key==0xe5e5e5)]=-1; g=np.full((480,480),-1,int)
    for j in range(480):
        y=int(np.floor(1000-j*2.083333-.75+.5)); y=min(max(y,0),999)
        for i in range(480):
            x=min(max(int(np.floor(i*2.083333-.25+.5)),0),999); v=lv[y,x]
            if v==-2: b=lv[max(0,y-1):y+2,max(0,x-1):x+2].ravel(); e=np.sort(b[b>=0]); n=(b==-1).sum(); v=e[len(e)//2] if len(e) and len(e)>=n else (-1 if n else -2)
            g[j,i]=v
    # legends
    g[480-int(212/2.0833):, :int(345/2.0833)]=-1; g[480-int(72/2.0833):, int(765/2.0833):]=-1; g[:int(330/2.0833), int(930/2.0833):]=-1; g[:int(102/2.0833),:int(140/2.0833)]=-1
    for _ in range(4):
        w=np.argwhere(g==-2); h=g.copy()
        if not len(w): break
        for j,i in w:
            s=g[max(0,j-1):j+2,max(0,i-1):i+2].ravel(); e=s[s>=0]; n=(s==-1).sum(); h[j,i]=int(round(e.mean())) if len(e) and len(e)>=n else (-1 if n else -2)
        g=h
    g[g<0]=-127; return g.astype(np.int8)
if __name__=='__main__':
    from data import frame
    for t in ('202612230800','202612230400','202612221200','202612230200'):
        g=decode(np.array(Image.open(f'png/{t}.png').convert('RGB')).astype(int)); q=frame(D.datetime.strptime(t,'%Y%m%d%H%M')).copy(); q[q<0]=-127; m=np.ones((480,480),bool); m[370:,:170]=False; m[440:,360:]=False; m[:165,440:]=False; m[:50,:70]=False; a=g>=0; b=q>=0; both=a&b&m
        print(t,'echo agrees',round((a&b&m).sum()/((a|b)&m).sum(),3),'difference dBZ where both',round(np.abs(g[both].astype(int)-q[both]).mean(),2),'exact',round((g[both]==q[both]).mean(),3))

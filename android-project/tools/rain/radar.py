import urllib.request,numpy as np,os,datetime as D,time
from concurrent.futures import ThreadPoolExecutor
def get(t):
    n='ref/'+t.strftime('%Y%m%d%H%M')+'.npz'
    if os.path.exists(n): return 1
    for k in range(3):
        try:
            b=urllib.request.urlopen('https://cwaopendata.s3.ap-northeast-1.amazonaws.com/history/Observation/'+t.strftime('%Y%m%d%H%M')+'compref_mosaic.xml',timeout=60).read(); a=b.index(b'<content>')+9; e=b.index(b'<',a); v=np.fromstring(b[a:e],sep=',',dtype=np.float32).reshape(881,921); q=np.where(v<=-900,-128,np.where(v<=-90,-127,np.clip(np.round(v),-60,90))).astype(np.int8); np.savez_compressed(n,q=q); return 1
        except Exception as x: r=repr(x)[:90]; time.sleep(1)
    return r
t=D.datetime(2026,12,8,7); T=[]
while t<D.datetime(2026,12,13,13,10): T.append(t); t+=D.timedelta(minutes=10)
with ThreadPoolExecutor(10) as p: R=list(p.map(get,T))
print(len(T),sum(r==1 for r in R))

import urllib.request,re,os,sys,time,numpy as np,datetime as D,pickle
from concurrent.futures import ThreadPoolExecutor
B='https://cwaopendata.s3.ap-northeast-1.amazonaws.com/history/Observation/%s.QPESUMS_GAUGE.10M.xml'
S=re.compile(r'<Station>(.*?)</Station>',re.S); os.makedirs('gau',exist_ok=True)
def get(t):   # t local
    n='gau/'+t.strftime('%Y%m%d%H%M')+'.pkl'
    if os.path.exists(n): return 1
    u=B%(t-D.timedelta(hours=8)).strftime('%Y%m%d%H%M')
    for k in range(3):
        try:
            s=urllib.request.urlopen(u,timeout=60).read().decode(); r=[]
            for m in S.finditer(s):
                b=m.group(1); g=lambda p: (re.search(p,b,re.S) or [None,None])[1]
                w=re.search(r'WGS84</CoordinateName>.*?<StationLatitude>(.*?)<.*?<StationLongitude>(.*?)<',b,re.S)
                r.append((g(r'<StationId>(.*?)<'),g(r'<StationName>(.*?)<'),float(w[1]),float(w[2]),g(r'<DateTime>(.*?)<')[11:16],float(g(r'<Past10Min>\s*<Precipitation>(.*?)<') or -99),float(g(r'<Past1hr>\s*<Precipitation>(.*?)<') or -99),float(g(r'<Now>\s*<Precipitation>(.*?)<') or -99)))
            pickle.dump(r,open(n,'wb')); return 1
        except Exception as x: e=repr(x)[:120]; time.sleep(1)
    return e
if __name__=='__main__':
    a=D.datetime.strptime(sys.argv[1],'%Y%m%d%H%M'); b=D.datetime.strptime(sys.argv[2],'%Y%m%d%H%M'); T=[]
    while a<=b: T.append(a); a+=D.timedelta(minutes=10)
    with ThreadPoolExecutor(6) as p: R=list(p.map(get,T))
    print(len(T),sum(r==1 for r in R),[r for r in R if r!=1][:3])

import json,re,numpy as np
from datetime import datetime
from scipy.interpolate import RegularGridInterpolator as RG
from tt import *
k=open('/home/claude/main/android-project/app/src/main/java/io/atmos/weather/earthquake/SeismicTravelTimeTable.kt').read()
arr=lambda n:np.array([float(v) for v in re.search(n+r' = doubleArrayOf\((.*?)\)',k,re.S).group(1).split(',')])
D,R=arr('depths'),arr('distances');T=np.array([[int(v) for v in re.search(rf'fun row{i}\(\) = intArrayOf\((.*?)\)',k,re.S).group(1).split(',')] for i in range(len(D))])/100
ia=RG((D,R),T,bounds_error=False)
pk={a:b for a,b in json.load(open('picks.json')).items() if b};ts=lambda s:(lambda a:datetime.fromisoformat(a[0])+__import__('datetime').timedelta(seconds=float('0.'+(a[1] if len(a)>1 else '0'))))(s.rstrip('Z').split('.'))
rows=[]
for i,e in pk.items():
    if e['depth'] is None:continue
    t0=ts(e['t']);sta={}
    for ph,d,t,s in e['p']:
        if ph[0] not in'SP' or ph[:2] in('SS','PP','Pm','Sm'):continue
        w='S' if ph[0]=='S' else 'P';v=(ts(t)-t0).total_seconds();x=d*111.19
        if s and (s,w) in sta and sta[(s,w)][1]<=v:continue
        sta[(s,w)]=(x,v)
    for (s,w),(x,v) in sta.items():rows.append((i,s,w,e['depth'],x,v,e['m']))
print(len(pk),'events',len(rows),'picks')
def show(w,lo,hi):
    r=[q for q in rows if q[2]==w and lo<=q[4]<hi];x=np.array([q[4] for q in r]);h=np.array([q[3] for q in r]);v=np.array([q[5] for q in r])
    if len(x)<5:return
    c=np.array([table(VS if w=='S' else VP,a,np.array([b]))[0] for a,b in zip(h,x)]);hy=np.hypot(x,h)
    ks=[('CWB',c),('const',hy/(3.5 if w=='S' else 6.0))]+([('IASP',ia(np.c_[h,x]))] if w=='S' else [])
    s=''
    for n,p in ks:
        r_=v-p;g=np.abs(r_)<12;q=r_[g];s+=f' | {n} median {np.median(q):+.2f} |err|50% {np.median(abs(q)):.2f} 90% {np.quantile(abs(q),.9):.2f}'
    print(w,lo,hi,'n',len(x),s)
for w in 'SP':
    for lo,hi in((0,50),(50,100),(100,150),(150,250),(250,400),(0,400)):show(w,lo,hi)
print('---')
r=[q for q in rows if q[2]=='S' and q[4]<400];x=np.array([q[4] for q in r]);h=np.array([q[3] for q in r]);v=np.array([q[5] for q in r]);evn=np.array([q[0] for q in r])
c=np.array([table(VS,a,np.array([b]))[0] for a,b in zip(h,x)]);i_=ia(np.c_[h,x]);ok=np.abs(v-i_)<12
def st(n,p):
    q=(v-p)[ok];print(f'{n:14s} median {np.median(q):+.2f} |e|50 {np.median(abs(q)):.2f} |e|90 {np.quantile(abs(q),.9):.2f}  real earlier than told by >0 {np.mean(q<0)*100:.0f}%  >1s {np.mean(q<-1)*100:.0f}%  >2s {np.mean(q<-2)*100:.0f}%  >3s {np.mean(q<-3)*100:.0f}%')
st('IASP',i_);st('CWB',c);st('mean',(c+i_)/2);st('min',np.minimum(c,i_));
# event by event: how much is the origin of the event itself
e2=np.zeros(len(v));
for e in set(evn):
    w=(evn==e)&ok;e2[evn==e]=np.median((v-(c+i_)/2)[w])
print('event medians sd',np.std([np.median((v-(c+i_)/2)[(evn==e)&ok]) for e in set(evn)]));st('mean, ev fixed',(c+i_)/2+e2);st('IASP, ev fixed',i_+e2)

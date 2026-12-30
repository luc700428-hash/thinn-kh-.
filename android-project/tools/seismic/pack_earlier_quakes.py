import struct,numpy as np,path
from path import *
b,s,v,sg,X=em(np.arange(len(M)),P);m0,MR=mats(np.arange(len(M)),b,s,v,X)
import json;json.dump([float(x) for x in b],open('b.json','w'));print(np.round(b,4))
R8=np.where(np.isnan(MR),-128,np.clip(np.round(MR*40),-127,127)).astype(np.int8)
import os;d='/home/claude/main/android-project/app/src/main/resources/seismic/';os.makedirs(d,exist_ok=True)
open(d+'past.bin','wb').write(struct.pack('<HH',nE,nS)+b''.join(struct.pack('<hhHB',round(e['lat']*100),round((e['lon']-120)*100),round(e['h']*10),round(e['m']*10)) for e in ev)+R8.tobytes());print(os.path.getsize(d+'past.bin'))
# numbers to hold the phone's own calculation against
from ev2 import cmax
out=[]
for h,m,a,o in((18,6.2,23.9,121.75),(8,7.3,23.85,120.82),(10,6.0,22.9,121.25),(45,5.5,24.7,121.9)):
    la0=np.array([q[0] for q in sts]);lo0=np.array([q[1] for q in sts]);p=np.pi/180;q=np.sin((la0-a)*p/2)**2+np.cos(a*p)*np.cos(la0*p)*np.sin((lo0-o)*p/2)**2;r=12742*np.arcsin(np.sqrt(q))
    w=np.exp(-(np.hypot((a-la)*111,(o-lo_)*101)/40)**2-((h-dep)/15)**2-((m-mag)/1.5)**2);ok=~np.isnan(MR);W=w[:,None]*ok
    mu=fit.feats(np.full(nS,float(m)),r,np.full(nS,float(h)),P)@b+s+np.where(ok,MR,0).T@w/(W.sum(0)+1)
    gx=np.linspace(-3,9,2401);res={}
    for c in sorted(set(C)):
        z=C==c;F=norm.cdf((gx[:,None]-mu[z][None])/.5).prod(1);res[c]=round(float(np.interp(.6,F,gx)),2)
    print(m,res)

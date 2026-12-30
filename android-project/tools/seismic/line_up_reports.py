import json,glob,os,numpy as np,sys
from scipy.stats import norm
EDG=[-9,.5,1.5,2.5,3.5,4.5,5.0,5.5,6.0,6.5,12]
ev=[]
for f in glob.glob('big/*.json')+glob.glob('ev/*.json'):
    j=json.load(open(f));
    if not j.get('list') or j['lat'] is None:continue
    i=j['id'].split('-');day=int(i[1])*12+int(i[2][:2]);st={}
    for c,v in j['list'].items():
        for t,s in (v.get('town') or {}).items():
            if s.get('lat') and s.get('lon'):st[(round(s['lat'],2),round(s['lon'],2))]=(s['int'],c)
    if len(st)>=3:ev.append(dict(id=j['id'],m=j['mag'],lat=j['lat'],lon=j['lon'],h=max(j['depth'],0),mon=day,st=st))
uniq={};
for e in ev:uniq[e['id']]=e
ev=sorted(uniq.values(),key=lambda e:e['id']);print(len(ev),'events',sum(len(e['st']) for e in ev),'station grades')
seen={};cty={}
for e in ev:
    for k,(g,c) in e['st'].items():seen.setdefault(k,[]).append(e['mon']);cty[k]=c
ST=sorted(k for k in seen if len(seen[k])>=3);ix={k:n for n,k in enumerate(ST)};print(len(ST),'stations')
slat=np.array([k[0] for k in ST]);slon=np.array([k[1] for k in ST]);first=np.array([min(seen[k]) for k in ST]);last=np.array([max(seen[k]) for k in ST])
def km(a,b,la,lo):
    p=np.pi/180;q=np.sin((la-a)*p/2)**2+np.cos(a*p)*np.cos(la*p)*np.sin((lo-b)*p/2)**2;return 12742*np.arcsin(np.sqrt(q))
rows=[]
for n,e in enumerate(ev):
    r=km(e['lat'],e['lon'],slat,slon);on=(first<=e['mon'])&(last>=e['mon'])
    for s in np.where(on)[0]:
        g=e['st'].get(ST[s],(0,None))[0];rows.append((n,s,e['m'],r[s],e['h'],g))
A=np.array(rows,float);np.save('rows.npy',A);json.dump([dict(id=e['id'],m=e['m'],h=e['h'],lat=e['lat'],lon=e['lon']) for e in ev],open('evs.json','w'));json.dump([[k[0],k[1],cty[k]] for k in ST],open('sts.json','w'),ensure_ascii=False)
print(A.shape,np.bincount(A[:,5].astype(int)))

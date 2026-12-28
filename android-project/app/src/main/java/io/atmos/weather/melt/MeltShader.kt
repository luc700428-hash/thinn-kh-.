package io.atmos.weather.melt

/**
 * What the graphics chip knows of the one canvas behind the five pages. Every page is a picture made of the same
 * points; a swipe only changes how far each point has come from its place in one picture to its place in the next.
 * Groups: 0 land, 1 sea, 2 air (rain, wind, cloud, storm), 3 roads, 4 the ground near one's own place, 6 stars.
 */
internal object MeltShader {
    const val VERTEX = """#version 300 es
precision highp float; precision highp int; precision highp sampler2D;
layout(location=0) in vec3 aP; layout(location=1) in vec4 aQ; layout(location=2) in vec3 aS; layout(location=3) in vec2 aN;
uniform int uKind[2],uG; uniform mat4 uM[2],uSky; uniform vec4 uSh[2],uL[2],uK[2],uE[2],uC[18],uW[4];
uniform vec4 uRT,uRG,uGeo,uAT,uAG,uAO,uHi,uSun,uYou,uStorm,uSea,uBody,uGleam; uniform float uTime,uMix,uDark,uIn,uNV,uGT,uBig;
uniform sampler2D uRad,uFlow,uAir,uMore,uHigh,uWorldA,uWorldB; out vec4 vC;
float h1(float n){return fract(sin(n)*43758.5453);}
float n2(vec2 p){vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);float a=h1(dot(i,vec2(1.,57.))),b=h1(dot(i+vec2(1.,0.),vec2(1.,57.))),c=h1(dot(i+vec2(0.,1.),vec2(1.,57.))),d=h1(dot(i+vec2(1.,1.),vec2(1.,57.)));return mix(mix(a,b,f.x),mix(c,d,f.x),f.y);}
vec3 heat(float t){vec3 c=mix(vec3(.40,.36,1.),vec3(.18,.62,1.),smoothstep(-2.,7.,t));c=mix(c,vec3(.16,.88,.72),smoothstep(7.,14.,t));c=mix(c,vec3(.80,.90,.26),smoothstep(14.,20.,t));c=mix(c,vec3(1.,.66,.14),smoothstep(19.,25.,t));return mix(c,vec3(1.,.32,.20),smoothstep(25.,32.,t));}
vec3 wet(float d){vec3 c=mix(vec3(.16,.38,1.),vec3(.12,.80,.90),smoothstep(9.,21.,d));c=mix(c,vec3(.98,.85,.24),smoothstep(22.,33.,d));return mix(c,vec3(1.,.32,.22),smoothstep(33.,44.,d));}
// The radar pictures lie side by side in one texture; between two of them the rain is moved along its own way.
float tile(float f,vec2 p){vec2 w=uRG.xy;p=clamp(p,vec2(1.),w-1.);return textureLod(uRad,(vec2(mod(f,uRG.z),floor(f/uRG.z+.001))*w+p)/(w*uRG.zw),0.).r*63.75;}
vec2 way(float k,vec2 p){vec2 q=clamp(p/12.,vec2(.5),vec2(39.5));return (textureLod(uFlow,vec2(q.x/40.,(q.y+k*40.)/(40.*uNV)),0.).rg*255.-128.)/8.;}
float radar(vec2 w){vec2 p=(w-uGeo.xy)/uGeo.zw+.5;if(p.x<1.||p.y<1.||p.x>uRG.x-1.||p.y>uRG.y-1.)return 0.;
 if(uRT.w>0.){vec2 q=p;for(int i=0;i<3;i++)q-=way(uRT.y,q)*uRT.w/3.;return tile(uRT.y,q);}
 vec2 v=way(uRT.y,p);return mix(tile(uRT.x,p-v*uRT.z),tile(uRT.y,p+v*(1.-uRT.z)),uRT.z);}
// What the stations measure and the forecast expects, hour after hour, in nets of five kilometres.
vec4 net(sampler2D s,float f,vec2 p){return textureLod(s,(vec2(mod(f,uAG.z),floor(f/uAG.z+.001))*uAG.xy+p)/(uAG.xy*uAG.zw),0.);}
vec4 over(sampler2D s,vec2 w){vec2 p=clamp((w-uAO.xy)/uAO.zw+.5,vec2(.5),uAG.xy-.5);return mix(net(s,uAT.x,p),net(s,uAT.y,p),uAT.z);}
vec2 wind(vec2 w){return (over(uAir,w).gb*255.-128.)*.4;}
float echo(vec2 w,float field){float d=0.;if(field<.99)d=radar(w);if(field>.01){float mm=over(uMore,w).r;mm=mm*mm*60.;d=mix(d,mm>.08?clamp(23.+16.*log(mm)*.4343,9.,60.):0.,field);}return d;}
float ground(vec2 w){vec2 q=(w-uHi.xy)/uHi.zw;return q.x<0.||q.y<0.||q.x>1.||q.y>1.?0.:textureLod(uHigh,q,0.).r*4.;}
float world(vec3 n){vec2 q=vec2(atan(n.x,n.z)/6.28319+.5,acos(clamp(n.y,-1.,1.))/3.14159);return mix(textureLod(uWorldA,q,0.).r,textureLod(uWorldB,q,0.).r,uGT)*63.75;}
float at(int n,int i){vec4 v=uC[n*9+i/4];int k=i-i/4*4;return k==0?v.x:k==1?v.y:k==2?v.z:v.w;}
float curve(int n,float u){float x=clamp(u,0.,1.)*32.;int i=int(min(x,31.));float f=x-float(i);f=f*f*(3.-2.*f);return mix(at(n,i),at(n,i+1),f);}
// The day's own light on the mountains: from where the sun stands at the time asked for, warm when it is low.
float relief(float k){vec3 n=normalize(vec3(-aN.x*k,1.,-aN.y*k));return clamp(dot(n,uSun.xyz)*.82+.26,0.,1.15);}

void shape(int n,out vec4 pos,out vec3 c,out float a,out float z){
 int kind=uKind[n]; vec4 L=uL[n],K=uK[n],E=uE[n]; float rnd=aQ.y,h=aP.y,t=uTime; vec3 p=aP; a=0.; z=1.; c=vec3(.5); pos=vec4(2.,2.,2.,1.);
 bool dk=uDark>.5;
 if(kind==1){ // a sheet of points whose relief is the day
  if(uG!=0||aQ.z<0.)return; float u=aQ.z,v=aQ.w,k=curve(n,u),calm=1.-min(1.,K.w);
  float back=smoothstep(0.,.55,v)*smoothstep(1.25,.75,v),rip=sin(u*21.-t*1.1+v*9.)*.5+sin(v*17.+t*.8+u*5.)*.5;
  float y=max(0.,k-E.y)*62.*E.x*(.30+.70*back)*(1.+.08*sin(v*23.+u*8.))+rip*(1.4+3.*k)*(1.-calm); vec2 q=vec2(u-.5,(v-.42)*.62);
  float d=length(q),g=0.; if(calm>.01)for(int i=0;i<3;i++){float f=fract(t*(.13+.10*K.y)+float(i)/3.),r=f*.85,e=(d-r)/.035;g+=exp(-e*e)*pow(1.-f,1.3);}
  y+=g*13.*calm; p=vec3((u-.5)*330.,y,(v-.5)*205.); float cur=exp(-pow((u-K.z)*26.,2.))*(1.-calm);
  vec3 rest=dk?vec3(.34,.38,.45):vec3(.62,.69,.70);
  vec3 lit=K.w<1.5?heat(mix(E.z,E.w,k)):wet(6.+k*34.); c=mix(rest,lit,mix(smoothstep(.02,.20,k),min(1.,g*1.6),calm)*(.55+.45*back));
  if(calm>.01){vec3 ok=dk?vec3(.36,.86,.66):vec3(.10,.62,.46),bad=dk?vec3(1.,.48,.38):vec3(.86,.24,.18);c=mix(c,mix(rest,mix(ok,bad,K.x),min(1.,g*1.5)),calm);}
  // The light of the moment that is looked at runs along the ridge with the finger.
  c+=cur*(dk?vec3(.35):vec3(-.12)); z=.86+cur*.75+g*.7*calm+k*.25; a=smoothstep(0.,.06,u)*smoothstep(1.,.94,u)*smoothstep(0.,.10,v)*smoothstep(1.,.80,v)*(u<K.z-.004&&calm<.5?.62:1.);
 } else if(kind==3){ // sun, moon and stars over the sea
  if(uG==0){ if(aQ.z<0.)return; float my=1.-2.*aQ.w,mr=sqrt(max(0.,1.-my*my)),ml=(aQ.z+aQ.w*7.3)*6.2832; vec3 s=vec3(mr*sin(ml),my,mr*cos(ml)); if(s.z<-.05)return;
   p=s*56.+vec3(uBody.x,uBody.y,-152.); if(p.y<-4.)return;
   if(uBody.z>.5){ float m2=length(s.xy),cr=n2(s.xy*3.1+t*.12); c=mix(vec3(1.,.93,.66),vec3(1.,.60,.18),smoothstep(.15,1.,m2))+.08*sin(cr*20.+t); c=mix(c,vec3(1.,.42,.16),uSun.w*.55); a=(.95-.6*K.x)*smoothstep(-4.,8.,p.y); z=.86; }
   else { float cr=n2(s.xy*3.1+7.)*.55+n2(s.xy*7.+3.)*.3+n2(s.xy*15.)*.15,ph=uBody.w*6.28319,lit=smoothstep(-.10,.30,s.x*sin(ph)-s.z*cos(ph)); c=mix(vec3(.72,.73,.78),vec3(1.,.97,.88),cr)*(.09+.96*lit)*(.62+.5*cr); if(!dk)c=mix(vec3(.93,.95,.93),vec3(.74,.77,.72),cr)*(.62+.38*lit); a=(.95-.6*K.x)*smoothstep(-4.,8.,p.y); z=.8; } }
  else if(uG==2){ vec2 g=aQ.zw; float zz=mix(-150.,120.,g.y*.5+.5),big=clamp(uSea.x,.2,8.),lng=.055/clamp(uSea.y/6.,.7,2.2); p=vec3(g.x*230.,0.,zz); float w=sin(p.x*lng+t*.9+sin(zz*.05+t*.3)*2.)*.5+sin(zz*lng*2.9-t*1.25+p.x*.02)*.5; p.y=w*(2.6+2.3*sqrt(big)*(.6+.4*big*.5))-6.; float foam=smoothstep(.72,.98,w)*smoothstep(1.2,3.5,big); float gl=exp(-pow((p.x-uBody.x)/(20.+(zz+150.)*.13),2.))*(.5+.5*sin(p.x*.9+t*3.+zz*.6))*smoothstep(-26.,8.,uBody.y);
   c=mix(dk?vec3(.10,.30,.46):vec3(.16,.52,.60),dk?vec3(.62,.88,.98):vec3(.42,.80,.80),smoothstep(-.2,1.,w)); if(uBody.z>.5)c=mix(c,mix(vec3(1.,.80,.34),vec3(1.,.52,.20),uSun.w),min(1.,gl*1.1)); else c+=gl*(dk?vec3(.75,.68,.50):vec3(.5,.42,.2)); c=mix(c,vec3(1.),foam*.8); a=(.72*smoothstep(-150.,-90.,zz)+gl*.4)*smoothstep(1.,.86,abs(g.x))*smoothstep(1.,.86,g.y); z=.9+gl*.8+foam*.5; }
  else if(uG==6){ vec3 s=(uSky*vec4(aP,0.)).xyz; if(s.y<.01)return; float rel=atan(s.x,-s.z); if(abs(rel)>1.6)return; p=vec3(rel*245.,4.+asin(clamp(s.y,-1.,1.))*190.,-172.); float m=aQ.x,tw=.74+.26*sin(t*(1.+rnd*3.)+rnd*60.),star=.45+.55*max(0.,K.w); c=aS; if(aQ.z>1.5){a=uDark*(1.-K.x)*m*star*smoothstep(.01,.14,s.y); z=2.6;} else {a=uDark*(1.-K.x)*clamp(1.24-m*.14,.22,1.)*tw*smoothstep(.01,.10,s.y); z=max(1.,3.7-m*.56)*(aQ.z>.5?1.3:1.)*(.7+.3*star);} }
  else return;
 } else if(kind==4){ // the whole earth
  if(uG==3||uG==4||uG==6)return; vec3 s=aS; float cs=cos(E.x),sn=sin(E.x); vec3 q=vec3(cs*s.x+sn*s.z,s.y,-sn*s.x+cs*s.z); float bl=.36+E.y; q=vec3(q.x,cos(bl)*q.y-sin(bl)*q.z,sin(bl)*q.y+cos(bl)*q.z); if(q.z<-.18)return; p=q*100.; float rim=smoothstep(-.18,.35,q.z),edge=pow(1.-clamp(q.z,0.,1.),3.);
  if(uG==0){ c=mix(vec3(.10,.44,.45),vec3(.42,.80,.60),.5+.5*q.y)*(.45+.75*rim); if(!dk)c=mix(vec3(.34,.62,.55),vec3(.52,.78,.64),.5+.5*q.y); a=rim; z=.95; }
  else if(uG==1){ c=dk?vec3(.12,.28,.42):vec3(.55,.72,.76); a=.55*rim; z=.9; }
  else { float d=world(s); if(d<8.5||rnd>.35+d*.02)return; p*=1.012+h1(rnd*77.)*.03*(.4+d*.02); c=wet(d); if(!dk)c*=.90; a=.92*rim*L.y; z=1.05; }
  c+=edge*(dk?vec3(.18,.42,.55):vec3(.10,.16,.16));
 } else { // Taiwan and what is over it
  float near=K.y,storm=kind==2?1.:0.,quake=K.x;
  if(uG==0){ float sh=relief(1.); p.y*=3.4*(1.-.45*near); vec3 b=mix(vec3(.10,.44,.45),vec3(.42,.74,.52),smoothstep(0.,.7,h)); b=mix(b,vec3(1.,.93,.80),smoothstep(.7,2.7,h)); b*=.34+1.05*sh;
   vec3 slate=dk?mix(vec3(.21,.30,.36),vec3(.40,.52,.56),smoothstep(0.,1.6,h))*(.56+1.05*sh):mix(vec3(.50,.68,.64),vec3(.72,.82,.80),smoothstep(0.,1.6,h))*(.62+.62*sh);
   if(L.x>.01){float deg=over(uAir,aP.xz).r*60.-12.-h*5.6; b=mix(b,heat(deg)*(.62+.62*sh),L.x);}
   b=mix(b,slate,max(max(max(L.y,storm),L.w),L.z)*.92);
   if(L.y>.01){float d=echo(aP.xz,K.z); b=mix(b,wet(d),L.y*smoothstep(9.,16.,d)*.72);}
   if(L.z>.01){vec2 v=wind(aP.xz); b=mix(b,mix(b*.8,vec3(.22,.66,.74),smoothstep(2.,14.,length(v))),L.z*.6);}
   float up=0.,hot=0.,cold=0.; if(quake>.01){ for(int i=0;i<4;i++){ if(uW[i].w<=0.)continue; float d=distance(aP.xz,uW[i].xy),q=uW[i].z,f=uW[i].w/(1.+d/150.),s1=q-d/3.55,p1=q-d/6.1; if(s1>0.&&s1<18.){float e=exp(-s1*.25)*f;up+=e*cos(s1*2.6)*11.;hot+=e*(.62+.38*cos(s1*2.6));} if(p1>0.&&p1<2.4&&s1<0.){float e=sin(p1/2.4*3.1416)*f;cold+=e*.8;up+=e*2.2;} }
    up*=quake;hot*=quake;cold*=quake; b=mix(b,(dk?mix(vec3(.24,.28,.34),vec3(.46,.50,.54),smoothstep(0.,1.8,h)):mix(vec3(.52,.62,.63),vec3(.70,.76,.76),smoothstep(0.,1.8,h)))*(.45+sh),quake*.85); p.y+=up; b=mix(b,vec3(.45,.86,1.),clamp(cold,0.,1.)); b=mix(b,mix(vec3(1.,.62,.10),vec3(1.,.22,.17),smoothstep(.45,1.1,hot)),clamp(hot*1.7,0.,1.)); z+=clamp(hot,0.,1.)*.75; }
   // Low sun gilds the slopes that face it, the moon silvers them.
   b*=mix(vec3(1.),vec3(1.16,.98,.80),uSun.w*smoothstep(.35,.9,sh)*(1.-L.x*.6)); b+=(dk?vec3(.05,.08,.12):vec3(.03))*pow(sh,4.);
   if(!dk){ b=mix(b,b*b*1.05,.35); b=mix(b,vec3(.05,.33,.32),.10); }
   float dy=distance(aP.xz,uYou.xy); b+=exp(-dy*dy/(near>.5?3.:90.))*vec3(.28,.30,.24)*uYou.z*(dk?1.:.4);
   c=b; a=mix(1.,.80,storm*.4); z*=1.-.55*near; a*=1.-near; }
  else if(uG==1){ float w=.5+.5*sin(p.x*.06+t*.9+sin(p.z*.05+t*.4)*2.); w=mix(w,.30,storm*.85); c=(dk?vec3(.10,.26,.40):vec3(.38,.62,.66))*(dk?.72+.95*w:.90+.16*w); p.y+=w*1.1; a=(dk?.66:.62)*(1.-near)*smoothstep(262.,130.,length((p.xz-vec2(4.,0.))*vec2(1.18,.92))); z=1.12*(1.-.62*near); if(storm>.5)a*=.5; }
  else if(uG==4){ if(near<.02)return; float dy=distance(aP.xz,uYou.xy),d=echo(aP.xz,K.z),sh=relief(.55); p.y=h*1.9; c=dk?mix(vec3(.19,.27,.33),vec3(.36,.47,.50),smoothstep(0.,.25,h)):mix(vec3(.42,.66,.58),vec3(.66,.82,.74),smoothstep(0.,.25,h)); c*=.60+.54*sh; c=mix(c,wet(d),smoothstep(9.,15.,d)*.45*L.y); c+=exp(-dy*dy/2.2)*vec3(.35,.38,.30)*(dk?1.:-.6); a=near*.95*smoothstep(36.,24.,dy); z=.30; }
  else if(uG==3){ if(near<.02||storm>.5)return; float dy=distance(aP.xz,uYou.xy); p.y=ground(aP.xz)*1.9+.35; c=dk?vec3(1.,.80,.44):vec3(.78,.50,.12); a=near*.85*smoothstep(38.,26.,dy); z=.26; }
  else if(uG==2){ // the air
   vec2 g=aQ.zw,w=E.xy+g*vec2(E.z,E.z*1.07); float lift=E.z/235.;
   if(storm>.5){ if(uStorm.w<=0.)return; float lane,ar=floor(rnd*5.),q=pow(h1(rnd*91.7+g.x),.62),r=q*uStorm.z,an=ar*1.2566+log(r/14.+1.)*2.35+(lane=h1(rnd*17.3+g.y)+h1(rnd*41.9+g.x*3.)-1.)*(.80-.24*q)-t*(.16+3.2/(r+16.)); float eye=smoothstep(9.,17.,r); p=vec3(uStorm.x+cos(an)*r,16.+22.*exp(-r*r/2600.)*h1(rnd*7.+g.y)+7.*h1(rnd*3.),uStorm.y+sin(an)*r*.96);
     float core=exp(-pow((r-24.)/22.,2.)); c=mix(dk?vec3(.55,.72,.86):vec3(.42,.56,.68),vec3(1.,.42,.28),core*.95); c=mix(c,vec3(.98,.84,.36),exp(-pow((r-58.)/20.,2.))*.6); c*=1.12-.42*abs(lane)+.16*(h1(rnd*61.7)-.5); a=eye*(.95-.55*q)*(1.-.62*abs(lane))*uStorm.w; z=1.4+core*.7; }
   else { float rain=L.y,cl=L.w,wd=L.z; float d=rain>.01?echo(w,K.z):0.; float dy2=distance(w,uYou.xy);
    if(d>8.5){ float top=(9.+d*.95)*lift,fall=fract(rnd*7.3+t*(.34+rnd*.42)),y=rnd<.42?top*(.80+.35*h1(rnd*31.)):top*(1.-fall); p=vec3(w.x,y,w.y); c=wet(d); if(!dk)c*=.86; a=(rnd<.42?.78:.85*smoothstep(0.,.12,fall)*smoothstep(1.,.88,fall))*rain*smoothstep(8.5,12.,d)*E.w*smoothstep(1.,.88,max(abs(g.x),abs(g.y)))*(1.-near*smoothstep(28.,42.,dy2)); z=mix(rnd<.42?2.1:1.25,rnd<.42?.36:.22,smoothstep(0.,1.,near)); }
    else if(wd>.01&&h1(floor(aQ.x/8.)*3.3)<mix(.80,.45,min(1.,cl+rain))){ // a comet of eight points on its way with the wind
     float id=floor(aQ.x/8.),k=aQ.x-id*8.,r1=h1(id*1.37),r2=h1(id*2.11+3.),r3=h1(id*.73+9.),life=fract(t*(.10+.08*r3)+r3*7.); vec2 s=vec2(r1-.5,r2-.5)*vec2(390.,450.)*(E.z/235.)+E.xy; float back=k*.016,u=max(0.,life-back); vec2 v=wind(s),m; float sp=length(v); if(sp<.25)return; m=s+v*u*4.; v=wind(m); m=s+v*u*8.; float hh=ground(m)*3.4; p=vec3(m.x,hh*(1.-.45*near)+(4.+r3*13.)*lift,m.y);
     c=mix(vec3(.24,.72,.78),vec3(.95,1.,.92),smoothstep(5.,.0,k)); if(!dk)c=mix(vec3(.10,.46,.52),vec3(.02,.30,.38),smoothstep(5.,0.,k)); a=wd*(1.-k/8.)*smoothstep(0.,.12,life)*smoothstep(1.,.82,life)*smoothstep(.2,2.5,sp)*(.45+.55*smoothstep(1.,12.,sp)); z=(1.75-k*.12)*mix(1.,.4,near); }
    else if(cl>.01){ float much=over(uAir,w).a,k=n2(w*.013+vec2(t*.03,0.))*.6+n2(w*.031-vec2(t*.02,t*.01))*.4,need=mix(.95,.16,much); if(k<need)return; p=vec3(w.x,(26.+k*16.*rnd)*lift,w.y); float puff=smoothstep(need,need+.30,k),rim=smoothstep(1.,.74,abs(g.x))*smoothstep(1.,.74,abs(g.y)); c=dk?mix(vec3(.58,.68,.80),vec3(.95,.98,1.),puff*.6+rnd*.4):mix(vec3(.66,.76,.82),vec3(1.),puff*.55+rnd*.45); c*=mix(vec3(1.),vec3(1.06,.95,.84),uSun.w*.7); a=cl*smoothstep(need,need+.18,k)*rim*(dk?.60:.88)*(1.-near*smoothstep(24.,40.,dy2)); z=1.35; }
    else return; } }
  else return;
 }
 float in1=clamp(uIn*1.7-rnd*.7,0.,1.);in1=in1*in1*(3.-2.*in1); if(uG!=6){p.y+=(1.-in1)*(60.+rnd*160.);} a*=in1*uSh[n].w;
 pos=uM[n]*vec4(p,1.); z=max(1.,uSh[n].z*z/pos.w); pos/=pos.w; pos.xy+=uSh[n].xy;
}
void main(){ vec4 q;vec3 c;float a,z; shape(0,q,c,a,z);
 if(uMix>.0005){ vec4 q2;vec3 c2;float a2,z2; shape(1,q2,c2,a2,z2); float r=aQ.y,m=clamp(uMix*1.45-r*.45,0.,1.); m=m*m*(3.-2.*m); if(a<.003){q=q2;c=c2;} if(a2<.003){q2=q;c2=c;}
  float arc=sin(m*3.1416); vec2 sw=vec2(sin(r*61.+uTime*.7),cos(r*47.-uTime*.6))*arc*.16; q=mix(q,q2,m); q.xy+=sw; c=mix(c,c2,m)+arc*(uDark>.5?.10:-.03); a=mix(a,a2,m)*(1.-.15*arc); z=mix(z,z2,m); }
 if(a<.004){gl_Position=vec4(2.,2.,2.,1.);gl_PointSize=1.;vC=vec4(0.);return;}
 // A gleam that goes over the picture as the page lands, and with the finger that turns it.
 float gl=exp(-pow((q.x*.8+q.y*.5-uGleam.x)*3.2,2.))*uGleam.y; c+=gl*(uDark>.5?vec3(.55,.62,.66):vec3(.20,.22,.20)); z*=1.+gl*.35;
 gl_Position=vec4(q.xyz,1.); gl_PointSize=min(max(1.,z*uBig),30.); vC=vec4(clamp(c,0.,1.6),a); }"""

    const val FRAGMENT = """#version 300 es
precision mediump float; in vec4 vC; out vec4 o; void main(){vec2 q=gl_PointCoord*2.-1.;float r=dot(q,q);if(r>1.)discard;o=vec4(min(vC.rgb,vec3(1.)),1.)*vC.a*smoothstep(1.,.62,r);}"""
}

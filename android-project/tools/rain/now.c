// The rain algorithm, first here to be measured, then in the app line by line.
#include <math.h>
#include <string.h>
#include <stdlib.h>
#define W 480
#define H 480
#define MAXS 16
static inline float val(signed char q){ float d=(q-5)/30.f; return d<=0?0:d>1.3f?1.3f:d; }
// frames: [k][y][x] dBZ as int8 (<=-99 none), k=0 newest. y=0 is the south.
typedef struct { int nx,ny,step; float *vx,*vy,*c; float gx,gy; } Field;
static void half(const float*a,float*o){ for(int y=0;y<H/2;y++)for(int x=0;x<W/2;x++) o[y*(W/2)+x]=.25f*(a[2*y*W+2*x]+a[2*y*W+2*x+1]+a[(2*y+1)*W+2*x]+a[(2*y+1)*W+2*x+1]); }
// Motion: for a net of points the shift per ten minutes that lays each picture best over the next, over all pairs together.
int motion(const signed char*fr,int n,int step,float*VX,float*VY,float*CF,float*G){
  static float v[MAXS][W*H], hv[MAXS][W*H/4]; const int w=W/2,h=H/2; int pairs=n-1; float pw[3]={1.f,.8f,.7f};
  for(int k=0;k<n;k++){ for(int i=0;i<W*H;i++) v[k][i]=val(fr[k*W*H+i]); half(v[k],hv[k]); }
  int nx=W/step,ny=H/step; const int R=8,S=7; const int SN=2*S+1;
  // cost volumes by box sums
  static float D[W*H/4],M[W*H/4]; float*cd=calloc((size_t)nx*ny*SN*SN,4),*cm=calloc((size_t)nx*ny*SN*SN,4); double gd[225]={0},gm[225]={0};
  float*I=malloc(sizeof(float)*(w+1)*(h+1)),*J=malloc(sizeof(float)*(w+1)*(h+1));
  for(int p=0;p<pairs&&p<3;p++) for(int dy=-S;dy<=S;dy++)for(int dx=-S;dx<=S;dx++){
    const float*a=hv[p+1],*b=hv[p]; int s=(dy+S)*SN+dx+S;
    for(int y=0;y<h;y++){ int qy=y+dy; for(int x=0;x<w;x++){ int qx=x+dx; if(qy<0||qy>=h||qx<0||qx>=w){D[y*w+x]=0;M[y*w+x]=0;continue;} float f=a[y*w+x],g=b[qy*w+qx]; D[y*w+x]=fabsf(f-g); M[y*w+x]=f>g?f:g; } }
    for(int x=0;x<=w;x++){I[x]=0;J[x]=0;} for(int y=0;y<h;y++){ float ri=0,rj=0; I[(y+1)*(w+1)]=0;J[(y+1)*(w+1)]=0; for(int x=0;x<w;x++){ ri+=D[y*w+x]; rj+=M[y*w+x]; I[(y+1)*(w+1)+x+1]=I[y*(w+1)+x+1]+ri; J[(y+1)*(w+1)+x+1]=J[y*(w+1)+x+1]+rj; } }
    gd[s]+=pw[p]*I[h*(w+1)+w]; gm[s]+=pw[p]*J[h*(w+1)+w];
    for(int j=0;j<ny;j++)for(int i=0;i<nx;i++){ int cx=(i*step+step/2)/2,cy=(j*step+step/2)/2; int x0=cx-R<0?0:cx-R,x1=cx+R+1>w?w:cx+R+1,y0=cy-R<0?0:cy-R,y1=cy+R+1>h?h:cy+R+1; float d=I[y1*(w+1)+x1]-I[y0*(w+1)+x1]-I[y1*(w+1)+x0]+I[y0*(w+1)+x0], m=J[y1*(w+1)+x1]-J[y0*(w+1)+x1]-J[y1*(w+1)+x0]+J[y0*(w+1)+x0]; size_t o=((size_t)j*nx+i)*SN*SN+s; cd[o]+=pw[p]*d; cm[o]+=pw[p]*m; } }
  // the whole picture's motion
  double best=1e9; int gx=0,gy=0; for(int dy=-S;dy<=S;dy++)for(int dx=-S;dx<=S;dx++){ int s=(dy+S)*SN+dx+S; double c=gm[s]>1?gd[s]/gm[s]:1e8; c+=.0015*(dx*dx+dy*dy); if(c<best){best=c;gx=dx;gy=dy;} }
  double tot=gm[S*SN+S]; if(tot<20){ G[0]=G[1]=0; for(int i=0;i<nx*ny;i++){VX[i]=VY[i]=CF[i]=0;} free(cd);free(cm);free(I);free(J); return 0; }
  #define GC(x,y) (gm[((y)+S)*SN+(x)+S]>1?gd[((y)+S)*SN+(x)+S]/gm[((y)+S)*SN+(x)+S]:1)
  double sx=0,sy=0; if(abs(gx)<S){double a=GC(gx-1,gy),c=GC(gx+1,gy),b=GC(gx,gy),k=a-2*b+c; if(k>1e-6){sx=(a-c)/(2*k); if(sx>.5)sx=.5; if(sx<-.5)sx=-.5;}} if(abs(gy)<S){double a=GC(gx,gy-1),c=GC(gx,gy+1),b=GC(gx,gy),k=a-2*b+c; if(k>1e-6){sy=(a-c)/(2*k); if(sy>.5)sy=.5; if(sy<-.5)sy=-.5;}}
  G[0]=2*(gx+sx); G[1]=2*(gy+sy);
  float*tx=malloc(4*nx*ny),*ty=malloc(4*nx*ny),*tc=malloc(4*nx*ny);
  for(int k=0;k<nx*ny;k++){ float*d=cd+(size_t)k*SN*SN,*m=cm+(size_t)k*SN*SN; float act=m[S*SN+S]; float bc=1e9; int bx=0,by=0; double mean=0; int cnt=0;
    for(int dy=-S;dy<=S;dy++)for(int dx=-S;dx<=S;dx++){ int s=(dy+S)*SN+dx+S; float c0=m[s]>.5f?d[s]/m[s]:1.f; mean+=c0; cnt++; float ex=dx-(gx+sx),ey=dy-(gy+sy); float c=c0+.0015f*(ex*ex+ey*ey); if(c<bc){bc=c;bx=dx;by=dy;} }
    #define LC(x,y) (m[((y)+S)*SN+(x)+S]>.5f?d[((y)+S)*SN+(x)+S]/m[((y)+S)*SN+(x)+S]:1.f)
    mean/=cnt; float fx=0,fy=0; if(abs(bx)<S){float a=LC(bx-1,by),c=LC(bx+1,by),b=LC(bx,by),q=a-2*b+c; if(q>1e-5f){fx=(a-c)/(2*q); if(fx>.5f)fx=.5f; if(fx<-.5f)fx=-.5f;}} if(abs(by)<S){float a=LC(bx,by-1),c=LC(bx,by+1),b=LC(bx,by),q=a-2*b+c; if(q>1e-5f){fy=(a-c)/(2*q); if(fy>.5f)fy=.5f; if(fy<-.5f)fy=-.5f;}}
    float sharp=(float)(mean-LC(bx,by)); if(sharp<0)sharp=0; float a=act/(act+25.f); tx[k]=2*(bx+fx); ty[k]=2*(by+fy); tc[k]=a*sharp; }
  // One field out of all: each point listens to its neighbours as far as they are sure, and a little to the whole.
  for(int j=0;j<ny;j++)for(int i=0;i<nx;i++){ double sw=.012,ax=.012*G[0],ay=.012*G[1]; for(int q=-4;q<=4;q++)for(int p=-4;p<=4;p++){ int x=i+p,y=j+q; if(x<0||y<0||x>=nx||y>=ny)continue; double e=exp(-(p*p+q*q)*(double)step*step/(2.*11*11))*tc[y*nx+x]; sw+=e; ax+=e*tx[y*nx+x]; ay+=e*ty[y*nx+x]; } VX[j*nx+i]=ax/sw; VY[j*nx+i]=ay/sw; CF[j*nx+i]=sw; }
  free(tx);free(ty);free(tc);free(cd);free(cm);free(I);free(J); return 1; }
static void at(const float*VX,const float*VY,int step,float x,float y,float*u,float*v){ int nx=W/step,ny=H/step; float gx=(x-step/2.f)/step,gy=(y-step/2.f)/step; if(gx<0)gx=0; if(gy<0)gy=0; if(gx>nx-1.001f)gx=nx-1.001f; if(gy>ny-1.001f)gy=ny-1.001f; int a=(int)gx,b=(int)gy; float p=gx-a,q=gy-b; int o=b*nx+a; *u=(VX[o]*(1-p)+VX[o+1]*p)*(1-q)+(VX[o+nx]*(1-p)+VX[o+nx+1]*p)*q; *v=(VY[o]*(1-p)+VY[o+1]*p)*(1-q)+(VY[o+nx]*(1-p)+VY[o+nx+1]*p)*q; }
// Where the air over (x,y) in L minutes is now.
void upstream(const float*VX,const float*VY,int step,float x,float y,float L,float*ox,float*oy){ while(L>0){ float d=L<5?L:5; float u,v; at(VX,VY,step,x,y,&u,&v); float mx=x-u*d/20,my=y-v*d/20; at(VX,VY,step,mx,my,&u,&v); x-=u*d/10; y-=v*d/10; L-=d; } *ox=x; *oy=y; }
#define KX 1.27f
#define KY 1.382f
static void disc(const signed char*q,float x,float y,float r,float*out){ // r in km: mean, f12, f18, f24, f32, known
  int rx=(int)(r/KX)+1,ry=(int)(r/KY)+1,cx=(int)floorf(x+.5f),cy=(int)floorf(y+.5f); float n=0,m=0,f[4]={0}; for(int j=cy-ry;j<=cy+ry;j++)for(int i=cx-rx;i<=cx+rx;i++){ float ex=(i-x)*KX,ey=(j-y)*KY; if(ex*ex+ey*ey>r*r)continue; if(i<0||j<0||i>=W||j>=H)continue; signed char c=q[j*W+i]; n++; m+=val(c); if(c>=12)f[0]++; if(c>=18)f[1]++; if(c>=24)f[2]++; if(c>=32)f[3]++; }
  if(n<1){ for(int i=0;i<6;i++)out[i]=0; return; } out[0]=m/n; for(int i=0;i<4;i++)out[1+i]=f[i]/n; out[5]=1; }
// Everything known about station s for each lead. gauges: gx,gy in cells, g10 wet last ten minutes, g60 wet last hour
#define NF 24
void features(const signed char*fr,int n,const float*VX,const float*VY,int step,int ns,const float*sx,const float*sy,int ng,const float*gx,const float*gy,const float*g10,const float*g60,int nl,const float*leads,float*out){
  // how often an echo really reaches the ground, and rain without echo, round each gauge
  float*ez=malloc(4*ng*2); for(int g=0;g<ng;g++){ float d[6]; disc(fr,gx[g],gy[g],2.6f,d); ez[g]=d[2]>=.34f?1:0; ez[ng+g]=d[0]; }
  for(int s=0;s<ns;s++){ double e1=0,e0=0,w1=0,w0=0; for(int g=0;g<ng;g++){ float dx=(gx[g]-sx[s])*KX,dy=(gy[g]-sy[s])*KY,d2=dx*dx+dy*dy; if(d2<.36f||d2>90*90)continue; float w=expf(-d2/(2*28*28)); if(ez[g]>0){w1+=w;e1+=w*(g60[g]>=.5f);} else {w0+=w;e0+=w*(g60[g]>=.5f);} }
    float eff=(e1+1.2f)/(w1+3.f), dr=(e0+.06f)/(w0+2.f);
    double q1=0,qe=0,q0=0,qd=0; for(int g=0;g<ng;g++){ float dx=(gx[g]-sx[s])*KX,dy=(gy[g]-sy[s])*KY,d2=dx*dx+dy*dy; if(d2<.36f||d2>40*40)continue; float w=expf(-d2/(2*10*10)); if(ez[g]>0){q1+=w;qe+=w*(g60[g]>=.5f);} else {q0+=w;qd+=w*(g60[g]>=.5f);} } float eff2=(qe+1.5f*eff)/(q1+1.5f), dr2=(qd+1.5f*dr)/(q0+1.5f);
    double aw=.2,am=0,am6=0,a1=.2,a1n=0,a16=0; for(int g=0;g<ng;g++){ float dx=(gx[g]-sx[s])*KX,dy=(gy[g]-sy[s])*KY,d2=dx*dx+dy*dy; if(d2<.36f||d2>400)continue; float w=expf(-d2/(2*5.f*5.f)); aw+=w; am+=w*fminf(g10[g],6); am6+=w*fminf(g60[g],20); float v=expf(-d2/(2*2.2f*2.2f)); a1+=v; a1n+=v*(g10[g]>=.5f); a16+=v*(g60[g]>=.5f); }
    for(int l=0;l<nl;l++){ float L=leads[l],ux,uy; upstream(VX,VY,step,sx[s],sy[s],L,&ux,&uy); float r=2.2f+.085f*L; float a[6],c[6],b[6],px,py; disc(fr,ux,uy,r,a); disc(fr,ux,uy,2.0f,c); if(n>2){ upstream(VX,VY,step,ux,uy,20,&px,&py); disc(fr+2*W*H,px,py,r,b);} else memcpy(b,a,sizeof b);
      float sg=3.5f+.05f*L; double lw=.25,ln=0,ew=.25,en=0,hw=.25,hn=0; for(int g=0;g<ng;g++){ float ex=(gx[g]-sx[s])*KX,ey=(gy[g]-sy[s])*KY; float e2=ex*ex+ey*ey; if(e2<.36f)continue; if(e2<30*30){ float w=expf(-e2/(2*5.f*5.f)); ew+=w; en+=w*(g10[g]>=.5f); hw+=w; hn+=w*(g60[g]>=.5f); } float dx=(gx[g]-ux)*KX,dy=(gy[g]-uy)*KY,d2=dx*dx+dy*dy; if(d2<16*sg*sg){ float w=expf(-d2/(2*sg*sg)); lw+=w; ln+=w*(g10[g]>=.5f); } }
      float*o=out+((size_t)s*nl+l)*NF; o[0]=a[0]; o[1]=a[1]; o[2]=a[2]; o[3]=a[3]; o[4]=a[4]; o[5]=c[0]; o[6]=a[0]-b[0]; o[7]=ln/lw; o[8]=en/ew; o[9]=hn/hw; o[10]=eff; o[11]=dr; o[12]=c[2]; o[13]=L; o[14]=eff2; o[15]=dr2; o[16]=am/aw; o[17]=am6/aw; o[18]=a1n/a1; o[19]=a16/a1; { float z=a[0],f=a[2],qx=ux,qy=uy; int m=1; for(int k=1;k<n&&k<4;k++){ float t[6],nx,ny; upstream(VX,VY,step,qx,qy,10,&nx,&ny); qx=nx;qy=ny; disc(fr+k*W*H,qx,qy,r,t); z+=t[0]; f+=t[2]; m++; } o[20]=z/m; o[21]=f/m; } { float e[6]; disc(fr,sx[s],sy[s],3.f,e); o[22]=e[0]; o[23]=e[2]; } } }
  free(ez); }

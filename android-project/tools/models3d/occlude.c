// How much sky a point sees: rays against a grid of triangles.
#include <math.h>
#include <stdlib.h>
#include <string.h>
typedef float F; typedef struct{F x,y,z;} V; static V s(V a,V b){V r={a.x-b.x,a.y-b.y,a.z-b.z};return r;} static V cr(V a,V b){V r={a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x};return r;} static F d(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;}
static int hit(V o,V w,V a,V b,V c,F m){V e=s(b,a),f=s(c,a),p=cr(w,f);F t=d(e,p);if(fabsf(t)<1e-12f)return 0;F i=1/t;V q=s(o,a);F u=d(q,p)*i;if(u<0||u>1)return 0;V r=cr(q,e);F v=d(w,r)*i;if(v<0||u+v>1)return 0;F k=d(f,r)*i;return k>1e-4f&&k<m;}
void ao(const F*P,const F*N,int n,const int*T,int m,F reach,int rays,int ground,F*out){
 V lo={1e9,1e9,1e9},hi={-1e9,-1e9,-1e9};const V*p=(const V*)P,*nn=(const V*)N;for(int i=0;i<n;i++){V q=p[i];if(q.x<lo.x)lo.x=q.x;if(q.y<lo.y)lo.y=q.y;if(q.z<lo.z)lo.z=q.z;if(q.x>hi.x)hi.x=q.x;if(q.y>hi.y)hi.y=q.y;if(q.z>hi.z)hi.z=q.z;}
 F size=fmaxf(hi.x-lo.x,fmaxf(hi.y-lo.y,hi.z-lo.z));F h=size/40+1e-5f;int gx=(hi.x-lo.x)/h+1,gy=(hi.y-lo.y)/h+1,gz=(hi.z-lo.z)/h+1;int nc=gx*gy*gz;int*st=calloc(nc+1,4);int*it=0;
 for(int pass=0;pass<2;pass++){for(int t=0;t<m;t++){V a=p[T[t*3]],b=p[T[t*3+1]],c=p[T[t*3+2]];int x0=(fminf(a.x,fminf(b.x,c.x))-lo.x)/h,x1=(fmaxf(a.x,fmaxf(b.x,c.x))-lo.x)/h,y0=(fminf(a.y,fminf(b.y,c.y))-lo.y)/h,y1=(fmaxf(a.y,fmaxf(b.y,c.y))-lo.y)/h,z0=(fminf(a.z,fminf(b.z,c.z))-lo.z)/h,z1=(fmaxf(a.z,fmaxf(b.z,c.z))-lo.z)/h;for(int z=z0;z<=z1&&z<gz;z++)for(int y=y0;y<=y1&&y<gy;y++)for(int x=x0;x<=x1&&x<gx;x++){int k=(z*gy+y)*gx+x;if(pass)it[--st[k]]=t;else st[k]++;}}if(!pass){int q=0;for(int k=0;k<nc;k++){q+=st[k];st[k]=q;}st[nc]=q;it=malloc(4*(q+1));}}
 V*dir=malloc(sizeof(V)*rays);for(int i=0;i<rays;i++){F y=1-(i+.5f)/rays*2,r=sqrtf(1-y*y),a=i*2.39996f;V q={cosf(a)*r,y,sinf(a)*r};dir[i]=q;}
 for(int i=0;i<n;i++){V q=nn[i];V o={p[i].x+q.x*size*.002f,p[i].y+q.y*size*.002f,p[i].z+q.z*size*.002f};F sum=0,all=0;for(int k=0;k<rays;k++){V w=dir[k];F c=d(w,q);if(c<.05f)continue;all+=c;F mx=reach;int blocked=0;if(ground&&w.y<-.01f&&o.y/-w.y<mx)blocked=1;if(!blocked){F stp=h*.7f;int last=-1;for(F t=0;t<mx&&!blocked;t+=stp){F x=(o.x+w.x*t-lo.x)/h,y=(o.y+w.y*t-lo.y)/h,z=(o.z+w.z*t-lo.z)/h;if(x<0||y<0||z<0||x>=gx||y>=gy||z>=gz)continue;int cell=((int)z*gy+(int)y)*gx+(int)x;if(cell==last)continue;last=cell;for(int e=st[cell];e<st[cell+1];e++){int*a=(int*)T+it[e]*3;if(hit(o,w,p[a[0]],p[a[1]],p[a[2]],mx)){blocked=1;break;}}}}if(!blocked)sum+=c;}out[i]=all>0?sum/all:1;}
 free(st);free(it);free(dir);}

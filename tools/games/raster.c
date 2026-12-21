// маленький растеризатор: G-буфер (цвет, глубина, нормаль, свечение), орто-проход для теней, проход прозрачных
#include <math.h>
#include <stdlib.h>
typedef struct{float x,y,z,u,v;}V;
static int clipn(const V*a,int n,V*o,float nr){int m=0;for(int i=0;i<n;i++){V p=a[i],q=a[(i+1)%n];int ip=p.z<nr,iq=q.z<nr;if(ip)o[m++]=p;if(ip!=iq){float t=(nr-p.z)/(q.z-p.z);V r={p.x+(q.x-p.x)*t,p.y+(q.y-p.y)*t,nr,p.u+(q.u-p.u)*t,p.v+(q.v-p.v)*t};o[m++]=r;}}return m;}
/* mode 0: G-буфер, 1: только глубина (тени), 2: прозрачные поверх col */
void draw(int n,const float*P,const float*UV,const int*tid,const float*N,const float*emi,const float*alp,const int*flg,
 const float*tex,const int*toff,const int*tw,const int*th,const float*eye,const float*R,float f,int W,int H,int ortho,int mode,
 float*zb,float*alb,float*nb,float*eb,float*lit){
 for(int t=0;t<n;t++){
  const float*p=P+t*9,*uv=UV+t*6,*nn=N+t*3;
  if(!ortho&&!(flg[t]&1)){float d=nn[0]*(p[0]-eye[0])+nn[1]*(p[1]-eye[1])+nn[2]*(p[2]-eye[2]);if(d>=0)continue;}
  V a[3],c[8];for(int i=0;i<3;i++){float x=p[i*3]-eye[0],y=p[i*3+1]-eye[1],z=p[i*3+2]-eye[2];
   a[i].x=R[0]*x+R[1]*y+R[2]*z;a[i].y=R[3]*x+R[4]*y+R[5]*z;a[i].z=R[6]*x+R[7]*y+R[8]*z;a[i].u=uv[i*2];a[i].v=uv[i*2+1];}
  int m=3;if(ortho){for(int i=0;i<3;i++)c[i]=a[i];}else m=clipn(a,3,c,-.1f);
  if(m<3)continue;
  float X[8],Y[8],I[8],U[8],Q[8];
  for(int i=0;i<m;i++){float iz=ortho?1.f:-1.f/c[i].z;X[i]=W*.5f+c[i].x*iz*f;Y[i]=H*.5f-c[i].y*iz*f;I[i]=ortho?-c[i].z:iz;U[i]=c[i].u*iz;Q[i]=c[i].v*iz;}
  const float*tx=tex+toff[tid[t]];int w=tw[tid[t]],h=th[tid[t]];
  for(int k=1;k<m-1;k++){int A=0,B=k,C=k+1;
   float x0=fminf(X[A],fminf(X[B],X[C])),x1=fmaxf(X[A],fmaxf(X[B],X[C])),y0=fminf(Y[A],fminf(Y[B],Y[C])),y1=fmaxf(Y[A],fmaxf(Y[B],Y[C]));
   int ix0=x0<0?0:(int)x0,ix1=x1>W-1?W-1:(int)x1+1,iy0=y0<0?0:(int)y0,iy1=y1>H-1?H-1:(int)y1+1;if(ix1>W-1)ix1=W-1;if(iy1>H-1)iy1=H-1;
   float d=(Y[B]-Y[C])*(X[A]-X[C])+(X[C]-X[B])*(Y[A]-Y[C]);if(fabsf(d)<1e-9f)continue;float id=1.f/d;
   for(int y=iy0;y<=iy1;y++)for(int x=ix0;x<=ix1;x++){float px=x+.5f,py=y+.5f;
    float u=((Y[B]-Y[C])*(px-X[C])+(X[C]-X[B])*(py-Y[C]))*id,v=((Y[C]-Y[A])*(px-X[C])+(X[A]-X[C])*(py-Y[C]))*id,g=1-u-v;
    if(u<-1e-5f||v<-1e-5f||g<-1e-5f)continue;
    float q=u*I[A]+v*I[B]+g*I[C],z=ortho?q:1.f/q;int o=y*W+x;
    if(z>=zb[o]-(mode==2?0.f:1e-5f))continue;
    float s=u*U[A]+v*U[B]+g*U[C],r=u*Q[A]+v*Q[B]+g*Q[C];if(!ortho){s*=z;r*=z;}
    int tu=(int)floorf(s+1e-4f)%w,tv=(int)floorf(r+1e-4f)%h;if(tu<0)tu+=w;if(tv<0)tv+=h;
    const float*c4=tx+(tv*w+tu)*4;
    if(mode==2){float al=alp[t]*c4[3]/255.f;if(al<=0)continue;float L=emi[t];for(int j=0;j<3;j++){float ld=L>0?L:lit[j];alb[o*3+j]=alb[o*3+j]*(1-al)+fminf(255.f,c4[j]*ld)*al;}continue;}
    if(c4[3]<100)continue;
    zb[o]=z;if(mode==1)continue;
    for(int j=0;j<3;j++){alb[o*3+j]=c4[j];nb[o*3+j]=nn[j];}eb[o]=emi[t];
   }}
 }}

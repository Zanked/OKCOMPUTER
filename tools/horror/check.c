// Проверка дома: из точек, где ходит игрок, лучи во все стороны; ищет изнанку, пустоту и наложенные грани.
// Вход: int nt,nc,nr; треугольники (9 float + int id); камеры (3 float). Выход: события (int вид, int id1, int id2, float x,y,z, cx,cy,cz)
#include <stdio.h>
#include <stdlib.h>
#include <math.h>
typedef struct{float ax,ay,az,ux,uy,uz,vx,vy,vz,nx,ny,nz,d,uu,uv,vv,iD;int id;}T;
static unsigned long long s=88172645463325252ULL;static float R(){s^=s<<13;s^=s>>7;s^=s<<17;return(s>>40)/16777216.f;}
int main(int c,char**A){FILE*F=fopen(A[1],"rb"),*O=fopen(A[2],"wb");int h[3];fread(h,4,3,F);int n=h[0],m=h[1],r=h[2];T*t=malloc(n*sizeof(T));
 for(int i=0;i<n;i++){float q[9];int id;fread(q,4,9,F);fread(&id,4,1,F);T*k=t+i;k->id=id;k->ax=q[0];k->ay=q[1];k->az=q[2];k->ux=q[3]-q[0];k->uy=q[4]-q[1];k->uz=q[5]-q[2];k->vx=q[6]-q[0];k->vy=q[7]-q[1];k->vz=q[8]-q[2];
  float x=k->uy*k->vz-k->uz*k->vy,y=k->uz*k->vx-k->ux*k->vz,z=k->ux*k->vy-k->uy*k->vx,l=sqrtf(x*x+y*y+z*z);if(l<1e-12f)l=1;k->nx=x/l;k->ny=y/l;k->nz=z/l;k->d=k->nx*k->ax+k->ny*k->ay+k->nz*k->az;
  k->uu=k->ux*k->ux+k->uy*k->uy+k->uz*k->uz;k->uv=k->ux*k->vx+k->uy*k->vy+k->uz*k->vz;k->vv=k->vx*k->vx+k->vy*k->vy+k->vz*k->vz;k->iD=1/(k->uu*k->vv-k->uv*k->uv);}
 float*C=malloc(m*12);fread(C,12,m,F);
 for(int i=0;i<m;i++)for(int j=0;j<r;j++){float ox=C[i*3],oy=C[i*3+1],oz=C[i*3+2],a=6.2831853f*R(),w=2*R()-1,q=sqrtf(1-w*w),dx=q*cosf(a),dy=w,dz=q*sinf(a);
  float b1=1e9,b2=1e9;int i1=-1,i2=-1,bk=0;float tb=1e9;int ib=-1;
  for(int k=0;k<n;k++){T*p=t+k;float dn=p->nx*dx+p->ny*dy+p->nz*dz;if(fabsf(dn)<1e-6f)continue;float u=(p->d-(p->nx*ox+p->ny*oy+p->nz*oz))/dn;if(u<.04f||u>=b2&&u>=tb)continue;
   float x=ox+dx*u-p->ax,y=oy+dy*u-p->ay,z=oz+dz*u-p->az,U=x*p->ux+y*p->uy+z*p->uz,V=x*p->vx+y*p->vy+z*p->vz,g=(p->vv*U-p->uv*V)*p->iD,e=(p->uu*V-p->uv*U)*p->iD;if(g<-2e-6f||e<-2e-6f||g+e>1+2e-6f)continue;
   if(dn>0){if(u<tb){tb=u;ib=k;}}else if(u<b1){if(i1<0||t[i1].id!=p->id){b2=b1;i2=i1;}b1=u;i1=k;}else if(u<b2&&(i1<0||t[i1].id!=p->id)){b2=u;i2=k;}}
  int kind=0,x1=-1,x2=-1;float T0=0;
  if(i1<0){kind=1;x1=ib<0?-1:t[ib].id;T0=tb<1e8?tb:3;}else if(tb<b1-3e-4f){kind=2;x1=t[ib].id;x2=t[i1].id;T0=tb;}else if(i2>=0&&b2-b1<4e-4f){kind=3;x1=t[i1].id;x2=t[i2].id;T0=b1;}
  if(kind){int o[3]={kind,x1,x2};float g[6]={ox+dx*T0,oy+dy*T0,oz+dz*T0,ox,oy,oz};fwrite(o,4,3,O);fwrite(g,4,6,O);}}
 return 0;}

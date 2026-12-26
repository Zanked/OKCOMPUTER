// Свет в дом хоррор-аддона: для каждой точки (место, нормаль, деталь) считает освещённость от четырёх наборов ламп.
// Вход: сцена из коробок и точки (bake.in, float32), выход: 4 числа на точку. Сборка: gcc -O3 -march=native -ffast-math -fopenmp
#include <stdio.h>
#include <stdlib.h>
#include <math.h>
#include <omp.h>
typedef struct{float x,y,z;}V;
static inline V v(float a,float b,float c){V r={a,b,c};return r;}
static inline V add(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);}static inline V sub(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);}
static inline V mul(V a,float s){return v(a.x*s,a.y*s,a.z*s);}static inline float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;}static inline V norm(V a){return mul(a,1/sqrtf(dot(a,a)));}
typedef struct{V c,h,X,Y,Z;float alb,e;int dyn,set;float rad;}B;
static B*b;static int n;static int L[64][64],nl[64];
static inline V loc(const B*q,V d){return v(dot(d,q->X),dot(d,q->Y),dot(d,q->Z));}
static inline V wor(const B*q,V d){return add(add(mul(q->X,d.x),mul(q->Y,d.y)),mul(q->Z,d.z));}
static inline float hit(const B*q,V o,V d,int*f){V p=loc(q,sub(o,q->c)),r=loc(q,d);float t0=-1e9,t1=1e9;int a=0;float P[3]={p.x,p.y,p.z},D[3]={r.x,r.y,r.z},H[3]={q->h.x,q->h.y,q->h.z};
 for(int i=0;i<3;i++){float iv=1/(fabsf(D[i])<1e-9f?1e-9f:D[i]);float u=(-H[i]-P[i])*iv,w=(H[i]-P[i])*iv;if(u>w){float s=u;u=w;w=s;}if(u>t0){t0=u;a=i;}if(w<t1)t1=w;}
 if(t0>t1||t0<1e-4f)return 1e9;*f=a*2+(D[a]>0);return t0;}
#define SKIP(q) ((q)->dyn&&(q)->dyn!=dyn)
static float trace(V o,V d,int dyn,int*id,int*f,float mx){float t=mx;*id=-1;for(int i=0;i<n;i++){B*q=b+i;if(SKIP(q))continue;V k_=sub(q->c,o);float k=dot(k_,d),r=q->rad;if(k+r<0||k-r>t||dot(k_,k_)-k*k>r*r)continue;int g;float u=hit(q,o,d,&g);if(u<t){t=u;*id=i;*f=g;}}return t;}
static int occ(V o,V d,int dyn,float mx,int skip){for(int i=0;i<n;i++){B*q=b+i;if(i==skip||SKIP(q))continue;V k_=sub(q->c,o);float k=dot(k_,d),r=q->rad;if(k+r<0||k-r>mx||dot(k_,k_)-k*k>r*r)continue;int g;if(hit(q,o,d,&g)<mx)return 1;}return 0;}
typedef unsigned long long U;static inline float R(U*s){*s^=*s<<13;*s^=*s>>7;*s^=*s<<17;return(*s>>40)/16777216.f;}
static V nrm(const B*q,int f){V N=f/2==0?q->X:f/2==1?q->Y:q->Z;return f&1?mul(N,-1):N;}
static V cosd(V N,U*s){float a=6.2831853f*R(s),z=R(s),r=sqrtf(z);V t=fabsf(N.x)>.5f?v(0,1,0):v(1,0,0);V x=norm(sub(t,mul(N,dot(t,N))));V y=v(N.y*x.z-N.z*x.y,N.z*x.x-N.x*x.z,N.x*x.y-N.y*x.x);return norm(add(add(mul(x,r*cosf(a)),mul(y,r*sinf(a))),mul(N,sqrtf(1-z))));}
static float direct(V p,V N,int dyn,int set,U*s){if(!nl[set])return 0;int j=L[set][(int)(R(s)*nl[set])%nl[set]];B*g=b+j;float ax=g->h.y*g->h.z,ay=g->h.x*g->h.z,az=g->h.x*g->h.y,sm=ax+ay+az,r=R(s)*sm,u=2*R(s)-1,w=2*R(s)-1,sg=R(s)<.5f?-1:1;V q;int f;
 if(r<ax){q=v(sg*g->h.x,u*g->h.y,w*g->h.z);f=0;}else if(r<ax+ay){q=v(u*g->h.x,sg*g->h.y,w*g->h.z);f=2;}else{q=v(u*g->h.x,w*g->h.y,sg*g->h.z);f=4;}if(sg<0)f++;
 V to=sub(add(g->c,wor(g,q)),p);float D2=dot(to,to),D=sqrtf(D2);V d=mul(to,1/D);float c1=dot(N,d),c2=-dot(nrm(g,f),d);if(c1<=0||c2<=0||occ(p,d,dyn,D-1e-3f,j))return 0;float G=c1*c2/(3.14159f*D2)*8*sm*nl[set];return (G>12?12:G)*g->e;}
int main(int ac,char**A){FILE*F=fopen(A[1],"rb");int hd[4];if(fread(hd,4,4,F)!=4)return 1;n=hd[0];int N=hd[1],S=hd[2];b=calloc(n,sizeof(B));
 for(int i=0;i<n;i++){float q[20];if(fread(q,4,20,F)!=20)return 1;B*k=b+i;k->c=v(q[0],q[1],q[2]);k->h=v(q[3],q[4],q[5]);k->X=v(q[6],q[7],q[8]);k->Y=v(q[9],q[10],q[11]);k->Z=v(q[12],q[13],q[14]);k->alb=q[15];k->e=q[16];k->dyn=q[17];k->set=q[18];k->rad=sqrtf(dot(k->h,k->h));if(k->e>0)L[k->set][nl[k->set]++]=i;}
 float*P=malloc(N*44L);if(fread(P,44,N,F)!=N)return 1;fclose(F);float*O=calloc(N,16);
 #pragma omp parallel for schedule(dynamic,64)
 for(int i=0;i<N;i++){float*q=P+i*11;U s=(i*7919ULL+12345)*2654435761ULL+99;for(int k=0;k<4;k++)R(&s);V p0=v(q[0],q[1],q[2]),N0=v(q[3],q[4],q[5]);int dyn=q[6];
  for(int c=0;c<4;c++){int set=q[7+c];if(set<0)continue;double E=0;int amb=c==0;
   for(int k=0;k<S;k++){V p=p0,Nn=N0;float T=1;
    if(amb){V d=cosd(Nn,&s);int id,f;float t=trace(p,d,dyn,&id,&f,1.6f);E+=.30f*(id<0?1:t/1.6f*.6f);}
    if(set==0)continue;
    for(int e=0;e<5;e++){float q_=direct(p,Nn,dyn,set,&s);E+=T*(e&&q_>4?4:q_);V d=cosd(Nn,&s);int id,f;float t=trace(p,d,dyn,&id,&f,60);if(id<0)break;B*g=b+id;if(g->e>0)break;T*=g->alb;if(e>1){if(R(&s)>.7f)break;T/=.7f;}Nn=nrm(g,f);p=add(add(p,mul(d,t)),mul(Nn,2e-4f));}}
   O[i*4+c]=E/S;}}
 F=fopen(A[2],"wb");fwrite(O,16,N,F);fclose(F);return 0;}

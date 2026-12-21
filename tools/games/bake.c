// Запекание света в текстуры: дерево BVH по треугольникам сцены и лучи к солнцу и в полусферу.
#include <math.h>
#include <stdlib.h>
#include <string.h>
typedef struct{float a[3],b[3];int l,n;}Node;                 // n>0 — лист: треугольники [l, l+n); иначе дети l и l+1
static Node*N_;static int nn;static float*T;static int*ord;static float*C;static int nt;
static void bounds(int s,int e,float*a,float*b){for(int k=0;k<3;k++){a[k]=1e9f;b[k]=-1e9f;}for(int i=s;i<e;i++){const float*t=T+ord[i]*9;for(int v=0;v<3;v++)for(int k=0;k<3;k++){float q=t[v*3+k];if(q<a[k])a[k]=q;if(q>b[k])b[k]=q;}}}
static int ax;static int cmp(const void*p,const void*q){float a=C[*(int*)p*3+ax],b=C[*(int*)q*3+ax];return a<b?-1:a>b;}
static void split(int id,int s,int e){bounds(s,e,N_[id].a,N_[id].b);if(e-s<=4){N_[id].l=s;N_[id].n=e-s;return;}
 float best=-1;for(int k=0;k<3;k++){float d=N_[id].b[k]-N_[id].a[k];if(d>best){best=d;ax=k;}}qsort(ord+s,e-s,sizeof(int),cmp);int m=(s+e)/2,c=nn;nn+=2;N_[id].l=c;N_[id].n=0;split(c,s,m);split(c+1,m,e);}
void build(int n,const float*tris){nt=n;free(T);free(ord);free(C);free(N_);T=malloc(n*36);memcpy(T,tris,n*36);ord=malloc(n*4);C=malloc(n*12);N_=malloc(sizeof(Node)*(2*n+2));
 for(int i=0;i<n;i++){ord[i]=i;for(int k=0;k<3;k++)C[i*3+k]=(T[i*9+k]+T[i*9+3+k]+T[i*9+6+k])/3;}nn=1;if(n)split(0,0,n);}
static int hit(const float*o,const float*d,float tmax,float*tout,int any){if(!nt)return -1;float inv[3];for(int k=0;k<3;k++)inv[k]=1.f/(fabsf(d[k])<1e-9f?1e-9f:d[k]);int st[64],sp=0,res=-1;st[sp++]=0;float t0=tmax;
 while(sp){const Node*q=N_+st[--sp];float lo=0,hi=t0;for(int k=0;k<3;k++){float a=(q->a[k]-o[k])*inv[k],b=(q->b[k]-o[k])*inv[k];if(a>b){float z=a;a=b;b=z;}if(a>lo)lo=a;if(b<hi)hi=b;}if(lo>hi)continue;
  if(!q->n){st[sp++]=q->l;st[sp++]=q->l+1;continue;}
  for(int i=q->l;i<q->l+q->n;i++){const float*t=T+ord[i]*9;float e1[3],e2[3],p[3],s[3],r[3];for(int k=0;k<3;k++){e1[k]=t[3+k]-t[k];e2[k]=t[6+k]-t[k];s[k]=o[k]-t[k];}
   p[0]=d[1]*e2[2]-d[2]*e2[1];p[1]=d[2]*e2[0]-d[0]*e2[2];p[2]=d[0]*e2[1]-d[1]*e2[0];float det=e1[0]*p[0]+e1[1]*p[1]+e1[2]*p[2];if(fabsf(det)<1e-10f)continue;det=1/det;float u=(s[0]*p[0]+s[1]*p[1]+s[2]*p[2])*det;if(u<-1e-5f||u>1.00001f)continue;
   r[0]=s[1]*e1[2]-s[2]*e1[1];r[1]=s[2]*e1[0]-s[0]*e1[2];r[2]=s[0]*e1[1]-s[1]*e1[0];float v=(d[0]*r[0]+d[1]*r[1]+d[2]*r[2])*det;if(v<-1e-5f||u+v>1.00001f)continue;float w=(e2[0]*r[0]+e2[1]*r[1]+e2[2]*r[2])*det;if(w>1e-4f&&w<t0){t0=w;res=ord[i];if(any){*tout=w;return res;}}}}
 *tout=t0;return res;}
static float rnd(unsigned*s){*s^=*s<<13;*s^=*s>>17;*s^=*s<<5;return (*s&0xffffff)/16777216.f;}
/* p, nrm — точки и нормали; sun — направление на солнце; soft — размер солнца; R — радиус затемнения углов.
   out: тень 0..1, заслонённость 0..1, отражённый цвет rgb (albT — цвет треугольника, уже освещённый) */
void light(int n,const float*p,const float*nrm,const float*sun,float soft,int ns,float R,int na,const float*albT,const float*castS,float*out){
 #pragma omp parallel for schedule(dynamic,256)
 for(int i=0;i<n;i++){unsigned s=2463534242u^(unsigned)(i*2654435761u);if(!s)s=1;const float*q=p+i*3,*m=nrm+i*3;float o[3];for(int k=0;k<3;k++)o[k]=q[k]+m[k]*.012f;
  float lit=0,nl=m[0]*sun[0]+m[1]*sun[1]+m[2]*sun[2];if(nl>0)for(int j=0;j<ns;j++){float d[3];for(int k=0;k<3;k++)d[k]=sun[k]+(rnd(&s)*2-1)*soft;float t;if(hit(o,d,60,&t,1)<0)lit+=1;}
  float occ=0,b[3]={0,0,0};float a[3]={fabsf(m[0])>.9f?0.f:1.f,fabsf(m[0])>.9f?1.f:0.f,0},x[3],y[3];x[0]=a[1]*m[2]-a[2]*m[1];x[1]=a[2]*m[0]-a[0]*m[2];x[2]=a[0]*m[1]-a[1]*m[0];float l=1/sqrtf(x[0]*x[0]+x[1]*x[1]+x[2]*x[2]);for(int k=0;k<3;k++)x[k]*=l;y[0]=m[1]*x[2]-m[2]*x[1];y[1]=m[2]*x[0]-m[0]*x[2];y[2]=m[0]*x[1]-m[1]*x[0];
  for(int j=0;j<na;j++){float u=(j+rnd(&s))/na,v=rnd(&s)*6.2831853f,r=sqrtf(u),z=sqrtf(u<1?1-u:0),d[3];for(int k=0;k<3;k++)d[k]=x[k]*r*cosf(v)+y[k]*r*sinf(v)+m[k]*z;float t;int h=hit(o,d,R*2.2f,&t,0);if(h>=0){float w=t<R?1-t/R:0;occ+=w;float w2=1-t/(R*2.2f);for(int k=0;k<3;k++)b[k]+=albT[h*3+k]*w2;}}
  out[i*5]=ns?lit/ns:0;out[i*5+1]=occ/na;for(int k=0;k<3;k++)out[i*5+2+k]=b[k]/na;}
}

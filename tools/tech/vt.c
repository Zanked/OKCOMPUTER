// Трассировщик вокселей: фигуры-сетки со своим поворотом, пол, мягкий свет. gcc -O3 -march=native -ffast-math -fopenmp -shared -fPIC
#include <math.h>
#include <stdlib.h>
#include <string.h>
typedef struct{float x,y,z;}V;
static inline V v(float a,float b,float c){V r={a,b,c};return r;}
static inline V add(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);}
static inline V sub(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);}
static inline V mul(V a,float k){return v(a.x*k,a.y*k,a.z*k);}
static inline V had(V a,V b){return v(a.x*b.x,a.y*b.y,a.z*b.z);}
static inline float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;}
static inline V nrm(V a){return mul(a,1/sqrtf(dot(a,a)));}
static inline V cross(V a,V b){return v(a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x);}
typedef struct{int nx,ny,nz;const unsigned short*g;float R[9],T[3],s;const float*tex;int tw,th;float sx0,sy0,sx1,sy1,glow;}Obj; // мир = R*(p*s)+T ; p — в вокселях
typedef struct{float r,g,b,gloss,emit,pad;}Mat; // gloss<0 — экран
typedef struct{float t;V n,p;int m;const Obj*o;}Hit;
static inline float rnd(unsigned*s){*s^=*s<<13;*s^=*s>>17;*s^=*s<<5;return(*s>>8)*(1.f/16777216);}
static int trace(const Obj*O,int n,V o,V d,Hit*h,int any){
  int ok=0;
  for(int k=0;k<n;k++){const Obj*b=O+k;const float*R=b->R;V q=sub(o,v(b->T[0],b->T[1],b->T[2]));float is=1/b->s;
    V lo=mul(v(R[0]*q.x+R[3]*q.y+R[6]*q.z,R[1]*q.x+R[4]*q.y+R[7]*q.z,R[2]*q.x+R[5]*q.y+R[8]*q.z),is);
    V ld=mul(v(R[0]*d.x+R[3]*d.y+R[6]*d.z,R[1]*d.x+R[4]*d.y+R[7]*d.z,R[2]*d.x+R[5]*d.y+R[8]*d.z),is);
    float O3[3]={lo.x,lo.y,lo.z},D[3]={ld.x,ld.y,ld.z};int N[3]={b->nx,b->ny,b->nz};float t0=0,t1=h->t;int ax=-1;
    for(int a=0;a<3;a++){float i=1/(fabsf(D[a])<1e-12f?1e-12f:D[a]);float x=(0-O3[a])*i,y=(N[a]-O3[a])*i;if(x>y){float t=x;x=y;y=t;}if(x>t0){t0=x;ax=a;}if(y<t1)t1=y;}
    if(t0>=t1)continue;
    int c[3],st[3];float tm[3],dt[3];
    for(int a=0;a<3;a++){float p=O3[a]+D[a]*(t0+1e-5f*0);int q=(int)floorf(p);if(a==ax)q=D[a]>0?0:N[a]-1;if(q<0)q=0;if(q>=N[a])q=N[a]-1;c[a]=q;st[a]=D[a]>0?1:-1;float dd=fabsf(D[a])<1e-12f?1e-12f:fabsf(D[a]);dt[a]=1/dd;float e=D[a]>0?q+1:q;tm[a]=(e-O3[a])/(fabsf(D[a])<1e-12f?(D[a]>=0?1e-12f:-1e-12f):D[a]);}
    float t=t0;
    while(1){
      int m=b->g[(c[2]*N[1]+c[1])*N[0]+c[0]];
      if(m&&ax>=0){if(t<h->t){h->t=t;h->m=m;h->o=b;float s=D[ax]>0?-1:1;h->n=v(R[ax]*s,R[3+ax]*s,R[6+ax]*s);h->p=v(O3[0]+D[0]*t,O3[1]+D[1]*t,O3[2]+D[2]*t);ok=1;if(any)return 1;}break;}
      ax=tm[0]<tm[1]?(tm[0]<tm[2]?0:2):(tm[1]<tm[2]?1:2);t=tm[ax];if(t>=t1)break;c[ax]+=st[ax];if(c[ax]<0||c[ax]>=N[ax])break;tm[ax]+=dt[ax];
    }
  }
  return ok;
}
typedef struct{V eye,f,r,u;float zoom;V sun,sunc,sky,hor,flo;float sunr,fy;int spp;float fade;}Cam;
static V env(const Cam*C,V d,int spec){float k=d.y*.5f+.5f;V c=add(mul(C->hor,1-k),mul(C->sky,k));
  if(spec){ // софтбоксы в бликах
    if(d.y>.55f&&fabsf(d.x+.25f)<.28f)c=add(c,v(2.2f,2.2f,2.2f));}
  return c;}
static V hemi(V n,unsigned*s){float a=6.2831853f*rnd(s),z=2*rnd(s)-1,r=sqrtf(fmaxf(0,1-z*z));V p=v(r*cosf(a),r*sinf(a),z);p=add(p,n);float l=dot(p,p);return l<1e-6f?n:mul(p,1/sqrtf(l));}
void render(const Obj*O,int n,const Mat*M,const Cam*C,int W,int H,float*out){
#pragma omp parallel for schedule(dynamic,8)
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){unsigned s=(y*7919u+x*104729u)*2654435761u+12345u;if(!s)s=1;for(int i=0;i<4;i++)rnd(&s);V acc=v(0,0,0);float al=0;
    for(int k=0;k<C->spp;k++){float px=(x+rnd(&s)-W*.5f)/H*2*C->zoom,py=-(y+rnd(&s)-H*.5f)/H*2*C->zoom;V d=nrm(add(C->f,add(mul(C->r,px),mul(C->u,py)))),o=C->eye,th=v(1,1,1);int spec=0;V sum=v(0,0,0);
      for(int b=0;b<4;b++){Hit h;h.t=1e9;int ok=trace(O,n,o,d,&h,0);int fl=0;if(d.y<-1e-5f){float t=(C->fy-o.y)/d.y;if(t>1e-4f&&t<h.t){h.t=t;fl=1;ok=1;}}
        if(!ok){sum=add(sum,had(th,b==0?C->hor:env(C,d,spec)));if(b==0){}break;}
        V p=add(o,mul(d,h.t)),nn,col;float gl=0;
        if(fl){nn=v(0,1,0);col=C->flo;if(b==0){float f=1-expf(-h.t*C->fade);if(rnd(&s)<f){sum=add(sum,had(th,C->hor));break;}}}
        else{nn=h.n;const Mat*m=M+h.m;gl=m->gloss;col=v(m->r,m->g,m->b);
          if(gl<0){const Obj*b2=h.o;gl=.35f;float u=(h.p.x-b2->sx0)/(b2->sx1-b2->sx0),w=1-(h.p.y-b2->sy0)/(b2->sy1-b2->sy0);
            if(b2->tex&&fabsf(h.n.x*b2->R[2]+h.n.y*b2->R[5]+h.n.z*b2->R[8])>.9f&&u>=0&&u<1&&w>=0&&w<1){const float*q=b2->tex+((int)(w*b2->th)*b2->tw+(int)(u*b2->tw))*3;sum=add(sum,mul(had(th,v(q[0],q[1],q[2])),b2->glow));}
            col=v(.01f,.01f,.014f);}
          if(m->emit>0)sum=add(sum,mul(had(th,col),m->emit));}
        o=add(p,mul(nn,2e-4f));
        if(gl>0){float c=-dot(d,nn);if(c<0)c=0;float F=.045f+.955f*powf(1-c,5);F*=gl;if(rnd(&s)<F){d=sub(d,mul(nn,2*dot(d,nn)));V j=hemi(nn,&s);d=nrm(add(d,mul(j,.05f)));spec=1;continue;}}
        spec=0;th=had(th,col);
        V l=nrm(add(C->sun,mul(v(rnd(&s)*2-1,rnd(&s)*2-1,rnd(&s)*2-1),C->sunr)));float nl=dot(nn,l);
        if(nl>0){Hit q;q.t=1e9;if(!trace(O,n,o,l,&q,1))sum=add(sum,mul(had(th,C->sunc),nl));}
        d=hemi(nn,&s);
        if(b>1){float pr=fmaxf(th.x,fmaxf(th.y,th.z));if(rnd(&s)>pr)break;th=mul(th,1/pr);}
      }
      float mx=fmaxf(sum.x,fmaxf(sum.y,sum.z));if(mx>6)sum=mul(sum,6/mx);acc=add(acc,sum);}
    float i=1.f/C->spp;out[(y*W+x)*3]=acc.x*i;out[(y*W+x)*3+1]=acc.y*i;out[(y*W+x)*3+2]=acc.z*i;}
}

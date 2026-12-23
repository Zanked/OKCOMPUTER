// Трассировщик лоуполи-моделей: треугольники, BVH, плоские грани, пиксельные текстуры, мягкий свет.
#include <math.h>
#include <stdlib.h>
typedef struct{float x,y,z;}V;
static inline V v(float a,float b,float c){V r={a,b,c};return r;}
static inline V add(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);}
static inline V sub(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);}
static inline V mul(V a,float k){return v(a.x*k,a.y*k,a.z*k);}
static inline V had(V a,V b){return v(a.x*b.x,a.y*b.y,a.z*b.z);}
static inline float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;}
static inline V cross(V a,V b){return v(a.y*b.z-a.z*b.y,a.z*b.x-a.x*b.z,a.x*b.y-a.y*b.x);}
static inline V nrm(V a){return mul(a,1/sqrtf(dot(a,a)+1e-20f));}
typedef struct{V a,e1,e2,n;float uv[6];int m,pad;}Tri;
typedef struct{V lo,hi;int l,r,s,c;}Node;
typedef struct{float r,g,b,gloss,metal,rough,emit;int tex;}Mat;
typedef struct{const float*p;int w,h;}Tex;
typedef struct{V eye,f,r,u;float zoom;V sun,sunc,sky,hor,flo;float sunr,fy;int spp;float fade;}Cam;
static Tri*T;static Node*N;static int*ID;static int nn;
static V cen(int i){return add(T[i].a,mul(add(T[i].e1,T[i].e2),1/3.f));}
static int build(int s,int c){int k=nn++;Node*n=N+k;V lo=v(1e9,1e9,1e9),hi=v(-1e9,-1e9,-1e9),cl=lo,ch=hi;
  for(int i=s;i<s+c;i++){Tri*t=T+ID[i];V p[3]={t->a,add(t->a,t->e1),add(t->a,t->e2)};for(int j=0;j<3;j++){lo=v(fminf(lo.x,p[j].x),fminf(lo.y,p[j].y),fminf(lo.z,p[j].z));hi=v(fmaxf(hi.x,p[j].x),fmaxf(hi.y,p[j].y),fmaxf(hi.z,p[j].z));}V q=cen(ID[i]);cl=v(fminf(cl.x,q.x),fminf(cl.y,q.y),fminf(cl.z,q.z));ch=v(fmaxf(ch.x,q.x),fmaxf(ch.y,q.y),fmaxf(ch.z,q.z));}
  n->lo=lo;n->hi=hi;n->s=s;n->c=c;n->l=n->r=-1;if(c<=4)return k;
  V d=sub(ch,cl);int a=d.x>d.y?(d.x>d.z?0:2):(d.y>d.z?1:2);float m=(((float*)&cl)[a]+((float*)&ch)[a])*.5f;int i=s,j=s+c-1;
  while(i<=j){V q=cen(ID[i]);if(((float*)&q)[a]<m)i++;else{int t=ID[i];ID[i]=ID[j];ID[j]=t;j--;}}
  int L=i-s;if(L==0||L==c)L=c/2;int l=build(s,L),r=build(s+L,c-L);N[k].l=l;N[k].r=r;N[k].c=0;return k;}
static inline float rnd(unsigned*s){*s^=*s<<13;*s^=*s>>17;*s^=*s<<5;return(*s>>8)*(1.f/16777216);}
static const Mat*M;static const Tex*X;
static inline const float*texel(const Tex*t,float u,float w){int x=(int)(u*t->w),y=(int)(w*t->h);if(x<0)x=0;if(y<0)y=0;if(x>=t->w)x=t->w-1;if(y>=t->h)y=t->h-1;return t->p+(y*t->w+x)*4;}
static int hit(V o,V d,float*tm,int*id,float*U,float*W,int any){V i=v(1/(fabsf(d.x)<1e-9f?1e-9f:d.x),1/(fabsf(d.y)<1e-9f?1e-9f:d.y),1/(fabsf(d.z)<1e-9f?1e-9f:d.z));int st[64],sp=0,ok=0;st[sp++]=0;
  while(sp){Node*n=N+st[--sp];float a=(n->lo.x-o.x)*i.x,b=(n->hi.x-o.x)*i.x,c=(n->lo.y-o.y)*i.y,e=(n->hi.y-o.y)*i.y,f=(n->lo.z-o.z)*i.z,g=(n->hi.z-o.z)*i.z;
    float t0=fmaxf(fmaxf(fminf(a,b),fminf(c,e)),fminf(f,g)),t1=fminf(fminf(fmaxf(a,b),fmaxf(c,e)),fmaxf(f,g));if(t1<0||t0>t1||t0>*tm)continue;
    if(n->c){for(int k=n->s;k<n->s+n->c;k++){Tri*t=T+ID[k];V p=cross(d,t->e2);float D=dot(t->e1,p);if(fabsf(D)<1e-12f)continue;float q=1/D;V s=sub(o,t->a);float u=dot(s,p)*q;if(u<0||u>1)continue;V r=cross(s,t->e1);float w=dot(d,r)*q;if(w<0||u+w>1)continue;float h=dot(t->e2,r)*q;if(h<1e-4f||h>=*tm)continue;
        if(any&&M[t->m].emit<0)continue;int tx=M[t->m].tex;if(tx>=0){float uu=t->uv[0]*(1-u-w)+t->uv[2]*u+t->uv[4]*w,vv=t->uv[1]*(1-u-w)+t->uv[3]*u+t->uv[5]*w;if(texel(X+tx,uu,vv)[3]<.5f)continue;if(any){return 1;}*U=uu;*W=vv;}
        if(any)return 1;*tm=h;*id=ID[k];ok=1;}}
    else{st[sp++]=n->l;st[sp++]=n->r;}}
  return ok;}
static V env(const Cam*C,V d,int spec){float k=d.y*.5f+.5f;V c=add(mul(C->hor,1-k),mul(C->sky,k));if(spec){float a=fabsf(d.x+.35f),b=fabsf(d.x-.75f);if(d.y>.35f&&a<.3f)c=add(c,v(2.4f,2.4f,2.4f));if(d.y>-.2f&&d.y<.7f&&b<.09f)c=add(c,v(1.3f,1.3f,1.35f));}return c;}
static V ball(unsigned*s){float a=6.2831853f*rnd(s),z=2*rnd(s)-1,r=sqrtf(fmaxf(0,1-z*z));return v(r*cosf(a),r*sinf(a),z);}
void render(Tri*t,int n,const Mat*m,const Tex*x_,const Cam*C,int W,int H,float*out){T=t;M=m;X=x_;N=malloc(sizeof(Node)*(2*n+2));ID=malloc(sizeof(int)*n);nn=0;for(int i=0;i<n;i++)ID[i]=i;build(0,n);
#pragma omp parallel for schedule(dynamic,4)
  for(int y=0;y<H;y++)for(int x=0;x<W;x++){unsigned s=(y*7919u+x*104729u)*2654435761u+12345u;if(!s)s=1;for(int i=0;i<4;i++)rnd(&s);V acc=v(0,0,0);
    for(int k=0;k<C->spp;k++){float px=(x+rnd(&s)-W*.5f)/H*2*C->zoom,py=-(y+rnd(&s)-H*.5f)/H*2*C->zoom;V d=nrm(add(C->f,add(mul(C->r,px),mul(C->u,py)))),o=C->eye,th=v(1,1,1),sum=v(0,0,0);int spec=0,gs=0;
      for(int b=0;b<5;b++){float tm=1e9,U=0,Q=0;int id=-1;int ok=hit(o,d,&tm,&id,&U,&Q,0),fl=0;if(d.y<-1e-5f){float q=(C->fy-o.y)/d.y;if(q>1e-4f&&q<tm){tm=q;fl=1;ok=1;}}
        if(!ok){sum=add(sum,had(th,b==0?C->hor:env(C,d,spec)));break;}
        V p=add(o,mul(d,tm)),g,col;float gl=0,met=0,ro=0;
        if(fl){g=v(0,1,0);col=C->flo;if(b==0&&rnd(&s)<1-expf(-tm*C->fade)){sum=add(sum,had(th,C->hor));break;}}
        else{Tri*q=T+id;const Mat*a=M+q->m;g=q->n;if(dot(g,d)>0)g=mul(g,-1);col=v(a->r,a->g,a->b);gl=a->gloss;met=a->metal;ro=a->rough;if(a->tex>=0){const float*e=texel(X+a->tex,U,Q);col=had(col,v(e[0],e[1],e[2]));}
          if(a->emit<0){float c=fabsf(dot(d,g)),F=.05f+.9f*powf(1-c,5);if(rnd(&s)<F){o=add(p,mul(g,3e-3f));d=sub(d,mul(g,2*dot(d,g)));spec=1;continue;}o=add(p,mul(d,3e-3f));th=had(th,col);if(gs++<8)b--;continue;}
          if(a->emit>0){sum=add(sum,mul(had(th,col),a->emit));if(a->emit>=1)col=v(.01f,.01f,.012f);}}
        o=add(p,mul(g,3e-3f));float c=-dot(d,g);if(c<0)c=0;
        if(met>0&&rnd(&s)<met){d=sub(d,mul(g,2*dot(d,g)));d=nrm(add(d,mul(ball(&s),ro)));if(dot(d,g)<=0)break;th=had(th,col);spec=1;continue;}
        if(gl>0){float F=(.045f+.955f*powf(1-c,5))*gl;if(rnd(&s)<F){d=sub(d,mul(g,2*dot(d,g)));d=nrm(add(d,mul(ball(&s),ro)));if(dot(d,g)<=0)break;spec=1;continue;}}
        spec=0;th=had(th,col);V l=nrm(add(C->sun,mul(ball(&s),C->sunr*1.6f)));float nl=dot(g,l);if(nl>0){float q=1e9,uu,ww;int ii;if(!hit(o,l,&q,&ii,&uu,&ww,1))sum=add(sum,mul(had(th,C->sunc),nl));}
        d=nrm(add(g,mul(ball(&s),.999f)));if(b>1){float pr=fminf(1,fmaxf(th.x,fmaxf(th.y,th.z)));if(rnd(&s)>pr)break;th=mul(th,1/pr);}}
      float mx=fmaxf(sum.x,fmaxf(sum.y,sum.z));if(mx>5)sum=mul(sum,5/mx);acc=add(acc,sum);}
    float i=1.f/C->spp;out[(y*W+x)*3]=acc.x*i;out[(y*W+x)*3+1]=acc.y*i;out[(y*W+x)*3+2]=acc.z*i;}
  free(N);free(ID);}

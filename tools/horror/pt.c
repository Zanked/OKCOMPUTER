// маленький трассировщик: коробки, клетчатые «низкие» текстуры, свет от ламп. scene.txt -> rgb float + глубина
#include <stdio.h>
#include <stdlib.h>
#include <math.h>
#include <string.h>
#include <omp.h>
typedef struct{float x,y,z;}V;
static inline V v(float a,float b,float c){V r={a,b,c};return r;}
static inline V add(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);} static inline V sub(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);}
static inline V mul(V a,float s){return v(a.x*s,a.y*s,a.z*s);} static inline V had(V a,V b){return v(a.x*b.x,a.y*b.y,a.z*b.z);}
static inline float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;} static inline V norm(V a){return mul(a,1/sqrtf(dot(a,a)));}
typedef struct{V c,h,X,Y,Z;int m;V a,e;int lit;float rad;}B;
static float CL=6;static B b[600];int n=0,L[64],nl=0;float *img[8];int iw[8],ih[8];
static inline V loc(const B*q,V d){return v(dot(d,q->X),dot(d,q->Y),dot(d,q->Z));}
static inline V wor(const B*q,V d){return add(add(mul(q->X,d.x),mul(q->Y,d.y)),mul(q->Z,d.z));}
static inline float hit(const B*q,V o,V d,int*f){V p=loc(q,sub(o,q->c)),r=loc(q,d);float t0=-1e9,t1=1e9;int a=0;
 float P[3]={p.x,p.y,p.z},D[3]={r.x,r.y,r.z},H[3]={q->h.x,q->h.y,q->h.z};
 for(int i=0;i<3;i++){float iv=1/(fabsf(D[i])<1e-9f?1e-9f:D[i]);float u=(-H[i]-P[i])*iv,w=(H[i]-P[i])*iv;if(u>w){float s=u;u=w;w=s;}if(u>t0){t0=u;a=i;}if(w<t1)t1=w;}
 if(t0>t1||t0<1e-4f)return 1e9;*f=a*2+(D[a]>0);return t0;}
static float trace(V o,V d,int*id,int*f,float mx){float t=mx;*id=-1;for(int i=0;i<n;i++){V q=sub(b[i].c,o);float k=dot(q,d),r=b[i].rad;if(k+r<0||k-r>t||dot(q,q)-k*k>r*r)continue;int g;float u=hit(b+i,o,d,&g);if(u<t){t=u;*id=i;*f=g;}}return t;}
static int occ(V o,V d,float mx,int skip){for(int i=0;i<n;i++){if(i==skip)continue;V q=sub(b[i].c,o);float k=dot(q,d),r=b[i].rad;if(k+r<0||k-r>mx||dot(q,q)-k*k>r*r)continue;int g;if(hit(b+i,o,d,&g)<mx)return 1;}return 0;}
static float hs(int x,int y,int z){unsigned h=x*374761393u+y*668265263u+z*2147483647u;h=(h^(h>>13))*1274126177u;return((h^(h>>16))&0xffff)/65535.f;}
static float sn(float x,float y,int s){int i=floorf(x),j=floorf(y);x-=i;y-=j;x=x*x*(3-2*x);y=y*y*(3-2*y);return (hs(i,j,s)*(1-x)+hs(i+1,j,s)*x)*(1-y)+(hs(i,j+1,s)*(1-x)+hs(i+1,j+1,s)*x)*y;}
static void uvof(const B*q,V p,int f,float*u,float*w){int a=f/2;if(a==0){*u=p.z;*w=p.y;}else if(a==1){*u=p.x;*w=p.z;}else{*u=p.x;*w=p.y;}}
static V alb(const B*q,V p,int f,float*gl){float u,w;uvof(q,p,f,&u,&w);*gl=0;int m=q->m;V c=q->a;int s=(int)(q->c.x*7+q->c.z*13+q->c.y*3);
 float T=48;int x=floorf(u*T),y=floorf(w*T);float g=.93+.10*hs(x,y,s);
 if(m==1){ // обои: полосы и ромбики
   int px=((x%16)+16)%16,py=((y%24)+24)%24;float k=px<8?1:.86f;if(px==0||px==8)k*=.92f;int dx=abs(px-4),dy=abs(py-12);if(dx+dy<4&&dx+dy>1)k*=.72f;if(dx+dy==0)k*=.6f;
   float st=sn(u*1.3f,w*1.1f,5);k*=.86f+.2f*st;float top=q->h.y-p.y;if(sn(u*2.1f,1,9)*0.55f>top)k*=.72f;return mul(c,k*g);}
 if(m==2){int a=(int)floorf(u/.3f),e=(int)floorf(w/.3f);float fu=u/.3f-a,fw=w/.3f-e;int o=(a+e)&1;V r=o?c:mul(v(.62,.60,.54),1);float k=(fu<.05f||fw<.05f)?.55f:.9f+.14f*hs(a,e,3);*gl=.10f;return mul(r,k*g*(.8f+.3f*sn(u*2,w*2,4)));}
 if(m==3){float st=sn(u*.9f,w*.9f,7)*.6f+sn(u*3,w*3,8)*.4f;return mul(c,(.84f+.2f*st)*g);}
 if(m==5){float k=.6f+.8f*hs(x/2,y/2,s);return mul(c,k*(.6f+.7f*sn(u*.7f,w*.7f,2)));}
 if(m==6){int r=floorf(w/.22f);float fu=u/.3f+(r&1)*.5f;float fw=w/.22f-r;float k=(fw<.12f||fu-floorf(fu)<.07f)?.5f:.8f+.3f*hs(floorf(fu),r,1);return mul(c,k*g);}
 if(m==7){float r=w/.17f;float k=(r-floorf(r)<.12f)?.6f:.95f;return mul(c,k*g*(.8f+.3f*sn(u,w,3)));}
 if(m==8){float a=.1f;float fu=u/a-floorf(u/a),fw=w/a-floorf(w/a);*gl=.06f;return mul(c,((fu<.09f||fw<.09f)?.7f:1.f)*g);}
 if(m==9){*gl=.55f;return c;}
 return mul(c,g);}
static V emi(const B*q,V p,int f){if(q->m>=20){if(f/2!=2)return v(0,0,0);int k=q->m-20;float s=dot(q->Z,v(0,0,1))>0?1:1;(void)s;if(p.z<0)return v(0,0,0);int x=(p.x/q->h.x*.5f+.5f)*iw[k],y=(.5f-p.y/q->h.y*.5f)*ih[k];if(x<0)x=0;if(y<0)y=0;if(x>=iw[k])x=iw[k]-1;if(y>=ih[k])y=ih[k]-1;float*t=img[k]+3*(y*iw[k]+x);return had(q->e,v(t[0],t[1],t[2]));}return q->e;}
typedef unsigned long long U;static inline float R(U*s){*s^=*s<<13;*s^=*s>>7;*s^=*s<<17;return(*s>>40)/16777216.f;}
static V nrm(const B*q,int f){V N=f/2==0?q->X:f/2==1?q->Y:q->Z;return f&1?mul(N,-1):N;}
static V cosd(V N,U*s){float a=6.2831853f*R(s),z=R(s),r=sqrtf(z);V t=fabsf(N.x)>.5f?v(0,1,0):v(1,0,0);V x=norm(sub(t,mul(N,dot(t,N))));V y=v(N.y*x.z-N.z*x.y,N.z*x.x-N.x*x.z,N.x*x.y-N.y*x.x);return norm(add(add(mul(x,r*cosf(a)),mul(y,r*sinf(a))),mul(N,sqrtf(1-z))));}
int main(int c_,char**A){FILE*F=fopen(A[1],"r");int W,H,S;V o,sky,sun,sd;float yaw,pit,fov;char w[64];
 fscanf(F,"%d %d %d",&W,&H,&S);fscanf(F,"%f %f %f %f %f %f",&o.x,&o.y,&o.z,&yaw,&pit,&fov);fscanf(F,"%f %f %f",&sky.x,&sky.y,&sky.z);fscanf(F,"%f %f %f %f %f %f",&sun.x,&sun.y,&sun.z,&sd.x,&sd.y,&sd.z);sd=norm(sd);
 while(fscanf(F,"%60s",w)==1){if(w[0]=='i'){int k,x,y;char p[200];fscanf(F,"%d %d %d %190s",&k,&x,&y,p);iw[k]=x;ih[k]=y;img[k]=malloc(12*x*y);FILE*G=fopen(p,"rb");fread(img[k],12,x*y,G);fclose(G);}
  else{B*q=b+n;float ya,pi,ro;fscanf(F,"%f %f %f %f %f %f %f %f %f %d %f %f %f %f %f %f",&q->c.x,&q->c.y,&q->c.z,&q->h.x,&q->h.y,&q->h.z,&ya,&pi,&ro,&q->m,&q->a.x,&q->a.y,&q->a.z,&q->e.x,&q->e.y,&q->e.z);
   float cy=cosf(ya),sy=sinf(ya),cp=cosf(pi),sp=sinf(pi),cr=cosf(ro),sr=sinf(ro);V E[3]={v(1,0,0),v(0,1,0),v(0,0,1)};for(int i=0;i<3;i++){V p=E[i];p=v(p.x*cr-p.y*sr,p.x*sr+p.y*cr,p.z);p=v(p.x,p.y*cp-p.z*sp,p.y*sp+p.z*cp);p=v(p.x*cy+p.z*sy,p.y,-p.x*sy+p.z*cy);E[i]=p;}q->X=E[0];q->Y=E[1];q->Z=E[2];q->rad=sqrtf(dot(q->h,q->h));q->lit=q->e.x+q->e.y+q->e.z>0;if(q->lit)L[nl++]=n;n++;}}
 float*O=calloc(W*H*4,4);float cy=cosf(yaw),sy=sinf(yaw),cp=cosf(pit),sp=sinf(pit),k=tanf(fov/2);
 #pragma omp parallel for schedule(dynamic,2)
 for(int y=0;y<H;y++)for(int x=0;x<W;x++){U s=(y*7919ULL+x*104729ULL+12345)*2654435761ULL+99;for(int i=0;i<4;i++)R(&s);V C=v(0,0,0);float dep=0;
  for(int i=0;i<S;i++){float px=(2*(x+R(&s))/W-1)*k*W/H,py=(1-2*(y+R(&s))/H)*k;V d=norm(v(px,py,-1));d=v(d.x,d.y*cp-d.z*sp,d.y*sp+d.z*cp);d=v(d.x*cy+d.z*sy,d.y,-d.x*sy+d.z*cy);
   V p=o,T=v(1,1,1),E=v(0,0,0);int spec=1;
   for(int e=0;e<6;e++){int id,f;float t=trace(p,d,&id,&f,1e8);if(e==0)dep+=t<1e7?t:80;if(id<0){E=add(E,had(T,sky));break;}B*q=b+id;p=add(p,mul(d,t));V l=loc(q,sub(p,q->c));V N=nrm(q,f);
    if(q->lit){if(spec){V m=emi(q,l,f);if(e==0&&q->m>=20)m=mul(m,1/fmaxf(q->e.x,1e-3f));E=add(E,had(T,m));}if(q->m<20)break;}
    float gl;V a=alb(q,l,f,&gl);if(q->m>=20)a=v(.03,.03,.03);p=add(p,mul(N,2e-4f));
    if(gl>0){float ct=-dot(d,N);float fr=gl+(1-gl)*powf(1-fmaxf(0,ct),5)*.6f;if(R(&s)<fr){V r=sub(d,mul(N,2*dot(d,N)));V j=v(R(&s)-.5f,R(&s)-.5f,R(&s)-.5f);d=norm(add(r,mul(j,q->m==9?.01f:.09f)));if(dot(d,N)<=0)break;spec=1;continue;}}
    T=had(T,a);spec=0;
    if(sun.x+sun.y+sun.z>0){V j=norm(add(sd,mul(v(R(&s)-.5f,R(&s)-.5f,R(&s)-.5f),.05f)));float cs=dot(N,j);if(cs>0&&!occ(p,j,1e8,-1))E=add(E,mul(had(T,sun),cs));}
    if(nl){int j=L[(int)(R(&s)*nl)%nl];if(j!=id){B*g=b+j;float ax=g->h.y*g->h.z,ay=g->h.x*g->h.z,az=g->h.x*g->h.y,sm=ax+ay+az,r=R(&s)*sm;float u=2*R(&s)-1,w_=2*R(&s)-1,sg=R(&s)<.5f?-1:1;V q0;int ff;if(r<ax){q0=v(sg*g->h.x,u*g->h.y,w_*g->h.z);ff=0;}else if(r<ax+ay){q0=v(u*g->h.x,sg*g->h.y,w_*g->h.z);ff=2;}else{q0=v(u*g->h.x,w_*g->h.y,sg*g->h.z);ff=4;}if(sg<0)ff++;
      V to=sub(add(g->c,wor(g,q0)),p);float D2=dot(to,to),D=sqrtf(D2);V u_=mul(to,1/D);V gn=nrm(g,ff);float c1=dot(N,u_),c2=-dot(gn,u_);if(c1>0&&c2>0&&!occ(p,u_,D-1e-3f,j)){float G=c1*c2/(3.14159f*D2)*(8*sm)*nl;if(G>40)G=40;E=add(E,mul(had(T,emi(g,q0,ff)),G));}}}
    if(e>2){float m=fmaxf(T.x,fmaxf(T.y,T.z));if(R(&s)>m)break;T=mul(T,1/m);}
    d=cosd(N,&s);}
   float mx=fmaxf(E.x,fmaxf(E.y,E.z));if(mx>CL)E=mul(E,CL/mx);C=add(C,E);}
  float*q=O+4*(y*W+x);q[0]=C.x/S;q[1]=C.y/S;q[2]=C.z/S;q[3]=dep/S;}
 fwrite(O,16,W*H,stdout);return 0;}

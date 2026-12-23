// AO и видимость граней + растеризатор «как в игре» (цвет вершин * текстура, без света)
#include "lp2.c"
#include <string.h>
static void basis(V n,V*u,V*w){V a=fabsf(n.x)>.7f?v(0,1,0):v(1,0,0);*u=nrm(cross(a,n));*w=cross(n,*u);}
// для каждой точки: ao (доля неба до maxd) и сколько лучей ушло наружу
void probe(Tri*t,int n,const Mat*m,const float*P,const float*Nn,int np,int rays,float maxd,float fy,float*ao,int*esc){T=t;M=m;X=0;N=malloc(sizeof(Node)*(2*n+2));ID=malloc(sizeof(int)*n);nn=0;for(int i=0;i<n;i++)ID[i]=i;build(0,n);
#pragma omp parallel for schedule(dynamic,64)
  for(int i=0;i<np;i++){unsigned s=(i+1)*2654435761u;for(int k=0;k<4;k++)rnd(&s);V p=v(P[i*3],P[i*3+1],P[i*3+2]),g=v(Nn[i*3],Nn[i*3+1],Nn[i*3+2]),u,w;basis(g,&u,&w);V o=add(p,mul(g,.012f));float a=0;int e=0;
    for(int k=0;k<rays;k++){float r1=(k+rnd(&s))/rays,ph=6.2831853f*rnd(&s),r=sqrtf(r1),z=sqrtf(1-r1);V d=add(add(mul(u,r*cosf(ph)),mul(w,r*sinf(ph))),mul(g,z));float tm=1e6;int id=-1;float U,W;int ok=0;
      // стекло пропускаем
      V q=o;float far=0;for(int c=0;c<8;c++){tm=1e6;ok=hit(q,d,&tm,&id,&U,&W,0);if(ok&&M[T[id].m].emit<0){q=add(q,mul(d,tm+1e-3f));far+=tm;ok=0;continue;}break;}
      float h=ok?far+tm:1e6;if(d.y<-1e-4f){float f=(fy-o.y)/d.y;if(f>0&&(!ok||f<h)){if(f>7)e++;h=f*1.6f+3;}}
      if(h>=1e5)e++;if(h>=maxd)a+=1;else a+=h/maxd*h/maxd*.0f;}
    ao[i]=a/rays;esc[i]=e;}
  free(N);free(ID);}
typedef struct{float x[4],y[4],z[4],u[4],w[4],c[4][3];int mode;}RQ; // координаты камеры: x вправо, y вверх, z вперёд
void rast(const RQ*q,int n,const unsigned char*tex,int tw,int th,int W,int H,float zoom,float*zb,float*img){
  for(int pass=0;pass<2;pass++)for(int i=0;i<n;i++){const RQ*a=q+i;if((a->mode&1)!=pass)continue;
    for(int t=0;t<2;t++){int I[3]={0,t?2:1,t?3:2};float X_[3],Y[3],Z[3];int bad=0;for(int k=0;k<3;k++){int j=I[k];if(a->z[j]<.02f){bad=1;break;}Z[k]=1/a->z[j];X_[k]=W*.5f+a->x[j]*Z[k]/zoom*H*.5f;Y[k]=H*.5f-a->y[j]*Z[k]/zoom*H*.5f;}
      if(bad)continue;float A=(X_[1]-X_[0])*(Y[2]-Y[0])-(X_[2]-X_[0])*(Y[1]-Y[0]);if(A>=-1e-6f)continue; // отсечение изнанки
      int x0=fmaxf(0,floorf(fminf(X_[0],fminf(X_[1],X_[2])))),x1=fminf(W-1,ceilf(fmaxf(X_[0],fmaxf(X_[1],X_[2])))),y0=fmaxf(0,floorf(fminf(Y[0],fminf(Y[1],Y[2])))),y1=fminf(H-1,ceilf(fmaxf(Y[0],fmaxf(Y[1],Y[2]))));
      for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){float px=x+.5f,py=y+.5f;float w0=((X_[1]-px)*(Y[2]-py)-(X_[2]-px)*(Y[1]-py))/A,w1=((X_[2]-px)*(Y[0]-py)-(X_[0]-px)*(Y[2]-py))/A,w2=1-w0-w1;if(w0<0||w1<0||w2<0)continue;
        float iz=w0*Z[0]+w1*Z[1]+w2*Z[2];float*zz=zb+y*W+x;if(iz<=*zz)continue;float b[3]={w0*Z[0]/iz,w1*Z[1]/iz,w2*Z[2]/iz},u=0,w=0,c[3]={0,0,0};for(int k=0;k<3;k++){int j=I[k];u+=b[k]*a->u[j];w+=b[k]*a->w[j];for(int e=0;e<3;e++)c[e]+=b[k]*a->c[j][e];}
        int tx=(int)u,ty=(int)w;if(tx<0)tx=0;if(ty<0)ty=0;if(tx>=tw)tx=tw-1;if(ty>=th)ty=th-1;const unsigned char*p=tex+(ty*tw+tx)*4;if(p[3]<26)continue;float al=pass?p[3]/255.f:1;float*o=img+(y*W+x)*3;for(int e=0;e<3;e++)o[e]=o[e]*(1-al)+c[e]*p[e]/255.f*al;if(!pass)*zz=iz;}
    }}}

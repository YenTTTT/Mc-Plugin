// voxel ray caster for QA. gcc -O3 -march=native -ffast-math -fopenmp
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#include <string.h>
#include <math.h>
#define N 1536
#define HALF 768
#define NY 320
#define YMIN (-64)
typedef struct{float p0[3],U[3],V[3];int32_t tex;int32_t tint;}Face;      // 11*4=44
typedef struct{float a[3],b[3];int32_t kind;Face f[6];}Prim;               // 28+264=292
static const uint16_t*W;static Prim*P;static int32_t*ST;/*start,count*/static uint8_t*FL;/*flags*/static uint8_t*EM;static uint8_t*TX;static uint8_t*TN;
// flags:1 full opaque cube,2 fluid water,4 translucent,8 leaf,16 occluder,32 lava/emissive
static int rx0,rz0,rx1,rz1,ry0,ry1,useL;static uint8_t*SL,*BLt;static int64_t RW,RD,RH;
static inline int G(int x,int y,int z){if((unsigned)(x)>=N||(unsigned)(z)>=N||(unsigned)y>=NY)return 0;return W[((int64_t)y*N+z)*N+x];}
static inline int li(int x,int y,int z,int64_t*i){if(x<rx0||x>rx1||z<rz0||z>rz1||y<ry0||y>ry1)return 0;*i=((int64_t)(y-ry0)*RD+(z-rz0))*RW+(x-rx0);return 1;}
static void lights(void){
 RW=rx1-rx0+1;RD=rz1-rz0+1;RH=ry1-ry0+1;int64_t n=RW*RD*RH;SL=calloc(n,1);BLt=calloc(n,1);uint32_t*q=malloc(n*4*2);
 for(int pass=0;pass<2;pass++){uint8_t*L=pass?BLt:SL;int64_t h=0,t=0,cap=n*2;
  if(!pass){for(int z=rz0;z<=rz1;z++)for(int x=rx0;x<=rx1;x++){int l=15;for(int y=ry1;y>=ry0&&l>0;y--){int s=G(x,y,z);if(FL[s]&1)break;if(FL[s]&10)l-=1;if(l<=0)break;int64_t i;li(x,y,z,&i);L[i]=l;}}
   for(int z=rz0;z<=rz1;z++)for(int x=rx0;x<=rx1;x++)for(int y=ry0;y<=ry1;y++){int64_t i;li(x,y,z,&i);if(L[i]>1){int b=0;const int d[4][2]={{1,0},{-1,0},{0,1},{0,-1}};for(int k=0;k<4;k++){int64_t j;if(li(x+d[k][0],y,z+d[k][1],&j)&&L[j]+1<L[i]){b=1;break;}}if(b&&t<cap)q[t++]=i;}}}
  else for(int64_t i=0;i<n;i++){int y=i/(RW*RD),z=(i/RW)%RD,x=i%RW;int e=EM[G(x+rx0,y+ry0,z+rz0)];if(e){L[i]=e;if(t<cap)q[t++]=i;}}
  while(h<t){int64_t i=q[h++];int l=L[i];if(l<2)continue;int y=i/(RW*RD)+ry0,z=(i/RW)%RD+rz0,x=i%RW+rx0;const int d[6][3]={{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
   for(int k=0;k<6;k++){int64_t j;int X=x+d[k][0],Y=y+d[k][1],Z=z+d[k][2];if(!li(X,Y,Z,&j))continue;int s=G(X,Y,Z);if(FL[s]&1)continue;int nl=l-1-((FL[s]&10)?1:0);if(nl>L[j]){L[j]=nl;if(t<cap)q[t++]=j;}}}
 }
 free(q);}
static const float FS[6]={.55f,1.f,.82f,.82f,.66f,.66f};
static const int FN[6][3]={{0,-1,0},{0,1,0},{0,0,-1},{0,0,1},{-1,0,0},{1,0,0}};
typedef struct{float t;int face;Prim*p;}Hit;
static inline int boxhit(const Prim*p,const float*o,const float*iv,float tmax,Hit*h){
 float t0=-1e9f,t1=1e9f;int f0=0;
 for(int k=0;k<3;k++){float a=(p->a[k]-o[k])*iv[k],b=(p->b[k]-o[k])*iv[k];int fa=(k==1?0:(k==2?2:4));if(a>b){float q=a;a=b;b=q;fa+=1;}if(a>t0){t0=a;f0=fa;}if(b<t1)t1=b;}
 if(t0>t1+1e-4f||t1<0)return 0;if(t0<-1e-4f){return 0;}h->t=t0;h->face=f0;h->p=(Prim*)p;return 1;}
static inline int crosshit(const Prim*p,const float*o,const float*d,Hit*h){ // kind1: x=z plane, kind2: x=1-z
 float den,num;if(p->kind==1){den=d[0]-d[2];num=o[2]-o[0];}else{den=d[0]+d[2];num=1-o[0]-o[2];}
 if(fabsf(den)<1e-6f)return 0;float t=num/den;if(t<0)return 0;float x=o[0]+d[0]*t,y=o[1]+d[1]*t;if(x<.05f||x>.95f||y<p->a[1]||y>p->b[1])return 0;h->t=t;h->face=3;h->p=(Prim*)p;return 1;}
static inline void texel(const Face*f,const float*q,int x,int z,float*c){
 float u=0,v=0;for(int k=0;k<3;k++){u+=f->U[k]*(q[k]-f->p0[k]);v+=f->V[k]*(q[k]-f->p0[k]);}
 int iu=(int)floorf(u*16-1e-4f),iv=(int)floorf(v*16-1e-4f);iu=iu<0?0:iu>15?15:iu;iv=iv<0?0:iv>15?15:iv;
 const uint8_t*t=TX+(((int64_t)f->tex*16+iv)*16+iu)*4;c[0]=t[0]/255.f;c[1]=t[1]/255.f;c[2]=t[2]/255.f;c[3]=t[3]/255.f;
 if(f->tint>0){const uint8_t*m;uint8_t k[3];if(f->tint<=3){x=x<0?0:x>=N?N-1:x;z=z<0?0:z>=N?N-1:z;m=TN+(((int64_t)z*N+x)*3+(f->tint-1))*3;}else{k[0]=(f->tint>>16)&255;k[1]=(f->tint>>8)&255;k[2]=f->tint&255;m=k;}
  for(int i=0;i<3;i++)c[i]*=m[i]/255.f;}}
static float SUN[3]={-.46f,.74f,-.49f};
static float shadow(const float*o){ // returns 0..1 light
 int x=floorf(o[0]),y=floorf(o[1]),z=floorf(o[2]);float tr=1;int sx=SUN[0]>0?1:-1,sy=SUN[1]>0?1:-1,sz=SUN[2]>0?1:-1;
 float iv[3]={1/SUN[0],1/SUN[1],1/SUN[2]};float tx=((sx>0?x+1:x)-o[0])*iv[0],ty=((sy>0?y+1:y)-o[1])*iv[1],tz=((sz>0?z+1:z)-o[2])*iv[2];float dx=fabsf(iv[0]),dy=fabsf(iv[1]),dz=fabsf(iv[2]);
 for(int n=0;n<260;n++){if(y>=NY)break;int s=G(x,y,z);if(s&&n>=0){if(FL[s]&1)return n==0?1:0;if(FL[s]&8){tr*=.55f;if(tr<.1f)return 0;}else if(FL[s]&16){float lo[3]={o[0]-x,o[1]-y,o[2]-z};int a=ST[s*2],c=ST[s*2+1];for(int i=0;i<c;i++){if(P[a+i].kind)continue;Hit h;if(boxhit(&P[a+i],lo,iv,1e9,&h))return 0;}}}
  if(tx<ty&&tx<tz){x+=sx;tx+=dx;}else if(ty<tz){y+=sy;ty+=dy;}else{z+=sz;tz+=dz;}}
 return tr;}
static inline float curve(float l){l/=15;return l/(4-3*l);}
static inline float occ(int x,int y,int z){return (FL[G(x,y,z)]&1)?1.f:0.f;}
static float ao(int x,int y,int z,int f,const float*q){ // cell in front of face
 int nx=FN[f][0],ny=FN[f][1],nz=FN[f][2];int X=x+nx,Y=y+ny,Z=z+nz;int a[3]={0,0,0},b[3]={0,0,0};float u,v;
 if(nx){a[1]=1;b[2]=1;u=q[1];v=q[2];}else if(ny){a[0]=1;b[2]=1;u=q[0];v=q[2];}else{a[0]=1;b[1]=1;u=q[0];v=q[1];}
 float c[4];int k=0;for(int i=-1;i<=1;i+=2)for(int j=-1;j<=1;j+=2){float s1=occ(X+a[0]*i,Y+a[1]*i,Z+a[2]*i),s2=occ(X+b[0]*j,Y+b[1]*j,Z+b[2]*j),s3=occ(X+a[0]*i+b[0]*j,Y+a[1]*i+b[1]*j,Z+a[2]*i+b[2]*j);c[k++]=(s1&&s2)?.45f:1-.18f*(s1+s2+s3);}
 return (c[0]*(1-v)+c[1]*v)*(1-u)+(c[2]*(1-v)+c[3]*v)*u;}
static void trace(const float*o0,const float*d0,float*out,float maxd,float fogd,const float*skyc,float night){
 float d[3];for(int k=0;k<3;k++)d[k]=fabsf(d0[k])<1e-5f?(d0[k]<0?-1e-5f:1e-5f):d0[k];
 float o[3]={o0[0],o0[1],o0[2]};int x=floorf(o[0]),y=floorf(o[1]),z=floorf(o[2]);float iv[3];for(int k=0;k<3;k++)iv[k]=fabsf(d[k])<1e-7f?1e7f:1/d[k];
 int sx=d[0]>0?1:-1,sy=d[1]>0?1:-1,sz=d[2]>0?1:-1;float tx=((sx>0?x+1:x)-o[0])*iv[0],ty=((sy>0?y+1:y)-o[1])*iv[1],tz=((sz>0?z+1:z)-o[2])*iv[2];float dx=fabsf(iv[0]),dy=fabsf(iv[1]),dz=fabsf(iv[2]);
 float tr=1;out[0]=out[1]=out[2]=0;float t=0;int prevw=0;
 for(int n=0;n<4200&&t<maxd;n++){
  if((y<0&&sy<0)||(y>=NY&&sy>0))break;
  int s=G(x,y,z);
  if(s&&ST[s*2+1]){
   Hit hs[12];int nh=0;float lo[3]={o[0]-x,o[1]-y,o[2]-z};int a=ST[s*2],c=ST[s*2+1];
   if((FL[s]&2)&&prevw){prevw=1;}
   else{
   for(int i=0;i<c&&nh<12;i++){Prim*p=&P[a+i];if(p->kind==0){if(boxhit(p,lo,iv,maxd,&hs[nh]))nh++;}else if(crosshit(p,lo,d,&hs[nh]))nh++;}
   while(nh>0){int b=0;for(int i=1;i<nh;i++)if(hs[i].t<hs[b].t)b=i;Hit h=hs[b];hs[b]=hs[--nh];
    Face*f=&h.p->f[h.face];if(f->tex<0)continue;float q[3]={lo[0]+d[0]*h.t,lo[1]+d[1]*h.t,lo[2]+d[2]*h.t};float col[4];texel(f,q,x,z,col);
    if(col[3]<.1f)continue;float al=(FL[s]&6)?col[3]:1.f;if(FL[s]&2)al=.72f;
    float sky=15,bl=0;int ex=x,ey=y,ez=z;if(FL[s]&1){ex+=FN[h.face][0];ey+=FN[h.face][1];ez+=FN[h.face][2];}
    if(useL){int64_t i;if(li(ex,ey,ez,&i)){sky=SL[i];bl=BLt[i];}}
    float nd=h.p->kind?.75f:FN[h.face][0]*SUN[0]+FN[h.face][1]*SUN[1]+FN[h.face][2]*SUN[2];if(nd<0)nd=0;
    float wp[3]={x+q[0]+FN[h.face][0]*.01f,y+q[1]+FN[h.face][1]*.01f,z+q[2]+FN[h.face][2]*.01f};
    float sh=(nd>0&&sky>3&&night<.9f)?shadow(wp):0;float A=(FL[s]&1)?ao(x,y,z,h.face,q):1;
    float sk=curve(sky)*(1-night);float fs=h.p->kind?.9f:FS[h.face];
    float b1=curve(bl);float L[3];L[0]=sk*(.50f*fs+.62f*nd*sh)+b1*1.0f*fs;L[1]=sk*(.53f*fs+.60f*nd*sh)+b1*.86f*fs;L[2]=sk*(.62f*fs+.52f*nd*sh)+b1*.66f*fs;
    float amb=.055f+night*.05f*curve(sky);for(int k=0;k<3;k++){float l=(L[k]+amb*fs)*A;if(EM[s]>9)l=fmaxf(l,.95f);if(l>1.12f)l=1.12f;col[k]*=l;}
    float T=t>h.t?t:h.t;float fg=T/fogd;fg=fg*fg;fg=fg>1?1:fg;for(int k=0;k<3;k++)col[k]=col[k]*(1-fg)+skyc[k]*fg;
    for(int k=0;k<3;k++)out[k]+=tr*al*col[k];tr*=1-al;if(tr<.02f)return;}
   prevw=(FL[s]&2)?((o[1]+d[1]*(tx<ty?(tx<tz?tx:tz):(ty<tz?ty:tz))-y)<.89f||prevw):0;}
  }else prevw=0;
  if(tx<ty&&tx<tz){x+=sx;t=tx;tx+=dx;}else if(ty<tz){y+=sy;t=ty;ty+=dy;}else{z+=sz;t=tz;tz+=dz;}
 }
 float g=d[1]>0?d[1]:0;for(int k=0;k<3;k++)out[k]+=tr*(skyc[k]*(1-g*.6f)+(k==0?.35f:k==1?.55f:.95f)*g*.6f*(1-night));
}
#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif
static uint16_t*load(const char*p){size_t n=(size_t)N*N*NY;uint16_t*a=malloc(n*2);FILE*f=fopen(p,"rb");if(!a||!f||fread(a,2,n,f)!=n){fprintf(stderr,"cannot load %s\n",p);exit(3);}fclose(f);return a;}
int main(int c,char**v){ // world tables out w h  cx cy cz lx ly lz fov  light(0/1) night  [orthoSize]
 W=load(v[1]);
 FILE*f=fopen(v[2],"rb");int32_t hd[4];if(fread(hd,4,4,f)!=4)return 1;int ns=hd[0],np=hd[1],nt=hd[2];ST=malloc(ns*8);P=malloc(np*sizeof(Prim));FL=malloc(ns);EM=malloc(ns);TX=malloc((int64_t)nt*1024);TN=malloc((int64_t)N*N*9);
 if(hd[3]!=sizeof(Prim)){fprintf(stderr,"prim size %d %zu\n",hd[3],sizeof(Prim));return 2;}
 size_t r=fread(ST,8,ns,f);r+=fread(P,sizeof(Prim),np,f);r+=fread(FL,1,ns,f);r+=fread(EM,1,ns,f);r+=fread(TX,1024,nt,f);fclose(f);
 f=fopen(v[3],"rb");r+=fread(TN,9,(int64_t)N*N,f);fclose(f);
 int w=atoi(v[5]),h=atoi(v[6]);float C[3]={atof(v[7])+HALF,atof(v[8])-YMIN,atof(v[9])+HALF},Lk[3]={atof(v[10])+HALF,atof(v[11])-YMIN,atof(v[12])+HALF};float fov=atof(v[13]);useL=atoi(v[14]);float night=atof(v[15]);float ortho=c>16?atof(v[16]):0;int R=c>17?atoi(v[17]):110;
 float F[3],n=0;for(int k=0;k<3;k++){F[k]=Lk[k]-C[k];n+=F[k]*F[k];}float dist=sqrtf(n);for(int k=0;k<3;k++)F[k]/=dist;
 float Rr[3]={-F[2],0,F[0]};n=sqrtf(Rr[0]*Rr[0]+Rr[2]*Rr[2]);Rr[0]/=n;Rr[2]/=n;float U[3]={-Rr[2]*F[1],Rr[2]*F[0]-Rr[0]*F[2],Rr[0]*F[1]};if(U[1]<0)for(int k=0;k<3;k++)U[k]=-U[k];
 n=sqrtf(SUN[0]*SUN[0]+SUN[1]*SUN[1]+SUN[2]*SUN[2]);for(int k=0;k<3;k++)SUN[k]/=n;
 if(useL){int mx=(C[0]+Lk[0]*2)/3,mz=(C[2]+Lk[2]*2)/3;rx0=mx-R;rx1=mx+R;rz0=mz-R;rz1=mz+R;if(rx0<0)rx0=0;if(rz0<0)rz0=0;if(rx1>=N)rx1=N-1;if(rz1>=N)rz1=N-1;ry0=0;ry1=NY-1;lights();}
 float sky[3]={.70f*(1-night)+.03f,.80f*(1-night)+.04f,.93f*(1-night)+.08f};
 uint8_t*im=malloc((int64_t)w*h*3);float tf=tanf(fov*M_PI/360);
 #pragma omp parallel for schedule(dynamic,4)
 for(int j=0;j<h;j++)for(int i=0;i<w;i++){float acc[3]={0,0,0};int S=2;for(int a=0;a<S;a++)for(int b=0;b<S;b++){
   float px=(2*(i+(a+.5f)/S)/w-1),py=(1-2*(j+(b+.5f)/S)/h)*h/w;float o[3],d[3];
   if(ortho>0){for(int k=0;k<3;k++){o[k]=C[k]+Rr[k]*px*ortho/2+U[k]*py*ortho/2;d[k]=F[k];}}
   else{float l=0;for(int k=0;k<3;k++){o[k]=C[k];d[k]=F[k]+Rr[k]*px*tf+U[k]*py*tf;l+=d[k]*d[k];}l=sqrtf(l);for(int k=0;k<3;k++)d[k]/=l;}
   float q[3];trace(o,d,q,ortho>0?2200:1500,ortho>0?1e9:1150,sky,night);for(int k=0;k<3;k++)acc[k]+=q[k];}
  for(int k=0;k<3;k++){float g=acc[k]/(S*S);g=g<0?0:g>1?1:g;im[((int64_t)j*w+i)*3+k]=(uint8_t)(g*255+.5f);}}
 f=fopen(v[4],"wb");fprintf(f,"P6\n%d %d\n255\n",w,h);fwrite(im,3,(int64_t)w*h,f);fclose(f);return 0;}

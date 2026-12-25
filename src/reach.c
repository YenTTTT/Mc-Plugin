// walkability BFS. usage: reach world.bin tab.bin pts.txt water(0/1)
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#include <string.h>
#define N 1536
#define NY 320
static const uint16_t*W;static uint8_t*K,*T;// K: 0 pass,1 partial(top in T /16),2 full,3 tall; flag 16 water,32 climb,64 lava
static int water;
static inline int G(int x,int y,int z){if((unsigned)x>=N||(unsigned)z>=N||(unsigned)y>=NY)return 0;return W[((int64_t)y*N+z)*N+x];}
static inline int pass(int x,int y,int z){int k=K[G(x,y,z)];return (k&15)==0&&!(k&64);}
static inline int isw(int x,int y,int z){return K[G(x,y,z)]&16;}
static inline int clb(int x,int y,int z){return K[G(x,y,z)]&32;}
// feet height in 1/16 for standing in cell, or -1
static inline int stand(int x,int y,int z){int s=G(x,y,z),k=K[s];if(k&64)return -1;if((k&15)==1){if(T[s]<=9){if(pass(x,y+1,z)&&(pass(x,y+2,z)||((K[G(x,y+2,z)]&15)==0)))return y*16+T[s];return -1;}return -1;}
 if((k&15)!=0)return -1;if(!pass(x,y+1,z))return -1;if(!water&&(k&16)&&!(k&32)&&isw(x,y+1,z))return -1;if((k&48)&&(water||(k&32)||(G(x,y,z)!=0&&0)))return y*16;int b=G(x,y-1,z),kb=K[b];if((kb&15)==2)return y*16;if((kb&15)==1&&T[b]>=14)return y*16;if((kb&15)==3)return -1;if(kb&32)return y*16;return -1;}
#ifndef M_PI
#define M_PI 3.14159265358979323846
#endif
static uint16_t*load(const char*p){size_t n=(size_t)N*N*NY;uint16_t*a=malloc(n*2);FILE*f=fopen(p,"rb");if(!a||!f||fread(a,2,n,f)!=n){fprintf(stderr,"cannot load %s\n",p);exit(3);}fclose(f);return a;}
int main(int c,char**v){W=load(v[1]);FILE*f=fopen(v[2],"rb");int n;if(!fread(&n,4,1,f))return 1;K=malloc(n);T=malloc(n);if(!fread(K,1,n,f)||!fread(T,1,n,f))return 1;fclose(f);water=atoi(v[4]);
 static int px[999],py[999],pz[999];static char nm[999][64];int m=0;f=fopen(v[3],"r");while(fscanf(f,"%63s %d %d %d",nm[m],&px[m],&py[m],&pz[m])==4)m++;fclose(f);
 int64_t tot=(int64_t)N*N*NY;int32_t*D=malloc(tot*4);uint32_t*q=malloc(40000000u*4u);int legs=c>5?atoi(v[5]):0;
 for(int src=0;src<(legs?m-1:1);src++){memset(D,255,tot*4);int64_t h=0,t=0;int64_t s=((int64_t)(py[src]+64)*N+(pz[src]+768))*N+px[src]+768;D[s]=0;q[t++]=s;
  while(h<t){int64_t i=q[h++];int x=i%N,z=(i/N)%N,y=i/((int64_t)N*N);int d=D[i];if(legs&&0)break;int fh=stand(x,y,z);if(fh<0)fh=y*16;int wet=isw(x,y,z);int cl=clb(x,y,z);
   const int dx[4]={1,-1,0,0},dz[4]={0,0,1,-1};
   #define PUSH(X,Y,Z) {int64_t j=((int64_t)(Y)*N+(Z))*N+(X);if(D[j]<0&&t<40000000){D[j]=d+1;q[t++]=j;}}
   for(int k=0;k<4;k++){int X=x+dx[k],Z=z+dz[k];if(X<0||Z<0||X>=N||Z>=N)continue;
    for(int Y=y+2;Y>=y-(wet?3:4);Y--){int s2=stand(X,Y,Z);if(s2<0)continue;int up=s2-fh;if(up>20+((K[G(x,y,z)]&128)?8:0))continue;if(up>9&&!pass(x,y+2,z)&&(K[G(x,y+2,z)]&15)!=0)continue;if(up<-56)break;
      int ok=1;for(int a=Y+1;a<=y+1;a++)if(!pass(X,a,Z)&&!(a==Y&&1)){ok=0;break;}if(ok)PUSH(X,Y,Z);break;}
    if(wet&&water&&isw(X,y,Z)&&pass(X,y,Z))PUSH(X,y,Z);}
   if(cl||clb(x,y+1,z)||(wet&&(water||1))){if(pass(x,y+1,z)&&(pass(x,y+2,z)||1)&&(cl||wet))PUSH(x,y+1,z);}
   if((cl||wet)&&y>0&&pass(x,y-1,z)&&T[G(x,y-1,z)]!=1)PUSH(x,y-1,z);
   if(clb(x,y-1,z)&&y>0&&T[G(x,y-1,z)]!=1)PUSH(x,y-1,z);
  }
  if(legs){int64_t e=((int64_t)(py[src+1]+64)*N+(pz[src+1]+768))*N+px[src+1]+768;printf("%s -> %s : %d\n",nm[src],nm[src+1],D[e]);}
  else{for(int p=0;p<m;p++){int64_t e=((int64_t)(py[p]+64)*N+(pz[p]+768))*N+px[p]+768;printf("%s %d\n",nm[p],D[e]);}fprintf(stderr,"visited %lld\n",(long long)t);}
 }return 0;}

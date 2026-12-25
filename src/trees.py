"""Tree and rock templates -> arrays of (dx,dy,dz,id,prio)."""
import math, random
import numpy as np
from mc import B
def leaf(n): return B(f'{n}[persistent=true,distance=1]')
class T:
    def __init__(s): s.d={}
    def log(s,x,y,z,b): s.d[(round(x),round(y),round(z))]=(B(b),1)
    def lf(s,x,y,z,b):
        k=(round(x),round(y),round(z))
        if k not in s.d: s.d[k]=(b,0)
    def blob(s,cx,cy,cz,rx,ry,rz,b,rng,rag=.35):
        for x in range(math.floor(cx-rx),math.ceil(cx+rx)+1):
            for y in range(math.floor(cy-ry),math.ceil(cy+ry)+1):
                for z in range(math.floor(cz-rz),math.ceil(cz+rz)+1):
                    q=((x-cx)/rx)**2+((y-cy)/ry)**2+((z-cz)/rz)**2
                    if q<=1-rag or (q<=1.02 and rng.random()<.62): s.lf(x,y,z,b if isinstance(b,int) else rng.choice(b))
    def line(s,a,b,blk,r=0):
        n=int(max(abs(b[i]-a[i]) for i in range(3)))+1; dx,dy,dz=[abs(b[i]-a[i]) for i in range(3)]; ax='y' if dy>=max(dx,dz) else ('x' if dx>=dz else 'z')
        bb=f'{blk}[axis={ax}]' if 'axis' in str(_has(blk)) else blk
        for i in range(n+1):
            t=i/n; p=[a[k]+(b[k]-a[k])*t for k in range(3)]
            if r<=0: s.log(*p,bb)
            else:
                R=math.ceil(r)
                for x in range(-R,R+1):
                    for y in range(-R,R+1):
                        for z in range(-R,R+1):
                            if x*x+y*y+z*z<=r*r+.3: s.log(p[0]+x,p[1]+y,p[2]+z,bb)
    def arr(s):
        k=np.array(list(s.d.keys()),np.int32); v=np.array([q[0] for q in s.d.values()],np.uint16); p=np.array([q[1] for q in s.d.values()],bool); return k[:,0],k[:,1],k[:,2],v,p
import mc
_hc={}
def _has(n):
    if n not in _hc: _hc[n]=[p for p,_ in mc.BN[n.split('[')[0]]['props']] if '[' not in n else []
    return _hc[n]
def oak(r,h=None,wood='oak_log',lv=('oak_leaves',)):
    t=T(); h=h or r.randint(5,7); L=[leaf(q) for q in lv]; t.line((0,0,0),(0,h,0),wood); t.blob(0,h,0,2.7,2.2,2.7,L,r); t.blob(r.choice((-1,0,1)),h-1.4,r.choice((-1,0,1)),2.9,1.6,2.9,L,r); return t
def bigoak(r,wood='oak_log',lv=('oak_leaves',),h=None,n=5,br=3.4):
    t=T(); h=h or r.randint(9,12); L=[leaf(q) for q in lv]
    for a,b in((0,0),(1,0),(0,1),(1,1)): t.line((a,0,b),(a,h,b),wood)
    for a,b in((-1,0),(2,1),(0,2),(1,-1)):
        if r.random()<.7: t.log(a,0,b,wood)
    a0=r.random()*6.28
    for i in range(n):
        a=a0+i*6.28/n+r.uniform(-.3,.3); l=r.uniform(3.2,5.6); y=h-r.uniform(0,3.6); e=(.5+math.cos(a)*l,y+r.uniform(1,2.8),.5+math.sin(a)*l); t.line((.5,y-1,.5),e,wood); t.blob(*e,br,br*.72,br,L,r)
    t.blob(.5,h+2,.5,br+.4,br*.8,br+.4,L,r); return t
def birch(r,h=None,lv=('birch_leaves',)):
    t=T(); h=h or r.randint(8,12); L=[leaf(q) for q in lv]; t.line((0,0,0),(0,h,0),'birch_log'); t.blob(0,h-1,0,2.5,3.6,2.5,L,r,.3); return t
def silver(r):
    t=T(); h=r.randint(15,21); L=[leaf(q) for q in('birch_leaves','birch_leaves','azalea_leaves','oak_leaves')]
    for a,b in((0,0),(1,0),(0,1),(1,1)): t.line((a,0,b),(a,h,b),'birch_log')
    for a,b in((-1,0),(2,1),(0,2),(1,-1)): t.line((a,0,b),(a,r.randint(0,2),b),'birch_log')
    for i in range(6):
        a=i*1.05+r.random(); l=r.uniform(3,5.2); y=h-1-i*1.5; e=(.5+math.cos(a)*l,y+1.5,.5+math.sin(a)*l); t.line((.5,y-.5,.5),e,'birch_log'); t.blob(*e,3.1,2,3.1,L,r)
    t.blob(.5,h+2,.5,3.4,3,3.4,L,r); return t
def spruce(r,h=None,big=False):
    t=T(); h=h or (r.randint(19,27) if big else r.randint(9,15)); L=leaf('spruce_leaves'); o=((0,0),(1,0),(0,1),(1,1)) if big else((0,0),)
    for a,b in o: t.line((a,0,b),(a,h,b),'spruce_log')
    c=.5 if big else 0; y=h+(2 if big else 1); rad=.4; top=h+2
    st=r.randint(3,5) if big else r.randint(2,3); k=0; mx=(4.6 if big else 3)*(h/ (24 if big else 13))**.5
    while y>=st:
        q=min(mx,.5+(top-y)*.27)*( .62 if k%3==0 else (1 if k%3==2 else .84))
        R=math.ceil(q)+1
        for x in range(-R,R+2):
            for z in range(-R,R+2):
                d=math.hypot(x-c,z-c)
                if d<=q+c+.2 and (d<q+c-.5 or r.random()<.75): t.lf(x,y,z,L)
        y-=1; k+=1
    t.lf(round(c),h+2,round(c),L); t.lf(0,h+1,0,L); return t
def jungle(r,big=False):
    t=T(); L=[leaf('jungle_leaves')]
    if not big:
        h=r.randint(8,13); t.line((0,0,0),(0,h,0),'jungle_log'); t.blob(0,h,0,3.6,1.9,3.6,L,r); t.blob(0,h-1,0,2.6,1.6,2.6,L,r); return t
    h=r.randint(17,26)
    for a,b in((0,0),(1,0),(0,1),(1,1)): t.line((a,0,b),(a,h,b),'jungle_log')
    for a,b in((-1,0),(2,1),(0,2),(1,-1),(-1,1),(2,0)): t.line((a,0,b),(a,r.randint(1,4),b),'jungle_log')
    t.blob(.5,h+1,.5,6,2.4,6,L,r); 
    for i in range(3):
        a=r.random()*6.28; y=h-4-i*4; e=(.5+math.cos(a)*4.5,y+2,.5+math.sin(a)*4.5); t.line((.5,y,.5),e,'jungle_log'); t.blob(*e,3.3,1.6,3.3,L,r)
    for f,dx,dz in(('west',2,0),('east',-1,0),('north',0,2),('south',0,-1)):      # vines attach to trunk side they face
        for y in range(r.randint(2,6),r.randint(8,h-4)): 
            if r.random()<.75 and (dx,y,dz) not in t.d: t.d[(dx,y,dz)]=(B(f'vine[{f}=true]'),0)
    return t
def bush(r,lv='jungle_leaves'):
    t=T(); t.log(0,0,0,'jungle_log' if 'jungle' in lv else 'oak_log'); t.blob(0,.4,0,2.2,1.5,2.2,leaf(lv),r); return t
def acacia(r):
    t=T(); L=[leaf('acacia_leaves')]; h=r.randint(5,7); a=r.random()*6.28; m=(0,r.randint(2,3),0); e=(math.cos(a)*3,h,math.sin(a)*3); t.line((0,0,0),m,'acacia_log'); t.line(m,e,'acacia_log')
    def cap(c,q):
        for x in range(-6,7):
            for z in range(-6,7):
                d=math.hypot(x,z)
                if d<=q and (d<q-.8 or r.random()<.6): t.lf(c[0]+x,c[1]+1,c[2]+z,L[0])
                if d<=q-1.7: t.lf(c[0]+x,c[1]+2,c[2]+z,L[0])
    cap(e,r.uniform(3.6,4.6))
    if r.random()<.7: f=(-math.cos(a)*2.6,h-1.5,-math.sin(a)*2.6); t.line(m,f,'acacia_log'); cap(f,2.8)
    return t
def cherry(r):
    t=T(); L=[leaf('cherry_leaves')]; h=r.randint(4,6); t.line((0,0,0),(0,h,0),'cherry_log')
    for i in range(r.randint(2,3)):
        a=i*2.4+r.random(); e=(math.cos(a)*3.4,h+2,math.sin(a)*3.4); t.line((0,h-1,0),(math.cos(a)*2.4,h,math.sin(a)*2.4),'cherry_log'); t.line((math.cos(a)*2.4,h,math.sin(a)*2.4),e,'cherry_log'); t.blob(e[0],e[1]+.6,e[2],3.5,2.1,3.5,L,r)
    t.blob(0,h+2.6,0,3.6,2.2,3.6,L,r)
    for k in [k for k,v in t.d.items() if v[1]==0]:
        if (k[0],k[1]-1,k[2]) not in t.d and r.random()<.16: t.d[(k[0],k[1]-1,k[2])]=(L[0],0)
    return t
def dead(r,wood='stripped_oak_log',h=None):
    t=T(); h=h or r.randint(6,11); t.line((0,0,0),(r.choice((-1,0,1)),h,r.choice((-1,0,1))),wood)
    for i in range(r.randint(3,5)):
        a=r.random()*6.28; y=r.uniform(h*.4,h*.9); l=r.uniform(2,4); t.line((0,y,0),(math.cos(a)*l,y+r.uniform(1,2.6),math.sin(a)*l),wood)
    for a,b in((1,0),(-1,0),(0,1),(0,-1)):
        if r.random()<.5: t.log(a,0,b,wood)
    return t
def swampoak(r):
    t=oak(r,r.randint(6,8),'mangrove_log' if r.random()<.35 else 'oak_log',('mangrove_leaves',)); 
    for k in [k for k,v in t.d.items() if v[1]==0]:
        if (k[0],k[1]-1,k[2]) not in t.d and r.random()<.22 and max(abs(k[0]),abs(k[2]))>=2:
            for y in range(1,r.randint(2,4)):
                q=(k[0],k[1]-y,k[2])
                if q in t.d: break
                f='west' if k[0]>0 and abs(k[0])>=abs(k[2]) else 'east' if abs(k[0])>=abs(k[2]) else 'north' if k[2]>0 else 'south'
                t.d[q]=(B(f'vine[{f}=true]'),0)
    return t
def shroom(r,cap='purple_wool',stem='mushroom_stem',glow='shroomlight',h=None,q=None,flat=False):
    t=T(); h=h or r.randint(6,13); q=q or r.uniform(2.6,4.6); bend=(r.uniform(-1.2,1.2),r.uniform(-1.2,1.2)); t.line((0,0,0),(bend[0],h,bend[1]),stem); cb=B(cap); R=math.ceil(q)+1
    for x in range(-R,R+1):
        for z in range(-R,R+1):
            d=math.hypot(x,z)
            if d<=q+.3:
                y=h+ (0 if flat else round((1-(d/q)**2)*q*.55)); t.lf(bend[0]+x,y+1,bend[1]+z,cb)
                if d>q-1 and not flat: t.lf(bend[0]+x,y,bend[1]+z,cb)
                if 1<d<q-1.2 and r.random()<.16: t.d[(round(bend[0]+x),round(y),round(bend[1]+z))]=(B(glow),0)
    return t
def crimson(r):
    t=T(); h=r.randint(6,12); t.line((0,0,0),(0,h,0),'crimson_stem'); w=B('nether_wart_block'); s=B('shroomlight')
    for y in range(int(h*.5),h+3):
        q=max(.5,3.2*(1-(y-h*.5)/(h*.5+3)))+(y%2)*.6
        for x in range(-4,5):
            for z in range(-4,5):
                d=math.hypot(x,z)
                if d<=q and r.random()<.88: t.lf(x,y,z,s if r.random()<.04 and d<q-1 else w)
    return t
def spike(r,mat,h=None,q=None):
    t=T(); h=h or r.randint(5,14); q=q or r.uniform(1.4,2.6); lean=(r.uniform(-.25,.25),r.uniform(-.25,.25))
    for y in range(-2,h+1):
        k=q*(1-max(y,0)/(h+1))+.25
        for x in range(-3,4):
            for z in range(-3,4):
                if math.hypot(x,z)<=k: t.log(x+lean[0]*y,y,z+lean[1]*y,r.choice(mat))
    return t
def rock(r,mat,q=None):
    t=T(); q=q or r.uniform(1.4,3.2); e=r.uniform(.6,1)
    for x in range(-4,5):
        for y in range(-2,4):
            for z in range(-4,5):
                if (x/q)**2+(y/(q*e))**2+(z/(q*r.uniform(.85,1.1)))**2<=1: t.log(x,y,z,r.choice(mat))
    return t or rock(r,mat)
def palm(r):
    t=T(); L=leaf('jungle_leaves'); h=r.randint(7,10); a=r.random()*6.28; e=(math.cos(a)*2.2,h,math.sin(a)*2.2); t.line((0,0,0),(e[0]*.3,h*.5,e[2]*.3),'jungle_log'); t.line((e[0]*.3,h*.5,e[2]*.3),e,'jungle_log')
    for i in range(7):
        b=i*.9+a
        for s in range(1,6): t.lf(e[0]+math.cos(b)*s,e[1]+1-(s**2)*.11+(s<2)*.5,e[2]+math.sin(b)*s,L)
    return t
def bank(f,n,seed=1,**k):
    r=random.Random(seed); o=[]
    for _ in range(n):
        a=f(r,**k).arr()
        if len(a[0]): o.append(a)
    return o
def stamp(A,H,x,y,z,tp,only=None):
    """place template with its base block at world (x,y,z); leaves only into air"""
    dx,dy,dz,v,p=tp; X=dx+x+768; Yy=dy+y+64; Zz=dz+z+768; m=(X>=0)&(X<1536)&(Zz>=0)&(Zz<1536)&(Yy>=0)&(Yy<320); X,Yy,Zz,v,p=X[m],Yy[m],Zz[m],v[m],p[m]
    q=A[Yy,Zz,X]==0; q|=p; A[Yy[q],Zz[q],X[q]]=v[q]

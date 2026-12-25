"""Architecture toolkit."""
import math, random
from mc import *
import trees as TR
R_=random.Random(21)
def solid(i): return bool(SOLID[i]) and not IS_LEAF[i]
GND={}   # set by build: H array
def ground(x,z):
    H=GND['H']; return int(H[int(z)+HALF,int(x)+HALF])
def G(x,z,r=0,dy=0): return Fr(x,ground(x,z)+dy,z,r)
def pick(*a): return R_.choice(a)
FR={'south':0,'west':1,'north':2,'east':3}
def ring(cx,cz,r,n=40,a0=0,a1=360): return [(cx+r*math.sin(math.radians(a0+(a1-a0)*i/n)),cz-r*math.cos(math.radians(a0+(a1-a0)*i/n))) for i in range(n+1)]
def pol(cx,cz,a,r): return round(cx+r*math.sin(math.radians(a))),round(cz-r*math.cos(math.radians(a)))
def face_to(x,z,cx,cz):
    dx,dz=cx-x,cz-z
    return ('east' if dx>0 else 'west') if abs(dx)>abs(dz) else ('south' if dz>0 else 'north')
def rot16(x,z,cx,cz):
    """standing sign/banner rotation so its front faces (cx,cz)"""
    return round(math.degrees(math.atan2(-(cx-x),(cz-z)))/22.5)%16
# ---- primitives -------------------------------------------------
def found(F,x0,z0,x1,z1,b,depth=14,y=-1):
    """fill foundation under a footprint down to solid ground"""
    for x in range(x0,x1+1):
        for z in range(z0,z1+1):
            for k in range(depth):
                i=F.get(x,y-k,z)
                if i and solid(i): break
                F.set(x,y-k,z,b)
def disc(F,cx,y,cz,r,b,r0=-1,soft=False):
    R=math.ceil(r)
    for x in range(-R,R+1):
        for z in range(-R,R+1):
            d=math.hypot(x,z)
            if r0<d<=r+.3: (F.soft if soft else F.set)(cx+x,y,cz+z,b)
def cyl(F,cx,y0,y1,cz,r,b,r0=-1):
    for y in range(y0,y1+1): disc(F,cx,y,cz,r,b,r0)
def ell(F,cx,cy,cz,rx,ry,rz,b,hollow=0,ymin=None,ymax=None,soft=False):
    for y in range(math.floor(cy-ry),math.ceil(cy+ry)+1):
        if ymin is not None and y<ymin or ymax is not None and y>ymax: continue
        for x in range(math.floor(cx-rx),math.ceil(cx+rx)+1):
            for z in range(math.floor(cz-rz),math.ceil(cz+rz)+1):
                q=((x-cx)/rx)**2+((y-cy)/ry)**2+((z-cz)/rz)**2
                if q<=1.03:
                    if hollow:
                        a,bb,c=max(rx-hollow,.1),max(ry-hollow,.1),max(rz-hollow,.1)
                        if ((x-cx)/a)**2+((y-cy)/bb)**2+((z-cz)/c)**2<=1.03: continue
                    (F.soft if soft else F.set)(x,y,z,b)
def line(F,a,b,blk,r=0,axis=False):
    n=int(max(abs(b[i]-a[i]) for i in range(3))*1.5)+1; d=[abs(b[i]-a[i]) for i in range(3)]; ax='y' if d[1]>=max(d[0],d[2]) else('x' if d[0]>=d[2] else 'z')
    bb=f'{blk}[axis={ax}]' if axis else blk; R=math.ceil(r)
    for i in range(n+1):
        p=[a[k]+(b[k]-a[k])*i/n for k in range(3)]
        if r<=.01: F.set(round(p[0]),round(p[1]),round(p[2]),bb); continue
        for x in range(-R,R+1):
            for y in range(-R,R+1):
                for z in range(-R,R+1):
                    if x*x+y*y+z*z<=r*r+.2: F.set(round(p[0]+x),round(p[1]+y),round(p[2]+z),bb)
def tree(F,x,y,z,t,only=None): 
    X=F.p(x,y,z); TR.stamp(F.w.A,None,*X,t.arr() if hasattr(t,'arr') else t)
def clear(F,x0,y0,z0,x1,y1,z1): F.box(x0,y0,z0,x1,y1,z1,'air')
# ---- roofs ------------------------------------------------------
def gable(F,x0,z0,x1,z1,y,mat,axis='x',over=1,fill=None,trim=None,full=None):
    st=lambda f,m=mat:f'{m}_stairs[facing={f}]'; tr=trim or mat; full=full or (mat+'_planks' if mat in WOODS else mat)
    a0,a1,b0,b1=(z0-over,z1+over,x0-over,x1+over) if axis=='x' else (x0-over,x1+over,z0-over,z1+over)
    S=(lambda a,yy,b,blk:F.set(b,yy,a,blk)) if axis=='x' else (lambda a,yy,b,blk:F.set(a,yy,b,blk)); lo,hi=('south','north') if axis=='x' else('east','west')
    i=0
    while a0+i<=a1-i:
        l,h=a0+i,a1-i
        for b in range(b0,b1+1):
            m=tr if b in(b0,b1) else mat
            if l==h: S(l,y+i,b,f'{slabn(m)}_slab' if i else f'{slabn(m)}_slab')
            else:
                S(l,y+i,b,st(lo,m)); S(h,y+i,b,st(hi,m))
                if b in(b0,b1) and i>0: S(l,y+i-1,b,f'{m}_stairs[facing={hi},half=top]') ; S(h,y+i-1,b,f'{m}_stairs[facing={lo},half=top]')
        if fill and h-l>1:
            for b in(b0+over,b1-over):
                for a in range(l+1,h): S(a,y+i,b,fill)
        i+=1
    return y+i
WOODS={'oak','spruce','birch','jungle','acacia','dark_oak','mangrove','cherry','crimson','warped','bamboo'}
def slabn(m): return m
def hip(F,x0,z0,x1,z1,y,mat,over=1,top=None):
    i=0; x0-=over;z0-=over;x1+=over;z1+=over
    while x0+i<=x1-i and z0+i<=z1-i:
        a,b,c,d=x0+i,x1-i,z0+i,z1-i
        if a==b or c==d: F.box(a,y+i,c,b,y+i,d,f'{mat}_slab'); break
        for x in range(a,b+1): F.set(x,y+i,c,f'{mat}_stairs[facing=south]'); F.set(x,y+i,d,f'{mat}_stairs[facing=north]')
        for z in range(c+1,d): F.set(a,y+i,z,f'{mat}_stairs[facing=east]'); F.set(b,y+i,z,f'{mat}_stairs[facing=west]')
        i+=1
    if top: F.set((x0+x1)//2,y+i,(z0+z1)//2,top)
    return y+i
def cone(F,cx,y,cz,r,h,b,tip='lightning_rod',skirt=None):
    for k in range(h+1):
        q=r*(1-k/h)**.92
        if q<.3: F.set(cx,y+k,cz,b)
        else: disc(F,cx,y+k,cz,q,b,max(-1,q-1.6))
    if tip: F.set(cx,y+h+1,cz,tip)
def dome(F,cx,y,cz,r,b,ry=None,hollow=1.3): ell(F,cx,y,cz,r,ry or r,r,b,hollow,ymin=y)
# ---- styles -----------------------------------------------------
class S:
    def __init__(s,**k):
        s.base=Mix('cobblestone',5,'stone_bricks',2,'mossy_cobblestone',2); s.wall='white_terracotta'; s.post='oak_log'; s.beam='oak_log'; s.floor='oak_planks'; s.roof='spruce'; s.trim='dark_oak'; s.door='spruce'; s.win='glass_pane'; s.shut='spruce'; s.light='lantern'; s.fence='oak_fence'; s.wood='oak'; s.carpet='red'; s.chim='bricks'; s.bed='red'
        s.__dict__.update(k)
    def but(s,**k): q=S(); q.__dict__.update(s.__dict__); q.__dict__.update(k); return q
def ax(n): 
    ps=[p for p,_ in BN[n]['props']] if isinstance(n,str) and n in BN else []; return (lambda a:f'{n}[axis={a}]') if 'axis' in ps else (lambda a:n)
def house(F,w,d,st,floors=1,kind='home',roof='gable',axis=None,chimney=True,jetty=0,h=4,door=True,rng=None,lights=True,over=1,loft=True):
    """footprint w x d, front (door) on local south side. F origin = NW corner, y=0 is ground block"""
    r=rng or R_; P_,Bm=ax(st.post),ax(st.beam)
    clear(F,-1,1,-1,w,floors*h+w,d); found(F,0,0,w-1,d-1,st.base); F.box(0,0,0,w-1,0,d-1,st.base); F.box(1,0,1,w-2,0,d-2,st.floor)
    X0,Z0,X1,Z1=0,0,w-1,d-1
    for k in range(floors):
        y=k*h
        if k and jetty: Z1=d-1+jetty; 
        if k and jetty: F.box(X0,y,Z1,X1,y,Z1,Bm('x')); 
        F.walls(X0,y+1,Z0,X1,y+h-1,Z1,st.base if (k==0 and getattr(st,'stone1',False)) else st.wall)
        F.box(X0+1,y+1,Z0+1,X1-1,y+h-1,Z1-1,'air')
        F.box(X0,y+h,Z0,X1,y+h,Z1,st.floor)
        F.box(X0,y+h,Z0,X1,y+h,Z0,Bm('x')); F.box(X0,y+h,Z1,X1,y+h,Z1,Bm('x')); F.box(X0,y+h,Z0,X0,y+h,Z1,Bm('z')); F.box(X1,y+h,Z0,X1,y+h,Z1,Bm('z'))
        xs=sorted({X0,X1}|{X0+round((X1-X0)*i/max(1,round((X1-X0)/4.6))) for i in range(1,max(1,round((X1-X0)/4.6)))}); zs=sorted({Z0,Z1}|{Z0+round((Z1-Z0)*i/max(1,round((Z1-Z0)/4.6))) for i in range(1,max(1,round((Z1-Z0)/4.6)))})
        for x in xs:
            for z in(Z0,Z1): F.box(x,y+1,z,x,y+h-1,z,P_('y'))
        for z in zs:
            for x in(X0,X1): F.box(x,y+1,z,x,y+h-1,z,P_('y'))
        dx=(X0+X1)//2
        for zf,fc in((Z0,'north'),(Z1,'south')):
            for a,b in zip(xs,xs[1:]):
                c=(a+b)//2; ws=[c] if (b-a)<5 else [c,c+1] if (b-a)%2 else [c]
                if k==0 and fc=='south' and door and any(abs(q-dx)<=1 for q in ws): continue
                _win(F,ws,y,zf,fc,st,r,'x')
        for xf,fc in((X0,'west'),(X1,'east')):
            for a,b in zip(zs,zs[1:]):
                c=(a+b)//2; _win(F,[c],y,xf,fc,st,r,'z')
        if k==0 and door:
            F.set(dx,1,Z1,'air'); F.door(dx,1,Z1,'north',st.door); F.set(dx,3,Z1,st.wall); F.set(dx,0,Z1,st.base)
            F.set(dx,0,Z1+1,st.base)
            for s_ in(-1,1): F.soft(dx+s_,3,Z1+1,f'{st.light}') if False else None
            F.set(dx+1,3,Z1+1,f'{st.light}[hanging=true]') if jetty else F.set(dx+2,2,Z1+1,f'wall_torch[facing=south]' if 'soul' not in st.light else 'soul_wall_torch[facing=south]')
    top=floors*h
    rx0,rz0,rx1,rz1=X0,Z0,X1,Z1
    axis=axis or ('x' if (X1-X0)>=(Z1-Z0) else 'z')
    if roof=='gable': ty=gable(F,rx0,rz0,rx1,rz1,top+1,st.roof,axis,over,st.wall,st.trim); 
    elif roof=='hip': ty=hip(F,rx0,rz0,rx1,rz1,top+1,st.roof,over)
    else:
        F.walls(X0,top+1,Z0,X1,top+1,Z1,st.base); ty=top+1
        for x in range(X0,X1+1,2):
            for z in(Z0,Z1): F.set(x,top+2,z,st.base)
        for z in range(Z0,Z1+1,2):
            for x in(X0,X1): F.set(x,top+2,z,st.base)
    if roof=='gable' and loft:      # gable window
        m=(Z0+Z1)//2 if axis=='x' else (X0+X1)//2; half=((Z1-Z0) if axis=='x' else (X1-X0))//2
        if half>=3:
            for q in((X0,X1) if axis=='x' else (Z0,Z1)):
                F.set(*( (q,top+2,m) if axis=='x' else (m,top+2,q)),st.win)
    if chimney:
        cx=X1+1 if axis=='z' else X1+1; cz=Z0+2
        found(F,cx,cz,cx,cz+1,st.chim); F.box(cx,0,cz,cx,ty+1,cz+1,st.chim)
        F.box(cx,ty+2,cz,cx,ty+2,cz+1,'campfire[lit=true,signal_fire=false]') if r.random()<.75 else F.box(cx,ty+2,cz,cx,ty+2,cz+1,'brick_slab' if st.chim=='bricks' else 'stone_brick_slab')
    inside(F,X0,Z0,X1,d-1,Z1,st,floors,kind,h,r,lights)
    return top
def _win(F,ws,y,c,fc,st,r,ax_):
    S_=(lambda a,yy,b:F.set(a,yy,c,b)) if ax_=='x' else (lambda a,yy,b:F.set(c,yy,a,b))
    for a in ws: S_(a,y+2,st.win); S_(a,y+3,st.win) if not getattr(st,'lowwin',False) else None
    ox,oz=DIR[fc]
    if st.shut:
        for a,hf in((ws[0]-1,0),(ws[-1]+1,1)):
            X=(a,c+oz) if ax_=='x' else (c+ox,a)
            for yy in(y+2,y+3): 
                if F.get(X[0],yy,X[1])==0: F.set(X[0],yy,X[1],f'{st.shut}_trapdoor[facing={fc},open=true,half=bottom]')
    if getattr(st,'box',None):
        for a in ws:
            X=(a,c+oz) if ax_=='x' else (c+ox,a)
            if F.get(X[0],y+1,X[1])==0: F.set(X[0],y+1,X[1],f'{st.shut or st.door}_trapdoor[facing={fc},half=top,open=false]'); F.set(X[0],y+2,X[1],r.choice(st.box)) if r.random()<.6 else None
def inside(F,X0,Z0,X1,Zg,Z1,st,floors,kind,h,r,lights=True):
    """furnish"""
    w=X1-X0-1
    for k in range(floors):
        y=k*h; z1=Zg if k==0 else Z1; cx,cz=(X0+X1)//2,(Z0+z1)//2
        if lights:
            for x in ([cx] if w<9 else [X0+w//3,X1-w//3]): F.set(x,y+h-1,cz,f'{st.light}[hanging=true]')
        if k+1<floors or (floors>1 and k>0):
            lx,lz=X1-1,Z0+1
            if k+1<floors:
                for yy in range(y+1,y+h+1): F.set(lx,yy,lz,'ladder[facing=south]')
                F.set(lx,y+h+1,lz,f'{st.door}_trapdoor[facing=south,half=bottom,open=true]') if False else None
        D=lambda x,yy,z,b: F.set(x,y+yy,z,b) if F.get(x,y+yy,z)==0 else None
        zi=Z0+1; xi=X0+1; xe=X1-1
        if k>0 or kind in('home','hut'):
            F.bed(xi,y+1,zi+1,'north',st.bed) if F.get(xi,y+1,zi)==0 and F.get(xi,y+1,zi+1)==0 else None
            F.chest(xi+1,y+1,zi,'south') if F.get(xi+1,y+1,zi)==0 else None
            if w>=6: D(xi+2,1,zi,'bookshelf'); D(xi+2,2,zi,'potted_fern')
            if k>0 and w>=7: F.bed(xi+4,y+1,zi+1,'north',st.bed); D(xi+5,1,zi,'barrel[facing=up]'); D(xi+5,2,zi,'candle[candles=3,lit=true]')
            if k==0:
                D(xe,1,z1-1,'crafting_table'); D(xe,1,z1-2,'furnace[facing=west]'); D(xe,1,z1-3,'barrel[facing=up]'); D(xe,2,z1-3,'potted_dandelion')
                if z1-Z0>=6: D(xi,1,z1-2,st.fence); D(xi,2,z1-2,'oak_pressure_plate'); D(xi,1,z1-1,f'{st.wood}_stairs[facing=south]'); D(xi,1,z1-3,f'{st.wood}_stairs[facing=north]')
            for a in range(cx-1,cx+2):
                for b in range(cz-1,cz+1): D(a,1,b,f'{st.carpet}_carpet')
        elif kind=='inn':
            for x in range(xi,xe-2): D(x,1,zi+2,f'{st.wood}_stairs[facing=south,half=top]')
            for x in range(xi,xe-2,1): D(x,1,zi,'barrel[facing=south]'); D(x,2,zi,r.choice(['barrel[facing=south]','bookshelf','air']))
            D(xi+1,2,zi+2,'lantern'); D(xi+3,2,zi+2,'decorated_pot') 
            for x in range(xi+1,xe,4):
                for z in range(zi+5,z1-1,3): D(x,1,z,st.fence); D(x,2,z,f'{st.carpet}_carpet'); D(x-1,1,z,f'{st.wood}_stairs[facing=west]'); D(x+1,1,z,f'{st.wood}_stairs[facing=east]')
            D(xe,1,z1-2,'campfire[lit=true]') if False else None
        elif kind=='smith':
            D(xi,1,zi,'blast_furnace[facing=south,lit=true]'); D(xi+1,1,zi,'lava_cauldron'); D(xi+2,1,zi,'blast_furnace[facing=south]'); D(cx,1,cz,'anvil[facing=east]'); D(xe,1,z1-1,'grindstone[face=floor,facing=west]'); D(xe,1,z1-2,'smithing_table'); D(xi,1,z1-1,'water_cauldron[level=3]'); F.chest(xi,y+1,z1-2,'east'); D(xi+3,1,zi,'iron_bars')
        elif kind=='shop':
            for x in range(xi,xe-1): D(x,1,zi+2,f'{st.wood}_slab[type=top]')
            for x in range(xi,xe): D(x,1,zi,r.choice(['barrel[facing=south]','bookshelf','chiseled_bookshelf[facing=south,slot_0_occupied=true,slot_2_occupied=true,slot_4_occupied=true]'])); D(x,2,zi,r.choice(['bookshelf','barrel[facing=south]','decorated_pot','potted_cornflower'])); 
            D(xe,1,z1-1,'cartography_table'); D(xi,1,z1-1,'loom[facing=east]')
        elif kind=='hall':
            for z in range(Z0+1,z1): D(cx,1,z,f'{st.carpet}_carpet')
            D(cx,1,zi,None) if False else None
        elif kind=='library':
            for x in range(xi,xe+1):
                for yy in(1,2): D(x,yy,zi,'bookshelf') 
            for z in range(zi+2,z1-1,2):
                for yy in(1,2): D(xi,yy,z,'bookshelf'); D(xi+1,yy,z,'bookshelf')
            D(cx,1,cz,'enchanting_table') if r.random()<.5 else D(cx,1,cz,'lectern[facing=south]')
# ---- small props ------------------------------------------------
def lamp(F,x,y,z,post='oak_fence',light='lantern',h=3,arm=None):
    for k in range(h): F.set(x,y+k,z,post)
    if arm:
        dx,dz=DIR[arm]; F.set(x,y+h,z,post); F.set(x+dx,y+h,z+dz,post); F.set(x+dx,y+h-1,z+dz,f'{light}[hanging=true]')
    else: F.set(x,y+h,z,light)
def well(F,x,y,z,b='stone_bricks',roof='spruce',wood='spruce'):
    F.box(x-1,y-4,z-1,x+1,y,z+1,b); F.box(x,y-3,z,x,y,z,'water'); 
    for a in(-1,0,1):
        for c in(-1,0,1):
            if a or c: F.set(x+a,y+1,z+c,f'{b[:-1] if b.endswith("bricks") else b}_wall' if (a and c) else f'{b[:-1] if b.endswith("bricks") else b}_slab')
    for a in(-1,1):
        for c in(-1,1): F.set(x+a,y+2,z+c,f'{wood}_fence'); F.set(x+a,y+3,z+c,f'{wood}_fence')
    hip(F,x-1,z-1,x+1,z+1,y+4,roof,0); F.set(x,y+4,z,f'{wood}_planks'); F.set(x,y+3,z,'chain'); F.set(x,y+2,z,'lantern[hanging=true]')
def stall(F,x,y,z,c1='red',c2='white',wood='spruce',goods=('barrel[facing=up]','hay_block','melon','pumpkin')):
    """5x3 stall opening south"""
    for a in(0,4):
        for c in(0,2):
            for k in(1,2): F.set(x+a,y+k,z+c,f'{wood}_fence')
    for a in range(5):
        col=c1 if a%2==0 else c2; F.set(x+a,y+3,z+1,f'{col}_wool'); F.set(x+a,y+3,z,f'{col}_wool'); F.set(x+a,y+3,z+2,f'{col}_wool'); F.set(x+a,y+3,z+3,f'{col}_carpet') if False else None
    for a in range(1,4): F.set(x+a,y+1,z+2,f'{wood}_slab[type=top]'); F.set(x+a,y+1,z,R_.choice(goods)); F.set(x+a,y+2,z+2,R_.choice(['potted_poppy','cake','decorated_pot','candle[candles=2]','air','melon','potted_red_mushroom']))
    F.set(x+2,y+2,z+1,'lantern[hanging=true]')
def cart(F,x,y,z,wood='oak',load='hay_block'):
    for a in range(4): F.set(x+a,y+1,z,f'{wood}_slab[type=top]'); F.set(x+a,y+1,z+1,f'{wood}_slab[type=top]')
    for a in(0,3): F.set(x+a,y,z-1,f'{wood}_trapdoor[facing=north,open=true]'); F.set(x+a,y,z+2,f'{wood}_trapdoor[facing=south,open=true]'); F.set(x+a,y+1,z-1,f'{wood}_trapdoor[facing=north,open=true]'); F.set(x+a,y+1,z+2,f'{wood}_trapdoor[facing=south,open=true]')
    F.set(x+1,y+2,z,load); F.set(x+2,y+2,z+1,load); F.set(x+2,y+2,z,load); F.set(x+4,y+1,z,f'{wood}_fence'); F.set(x+5,y+1,z,f'{wood}_fence')
def tent(F,x,y,z,color='red',l=6,wood='spruce',bedc=None,w=3):
    """ridge tent, ridge along z, entrance south; x,z = NW corner, width 2w+1"""
    for k in range(w+1):
        for b in range(l): F.set(x+k,y+k,z+b,f'{color}_wool'); F.set(x+2*w-k,y+k,z+b,f'{color}_wool')
    for a in range(1,2*w):
        for k in range(0,min(a,2*w-a)): F.set(x+a,y+k,z,f'{color}_wool')
    for b in(0,l-1): F.set(x+w,y+w+1,z+b,f'{wood}_fence')
    F.bed(x+2,y,z+2,'north',bedc or color); F.chest(x+w,y,z+1,'south'); F.set(x+2*w-2,y,z+1,'barrel[facing=up]'); F.set(x+w,y+w-1,z+3,'lantern[hanging=true]')
def fire(F,x,y,z,seats='spruce',soul=False):
    F.set(x,y,z,'soul_campfire' if soul else 'campfire')
    for d in DL: 
        dx,dz=DIR[d]; F.set(x+2*dx,y,z+2*dz,f'{seats}_stairs[facing={d}]')
def flowers(F,x0,y,z0,x1,z1,kinds=('poppy','dandelion','cornflower','azure_bluet','oxeye_daisy')):
    for x in range(x0,x1+1):
        for z in range(z0,z1+1):
            F.set(x,y,z,'grass_block')
            F.set(x,y+1,z,R_.choice(kinds))
def farm(F,x0,y,z0,x1,z1,crop='wheat',border='oak_log',fence='oak_fence'):
    for x in range(x0,x1+1):
        for z in range(z0,z1+1):
            e=x in(x0,x1) or z in(z0,z1); F.box(x,y+1,z,x,y+3,z,'air')
            if e: F.set(x,y,z,ax(border)('x' if z in(z0,z1) else 'z')); 
            elif (x-x0)%5==3: F.set(x,y,z,'water'); 
            else: F.set(x,y,z,'farmland[moisture=7]'); F.set(x,y+1,z,f'{crop}[age={3 if crop=="beetroots" else 7}]')
def ringwall(F,r,h,mat,gates=(),top=None,w=1,jag=False,base=0):
    """round wall on terrain. gates: list of (angle_deg_from_north, halfwidth)"""
    for x in range(-r-w,r+w+1):
        for z in range(-r-w,r+w+1):
            d=math.hypot(x,z)
            if not(r-w<d<=r+.2): continue
            a=math.degrees(math.atan2(x,-z))%360
            if any(abs((a-g+180)%360-180)*math.pi/180*r<hw for g,hw in gates): continue
            X=F.p(x,0,z); g_=ground(X[0],X[2]); H_=h+(((x*7+z*13)%3) if jag else 0)
            for y in range(g_-1,g_+H_+1): F.w.put(X[0],y,X[2],rot(mat.pick(F.w.rng) if isinstance(mat,Mix) else B(mat),F.r))
            if top and (x+z)%2==0: F.w.put(X[0],g_+H_+1,X[2],B(top))
def paint(x0,z0,x1,z1,f,b,keepy=False):
    """replace top ground block where f(x,z) is true (world coords)"""
    for x in range(x0,x1+1):
        for z in range(z0,z1+1):
            if f(x,z):
                y=ground(x,z); W.put(x,y,z,b.pick(W.rng) if isinstance(b,Mix) else B(b)); i=W.get(x,y+1,z)
                if i and not SOLID[i] and NAME[i] not in('water','lava'): W.put(x,y+1,z,0); 
                j=W.get(x,y+2,z)
                if i and j and not SOLID[j]: W.put(x,y+2,z,0)
def walk(pts,wd,b,edge=None):
    """path polyline in world coords painted on the ground"""
    for (ax_,az),(bx,bz) in zip(pts,pts[1:]):
        L=math.hypot(bx-ax_,bz-az); R=math.ceil(wd)+1
        for x in range(math.floor(min(ax_,bx))-R,math.ceil(max(ax_,bx))+R+1):
            for z in range(math.floor(min(az,bz))-R,math.ceil(max(az,bz))+R+1):
                t=max(0,min(1,((x-ax_)*(bx-ax_)+(z-az)*(bz-az))/(L*L+1e-9))); d=math.hypot(x-ax_-t*(bx-ax_),z-az-t*(bz-az))
                if d<=wd+W.rng.random()*.7:
                    y=ground(x,z); i=W.get(x,y,z)
                    if not SOLID[i]: continue
                    if W.get(x,y+1,z) and SOLID[W.get(x,y+1,z)]: continue
                    W.put(x,y,z,b.pick(W.rng) if isinstance(b,Mix) else B(b)); W.put(x,y+1,z,0); 
                    if W.get(x,y+2,z) and not SOLID[W.get(x,y+2,z)]: W.put(x,y+2,z,0)
def tower(F,r,h,wall,roofm=None,rh=10,floor='spruce_planks',win='glass_pane',door='south',light='lantern',band=None,cren=True,furnish=True,wood='spruce',over=1):
    """round tower centred on F origin"""
    R=r
    for x in range(-R,R+1):
        for z in range(-R,R+1):
            if math.hypot(x,z)<=R+.3: found(F,x,z,x,z,wall,12,0)
    cyl(F,0,1,h,0,r,wall,r-1); cyl(F,0,1,h,0,r-1,'air'); disc(F,0,0,0,r-1,floor)
    for y in range(5,h,5): disc(F,0,y,0,r-1,floor)
    if band:
        for y in range(5,h+1,5): disc(F,0,y,0,r,band,r-1)
    disc(F,0,h,0,r+1 if cren else r,wall); 
    for y in range(1,h+1): F.set(0,y,-(r-1),'ladder[facing=south]'); 
    for y in range(3,h,5):
        for a,b in((r,0),(-r,0)): F.set(a,y,b,win); F.set(a,y+1,b,win) if y+1<h else None
        if y>5: F.set(0,y,r,win)
    dx,dz=DIR[door]; F.set(dx*r,1,dz*r,'air'); F.door(dx*r,1,dz*r,OPP[door],wood)
    for y in range(4,h,5): F.set(1,y,1,f'{light}[hanging=true]')
    if roofm:
        if cren: disc(F,0,h+1,0,r+1,wall,r); cone(F,0,h+2,0,r+1+over,rh,roofm)
        else: cone(F,0,h+1,0,r+over,rh,roofm)
    elif cren:
        for x in range(-r-1,r+2):
            for z in range(-r-1,r+2):
                d=math.hypot(x,z)
                if r<d<=r+1.3: F.set(x,h+1,z,wall); F.set(x,h+2,z,wall) if (x+z)%2==0 else None
    if furnish: F.chest(-(r-2),1,-1,'east'); F.set(r-2,1,-1,'barrel[facing=up]'); F.set(r-2,1,0,'barrel[facing=up]')
def pole(F,x,y,z,color,h=7,post='spruce_fence',pat=()):
    for k in range(h): F.set(x,y+k,z,post)
    F.banner(x,y+h,z,color,pat,0)
def steps(F,x0,x1,y,z,n,mat,d='north',fill=None):
    """straight stairs rising toward local north (z decreasing) unless d=south"""
    s=-1 if d=='north' else 1
    for i in range(n):
        F.box(x0,y+i,z+s*i,x1,y+i,z+s*i,f'{mat}_stairs[facing={d}]')
        if fill:
            for x in range(x0,x1+1): found(F,x,z+s*i,x,z+s*i,fill,40,y+i-1)
        clear(F,x0,y+i+1,z+s*i,x1,y+i+4,z+s*i)
class Dig:
    """carve connected rooms, then line every exposed face with the room's material"""
    def __init__(s,F): s.F=F; s.a={}; s.mats={}; s.post=[]
    def mat(s,k,wall,floor=None,ceil=None): s.mats[k]=(wall,floor or wall,ceil or wall)
    def box(s,x0,y0,z0,x1,y1,z1,m):
        for x in range(min(x0,x1),max(x0,x1)+1):
            for y in range(min(y0,y1),max(y0,y1)+1):
                for z in range(min(z0,z1),max(z0,z1)+1): s.a[(x,y,z)]=m
    def hall(s,x0,y,z0,x1,z1,h,m,vault=True):
        """room with floor-level y (first air), ceiling rounded at edges"""
        for x in range(x0,x1+1):
            for z in range(z0,z1+1):
                e=min(x-x0,x1-x,z-z0,z1-z); t=h-(2 if e==0 else 1 if e==1 else 0) if vault else h
                for k in range(t): s.a[(x,y+k,z)]=m
    def cave(s,cx,y,cz,rx,h,rz,m,rag=.18,seed=0):
        r=random.Random(seed); ph=[r.random()*6.28 for _ in range(4)]
        for x in range(-int(rx)-2,int(rx)+3):
            for z in range(-int(rz)-2,int(rz)+3):
                a=math.atan2(z,x); w=1+rag*(math.sin(3*a+ph[0])*.5+math.sin(5*a+ph[1])*.3+math.sin(8*a+ph[2])*.2); q=math.hypot(x/rx,z/rz)/w
                if q<1:
                    t=round(h*math.sqrt(1-q*q)+math.sin(x*.7+ph[3])*.6)
                    for k in range(max(0,t)): s.a[(cx+x,y+k,cz+z)]=m
    def tube(s,pts,w,h,m):
        """corridor through points (x,y,z) (y=first air); w half width"""
        for p,q in zip(pts,pts[1:]):
            n=int(max(abs(q[i]-p[i]) for i in range(3))*1.6)+1
            for i in range(n+1):
                c=[p[k]+(q[k]-p[k])*i/n for k in range(3)]; R=math.ceil(w)
                for x in range(-R,R+1):
                    for z in range(-R,R+1):
                        d=math.hypot(x,z)
                        if d<=w+.2:
                            for k in range(h-(1 if d>w-.8 else 0)): s.a[(round(c[0])+x,round(c[1])+k,round(c[2])+z)]=m
    def stair(s,x,y,z,d,n,w,m,mat,h=4):
        """descending stair going toward d; (x,y,z)=first step centre (y = top block level). returns end (first air pos at bottom)"""
        dx,dz=DIR[d]; px,pz=(1,0) if dz else (0,1)
        for i in range(n):
            for a in range(-w,w+1):
                X,Y,Z=x+dx*i+px*a,y-i,z+dz*i+pz*a
                for k in range(0,h+1): s.a[(X,Y+k,Z)]=m
                s.post.append((X,Y,Z,f'{mat}_stairs[facing={OPP[d]}]')); s.post.append((X,Y-1,Z,None,m))
        return (x+dx*n,y-n+1,z+dz*n)
    def put(s,x,y,z,b): s.post.append((x,y,z,b))
    def build(s,skip_top=None):
        F=s.F; sh={}
        for (x,y,z),m in s.a.items():
            for dx in(-1,0,1):
                for dy in(-1,0,1):
                    for dz in(-1,0,1):
                        k=(x+dx,y+dy,z+dz)
                        if k in s.a: continue
                        f=1 if (dy==-1 and not dx and not dz) else 2 if (dy==1 and not dx and not dz) else 0
                        if k not in sh or f: sh[k]=(m,f)
        for (x,y,z),(m,f) in sh.items():
            if skip_top is not None and y>=skip_top: continue
            F.set(x,y,z,s.mats[m][f])
        for (x,y,z) in s.a: F.set(x,y,z,'air')
        for p in s.post:
            if len(p)==5: 
                if (p[0],p[1],p[2]) not in s.a: F.set(*p[:3],s.mats[p[4]][1])
            else: F.set(*p)
        s.sh=sh; bad=0
        for (x,y,z) in sh:
            if skip_top is None or y<skip_top-3:
                X=F.p(x,y,z)
                if -HALF<X[0]<HALF and -HALF<X[2]<HALF and X[1]>=ground(X[0],X[2])-0: bad+=1
        if bad: print('  dig: shell above ground cells',bad)
    def lights(s,step=8,b='lantern[hanging=true]',chain=0,minh=3,only=None,seed=2,jit=0,wall=None):
        """hang lights from ceilings on a coarse grid"""
        r=random.Random(seed); cells={}
        for (x,y,z),m in s.a.items():
            if (x,y+1,z) in s.a or (only and m not in only): continue
            k=(x//step,z//step,y//14); c=(k[0]*step+step/2,k[1]*step+step/2); d=abs(x-c[0])+abs(z-c[1])+r.random()*.2
            if k not in cells or d<cells[k][0]: cells[k]=(d,x,y,z)
        n=0
        for d,x,y,z in cells.values():
            h=0
            while (x,y-h,z) in s.a: h+=1
            if h<minh or s.F.get(x,y,z)!=0: continue
            if b.startswith('in:'): s.F.set(x,y+1,z,b[3:]); n+=1; continue
            c=min(chain,max(0,h-4))
            for q in range(c): s.F.set(x,y-q,z,'chain')
            s.F.set(x,y-c,z,b); n+=1
        return n
    def floor(s,x,z,y0=-99):
        ys=[k[1] for k in s.a if k[0]==x and k[2]==z and k[1]>=y0]; return min(ys) if ys else None
    def deco(s,fn,p,where='floor',seed=1):
        """random decoration on floor / ceiling cells"""
        r=random.Random(seed)
        for (x,y,z),m in list(s.a.items()):
            if where=='floor' and (x,y-1,z) in s.sh and r.random()<p and s.F.get(x,y,z)==0: fn(x,y,z,m,r)
            if where=='ceil' and (x,y+1,z) in s.sh and r.random()<p and s.F.get(x,y,z)==0: fn(x,y,z,m,r)
def lift(F,d,x,z,y0,ytop=None,door='east',shell='glass',wood='oak'):
    """bubble-column lift. bottom opening toward `door` at y0,y0+1; surfaces flush with the ground at ytop"""
    dx,dz=DIR[door]; 
    if ytop is None or ytop==0: X=F.p(x,0,z); ytop=ground(X[0],X[2])-F.y
    for y in range(y0-1,ytop+1):
        for a in(-1,0,1):
            for b in(-1,0,1):
                if (a or b) and not(a and b) : 
                    if y<ytop: F.set(x+a,y,z+b,shell)
        F.set(x,y,z,'bubble_column[drag=false]' if y<ytop else 'water')
    F.set(x,y0-1,z,'soul_sand')
    sd=DL[(DL.index(door)+1)%4]; px,pz=DIR[sd]
    for k in(0,1):
        F.set(x+dx,y0+k,z+dz,f'{wood}_wall_sign[facing={sd}]'); F.be(x+dx,y0+k,z+dz,dict(kind='sign',lines=['回到地面','踏進氣泡柱','',''] if k else ['','','',''],color='white',glow=True,hang=False))
        F.set(x+dx-px,y0+k,z+dz-pz,'polished_deepslate'); F.set(x+dx+px,y0+k,z+dz+pz,'polished_deepslate')
    F.set(x+dx,y0+2,z+dz,'polished_deepslate')
    for a in(-1,0,1):
        for b in(-1,0,1):
            if a or b: F.set(x+a,ytop,z+b,'stone_bricks'); clear(F,x+a,ytop+1,z+b,x+a,ytop+3,z+b)
    clear(F,x,ytop+1,z,x,ytop+3,z); F.set(x-1,ytop+1,z-1,'lantern')
def _amb(s,level=10,step=6,h=2,only=None):
    """invisible light blocks near the floor so dungeons stay moody but readable"""
    cells={}
    for (x,y,z),m in s.a.items():
        if (x,y-1,z) in s.a or (only and m not in only) or (x,y+h,z) not in s.a: continue
        k=(x//step,z//step,y//6); d=abs(x-(k[0]+.5)*step)+abs(z-(k[1]+.5)*step)
        if k not in cells or d<cells[k][0]: cells[k]=(d,x,y,z)
    for d,x,y,z in cells.values():
        if s.F.get(x,y+h,z)==0: s.F.set(x,y+h,z,f'light[level={level}]')
Dig.ambient=_amb
def glow_area(F,x0,y,z0,x1,z1,step=6,level=10):
    for x in range(x0+step//2,x1+1,step):
        for z in range(z0+step//2,z1+1,step):
            if F.get(x,y,z)==0: F.set(x,y,z,f'light[level={level}]')
def island(F,cx,y,cz,r,depth,top=None,sub=None,body=None,seed=0,sq=1.0):
    """floating island; top surface flat at y"""
    rr=random.Random(seed); ph=[rr.random()*6.28 for _ in range(4)]; top=top or 'grass_block'; sub=sub or 'dirt'; body=body or Mix('calcite',4,'diorite',3,'stone',2,'andesite',1); cells={}
    R=math.ceil(r*1.25)
    for x in range(-R,R+1):
        for z in range(-R,R+1):
            a=math.atan2(z,x); w=1+.10*math.sin(3*a+ph[0])+.06*math.sin(5*a+ph[1])+.03*math.sin(9*a+ph[2]); q=math.hypot(x,z*sq)/(r*w)
            if q<=1:
                n=math.sin(x*.45+ph[0])*math.cos(z*.4+ph[1])*2.2+math.sin(x*.21+z*.17+ph[2])*2.5; dp=max(2,round((1-q**1.7)*depth+n*(1-q)+1.5))
                for k in range(dp+1): F.set(cx+x,y-k,cz+z,top if k==0 else sub if k<3 and q<.93 else body)
                cells[(cx+x,cz+z)]=q
    return cells
def waterfall(F,x,ytop,z,ybot,d):
    """source at ytop inside the rim, falling column one block outside toward d"""
    dx,dz=DIR[d]; F.set(x,ytop,z,'water'); F.set(x+dx,ytop,z+dz,'water[level=1]')
    for y in range(ytop-1,ybot-1,-1): F.set(x+dx,y,z+dz,'water[level=8]')
# ---- war props --------------------------------------------------
def stone_bridge(F,L,w,rise,mat,wall='stone_brick_wall',slab='stone_brick_slab',arches=3,lampb='lantern',gap=None,bed=-16,deck=None):
    """arched bridge along local z from -L..L, half width w, F.y = bank ground level. gap=(z0,z1) collapsed section"""
    for z in range(-L,L+1):
        t=rise*(1-(z/L)**2); t=round(t*2)/2
        seg=(z+L)/(2*L)*arches; u=abs((seg%1)-.5)*2       # 0 mid-arch .. 1 pier
        under=-1+ (rise+1.5)*(1-u**2)**.5*1.0 if u<.96 else None
        for x in range(-w,w+1):
            if gap and gap[0]+ (x*x*7+z*3)%4<=z<=gap[1]-(x*5+z)%3: continue
            yt=math.ceil(t-.01); top=abs(t-yt)<.01
            y0=bed if under is None or abs(z)>L-2 else round(min(under,yt-2))
            for y in range(y0,yt): 
                i=F.get(x,y,z)
                F.set(x,y,z,mat)
            if abs(x)==w: F.set(x,yt,z,mat); F.set(x,yt+1,z,wall); (F.set(x,yt+2,z,lampb) if z%7==0 else None)
            else: F.set(x,yt,z,(deck or mat) if top else f'{slab}[type=bottom]'); clear(F,x,yt+1,z,x,yt+4,z)
def spikes(F,x0,x1,y,z,wood='spruce'):
    """row of crossed stakes along local x"""
    for x in range(x0,x1+1,2): F.set(x,y,z,f'stripped_{wood}_log[axis=z]'); F.set(x,y+1,z,f'{wood}_fence'); F.set(x,y,z+1,f'{wood}_fence'); F.set(x+1,y,z,f'stripped_{wood}_log[axis=x]') if x<x1 else None
def crater(x,z,r,depth=3,fire=True,mat=None):
    mat=mat or Mix('coarse_dirt',4,'gravel',3,'gray_concrete_powder',1,'blackstone',1)
    for a in range(-r,r+1):
        for b in range(-r,r+1):
            q=math.hypot(a,b)/r
            if q<=1:
                y=ground(x+a,z+b); k=round((1-q*q)*depth)
                for c in range(k): W.put(x+a,y-c,z+b,0)
                for c in(1,2,3): 
                    i=W.get(x+a,y+c,z+b); W.put(x+a,y+c,z+b,0) if i and not FULL[i] else None
                W.put(x+a,y-k,z+b,mat.pick(W.rng)); GND['H'][z+b+HALF,x+a+HALF]=y-k
    if fire: y=ground(x,z); W.put(x,y,z,B('magma_block')); 
def catapult(F,x,y,z,wood='spruce',broken=False):
    q=F.sub(x,y,z); 
    for a in(0,4): q.box(a,0,0,a,0,6,f'stripped_{wood}_log[axis=z]'); 
    for b in(0,3,6): q.box(1,0,b,3,0,b,f'{wood}_planks')
    for a in(0,4):
        for k in(1,2,3): q.set(a,k,3,f'{wood}_fence')
    q.box(1,3,3,3,3,3,f'stripped_{wood}_log[axis=x]')
    if not broken: 
        for k in range(0,6): q.set(2,2+k-(1 if k>3 else 0)*0,1+k-(0),f'{wood}_fence' if k<5 else f'{wood}_slab')
        q.set(2,8,6,'cobblestone')
    for a,b in((-1,0),(5,0),(-1,6),(5,6)): q.set(a,0,b,f'{wood}_trapdoor[facing={"west" if a<0 else "east"},open=true]')
    q.set(6,0,3,'cobblestone'); q.set(6,0,4,'cobblestone'); q.set(6,1,3,'cobblestone')
def ruin(F,w,d,h,mat,log='stripped_dark_oak_log',seed=0,floor=None,burn=False,door=True):
    r=random.Random(seed); found(F,0,0,w-1,d-1,mat); clear(F,0,1,0,w-1,h+3,d-1); F.box(0,0,0,w-1,0,d-1,floor or Mix('cobblestone',3,'gravel',2,'coarse_dirt',2)); ph=r.random()*6
    for x in range(w):
        for z in range(d):
            if x in(0,w-1) or z in(0,d-1):
                if door and z==d-1 and abs(x-(w-1)//2)<=1: continue
                t=h*(.55+.45*math.sin(x*.55+z*.4+ph))*(.75+r.random()*.4)
                for k in range(1,max(1,round(t))+1): F.set(x,k,z,mat if not(k in(2,3) and (x+z)%4==2) else 'air')
    for x in(0,w-1):
        for z in(0,d-1): 
            for k in range(1,r.randint(2,h+1)): F.set(x,k,z,f'{log}[axis=y]')
    for _ in range(w*d//9): F.set(r.randint(1,w-2),1,r.randint(1,d-2),r.choice(['cobblestone_slab','gravel','cobweb','cobblestone','stone_brick_stairs','air'])) if w>3 and d>3 else None
    if burn:
        for _ in range(3): F.set(r.randint(1,w-2),1,r.randint(1,d-2),'campfire')
        for _ in range(w*d//7): F.set(r.randint(0,w-1),0,r.randint(0,d-1),r.choice(['black_concrete_powder','coal_block','magma_block','gray_concrete_powder']))
    for _ in range(3):
        x,z=r.randint(0,w-1),r.randint(0,d-1); line(F,(x,h,z),(x+r.randint(-3,3),1,z+r.randint(-3,3)),log,0,axis=True)
def camp(x,z,color,n=4,rad=10,seed=0,wood='spruce'):
    r=random.Random(seed); fire(Fr(x,ground(x,z),z),0,1,0,wood); a0=r.random()*90
    for i in range(n):
        a=a0+i*360/n; X,Z=pol(x,z,a,rad); f=FR[face_to(X,Z,x,z)]; q=Fr(X,ground(X,Z),Z,f); found(q,-3,-4,3,3,'coarse_dirt',6,0); clear(q,-3,1,-4,3,5,3); tent(q,-3,1,-3,color,6,wood)
    for i in range(2): X,Z=pol(x,z,a0+45+i*180,5); pole(Fr(X,ground(X,Z),Z),0,1,0,color,5,f'{wood}_fence')
    X,Z=pol(x,z,a0+130,6); q=Fr(X,ground(X,Z),Z); [q.set(a,1,b,c) for a,b,c in((0,0,'barrel[facing=up]'),(1,0,'barrel[facing=up]'),(0,1,'hay_block'),(1,1,'grindstone[face=floor]'))]; q.set(0,2,0,'barrel[facing=up]')
def giant(F,h,mat,eye='sea_lantern',trim=None,weapon=None,beard=None,pose='stand'):
    """blocky colossus ~h tall, front south, feet on y=1, centred x"""
    s=h/20; B_=lambda x0,y0,z0,x1,y1,z1,m=mat:F.box(round(x0*s),1+round(y0*s),round(z0*s),round(x1*s),1+round(y1*s)-1,round(z1*s),m)
    for a in(-1,1): B_(a*1,0,-1.5,a*4,8,1.5); B_(a*1,0,-1.5,a*4.4,1.4,3)
    B_(-4.4,7.5,-2,4.4,15,2); B_(-5,11,-2.5,5,15,2.5)
    for a in(-1,1): B_(a*5.5,6 if not weapon else 8,-1.4,a*7.6,15,1.4); B_(a*5.2,13.4,-2,a*8,15.6,2)
    B_(-2.3,15.2,-2,2.3,20,2.3)
    for a in(-1,1): F.set(round(a*1.2*s),1+round(17.6*s),round(2.3*s),eye)
    if trim: B_(-4.5,7.5,-2.1,4.5,8.6,2.1,trim); B_(-2.6,18.6,-2.3,2.6,20.2,2.6,trim); 
    if beard: B_(-1.8,12.5,2.4,1.8,16.4,3,beard)
    if weapon=='axe': 
        F.box(round(6.6*s),1,round(2*s),round(6.6*s),1+round(17*s),round(2*s),'stripped_dark_oak_log[axis=y]'); F.box(round(4.6*s),1+round(13*s),round(2*s),round(8.8*s),1+round(16.5*s),round(2*s),'iron_block')
    if weapon=='hammer': F.box(0,1,round(3.4*s),0,1+round(9*s),round(3.4*s),'stripped_dark_oak_log[axis=y]'); F.box(-round(2.4*s),1,round(2.6*s),round(2.4*s),1+round(3*s),round(4.4*s),'iron_block')
def tombs(F,x0,z0,nx,nz,dx=3,dz=4,seed=0,mats=('cobblestone','stone_bricks','mossy_stone_bricks')):
    r=random.Random(seed)
    for i in range(nx):
        for j in range(nz):
            x,z=x0+i*dx,z0+j*dz; 
            if r.random()<.12: continue
            X=F.p(x,0,z); g_=ground(X[0],X[2])-F.y; m=r.choice(mats); F.set(x,g_+1,z,m if r.random()<.5 else f'{m[:-1] if m.endswith("bricks") else m}_wall'); F.set(x,g_+2,z,f'{m[:-1] if m.endswith("bricks") else m}_slab') if r.random()<.7 else None; F.set(x,g_,z+1,'podzol'); F.set(x,g_,z+2,'coarse_dirt'); 
            if r.random()<.25: F.set(x,g_+1,z+1,r.choice(['candle[candles=2,lit=true]','skeleton_skull','wither_rose','soul_lantern','potted_dead_bush']))

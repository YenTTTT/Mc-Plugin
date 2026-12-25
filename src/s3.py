"""Act 3 sites"""
from sitekit import *
import sitekit
from s1 import PATH,PAVE,SB,vines,bridge,platform,rhut,cwall,OLD,grass,spiral,gtree,ahome
from s2 import RUB,warground
BW=Mix('stripped_jungle_log[axis=y]',4,'jungle_planks',2,'bamboo_mosaic',2); THA=Mix('hay_block',5,'bamboo_block',2,'jungle_planks',1)
def stilt(F,r,y,door,rng,roofh=6):
    """hut on stilts, stairs toward `door`"""
    P_=F.sub(0,y,0)
    for a in range(0,360,60): x,z=pol(0,0,a+30,r); g_=-6; [F.set(x,k,z,'jungle_log[axis=y]') for k in range(-3,y+1)]
    disc(P_,0,0,0,r+1,'jungle_planks'); disc(P_,0,0,0,r+1.6,'stripped_jungle_log[axis=y]',r+.9); rhut(P_,r,BW,THA,4,door,'jungle_log','jungle',roofh,carpet='brown',bed='brown',win='brown_stained_glass_pane'); 
    for a in range(0,360,12):
        x,z=pol(0,0,a,r+1.6); dx,dz=DIR[door]
        if x*dx+z*dz<r-.5 or abs(x*dz+z*dx)>1.6: P_.set(x,1,z,'jungle_fence') if P_.get(x,1,z)==0 else None
    dx,dz=DIR[door]; q=r+2
    for i in range(y+1):
        for s_ in(-1,0,1):
            x,z=dx*(q+i)+dz*s_,dz*(q+i)+dx*s_
            if i<y+0: F.set(x,y-i,z,f'jungle_stairs[facing={OPP[door]}]'); F.set(x,y-i-1,z,'jungle_planks') if y-i-1>0 else None; clear(F,x,y-i+1,z,x,y-i+4,z)
    X=F.p(dx*(q+y+1),0,dz*(q+y+1)); DOORS.append((X[0],X[2]))
def totem(F,h=17,seed=0,small=False):
    r=random.Random(seed); cols=['red_terracotta','orange_terracotta','yellow_terracotta','cyan_terracotta','white_terracotta','brown_terracotta']
    if small:
        F.box(0,0,0,0,h,0,'stripped_jungle_log[axis=y]')
        for k in(1,4): F.box(-1,k,-1,1,k+1,1,cols[(seed+k)%6]); F.set(-1,k+1,1,'ochre_froglight'); F.set(1,k+1,1,'ochre_froglight'); F.set(0,k,2,'bone_block[axis=z]')
        F.set(0,h+1,0,'campfire'); return
    F.box(-1,0,-1,1,h,1,'stripped_jungle_log[axis=y]')
    for k in range(0,h-3,5):
        c=cols[(k//5+seed)%6]; F.box(-2,k+1,-2,2,k+4,2,c); F.box(-1,k+1,-1,1,k+4,1,'stripped_jungle_log[axis=y]')
        for s_ in(-1,1): F.set(s_,k+3,3,'ochre_froglight'); F.set(s_*2,k+4,3,'dark_oak_stairs[facing=north,half=top]')
        F.set(0,k+2,3,'bone_block[axis=z]'); F.box(-1,k+1,3,1,k+1,3,'black_terracotta'); 
        if k%10==0:
            for s_ in(-1,1):
                for q in range(3,8): F.box(s_*q,k+2+(q-3)//2,0,s_*q,k+4+(q-3)//2,0,cols[(q+seed)%6])
    F.set(0,h+1,0,'campfire')
def beast():
    cx,cz=-485,255; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(101); BP=Mix('podzol',3,'packed_mud',3,'coarse_dirt',2,'mossy_cobblestone',1)
    walk([(-452,215),(cx+10,cz-14)],2.2,BP); walk([(cx,cz+15),(-480,305)],2.2,BP); walk(ring(cx,cz,17,40),2,BP); paint(cx-14,cz-14,cx+14,cz+14,lambda x,z:math.hypot(x-cx,z-cz)<13,Mix('packed_mud',4,'coarse_dirt',2,'mud_bricks',2))
    totem(F,18,0); fire(F,0,1,9,'jungle'); fire(F,-9,1,0,'jungle'); fire(F,9,1,0,'jungle')
    for a in(0,60,120,180,240,300): x,z=pol(0,0,a+25,12.5); totem(F.sub(x,0,z,FR[face_to(x,z,0,0)]),6,a//60,True)
    for a,r,hh,d,rr_ in((35,36,4,'west',4),(80,37,5,'west',4),(135,36,4,'north',4),(225,38,5,'north',4),(330,38,5,'south',4),(300,40,4,'east',4)):
        x,z=pol(cx,cz,a,r); q=Fr(x,ground(x,z),z); clear(q,-6,1,-6,6,8,6); stilt(q,rr_,hh,d,rr)
    # chief's lodge (west)
    L=lot(cx-38,cz+2,17,23,'east'); w,d=17,23; found(L,0,0,w-1,d-1,'mossy_cobblestone'); clear(L,-1,1,-1,w,18,d+4); L.box(0,0,0,w-1,0,d-1,'mossy_cobblestone'); L.box(1,0,1,w-2,0,d-2,'jungle_planks'); L.walls(0,1,0,w-1,4,d-1,BW)
    for z in range(0,d,5):
        for x in(0,w-1): L.box(x,1,z,x,5,z,'jungle_log[axis=y]')
    for i in range(9):      # steep thatched roof with boat-like sag
        for z in range(-1,d+1):
            lift_=round(2.2*((z-(d-1)/2)/(d/2))**2); yy=5+round(i*1.15)+lift_
            for x in(i-1,w-i): L.set(x,yy,z,THA); L.set(x,yy-1,z,THA) if i else None
    for z in(0,d-1):
        for x in range(1,w-1):
            for k in range(5,16):
                if L.get(x,k,z)==0 and any(L.get(x,q,z) for q in range(k+1,18)): L.set(x,k,z,BW)
    L.box(6,1,d-1,10,5,d-1,'air'); 
    for s_ in(-1,1):        # tusk gate
        for k in range(9): L.set(8+s_*round(4.6-abs(k-3.5)*.25*(1 if k>3 else .6)-(k>6)*(k-6)),1+k,d+1,'bone_block[axis=y]')
    L.set(8,10,d+1,'bone_block[axis=x]'); L.set(8,9,d+1,'bone_block[axis=y]'); 
    for z in(5,11,17): L.set(8,7,z,'campfire') if False else None; L.set(4,5,z,'lantern') if False else None
    for z in range(4,d-3,6): L.set(8,0,z,'magma_block'); L.set(8,1,z,'campfire'); [L.set(8+a,1,z+b,'mud_brick_wall') for a,b in((-1,0),(1,0),(0,-1),(0,1))]
    L.box(5,1,1,11,1,2,'jungle_planks'); L.set(8,2,1,'jungle_stairs[facing=north]'); L.set(7,2,1,'bone_block'); L.set(9,2,1,'bone_block'); L.box(6,3,0,10,6,0,'brown_wool'); L.set(8,5,1,'lantern') if False else None
    for z in range(3,d-2,4): L.set(1,3,z,'wall_torch[facing=east]'); L.set(w-2,3,z,'wall_torch[facing=west]'); L.set(1,1,z+1,'barrel[facing=up]'); L.set(w-2,1,z+1,'hay_block')
    glow_area(L,1,4,1,15,21,5,14); L.pt('npc.beastchief',8,1,7,'south',label='獸裔酋長拉卡')
    # stepped shrine (south-west)
    S_=Fr(cx-30,y,cz+36) ; S_=Fr(cx+30,ground(cx+30,cz+30),cz+30); MS=Mix('mossy_stone_bricks',4,'stone_bricks',3,'mossy_cobblestone',3,'cracked_stone_bricks',1)
    for k in range(5): q=10-k*2; found(S_,-q,-q,q,q,MS,8,0) if k==0 else None; S_.box(-q,1+k*2,-q,q,2+k*2,q,MS)
    for k in range(10): S_.box(-2,1+k,11-k,2,1+k,11-k,'mossy_stone_brick_stairs[facing=north]'); clear(S_,-2,2+k,11-k,2,6+k,11-k); S_.set(-3,2+k,11-k,'mossy_stone_brick_wall') if k%3==0 else None; S_.set(3,2+k,11-k,'mossy_stone_brick_wall') if k%3==0 else None
    for a in(-2,2):
        for b in(-2,2): S_.box(a,11,b,a,13,b,'chiseled_stone_bricks')
    S_.box(-2,14,-2,2,14,2,'mossy_stone_brick_slab'); S_.set(0,11,0,'campfire'); 
    for (a,b) in((-10,-10),(10,-10),(-10,10),(10,10)): S_.set(a,3,b,'lantern')
    for a,b in((20,-10),(-14,28)):   # drying racks
        q=Fr(cx+a,ground(cx+a,cz+b),cz+b); [q.box(k,1,0,k,3,0,'jungle_fence') for k in(0,5)]; q.box(0,4,0,5,4,0,'stripped_jungle_log[axis=x]'); [q.box(k,2,0,k,3,0,'brown_wool' if k%2 else 'white_wool') for k in range(1,5)]
    link_doors(ring(cx,cz,17,40),1.2,BP,40); jb=TR.bank(TR.jungle,4,120,big=True)+TR.bank(TR.bush,3,121)
    for a,r in((10,44),(60,50),(105,50),(160,48),(200,46),(255,52),(285,24),(345,30),(310,54)):
        x,z=pol(cx,cz,a,r); g_=ground(x,z); TR.stamp(W.A,None,x,g_+1,z,rr.choice(jb)) if W.get(x,g_+1,z)==0 and W.get(x,g_+7,z)==0 else None
    for a in range(0,360,40): x,z=pol(cx,cz,a,21); g_=ground(x,z); lamp(Fr(x,g_,z),0,1,0,'jungle_fence','lantern',2) if W.get(x,g_+1,z)==0 else None
    grass(cx,cz,52,['short_grass','fern','moss_carpet','fern'],.22); F.pt('town.beast',28,1,-36,'west')
# ------------------------------------------------ orcs
OR=Mix('red_sandstone',5,'smooth_red_sandstone',2,'cut_red_sandstone',1,'terracotta',2); ORS=S(base=OR,wall=Mix('packed_mud',3,'terracotta',3),post='acacia_log',beam='acacia_log',roof='acacia',trim='dark_oak',door='acacia',shut=None,wood='acacia',chim='bricks',carpet='orange',bed='orange',win='iron_bars')
def orc():
    cx,cz=-290,455; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(111); OP=Mix('packed_mud',4,'coarse_dirt',3,'red_sandstone',2,'granite',1)
    walk([(-340,420),(cx-20,cz-8),(cx,cz)],2.6,OP); walk([(cx,cz),(cx+24,cz+6),(-228,470)],2.6,OP); walk([(cx,cz),(cx,cz+16)],2.2,OP); walk([(cx,cz-2),(cx+2,cz-26)],2.2,OP); paint(cx-12,cz-12,cx+12,cz+12,lambda x,z:math.hypot(x-cx,z-cz)<11,OP)
    g1,g2=math.degrees(math.atan2(-50,35))%360,math.degrees(math.atan2(62,-15))%360
    ringwall(F,60,4,OR,gates=((g1,6),(g2,6)),w=3); ringwall(F,60,9,Mix('acacia_log',4,'stripped_acacia_log',3,'dark_oak_log',1),gates=((g1,6),(g2,6)),jag=True)
    for a in range(0,360,9):
        if min(abs((a-g+180)%360-180) for g in(g1,g2))>9:
            x,z=pol(cx,cz,a,61.5); g_=ground(x,z); line(Fr(0,0,0),(x,g_+3,z),(x+round(4*math.sin(math.radians(a))),g_+8,z-round(4*math.cos(math.radians(a)))),'dark_oak_fence',0)
    for g in(g1,g2):
        for s_ in(-1,1):
            x,z=pol(cx,cz,g+s_*8.6,59); t=Fr(x,ground(x,z),z); tower(t,3,14,OR,None,0,'acacia_planks','iron_bars',face_to(x,z,cx,cz),wood='acacia'); pole(t,0,17,0,'orange' if s_<0 else 'red',3,'dark_oak_fence') if False else None; t.set(0,15,0,'campfire')
        x0,z0=pol(cx,cz,g+6,59); x1,z1=pol(cx,cz,g-6,59); gy=ground(*pol(cx,cz,g,59)); n=24
        for i in range(n+1):    # bone arch
            t=i/n; x,z=x0+(x1-x0)*t,z0+(z1-z0)*t; line(Fr(0,0,0),(x,gy+3+9*math.sin(math.pi*t),z),(x,gy+3+9*math.sin(math.pi*t),z),'bone_block[axis=y]',.6)
    # war hall (north)
    H=lot(cx+2,cz-38,21,17,'south'); w,d=21,17; found(H,0,0,w-1,d-1,OR); clear(H,-1,1,-1,w,18,d+3); H.box(0,0,0,w-1,0,d-1,OR); H.box(1,0,1,w-2,0,d-2,'acacia_planks'); H.walls(0,1,0,w-1,7,d-1,OR); 
    for x in range(0,w,5):
        for z in(0,d-1): H.box(x,1,z,x,9,z,'dark_oak_log[axis=y]'); H.set(x,10,z,'dark_oak_fence'); H.set(x,11,z,'dark_oak_fence')
    for z in range(4,d-1,4):
        for x in(0,w-1): H.box(x,1,z,x,9,z,'dark_oak_log[axis=y]'); H.set(x,10,z,'dark_oak_fence')
    H.box(1,8,1,w-2,8,d-2,'dark_oak_planks'); H.box(5,8,5,w-6,8,d-6,'air'); hip(H,2,2,w-3,d-3,9,'acacia',1); H.box(8,1,d-1,12,5,d-1,'air'); 
    for s_ in(-1,1): H.box(10+s_*3,1,d,10+s_*3,6,d,'bone_block[axis=y]'); H.set(10+s_*2,7,d,'bone_block[axis=x]'); H.set(10+s_,7,d,'bone_block[axis=x]'); H.banner(10+s_*5,5,d,'orange',(),wall='south')
    H.set(10,8,d,'bone_block[axis=y]'); H.set(10,7,d,'skeleton_skull') if False else None
    H.box(6,1,1,14,1,3,OR); H.box(9,2,1,11,2,1,'bone_block[axis=x]'); H.set(10,3,1,'acacia_stairs[facing=north]') if False else H.set(10,2,2,'acacia_stairs[facing=north]'); H.box(8,2,1,8,5,1,'bone_block[axis=y]'); H.box(12,2,1,12,5,1,'bone_block[axis=y]'); H.box(9,3,0,11,6,0,'orange_wool')
    H.box(9,0,8,11,0,10,'magma_block'); H.box(10,1,9,10,1,9,'campfire'); [H.set(a,1,b,'red_sandstone_wall') for a in(8,12) for b in(7,11)]
    for z in(5,9,13):
        for x in(3,17): H.set(x,1,z,'acacia_fence'); H.set(x,2,z,'acacia_pressure_plate'); H.set(x,1,z+1,'acacia_stairs[facing=south]'); H.set(x,1,z-1,'acacia_stairs[facing=north]'); H.set(1 if x<10 else w-2,4,z,'wall_torch[facing=%s]'%('east' if x<10 else 'west'))
    glow_area(H,2,4,2,18,14,5,14); H.pt('npc.warchief',10,1,5,'south',label='大酋長葛洛克')
    # arena (south)
    A_=Fr(cx-4,y,cz+34); R=15
    for x in range(-25,26):
        for z in range(-25,26):
            q=math.hypot(x,z)
            if q<=R+.3:
                for k in range(0,16): A_.set(x,-5+k,z,'air')
                A_.set(x,-6,z,Mix('red_sand',5,'orange_terracotta',1,'smooth_red_sandstone',1)); A_.set(x,-7,z,'red_sandstone')
            elif q<=R+1.3: A_.box(x,-6,z,x,1,z,OR); A_.set(x,2,z,'dark_oak_fence'); clear(A_,x,3,z,x,14,z)
            elif q<=24.3:
                t=min(5,int((q-R-1.3)/1.9)); found(A_,x,z,x,z,OR,8,0); A_.box(x,0,z,x,t,z,OR); clear(A_,x,t+1,z,x,14,z); A_.set(x,t+1,z,'red_sandstone_stairs[facing=%s]'%face_to(x,z,0,0) if False else 'cut_red_sandstone_slab') if int((q-R-1.3)/.95)%2 else None
                if q>23.4: A_.box(x,t+1,z,x,t+2,z,OR); (A_.set(x,t+3,z,OR) if (x+z)%2 else None)
    A_.box(-2,-5,-14,2,-1,-27,'air'); 
    for i in range(6): A_.box(-2,-5+i,-18-i,2,-5+i,-18-i,'red_sandstone_stairs[facing=north]'); A_.box(-2,-6,-18-i,2,-6+i,-18-i,OR); clear(A_,-2,-4+i,-18-i,2,2+i if i<3 else 4,-18-i)
    for z in range(-27,-15):
        for x in(-3,3): A_.box(x,-6,z,x,4,z,OR)
        A_.box(-2,-6,z,2,-6,z,OR) if z>-19 else None
    A_.box(-3,0,-17,3,3,-16,OR); A_.box(-2,-1,-16,2,-1,-16,'iron_bars'); A_.box(-2,1,-28,2,4,-23,'air')
    for s_ in(-1,1): 
        A_.box(s_*15 if False else s_*14,-5,0,s_*16,-2,0,'air'); A_.box(s_*15,-5,-1,s_*15,-2,1,'iron_bars'); A_.box(s_*16,-5,-1,s_*18,-2,1,'air'); A_.box(s_*19,-6,-2,s_*19,-1,2,OR); A_.box(s_*16,-6,-1,s_*18,-6,1,OR); A_.box(s_*16,-5,-2,s_*18,-1,-2,OR); A_.box(s_*16,-5,2,s_*18,-1,2,OR); A_.box(s_*16,-1,-1,s_*18,-1,1,OR)
    for a in range(0,360,45): x,z=pol(0,0,a+22,14); A_.box(x,-5,z,x,-2,z,'dark_oak_log[axis=y]'); A_.set(x,-1,z,'campfire'); x,z=pol(0,0,a+22,23); pole(A_,x,5,z,('orange','red','black','brown')[a//45%4],5,'dark_oak_fence')
    for a,b in((-6,4),(7,-3),(3,9),(-8,-7)): A_.set(a,-5,b,rr.choice(['bone_block[axis=x]','skeleton_skull','red_sandstone_slab','cobweb']))
    A_.pt('dungeon.arena',0,1,-30,'south'); A_.pt('boss.arena',0,-5,4,'north'); A_.pt('arena.arena',0,-5,-10,'south'); A_.pt('npc.announcer',5,1,-28,'north',label='鬥技場主持人嘎嘎')
    for a,b in((-9,0),(9,0),(-7,8),(7,8),(0,11),(-10,5)): A_.mob('arena',a,-5,b)
    # huts and tents
    for a,r,t in((60,38,'h'),(85,42,'t'),(110,36,'h'),(130,44,'t'),(255,36,'h'),(275,44,'t'),(235,44,'h'),(330,44,'t'),(35,46,'h'),(210,48,'t')):
        x,z=pol(cx,cz,a,r); g_=ground(x,z); d=face_to(x,z,cx,cz); q=Fr(x,g_,z)
        if any(W.get(x+i,g_+1,z+j) for i in(-5,0,5) for j in(-5,0,5)): continue
        if t=='h': found(q,-5,-5,5,5,OR,8,0); rhut(q,4,Mix('packed_mud',3,'terracotta',2,'red_sandstone',2),Mix('acacia_planks',2,'stripped_acacia_wood',2,'dark_oak_planks',1),4,d,'dark_oak_log','acacia',7,carpet='orange',bed='orange',win='iron_bars')
        else: q=Fr(x,g_,z,FR[d]); found(q,-4,-4,4,4,'coarse_dirt',8,0); tent(q,-4,1,-4,rr.choice(['brown','orange','red']),8,'acacia',w=4)
    s=lot(cx+24,cz-20,11,8,'west'); house(s,11,8,ORS,1,'smith',roof='flat'); cart(F,12,1,-12,'acacia','bone_block'); link_doors([(cx-20,cz-8),(cx,cz),(cx+24,cz+6)],1.2,OP,40)
    for a in range(0,360,45): x,z=pol(cx,cz,a+10,14); g_=ground(x,z); q=Fr(x,g_,z); (q.box(0,1,0,0,2,0,'red_sandstone_wall'),q.set(0,3,0,'campfire')) if W.get(x,g_+1,z)==0 else None
    F.pt('town.orc',-46,1,-28,'east')
# ------------------------------------------------ dragonkin
DB=Mix('polished_blackstone_bricks',5,'cracked_polished_blackstone_bricks',2,'polished_blackstone',2,'smooth_basalt',1)
def pagoda(F,w,d,tiers,rng,kind='home',wall='red_nether_bricks'):
    """stacked house with flared eaves; door south; origin NW corner"""
    found(F,-1,-1,w,d,DB); F.box(-1,0,-1,w,0,d,DB); clear(F,-2,1,-2,w+1,tiers*6+6,d+1); y=0; x0,z0,x1,z1=0,0,w-1,d-1
    for t in range(tiers):
        F.box(x0,y,z0,x1,y,z1,'dark_oak_planks') if t else F.box(1,0,1,w-2,0,d-2,'dark_oak_planks'); F.walls(x0,y+1,z0,x1,y+4,z1,wall); 
        for x in(x0,x1,(x0+x1)//2-2,(x0+x1)//2+2):
            for z in(z0,z1): F.box(x,y+1,z,x,y+4,z,'polished_basalt[axis=y]')
        for z in range(z0+3,z1-1,3):
            for x in(x0,x1): F.box(x,y+2,z,x,y+3,z,'orange_stained_glass_pane')
        mx=(x0+x1)//2
        for x in(mx-1,mx,mx+1): F.box(x,y+2,z0,x,y+3,z0,'orange_stained_glass_pane'); (F.box(x,y+2,z1,x,y+3,z1,'orange_stained_glass_pane') if t or x!=mx else None)
        if t==0: F.set(mx,1,z1,'air'); F.door(mx,1,z1,'north','dark_oak'); F.set(mx,3,z1,wall); X=F.p(mx,0,z1+2); DOORS.append((X[0],X[2]))
        o=2; yy=y+5                                # flared eave
        for i in range(3):
            a,b,c,e=x0-o+i,x1+o-i,z0-o+i,z1+o-i
            for x in range(a,b+1): F.set(x,yy+i,c,'deepslate_tile_stairs[facing=south]'); F.set(x,yy+i,e,'deepslate_tile_stairs[facing=north]')
            for z in range(c+1,e): F.set(a,yy+i,z,'deepslate_tile_stairs[facing=east]'); F.set(b,yy+i,z,'deepslate_tile_stairs[facing=west]')
        for a in(x0-o,x1+o):
            for c in(z0-o,z1+o): F.set(a,yy+1,c,'waxed_cut_copper_slab'); F.set(a,yy-1,c,'lantern[hanging=true]')
        F.box(x0,yy,z0,x1,yy,z1,'dark_oak_planks'); F.box(x0+1,yy+1,z0+1,x1-1,yy+2,z1-1,'dark_oak_planks'); F.set(mx,y+4,(z0+z1)//2,'lantern[hanging=true]')
        if t+1<tiers:
            for k in range(y+1,yy+4): F.set(x1-1,k,z0+1,'ladder[facing=south]')
        y=yy+2; x0+=1;z0+=1;x1-=1;z1-=1
    hip(F,x0+0,z0+0,x1,z1,y+1,'deepslate_tile',0); F.set((x0+x1)//2,y+1+(min(x1-x0,z1-z0))//2+1,(z0+z1)//2,'gold_block'); 
    F.bed(1,1,2,'north','red'); F.chest(2,1,1,'south'); F.set(w-2,1,d-2,'blast_furnace[facing=west,lit=true]'); F.set(1,1,d-2,'bookshelf'); F.set(w//2,1,2,'red_carpet'); F.set(w//2,1,3,'red_carpet')
def dragon_statue(F,sc,mat,wing,eye='shroomlight'):
    """perched dragon facing south (+z). F origin between the feet"""
    pts=[(0,0,-26),(3,1,-20),(1,3,-13),(0,6,-7),(0,10,-2),(0,15,1),(0,21,0),(0,26,3),(0,28,8)]; rad=[.6,1,1.7,2.8,3.8,3.6,2.4,1.9,2.2]
    for i in range(len(pts)-1):
        for k in range(12):
            t=k/12; p=[(pts[i][j]+(pts[i+1][j]-pts[i][j])*t)*sc for j in range(3)]; r=(rad[i]+(rad[i+1]-rad[i])*t)*sc; ell(F,p[0],p[1]+1,p[2],r,r,r,mat)
    hx,hy,hz=0,28*sc+1,10*sc; ell(F,0,hy,hz,2.4*sc,2*sc,3.4*sc,mat); ell(F,0,hy-.6*sc,hz+4*sc,1.5*sc,1.1*sc,2.6*sc,mat); ell(F,0,hy-2.4*sc,hz+3*sc,1.2*sc,.6*sc,2.4*sc,mat)
    for s_ in(-1,1):
        F.set(round(s_*1.9*sc),round(hy+.9*sc),round(hz+1.4*sc),eye); line(F,(s_*1.4*sc,hy+1.4*sc,hz-1*sc),(s_*2.6*sc,hy+4.6*sc,hz-6*sc),'bone_block',.5*sc)
        for a,b in(((s_*2.5*sc,8*sc,0),(s_*4.4*sc,4*sc,3*sc)),((s_*4.4*sc,4*sc,3*sc),(s_*3.6*sc,0,2*sc)),((s_*3.6*sc,0,2*sc),(s_*3.6*sc,0,6*sc))): line(F,(a[0],a[1]+1,a[2]),(b[0],b[1]+1,b[2]),mat,1.3*sc)
        S0=(s_*2.4*sc,18*sc+1,-1*sc); E=(s_*11*sc,27*sc+1,-4*sc); tips=[(s_*27*sc,30*sc+1,-5*sc),(s_*25*sc,20*sc+1,-8*sc),(s_*19*sc,12*sc+1,-9*sc),(s_*10*sc,8*sc+1,-8*sc)]
        line(F,S0,E,mat,1.1*sc)
        for a,b in zip(tips,tips[1:]):        # membrane triangles
            n=int(34*sc)
            for i in range(n+1):
                for j in range(n+1-i):
                    u,v_=i/n,j/n; q=1-u-v_; F.set(*[round(E[k]*q+a[k]*u+b[k]*v_) for k in range(3)],wing)
        n=int(30*sc)
        for i in range(n+1):
            for j in range(n+1-i): u,v_=i/n,j/n; q=1-u-v_; F.set(*[round(E[k]*q+tips[3][k]*u+S0[k]*v_) for k in range(3)],wing)
        for t in tips[:3]: line(F,E,t,mat,.6*sc)
    for i in range(3,8):
        p=pts[i]; F.set(0,round(p[1]*sc+1+rad[i]*sc+.6),round(p[2]*sc-rad[i]*sc*.6),'polished_blackstone_wall')
def volcano():
    vx,vz=78,628; H=GND['H']; rr=random.Random(5)
    for a0 in(330,15,255,190,100):      # lava streams
        a=a0; r=20
        while r<96:
            x,z=pol(vx,vz,a,r); g_=ground(x,z)
            if g_<63: break
            for i in(-2,-1,0,1,2):
                for j in(-2,-1,0,1,2):
                    q=math.hypot(i,j); X,Z=x+i,z+j; gg=ground(X,Z)
                    if q<1.5: W.put(X,gg,Z,B('lava')); W.put(X,gg-1,Z,B('magma_block')); W.put(X,gg+1,Z,0)
                    elif q<2.4 and NAME[W.get(X,gg,Z)]!='lava': W.put(X,gg,Z,B(rr.choice(['magma_block','blackstone','basalt'])))
            r+=1; a+=rr.uniform(-1.6,1.6)*30/max(r,20)
    # sealed lava pool in the crater
    for x in range(vx-26,vx+27):
        for z in range(vz-26,vz+27):
            if math.hypot(x-vx,z-vz)<24 and ground(x,z)<101:
                for k in range(ground(x,z)+1,102): W.put(x,k,z,B('lava'))
def dragon():
    cx,cz=-40,540; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(121); DP=Mix('polished_blackstone_bricks',3,'smooth_basalt',3,'gravel',2,'cracked_polished_blackstone_bricks',1)
    volcano(); walk([(-90,545),(cx-12,cz)],2.6,DP); walk([(cx+4,cz-13),(-10,500)],2.6,DP); walk(ring(cx,cz,33,60),1.8,DP); walk([(cx+12,cz+4),(cx+33,cz+10)],2,DP); walk([(cx,cz+12),(cx,cz+33)],1.8,DP); paint(cx-15,cz-15,cx+15,cz+15,lambda x,z:math.hypot(x-cx,z-cz)<=13.5,Mix('polished_blackstone_bricks',4,'polished_basalt[axis=y]',2,'gilded_blackstone',.3))
    disc(F,0,0,0,7,'lava'); disc(F,0,-1,0,8,'blackstone'); disc(F,0,0,0,8,'polished_blackstone_bricks',7); disc(F,0,1,0,8,'polished_blackstone_brick_wall',7.4)
    for k in range(9): disc(F,0,k,0,4.2-k*.25,DB)
    dragon_statue(F.sub(0,8,-1),.62,Mix('red_nether_bricks',4,'nether_bricks',2,'red_terracotta',1.5),Mix('red_wool',3,'red_concrete',2,'orange_terracotta',.6))
    for a in range(0,360,45): x,z=pol(0,0,a+22,11.5); F.box(x,1,z,x,3,z,'polished_basalt[axis=y]'); F.set(x,4,z,'campfire')
    for a,r,w,d,t,wl in((20,42,9,9,2,'red_nether_bricks'),(55,40,9,9,1,'red_terracotta'),(130,40,9,9,2,'red_nether_bricks'),(160,42,11,9,2,'red_terracotta'),(215,41,9,9,2,'red_nether_bricks'),(250,42,9,9,1,'red_terracotta'),(310,41,9,9,2,'red_terracotta'),(340,43,9,9,1,'red_nether_bricks')):
        x,z=pol(cx,cz,a,r); q=lot(x,z,w,d,face_to(x,z,cx,cz)); DOORS.pop(); pagoda(q,w,d,t,rr,wall=wl)
    # elder temple (west)
    q=lot(cx-40,cz-6,15,13,'east'); DOORS.pop(); pagoda(q,15,13,3,rr); q.box(5,1,1,9,1,2,'gilded_blackstone'); q.set(7,2,1,'dragon_head[rotation=8]') if False else q.set(7,2,1,'blackstone_stairs[facing=north]'); q.pt('npc.dragonelder',7,1,5,'south',label='龍裔長老薩爾'); glow_area(q,1,3,1,13,11,5,15)
    link_doors(ring(cx,cz,33,60)+ring(cx,cz,14,20),1.2,DP,24)
    # climb to the crater rim
    pts=[(cx+33,cz+12)]; 
    for i in range(1,50): 
        t=i/49; a=math.radians(300-170*t) ; r=74-46*t; pts.append((78+r*math.sin(a),628-r*math.cos(a)))
    prev=None
    for (ax_,az),(bx,bz) in zip(pts,pts[1:]):
        n=int(math.hypot(bx-ax_,bz-az))+1
        for i in range(n):
            x,z=round(ax_+(bx-ax_)*i/n),round(az+(bz-az)*i/n); g_=ground(x,z); h=g_ if prev is None else max(min(g_,prev+.5),prev-.5); prev=h; hh=math.ceil(h)
            for a in(-1,0,1):
                for b in(-1,0,1): X,Z=x+a,z+b; W.put(X,hh,Z,B('polished_blackstone_bricks' if abs(h-hh)<.01 else 'polished_blackstone_brick_slab')); W.put(X,hh-1,Z,B('smooth_basalt')); W.put(X,hh-2,Z,B('blackstone')); [W.put(X,hh+k,Z,0) for k in(1,2,3)]
    for a in range(0,360,30): x,z=pol(cx,cz,a,27); g_=ground(x,z); (Fr(x,g_,z).box(0,1,0,0,2,0,'polished_blackstone_brick_wall'),Fr(x,g_,z).set(0,3,0,'lantern')) if W.get(x,g_+1,z)==0 else None
    F.pt('town.dragon',-44,1,12,'east')
# ------------------------------------------------ dragon-bone forge
def forge():
    cx,cz=15,345; y=ground(cx,cz); F=Fr(cx,y,cz); rr=random.Random(131); BO=Mix('bone_block[axis=y]',6,'smooth_quartz',1,'calcite',2,'white_terracotta',1)
    paint(cx-44,cz-44,cx+44,cz+44,lambda x,z:math.hypot(x-cx,z-cz)<36+4*math.sin(x*.3)+3*math.cos(z*.37),Mix('gravel',3,'gray_concrete_powder',2,'tuff',3,'coarse_dirt',2,'blackstone',1)); walk([(15,396),(cx,cz+38)],2.4,Mix('packed_mud',2,'gravel',3,'blackstone',1)); walk([(cx+8,cz+36),(62,362)],2.2,Mix('packed_mud',2,'gravel',3,'blackstone',1))
    sp=[(0,9,18),(1,13,8),(1,15,-4),(0,14,-16),(-3,11,-27),(-9,7,-36),(-18,3,-41),(-27,1,-41)]      # spine from neck to tail
    for a,b in zip(sp,sp[1:]): line(F,a,b,BO,1.6)
    for a,b in zip(sp,sp[1:]):
        for k in range(2): p=[a[i]+(b[i]-a[i])*(k+.5)/2 for i in range(3)]; line(F,p,(p[0],p[1]+3.4,p[2]-1),BO,.6)
    for i,z in enumerate(range(10,-25,-5)):         # ribs
        top=13.5-abs(z+4)*.07; R=13-abs(z+6)*.28
        for s_ in(-1,1):
            for k in range(22):
                t=k/21; a=t*2.35; line(F,(s_*R*math.sin(a),top-(1-math.cos(a))*(top+1)/1.7,z-2*t),(s_*R*math.sin(a),top-(1-math.cos(a))*(top+1)/1.7,z-2*t),BO,1)
    ell(F,0,9,27,6.5,5,8,BO); ell(F,0,8,27,5,3.6,7,'air'); ell(F,0,6.8,35,4.6,2.6,7,BO); ell(F,0,5,33,5,2.4,10,'air')       # skull
    for s_ in(-1,1): ell(F,s_*4.6,10.5,30,1.9,1.9,2.2,'air'); F.set(s_*3,10,29,'shroomlight'); line(F,(s_*4,13,23),(s_*9,18,12),BO,1.1); [F.box(s_*k,3+ (k%2),40-abs(k),s_*k,5,40-abs(k),BO) for k in(1,3)]; line(F,(s_*5,5,24),(s_*5,1,38),BO,1.2); line(F,(s_*5,1,38),(s_*2,1,43),BO,1.1); [F.set(s_*5,3,z,'bone_block[axis=y]') for z in(30,34,37)]
    clear(F,-3,1,22,3,5,42)
    # forge pit seen between the ribs
    for x in range(-9,10):
        for z in range(-20,9):
            q=math.hypot(x/8.5,(z+6)/13)
            if q<1: 
                for k in range(0,-5,-1): F.set(x,k,z,'air')
                F.set(x,-5,z,'lava'); F.set(x,-6,z,'blackstone')
            elif q<1.22: F.set(x,0,z,'polished_blackstone_bricks'); F.set(x,1,z,'polished_blackstone_brick_wall') if q>1.08 and (x+z)%2==0 else None
    for (x,z) in((-16,12),(17,10),(-18,-12),(18,-14)): q=F.sub(x,0,z); g_=0; disc(q,0,1,0,3,'deepslate_bricks'); cyl(q,0,2,9,0,2.2,Mix('bricks',3,'deepslate_bricks',3,'blackstone',2),1.2); q.set(0,10,0,'campfire'); q.set(0,9,0,'hay_block'); q.set(0,2,3,'blast_furnace[facing=south,lit=true]')
    for (x,z) in((-13,20),(13,21),(22,0),(-22,2)): F.set(x,1,z,'anvil[facing=west]'); F.set(x+1,1,z,'smithing_table'); F.set(x+2,1,z,'lava_cauldron')
    # dungeon
    D=Dig(F); w1=Mix('polished_blackstone_bricks',5,'cracked_polished_blackstone_bricks',2,'blackstone',2,'basalt',1); f1=Mix('polished_blackstone',3,'polished_blackstone_bricks',3,'smooth_basalt',2); D.mat('f',w1,f1); D.mat('n',Mix('red_nether_bricks',3,'nether_bricks',4,'polished_blackstone_bricks',3),f1,Mix('nether_bricks',3,'blackstone',3)); D.mat('b',Mix('nether_bricks',4,'polished_blackstone_bricks',3,'magma_block',.4,'basalt',2),Mix('polished_blackstone',4,'smooth_basalt',3,'gilded_blackstone',.3))
    e=D.stair(0,0,22,'north',20,2,'f','polished_blackstone_brick',5); v=e[1]          # ends z=2
    D.tube([(0,v,2),(0,v,-2)],2.2,5,'f'); D.hall(-14,v,-24,14,-3,9,'f'); D.tube([(14,v,-14),(24,v,-14)],2,5,'f'); D.hall(24,v,-28,44,2,9,'n'); D.tube([(34,v,2),(34,v,10),(26,v-6,20),(16,v-9,26)],2.4,5,'f'); D.cave(-6,v-9,28,22,20,20,'b',.04,seed=7); D.build(skip_top=0)
    for x in(-9,9): F.box(x,v-1,-22,x+1 if x>0 else x-1,v-1,-5,'lava'); F.box(x,v-2,-22,x+1 if x>0 else x-1,v-2,-5,'blackstone')
    for z in range(-21,-4,5):
        for s_ in(-1,1): F.box(s_*6,v,z,s_*6,v+8,z,'polished_basalt[axis=y]'); F.set(s_*5,v+4,z,'wall_torch[facing=%s]'%('west' if s_>0 else 'east'))
    for x in(-3,0,3): F.set(x,v,-21,'blast_furnace[facing=south,lit=true]'); F.box(x,v+1,-22,x,v+7,-22,'bricks') if False else None; F.set(x,v,-15,'anvil[facing=east]')
    for z in(-24,-16,-8): F.box(28,v,z,40,v,z,'polished_blackstone_slab[type=top]'); [F.set(a,v+1,z,rr.choice(['gold_block','raw_gold_block','iron_block','air','waxed_cut_copper'])) for a in range(28,41,2)]
    for a in range(0,360,30): x,z=pol(34,-3,a,2.4); F.set(x,v,z,'gold_block') if False else None
    F.lectern(34,v,-26,'south','鑄冠日誌・第七日',['龍焰第七日，金水仍然不肯凝固。\n\n有人說，還缺一個願意。','他們沒有一個是願意的。\n\n我們把門關上，繼續燒。','王冠成了。\n十二位王鼓掌。\n\n我聽見金子裡有人在哭。'])
    bx,bz,by=-6,28,v-9
    for a in range(0,360,40): x,z=pol(bx,bz,a,18.5); F.box(x-1,by,z,x+1,by+12,z,'basalt[axis=y]'); F.set(x,by+13,z,'magma_block')
    for x in range(bx-22,bx+23):
        for z in range(bz-20,bz+21):
            q=math.hypot((x-bx)/22,(z-bz)/20)*21
            if (x,by,z) in D.a and 15.8<q<18.4 and not(x>bx+10 and abs(z-bz)<6): F.set(x,by-1,z,'lava'); F.set(x,by-2,z,'blackstone')
    q=F.sub(bx,by,bz)                                       # hanging crucible
    for k in range(6): disc(q,0,10+k,0,3+k*.35,Mix('waxed_weathered_copper',2,'iron_block',1,'polished_deepslate',2),(2+k*.35) if k else -1)
    disc(q,0,14,0,3.2,'lava'); 
    for a in(0,90,180,270):
        x,z=pol(0,0,a,4.6)
        for k in range(16,24):
            if (bx+x,by+k,bz+z) in D.a: q.set(x,k,z,'chain')
    D.lights(8,'lantern[hanging=true]',chain=2,minh=5); D.ambient(13,5); D.ambient(13,7,7,('b','n')); lift(F,D,bx-18,bz+4,by,None,'east',shell='glass')
    F.chest(42,v,-27,'west',table='chests/nether_bridge'); F.chest(bx,by,bz+17,'north',table='chests/bastion_treasure') if False else F.chest(bx,by,bz+15,'north',table='chests/ruined_portal')
    F.pt('dungeon.forge',0,1,40,'north'); F.pt('boss.forge',bx,by,bz,'east'); F.pt('arena.forge',bx+14,by,bz-2,'west')
    for x,z in((-3,-9),(4,-10),(0,-18),(-4,-12),(12,-20)): F.mob('forge',x,v,z)
    for x,z in((30,-12),(38,-12),(34,-20),(34,-4)): F.mob('forge',x,v,z)
    F.sign(6,1,42,['龍骨鍛場','','這頭龍死時','火還沒熄。'],'dark_oak',0,glow=True,color='orange')
# ------------------------------------------------ demons
NB=Mix('nether_bricks',6,'cracked_nether_bricks',2,'red_nether_bricks',1.5,'polished_blackstone_bricks',1.5); DMS=S(base=Mix('blackstone',3,'polished_blackstone_bricks',3),wall=Mix('red_nether_bricks',3,'nether_bricks',3),post='stripped_crimson_stem',beam='stripped_crimson_stem',roof='nether_brick',trim='crimson',door='crimson',shut=None,wood='crimson',light='soul_lantern',chim='nether_bricks',carpet='red',bed='red',win='red_stained_glass_pane')
def demon():
    cx,cz=285,465; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(141); DP=Mix('polished_blackstone_bricks',4,'blackstone',2,'cracked_polished_blackstone_bricks',2,'crimson_nylium',.6)
    for x in range(-43,44):
        for z in range(-43,44):
            q=math.hypot(x,z)*(1+.03*math.sin(6*math.atan2(z,x)))
            if 27<q<41:
                for k in range(0,-5,-1): F.set(x,k,z,'air')
                for k in(1,2,3): 
                    if F.get(x,k,z): F.set(x,k,z,'air')
                F.set(x,-5,z,'lava'); F.set(x,-6,z,'lava'); F.set(x,-7,z,'blackstone')
            elif 25.6<q<=27 or 41<=q<42.6:
                for k in range(0,-8,-1): F.set(x,k,z,Mix('blackstone',4,'polished_blackstone_bricks',2,'basalt',2,'magma_block',.5))
            elif q<=25.6: F.set(x,0,z,Mix('polished_blackstone_bricks',4,'blackstone',2,'cracked_polished_blackstone_bricks',2)); clear(F,x,1,z,x,3,z)
    for k in range(26):
        a,q=rr.random()*360,rr.uniform(30,38); x,z=pol(0,0,a,q)
        if min(abs((a-g+180)%360-180) for g in(0,270))>13: h=rr.randint(-3,5); F.box(x,-6,z,x,h,z,'basalt[axis=y]'); F.box(x+1,-6,z,x+1,h-2,z,'basalt[axis=y]'); F.set(x,h+1,z,'fire') if False else None
    for r_ in(0,3):     # north and west bridges
        B_=Fr(cx,y,cz,r_); B_.box(-4,-1,-44,4,0,-24,'polished_blackstone_bricks'); B_.box(-3,0,-44,3,0,-24,Mix('polished_blackstone_bricks',3,'gilded_blackstone',.2,'cracked_polished_blackstone_bricks',1)); clear(B_,-4,1,-44,4,6,-24)
        for z in range(-44,-23):
            for s_ in(-4,4): B_.set(s_,1,z,'nether_brick_fence') if z%5 else (B_.box(s_,1,z,s_,3,z,'nether_bricks'),B_.set(s_,4,z,'lantern'))
        for z in(-36,-30): B_.box(-2,-6,z,2,-2,z+1,'nether_bricks')
        for s_ in(-1,1): q=B_.sub(s_*6,0,-45); tower(q,2,9,NB,None,0,'crimson_planks','red_stained_glass_pane','north' if False else 'south',cren=False,furnish=False,wood='crimson'); cone(q,0,10,0,3,8,NB,tip='lightning_rod')
    walk([(240,425),(cx-52,cz-10),(cx-44,cz)],2.4,DP); walk([(cx,cz-44),(270,408)],2.4,DP); walk(ring(cx,cz,47,60,20,250),1.8,DP); walk(ring(cx,cz,47,20,275,355),1.8,DP)
    # citadel: front faces west
    K=Fr(cx+2,y,cz,FR['west']); w,h=12,24
    K.box(-w,1,-w,w,h,w,NB); K.box(-w+2,1,-w+2,w-2,h-1,w-2,'air'); K.box(-w+2,0,-w+2,w-2,0,w-2,Mix('polished_blackstone',3,'polished_blackstone_bricks',2)); K.box(-w+2,15,-w+2,w-2,15,w-2,'crimson_planks')
    for x in range(-w-1,w+2):
        for z in range(-w-1,w+2):
            if abs(x)==w+1 or abs(z)==w+1: K.set(x,h,z,'nether_bricks'); (K.box(x,h+1,z,x,h+1+(2 if (x+z)%4==0 else 0),z,'nether_bricks') if (x+z)%2==0 else None); K.set(x,h-1,z,'nether_brick_stairs[facing=%s,half=top]'%('east' if x==-w-1 else 'west' if x==w+1 else 'south' if z==-w-1 else 'north')) if (abs(x)<=w or abs(z)<=w) else None
    for a in(-1,1):
        for b in(-1,1):
            t=K.sub(a*w,0,b*w); tower(t,4,h+9,NB,None,0,'crimson_planks','red_stained_glass_pane','south' if b<0 else 'north',cren=False,wood='crimson',band='red_nether_bricks'); cone(t,0,h+10,0,5.4,15,Mix('red_nether_bricks',3,'nether_bricks',3),tip='lightning_rod')
            for q in range(4): aa=math.radians(q*90+45); line(t,(5*math.cos(aa),h+9,5*math.sin(aa)),(7.5*math.cos(aa),h+13,7.5*math.sin(aa)),'polished_blackstone_wall',0)
    t=K.sub(0,h,0); cyl(t,0,1,12,0,5,NB,4); cone(t,0,13,0,6.4,17,Mix('red_nether_bricks',3,'nether_bricks',3)); [t.set(*pol(0,0,a,5)[:1],8,pol(0,0,a,5)[1],'shroomlight') for a in range(0,360,45)]
    for s_ in(-1,1):       # horns over the gate
        for k in range(16): u=k/15; line(K,(s_*(5+5*u),10+10*u**1.6,w+1+3*math.sin(u*3)),(s_*(5+5*u),10+10*u**1.6,w+1+3*math.sin(u*3)),'polished_blackstone',1.3*(1-u)+.3)
        K.box(s_*6,1,w+1,s_*6,5,w+1,'polished_blackstone_wall'); K.set(s_*6,6,w+1,'soul_campfire'); K.banner(s_*8,9,w+1,'red',(),wall='south')
    K.box(-3,1,w-1,3,7,w,'air'); K.box(-2,8,w-1,2,8,w,'air'); K.box(-1,9,w-1,1,9,w,'air'); K.box(-4,1,w+1,-4,9,w+1,'polished_blackstone_bricks'); K.box(4,1,w+1,4,9,w+1,'polished_blackstone_bricks'); K.box(-4,10,w+1,4,10,w+1,'polished_blackstone_bricks'); K.set(0,10,w+1,'gilded_blackstone')
    K.box(w-1,1,-2,w,5,2,'air') ; K.box(w-1,1,-2,w+1,0,2,'polished_blackstone_bricks') if False else None       # north door (local east)
    K.box(-1,0,-w+6,1,0,w+12,'red_nether_bricks'); 
    for z in range(-w+4,w-2,5):
        for s_ in(-1,1): K.box(s_*7,1,z,s_*7,14,z,'polished_basalt[axis=y]') if not(s_>0 and -3<z<3) else None; K.set(s_*6,5,z,'soul_wall_torch[facing=%s]'%('west' if s_>0 else 'east')) if not(s_>0 and -3<z<3) else None
    for s_ in(-1,1): K.box(s_*9,0,-w+3,s_*9,0,w-4,'lava') if s_<0 else None; K.box(s_*9,-1,-w+3,s_*9,-1,w-4,'blackstone')
    K.box(-5,1,-w+2,5,1,-w+5,'polished_blackstone'); K.box(-5,1,-w+6,5,1,-w+6,'polished_blackstone_stairs[facing=north]'); K.box(-1,2,-w+2,1,2,-w+2,'gilded_blackstone'); K.set(0,2,-w+3,'polished_blackstone_stairs[facing=north]'); K.box(-2,2,-w+2,-2,8,-w+2,'polished_blackstone_wall'); K.box(2,2,-w+2,2,8,-w+2,'polished_blackstone_wall'); K.box(-1,3,-w+1,1,8,-w+1,'red_stained_glass'); K.box(-1,3,-w,1,8,-w,'shroomlight')
    for a,b in((0,0),(-5,5),(5,5),(-5,-5),(5,-5)): K.set(a,14,b,'chain'); K.set(a,13,b,'chain'); K.set(a,12,b,'lantern[hanging=true]')
    glow_area(K,-9,4,-9,9,9,5,15); glow_area(K,-9,10,-9,9,9,6,14); K.pt('npc.demonlord',0,2,-w+4,'south',label='惡魔領主瑪爾巴斯')
    for a,ww,dd,fl in((30,9,8,1),(62,9,9,2),(95,9,8,1),(125,9,9,2),(155,9,8,1),(190,9,9,2),(222,9,8,1),(318,8,8,1)):
        x,z=pol(cx,cz,a,55); g_=ground(x,z); q=lot(x,z,ww,dd,face_to(x,z,cx,cz),y=y); found(q,-1,-1,ww,dd,'blackstone',24,0); q.box(-1,0,-1,ww,0,dd,'polished_blackstone_bricks'); house(q,ww,dd,DMS,fl,'home',jetty=1 if fl==2 else 0); hx=(ww-1)//2; q.set(hx,fl*4+1+(dd+2+(1 if fl==2 else 0))//2+1,(dd-1)//2,'lightning_rod') if False else None
    link_doors(ring(cx,cz,47,60),1.2,DP,16); cr=TR.bank(TR.crimson,5,150)
    for k in range(16):
        a,r=rr.random()*360,rr.uniform(46,62); x,z=pol(cx,cz,a,r); g_=ground(x,z)
        if all(W.get(x+i,g_+1,z+j)==0 and SOLID[W.get(x+i,g_,z+j)] for i in(-2,0,2) for j in(-2,0,2)): TR.stamp(W.A,None,x,g_+1,z,rr.choice(cr))
    F.sign(-46,1,5,['焦獄裂谷','','說實話的人','可以過橋'],'crimson',4,glow=True,color='red'); F.pt('town.demon',-48,1,-2,'east')
# ------------------------------------------------ broken-treaty plain
def treaty():
    cx,cz=166,262; y=ground(cx,cz); F=Fr(cx,y,cz); rr=random.Random(151); warground(172,262,36); cols=['blue_concrete','moss_block','red_sandstone','waxed_cut_copper','mud_bricks','nether_bricks','smooth_quartz','red_nether_bricks','stripped_jungle_log[axis=y]','purpur_block','hay_block','polished_tuff']
    disc(F,0,0,0,9,Mix('smooth_stone',3,'polished_andesite',3,'cracked_stone_bricks',3,'gravel',1)); disc(F,0,0,0,10,'chiseled_stone_bricks',9)
    for k in range(13):
        a=k*360/13; x,z=pol(0,0,a,14); h=[9,6,11,4,8,12,5,10,7,3,9,6,13][k]; X=F.p(x,0,z); g_=ground(X[0],X[2])-y
        F.box(x-1,g_-1,z-1,x+1,g_+1,z+1,'stone_bricks'); F.box(x,g_+1,z,x,g_+h,z,RUB); [F.box(x+i,g_+1,z+j,x+i,g_+h-rr.randint(0,3),z+j,RUB) for i,j in((1,0),(-1,0),(0,1),(0,-1))]
        if k<12: F.set(x,g_+min(h,5),z,cols[k]); (F.set(x,g_+h+1,z,cols[k]))
        else: F.box(x,g_+2,z,x,g_+6,z,'smooth_stone'); [F.set(x+i,g_+4,z+j,'calcite') for i,j in((1,0),(-1,0),(0,1),(0,-1))]
    for k in(1,2,3): F.box(-3,k,-5,3,k,-4,'smooth_stone')
    F.set(-3,3,-5,'air'); F.set(3,2,-5,'air'); F.lectern(0,1,-2,'south','盟約石板',['十二族於此立約：\n\n冠在，和平在。','（底下還有一行，刻痕被磨平，只剩下「……十三……」兩個字。）']); F.box(0,4,-5,0,4,-5,'gold_block')
    camp(150,282,'red',4,9,21,'acacia'); camp(146,244,'purple',3,9,22); camp(190,240,'blue',4,9,23); camp(186,284,'orange',3,9,24,'acacia')
    for x,z,r,d in((182,262,4,3),(176,276,3,2),(158,240,3,2),(152,262,3,2),(194,258,4,3),(170,284,4,3)): crater(x,z,r,d)
    for x,z,r_ in((200,272,3),(140,262,1),(178,236,0)): catapult(Fr(x,ground(x,z),z,r_),0,1,0,broken=rr.random()<.5)
    for k in range(10): a=k*36; x,z=pol(cx,cz,a+8,23); q=Fr(x,ground(x,z),z,rr.randrange(4)); spikes(q,-1,1,1,0)
    for x,z,c in((180,254,'blue'),(156,272,'red'),(150,254,'purple'),(176,270,'black')): pole(Fr(x,ground(x,z),z),0,1,0,c,6)
    B_=Fr(219,68,246,1); stone_bridge(B_,30,4,4,RUB,arches=3,gap=(-8,9)); 
    t=Fr(262,ground(262,238),238); tower(t,4,11,RUB,None,0,door='west',wood='dark_oak'); clear(t,-5,8,-5,0,14,5); t.sign(-7,1,3,['斷橋','','過不去了。','對岸在燃燒。'],'dark_oak',4,glow=True); ruin(Fr(266,ground(270,250),250),10,8,5,RUB,seed=31)
    F.pt('boss.marshal',0,1,2,'south'); F.pt('arena.marshal',12,1,12,'north'); F.pt('npc.envoy',20,1,16,'west',label='三族信使莉雅')
    for a,b in((-8,10),(8,10),(-12,2),(14,-4),(4,16),(-6,-12),(16,8)): X=F.p(a,0,b); F.mob('treaty',a,ground(X[0],X[2])-y+1,b)

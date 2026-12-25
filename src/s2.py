"""Act 2 sites"""
from sitekit import *
from s1 import PATH,PAVE,SB,vines,bridge,platform,rhut,cwall,OLD,grass,spiral,island
RUB=Mix('stone_bricks',4,'cracked_stone_bricks',3,'mossy_stone_bricks',2,'cobblestone',2)
def warground(cx,cz,r,mat=None,p=.75):
    m=mat or Mix('coarse_dirt',5,'gravel',2,'dirt_path',2,'packed_mud',1); rr=random.Random(cx+cz)
    paint(cx-r,cz-r,cx+r,cz+r,lambda x,z:math.hypot(x-cx,z-cz)<r*(.7+.3*math.sin(x*.3)*math.cos(z*.27)) and sitekit.META['riv'][z+HALF,x+HALF]>4 and rr.random()<p,m)
import sitekit
META=None
def bridge_north():
    x0,z0=101,-314; y=69; F=Fr(x0,y,z0,1); warground(148,-314,27); warground(54,-314,27)
    stone_bridge(F,30,5,5,RUB,arches=3,deck=Mix('stone_bricks',4,'cobblestone',3,'cracked_stone_bricks',2,'gravel',1))
    for s_ in(-1,1):
        for a in(-1,1):
            t=F.sub(a*8,0,s_*33); tower(t,3,13,RUB,None,0,door='north' if s_>0 else 'south',wood='dark_oak'); (clear(t,-4,9,-4,4,16,1) if (a*s_>0) else None)
    for z,x in((-8,-3),(6,2),(15,-2),(-18,3),(0,3)): F.set(x,6 if abs(z)<14 else 5,z,'cobblestone') if False else None
    W_=Fr(148,y,-314); camp(156,-324,'blue',4,10,1); camp(158,-300,'light_blue',3,9,2); camp(46,-326,'purple',4,10,3); camp(44,-300,'light_gray',3,9,4)
    for x,a in((137,1),(66,3)):
        for k in range(-3,4): 
            if abs(k)<1: continue
            q=Fr(x,ground(x,-314+k*5),-314+k*5,a); spikes(q,-1,2,1,0)
    for x,z,r,d in((140,-302,4,3),(128,-326,3,2),(70,-304,4,3),(78,-328,3,2),(60,-312,3,2)): crater(x,z,r,d)
    catapult(Fr(150,ground(150,-334),-334,1),0,1,0); catapult(Fr(52,ground(52,-288),-288,3),0,1,0); catapult(Fr(62,ground(62,-330),-330,3),0,1,0,broken=True)
    for x,z,c in((134,-320,'blue'),(134,-308,'blue'),(69,-320,'purple'),(69,-308,'purple')): pole(Fr(x,ground(x,z),z),0,1,0,c,6)
    W.pts['field.north']=dict(x=148,y=70,z=-314,yaw=90); Fr(146,69,-310).pt('npc.general_dawn',0,1,0,'east',label='曙光將軍艾德溫'); Fr(60,69,-309).pt('npc.general_deep',0,1,0,'east',label='深岩斥候長格琳')
    for x,z in((108,-314),(94,-313),(118,-312),(84,-316),(101,-311),(72,-311),(130,-317),(126,-311),(76,-318)): 
        yy=next((v for v in range(82,66,-1) if SOLID[W.get(x,v,z)]),69); Fr(x,yy,z).mob('north',0,1,0)
# ------------------------------------------------ dwarves
DS=Mix('deepslate_bricks',6,'cracked_deepslate_bricks',1.5,'polished_deepslate',2,'deepslate_tiles',1); DSF=Mix('polished_deepslate',5,'deepslate_tiles',2,'deepslate_bricks',2); CLF=Mix('stone',5,'andesite',3,'deepslate',3,'tuff',2,'cobbled_deepslate',1)
DW=S(base=Mix('cobbled_deepslate',3,'stone_bricks',3,'deepslate_bricks',2),wall=Mix('stone_bricks',4,'andesite',2,'cobblestone',2),post='stripped_spruce_log',beam='stripped_spruce_log',roof='deepslate_tile',trim='spruce',door='spruce',shut='spruce',chim='stone_bricks',carpet='gray',bed='brown',stone1=True)
def dwarf():
    cx,cz=-20,-500; y=ground(cx,cz); F=Fr(cx,y,-541); DOORS.clear(); rr=random.Random(41)
    SP=Mix('stone_bricks',4,'polished_andesite',2,'cobblestone',2,'gravel',1,'snow_block',1.5)
    walk([(cx,-456),(cx,-535)],3.6,SP); walk([(cx-30,-470),(cx,-480)],2,SP); walk([(cx-30,-505),(cx+28,-505)],1.8,SP)
    # vertical cliff
    for x in range(-40,41):
        t=round(50-abs(x)*.62+3*math.sin(x*.4)+2*math.sin(x*.93)); g_=ground(cx+x,-541)
        for z in range(-16,1):
            b=abs(x)>30 and z>-(abs(x)-30)
            if b: continue
            for k in range(min(0,ground(cx+x,-541+z)-y)-2,t-(1 if z==0 and (x*7)%3==0 else 0)+1+(-z)//3): F.set(x,k,z,CLF)
            if (x+z)%3: F.set(x,t+1+(-z)//3,z,'snow[layers=%d]'%(1+(x*z)%3 if (x*z)%3>=0 else 1)) if F.get(x,t+(-z)//3,z) else None
    # facade
    for s_ in(-1,1):
        for px in(10,22):
            F.box(s_*px-2,1,1,s_*px+2,34,3,DS); F.box(s_*px-3,0,0,s_*px+3,2,4,'polished_deepslate'); F.box(s_*px-3,32,0,s_*px+3,35,4,'polished_deepslate')
            for k in(8,16,24): F.box(s_*px-2,k,3,s_*px+2,k,3,'waxed_cut_copper'); F.set(s_*px,k,4,'lantern') if False else F.set(s_*px,k+1,3,'gold_block')
    F.box(-27,36,0,27,39,4,DS); F.box(-27,40,1,27,40,3,'waxed_cut_copper'); 
    for x in range(-26,27,4): F.set(x,38,4,'gold_block')
    F.box(-7,1,-6,7,20,3,DS); 
    for k in range(1,18):      # arched doorway
        w=5 if k<12 else round(5*math.sqrt(max(0,1-((k-12)/5.4)**2))); F.box(-w,k,-7,w,k,3,'air')
    for s_ in(-1,1): F.box(s_*5,1,0,s_*5,13,0,'waxed_exposed_cut_copper'); F.box(s_*5,1,-1,s_*5,13,-3,'dark_oak_planks'); F.box(s_*5,1,1,s_*5,13,1,'dark_oak_planks'); F.box(s_*5,6,-3,s_*5,6,1,'iron_block'); F.box(s_*5,10,-3,s_*5,10,1,'iron_block')
    for a,b in((0,26),(-1,26),(1,26),(-2,26),(2,26),(-3,26),(3,26),(-1,25),(0,25),(1,25),(0,24),(-1,23),(0,23),(1,23),(-2,22),(-1,22),(0,22),(1,22),(2,22),(0,28),(0,29),(0,30),(-1,30),(1,30),(-1,31),(0,31),(1,31)): F.set(a,b,0 if b>21 else 3,'gold_block'); F.set(a,b,1,'gold_block')
    for s_ in(-1,1): giant(F.sub(s_*16,0,10),26,Mix('stone',4,'andesite',3,'polished_andesite',2),eye='shroomlight',trim='waxed_cut_copper',beard='smooth_stone',weapon='hammer'); F.box(s_*16-7,0,5,s_*16+7,1,16,'polished_deepslate') if False else None
    for s_ in(-1,1):           # fire bowls
        for z in(8,22): q=F.sub(s_*6,0,z); q.box(0,1,0,0,3,0,'polished_deepslate_wall'); disc(q,0,4,0,1,'polished_deepslate'); q.set(0,4,0,'netherrack'); q.set(0,5,0,'fire') if False else q.set(0,5,0,'campfire')
    # great hall
    D=Dig(F); D.mat('h',DS,DSF,Mix('deepslate',3,'cobbled_deepslate',2,'deepslate_bricks',3)); D.mat('s',Mix('stone_bricks',4,'deepslate_bricks',3,'andesite',2),Mix('spruce_planks',2,'stripped_spruce_log[axis=x]',1),Mix('deepslate',2,'deepslate_tiles',2))
    D.hall(-15,1,-70,15,-7,20,'h'); D.box(-5,1,-7,5,10,-5,'h')
    for (x0,z0,x1,z1) in((-38,-26,-19,-12),(19,-26,38,-12),(-38,-48,-19,-33),(19,-48,38,-33)): D.hall(x0,1,z0,x1,z1,7,'s'); s_=-1 if x0<0 else 1; D.box(s_*16,1,(z0+z1)//2-1,s_*19,4,(z0+z1)//2+1,'s')
    D.build()
    for k in range(1,18):
        w=4 if k<12 else round(4*math.sqrt(max(0,1-((k-12)/5.4)**2))); F.box(-w,k,-8,w,k,3,'air')
    F.box(-4,0,-8,4,0,3,DSF)
    for z in range(-64,-10,9):
        for s_ in(-1,1):
            F.box(s_*8-1,1,z-1,s_*8+1,20,z+1,DS); F.box(s_*8-2,1,z-2,s_*8+2,1,z+2,'polished_deepslate'); F.box(s_*8-2,18,z-2,s_*8+2,19,z+2,'polished_deepslate')
            for k in(6,13): F.walls(s_*8-1,k,z-1,s_*8+1,k,z+1,'waxed_cut_copper')
            F.set(s_*6,9,z,'lantern') if False else F.set(s_*(8-2),9,z,'wall_torch[facing=%s]'%('west' if s_>0 else 'east'))
    for s_ in(-1,1):           # lava channels
        F.box(s_*12,0,-66,s_*13,0,-12,'lava'); F.box(s_*12,-1,-66,s_*13,-1,-12,'deepslate_bricks'); F.box(s_*11,0,-67,s_*11,0,-11,'waxed_cut_copper'); F.box(s_*14,0,-67,s_*14,0,-11,'waxed_cut_copper'); F.box(s_*12,0,-19,s_*13,0,-19,'iron_bars')
        for z in(-19,-41): F.box(s_*11,0,z-1,s_*14,0,z+1,'polished_deepslate')
    F.box(-2,0,-60,2,0,-5,'red_wool'); F.box(-3,0,-60,-3,0,-5,'waxed_cut_copper'); F.box(3,0,-60,3,0,-5,'waxed_cut_copper')
    for z in range(-60,-8,12): 
        for k in range(16,20): F.set(0,k,z,'chain')
        for a,b in((0,0),(2,0),(-2,0),(0,2),(0,-2),(1,1),(-1,1),(1,-1),(-1,-1)): F.set(a,15,z+b,'dark_oak_fence' if (a,b)!=(0,0) else 'iron_block'); F.set(a,16,z+b,'lantern') if abs(a)+abs(b)==2 and (a==0 or b==0) else None
    F.box(-9,1,-70,9,1,-61,'polished_deepslate'); F.box(-6,2,-70,6,2,-64,'polished_deepslate'); F.box(-9,1,-60,9,1,-60,'polished_deepslate_stairs[facing=north]'); F.box(-6,2,-63,6,2,-63,'polished_deepslate_stairs[facing=north]')
    F.box(-2,3,-69,2,9,-70,'deepslate_tiles'); F.box(-1,3,-68,1,3,-67,'polished_deepslate'); F.set(0,4,-67,'deepslate_tile_stairs[facing=north]'); F.box(-1,4,-68,1,7,-68,'gold_block'); F.set(0,5,-68,'red_wool'); F.set(0,6,-68,'red_wool'); 
    for s_ in(-1,1): F.box(s_*5,3,-69,s_*5,12,-69,'polished_deepslate_wall'); F.box(s_*7,14,-70,s_*7,14,-70,'lava'); [F.set(s_*7,k,-69,'lava[level=8]') for k in range(2,14)]; F.set(s_*7,1,-69,'lava'); F.set(s_*7,14,-69,'lava[level=1]')
    glow_area(F,-15,4,-69,15,-8,5,15); glow_area(F,-15,13,-69,15,-8,7,14); glow_area(F,-37,5,-47,-20,-13,6,14); glow_area(F,20,5,-47,37,-13,6,14)
    for x0,s_ in((-38,-1),(19,1)):
        for z0,k in((-26,0),(-48,1)):
            q=F.sub(x0,0,z0)
            for a in range(3,19,6):
                for b in(4,10): q.set(a,7,b,'lantern[hanging=true]') if q.get(a,8,b) else q.set(a,5,b,'lantern[hanging=true]') if q.get(a,6,b) else None
            if (s_,k)==(-1,0):    # forge
                for a in range(2,18,4): q.set(a,1,1,'blast_furnace[facing=south,lit=true]'); q.set(a+1,1,1,'lava_cauldron'); q.set(a,1,6,'anvil[facing=north]'); q.set(a+1,1,9,'smithing_table')
                q.box(4,0,11,14,0,13,'lava'); q.walls(3,1,10,15,1,14,'iron_bars'); q.chest(1,1,12,'east'); F.pt('npc.smith',-28,1,-17,'east',label='鍛造大師托林')
            elif (s_,k)==(1,0):   # tavern
                for a in range(2,18): q.set(a,1,1,'barrel[facing=south]'); q.set(a,2,1,'barrel[facing=south]') if a%3 else None; q.set(a,1,3,'spruce_slab[type=top]') if a<16 else None
                for a in range(4,17,5):
                    for b in(7,11): q.set(a,1,b,'spruce_fence'); q.set(a,2,b,'spruce_pressure_plate'); q.set(a-1,1,b,'spruce_stairs[facing=west]'); q.set(a+1,1,b,'spruce_stairs[facing=east]')
            elif s_==-1:          # dormitory
                for a in range(1,19,3): q.bed(a,1,2,'north','brown'); q.set(a+1,1,1,'barrel[facing=up]'); q.bed(a,1,12,'south','gray'); q.set(a+1,1,13,'candle[candles=2,lit=true]')
            else:                 # vault
                for a in range(2,18,3): q.box(a,1,2,a+1,1,3,R_.choice(['gold_block','iron_block','raw_gold_block','emerald_block'])); q.set(a,2,2,'gold_block'); q.chest(a,1,12,'north')
                q.walls(0,1,-0,19,1,0,'iron_bars') if False else None; q.lectern(10,1,8,'west','鑄冠紀錄・殘頁',['材料：十二族寶石各一。\n\n火：龍骨鍛場，燒滿七日。','第十三項材料\n\n（這一行被刮掉了，刮得很深）'])
    F.pt('npc.dwarfking',0,3,-65,'south',label='矮人王布隆'); F.pt('town.dwarf',0,1,70,'north')
    # outside houses, towers, rails
    for x,z,f,fl in((-34,-476,'east',1),(-38,-492,'east',1),(-33,-508,'south',1),(16,-478,'west',1),(18,-494,'west',1),(12,-510,'south',1) ): 
        h=lot(x if abs(x-cx)>8 else x,z,9,8,f); house(h,9,8,DW,fl,'home')
    link_doors([(cx,-460),(cx,-530)],1.1,SP,40)
    for s_ in(-1,1): tower(Fr(cx+s_*9,ground(cx+s_*9,-462),-462),3,12,DS,'deepslate_tiles',7,door='north',wood='spruce')
    sp=TR.bank(TR.spruce,5,90)
    for a,b in((-48,-470),(-50,-500),(-46,-515),(30,-505),(-5,-518),(-36,-520)): 
        g_=ground(a,b); TR.stamp(W.A,None,a,g_+1,b,rr.choice(sp)) if W.get(a,g_+1,b)==0 else None
# ------------------------------------------------ the silent-bell mine
MW=Mix('stone',5,'cobbled_deepslate',3,'tuff',2,'andesite',2,'coal_ore',.35,'iron_ore',.3,'copper_ore',.25,'gold_ore',.1); MF=Mix('gravel',3,'stone',3,'cobblestone',3,'coarse_dirt',1)
def frames(F,pts,w,h,step=5,wood='spruce'):
    """timber supports + rails along a corridor polyline"""
    n=0
    for p,q in zip(pts,pts[1:]):
        L=max(abs(q[0]-p[0]),abs(q[2]-p[2])); ax_='x' if abs(q[0]-p[0])>abs(q[2]-p[2]) else 'z'
        for i in range(L+1):
            c=[round(p[k]+(q[k]-p[k])*i/max(1,L)) for k in range(3)]
            if F.get(c[0],c[1]-1,c[2]) and F.get(*c)==0 and p[1]==q[1]: F.set(*c,'rail[shape=%s]'%('east_west' if ax_=='x' else 'north_south'))
            if i%step==2:
                for s_ in(-w,w):
                    a=(c[0],c[2]+s_) if ax_=='x' else (c[0]+s_,c[2])
                    for k in range(h): F.set(a[0],c[1]+k,a[1],f'{wood}_log' if k<h else '')
                for s_ in range(-w,w+1): a=(c[0],c[2]+s_) if ax_=='x' else (c[0]+s_,c[2]); F.set(a[0],c[1]+h-1,a[1],f'stripped_{wood}_log[axis=%s]'%('z' if ax_=='x' else 'x'))
                n+=1
                if n%2: F.set(c[0],c[1]+h-2,c[2],'lantern[hanging=true]')
def mine():
    cx,cz=-165,-395; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(51)
    paint(cx-30,cz-30,cx+30,cz+30,lambda x,z:math.hypot(x-cx,z-cz)<28,Mix('gravel',4,'cobblestone',2,'coarse_dirt',3,'stone',1)); GP=Mix('gravel',4,'cobbled_deepslate',3,'dirt_path',1); walk([(-150,-428),(cx+4,cz-10)],2.4,GP); walk([(-185,-420),(cx-4,cz-10)],2.4,GP); walk([(-165,-360),(cx,cz+6)],2,GP)
    # head frame over the shaft
    for a,b in((-4,-4),(4,-4),(-4,4),(4,4)): line(F,(a*1.6,0,b*1.6),(a*.5,20,b*.5),'spruce_log',0); line(F,(a*1.6+.6,0,b*1.6),(a*.5+.6,20,b*.5),'spruce_log',0)
    for k in(6,12,17): q=round(4*(1.6-1.1*k/20)); F.walls(-q,k,-q,q,k,q,'stripped_spruce_log[axis=x]')
    F.box(-3,20,-3,3,20,3,'spruce_planks'); gable(F,-3,-3,3,3,24,'deepslate_tile','x',1); 
    for a in(-3,3):
        for b in(-3,3): F.box(a,21,b,a,23,b,'spruce_fence')
    for k in range(12): a=k*30; F.set(round(2*math.cos(math.radians(a))),22+round(2*math.sin(math.radians(a))) if False else 22,0,'air')
    for a,b in((0,2),(1,2),(2,1),(2,0),(2,-1),(1,-2),(0,-2),(-1,-2),(-2,-1),(-2,0),(-2,1),(-1,2)): F.set(0,22+b,a,'iron_block') if b>-2 else F.set(0,21,a,'iron_block')
    F.box(0,8,0,0,19,0,'chain')
    # adit house + stairs
    A_=Fr(cx,y,cz-2); D=Dig(A_); D.mat('m',MW,MF); D.mat('c',Mix('deepslate',5,'tuff',2,'cobbled_deepslate',2,'stone',1),Mix('deepslate',3,'gravel',2,'tuff',2,'cobbled_deepslate',2)); D.mat('b',Mix('deepslate_bricks',3,'deepslate',4,'cracked_deepslate_bricks',2,'tuff',1),Mix('polished_deepslate',3,'deepslate_tiles',3,'cracked_deepslate_tiles',2))
    e=D.stair(0,0,-2,'south',22,2,'m','cobbled_deepslate',5); v=e[1]; p1=[(0,v,20),(0,v,44)]; p2=[(0,v,36),(-26,v,36)]; p3=[(0,v,44),(22,v,44)]
    D.hall(-6,v,18,6,28,7,'m'); D.tube(p1,2.2,5,'m'); D.tube(p2,2.2,5,'m'); D.tube(p3,2.2,5,'m'); D.cave(-32,v-1,36,10,9,10,'m',seed=4); D.cave(40,v-6,44,19,17,15,'c',.16,seed=6); D.box(20,v,42,24,v+4,46,'m')
    by=v-18; D.tube([(52,v-6,48),(58,v-10,36),(50,v-14,22),(40,by,12)],2.4,5,'c'); D.cave(26,by,-6,24,22,22,'b',.08,seed=8); D.build(skip_top=0)
    D.F=A_
    for x in range(-2,3): A_.box(x,1,-6,x,6,-3,'air')
    for x in(-4,4): A_.box(x,0,-7,x,6,16,SB); 
    A_.box(-4,0,17,4,6,17,SB); A_.box(-4,7,-7,4,7,17,SB); A_.box(-3,1,-7,3,6,-2,'air'); 
    for z in range(-1,16): A_.box(-3,max(1,0-z+6) if False else 1,z,3,6,z,'air')
    for x in(-4,4): A_.box(x,0,-8,x,7,-8,'stripped_spruce_log'); 
    A_.box(-4,8,-8,4,8,-8,'stripped_spruce_log[axis=x]'); gable(A_,-4,-7,4,17,8,'deepslate_tile','z',1,SB); A_.set(-3,5,-8,'lantern[hanging=true]') if False else None; A_.set(0,6,-4,'lantern[hanging=true]'); A_.set(0,6,6,'lantern[hanging=true]'); A_.set(0,7,-8,'chain') ; A_.set(0,6,-8,'lantern[hanging=true]')
    frames(A_,p1,3,5); frames(A_,p2,3,5); frames(A_,p3,3,5)
    # chasm cave: plank bridge across a drop with lava glow
    for x in range(24,58):
        for z in range(32,56):
            if math.hypot((x-40)/10,(z-44)/8)<1 and (x,v-6,z) in D.a:
                for k in range(7,13): A_.set(x,v-k,z,'air')
                A_.set(x,v-13,z,'lava'); A_.set(x,v-14,z,'deepslate')
    for x in range(16,52):     # ramp down then bridge
        h=v-1-min(5,max(0,(x-24))); h=max(h,v-7)
        for z in range(43,46): A_.set(x,h,z,'spruce_planks'); clear(A_,x,h+1,z,x,h+4,z)
        if x<21 or x>50: continue
        for z in(42,46): A_.set(x,h,z,'stripped_spruce_log[axis=x]'); A_.set(x,h+1,z,'spruce_fence'); (A_.set(x,h+2,z,'lantern') if x%6==0 else None)
    for x in range(25,31): 
        for z in range(43,46): A_.set(x,v-1-min(5,(x-24))+1,z,'spruce_stairs[facing=west]') if x<30 else None
    for z in range(43,46): A_.set(52,v-6,z,'spruce_stairs[facing=west]'); clear(A_,52,v-5,z,52,v-2,z)
    # bell cavern
    bx,bz=26,-6
    for x in range(bx-24,bx+25):
        for z in range(bz-22,bz+23):
            d=math.hypot(x-bx,z-bz)
            if (x,by,z) in D.a and d>14.5 and d<20.5 and not(z>bz+6 and abs(x-bx-9)<7): A_.set(x,by-1,z,'water'); A_.set(x,by-2,z,'deepslate' if (x+z)%5 else 'sea_lantern')
            if d<=14.5: A_.set(x,by-1,z,Mix('polished_deepslate',3,'deepslate_tiles',3,'cracked_deepslate_tiles',1)); (A_.set(x,by-1,z,'waxed_weathered_cut_copper') if 12.6<d<13.6 else None)
    for k in range(13):        # bell shell
        q=[7,6.7,6.3,6,5.7,5.5,5.3,5.1,4.8,4.4,3.7,2.6,1.2][k]; disc(A_,bx,by+8+k,bz,q,Mix('waxed_weathered_copper',4,'waxed_exposed_copper',3,'waxed_weathered_cut_copper',2) if k not in(1,9) else 'gold_block',max(-1,q-1.3))
    for k in range(21,30):
        if A_.get(bx,by+k,bz)==0: A_.box(bx-1,by+k,bz,bx+1,by+k,bz,'chain') 
    A_.box(bx,by+7,bz,bx,by+14,bz,'chain'); ell(A_,bx,by+6,bz,1.4,1.4,1.4,'iron_block'); 
    for k in range(7): A_.set(bx+6-(k%2),by+8+k,bz+3,'air') 
    for a in range(0,360,30): x,z=pol(bx,bz,a,13.2); A_.set(x,by,z,'polished_deepslate_wall'); A_.set(x,by+1,z,'soul_lantern' if a%60 else 'lantern')
    D.lights(8,only='m'); D.lights(8,'lantern[hanging=true]',chain=5,only=('c','b'),minh=5); D.ambient(13,5); D.ambient(15,5,3,('b','c')); D.ambient(15,7,9,('b',)); D.deco(lambda x,y_,z,m,r:A_.set(x,y_,z,r.choice(['cobblestone_slab','pointed_dripstone','cobweb','gravel']) ),.03); D.deco(lambda x,y_,z,m,r:A_.set(x,y_,z,'pointed_dripstone[vertical_direction=down,thickness=tip]') if SOLID[A_.get(x,y_+1,z)] else None,.07,'ceil')
    A_.chest(-36,v-1,33,'east',table='chests/abandoned_mineshaft'); A_.chest(-34,v-1,42,'north',table='chests/abandoned_mineshaft'); A_.chest(bx-4,by,bz-11,'south',table='chests/simple_dungeon')
    A_.lectern(bx+4,by,bz-11,'south','鐘上的銘文',['這口鐘每年響十二下。\n\n碎冠之夜，它響了第十三下，然後再也不肯響。','礦坑不是為了挖礦。\n\n矮人一直在往下挖，想確認底下的門還關著。'])
    lift(A_,D,bx+11,bz-6,by,None,'west'); A_.pt('dungeon.mine',0,1,-9,'south'); A_.pt('boss.mine',bx,by,bz-3,'south'); A_.pt('arena.mine',bx+5,by,bz+9,'north')
    for x,z in((2,24),(-3,25),(1,34),(0,41),(-14,36),(-20,36)): A_.mob('mine',x,v,z)
    for x,z in((-32,34),(-30,39),(-35,37)): A_.mob('mine',x,v-1,z)
    for x,z in((36,44),(46,44)): A_.mob('mine',x,v-6,z)
    # yard
    for x,z,f in((18,-14,'west'),(-19,12,'east'),(20,8,'west')): h=lot(cx+x,cz+z,9,7,f); house(h,9,7,DW.but(shut=None),1,'smith' if x==18 else 'home')
    for a,b,q in((-20,-8,4),(-14,-18,3),(16,22,4)): ell(F,a,0,b,q,q*.7,q,Mix('cobbled_deepslate',3,'gravel',3,'tuff',2),ymin=0)
    cart(F,9,1,18,'spruce','raw_iron_block'); cart(F,-14,1,22,'spruce','coal_block'); F.pt('npc.miner',6,1,-9,'north',label='老礦工奧金'); F.sign(6,1,-13,['沉鐘礦坑','','進去的人','都說聽見鐘聲'],'spruce',8,glow=True)
# ------------------------------------------------ golems
GM=Mix('stone',4,'andesite',4,'mossy_cobblestone',2,'tuff',3,'polished_andesite',1); GT=Mix('tuff_bricks',5,'polished_tuff',3,'chiseled_tuff_bricks',1,'polished_andesite',2)
def gcube(F,w,h,rng):
    """block-cut golem dwelling, door south, centred"""
    q=w//2; found(F,-q,-q,q,q,'tuff_bricks',8,0); F.box(-q,1,-q,q,h,q,GT); F.box(-q+1,1,-q+1,q-1,h-1,q-1,'air'); F.box(-q+1,0,-q+1,q-1,0,q-1,'smooth_stone')
    for a in(-q,q):
        for b in(-q,q): F.box(a,1,b,a,h+1,b,'chiseled_tuff'); F.set(a,h+2,b,'tuff_wall')
    F.box(-q,h+1,-q,q,h+1,q,Mix('moss_block',3,'tuff_bricks',3,'mossy_cobblestone',2)); F.box(-1,1,q,1,4,q,'air'); F.box(-2,1,q,-2,5,q+1,'polished_tuff'); F.box(2,1,q,2,5,q+1,'polished_tuff'); F.box(-2,5,q,2,5,q+1,'chiseled_tuff')
    for d in('west','east','north'):
        dx,dz=DIR[d]; 
        for a,b in((0,3),(1,3),(-1,3),(0,4),(0,2)): F.set(dx*q+(a if dz else 0),b,dz*q+(a if dx else 0),'verdant_froglight' if (a,b)==(0,3) else 'lime_stained_glass')
    F.set(0,h-1,0,'lantern[hanging=true]'); F.set(-q+1,1,-q+1,'stonecutter[facing=south]'); F.set(q-1,1,-q+1,'chiseled_copper'); F.box(-1,1,-q+2,1,1,-q+2,'smooth_stone_slab'); F.set(q-1,1,0,'decorated_pot'); F.box(-1,h+2,-1,1,h+2,1,'moss_carpet'); X=F.p(0,0,q+2); DOORS.append((X[0],X[2]))
def golem():
    cx,cz=-325,-480; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(61); GP=Mix('smooth_stone',2,'stone',3,'andesite',3,'gravel',2,'mossy_cobblestone',1)
    walk([(-290,-452),(cx+14,cz+10)],2.4,GP); walk([(-370,-470),(cx-18,cz+2)],2.4,GP); walk(ring(cx,cz,33,50),1.6,GP)
    paint(cx-22,cz-22,cx+22,cz+22,lambda x,z:math.hypot(x-cx,z-cz)<=20.5,Mix('smooth_stone',3,'polished_andesite',3,'tuff_bricks',2,'mossy_cobblestone',1,'grass_block',1))
    for k in range(14):      # trilithons
        a=k*360/14; x,z=pol(0,0,a,18); h=9; F.box(x,0,z,x,h,z,GM); x2,z2=pol(0,0,a+4,18); F.box(x2,0,z2,x2,h,z2,GM); x3,z3=pol(0,0,a+2,19); F.box(x3,0,z3,x3,h,z3,GM)
        if k%2==0: x4,z4=pol(0,0,a+25.7,18); line(F,(x,h+1,z),(x4,h+1,z4),GM,1)
        F.set(x2,5,z2,'verdant_froglight') if k%2 else None
    disc(F,0,1,0,4,'polished_tuff'); disc(F,0,2,0,2.6,'chiseled_tuff_bricks'); F.box(0,3,0,0,8,0,'chiseled_tuff'); 
    for k,c in enumerate(('verdant_froglight','polished_tuff','verdant_froglight','polished_tuff','sea_lantern')): F.set(0,4+k,0,c)
    for a in range(0,360,30):
        for q in range(6,16,3): x,z=pol(0,0,a,q); F.set(x,0,z,'verdant_froglight' if q==9 else 'chiseled_tuff')
    F.pt('npc.golemelder',0,1,8,'south',label='石長老・三七'); F.pt('town.golem',34,1,24,'west')
    for a,w,h in((35,11,7),(75,9,6),(110,9,6),(160,11,7),(205,9,6),(300,9,6)):
        x,z=pol(cx,cz,a,41); g=Fr(x,ground(x,z),z,FR[face_to(x,z,cx,cz)]); clear(g,-6,1,-6,6,10,7); gcube(g,w,h,rr)
    # the sleeper: a colossus lying in the hillside (north-west)
    S_=Fr(cx-22,y,cz-40); m=GM
    ell(S_,0,2,0,13,9,8,m); ell(S_,-19,3,-1,6.5,6.5,6,m); S_.box(-25,5,2,-13,6,5,m) if False else None
    for k,(e0,e1,r) in enumerate([((4,4,7),(16,2,13),3.2),((16,2,13),(6,1,18),2.8),((11,3,-4),(30,2,-2),3.6),((30,2,-2),(42,1,2),3),((8,3,5),(28,2,8),3.4),((28,2,8),(38,0,13),3)]): line(S_,e0,e1,m,r)
    for a,b in((-20,4),(-17,4)): S_.set(a,5,b,'polished_blackstone_slab'); S_.set(a,4,b+1,'polished_blackstone')
    for x in range(-30,48):
        for z in range(-14,24):
            for yy in range(16,-1,-1):
                i=S_.get(x,yy,z)
                if i and SOLID[i]:
                    if yy>2 and rr.random()<.5: S_.set(x,yy,z,'moss_block'); (S_.set(x,yy+1,z,rr.choice(['moss_carpet','azalea','short_grass','fern'])) if rr.random()<.4 else None)
                    break
    for a,f in((-9,'east'),(9,'west')):    # standing guardians at the east road
        x,z=-300+a*0+4,-458+a; q=Fr(x+10,ground(x+10,z),z,FR['east']); found(q,-5,-2,5,3,'stone',8,0); giant(q,15,GM,eye='verdant_froglight')
    link_doors(ring(cx,cz,33,50),1.2,GP,30)
    for a in range(0,360,45): x,z=pol(cx,cz,a+12,27); lamp(Fr(x,ground(x,z),z),0,1,0,'tuff_wall','lantern',3) if W.get(x,ground(x,z)+1,z)==0 else None
    grass(cx,cz,52,['short_grass','fern','azure_bluet','moss_carpet'],.18)
# ------------------------------------------------ dark elves
DE=Mix('deepslate_tiles',5,'polished_deepslate',2,'cracked_deepslate_tiles',1); DER=Mix('purple_terracotta',1,'purple_concrete',3,'purple_wool',2)
DEP=Mix('polished_blackstone_bricks',3,'deepslate_tiles',3,'cracked_polished_blackstone_bricks',1,'mycelium',1)
def spire(F,r,h,rh,door='south',rng=None):
    tower(F,r,h,DE,None,0,'crimson_planks','magenta_stained_glass_pane',door,'soul_lantern','purpur_block',cren=False,wood='crimson')
    disc(F,0,h+1,0,r+1,'purpur_block',r-.6); cone(F,0,h+1,0,r+1.2,rh,DER); 
    for a in range(0,360,90): x,z=pol(0,0,a+45,r+1); F.set(x,h,z,'soul_lantern[hanging=true]') if F.get(x,h+1,z) else None
    for a in range(45,360,90): x,z=pol(0,0,a,r+.6); F.box(x,1,z,x,max(3,h//3),z,'polished_blackstone'); F.set(x,max(3,h//3)+1,z,'amethyst_cluster[facing=up]')
def shroomhouse(F,r,h,cr,door,rng,cap='purple_wool'):
    cyl(F,0,0,h,0,r,'mushroom_stem',r-1); cyl(F,0,1,h-1,0,r-1,'air'); disc(F,0,0,0,r-1,'crimson_planks'); R=math.ceil(cr)
    for x in range(-R,R+1):
        for z in range(-R,R+1):
            d=math.hypot(x,z)
            if d<=cr+.3:
                t=round((1-(d/(cr+.5))**2)*cr*.62); F.set(x,h+t,z,cap); F.set(x,h+t-1,z,cap) if t>0 and d>r else None
                if d>r+1 and rng.random()<.07: F.set(x,h+t-(2 if t>0 else 1),z,'shroomlight')
                if rng.random()<.05: F.set(x,h+t,z,'white_wool')
    for a,d in((0,'north'),(90,'east'),(180,'south'),(270,'west')):
        x,z=pol(0,0,a,r)
        if d==door: F.set(x,1,z,'air'); F.door(x,1,z,OPP[d],'crimson'); F.set(x,3,z,'magenta_stained_glass'); X=F.p(x+DIR[d][0],0,z+DIR[d][1]); DOORS.append((X[0],X[2]))
        else: F.set(x,2,z,'magenta_stained_glass_pane'); F.set(x,3,z,'magenta_stained_glass_pane')
    F.set(0,h-1,0,'soul_lantern[hanging=true]') if F.get(0,h,0) else None; F.bed(-1,1,0,'north','purple'); F.chest(1,1,-(r-2),'south'); F.set(r-2,1,1,'brewing_stand'); F.set(-(r-2),1,1,'cauldron')
def darkelf():
    cx,cz=-500,-290; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(71)
    walk(ring(cx,cz,16,40),2,DEP); walk([(-480,-338),(cx+4,cz-16)],2.2,DEP); walk([(-510,-240),(cx-2,cz+16)],2.2,DEP); walk([(cx-15,cz),(cx-34,cz+2)],1.6,DEP); walk([(cx+15,cz),(cx+34,cz-2)],1.6,DEP); walk(ring(cx,cz,36,60),1.3,DEP)
    disc(F,0,0,0,9,'polished_blackstone_bricks'); disc(F,0,0,0,7,'water'); disc(F,0,-1,0,7,Mix('purple_stained_glass',1,'sea_lantern',2,'crying_obsidian',1)); disc(F,0,-2,0,7,'glowstone'); disc(F,0,1,0,8,'polished_blackstone_brick_wall',7.3)
    for a in range(0,360,45): x,z=pol(0,0,a,8); F.set(x,1,z,'polished_blackstone_bricks'); F.set(x,2,z,'soul_lantern')
    for k in range(5): disc(F,0,k-1,0,[2.2,1.6,1,1,0][k],'purpur_pillar[axis=y]')
    for a in range(0,325,14): 
        x=round(4.2*math.sin(math.radians(a+200))); z=0; F.set(x,8+round(4.2*math.cos(math.radians(a+200))),0,'pearlescent_froglight')
    F.box(0,3,0,0,4,0,'purpur_pillar[axis=y]')
    sp=[(-36,-2,5,24,15,'east'),(32,-22,4,19,13,'west'),(-18,-40,4,17,12,'south'),(36,24,4,16,12,'west')]
    for a,b,r,h,rh,d in sp: q=Fr(cx+a,ground(cx+a,cz+b),cz+b); spire(q,r,h,rh,d); X=q.p(*(DIR[d][0]*(r+1),0,DIR[d][1]*(r+1))); DOORS.append((X[0],X[2]))
    q=Fr(cx-36,ground(cx-36,cz-2),cz-2); F.pt('npc.spymaster',-26,1,0,'east',label='情報女王薇絲'); 
    for a,b,r,h,cr,d,c in((18,34,4,8,8,'north','purple_wool'),(-24,30,4,7,7,'north','magenta_wool'),(44,0,4,7,7,'west','purple_wool'),(8,-36,3.4,7,7,'south','magenta_wool'),(-8,46,3.4,6,6,'north','purple_wool'),(-44,-28,3.4,7,7,'east','magenta_wool')):
        q=Fr(cx+a,ground(cx+a,cz+b),cz+b); clear(q,-5,1,-5,5,8,5); shroomhouse(q,r,h,cr,d,rr,c)
    stall(Fr(cx+10,y,cz-24),0,0,0,'purple','black','crimson',('barrel[facing=up]','amethyst_block','bookshelf')); stall(Fr(cx-16,y,cz+23,2),0,0,0,'magenta','black','crimson',('barrel[facing=up]','amethyst_block','cauldron')); stall(Fr(cx+20,y,cz+14,1),0,0,0,'purple','gray','crimson',('barrel[facing=up]','obsidian','bookshelf'))
    link_doors(ring(cx,cz,16,40)+ring(cx,cz,36,60),1,DEP,24)
    for a in range(0,360,30):
        for r in(20,40): 
            x,z=pol(cx,cz,a+r,r); g_=ground(x,z); lamp(Fr(x,g_,z),0,1,0,'polished_blackstone_brick_wall','soul_lantern',2) if W.get(x,g_+1,z)==0 else None
    sh=TR.bank(TR.shroom,5,100)+TR.bank(TR.shroom,4,101,cap='warped_wart_block',stem='warped_stem')
    for k in range(22):
        a,r=rr.random()*360,rr.uniform(26,53); x,z=pol(cx,cz,a,r); g_=ground(x,z)
        if all(W.get(x+i,g_+1,z+j)==0 and W.get(x+i,g_+8,z+j)==0 for i in(-2,0,2) for j in(-2,0,2)): TR.stamp(W.A,None,x,g_+1,z,rr.choice(sh))
    grass(cx,cz,54,['red_mushroom','brown_mushroom','fern','allium','short_grass'],.12); F.pt('town.delf',6,1,-40,'south'); F.sign(6,1,-44,['月蝕幽林','','說話小聲一點。','樹在聽。'],'crimson',8,glow=True,color='magenta')
# ------------------------------------------------ undead
UW=Mix('mud_bricks',5,'packed_mud',2,'soul_soil',1); US=S(base=Mix('cobbled_deepslate',2,'mud_bricks',3,'mossy_cobblestone',2),wall=UW,post='dark_oak_log',beam='dark_oak_log',roof='dark_oak',trim='mangrove',door='dark_oak',shut='dark_oak',light='soul_lantern',wood='dark_oak',chim='mud_bricks',carpet='gray',bed='black',win='green_stained_glass_pane'); US2=US.but(wall='stripped_mangrove_log',roof='mud_brick',trim='dark_oak')
GR=Mix('stone_bricks',4,'mossy_stone_bricks',4,'cracked_stone_bricks',3,'deepslate_bricks',1)
def undead():
    cx,cz=-560,-25; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(81); BD=Mix('dark_oak_planks',3,'spruce_planks',2,'mud',1,'coarse_dirt',1)
    walk([(cx,-78),(cx,cz-14)],2,BD); walk(ring(cx,cz,30,60),1.6,BD); walk([(-508,-20),(cx+12,cz)],2.2,BD); walk([(cx,cz+12),(cx,cz+32)],1.6,BD)
    # ruined cathedral, front faces south... nave runs north-south
    C=Fr(cx-9,y,cz-14); w,d,h=19,28,13; found(C,0,0,w-1,d-1,GR); clear(C,0,1,0,w-1,20,d-1); C.box(0,0,0,w-1,0,d-1,Mix('stone_bricks',3,'mossy_stone_bricks',2,'podzol',2,'coarse_dirt',1))
    for x in range(w):
        for z in range(d):
            if x in(0,w-1) or z in(0,d-1):
                t=h-round(3.5+3.5*math.sin(x*.5+z*.33)+rr.random()*2)
                if z==0: t=h+4-abs(x-9)
                if z==d-1: t=h+2-abs(x-9)//1 if x<12 else 5+rr.randint(0,2)
                for k in range(1,t+1): C.set(x,k,z,GR)
    for z in range(3,d-2,5):
        for x in(0,w-1):
            for k in range(3,8): C.set(x,k,z,'air' if rr.random()<.5 else 'green_stained_glass_pane'); C.set(x,k,z+1,'air' if rr.random()<.5 else 'cyan_stained_glass_pane')
            o=-1 if x==0 else 1; C.box(x+o,0,z+2,x+o,7,z+2,GR); C.set(x+o*2,0,z+2,GR); C.box(x+o*2,1,z+2,x+o*2,4,z+2,GR)
        for x in(4,14): C.box(x,1,z,x,rr.randint(4,12),z,'deepslate_bricks'); C.set(x,1,z,'chiseled_deepslate')
        if z%2: 
            for k in range(0,10): xx=4+k if k<5 else 14-(k-5); C.set(4+k,12+round(3*math.sin(k/10*math.pi)),z,GR)
            C.set(9,14,z,'chain'); C.set(9,13,z,'chain'); C.set(9,12,z,'soul_lantern[hanging=true]')
    C.box(7,1,d-1,11,6,d-1,'air'); C.box(8,7,d-1,10,7,d-1,'air'); 
    for a,b in((9,10),(8,9),(10,9),(9,8),(8,11),(10,11),(9,12)): C.set(a,b,0,'cyan_stained_glass')
    C.box(6,1,2,12,1,4,'polished_deepslate'); C.box(8,2,3,10,2,3,'deepslate_tiles'); C.set(8,3,3,'candle[candles=3,lit=true]'); C.set(10,3,3,'candle[candles=4,lit=true]'); C.set(9,3,3,'skeleton_skull[rotation=0]')
    for z in range(8,22,3):
        for x in(6,7,11,12): C.set(x,1,z,'dark_oak_stairs[facing=south]') if rr.random()<.8 else None
    for z in range(5,d): C.set(9,1,z,'cyan_carpet') if rr.random()<.85 else None
    glow_area(C,1,4,1,17,26,7,10); F.pt('npc.priest',0,2,-10,'south',label='亡者祭司莫蘭')
    # cemetery west and south-west
    tombs(F,-46,-12,6,6,3,4,82); tombs(F,-34,14,5,5,3,4,83); 
    for k in range(-16,16): 
        for x in(-50,): 
            g_=ground(cx+x,cz+k)-y; F.set(x,g_+1,k,'iron_bars') if k%5 else F.box(x,g_+1,k,x,g_+3,k,'deepslate_brick_wall')
    for x,z,ww,dd,f,fl,st in((28,-24,9,8,'west',2,US),(34,-6,8,8,'west',1,US2),(32,12,9,8,'west',2,US),(20,30,9,8,'north',1,US2),(2,38,10,8,'north',2,US),(-18,40,8,8,'north',1,US),(22,-40,9,8,'south',1,US2),(-20,-40,9,8,'south',2,US)):
        g_=ground(cx+x,cz+z); h=lot(cx+x,cz+z,ww,dd,f,y=max(g_,66)+1); found(h,-1,-1,ww,dd,'dark_oak_log[axis=y]',6,-1); h.box(-1,0,-1,ww,0,dd,'dark_oak_planks'); house(h,ww,dd,st,fl,'home',jetty=1 if fl==2 else 0); h.box((ww-1)//2-1,0,dd+1,(ww-1)//2+1,0,dd+1,'dark_oak_stairs[facing=north]')
    link_doors(ring(cx,cz,30,60),1.1,BD,26)
    for a in range(0,360,24): x,z=pol(cx,cz,a+5,26.5); g_=ground(x,z); lamp(Fr(x,g_,z),0,1,0,'dark_oak_fence','soul_lantern',3,arm=R_.choice(DL)) if W.get(x,g_+1,z)==0 and W.get(x,g_+4,z)==0 else None
    dt=TR.bank(TR.dead,5,110,wood='stripped_dark_oak_log')
    for a,r in((300,44),(250,38),(120,46),(60,48),(200,50),(340,48),(20,50),(275,22)): x,z=pol(cx,cz,a,r); g_=ground(x,z); TR.stamp(W.A,None,x,g_+1,z,rr.choice(dt)) if W.get(x,g_+1,z)==0 else None
    grass(cx,cz,50,['short_grass','dead_bush','fern','brown_mushroom'],.16); F.pt('town.undead',48,1,4,'west'); F.sign(44,1,2,['長眠沼','','活人請安靜。','死人請輕聲。'],'dark_oak',12,glow=True,color='cyan')
    # boardwalk over pools on the roads
    for kind,q,hh in sitekit.META['segs']:
        for (x,z) in q[::1]:
            if -600<x<-330 and -120<z<30:
                for a in range(-2,3):
                    for b in range(-2,3):
                        X,Z=round(x)+a,round(z)+b
                        if math.hypot(a,b)<=2.2 and NAME[W.get(X,62,Z)]=='water' and W.get(X,63,Z) in(0,B('lily_pad')): W.put(X,63,Z,B('dark_oak_planks')); W.put(X,62,Z,B('dark_oak_fence[waterlogged=true]') if (X*3+Z)%5==0 else B('water'))
def crypt():
    cx,cz=-432,-12; y=ground(cx,cz); F=Fr(cx,y,cz); rr=random.Random(91); CR=Mix('deepslate_bricks',5,'cracked_deepslate_bricks',2,'mossy_stone_bricks',2,'stone_bricks',2); CF=Mix('polished_andesite',3,'deepslate_tiles',2,'stone_bricks',3,'cracked_stone_bricks',2)
    paint(cx-20,cz-20,cx+20,cz+20,lambda x,z:math.hypot(x-cx,z-cz)<17,Mix('podzol',3,'coarse_dirt',2,'gravel',1,'mossy_cobblestone',1)); walk([(-456,-12),(-432,6),(-408,-10)],2,Mix('cobbled_deepslate',3,'gravel',3,'mossy_cobblestone',2))
    M_=Fr(cx,y,cz-5); found(M_,-8,-8,8,8,CR); M_.box(-8,0,-8,8,0,8,'polished_deepslate'); M_.box(-8,1,-8,8,1,8,'polished_deepslate'); M_.box(-7,2,-7,7,9,7,'air'); 
    for s_ in(-1,1): M_.box(-9,1,-9,9,1,-9,'polished_deepslate_stairs[facing=south]') if False else None
    M_.box(-3,1,8,3,1,8,'polished_deepslate_stairs[facing=north]'); M_.walls(-6,2,-6,6,8,6,CR)
    for a in(-7,-3,3,7):
        for b in(-7,7): M_.box(a,2,b,a,8,b,'polished_deepslate_wall' if abs(a)<7 else 'chiseled_deepslate')
        for b in(-3,3): M_.box(-7 if a<0 else 7,2,b,-7 if a<0 else 7,8,b,'polished_deepslate_wall')
    M_.box(-8,9,-8,8,9,8,'deepslate_tiles'); hip(M_,-7,-7,7,7,10,'deepslate_tile',1); M_.set(0,19,0,'lightning_rod'); M_.box(-1,2,6,1,5,6,'air'); M_.set(-2,4,7,'soul_lantern') if False else None
    for s_ in(-1,1): M_.set(s_*5,2,7,'soul_lantern'); M_.banner(s_*4,6,7,'cyan',(),wall='south')
    D=Dig(M_); D.mat('c',CR,CF); D.mat('k',Mix('deepslate_bricks',4,'polished_deepslate',3,'deepslate_tiles',2),CF); D.mat('b',Mix('stone_bricks',3,'deepslate_bricks',3,'cracked_stone_bricks',2,'mossy_stone_bricks',1),Mix('polished_andesite',4,'stone_bricks',3,'deepslate_tiles',1))
    e=D.stair(0,1,3,'north',22,1,'c','deepslate_brick',5); v=e[1]; D.tube([(0,v,-19),(0,v,-24)],1.6,4,'c'); D.hall(-12,v,-38,12,-25,6,'c'); D.tube([(-12,v,-32),(-20,v,-32),(-20,v-3,-14)],1.8,4,'c'); D.hall(-34,v-3,-13,-8,23,9,'k'); D.tube([(-8,v-3,18),(2,v-3,18),(8,v-8,18)],2,5,'c'); D.cave(27,v-8,14,20,16,20,'b',.05,seed=3); D.build(skip_top=2)
    M_.box(-1,1,-4,1,1,3,'air'); [M_.set(x,1-i,3-i,'deepslate_brick_stairs[facing=south]') for i in range(8) for x in(-1,0,1)]
    for x in(-12,12):      # ossuary shelves
        for z in range(-37,-25):
            for k in(0,2): M_.set(x,v+k,z,Mix('bone_block',4,'polished_deepslate',1)) if not(x==-12 and -34<=z<=-30) else None; (M_.set(x,v+1,z,'skeleton_skull') if z%2 and not(x==-12 and -34<=z<=-30) else None)
    for a in range(-9,10,6): M_.box(a,v,-37,a+2,v,-36,'polished_deepslate'); M_.box(a,v+1,-37,a+2,v+1,-36,'deepslate_tile_slab'); M_.set(a+1,v+2,-37,'candle[candles=3,lit=true]')
    kv=v-3; K=['人類','精靈','獸人','矮人','不死族','惡魔族','天使族','龍裔','獸裔','暗精靈','半身人','魔像族']; gc=['blue_concrete','moss_block','red_sandstone','waxed_cut_copper','mud_bricks','nether_bricks','smooth_quartz','red_nether_bricks','stripped_jungle_log[axis=x]','purpur_block','hay_block','polished_tuff']
    for k in range(12):      # twelve royal tombs
        s_=-1 if k%2==0 else 1; z=-9+(k//2)*5; x=-21+s_*9; M_.box(x-(2 if s_>0 else 1),kv,z,x+(1 if s_>0 else 2),kv,z+2,'polished_deepslate'); M_.box(x-(2 if s_>0 else 1),kv+1,z+1,x+(1 if s_>0 else 2),kv+1,z+1,gc[k]); M_.sign(x-s_*3 if True else x,kv,z+1,['先王',K[k],'',''],'dark_oak',4 if s_>0 else 12,glow=True,color='cyan'); M_.box(-34 if s_<0 else -8,kv+2,z+1,-34 if s_<0 else -8,kv+4,z+1,gc[k]) if not(s_>0 and 16<=z+1<=20) else None
    M_.box(-23,kv,21,-19,kv,23,'polished_deepslate'); M_.box(-23,kv+1,22,-19,kv+1,22,'smooth_stone'); M_.sign(-21,kv,20,['先王','████','（名字被刮掉）',''],'dark_oak',8,glow=True,color='red'); M_.lectern(-18,kv,20,'north','十二王的供詞',['我們十二個人，用同一支筆，簽同一份供詞。\n\n王冠需要一整個民族來封口。','他們信任我們，開門迎接我們。\n\n我們把門從外面鎖上。','若有一天王冠碎了，那不是誰的陰謀。\n\n那是他們終於敲開了門。'])
    bx,bz,by=27,14,v-8
    for a in range(0,360,30): x,z=pol(bx,bz,a,16); M_.box(x,by,z,x,by+9,z,'polished_deepslate'); M_.set(x,by+3,z,'chiseled_deepslate'); xx,zz=pol(bx,bz,a,14.6); M_.set(xx,by+4,zz,'soul_lantern') if M_.get(xx,by+3,zz) else M_.set(xx,by,zz,'soul_lantern')
    disc(M_,bx,by-1,bz,5,'soul_soil'); disc(M_,bx,by-1,bz,6,'waxed_oxidized_cut_copper',5); 
    for a in range(0,360,45): x,z=pol(bx,bz,a,11); M_.box(x-1,by,z,x+1,by,z,'deepslate_tiles'); M_.box(x-1,by+1,z,x+1,by+1,z,'deepslate_tile_slab')
    D.lights(7,'lantern[hanging=true]',chain=1); D.ambient(15,5); D.ambient(15,6,6,('b','k')); D.deco(lambda x,y_,z,m,r:M_.set(x,y_,z,r.choice(['cobweb','candle[candles=2,lit=true]','deepslate_brick_slab','skeleton_skull'])),.025); lift(M_,D,bx+13,bz+9,by,None,'west')
    M_.chest(-33,kv,22,'east',table='chests/simple_dungeon'); M_.chest(bx,by,bz+16,'north',table='chests/stronghold_crossing')
    M_.pt('dungeon.crypt',0,1,11,'north'); M_.pt('boss.crypt',bx,by,bz-2,'west'); M_.pt('arena.crypt',bx-12,by,bz+4,'east')
    for x,z in((-5,-30),(5,-30),(0,-34),(8,-28)): M_.mob('crypt',x,v,z)
    for x,z in((-21,-6),(-21,2),(-21,10),(-24,16)): M_.mob('crypt',x,kv,z)
    tombs(F,-16,8,4,3,3,4,95); tombs(F,9,6,3,3,3,4,96)
def ferry():
    x0=-325; warground(x0,14,24); warground(x0,112,26); F=Fr(x0,66,62)
    # pontoon bridge
    for z in range(-30,33):
        for x in range(-3,4):
            X,Z=x0+x,62+z; yy=64
            g_=ground(X,Z)
            if g_<64: W.put(X,63,Z,(Mix('spruce_planks',4,'dark_oak_planks',2,'oak_planks',1)).pick(W.rng)); [W.put(X,64+k,Z,0) for k in range(4)]
            if abs(x)==3 and g_<63 and z%4==0: W.put(X,62,Z,B('spruce_log')); W.put(X,61,Z,B('spruce_log')); W.put(X,64,Z,B('spruce_fence')); (W.put(X,65,Z,B('lantern')) if z%8==0 else None)
            if abs(x)==3 and g_<63 and z%4: W.put(X,64,Z,B('spruce_fence'))
            if g_<62 and z%6==1 and abs(x)<3: W.put(X,62,Z,B('barrel[facing=up]'))
    for (x,z,w,d,f,s_) in((-346,8,9,8,'east',1),(-304,4,8,9,'west',2),(-342,-12,10,8,'south',3),(-348,118,9,9,'east',4),(-302,122,9,8,'west',5),(-306,100,8,7,'west',6)):
        h=lot(x,z,w,d,f); ruin(h,w,d,5,Mix('cobblestone',4,'spruce_planks',3,'stripped_dark_oak_log',1),seed=s_,burn=True)
    camp(-318,-14,'purple',3,9,11); camp(-330,134,'red',4,10,12); 
    for x,z,r,d in((-334,20,3,2),(-314,24,4,3),(-336,100,4,3),(-312,108,3,2),(-325,122,3,2)): crater(x,z,r,d)
    for k in range(-3,4): q=Fr(-325+k*5,ground(-325+k*5,94),94); spikes(q,-1,2,1,0) if abs(k)>0 else None
    for k in range(-3,4): q=Fr(-325+k*5,ground(-325+k*5,28),28,2); spikes(q,-1,2,1,0) if abs(k)>0 else None
    # stranded ferry boat
    S_=Fr(-296,62,74,1)
    for z in range(-10,11):
        hw=round(4*math.sqrt(max(0,1-(abs(z)/11)**2.4)))
        for k in range(0,4):
            for x in(-hw,hw): S_.set(x,k,z,'spruce_planks' if k<3 else 'stripped_spruce_log[axis=z]')
        for x in range(-hw,hw+1): S_.set(x,0,z,'spruce_planks'); S_.set(x,2,z,'spruce_planks') if abs(x)<hw and z>3 else None; (S_.box(x,1,z,x,3,z,'air') if abs(x)<hw and z<=3 else None)
    S_.box(0,1,0,0,12,0,'stripped_spruce_log[axis=y]'); S_.box(-4,10,0,4,10,0,'stripped_spruce_log[axis=x]'); 
    for x in range(-3,4):
        for k in range(5,10): S_.set(x,k,0 if k<9 else 1,'white_wool') if R_.random()<.68 else None
    S_.set(0,13,0,'lantern'); catapult(Fr(-344,ground(-344,132),132,2),0,1,0); catapult(Fr(-306,ground(-306,-20),-20),0,1,0)
    for x,z,c in((-316,96,'red'),(-334,96,'orange'),(-316,28,'purple'),(-334,28,'light_gray')): pole(Fr(x,ground(x,z),z),0,1,0,c,6)
    W.pts['field.west']=dict(x=-325,y=70,z=110,yaw=180); Fr(-320,ground(-320,18),18).pt('npc.ferryman',0,1,0,'south',label='擺渡人老顧'); Fr(-320,ground(-320,112),112).pt('npc.general_ember',0,1,0,'north',label='赤焰戰將卡爾薩')
    for x,z in((-325,80),(-325,70),(-324,60),(-326,52),(-325,42),(-340,94),(-308,92),(-325,100),(-316,104)):
        yy=next((v for v in range(76,60,-1) if SOLID[W.get(x,v,z)]),68); Fr(x,yy,z).mob('west',0,1,0)

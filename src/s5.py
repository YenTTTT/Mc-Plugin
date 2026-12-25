"""Road furniture, signposts, waystones, roadside points of interest"""
from sitekit import *
import sitekit
from s1 import PATH,OLD,ST0,HU3
from s2 import RUB,tombs,DW,US,giant
import terrain as T
LEG=['老磨坊','暖爐丘','王盾城','旅人驛站','銀葉林','枯王樹','曦光天庭','霜鏡橋','鐵砧堡','沉鐘礦坑','靜石原','月蝕幽林','長眠沼','長眠王陵','灰燼渡口','群嘯叢林','血岩寨','燼鱗火山','龍骨鍛場','焦獄裂谷','斷盟平原','冠都']
def region(x,z): return int(sitekit.META['al'][int(z)+HALF,int(x)+HALF]),int(sitekit.META['zone'][int(z)+HALF,int(x)+HALF]),bool(sitekit.META['outer'][int(z)+HALF,int(x)+HALF])
def free(x,z,r,h=6):
    g_=ground(x,z)
    for i in range(-r,r+1,max(1,r//2)):
        for j in range(-r,r+1,max(1,r//2)):
            if abs(ground(x+i,z+j)-g_)>2: return False
            if any(SOLID[W.get(x+i,g_+k,z+j)] and not IS_LEAF[W.get(x+i,g_+k,z+j)] for k in(3,h)): return False
            if NAME[W.get(x+i,ground(x+i,z+j),z+j)] in('water','lava','magma_block'): return False
    return g_>63
def near_site(x,z,m=6): return any(math.hypot(x-v[0],z-v[1])<v[2]+m for v in T.SITES.values())
def lamps_signs():
    segs=[s for s in sitekit.META['segs'] if s[0]=='main']; side=[s for s in sitekit.META['segs'] if s[0]!='main']; n=0
    def lampstyle(x,z):
        a,zo,o=region(x,z)
        if o: return [('stone_brick_wall','lantern'),('quartz_pillar[axis=y]','lantern'),('birch_fence','lantern'),('dark_oak_fence','lantern'),('spruce_fence','lantern'),('nether_brick_fence','soul_lantern'),('polished_blackstone_brick_wall','lantern'),('red_sandstone_wall','lantern'),('jungle_fence','lantern'),('dark_oak_fence','soul_lantern'),('polished_blackstone_brick_wall','soul_lantern'),('tuff_wall','lantern')][zo]
        return [('spruce_fence','lantern'),('acacia_fence','lantern'),('spruce_fence','lantern')][a]
    for s in segs+side:
        q=s[1]; step=26
        for i in range(14,len(q)-8,step):
            x,z=q[i]; dx,dz=q[min(i+4,len(q)-1)]-q[max(i-4,0)]; L=math.hypot(dx,dz)+1e-6; s_=1 if (i//step)%2 else -1; X,Z=round(x-dz/L*4*s_),round(z+dx/L*4*s_); g_=ground(X,Z)
            if g_<63 or W.get(X,g_+1,Z) and SOLID[W.get(X,g_+1,Z)] or not SOLID[W.get(X,g_,Z)] or any(SOLID[W.get(X,g_+k,Z)] and not IS_LEAF[W.get(X,g_+k,Z)] for k in(2,3,4)): continue
            p,l=lampstyle(X,Z); lamp(Fr(X,g_,Z),0,1,0,p,l,3); n+=1
    for k,s in enumerate(segs):          # quest signposts
        q=s[1]
        for i in (min(12,len(q)//4),len(q)//2):
            x,z=q[i]; dx,dz=q[min(i+6,len(q)-1)]-q[max(i-6,0)]; L=math.hypot(dx,dz)+1e-6
            for s_ in(1,-1):
                X,Z=round(x-dz/L*3.6*s_),round(z+dx/L*3.6*s_); g_=ground(X,Z)
                if g_<63 or (W.get(X,g_+1,Z) and SOLID[W.get(X,g_+1,Z)]) or not SOLID[W.get(X,g_,Z)]: continue
                d=len(q)-i; Fr(X,g_,Z).sign(0,1,0,['▲ 主線方向',LEG[k],f'約 {round(d/10)*10} 格',''],'spruce',rot16(X,Z,X-dx,Z-dz),glow=True); break
    return n
WAY=[('start',480,400,'拾星村'),('half',545,215,'暖爐丘'),('human',513,22,'王盾城'),('elf',452,-262,'銀葉林'),('angel',300,-430,'曦光天庭'),('dwarf',-28,-470,'鐵砧堡'),('golem',-300,-462,'靜石原'),('delf',-492,-306,'月蝕幽林'),('undead',-530,-22,'長眠沼'),('beast',-470,236,'群嘯叢林'),('orc',-312,446,'血岩寨'),('dragon',-66,548,'燼鱗火山'),('demon',236,458,'焦獄裂谷'),('crown',6,86,'冠都')]
def waystones():
    for k,x,z,n in WAY:
        ok=None
        for r in range(0,14):
            for a in range(0,360,30):
                X,Z=pol(x,z,a,r); g_=ground(X,Z)
                if all(W.get(X+i,g_+j,Z+l)==0 or not SOLID[W.get(X+i,g_+j,Z+l)] for i in(-1,0,1) for l in(-1,0,1,2) for j in(1,2,3,4)) and all(SOLID[W.get(X+i,g_,Z+l)] and ground(X+i,Z+l)==g_ for i in(-1,0,1) for l in(-1,0,1,2)): ok=(X,Z,g_); break
            if ok: break
        if not ok: print('  no waystone',k); continue
        X,Z,g_=ok; F=Fr(X,g_,Z); clear(F,-1,1,-1,1,4,2); F.box(-1,0,-1,1,0,1,'polished_deepslate'); F.set(0,1,0,'chiseled_deepslate'); F.set(0,2,0,'lodestone'); F.set(0,3,0,'amethyst_cluster[facing=up]'); F.sign(0,1,1,['傳送石',n,'',''],'dark_oak',wall='south',glow=True,color='cyan'); F.pt('way.'+k,0,1,2,'north',label=n)
# ---- points of interest
def poi_tower(F,r,rr): tower(F,3,rr.randint(9,13),OLD,None,0,door='south',wood='spruce'); clear(F,-5,8,-5,0,16,5); F.chest(0,1,2,'north',table='chests/simple_dungeon') if False else None
def poi_camp(F,r,rr): fire(F,0,1,0,'spruce'); q=F.sub(-3,0,-8); found(q,0,0,6,6,'coarse_dirt',6,0); tent(q,0,1,0,rr.choice(['green','brown','light_gray','orange']),6); F.set(4,1,-2,'barrel[facing=up]'); F.set(5,1,-2,'barrel[facing=up]'); F.set(5,1,-1,'hay_block')
def poi_cart(F,r,rr): cart(F,-2,1,0,'spruce',rr.choice(['hay_block','melon','barrel[facing=up]'])); F.set(-4,1,2,'barrel[facing=up]'); F.set(-3,1,3,'hay_block'); lamp(F,4,1,3,'spruce_fence','lantern',2)
def poi_shrine(F,r,rr):
    F.box(-2,0,-2,2,0,2,'mossy_stone_bricks'); F.box(-1,1,-1,1,1,1,'stone_bricks'); F.set(0,2,0,'chiseled_stone_bricks'); F.set(0,3,0,'candle[candles=4,lit=true]')
    for a in(-2,2):
        for b in(-2,2): F.box(a,1,b,a,3,b,'mossy_stone_brick_wall')
    hip(F,-1,-1,1,1,4,'stone_brick',1); F.set(0,1,2,'stone_brick_stairs[facing=north]')
def poi_graves(F,r,rr): tombs(F,-4,-4,3,3,3,4,rr.randint(0,99)); F.set(0,1,6,'lantern')
def poi_hut(F,r,rr): house(F.sub(-4,0,-4),8,7,ST0.but(wall='spruce_planks',post='spruce_log',beam='spruce_log',box=None) if r==0 else DW if r==2 else HU3.but(wall='packed_mud',post='acacia_log',beam='acacia_log',roof='acacia',trim='acacia',door='acacia',shut='acacia'),1,'home')
def poi_stones(F,r,rr):
    for k in range(7): x,z=pol(0,0,k*51,5); F.box(x,0,z,x,rr.randint(2,5),z,Mix('mossy_cobblestone',2,'stone',3,'andesite',2))
    F.set(0,0,0,'mossy_stone_bricks'); F.set(0,1,0,'amethyst_cluster[facing=up]')
def poi_statue(F,r,rr): F.box(-2,0,-2,2,1,2,'stone_bricks'); giant(F.sub(0,1,0),9,Mix('stone',3,'andesite',2,'mossy_cobblestone',2),eye='smooth_stone')
def poi_well(F,r,rr): well(F,0,0,0); F.set(3,1,0,'barrel[facing=up]')
def poi_outpost(F,r,rr):
    for a in(-2,2):
        for b in(-2,2): F.box(a,0,b,a,9,b,'spruce_log')
    F.box(-3,7,-3,3,7,3,'spruce_planks'); F.walls(-3,8,-3,3,8,3,'spruce_fence'); hip(F,-2,-2,2,2,11,'spruce',1); [F.box(a,8,b,a,10,b,'spruce_fence') for a in(-3,3) for b in(-3,3)]; F.box(0,1,-2,0,7,-2,'spruce_planks'); [F.set(0,k,-1,'ladder[facing=south]') for k in range(1,8)]; F.set(0,10,0,'lantern[hanging=true]') if F.get(0,11,0) else None; F.set(1,8,1,'barrel[facing=up]')
POI=[poi_camp,poi_shrine,poi_cart,poi_tower,poi_hut,poi_stones,poi_outpost,poi_graves,poi_well,poi_statue]
PN={'poi_camp':'旅人營地','poi_shrine':'路旁小祠','poi_cart':'翻倒的貨車','poi_tower':'廢棄哨塔','poi_hut':'獨居小屋','poi_stones':'立石圈','poi_outpost':'瞭望台','poi_graves':'無主墓地','poi_well':'路邊水井','poi_statue':'無名石像'}
def pois():
    segs=[s for s in sitekit.META['segs']]; rr=random.Random(77); placed=[]; k=0
    for s in segs:
        q=s[1]
        for i in range(36,len(q)-20,14):
            x,z=q[i]
            if near_site(x,z,14) or any(math.hypot(x-a,z-b)<74 for a,b in placed): continue
            dx,dz=q[i+4]-q[i-4]; L=math.hypot(dx,dz)+1e-6
            for s_ in((1,-1) if k%2 else (-1,1)):
                for o in(10,12,14,9):
                    X,Z=round(x-dz/L*o*s_),round(z+dx/L*o*s_)
                    if not free(X,Z,5) or sitekit.META['road'][Z-5+HALF:Z+6+HALF,X-5+HALF:X+6+HALF].any(): continue
                    r,zo,ou=region(X,Z); f=POI[k%len(POI)]; F=Fr(X,ground(X,Z),Z,FR[face_to(X,Z,x,z)])
                    for a in range(-6,7):
                        for b in range(-6,7):
                            g_=ground(X+a,Z+b)
                            for c in range(1,16):
                                i_=W.get(X+a,g_+c,Z+b)
                                if i_ and (IS_LEAF[i_] or not SOLID[i_] or 'log' in NAME[i_] or 'stem' in NAME[i_]): W.put(X+a,g_+c,Z+b,0)
                    f(F,r,rr); placed.append((X,Z)); o_=F.p(0,0,6); W.pts[f'poi.{len(placed):02d}']=dict(x=o_[0],y=ground(o_[0],o_[2])+1,z=o_[2],yaw=0,label=PN[f.__name__]); k+=1; break
                else: continue
                break
    print('  pois',len(placed))
# wild hunting grounds used by the main quest
WILD=[('bandit',452,-128,'盜匪營地'),('spider',505,-222,'霧蛛窩'),('slime',540,350,'史萊姆草坡'),('bog',-500,-70,'泥沼'),('hunt',-430,300,'熔鬃獸獵場'),('scorch',-170,500,'焦土'),('imp',215,430,'小惡魔巢穴')]
def wild():
    for n,x,z,lab in WILD:
        best=None
        for r in range(0,44,3):
            for a in range(0,360,30):
                X,Z=pol(x,z,a,r)
                if free(X,Z,7) and not near_site(X,Z,2) and not sitekit.META['road'][Z-7+HALF:Z+8+HALF,X-7+HALF:X+8+HALF].any(): best=(X,Z); break
            if best: break
        if not best: print('  no wild spot',n); continue
        X,Z=best; rr=random.Random(X)
        for a in range(-9,10):
            for b in range(-9,10):
                if math.hypot(a,b)<9:
                    g_=ground(X+a,Z+b)
                    for c in range(1,26):
                        i_=W.get(X+a,g_+c,Z+b)
                        if i_ and (IS_LEAF[i_] or not SOLID[i_] or 'log' in NAME[i_] or 'stem' in NAME[i_]): W.put(X+a,g_+c,Z+b,0)
        if n=='bandit': camp(X,Z,'black',3,7,X)
        elif n in('spider','hunt','bog'):
            g_=ground(X,Z); ell(Fr(X,g_,Z-5),0,0,0,5,4,4,Mix('mossy_cobblestone',3,'stone',3,'andesite',2)); ell(Fr(X,g_,Z-4),0,0,0,3,2.6,4,'air',ymin=1); [Fr(X,g_,Z).set(rr.randint(-5,5),1,rr.randint(1,6),'bone_block[axis=x]') for _ in range(4)]
        elif n in('imp','scorch'): g_=ground(X,Z); F=Fr(X,g_,Z); disc(F,0,0,0,3,'magma_block'); [F.box(*pol(0,0,a,5)[:1],1,pol(0,0,a,5)[1],pol(0,0,a,5)[0],rr.randint(1,4),pol(0,0,a,5)[1],'blackstone') for a in range(0,360,60)]
        elif n=='frost': g_=ground(X,Z); F=Fr(X,g_,Z); [line(F,(*pol(0,0,a,5)[:1],0,pol(0,0,a,5)[1]),(*pol(0,0,a,6)[:1],rr.randint(3,6),pol(0,0,a,6)[1]),'packed_ice',.6) for a in range(0,360,72)]
        W.pts['wild.'+n]=dict(x=X,y=ground(X,Z)+1,z=Z,yaw=0,label=lab)
        for k in range(8):
            xx,zz=pol(X,Z,k*45+10,6.5); g_=ground(xx,zz)
            if W.get(xx,g_+1,zz)==0 and W.get(xx,g_+2,zz)==0 and SOLID[W.get(xx,g_,zz)]: W.mob.setdefault(n,[]).append((xx,g_+1,zz))

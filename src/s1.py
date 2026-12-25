"""Act 1 sites: start village, mill, halfling village, human castle, inn, elf forest, king tree, angel isles"""
from sitekit import *
RACE=['人類','精靈','獸人','矮人','不死族','惡魔族','天使族','龍裔','獸裔','暗精靈','半身人','魔像族']
RSK=['不屈戰意','疾風祝福','狂戰怒吼','山脈壁壘','靈魂汲取','煉獄爆發','聖光庇佑','龍翼覺醒','獵獸突襲','暗影帷幕','幸運閃避','大地震盪']
RCOL=['blue','lime','orange','light_gray','green','red','white','black','brown','purple','yellow','gray']
RBLK=[('polished_andesite','blue_glazed_terracotta','lantern'),('mossy_stone_bricks','stripped_birch_log','azalea'),('red_sandstone','bone_block','campfire'),('polished_deepslate','waxed_cut_copper','anvil'),('mud_bricks','bone_block','skeleton_skull'),('nether_bricks','magma_block','wither_skeleton_skull'),('smooth_quartz','gold_block','candle[candles=4,lit=true]'),('polished_blackstone','red_nether_bricks','dragon_head'),('stripped_jungle_log','hay_block','decorated_pot'),('purpur_block','amethyst_block','soul_lantern'),('bricks','barrel[facing=up]','cake'),('smooth_stone','iron_block','carved_pumpkin')]
TAL=[('烈焰系','magma_block','shroomlight'),('暗黑系','obsidian','crying_obsidian'),('武器系','polished_andesite','iron_block'),('科技系','waxed_cut_copper','redstone_lamp[lit=true]'),('自然系','moss_block','verdant_froglight'),('宿儺系','nether_bricks','red_nether_bricks'),('赤血操術系','red_concrete','redstone_block'),('刺客系','black_concrete','gray_glazed_terracotta'),('野獸系','stripped_jungle_log','bone_block'),('風獵者之道','white_terracotta','target'),('冰霜系','packed_ice','blue_ice'),('雷霆系','waxed_oxidized_copper','yellow_glazed_terracotta'),('大地守衛系','mud_bricks','chiseled_tuff_bricks'),('聖光系','quartz_pillar','sea_lantern'),('獵人・念能力','green_terracotta','emerald_block'),('死靈法師系','deepslate_tiles','bone_block'),('養雞大師','hay_block','yellow_wool')]
ST0=S(wall='white_terracotta',post='stripped_oak_log',beam='stripped_oak_log',roof='spruce',trim='dark_oak',stone1=True,box=('potted_poppy','potted_dandelion','potted_azure_bluet','potted_cornflower'))
ST0b=ST0.but(wall='birch_planks',post='spruce_log',beam='spruce_log',roof='dark_oak',trim='spruce',carpet='blue',bed='blue'); ST0c=ST0.but(wall='yellow_terracotta',post='dark_oak_log',beam='dark_oak_log',roof='mangrove',trim='dark_oak',carpet='orange',bed='orange')
PAVE=Mix('stone_bricks',5,'polished_andesite',2,'cobblestone',2,'mossy_stone_bricks',1,'cracked_stone_bricks',1); PATH=Mix('dirt_path',6,'coarse_dirt',2,'gravel',2,'cobblestone',1)
def dummy(F,x,z):
    F.set(x,1,z,'oak_fence'); F.set(x,2,z,'hay_block'); F.set(x-1,2,z,'oak_fence'); F.set(x+1,2,z,'oak_fence'); F.set(x,3,z,'carved_pumpkin[facing=south]')
def start():
    cx,cz=495,405; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); w=W
    walk([(cx,cz-14),(cx,336)],2.6,PAVE); R1=ring(cx,cz,33,60); walk(R1,1.7,PATH)
    for a in(90,180,270): walk([pol(cx,cz,a,14),pol(cx,cz,a,33)],1.8,PATH)
    paint(cx-19,cz-19,cx+19,cz+19,lambda x,z:math.hypot(x-cx,z-cz)<=17.6,PAVE); 
    for k in range(64):
        x,z=pol(0,0,k*5.625,17.6); F.set(x,0,z,'polished_andesite')
    # star pool
    for x in range(-8,9):
        for z in range(-8,9):
            d=math.hypot(x,z)
            if d<=7.3:
                for k in range(-3,1): F.set(x,k,z,'water' if k>-3 else 'smooth_stone')
                if d<3: F.set(x,0,z,Mix('polished_deepslate',2,'deepslate',2,'moss_block',1)); F.set(x,-1,z,'deepslate'); F.set(x,-2,z,'deepslate')
            elif d<=8.4: F.set(x,0,z,'stone_bricks'); F.set(x,1,z,'stone_brick_slab' if (x+z)%4 else 'chiseled_stone_bricks')
    F.box(-1,-2,-1,1,-2,1,'iron_block'); F.set(0,-1,0,'beacon'); 
    for k in range(0,6): F.set(0,k,0,'light_blue_stained_glass' if k<5 else 'white_stained_glass')
    for a,b,h in((1,0,4),(-1,0,3),(0,1,3),(0,-1,5),(1,1,2),(-1,-1,2),(2,0,1),(0,2,1),(-1,1,1)):
        for k in range(0,h+1): F.set(a,k,b,'amethyst_block' if (a+b+k)%3 else 'sea_lantern')
        F.set(a,h+1,b,'amethyst_cluster[facing=up]')
    for k in range(12):
        x,z=pol(0,0,k*30+15,15.4); r=rot16(x,z,0,0); pole(F,x,1,z,RCOL[k],4,'dark_oak_fence') ; F.banner(x,5,z,RCOL[k],(),r); F.set(x,0,z,'chiseled_stone_bricks')
        x,z=pol(0,0,k*30,12.6)
        if k%3: F.set(x,1,z,f'spruce_stairs[facing={OPP[face_to(x,z,0,0)]}]')
    for a in(45,135,225,315): x,z=pol(0,0,a,10.6); lamp(F,x,1,z,'dark_oak_fence','lantern',3)
    F.pt('spawn',0,1,12,'north'); F.pt('npc.elder',3,1,9,'south',label='燈伯')
    # ---- race hall (west)
    H=Fr(cx-40,y,cz,0); RR=14
    for x in range(-RR-1,RR+2):
        for z in range(-RR-1,RR+2):
            d=math.hypot(x,z)
            if d<=RR+.4: found(H,x,z,x,z,'stone_bricks'); H.set(x,0,z,'smooth_stone' if d>11 else ('polished_diorite' if (x+z)%2 else 'polished_andesite')); H.box(x,1,z,x,12,z,'air')
            if RR-.6<d<=RR+.4: H.set(x,0,z,'stone_bricks'); H.set(x,7,z,'stripped_dark_oak_log[axis=x]' if abs(z)>abs(x) else 'stripped_dark_oak_log[axis=z]')
    for k in range(16):
        x,z=pol(0,0,k*22.5+11.25,RR-.2); H.box(x,1,z,x,6,z,'stripped_dark_oak_log'); H.set(x,1,z,'chiseled_stone_bricks')
        if not(60<(k*22.5+22.5)%360<120):
            for b in range(1,9):     # low wall between columns, open on the east
                xx,zz=pol(0,0,k*22.5+11.25+b*2.5,RR-.2)
                if H.get(xx,1,zz)==0: H.set(xx,1,zz,'stone_brick_wall')
    for k in range(9): q=RR+1.4-k*1.7; disc(H,0,8+k,0,q,'dark_prismarine' if k%3 else 'prismarine_bricks',max(-1,q-2.4))
    H.set(0,17,0,'lightning_rod'); H.set(0,16,0,'sea_lantern'); 
    for k in range(4): x,z=pol(0,0,k*90+45,6); H.set(x,11,z,'chain'); H.set(x,10,z,'chain'); H.set(x,9,z,'chain'); H.set(x,8,z,'lantern[hanging=true]')
    for k in range(16):
        x,z=pol(0,0,k*22.5,10.4)
        if k<len(RACE):
            a,b,c=RBLK[k]; H.set(x,1,z,a); H.set(x,2,z,b); H.set(x,3,z,c); nm,sub,co=RACE[k],RSK[k],RCOL[k]
        else: H.set(x,1,z,'smooth_stone'); H.set(x,2,z,'chiseled_stone_bricks'); nm,sub,co='（預留）','',None
        sx,sz=pol(0,0,k*22.5,9.2)
        if (sx,sz)==(x,z): sx,sz=pol(0,0,k*22.5,8.6)
        H.sign(sx,1,sz,['','【'+nm+'】',sub,''],'dark_oak',rot16(sx,sz,0,0),glow=True,color='yellow'); X=H.p(sx,1,sz); ex,ez=pol(0,0,k*22.5,7.4)
        H.pt(f'race.{k+1:02d}',ex,1,ez,face_to(ex,ez,x,z),label=nm)
    H.set(0,1,0,'lodestone')
    for k in range(16): x,z=pol(0,0,k*22.5+11.25,12.4); H.set(x,6,z,'lantern[hanging=true]') if H.get(x,7,z) else H.set(x,0,z,'sea_lantern'); x,z=pol(0,0,k*22.5+11.25,7); H.set(x,0,z,'sea_lantern') if k%2 else None
    H.lectern(3,1,0,'east','命運殿',['十二座基座，十二個種族。\n\n你從哪裡來，決定別人怎麼看你。\n你往哪裡去，由你自己決定。','命運殿留了四個空位。\n\n燈伯說：「世界還沒數完它的孩子。」']); H.pt('npc.keeper',5,1,-2,'east',label='記錄員小蘭')
    # ---- talent steles (east)
    T_=Fr(cx+40,y,cz,0)
    paint(cx+24,cz-17,cx+57,cz+17,lambda x,z:math.hypot(x-cx-40,z-cz)<=15.4,Mix('grass_block',6,'moss_block',2)); walk(ring(cx+40,cz,8.6,40),1.1,PATH); walk([(cx+17,cz),(cx+32,cz)],1.6,PATH)
    for k in range(20):
        a=k*18-81; x,z=pol(0,0,a,12.4); 
        if k<len(TAL): n,b1,b2=TAL[k]
        else: n,b1,b2='（預留）','smooth_stone','chiseled_stone_bricks'
        T_.set(x,1,z,'polished_deepslate'); T_.set(x,2,z,b1); T_.set(x,3,z,b2); T_.set(x,4,z,'deepslate_tile_slab'); sx,sz=pol(0,0,a,10.9)
        if (sx,sz)==(x,z): sx,sz=pol(0,0,a,10.2)
        T_.sign(sx,1,sz,['星碑',n,'',''],'dark_oak',rot16(sx,sz,0,0),glow=True,color='cyan'); ex,ez=pol(0,0,a,9.4); T_.pt(f'talent.{k+1:02d}',ex,1,ez,face_to(ex,ez,x,z),label=n)
    T_.pt('talent.garden',-7,1,0,'east',label='星碑園')
    disc(T_,0,0,0,4,'water'); disc(T_,0,0,0,5,'mossy_stone_bricks',4); disc(T_,0,1,0,5,'mossy_stone_brick_slab',4.2)
    for k in range(0,5): T_.set(0,k-1,0,'chiseled_deepslate' if k<3 else 'amethyst_block')
    T_.set(0,4,0,'end_rod'); 
    for a in(45,135,225,315): x,z=pol(0,0,a,6.9); lamp(T_,x,1,z,'dark_oak_fence','soul_lantern',2)
    # ---- buildings
    e=lot(cx+17,cz-30,11,9,'south'); house(e,11,9,ST0b,2,'library',jetty=1); e.lectern(5,1,4,'south','給新來的孩子',['三十年前，天上的王冠碎了。\n\n那晚掉下來的不只是星星，還有你們。','十二個種族的嬰兒，躺在同一個坑裡哭。\n\n我一個也分不出誰是誰的敵人。','所以這村子沒有旗。\n如果你看見旗，那是掛來提醒你們：外面的人還在打。\n\n——燈伯'])
    ob=Fr(*e.p(13,0,3),0); tower(ob,4,11,ST0.but().base,None,0,'spruce_planks',cren=False,door='south'); dome(ob,0,11,0,5,'waxed_weathered_copper',5); ob.box(0,14,0,0,14,-5,'air'); line(ob,(0,13,1),(0,17,-5),'gold_block',0); ob.set(0,12,1,'lodestone')
    i=lot(cx-18,cz-31,15,10,'south'); house(i,15,10,ST0,2,'inn',jetty=1); i.sign(5,2,11,['流星旅店'],'spruce',wall='south') if False else None
    s=lot(cx-22,cz+31,11,8,'north'); house(s,11,8,ST0.but(wall='cobblestone',shut=None),1,'smith')
    o=lot(cx+18,cz+33,17,10,'north'); house(o,17,10,ST0c,2,'home',jetty=1)
    for (a,r,ww,dd,fl,stl) in((330,48,9,8,1,ST0b),(305,47,8,7,2,ST0c),(236,49,9,7,1,ST0),(212,50,8,8,2,ST0b),(160,49,9,7,1,ST0c),(58,49,9,8,2,ST0),(33,50,8,7,1,ST0c)):
        x,z=pol(cx,cz,a,r); h=lot(x,z,ww,dd,face_to(x,z,cx,cz)); house(h,ww,dd,stl,fl,'home')
    # stalls, well, props on the plaza edge
    stall(Fr(cx-14,y,cz-21,0),0,0,0,'red','white'); stall(Fr(cx+9,y,cz+24,2),0,0,0,'yellow','white'); well(F,-21,0,17); cart(F,-27,1,19); 
    # chicken yard: the star that fell into a coop
    K=Fr(cx-4,y,cz+46,0); paint(cx-13,cz+38,cx+10,cz+56,lambda x,z:True,Mix('grass_block',3,'coarse_dirt',2,'dirt_path',1))
    K.walls(-9,1,-7,12,1,9,'spruce_fence'); K.box(0,1,-7,1,1,-7,'air'); K.set(0,1,-7,'spruce_fence_gate[facing=north]'); K.set(1,1,-7,'spruce_fence_gate[facing=north]')
    c=Fr(cx-11,y,cz+46,0); house(c,7,6,ST0.but(wall='spruce_planks',post='spruce_log',beam='spruce_log',shut=None),1,'none',chimney=False,loft=False); 
    for a in range(1,6): c.set(a,1,1,'hay_block'); c.set(a,2,1,'white_carpet') if a%2 else None
    disc(K,6,0,2,3,'farmland[moisture=7]'); K.set(6,1,2,'yellow_glazed_terracotta'); K.set(6,2,2,'lantern'); K.set(6,0,2,'glowstone')
    K.sign(4,1,-5,['有一顆流星','掉進了雞舍。','從此牠們','不太對勁。'],'oak',0); K.pt('npc.chicken',3,1,-1,'north',label='雞農阿咕')
    for a,b in((-2,3),(9,6),(2,6)): K.set(a,1,b,'hay_block')
    # training field (south-east)
    tx,tz=cx+46,cz+32; U=Fr(tx,y,tz); paint(tx-13,tz-13,tx+13,tz+13,lambda x,z:math.hypot(x-tx,z-tz)<=11.5,Mix('coarse_dirt',4,'dirt_path',3,'packed_mud',1))
    for k in range(72):
        x,z=pol(0,0,k*5,12)
        if not(300<k*5<330): U.set(x,0,z,'coarse_dirt'); U.set(x,1,z,'spruce_fence')
    for a,b in((-6,-5),(0,-7),(6,-5)): dummy(U,a,b)
    for a in(-1,0,1): U.set(a+5,1,8,'hay_block'); U.set(a+5,2,8,'target') if a==0 else None
    U.set(-8,1,4,'grindstone[face=floor]'); U.set(-8,1,2,'barrel[facing=up]'); lamp(U,9,1,0,'spruce_fence','lantern',3); lamp(U,-4,1,9,'spruce_fence','lantern',3)
    U.pt('npc.trainer',-5,1,-1,'north',label='教頭老鐵'); 
    for a,b in((0,2),(4,-1),(-2,5),(5,3),(2,-4),(-5,3)): U.mob('training',a,1,b)
    # farms
    f=Fr(cx-46,y,cz+30); farm(f,-8,0,-5,5,6,'wheat'); farm(f,-8,0,9,5,16,'carrots') if ground(cx-50,cz+44)==y else None; lamp(f,7,1,0)
    for a,b in((-10,0),(-9,1),(-10,1)): f.set(a,1,b,'hay_block')
    # palisade + north gate
    P_=Fr(cx,y,cz); ringwall(P_,62,3,Mix('stripped_spruce_log',5,'spruce_log',3),gates=((0,6),(128,26)),jag=True)
    for s_ in(-1,1):
        g=Fr(cx+s_*8,ground(cx+s_*8,cz-60),cz-60); tower(g,3,10,Mix('stone_bricks',4,'cobblestone',3,'mossy_stone_bricks',2),'dark_oak_planks',6,door='south',cren=False)
    gy=ground(cx,cz-60); g=Fr(cx,gy,cz-60); g.box(-5,7,-1,5,7,1,'spruce_planks'); g.box(-5,8,-1,5,8,-1,'spruce_fence'); g.box(-5,8,1,5,8,1,'spruce_fence'); g.box(-5,6,0,5,6,0,'stripped_spruce_log[axis=x]'); g.banner(0,6,1,'light_blue',(),wall='south'); g.banner(0,6,-1,'light_blue',(),wall='north'); g.set(-3,5,0,'lantern[hanging=true]'); g.set(3,5,0,'lantern[hanging=true]')
    g.sign(5,1,4,['← 拾星村','','老磨坊 →','往北沿路走'],'spruce',8,glow=True); g.pt('gate.start',0,1,-6,'north'); g.pt('npc.guard',4,1,2,'south',label='守門人阿盾')
    link_doors(R1,1.0,PATH,22); link_doors([(cx,cz-14),(cx,cz-60)],1.0,PATH,16)
    for k in range(0,360,30): x,z=pol(cx,cz,k+8,36); lamp(Fr(x,ground(x,z),z),0,1,0,'spruce_fence','lantern',3) if W.get(x,ground(x,z)+1,z)==0 else None
    rr=random.Random(5); oaks=TR.bank(TR.oak,4,60)+TR.bank(TR.cherry,2,61)
    for a,r in((15,26),(350,42),(285,28),(75,26),(105,27),(255,28),(190,24),(170,27),(125,40),(140,55),(225,38),(345,56),(20,56),(95,58),(272,58)):
        x,z=pol(cx,cz,a,r)
        if all(W.get(x+i,ground(x,z)+1,z+j)==0 for i in(-1,0,1) for j in(-1,0,1)): TR.stamp(W.A,None,x,ground(x,z)+1,z,rr.choice(oaks))
def grass(cx,cz,r,kinds,p=.2):
    rr=random.Random(cx*7+cz); gs={B('grass_block'),B('moss_block'),B('podzol'),B('mycelium')}
    for x in range(cx-r,cx+r+1):
        for z in range(cz-r,cz+r+1):
            if math.hypot(x-cx,z-cz)<=r and rr.random()<p:
                y=ground(x,z)
                if W.get(x,y,z) in gs and W.get(x,y+1,z)==0: W.put(x,y+1,z,B(rr.choice(kinds)))
OLD=Mix('cobblestone',5,'mossy_cobblestone',3,'stone_bricks',2,'cracked_stone_bricks',2,'mossy_stone_bricks',2)
def mill():
    cx,cz=448,292; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear()
    M_=Fr(cx-6,y,cz-5); r0=6
    for k in range(0,19):
        q=r0-k*.11; disc(M_,0,k,0,q,OLD if k<6 else 'white_terracotta',q-1.3); 
        if k in(6,12): disc(M_,0,k,0,q-1,'spruce_planks'); disc(M_,0,k,0,q,'stripped_spruce_log[axis=y]',q-1.2)
        elif k>0: disc(M_,0,k,0,q-1.3,'air')
        else: disc(M_,0,k,0,q,'spruce_planks')
    for x in range(-6,7):
        for z in range(-6,7):
            if math.hypot(x,z)<=6.2: found(M_,x,z,x,z,'cobblestone',10,-1)
    cone(M_,0,19,0,5.6,7,'dark_oak_planks',tip=None); M_.set(0,1,6,'air'); M_.door(0,1,6,'north','spruce'); M_.set(0,3,6,'spruce_planks')
    for a,b in((5,0),(-5,0),(0,-5)): M_.set(a,9,b,'glass_pane'); M_.set(a,10,b,'glass_pane'); M_.set(a,15,b,'glass_pane')
    for k in range(1,13): M_.set(0,k,-5,'air'); M_.set(0,k,-4 if k<13 else -4,'ladder[facing=south]') 
    M_.box(0,1,-5,0,13,-5,'spruce_planks'); M_.set(0,17,5,'stripped_spruce_log[axis=z]'); M_.set(0,17,6,'stripped_spruce_log[axis=z]'); M_.set(0,17,7,'stripped_spruce_log[axis=z]')
    for i_,(dx,dy) in enumerate(((1,0),(0,1),(-1,0),(0,-1))):     # sails, one torn
        px,py=-dy,dx
        for k in range(1,12):
            M_.set(dx*k,17+dy*k,7,'stripped_spruce_log[axis=x]' if dx else 'stripped_spruce_log[axis=y]')
            if k>2:
                for q in(1,2):
                    if i_==2 and (k*5+q*3)%4<2: continue
                    M_.set(dx*k+px*q,17+dy*k+py*q,7,'white_wool' if k%4 else 'spruce_planks')
    M_.set(2,1,-2,'hay_block'); M_.set(-2,1,-3,'hay_block'); M_.set(-2,2,-3,'hay_block'); M_.set(0,1,0,'smooth_stone'); M_.set(0,2,0,'smooth_stone_slab'); M_.set(2,1,2,'barrel[facing=up]'); M_.set(0,5,0,'lantern[hanging=true]'); M_.set(0,11,0,'lantern[hanging=true]')
    # ruined barn + cellar stairs
    b=Fr(cx+4,y,cz-10); found(b,0,0,10,12,'cobblestone'); b.box(0,0,0,10,0,12,Mix('coarse_dirt',4,'spruce_planks',3,'gravel',1)); clear(b,0,1,0,10,9,12)
    for x in(0,5,10):
        for z in(0,4,8,12): 
            for k in range(1,6 if (x+z)%3 else 3): b.set(x,k,z,'spruce_log')
    for x in range(11):
        for z in range(13):
            if x in(0,10) or z in(0,12):
                for k in range(1,5):
                    if b.get(x,k,z)==0 and W.rng.random()<(.8-.14*k) and not(z==12 and 3<x<8): b.set(x,k,z,'spruce_planks')
    for i in range(6):
        for z in range(-1,14):
            if W.rng.random()<.72-(z>7)*.35: b.set(-1+i,5+i,z,'dark_oak_stairs[facing=east]')
            if W.rng.random()<.6-(z>5)*.35: b.set(11-i,5+i,z,'dark_oak_stairs[facing=west]')
    for p in((2,1,2),(2,2,2),(3,1,2),(8,1,3),(8,1,10)): b.set(*p,'hay_block')
    d=Dig(b); d.mat('c',OLD,Mix('cobblestone',3,'gravel',2,'packed_mud',2)); d.mat('b',Mix('stone_bricks',5,'cracked_stone_bricks',3,'mossy_stone_bricks',2),Mix('stone_bricks',3,'polished_andesite',3,'cracked_stone_bricks',1),'spruce_planks')
    e=d.stair(5,0,11,'north',21,1,'c','cobblestone'); fy=e[1]      # ends at z=-10
    d.tube([(5,fy,-10),(5,fy,-11)],1.4,4,'c'); d.hall(-2,fy,-22,12,-11,6,'c'); d.tube([(12,fy,-17),(22,fy,-17),(22,fy,-24)],1.5,4,'c'); d.hall(14,fy,-36,30,-25,6,'b'); d.tube([(14,fy,-31),(6,fy-2,-31)],1.6,4,'c'); d.hall(-14,fy-2,-40,5,-23,8,'b')
    d.build(skip_top=1)
    for x,z in((0,-20),(0,-19),(1,-20),(10,-13),(10,-20),(11,-20),(16,-34),(17,-34),(28,-27),(28,-34)): b.set(x,fy,z,'barrel[facing=up]'); b.set(x,fy+1,z,'barrel[facing=up]') if (x+z)%2 else None
    for x,z in((2,-16),(8,-16)): b.box(x,fy,z,x,fy+5,z,'spruce_log'); b.set(x+1,fy+2,z,'wall_torch[facing=east]'); b.set(x-1,fy+2,z,'wall_torch[facing=west]')
    for x,z in((18,-28),(26,-28),(18,-33),(26,-33)): b.box(x,fy,z,x,fy+5,z,'stripped_spruce_log'); b.set(x,fy+2,z+1,'wall_torch[facing=south]')
    d.lights(6,only='c'); d.lights(7,only='b',chain=1); d.ambient(12,6)
    b.set(22,fy,-31,'cartography_table'); b.lectern(22,fy,-33,'south','無面斥候的命令',['目標：暖爐丘。\n\n穿上不死族的盔甲去燒糧倉，再穿上王盾城的盔甲從西邊撤。\n\n讓他們去猜。','不要留屍體。\n我們本來就沒有。'])
    by=fy-2
    for x,z in((-10,-36),(0,-36),(-10,-27),(0,-27)): b.box(x,by,z,x,by+7,z,'stone_bricks')
    for x,z in((-10,-35),(0,-35),(-10,-28),(0,-28)): b.set(x,by+3,z,'soul_wall_torch[facing=south]' if z==-35 else 'soul_wall_torch[facing=north]')
    b.chest(-13,by,-32,'east',table='chests/simple_dungeon'); lift(b,d,-12,-25,by,0,'east')
    b.pt('boss.mill',-9,by,-31,'east'); b.pt('dungeon.mill',5,1,14,'north'); b.pt('arena.mill',3,by,-31,'west')
    for x,z in((3,-14),(9,-18),(6,-20),(0,-13)): b.mob('mill',x,fy,z)
    for x,z in((20,-27),(24,-30),(16,-30),(28,-31)): b.mob('mill',x,fy,z)
    walk([(b.p(5,0,13)[0],b.p(5,0,13)[2]),(448,318)],1.5,PATH); walk([(448,318),(437,296),(448,268)],1.8,PATH)
    f=Fr(cx-24,y,cz+2); farm(f,0,0,0,9,11,'wheat') if abs(ground(cx-20,cz+6)-y)<2 else None
    F.sign(6,1,12,['老磨坊','','牆上有字：','「底下有聲音」'],'spruce',0,glow=True)
def burrow(F,r=6,st=ST0,big=False,door='spruce',front='bricks',rng=R_,wallm=None):
    """hill house, door to local south. origin = centre at ground"""
    ry=r*.82; zf=int(r*.55)
    for x in range(-r-1,r+2):
        for z in range(-r-1,zf+1):
            for k in range(0,math.ceil(ry)+1):
                q=(x/(r+.6))**2+(k/(ry+.4))**2+(z/(r+.4))**2
                if q<=1: 
                    up=(x/(r+.6))**2+((k+1)/(ry+.4))**2+(z/(r+.4))**2
                    F.set(x,k,z,'grass_block' if up>1 else 'dirt')
                    if up>1 and rng.random()<.4: F.set(x,k+1,z,rng.choice(['short_grass','dandelion','poppy','azure_bluet','short_grass','short_grass']))
    ri=r-2; hi=4 if not big else 6
    for x in range(-ri,ri+1):
        for z in range(-ri,zf):
            if math.hypot(x,z)<=ri+.2:
                F.set(x,0,z,'spruce_planks' if not big else Mix('spruce_planks',1,'stripped_spruce_log[axis=x]',1)); F.set(x,-1,z,'dirt')
                for k in range(1,hi): F.set(x,k,z,'air')
                F.set(x,hi,z,'stripped_oak_log[axis=x]')
    w=ri+(1 if not big else 2)
    for x in range(-w,w+1):
        hh=round(math.sqrt(max(0,1-(x/(w+.8))**2))*(hi+1.2))
        for k in range(0,hh+1): F.set(x,k,zf,front if (k<=1 or abs(x)==w) else 'stripped_spruce_log[axis=y]' if (abs(x) in(2,5,8) ) else (wallm or 'yellow_terracotta')); 
        F.set(x,hh+1,zf,'spruce_slab'); F.set(x,hh+1,zf+1,'spruce_slab')
        for k in range(1,hh+1): F.set(x,k,zf+1,'air'); F.set(x,k,zf+2,'air')
    for a,b in((-1,1),(1,1),(-1,2),(1,2),(-1,3),(0,3),(1,3)): F.set(a,b,zf,'stripped_dark_oak_log[axis=y]')
    F.set(0,1,zf,'air'); F.door(0,1,zf,'north',door)
    for s_ in(-1,1): 
        for a in([3,4] if not big else [3,4,6,7]): 
            if a<w: F.set(s_*a,2,zf,'yellow_stained_glass_pane'); F.set(s_*a,3,zf,'yellow_stained_glass_pane') if big else None; F.set(s_*a,1,zf+1,rng.choice(['potted_poppy','potted_dandelion','potted_orange_tulip','lantern']))
    F.set(0,0,zf+1,'stone_bricks'); F.set(0,0,zf+2,'stone_bricks')
    cxx=ri-1; F.box(cxx,hi,-1,cxx,math.ceil(ry)+2,-1,'bricks'); F.set(cxx,math.ceil(ry)+3,-1,'campfire')
    F.bed(-ri+1,1,0,'north',rng.choice(['red','yellow','green','orange'])); F.set(0,hi-1,-1,'lantern[hanging=true]'); F.set(ri-1,1,0,'smoker[facing=west,lit=true]'); F.set(ri-1,1,1,'barrel[facing=up]'); F.set(1,1,-ri+1,'oak_fence'); F.set(1,2,-ri+1,'oak_pressure_plate'); F.set(2,1,-ri+1,'oak_stairs[facing=east]'); F.set(0,1,-ri+1,'oak_stairs[facing=west]'); F.set(-1,1,-ri+1,'bookshelf'); F.chest(-ri+2,1,-1,'south')
    for x in(0,1): F.set(x,1,0,'yellow_carpet')
    X=F.p(0,0,zf+3); DOORS.append((X[0],X[2]))
def half():
    cx,cz=560,185; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear()
    R1=ring(cx,cz,22,50); 
    walk(R1,1.5,PATH); walk([(cx-20,cz+47),(cx-12,cz+19)],2.2,PATH); walk([(cx,cz-50),(cx,cz-22)],2.2,PATH)
    # party tree
    t=TR.bigoak(random.Random(4),h=15,n=8,br=4.6); tree(F,0,1,0,t); rr=random.Random(3)
    for k in range(14):
        a,r=rr.random()*360,rr.uniform(3,8); x,z=pol(0,0,a,r); 
        for yy in range(24,3,-1):
            i=F.get(x,yy,z)
            if i and IS_LEAF[i] and F.get(x,yy-1,z)==0:
                n=rr.randint(1,4)
                for q in range(1,n): F.set(x,yy-q,z,'chain')
                F.set(x,yy-n,z,'lantern[hanging=true]'); break
    for a in range(0,360,45):
        x,z=pol(0,0,a+20,12); s=F.sub(x,0,z,0)
        for q in(-1,0,1): s.set(q,1,0,'spruce_slab[type=top]'); s.set(q,1,-1,'spruce_stairs[facing=north]'); s.set(q,1,1,'spruce_stairs[facing=south]')
        s.set(0,2,0,rr.choice(['cake','potted_red_tulip','candle[candles=3,lit=true]','melon'])); s.set(1,2,0,'decorated_pot') if a%90 else None
    F.set(0,1,-4,'jukebox'); F.set(2,1,-4,'note_block'); F.banner(-4,1,4,'yellow',(),0)
    # burrows
    for a,r,q,c in((0,40,6,'bricks'),(38,39,6,'mud_bricks'),(72,42,7,'bricks'),(108,38,6,'stone_bricks'),(142,41,6,'mud_bricks'),(214,41,7,'bricks'),(250,39,6,'mud_bricks'),(322,40,6,'stone_bricks')):
        if a==0: a=-14
        x,z=pol(cx,cz,a,r); f=face_to(x,z,cx,cz); burrow(Fr(x,ground(x,z),z,FR[f]),q,front=c,door=rr.choice(['oak','spruce','mangrove','birch','cherry']),rng=rr,wallm=rr.choice(['yellow_terracotta','birch_planks','white_terracotta','light_gray_terracotta','oak_planks']))
    g=Fr(cx-39,y,cz-4,FR['east']); burrow(g,12,big=True,door='dark_oak',front='bricks',rng=rr); g.sign(2,2,8,['暖爐丘','鎮長的家','請先擦腳'],'spruce',wall='south') if False else None
    g.set(0,1,-8,'campfire'); g.walls(-1,1,-9,1,1,-7,'bricks'); g.set(0,1,-7,'campfire'); g.box(-1,2,-9,1,5,-9,'bricks'); g.box(-4,1,-4,4,1,-3,'air'); 
    for q in(-3,-2,-1,0,1,2,3): g.set(q,1,-3,'spruce_slab[type=top]'); g.set(q,1,-2,'spruce_stairs[facing=south]'); g.set(q,1,-4,'spruce_stairs[facing=north]')
    g.set(-5,5,0,'lantern[hanging=true]'); g.set(5,5,0,'lantern[hanging=true]'); F.pt('npc.mayor',-24,1,-4,'east',label='鎮長波波')
    # market, pond, gardens
    stall(Fr(cx+13,y,cz-21),0,0,0,'orange','white'); stall(Fr(cx-18,y,cz-24),0,0,0,'lime','white'); stall(Fr(cx+20,y,cz+18,2),0,0,0,'yellow','brown')
    for x in range(24,41):
        for z in range(-6,9):
            if ((x-32)/7.4)**2+((z-1)/6)**2<1+.2*math.sin(x+z): F.box(x,-2,z,x,-1,z,'clay'); F.set(x,-1,z,'water'); F.set(x,0,z,'water'); clear(F,x,1,z,x,2,z); (F.set(x,1,z,'lily_pad') if rr.random()<.14 else None)
    for x in range(23,42): q=1+(1 if 27<x<37 else 0); F.box(x,q,1,x,q,2,'spruce_slab' if 25<x<39 else 'spruce_slab'); 
    for x in(27,37): F.box(x,1,1,x,1,2,'spruce_planks'); 
    for x in range(26,39,3): F.set(x,2 if 27<x<37 else 1,0,'spruce_fence') ; 
    for (a,r,c) in((165,30,'carrots'),(195,30,'potatoes'),(20,30,'wheat')):
        x,z=pol(cx,cz,a,r); q=Fr(x-4,y,z-3); farm(q,0,0,0,8,6,c,border='stripped_spruce_log') if W.get(x,y+1,z)==0 and W.get(x-4,y+1,z-3)==0 and W.get(x+4,y+1,z+3)==0 else None
    link_doors(R1,1.0,PATH,30)
    for k in range(0,360,36): x,z=pol(cx,cz,k+10,25); lamp(Fr(x,ground(x,z),z),0,1,0,'spruce_fence','lantern',2) if W.get(x,ground(x,z)+1,z)==0 else None
    for a,b in((-28,-26),(27,-24),(-30,22),(30,28),(8,44),(14,46)): tree(Fr(cx+a,ground(cx+a,cz+b),cz+b),0,1,0,TR.oak(rr)) if W.get(cx+a,ground(cx+a,cz+b)+1,cz+b)==0 else None
    grass(cx,cz,50,['short_grass','short_grass','dandelion','poppy','azure_bluet','pink_tulip'],.24)
# ------------------------------------------------ human castle town
SB=Mix('stone_bricks',8,'cracked_stone_bricks',1.2,'mossy_stone_bricks',1,'stone',1.2,'andesite',1)
HU=S(base=Mix('stone_bricks',4,'cobblestone',3,'andesite',1),wall='white_terracotta',post='dark_oak_log',beam='dark_oak_log',roof='dark_prismarine',trim='dark_oak',door='dark_oak',shut='dark_oak',stone1=True,carpet='blue',bed='blue',box=('potted_cornflower','potted_oxeye_daisy','potted_poppy'))
HU2=HU.but(wall='bricks',roof='deepslate_tile',trim='spruce'); HU3=HU.but(wall='light_gray_terracotta',post='spruce_log',beam='spruce_log',roof='dark_oak',trim='spruce',shut='spruce')
BL=Mix('blue_concrete',3,'blue_wool',2)
def cwall(F,x0,x1,z,h,mat,y=0):
    """curtain wall along local x at z (thickness 4: z..z+3, outside is z side north)"""
    for x in range(x0,x1+1):
        for a in range(4): found(F,x,z+a,x,z+a,mat,14,0)
    F.box(x0,1,z,x1,h,z+3,mat); F.box(x0,h+1,z,x1,h+1,z,mat); F.box(x0,h+1,z+3,x1,h+1,z+3,'stone_brick_slab'); 
    for x in range(x0,x1+1):
        if x%3: F.set(x,h+2,z,mat)
        if x%6==0: F.set(x,h-2,z-1,'stone_brick_stairs[facing=south,half=top]'); F.set(x,h-1,z-1,mat); F.set(x,h,z-1,mat)
        if x%12==5: F.set(x,h+2,z+3,'lantern')
    F.box(x0,h,z-1,x1,h,z-1,'stone_brick_slab[type=top]',only='air')
def gatehouse(F,h=11,mat=SB,port=True,ban='blue',w=3):
    """passage along z through origin; spans z -4..4"""
    for s_ in(-1,1):
        T_=F.sub(s_*(w+5),0,0); tower(T_,4,h+7,mat,BL,9,door='east' if s_<0 else 'west',wood='dark_oak'); 
    found(F,-w-1,-3,w+1,3,mat); F.box(-w-1,1,-3,w+1,h,3,mat); F.box(-w,1,-3,w,6,3,'air'); F.box(-w+1,7,-3,w-1,7,3,'air')
    for z in(-3,3): F.set(-w,6,z,'stone_brick_stairs[facing=west,half=top]'); F.set(w,6,z,'stone_brick_stairs[facing=east,half=top]'); F.set(-w,7,z,mat); F.set(w,7,z,mat)
    if port: F.box(-w+1,6,0,w-1,7,0,'iron_bars'); F.box(-w,6,0,w,6,0,'iron_bars')
    F.box(-w-1,h+1,-3,w+1,h+1,3,'air'); 
    for x in range(-w-1,w+2):
        if x%2: F.set(x,h+1,-3,mat); F.set(x,h+1,3,mat)
    F.box(-w,0,-4,w,0,4,PAVE); 
    for s_ in(-1,1): F.banner(s_*(w-0)-s_*1,h-1,4,ban,(),wall='south'); F.banner(s_*(w-0)-s_*1,h-1,-4,ban,(),wall='north'); F.set(s_*(w-1),5,-1,'lantern[hanging=true]') if F.get(s_*(w-1),6,-1) else None
    F.set(0,7,-2,'lantern[hanging=true]') if False else None; F.set(0,7,2,'lantern[hanging=true]')
def human():
    cx,cz=520,-35; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); Q=58
    paint(cx-Q,cz-Q,cx+Q,cz+Q,lambda x,z:True,Mix('grass_block',1))
    walk([(cx,cz+86),(cx,cz-86)],3.6,PAVE); walk([(cx-50,cz),(cx+20,cz)],2.8,PAVE); walk([(cx-40,cz-36),(cx-40,cz+38),(cx+38,cz+38)],1.8,PAVE); walk([(cx-40,cz-36),(cx+40,cz-36),(cx+40,cz-20)],1.8,PAVE); walk([(cx+40,cz+20),(cx+38,cz+38)],1.8,PAVE); walk([(cx-40,cz+38),(cx,cz+38)],1.8,PAVE)
    for r in range(4):     # four walls
        f=Fr(cx,y,cz,r)
        if r in(0,2): cwall(f,-Q+4,-9,-Q,10,SB); cwall(f,9,Q-4,-Q,10,SB)
        else: cwall(f,-Q+4,Q-4,-Q,10,SB)
        t=f.sub(-Q+2,0,-Q+2); tower(t,6,17,SB,BL,12,door='south',wood='dark_oak'); pole(t,0,31,0,'blue',3,'dark_oak_fence') if False else None
        if r in(1,3): t=f.sub(0,0,-Q+2); tower(t,5,14,SB,None,0,door='south',wood='dark_oak')
        for s_ in(-1,1):
            q=f.sub(s_*26,0,-Q+4); 
            for k in range(1,11): q.set(0,k,0,'ladder[facing=south]')
    gatehouse(Fr(cx,y,cz+Q-2,0)); gatehouse(Fr(cx,y,cz-Q+2,2))
    # keep (east) with west-facing front
    kx,kz=cx+36,cz; K=Fr(kx,y,kz,FR['west']); paint(kx-19,kz-20,kx+18,kz+20,lambda x,z:True,PAVE)
    w,d,h=11,10,20          # half sizes
    found(K,-w,-d,w,d,SB); K.box(-w,1,-d,w,h,d,SB); K.box(-w+2,1,-d+2,w-2,h-1,d-2,'air'); K.box(-w+2,0,-d+2,w-2,0,d-2,Mix('polished_andesite',3,'polished_diorite',1)); K.box(-w+2,12,-d+2,w-2,12,d-2,'dark_oak_planks')
    for x in range(-w-1,w+2):
        for z in range(-d-1,d+2):
            if x in(-w-1,w+1) or z in(-d-1,d+1): K.set(x,h,z,'stone_brick_stairs[facing=%s,half=top]'%('east' if x==-w-1 else 'west' if x==w+1 else 'south' if z==-d-1 else 'north')); K.set(x,h+1,z,SB); (K.set(x,h+2,z,SB) if (x+z)%2 else None)
    K.box(-w,h+1,-d,w,h+1,d,'stone_bricks')
    for a in(-1,1):
        for b in(-1,1): tower(K.sub(a*w,0,b*d),4,h+8,SB,BL,11,door='south' if b<0 else 'north',wood='dark_oak')
    hip(K,-6,-5,6,5,h+2,'dark_prismarine',0)
    for s_ in(-1,1):
        for z in range(-d+5,d-3,4): 
            for k in range(4,9): K.set(s_*w,k,z,'blue_stained_glass_pane'); K.set(s_*(w-1),k,z,'air')
            for k in(14,15,16): K.set(s_*w,k,z,'glass_pane'); K.set(s_*(w-1),k,z,'air')
    for x in(-6,6):
        for k in range(4,10): K.set(x,k,d,'blue_stained_glass_pane'); K.set(x,k,d-1,'air')
    K.box(-2,1,d-1,2,5,d,'air'); K.set(-2,5,d,'stone_brick_stairs[facing=west,half=top]'); K.set(2,5,d,'stone_brick_stairs[facing=east,half=top]'); 
    for x in(-4,4): K.banner(x,9,d+1,'blue',(),wall='south'); K.set(x,3,d+1,'lantern') ; K.set(x,2,d+1,'stone_brick_wall'); K.set(x,1,d+1,'stone_brick_wall')
    K.banner(0,10,d+1,'white',(),wall='south'); K.box(-1,0,-d+4,1,0,d+6,'blue_wool'); 
    for x in(-5,5):
        for z in range(-d+4,d-1,4): K.box(x,1,z,x,11,z,'polished_andesite'); K.set(x,1,z,'chiseled_stone_bricks'); K.set(x,11,z,'chiseled_stone_bricks'); K.set(x+(1 if x<0 else -1),4,z,'wall_torch[facing=%s]'%('east' if x<0 else 'west')); K.banner(x+(1 if x<0 else -1),7,z,'blue',(),wall='east' if x<0 else 'west')
    K.box(-4,1,-d+2,4,1,-d+4,'polished_diorite'); K.box(-4,1,-d+5,4,1,-d+5,'quartz_stairs[facing=north]'); K.set(0,2,-d+2,'quartz_stairs[facing=north]'); K.box(-1,3,-d+2,1,6,-d+2,'blue_wool'); K.set(-1,2,-d+2,'gold_block'); K.set(1,2,-d+2,'gold_block'); K.set(0,6,-d+2,'gold_block'); K.box(-1,1,-d+3,1,1,-d+4,'blue_wool')
    for z in(-4,0,4): K.set(0,11,z,'chain'); K.set(0,10,z,'chain'); K.set(0,9,z,'lantern[hanging=true]'); 
    for a in(-3,3): K.set(a,11,0,'lantern[hanging=true]'); K.set(a,19,0,'lantern[hanging=true]'); K.set(a,19,4,'lantern[hanging=true]')
    for k in range(1,13): K.set(-w+2,k,-d+6,'ladder[facing=east]')
    for a in range(-7,8,2): K.set(a,13,-d+2,'bookshelf'); K.set(a,14,-d+2,'bookshelf')
    K.bed(7,13,-4,'north','blue'); K.set(5,13,-5,'cartography_table'); K.box(-2,13,-1,2,13,1,'dark_oak_slab[type=top]'); K.set(0,14,0,'lantern')
    glow_area(K,-9,4,-8,9,8,5,14); glow_area(K,-9,16,-8,9,8,7,14); K.pt('npc.queen',0,2,-d+3,'south',label='女王伊莉絲'); K.pt('npc.captain',3,1,3,'south',label='騎士長羅蘭')
    # inner yard props
    for a in(-8,8): K.box(a-2,1,d+8,a+2,1,d+8,'spruce_fence') if False else None
    # market square west with fountain
    paint(cx-34,cz-14,cx-8,cz+14,lambda x,z:math.hypot(x-cx+21,(z-cz))<=14.2,PAVE); U=Fr(cx-21,y,cz)
    disc(U,0,1,0,4,'stone_brick_slab',3); disc(U,0,0,0,3,'water'); disc(U,0,-1,0,3,'stone_bricks'); disc(U,0,1,0,4,'chiseled_stone_bricks',3.6); U.box(0,0,0,0,3,0,'chiseled_stone_bricks'); disc(U,0,4,0,1,'stone_brick_slab[type=top]'); U.set(0,5,0,'water'); 
    for q in((1,0),(-1,0),(0,1),(0,-1)): U.box(q[0],1,q[1],q[0],3,q[1],'water[level=8]') if False else None
    U.set(0,4,0,'quartz_block'); U.set(0,5,0,'gold_block'); U.set(0,6,0,'lightning_rod')
    for (a,b,r,c) in((-10,-11,0,'blue'),(3,-12,0,'red'),(-2,12,2,'green'),(11,11,2,'orange')): stall(Fr(cx-21+a,y,cz+b,r),0,0,0,c,'white')
    # chapel north-west
    C=lot(cx-21,cz-28,9,17,'south'); clear(C,-1,1,-1,9,22,17); found(C,0,0,8,16,SB); C.box(0,0,0,8,0,16,'stone_bricks'); C.walls(0,1,0,8,8,16,SB); C.box(1,0,1,7,0,15,'polished_diorite'); gable(C,0,0,8,16,9,'deepslate_tile','z',1,SB,'stone_brick')
    for z in range(2,15,3):
        for x in(0,8):
            for k in(3,4,5,6): C.set(x,k,z,R_.choice(['yellow_stained_glass_pane','blue_stained_glass_pane','white_stained_glass_pane','light_blue_stained_glass_pane']))
            C.box(-1 if x==0 else 9,1,z+1,-1 if x==0 else 9,5,z+1,'stone_brick_wall')
    for a,b in((4,5),(3,6),(5,6),(4,6),(4,7),(3,7),(5,7),(4,8)): C.set(a,b,16,'yellow_stained_glass_pane'); C.set(a,b,0,'light_blue_stained_glass_pane')
    C.set(4,1,16,'air'); C.door(4,1,16,'north','dark_oak'); 
    for z in range(4,14,2):
        for x in(1,2,6,7): C.set(x,1,z,'dark_oak_stairs[facing=south]')
    for z in range(1,16): C.set(4,1,z,'light_blue_carpet')
    C.set(4,1,2,'quartz_block'); C.set(4,2,2,'candle[candles=4,lit=true]'); C.set(2,1,1,'gold_block'); C.set(6,1,1,'gold_block'); C.set(2,2,1,'candle[candles=3,lit=true]'); C.set(6,2,1,'candle[candles=3,lit=true]'); C.set(4,8,5,'lantern[hanging=true]'); C.set(4,8,11,'lantern[hanging=true]'); 
    for z in(5,11): C.set(4,9,z,'dark_oak_log[axis=x]'); C.box(1,9,z,7,9,z,'dark_oak_log[axis=x]')
    # houses lining the streets
    for (x,z,ww,dd,fl,f,stl,kd) in((-9,24,9,9,2,'east',HU,'home'),(-9,37-2,9,8,2,'east',HU2,'home'),(10,25,9,9,2,'west',HU3,'shop'),(10,46,9,9,2,'west',HU,'home'),(-10,48,9,9,2,'east',HU3,'inn'),(-9,-22,9,8,2,'east',HU2,'shop'),(-9,-45,9,9,2,'east',HU,'home'),(10,-27,9,9,2,'west',HU,'home'),(10,-45,9,9,2,'west',HU2,'smith'),(-30,30,10,9,2,'south',HU,'home'),(-47,24,9,8,1,'east',HU3,'home'),(-48,-6,9,9,2,'east',HU2,'home'),(-48,-28,9,8,2,'east',HU,'home'),(-30,46,11,8,1,'north',HU2,'home'),(26,47,11,8,2,'north',HU,'home'),(41,48,9,8,1,'north',HU3,'home'),(28,29,11,8,2,'south',HU3,'library'),(28,-45,11,8,2,'south',HU2,'home'),(27,-27,11,8,2,'north',HU3,'home')):
        h=lot(cx+x,cz+z,ww,dd,f); house(h,ww,dd,stl,fl,kd,jetty=1 if fl==2 else 0,axis='z')
    # barracks yard NE / training
    for a,b in((46,-40),(50,-44),(46,-48)): dummy(Fr(cx+a,y,cz+b),0,0)
    for z in range(-70,72,12):
        for s_ in(-1,1):
            X=cx+s_*5; g_=ground(X,cz+z); 
            if W.get(X,g_+1,cz+z)==0 and W.get(X,g_+4,cz+z)==0: lamp(Fr(X,g_,cz+z),0,1,0,'dark_oak_fence','lantern',3)
    for x in(-34,-30,-12): lamp(Fr(cx+x,y,cz+4),0,1,0,'dark_oak_fence','lantern',3) if W.get(cx+x,y+1,cz+4)==0 else None
    for a,b in((-52,12),(-52,44),(50,30),(16,-12),(16,12),(-38,16),(48,24),(-14,52)):
        if all(W.get(cx+a+i,y+1,cz+b+j)==0 for i in(-1,0,1) for j in(-1,0,1)): tree(Fr(cx+a,y,cz+b),0,1,0,TR.oak(R_))
    f=Fr(cx,ground(cx,cz+74),cz+74); f.sign(6,1,0,['王盾城','','人類王國的首都','衛兵日夜輪值'],'dark_oak',0,glow=True); F.pt('town.human',0,1,50,'north'); F.pt('npc.gatehuman',5,1,62,'south',label='城門衛兵')
    grass(cx,cz,80,['short_grass','short_grass','cornflower','oxeye_daisy'],.16)
def inn():
    cx,cz=500,-168; y=ground(cx,cz); DOORS.clear(); i=lot(cx-14,cz,15,11,'east'); house(i,15,11,HU3.but(carpet='green'),2,'inn',jetty=1); i.pt('npc.innkeep',7,1,2,'south',label='驛站老闆娘瑪莎')
    F=Fr(cx-14,y,cz); s=Fr(cx-19,y,cz-18); found(s,0,0,9,6,'cobblestone'); s.box(0,0,0,9,0,6,'coarse_dirt'); clear(s,0,1,0,9,5,6)
    for x in(0,3,6,9):
        for z in(0,6): s.box(x,1,z,x,3,z,'spruce_log')
        s.box(x,1,1,x,1,5,'spruce_fence')
    s.box(0,1,0,9,3,0,'spruce_planks'); gable(s,0,0,9,6,4,'dark_oak','x',1,'spruce_planks')
    for x in(1,4,7): s.set(x,1,1,'hay_block'); s.set(x+1,1,1,'water_cauldron[level=3]'); s.set(x,1,6,'spruce_fence_gate[facing=south]'); s.set(x+1,1,6,'spruce_fence')
    well(Fr(cx+9,y,cz+4),0,0,0); cart(Fr(cx+8,y,cz-8),0,1,0); Fr(cx+4,y,cz+11).sign(0,1,0,['旅人驛站','南：王盾城','東北：銀葉林','西北：枯王樹'],'spruce',4,glow=True); link_doors([(cx,cz+18),(cx,cz-20)],1.2,PATH); lamp(Fr(cx-3,y,cz+6),0,1,0,'spruce_fence','lantern',3); lamp(Fr(cx-3,y,cz-6),0,1,0,'spruce_fence','lantern',3)
# ------------------------------------------------ elves
def vines(F,x,y,z,n):
    for k in range(n): 
        if F.get(x,y-k,z): return
        F.set(x,y-k,z,'cave_vines[age=25,berries=true]' if k==n-1 else 'cave_vines_plant[berries=%s]'%('true' if k%2 else 'false'))
def gtree(F,r,h,cr,rng,wood,lv,plat=None,pr=9,vin=26,roots=6):
    for y in range(-2,h+1):
        q=r*(1-.35*max(y,0)/h)+r*.75*math.exp(-max(y,0)/3.2); R=math.ceil(q)+1
        for x in range(-R,R+1):
            for z in range(-R,R+1):
                a=math.atan2(z,x); 
                if math.hypot(x,z)<=q*(1+.09*math.sin(5*a+y*.12)): F.set(x,y,z,wood)
    for i in range(roots):
        a=i*6.283/roots+rng.random()*.5; l=rng.uniform(r*1.6,r*2.6); line(F,(math.cos(a)*r,3,math.sin(a)*r),(math.cos(a)*l,-1,math.sin(a)*l),wood,1.2)
    t=TR.T(); L=[TR.leaf(q) for q in lv]
    for i in range(9):
        a=i*.7+rng.random()*.4; l=cr*rng.uniform(.5,.85); y0=h*rng.uniform(.68,.95); e=(math.cos(a)*l,y0+rng.uniform(3,7),math.sin(a)*l); line(F,(0,y0,0),e,wood,.9); t.blob(*e,cr*.48,cr*.3,cr*.48,L,rng,.25)
    t.blob(0,h+4,0,cr*.62,cr*.38,cr*.62,L,rng,.2); tree(F,0,0,0,t)
    for k in range(vin):
        a,q=rng.random()*6.28,rng.uniform(r+1,cr); x,z=round(math.cos(a)*q),round(math.sin(a)*q)
        for y in range(h+12,h//2,-1):
            i=F.get(x,y,z)
            if i and IS_LEAF[i] and F.get(x,y-1,z)==0: vines(F,x,y-1,z,rng.randint(2,7)); break
def platform(F,r0,y,pr,fl='birch_planks',edge='stripped_birch_log[axis=y]',fence='birch_fence',gaps=(),light='lantern'):
    for x in range(-pr-1,pr+2):
        for z in range(-pr-1,pr+2):
            d=math.hypot(x,z); a=math.degrees(math.atan2(x,-z))%360
            if d<=pr+.3 and d>r0-.5:
                if d>r0+.4 or F.get(x,y,z)==0: F.set(x,y,z,edge if d>pr-.8 else fl)
                for k in(1,2,3): 
                    if d>r0+.4: F.set(x,y+k,z,'air')
                if d>pr-.8 and not any(abs((a-g+180)%360-180)<hw for g,hw in gaps): F.set(x,y+1,z,fence); (F.set(x,y+2,z,light) if round(a)%45<4 else None)
    for i in range(8):
        a=i*math.pi/4; line(F,(math.cos(a)*r0,y-4,math.sin(a)*r0),(math.cos(a)*(pr-2),y-1,math.sin(a)*(pr-2)),'stripped_birch_wood',0)
def spiral(F,r,y0,y1,a0,slab='birch_slab',rail='birch_fence',cw=1,wd=2):
    """half-step spiral stair on a cylinder radius r, from y0 (walk surface) to y1. angles clockwise from north"""
    n=(y1-y0)*2; st=1.35/(r+wd/2+.5); done={}
    for i in range(n*3+1):
        t=i/3; a=math.radians(a0)+cw*t*st; h=y0+t*.5
        for k in range(1,wd*2+3):
            q=r+k*.5; x,z=round(q*math.sin(a)),round(-q*math.cos(a)); hh=math.floor(h*2)/2
            if (x,z) in done and hh-done[(x,z)]<3.5: continue
            done[(x,z)]=hh; yy=math.ceil(hh-.01); top=abs(hh-yy)<.01
            F.set(x,yy,z,f'{slab}[type={"top" if top else "bottom"}]')
            for c in(1,2,3): F.set(x,yy+c,z,'air')
            if k>=wd*2+1 and rail: F.set(x,yy,z,slab.replace('_slab','_planks') if slab.split('_slab')[0] in WOODS else f'{slab}[type=double]'); F.set(x,yy+1,z,rail)
    return (a0+cw*math.degrees(n*st))%360
def bridge(F,a,b,y0,y1,slab='birch_slab',rail='birch_fence',w=1,sag=1.5,light=None):
    L=math.hypot(b[0]-a[0],b[1]-a[1]); ux,uz=(b[0]-a[0])/L,(b[1]-a[1])/L; cells={}
    for i in range(int(L*2)+1):
        s=i/2; t=s/L; h=y0+(y1-y0)*t-sag*math.sin(math.pi*t); h=round(h*2)/2
        for k in range(-(w+1)*2,(w+1)*2+1):
            x,z=round(a[0]+ux*s-uz*k/2),round(a[1]+uz*s+ux*k/2); e=abs(k)/2>w+.3; 
            if (x,z) not in cells or (cells[(x,z)][1] and not e): cells[(x,z)]=(h,e,s)
    for (x,z),(h,e,s) in cells.items():
        y=math.ceil(h-.01); top=abs(h-y)<.01
        if F.get(x,y,z) and SOLID[F.get(x,y,z)] and not e and F.get(x,y,z)!=0 and not IS_FENCE[F.get(x,y,z)]: 
            for c in(1,2,3): F.set(x,y+c,z,'air') if IS_FENCE[F.get(x,y+c,z)] or not SOLID[F.get(x,y+c,z)] else None
            continue
        F.set(x,y,z,f'{slab}[type={"top" if top else "bottom"}]')
        if e: 
            F.set(x,y,z,f'{slab}[type=double]'); F.set(x,y+1,z,rail); 
            if light and round(s)%8==0: F.set(x,y+2,z,light)
        else:
            for c in(1,2,3): F.set(x,y+c,z,'air')
def rhut(F,r,st_wall,roofm,h=4,door='south',post=None,wood='birch',rh=6,light='lantern',win='glass_pane',carpet='green',bed='green'):
    cyl(F,0,1,h,0,r,st_wall,r-1); cyl(F,0,1,h,0,r-1,'air'); disc(F,0,0,0,r,f'{wood}_planks')
    for a in range(0,360,45):
        x,z=pol(0,0,a+22.5,r); 
        if post: F.box(x,1,z,x,h,z,post)
    for a,d in((0,'north'),(90,'east'),(180,'south'),(270,'west')):
        x,z=pol(0,0,a,r)
        if d==door: F.set(x,1,z,'air'); F.door(x,1,z,OPP[d],wood); X=F.p(x+DIR[d][0]*1,0,z+DIR[d][1]*1); DOORS.append((X[0],X[2]))
        else: F.set(x,2,z,win); F.set(x,3,z,win)
    cone(F,0,h+1,0,r+1,rh,roofm); F.set(0,h,0,f'{light}[hanging=true]'); F.bed(-1,1,-(r-3) if r>4 else 0,'north',bed) if r>3 else None; F.chest(1,1,-(r-2),'south'); F.set(r-2,1,0,'bookshelf'); F.set(0,1,0,f'{carpet}_carpet'); F.set(0,1,1,f'{carpet}_carpet'); F.set(-(r-2),1,1,'crafting_table')
EWOOD=Mix('birch_wood',5,'stripped_birch_wood',1); ELV=('birch_leaves','birch_leaves','azalea_leaves','oak_leaves','flowering_azalea_leaves')
ECOP=Mix('waxed_oxidized_cut_copper',4,'waxed_oxidized_copper',2)
def elf():
    cx,cz=470,-290; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(8)
    EP=Mix('moss_block',4,'mossy_cobblestone',3,'mossy_stone_bricks',3,'rooted_dirt',1)
    walk([(cx,cz+58),(cx+3,cz+30),(cx,cz+16)],2,EP); walk(ring(cx,cz,17,40),1.4,EP); walk([(cx-46,cz+22),(cx-16,cz+6)],2,EP)
    Yp=14; out=[(33,-4,4,27,12),(6,-36,4,29,12),(-31,-16,4,26,12),(26,32,3.4,24,10)]
    dirs=[math.degrees(math.atan2(a,-b))%360 for a,b,*_ in out]
    gtree(F,5.5,34,17,rr,EWOOD,ELV,vin=60,roots=8); platform(F,6,Yp,12,gaps=[(g,14) for g in dirs]+[(200,16)])
    ea=spiral(F,7,0,Yp,200-(Yp*2*1.35/(8.5))*57.3); 
    for (a,b,r,h,c),g in zip(out,dirs):
        f=Fr(cx+a,y,cz+b); gtree(f,r,h,c,rr,EWOOD,ELV,vin=26); platform(f,r+.5,Yp,10,gaps=[((g+180)%360,16)])
        L=math.hypot(a,b); u=(a/L,b/L); bridge(F,(u[0]*11.5,u[1]*11.5),(a-u[0]*9.5,b-u[1]*9.5),Yp,Yp,light='lantern')
    # homes on platforms (beside trunk, outward side)
    for (a,b,r,h,c),g in zip(out,dirs):
        u=(math.sin(math.radians(g)),-math.cos(math.radians(g))); sx,sz=round(a+u[0]*7.6),round(b+u[1]*7.6); hh=Fr(cx+sx,y+Yp,cz+sz); fd=face_to(sx,sz,0,0)
        disc(hh,0,0,0,5,'birch_planks'); rhut(hh,4,'birch_planks',ECOP,4,fd,'stripped_birch_log'); line(hh,(0,-1,0),(-u[0]*6,-6,-u[1]*6),'stripped_birch_wood',.8)
    # council pavilion on the central platform
    P_=Fr(cx,y+Yp,cz+9); P_=Fr(cx+6,y+Yp,cz+7)
    for a in range(0,360,60): x,z=pol(0,0,a,3); P_.box(x,1,z,x,4,z,'stripped_birch_log')
    cone(P_,0,5,0,4.6,5,ECOP); P_.set(0,4,0,'lantern[hanging=true]'); disc(P_,0,1,0,1,'moss_carpet'); P_.set(0,1,0,'birch_planks'); P_.set(0,2,0,'amethyst_cluster[facing=up]')
    F.pt('npc.elfelder',2,Yp+1,10,'south',label='長老希爾溫')
    # ground: moon pond, stones, two houses, arches
    q=Fr(cx-24,y,cz+30)
    for x in range(-9,10):
        for z in range(-7,8):
            d=(x/8.5)**2+(z/6)**2
            if d<1: q.box(x,-2,z,x,-1,z,'water'); q.set(x,0,z,'water'); q.set(x,-3,z,'sea_lantern' if (x*3+z*5)%11==0 else 'moss_block'); (q.set(x,1,z,'lily_pad') if rr.random()<.16 else None)
            elif d<1.35: q.set(x,0,z,'mossy_cobblestone')
    for k in range(7): x,z=pol(0,0,k*51,11); n=rr.randint(2,5); g_=ground(q.x+x,q.z+z)-q.y; q.box(x,g_,z,x,g_+n,z,Mix('mossy_stone_bricks',2,'chiseled_stone_bricks',1,'mossy_cobblestone',2)); q.set(x,g_+n+1,z,'soul_lantern') if k%2 else None
    for a,b in((-12,-38),(-40,8),(40,18)):
        hh=Fr(cx+a,ground(cx+a,cz+b),cz+b); disc(hh,0,0,0,5,'mossy_cobblestone'); rhut(hh,5,Mix('birch_planks',3,'stripped_birch_wood',2),ECOP,5,face_to(a,b,0,0),'birch_log',rh=8)
    link_doors(ring(cx,cz,17,40),1,EP,40)
    for k in range(6): x,z=pol(cx,cz,k*60+25,24); g_=ground(x,z); lamp(Fr(x,g_,z),0,1,0,'birch_fence','soul_lantern',2) if W.get(x,g_+1,z)==0 else None
    sb=TR.bank(TR.silver,5,70)
    for a,b in((48,-30),(-18,-50),(-50,-10),(50,6),(4,52),(-44,-36),(34,-50),(48,44)):
        x,z=cx+a,cz+b; TR.stamp(W.A,None,x,ground(x,z)+1,z,rr.choice(sb))
    grass(cx,cz,56,['fern','short_grass','lily_of_the_valley','allium','moss_carpet','white_tulip','blue_orchid'],.3); F.pt('town.elf',0,1,44,'north')
# ------------------------------------------------ the dead king tree
KW=Mix('stripped_oak_wood',4,'stripped_spruce_wood',2,'oak_wood',2,'mushroom_stem',1.2)
def kingtree():
    cx,cz=318,-165; y=ground(cx,cz); F=Fr(cx,y,cz); rr=random.Random(12); HT=54
    paint(cx-36,cz-36,cx+36,cz+36,lambda x,z:math.hypot(x-cx,z-cz)<34-((x*13+z*7)%6),Mix('podzol',4,'coarse_dirt',3,'rooted_dirt',2,'gravel',1))
    rad=lambda v:9.5*math.exp(-max(v,0)/7)+8.4*(1-max(v,0)/90); off=lambda v:(2.6*math.sin(v/12),2.6*(math.cos(v/14)-1))
    for v in range(-3,HT+1):
        q=rad(v); ox,oz=off(v); R=math.ceil(q*1.2)+1
        for x in range(-R,R+1):
            for z in range(-R,R+1):
                a=math.atan2(z,x); k=q*(1+.10*math.sin(7*a+v*.09)+.05*math.sin(13*a-v*.15)); d=math.hypot(x,z)
                if d<=k: 
                    if 1<=v<=24 and d<k-3.4-(0 if v<18 else (v-18)*.8): F.set(round(ox+x),v,round(oz+z),'air')
                    else: F.set(round(ox+x),v,round(oz+z),KW)
    ox,oz=off(HT)
    for i in range(5):      # crown prongs
        a=i*6.283/5+.4; p=(ox+math.cos(a)*5,HT-2,oz+math.sin(a)*5); m=(ox+math.cos(a)*9,HT+6,oz+math.sin(a)*9); e=(ox+math.cos(a)*8,HT+16+(i%2)*4,oz+math.sin(a)*8); line(F,p,m,KW,2.1); line(F,m,e,KW,1.3); line(F,e,(e[0],e[1]+4,e[2]),'stripped_oak_wood',0)
    for i in range(10):     # bare branches
        a=i*2.4+rr.random()*.4; v=rr.uniform(22,48); ox,oz=off(v); l=rr.uniform(15,26)*(1-v/130); p=(ox+math.cos(a)*5,v,oz+math.sin(a)*5); m=(ox+math.cos(a)*l*.6,v+rr.uniform(2,6),oz+math.sin(a)*l*.6); e=(ox+math.cos(a+.25)*l,v+rr.uniform(6,13),oz+math.sin(a+.25)*l); line(F,p,m,KW,1.9); line(F,m,e,KW,1.1)
        for _ in range(3):
            t=rr.uniform(.2,1); s=[m[k]+(e[k]-m[k])*t for k in range(3)]; b=a+rr.uniform(-1.3,1.3); line(F,s,(s[0]+math.cos(b)*rr.uniform(4,8),s[1]+rr.uniform(2,6),s[2]+math.sin(b)*rr.uniform(4,8)),KW,0)
        for _ in range(2):
            t=rr.random(); s=[round(m[k]+(e[k]-m[k])*t) for k in range(3)]
            for k in range(2,rr.randint(4,9)): 
                if F.get(s[0],s[1]-k,s[2])==0: F.set(s[0],s[1]-k,s[2],'chain')
            F.set(s[0],s[1]-k,s[2],'soul_lantern[hanging=true]') if F.get(s[0],s[1]-k,s[2]) in(0,B('chain')) else None
    for i in range(11):     # roots
        a=i*6.283/11+.28; 
        if abs((math.degrees(a)-90+180)%360-180)<17: continue
        l=rr.uniform(22,33); line(F,(math.cos(a)*9,9,math.sin(a)*9),(math.cos(a)*16,4,math.sin(a)*16),KW,2.6); line(F,(math.cos(a)*16,4,math.sin(a)*16),(math.cos(a+.15)*l,-2,math.sin(a+.15)*l),KW,1.8)
    for k in range(1,9):    # entrance
        w=3 if k<6 else 2 if k<8 else 1; F.box(-w,k,4,w,k,24,'air',only=lambda s:SOLID[s])
    F.box(-2,0,6,2,0,22,Mix('podzol',3,'rooted_dirt',2,'mossy_cobblestone',2))
    for s_ in(-1,1): F.set(s_*4,1,20,'mossy_cobblestone_wall'); F.set(s_*4,2,20,'mossy_cobblestone_wall'); F.set(s_*4,3,20,'soul_lantern')
    walk([(cx,cz+20),(cx,cz+34),(318,-120)],2,PATH); walk([(cx+4,cz+33),(352,-190)],2,PATH) if False else None; walk([(cx+4,cz+30),(cx+32,cz+14),(352,-190)],1.8,PATH); walk([(cx-4,cz+30),(cx-32,cz+6),(300,-205)],1.8,PATH)
    D=Dig(F); D.mat('r',Mix('rooted_dirt',4,'oak_wood',3,'packed_mud',2,'mud',1),Mix('podzol',3,'rooted_dirt',3,'moss_block',2,'mud',1),Mix('rooted_dirt',4,'oak_wood',3,'hanging_roots',0)); D.mat('b',Mix('stripped_oak_wood',3,'oak_wood',4,'rooted_dirt',2),Mix('rooted_dirt',3,'podzol',3,'stripped_oak_wood',1),Mix('oak_wood',4,'stripped_oak_wood',2,'rooted_dirt',2))
    e=D.stair(0,0,0,'north',18,2,'r','oak',5); v=e[1]; D.tube([(0,v,-18),(0,v,-20)],2.2,5,'r'); D.cave(0,v,-32,17,10,13,'r',seed=2); D.tube([(-13,v,-34),(-24,v-2,-30),(-26,v-3,-18)],2.2,5,'r'); D.cave(-27,v-3,-6,12,8,12,'r',seed=5); D.tube([(-24,v-3,3),(-14,v-6,16),(-4,v-10,20)],2.2,5,'r'); D.cave(8,v-10,30,22,17,20,'b',.1,seed=9); D.build(skip_top=1)
    by=v-10
    for k in range(16):     # root pillars
        for (cxx,czz,cy,hh) in((0,-32,v,11),(-27,-6,v-3,9),(8,30,by,18)):
            a,q=rr.random()*6.28,rr.uniform(4,15 if hh<12 else 19); x,z=round(cxx+math.cos(a)*q),round(czz+math.sin(a)*q)
            if (x,cy+1,z) in D.a and q>(5 if hh<12 else 13): line(F,(x,cy-1,z),(x+rr.randint(-2,2),cy+hh,z+rr.randint(-2,2)),KW,rr.choice((0,.9,.9)))
    D.lights(7,'in:shroomlight',minh=3); D.lights(9,'lantern[hanging=true]',chain=3,only=('b',),minh=6)
    D.ambient(12,6); D.deco(lambda x,y_,z,m,r:F.set(x,y_,z,r.choice(['brown_mushroom','red_mushroom','moss_carpet','fern','short_grass'])),.10); D.deco(lambda x,y_,z,m,r:F.set(x,y_,z,'hanging_roots') if F.get(x,y_+1,z) else None,.13,'ceil')
    for x in range(-33,-21):
        for z in range(-10,-1):
            if math.hypot(x+27,z+5.5)<4.2 and (x,v-3,z) in D.a: F.set(x,v-4,z,'water'); F.set(x,v-5,z,'sea_lantern' if (x+z)%4==0 else 'mud'); F.set(x,v-3,z,'air')
    # the rotten heart on the far wall
    hx,hy,hz=8,by+7,47; ell(F,hx,hy,hz,5,6,4,Mix('nether_wart_block',4,'red_nether_bricks',2,'redstone_block',2,'shroomlight',1)); 
    for i in range(12):
        a=i*.524; line(F,(hx+math.cos(a)*4,hy+math.sin(a)*5,hz-1),(hx+math.cos(a)*13,hy+math.sin(a)*11,hz+1),KW,1)
    lift(F,D,-6,40,by,1,'east'); F.chest(9,by,44,'north',table='chests/stronghold_corridor')
    F.pt('dungeon.tree',0,1,24,'north'); F.pt('boss.tree',8,by,36,'north'); F.pt('arena.tree',4,by,17,'south'); F.lectern(4,v,-30,'west','樹的年輪',['最裡面的一圈，有十三個手印。\n\n十二個刻了名字，一個被刮平。','枯王樹不是老死的。\n它記得的事，讓它爛了心。'])
    for x,z in((-6,-30),(6,-36),(0,-40),(9,-28),(-10,-36)): F.mob('tree',x,v,z)
    for x,z in((-31,2),(-22,-10),(-33,-12),(-22,2)): F.mob('tree',x,v-3,z)
# ------------------------------------------------ angels
QZ=Mix('smooth_quartz',5,'quartz_block',3,'calcite',1); QB='quartz_bricks'; AROOF=Mix('light_blue_concrete',3,'light_blue_wool',2)
def ahome(F,w,d,rng):
    """white house with dome; door south; origin NW corner"""
    found(F,0,0,w-1,d-1,QB); clear(F,-1,1,-1,w,9,d+1); F.box(0,0,0,w-1,0,d-1,'smooth_quartz'); F.walls(0,1,0,w-1,4,d-1,QZ); F.box(0,5,0,w-1,5,d-1,'quartz_bricks')
    for x in(0,w-1):
        for z in(0,d-1): F.box(x,1,z,x,4,z,'quartz_pillar[axis=y]'); F.set(x,5,z,'chiseled_quartz_block'); F.set(x,6,z,'lantern')
    for x in range(w):
        for z in(-1,d): F.set(x,5,z,'smooth_quartz_stairs[facing=%s,half=top]'%('south' if z<0 else 'north'))
    cx,cz=(w-1)//2,(d-1)//2; dome(F,cx,5,cz,min(w,d)/2-.3,AROOF,hollow=1.2); F.set(cx,5+math.ceil(min(w,d)/2),cz,'gold_block'); F.set(cx,6+math.ceil(min(w,d)/2),cz,'lightning_rod')
    disc(F,cx,5,cz,min(w,d)/2-1.6,'air'); F.set(cx,1,d-1,'air'); F.door(cx,1,d-1,'north','birch')
    for x in(cx-2,cx+2): F.box(x,2,d-1,x,3,d-1,'light_blue_stained_glass_pane')
    for z in range(2,d-2,2): F.box(0,2,z,0,3,z,'light_blue_stained_glass_pane'); F.box(w-1,2,z,w-1,3,z,'light_blue_stained_glass_pane')
    F.bed(1,1,2,'north','white'); F.set(2,1,1,'bookshelf'); F.set(w-2,1,1,'enchanting_table') if rng.random()<.3 else F.set(w-2,1,1,'chiseled_bookshelf[facing=south]'); F.set(cx,1,cz,'light_blue_carpet'); F.set(w-2,1,d-2,'potted_white_tulip'); F.set(1,4,cz,'air'); F.set(cx,4,1,'lantern[hanging=true]') if F.get(cx,5,1) else None
    X=F.p(cx,0,d); DOORS.append((X[0],X[2]))
def cloud(F,x,y,z,r,rng):
    for _ in range(4):
        a,b=rng.uniform(-r,r)*.7,rng.uniform(-r,r)*.5; ell(F,x+a,y,z+b,r*rng.uniform(.5,.9),rng.uniform(1.1,1.9),r*rng.uniform(.4,.7),Mix('white_wool',3,'white_stained_glass',3,'snow_block',2),soft=True)
def angel():
    cx,cz=290,-478; y=ground(cx,cz); F=Fr(cx,y,cz); DOORS.clear(); rr=random.Random(31); U=34
    AP=Mix('smooth_quartz',4,'calcite',3,'polished_diorite',2)
    walk([(290,-424),(cx,cz+42)],2.4,AP); walk([(270,-430),(cx-2,cz+44)],2.2,AP)
    # lower court
    paint(cx-20,cz+24,cx+20,cz+60,lambda x,z:math.hypot(x-cx,z-cz-43)<=13.5,AP); L_=Fr(cx,y,cz+43)
    for a in range(0,360,30):
        x,z=pol(0,0,a,12.5)
        if abs(x)>3: h=7; L_.box(x,1,z,x,h,z,'quartz_pillar[axis=y]'); L_.set(x,h+1,z,'chiseled_quartz_block'); L_.set(x,h+2,z,'lantern')
    for s_ in(-1,1): L_.box(s_*5,1,-10,s_*5,9,-9,'quartz_bricks'); 
    L_.box(-5,9,-10,5,10,-9,'quartz_bricks'); L_.set(0,11,-10,'gold_block'); L_.box(-2,11,-10,2,11,-9,'smooth_quartz_slab'); L_.set(0,11,-10,'gold_block'); L_.set(0,12,-10,'end_rod'); L_.set(0,8,-9,'lantern[hanging=true]')
    # islands
    M_=island(F,0,U,-14,33,17,seed=3); isl=[(-50,U+8,-34,14,9,4),(48,U+6,-38,15,10,5),(42,U-5,22,11,7,6),(-44,U-6,20,12,8,7),(0,U+20,-62,13,9,8)]
    for a,b,c,r,d,s_ in isl: island(F,a,b,c,r,d,seed=s_)
    # heavenly stair: base z=+32 rising north to z<=0 at level U
    n=U; z0=33
    for i in range(n):
        z=z0-i; F.box(-3,i+1,z,3,i+1,z,'quartz_stairs[facing=north]'); F.box(-4,i+1,z,-4,i+1,z,QB); F.box(4,i+1,z,4,i+1,z,QB); clear(F,-3,i+2,z,3,i+6,z); F.box(-4,i,z,4,i,z,QB); F.box(-3,i-1,z,3,i-1,z,'calcite') if i>1 else None
        for s_ in(-4,4): 
            F.set(s_,i+2,z,'diorite_wall'); 
            if i%8==4: F.set(s_,i+3,z,'lantern')
        if i%9==5 and i>6:
            for s_ in(-3,3):
                for k in range(1,i): 
                    if F.get(s_,i-1-k,z) and SOLID[F.get(s_,i-1-k,z)]: break
                    F.set(s_,i-1-k,z,'quartz_pillar[axis=y]')
    F.box(-3,U,-1,3,U,-6,'smooth_quartz'); 
    for i in range(z0-n+1,-7,-1): pass
    # cathedral on main island, front faces south
    C=F.sub(-9,U,-44); w,d,h=19,32,13; clear(C,-2,1,-2,w+2,30,d+3); C.box(0,0,0,w-1,0,d-1,'smooth_quartz'); C.walls(0,1,0,w-1,h,d-1,QZ); 
    gable(C,2,0,w-3,d-1,h+1,'quartz','z',0,'quartz_bricks','smooth_quartz'); C.box(0,h,0,1,h+1,d-1,'quartz_bricks'); C.box(w-2,h,0,w-1,h+1,d-1,'quartz_bricks'); C.box(1,1,1,w-2,h-1,d-2,'air')
    for i in range(0,8): C.box(3+i,h+1+i-1,1,w-4-i,h+1+i-1,d-2,'air') if 3+i<=w-4-i else None
    for z in range(3,d-3,4):
        for x in(0,w-1):
            C.box(x,3,z,x,9,z,'light_blue_stained_glass_pane'); C.box(x,3,z+1,x,9,z+1,'white_stained_glass_pane'); C.set(x,10,z,'yellow_stained_glass_pane'); o=-1 if x==0 else 1; C.box(x+o,1,z+2,x+o,8,z+2,'quartz_pillar[axis=y]'); C.set(x+o,9,z+2,'quartz_stairs[facing=%s]'%('east' if x==0 else 'west')); 
    for z in range(4,d-4,5):
        for x in(4,w-5): C.box(x,1,z,x,h+1,z,'quartz_pillar[axis=y]'); C.set(x,1,z,'chiseled_quartz_block'); C.set(x,5,z,'gold_block'); C.set(x+(1 if x<9 else -1),5,z,'lantern') if False else None
        C.set(9,h+6,z,'chain'); [C.set(9,h+6-k,z,'chain') for k in range(1,6)]; C.set(9,h,z,'lantern[hanging=true]'); C.set(8,h+1,z,'sea_lantern') if False else None
    for s_ in(0,w-5):     # front towers
        t=C.sub(s_+2,0,d-1); t.box(-3,1,-3,3,24,3,QZ); t.box(-2,1,-2,2,23,2,'air'); t.box(-2,0,-2,2,0,2,'smooth_quartz'); 
        for k in(6,12,18,24): t.walls(-3,k,-3,3,k,3,'gold_block' if k==24 else 'quartz_bricks')
        for k in(14,15,16,20,21,22):
            for q in(-1,0,1): t.set(q,k,3,'air' if k>18 else 'light_blue_stained_glass_pane'); t.set(-3,k,q,'air' if k>18 else 'light_blue_stained_glass_pane'); t.set(3,k,q,'air' if k>18 else 'light_blue_stained_glass_pane')
        for k in range(12): q=3-k*.28; t.box(-round(q),25+k,-round(q),round(q),25+k,round(q),AROOF)
        t.set(0,37,0,'gold_block'); t.set(0,38,0,'end_rod'); t.set(0,23,0,'bell[attachment=ceiling]') if False else t.set(0,22,0,'sea_lantern')
    C.box(7,1,d-1,11,7,d-1,'air'); C.box(7,7,d-1,7,7,d-1,'quartz_stairs[facing=west,half=top]'); C.box(11,7,d-1,11,7,d-1,'quartz_stairs[facing=east,half=top]'); 
    for a,b in((9,11),(8,12),(10,12),(9,12),(9,13),(8,13),(10,13),(7,13),(11,13),(8,14),(9,14),(10,14),(9,15)): C.set(a,b,d-1,'yellow_stained_glass_pane')
    C.box(8,0,1,10,0,d+8,'light_blue_concrete'); C.box(4,1,1,14,1,5,'smooth_quartz'); C.box(6,1,6,12,1,6,'quartz_stairs[facing=north]'); C.box(7,2,1,11,2,3,'quartz_bricks'); C.box(8,2,4,10,2,4,'quartz_stairs[facing=north]'); C.set(9,3,2,'quartz_stairs[facing=north]'); C.box(8,3,1,10,7,1,'gold_block'); C.set(8,3,2,'quartz_pillar[axis=y]'); C.set(10,3,2,'quartz_pillar[axis=y]')
    for i in range(7):      # wings behind the throne
        for s_ in(-1,1): C.box(9+s_*(2+i),5+i//2,1,9+s_*(2+i),11-i//3,1,'white_wool' if i%2 else 'smooth_quartz')
    for z in range(9,d-5,3):
        for x in(5,6,12,13): C.set(x,1,z,'birch_stairs[facing=south]')
    for a in(2,16):
        for b in(3,10,17,24): C.set(a,h-1,b,'sea_lantern') if False else C.set(a,0,b,'sea_lantern')
    glow_area(C,2,4,2,16,28,7,11); F.pt('npc.judge',0,U+2,-39,'south',label='審判官賽蓮')
    walk_=lambda pts: None
    for z in range(-12,0):
        for x in range(-4,5): F.set(x,U,z,AP)
    # homes
    for a,c,f in((-22,-6,'east'),(-24,-24,'east'),(23,-5,'west'),(24,-24,'west')):
        h_=lot(cx+a,cz+c,9,9,f,y=y+U); ahome(h_,9,9,rr); fx,fz=(cx+a+(6 if f=='east' else -6)),cz+c
        for q in range(abs(a)-9): s_=1 if a<0 else -1; F.set(a+s_*(6+q),U,c,AP); F.set(a+s_*(6+q),U,c+1,AP)
    for (a,b,c,r,d,s_),f in zip(isl[:4],('east','west','west','east')): h_=lot(cx+a,cz+c,9,9,f,y=y+b); ahome(h_,9,9,rr)
    bridge(F,(-27,-24),(-41,-32),U,U+8,'smooth_quartz_slab','diorite_wall',1,0); bridge(F,(28,-26),(38,-35),U,U+6,'smooth_quartz_slab','diorite_wall',1,0); bridge(F,(29,2),(35,16),U,U-5,'smooth_quartz_slab','diorite_wall',1,0); bridge(F,(-28,2),(-36,14),U,U-6,'smooth_quartz_slab','diorite_wall',1,0)
    # shrine isle
    s=F.sub(0,U+20,-62); 
    for a in range(0,360,45): x,z=pol(0,0,a,7); s.box(x,1,z,x,6+(a%90)//15,z,'quartz_pillar[axis=y]'); s.set(x,7+(a%90)//15,z,'end_rod')
    disc(s,0,1,0,3,'smooth_quartz'); s.set(0,2,0,'gold_block'); s.set(0,3,0,'conduit'); bridge(F,(12,-46),(6,-54),U,U+20,'smooth_quartz_slab','diorite_wall',1,0) if False else None
    # greenery, water, clouds
    ch=TR.bank(TR.cherry,6,80)
    for a,c in((-14,4),(14,5),(-16,-34),(17,-36),(-28,-14),(28,-14),(-10,12),(11,12)):
        if (a,c) in M_ and M_[(a,c)]<.92 and F.get(a,U+1,c)==0: TR.stamp(W.A,None,cx+a,y+U+1,cz+c,rr.choice(ch))
    for a,b,c,r,d,s_ in isl[1:4]: TR.stamp(W.A,None,cx+a-(6 if a>0 else -6)*0+5,y+b+1,cz+c+7,rr.choice(ch))
    for (x,z),q in M_.items():
        if F.get(x,U+1,z)==0 and F.get(x,U,z)==B('grass_block') and rr.random()<.22: F.set(x,U+1,z,rr.choice(['short_grass','white_tulip','pink_petals[flower_amount=4]','pink_petals[flower_amount=3]','oxeye_daisy','allium']))
        if q>.9 and F.get(x,U+1,z)!=0 and not SOLID[F.get(x,U+1,z)]: F.set(x,U+1,z,0)
    for (x,z,d) in((-31,-16,'west'),(31,-17,'east')):
        ex=max([k[0] for k in M_ if k[1]==z]) if d=='east' else min([k[0] for k in M_ if k[1]==z]); g_=ground(cx+ex,cz+z)-y
        for k in range(8): F.set(ex+(-k if d=='east' else k),U,z,'water'); 
        waterfall(F,ex,U,z,g_+1,d); px=ex+(1 if d=='east' else -1); disc(F,px,g_,z,4,'water'); disc(F,px,g_-1,z,4,'calcite'); disc(F,px,g_,z,5,'calcite',4); 
    for a,b,c,r in((-20,U-6,30,9),(26,U+2,40,8),(60,U-2,0,10),(-62,U+2,-6,9),(30,U+16,-66,9),(-34,U+18,-62,10),(-58,U+16,-52,7),(16,U-14,14,7),(-14,U-16,12,6)): cloud(F,a,b,c,r,rr)
    F.pt('town.angel',0,1,48,'north'); F.pt('npc.angelguard',4,1,38,'south',label='天庭守衛'); L_.sign(6,1,8,['曦光天庭','','抬頭，','然後往上走'],'birch',0,glow=True)

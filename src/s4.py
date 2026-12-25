"""Crown city, the Nameless City, the hen isle, roadside points of interest"""
from sitekit import *
import sitekit
from s1 import PATH,PAVE,SB,cwall,gatehouse,OLD,grass
from s2 import RUB,warground,giant
RC=['blue_concrete','moss_block','red_sandstone','waxed_cut_copper','mud_bricks','nether_bricks','smooth_quartz','red_nether_bricks','stripped_jungle_log[axis=y]','purpur_block','hay_block','polished_tuff']
RN=['人類','精靈','獸人','矮人','不死族','惡魔族','天使族','龍裔','獸裔','暗精靈','半身人','魔像族']
CW=Mix('stone_bricks',5,'cracked_stone_bricks',3,'mossy_stone_bricks',2,'smooth_quartz',.8,'diorite',1)
def crown():
    y=68; F=Fr(0,y,0); rr=random.Random(161); H=GND['H']; R=94
    CP=Mix('stone_bricks',4,'cracked_stone_bricks',2,'polished_andesite',2,'mossy_stone_bricks',1,'gravel',1)
    paint(-100,-100,100,100,lambda x,z:math.hypot(x,z)<96,Mix('cobblestone',2,'gravel',2,'coarse_dirt',2,'grass_block',3,'cracked_stone_bricks',1.5,'mossy_cobblestone',1))
    walk([(0,100),(0,20)],5,CP); walk(ring(0,0,48,80),2.6,CP); walk(ring(0,0,74,110),2,CP)
    for a in range(36,360,36): walk([pol(0,0,a,28),pol(0,0,a,84)],2,CP)
    # outer wall with breaches
    for x in range(-R-3,R+4):
        for z in range(-R-3,R+4):
            d=math.hypot(x,z)
            if R-4<d<=R+.3:
                a=math.degrees(math.atan2(x,-z))%360
                if abs(a-180)<6: continue
                t=13-max(0,6*math.sin(a*.11+1)+4*math.sin(a*.31))-rr.random()*1.5; t=max(2,t)
                F.box(x,-8 if d>R-1 else 0,z,x,round(t),z,CW)
                if t>11 and d>R-1 and (x+z)%2==0: F.set(x,round(t)+1,z,CW)
    for a in range(15,360,30):
        x,z=pol(0,0,a,R-2); q=F.sub(x,0,z); h=rr.randint(9,20); tower(q,5,h,CW,None,0,'spruce_planks','light_gray_stained_glass_pane',face_to(x,z,0,0),wood='dark_oak',furnish=False)
        for i in range(-7,8):
            for j in range(-7,8):
                cut=h-6+round(4*math.sin(i*.7+a)+3*math.cos(j*.6+a)); (clear(q,i,max(6,cut),j,i,h+4,j) if math.hypot(i,j)<7.5 and a%60==15 else None)
    gatehouse(F.sub(0,0,R-2),13,CW,ban='yellow',w=4)
    # avenue statues: twelve broken kings and one bare plinth
    for k in range(13):
        s_=-1 if k%2==0 else 1; z=80-(k//2)*8; x=s_*10 if k<12 else 0
        if k==12: x,z=10,32
        q=F.sub(x,0,z); q.box(-1,1,-1,1,2,1,'chiseled_stone_bricks' if k<12 else 'smooth_stone'); 
        if k<12:
            h=rr.randint(1,6); q.box(-1,3,0,1,3+min(h,2),0,'smooth_stone'); q.box(0,3,0,0,2+h,0,'smooth_stone'); (q.box(-1,6,0,1,7,0,'smooth_stone') if h>4 else None); q.set(0,2,1 if False else 0,RC[k]); q.set(0,1,-1 if s_>0 else 1,RC[k]) if False else None; q.set(-s_*2,1,0,f'polished_andesite_slab'); q.set(0,3+h if h<5 else 8,0,RC[k] if h>4 else 'air')
    # thirteen glowing fissures radiating from the hall
    for k in range(13):
        a=k*360/13+7; p=pol(0,0,a,31); 
        for i in range(60):
            r=30+i; aa=a+6*math.sin(i*.17+k); x,z=pol(0,0,aa,r)
            if r>88 or (abs(x)<7 and z>0): continue
            g_=0; i0=F.get(x,1,z)
            if i0 and SOLID[i0]: continue
            F.set(x,0,z,'crying_obsidian' if i%4 else 'amethyst_block'); F.set(x,1,z,'air'); (F.set(x+1,0,z,'blackstone'),F.set(x,0,z+1,'blackstone')) if i%2 else None
            if i%9==4: F.set(x+1,1,z,'amethyst_cluster[facing=up]')
    # council hall: domed rotunda, dome half fallen
    RR=26; found(F,-RR,-RR,RR,RR,'stone_bricks',3,0) if False else None
    for x in range(-RR-2,RR+3):
        for z in range(-RR-2,RR+3):
            d=math.hypot(x,z)
            if d<=RR+2.3: clear(F,x,1,z,x,44,z); F.set(x,0,z,'polished_andesite' if d>RR-.5 else 'smooth_quartz')
            if d<=RR-1:
                a=(math.degrees(math.atan2(x,-z))-180/13+360*2)%360; sec=int((a)/(360/13)); e=abs((a%(360/13))-180/13)
                F.set(x,0,z,Mix('polished_diorite',3,'smooth_quartz',3,'diorite',1) if d>8 else 'polished_deepslate')
                if 9<d<22 and e>180/13-60/max(d,1): F.set(x,0,z,'gold_block' if (x+z)%3 else 'waxed_cut_copper')
                if 12.5<d<13.5 or 22<d<23: F.set(x,0,z,'polished_blackstone_bricks')
            if RR-1.3<d<=RR+.5:
                F.box(x,1,z,x,17,z,CW)
    for a in range(0,360,20):
        x,z=pol(0,0,a+10,RR-2.2); F.box(x,1,z,x,17,z,'quartz_pillar[axis=y]'); F.set(x,17,z,'chiseled_quartz_block'); x,z=pol(0,0,a+10,RR+1.6); F.box(x,0,z,x,12,z,'quartz_pillar[axis=y]'); F.set(x,13,z,'quartz_stairs[facing=%s]'%face_to(x,z,0,0))
        for b in(-3,0,3):
            xx,zz=pol(0,0,a+b,RR-.4); [F.set(xx,k,zz,'light_blue_stained_glass' if (k+a)%3 else 'yellow_stained_glass') for k in range(6,14)]; xx,zz=pol(0,0,a+b,RR+.2); [F.set(xx,k,zz,'light_blue_stained_glass' if (k+a)%3 else 'yellow_stained_glass') for k in range(6,14)]
    for x in range(-RR-1,RR+2):
        for z in range(-RR-1,RR+2):
            d=math.hypot(x,z); 
            if d<=RR+.6:
                t=math.sqrt(max(0,(RR+.8)**2-d*d))*.72; inner=math.sqrt(max(0,(RR-.8)**2-d*d))*.72 if d<RR-.8 else -1
                a=math.degrees(math.atan2(x,-z))%360; gone=d<9+3*math.sin(a*.07) or (20<a<120 and d<21+3*math.sin(a*.2)+rr.random()*2)
                for k in range(max(0,math.floor(inner)+1),round(t)+1):
                    if not gone: F.set(x,18+k,z,Mix('waxed_weathered_cut_copper',4,'waxed_oxidized_cut_copper',3,'waxed_exposed_cut_copper',1) if (x*x+z*z)%7 else 'gold_block')
    for s_ in((0,1),):      # south portal
        F.box(-4,1,RR-3,4,9,RR+3,'air'); F.box(-3,10,RR-3,3,11,RR+3,'air'); F.box(-5,0,RR,5,0,RR+4,'polished_andesite')
        for q in(-5,5): F.box(q,1,RR-1,q,13,RR+2,'quartz_bricks'); F.set(q,14,RR+2,'gold_block'); F.set(q,5,RR+3,'lantern') if False else None
        F.box(-5,12,RR-1,5,13,RR+2,'quartz_bricks'); F.set(0,13,RR+3,'gold_block'); F.box(-2,14,RR+1,2,14,RR+1,'gold_block')
    ang=[180+360/13*(k+1) for k in range(12)]       # thrones; the thirteenth place (due south entry axis = 0) faces the door at the north end
    for k in range(13):
        a=360/13*k; x,z=pol(0,0,a,18.5); f=face_to(x,z,0,0); q=F.sub(x,0,z,FR[f])
        if k==0:
            for i in range(-2,3):
                for j in range(-2,2): q.set(i,0,j,Mix('cobblestone',3,'gravel',2,'coarse_dirt',1))
            q.set(0,1,0,'air'); q.sign(0,1,-1,['','（這裡的地磚','被換過）',''],'dark_oak',0,glow=False); F.pt('seat.13',x,1,z+3,'north'); continue
        b=RC[k-1]; q.box(-1,1,-1,1,1,1,'smooth_quartz'); q.set(0,2,0,'quartz_stairs[facing=north]'); q.box(-1,2,-1,1,5,-1,b); q.set(-1,2,0,'quartz_slab[type=top]'); q.set(1,2,0,'quartz_slab[type=top]'); q.set(0,6,-1,'gold_block'); q.set(0,1,2,'quartz_stairs[facing=north]'); q.sign(2,1,1,['',RN[k-1],'之座',''],'dark_oak',0,glow=True,color='yellow') if F.get(0,1,0) is not None else None
    for a in range(0,360,45): x,z=pol(0,0,a+22,11); F.set(x,1,z,'stone_brick_wall'); F.set(x,2,z,'stone_brick_wall'); F.set(x,3,z,'lantern')
    glow_area(F,-21,4,-21,21,21,6,14); glow_area(F,-18,12,-18,18,18,7,14)
    # rubble of the fallen dome
    for k in range(60):
        a,r=rr.uniform(20,120),rr.uniform(8,24); x,z=pol(0,0,a,r); F.soft(x,1,z,rr.choice(['waxed_weathered_cut_copper','stone_brick_slab','waxed_cut_copper_slab','cobblestone','stone_brick_stairs','gravel'])) if r>9 else None
    # ruined quarters
    n=0
    for (r,cnt,off) in((38,9,20),(60,15,6),(83,20,3)):
        for i in range(cnt):
            a=off+i*360/cnt; x,z=pol(0,0,a,r)
            if abs(x)<15 and z>0: continue
            w,d=rr.randint(8,11),rr.randint(7,10); f=face_to(x,z,0,0); q=lot(x,z,w,d,f,y=y); n+=1
            if any(math.hypot(*[q.p(i_,0,j_)[0],q.p(i_,0,j_)[2]][:2])>R-5 for i_ in(0,w-1) for j_ in(0,d-1)): continue
            ruin(q,w,d,rr.randint(4,9),rr.choice([CW,RUB,Mix('bricks',3,'stone_bricks',3,'cracked_stone_bricks',2),Mix('diorite',3,'calcite',2,'stone_bricks',3)]),seed=n+200,burn=rr.random()<.15)
    dt=TR.bank(TR.dead,5,170,wood='stripped_oak_log'); 
    for k in range(26):
        a,r=rr.random()*360,rr.uniform(31,86); x,z=pol(0,0,a,r)
        if all(F.get(x+i,1,z+j)==0 for i in(-1,0,1) for j in(-1,0,1)) and not(abs(x)<9 and z>0): TR.stamp(W.A,None,x,y+1,z,rr.choice(dt))
    # delegation camp inside the south gate
    camp(-26,72,'blue',3,8,31); camp(27,74,'red',3,8,32,'acacia'); camp(-24,50,'purple',3,8,33)
    F.pt('npc.delegate_dawn',-5,1,60,'south',label='女王伊莉絲（冠都）'); F.pt('npc.delegate_deep',0,1,58,'south',label='矮人王布隆（冠都）'); F.pt('npc.delegate_ember',5,1,60,'south',label='大酋長葛洛克（冠都）'); F.pt('town.crown',0,1,84,'north'); F.pt('npc.council',0,1,12,'south',label='議事廳回聲')
    stone_bridge(Fr(0,y-1,119),27,5,4,CW,arches=4,deck=CP,bed=-18)
    for x in range(-6,7):
        for z in range(145,172): 
            g_=ground(x,z); (W.put(x,g_,z,CP.pick(W.rng)) if abs(x)<4 and g_>=63 else None)
    for a in range(0,360,30):
        for r in(48,74): x,z=pol(0,0,a+14,r); lamp(F,x,1,z,'stone_brick_wall','soul_lantern' if a%60 else 'lantern',2) if F.get(x,1,z)==0 else None
    for (x,z) in((-14,40),(16,46),(-52,20),(50,28),(-40,-36),(44,-40),(0,-52),(-20,-70),(26,-66),(62,-10),(-66,-14),(-8,-40)): (F.mob('crown',x,1,z) if F.get(x,1,z)==0 and F.get(x,2,z)==0 else None)
# ------------------------------------------------ the Nameless City
NW=Mix('diorite',4,'calcite',3,'polished_diorite',3,'smooth_stone',1.5,'andesite',1); ND=Mix('deepslate_tiles',4,'deepslate_bricks',3,'polished_deepslate',3); NF=Mix('polished_andesite',3,'smooth_stone',2,'polished_diorite',2,'stone_bricks',2,'sculk',.25); WH=Mix('calcite',4,'smooth_quartz',3,'diorite',1)
def nhouse(F,w,d,h,rng):
    """tall blank-faced house, door south"""
    found(F,0,0,w-1,d-1,NW,10); clear(F,0,1,0,w-1,h+10,d-1); F.box(0,0,0,w-1,0,d-1,'polished_deepslate'); F.walls(0,1,0,w-1,h,d-1,NW); F.box(1,h,1,w-2,h,d-2,'deepslate_tiles')
    for x in(0,w-1):
        for z in(0,d-1): F.box(x,1,z,x,h,z,'polished_deepslate')
    for k in range(1,h,6): F.walls(0,k,0,w-1,k,d-1,'polished_deepslate')
    gable(F,0,0,w-1,d-1,h+1,'deepslate_tile','z',1,NW,'deepslate_brick')
    for k in range(3,h-1,4):
        for x in range(2,w-2,2):
            for z in(0,d-1): F.box(x,k,z,x,k+1,z,'white_stained_glass' if rng.random()<.6 else 'light_gray_stained_glass'); 
            F.set(x,k,1,'sea_lantern') if rng.random()<.5 else None; F.set(x,k,d-2,'pearlescent_froglight') if rng.random()<.5 else None
        for z in range(2,d-2,2):
            for x in(0,w-1): F.box(x,k,z,x,k+1,z,'white_stained_glass' if rng.random()<.5 else 'light_gray_stained_glass')
    m=(w-1)//2; F.box(m,1,d-1,m,2,d-1,'air'); F.box(m-1,1,d-1,m-1,3,d-1,WH); F.box(m+1,1,d-1,m+1,3,d-1,WH); F.set(m,3,d-1,WH)
def hanging_spire(F,x,ytop,z,r,l):
    for k in range(l):
        q=r*(1-(k/l)**1.5)+.2; disc(F,x,ytop-k,z,q,NW if k%6 else 'polished_deepslate')
        if k%6==3 and q>1.6: [F.set(x+round(q*a),ytop-k,z+round(q*b),'sea_lantern') for a,b in((1,0),(-1,0),(0,1),(0,-1))]
    F.set(x,ytop-l,z,'soul_lantern[hanging=true]')
def person(F,x,y,z): F.set(x,y,z,'diorite_wall'); F.set(x,y+1,z,'smooth_quartz')
FY=-34
def nameless():
    Y0=68; F=Fr(0,0,0); rr=random.Random(171); D=Dig(F); st=Mix('stone_bricks',3,'deepslate_bricks',4,'cracked_deepslate_bricks',2); D.mat('s',st,Mix('polished_deepslate',3,'deepslate_tiles',2)); D.mat('c',Mix('deepslate',6,'tuff',2,'cobbled_deepslate',2,'sculk',.35),NF,Mix('deepslate',6,'tuff',2,'cobbled_deepslate',1))
    # big cavern, numpy-carved for speed
    g=np.arange(-92,93); X,Z=np.meshgrid(g,g); q=np.hypot(X,Z)/(84+3*np.sin(5*np.arctan2(Z,X))+2*np.sin(11*np.arctan2(Z,X)+1)); top=np.where(q<1,FY+60*np.sqrt(np.clip(1-q**4,0,1))+2.5*np.sin(X*.31)*np.cos(Z*.27),-99)
    rng=np.random.default_rng(4); wl=np.array([B(a) for a in('deepslate','deepslate','deepslate','tuff','cobbled_deepslate','sculk')],np.uint16)
    for y in range(FY-3,34):
        S_=W.A[y+64,768-92:768+93,768-92:768+93]; ins=(top>=y)&(y>FY); near=(q<1.06)&~ins&(y<=np.maximum(top,FY)+3)
        S_[near]=wl[rng.integers(0,6,near.sum())]; S_[ins]=0
        if y==FY: S_[q<1.03]=np.array([B(a) for a in('polished_andesite','smooth_stone','polished_diorite','stone_bricks','polished_andesite','cracked_stone_bricks')],np.uint16)[rng.integers(0,6,(q<1.03).sum())]
    def air(x,y,z): return F.get(x,y,z)==0
    # shaft below the council hall: spiral stair r=6 around a pillar
    yb=40; cyl(F,0,yb,Y0+1,0,7,st,6); 
    for y in range(yb,Y0+1): disc(F,0,y,0,6,'air'); disc(F,0,y,0,1.2,'polished_deepslate' if y%5 else 'sea_lantern')
    disc(F,0,yb-1,0,7,'polished_deepslate')
    from s1 import spiral
    aa=spiral(F,1.5,yb-1,Y0,0,'deepslate_tile_slab',None,-1,3)
    disc(F,0,Y0+1,0,7.4,'polished_deepslate_wall',6.4)
    # landing where the stair reaches the hall floor
    for x in range(-8,9):
        for z in range(-8,9):
            d=math.hypot(x,z); a=math.degrees(math.atan2(x,-z))%360; df=(aa-a)%360
            if 1.4<d<=8.2 and (df<8 or df>320): 
                for k in(1,2,3): F.set(x,Y0+k,z,'air')
                F.set(x,Y0,z,'polished_deepslate')
    disc(F,0,Y0,0,7.5,'polished_deepslate',6.2); disc(F,0,Y0+1,0,1.2,'polished_deepslate'); F.set(0,Y0+2,0,'soul_lantern')
    # kings' gallery going south and down
    z0,z1=6,82; drop=yb-0; 
    gx=lambda z:round(16*(z-z0)/(z1-z0))
    for z in range(z0,z1+1):
        t=(z-z0)/(z1-z0); D.box(gx(z)-3,round(yb-drop*t),z,gx(z)+3,round(yb-drop*t)+6,z,'s')
    D.box(-6,0,78,20,8,90,'s'); D.box(-4,0,62,4,8,80,'s'); D.build(); F.box(-2,yb,4,2,yb+4,8,'air'); F.box(-2,yb-1,4,2,yb-1,8,'polished_deepslate'); prev=None
    for z in range(z0,z1+1):
        t=(z-z0)/(z1-z0); v=round(yb-drop*t); c=gx(z)
        if prev is not None and v<prev: F.box(c-3,v,z,c+3,v,z,'deepslate_tile_stairs[facing=north]') 
        prev=v
        if z%6==0: 
            for s_ in(-1,1): 
                if SOLID[F.get(c+s_*4,v+3,z)]: F.set(c+s_*3,v+3,z,'soul_wall_torch[facing=%s]'%('west' if s_>0 else 'east'))
            k=(z//6)%13; c2=gx(z+2); F.box(c2-4,v+1,z+2,c2-4,v+3,z+2,RC[k] if k<12 else 'calcite') if z+2<76 else None; F.box(c2+4,v+1,z+2,c2+4,v+3,z+2,RC[k] if k<12 else 'calcite') if z+2<76 else None
        if z%5==0: F.set(c,v+4,z,'light[level=14]')
    F.lectern(7,0,89,'north','刻在門內側的字',['第一年：我們敲門。','第十年：我們忘了外面的太陽是什麼顏色。','第一百年：我們忘了自己的名字。','第三百年：門，裂了。']); F.set(0,5,84,'light[level=14]'); F.set(8,5,84,'light[level=14]'); F.set(15,5,84,'light[level=14]'); F.set(-5,0,88,'soul_campfire'); F.set(19,0,88,'soul_campfire')
    for k in range(13): F.box(-5+k*2,2,91,-5+k*2,5,91,RC[k] if k<12 else 'calcite')
    # balcony + monumental stair (north, down)
    F.box(-9,-1,58,9,-1,66,'polished_deepslate'); F.box(-9,-3,58,9,-2,66,ND); clear(F,-9,0,58,9,9,66)
    for z in range(58,66): 
        for s_ in(-9,9): F.set(s_,0,z,'polished_deepslate_wall'); F.set(s_,1,z,'soul_lantern') if z%4==2 else None
    for x in list(range(-9,-6))+list(range(7,10)): F.set(x,0,58,'polished_deepslate_wall')
    for i in range(33):
        z=57-i; yy=-2-i+1; F.box(-6,yy-1,z,6,yy-1,z,'deepslate_tile_stairs[facing=south]'); F.box(-6,max(FY,yy-7),z,6,yy-2,z,NW); clear(F,-6,yy,z,6,yy+6,z)
        for s_ in(-7,7): F.box(s_,max(FY,yy-7),z,s_,yy,z,WH if i%8==0 else 'polished_deepslate'); (F.box(s_,yy+1,z,s_,yy+2,z,'polished_deepslate_wall'),F.set(s_,yy+3,z,'soul_lantern')) if i%8==0 else None
    for z in(52,44,36): [F.box(x,FY,z,x+2,-2-(57-z)-6,z+2,NW) for x in(-6,4)]
    # avenue and streets
    for z in range(-22,26):
        for x in range(-6,7): F.set(x,FY,z,'polished_blackstone_bricks' if abs(x)<6 else 'calcite'); 
        if z%5==0: [person(F,s_*(7+(i*3)%5),FY+1,z+i) for s_ in(-1,1) for i in range(3) if air(s_*(7+(i*3)%5),FY+1,z+i)]
        if z%12==0: [(F.box(s_*6,FY+1,z,s_*6,FY+3,z,'polished_deepslate_wall'),F.set(s_*6,FY+4,z,'soul_lantern')) for s_ in(-1,1)]
    cnt=0
    for (r,c,off) in((34,9,38),(50,14,30),(67,18,28)):
        for i in range(c):
            a=(off+i*360/c)%360; x,z=pol(0,0,a,r)
            if abs(x)<15 and z>-26 or (abs(x)<31 and z<-14) or (abs(x)<13): continue
            w,d=rr.choice((7,9)),rr.choice((7,9)); f=face_to(x,z,0,z) if abs(x)>16 else face_to(x,z,0,0); q=lot(x,z,w,d,f,y=FY); ok=all(math.hypot(q.p(i_,0,j_)[0],q.p(i_,0,j_)[2])<79 for i_ in(0,w-1) for j_ in(0,d-1)); mh=(24 if r<60 else 13)
            if ok and not any(F.w.get(*q.p(i_,2,j_)) for i_ in range(-1,w+1,2) for j_ in range(-1,d+1,2)): nhouse(q,w,d,rr.randint(8,mh),rr); cnt+=1
    for k in range(24):
        a,r=rr.random()*360,rr.uniform(8,66); x,z=pol(0,0,a,r); yt=next((v for v in range(34,FY,-1) if air(x,v,z) and not air(x,v+1,z)),None)
        if yt and yt>6 and not(abs(x)<14 and z>18): hanging_spire(F,x,yt+1,z,rr.uniform(2.4,5),rr.randint(12,24))
    for k in range(60):     # sculk and candles
        a,r=rr.random()*360,rr.uniform(10,78); x,z=pol(0,0,a,r)
        if air(x,FY+1,z): F.set(x,FY+1,z,rr.choice(['candle[candles=3,lit=true]','white_candle[candles=2,lit=true]','sculk_sensor' if False else 'soul_lantern','diorite_wall'])); F.set(x,FY,z,'sculk')
    # throne hall + arena
    az=-50; A_=F.sub(0,FY,az); RA=24
    for x in range(-RA-4,RA+5):
        for z in range(-RA-4,RA+5):
            d=math.hypot(x,z)
            if d<=RA+3.4:
                t=24+round(math.sqrt(max(0,(RA+3.4)**2-d*d))*.35)
                for k in range(1,t+1): 
                    if d>RA+.5 or k>=t-1: A_.set(x,k,z,ND if k%8 else 'calcite')
                    else: A_.set(x,k,z,'air')
                A_.set(x,0,z,'polished_blackstone'); A_.set(x,-1,z,'deepslate')
                if d<=RA:
                    a=(math.degrees(math.atan2(x,-z))+180/13)%360; sec=int(a/(360/13)); e=a%(360/13)
                    A_.set(x,0,z,Mix('polished_andesite',3,'polished_diorite',3,'smooth_stone',2))
                    if 10<d<20 and abs(e-180/13)<58/max(d,1): A_.set(x,0,z,RC[sec-1] if sec else 'smooth_quartz')
                    if 9<d<=10 or 20<=d<21: A_.set(x,0,z,'gold_block' if (x*3+z)%4==0 else 'calcite')
                    if d<3.3: A_.set(x,0,z,'crying_obsidian')
    for k in range(13):
        x,z=pol(0,0,k*360/13+360/26,RA-1.6); A_.box(x-1,1,z-1,x+1,22,z+1,WH); A_.box(x-1,1,z-1,x+1,1,z+1,'chiseled_deepslate'); A_.box(x-1,12,z-1,x+1,12,z+1,'gold_block'); A_.set(x,9,z,'sea_lantern'); X2,Z2=pol(0,0,k*360/13+360/26,RA-3.4); A_.set(X2,4,Z2,'soul_wall_torch[facing=%s]'%face_to(x,z,0,0)) if SOLID[A_.get(X2-DIR[face_to(x,z,0,0)][0],4,Z2-DIR[face_to(x,z,0,0)][1])] else None
    A_.box(-5,1,RA-3,5,12,RA+4,'air'); A_.box(-4,13,RA-3,4,14,RA+4,'air'); A_.box(-2,15,RA-3,2,15,RA+4,'air')
    for s_ in(-1,1): A_.box(s_*6,1,RA-1,s_*6,16,RA+5,WH); A_.box(s_*9,1,RA+3,s_*9,20,RA+5,NW); A_.set(s_*6,17,RA+5,'gold_block'); giant(A_.sub(s_*13,0,RA+6),16,WH,eye='smooth_quartz')
    A_.box(-6,16,RA+1,6,18,RA+5,NW); A_.box(-5,17,RA+5,5,17,RA+5,'gold_block')
    # throne: vast, empty-crowned
    T_=A_.sub(0,0,-RA+3); T_.box(-7,1,-4,7,1,4,'polished_blackstone'); T_.box(-5,2,-4,5,2,2,'polished_blackstone'); T_.box(-7,1,5,7,1,5,'polished_blackstone_stairs[facing=north]'); T_.box(-5,2,3,5,2,3,'polished_blackstone_stairs[facing=north]'); T_.box(-3,3,-3,3,4,0,'smooth_quartz'); T_.box(-4,3,-4,4,14,-3,NW); T_.box(-4,3,-3,-4,7,1,WH); T_.box(4,3,-3,4,7,1,WH); 
    for k in range(-4,5,2): T_.box(k,15,-4,k,17+(4-abs(k)),-3,WH); T_.set(k,18+(4-abs(k)),-3,'gold_block')
    for k in range(13):      # floating broken crown above the arena
        a=k*360/13; x,z=pol(0,0,a,6); A_.box(x,17,z,x,18,z,'gold_block'); A_.set(x,19+(k%2)*2,z,'gold_block'); A_.set(x,19,z,'gold_block') if k%2 else None; A_.set(x,16,z,RC[k-1].split('[')[0] if k else 'smooth_quartz') if k else None
    disc(A_,0,17,0,6,'gold_block',5.2); [A_.set(*pol(0,0,a,6)[:1],17,pol(0,0,a,6)[1],'air') for a in(40,52,64,200,210)]
    for a in range(0,360,40): 
        x,z=pol(0,0,a,14); [A_.set(x,k,z,'chain') for k in range(15,27) if A_.get(x,k,z)==0]; A_.set(x,14,z,'soul_lantern[hanging=true]')
    for x in range(-20,21,5):
        for z in range(-20,21,5):
            if math.hypot(x,z)<21: 
                for k in(3,8,14,20): A_.set(x,k,z,'light[level=15]') if A_.get(x,k,z)==0 else None
    for x in range(-78,79,6):
        for z in range(-78,79,6):
            if math.hypot(x,z)<81: 
                for k in(3,9,15,22,30,38): F.set(x,FY+k,z,'light[level=%d]'%(15 if k<16 else 13)) if air(x,FY+k,z) else None
    F.pt('npc.lastelder',2,FY+3,az-RA+6+2,'south',label='燈伯（無名城）'); T_.sign(0,3,2,['第十三席','','（等待刻上名字）',''],'dark_oak',0,glow=True,color='white'); F.pt('seat.name',0,FY+3,az-RA+6+1,'north')
    lift(F,None,19,-70,FY+1,Y0,'south') if False else None
    # way out: bubble lift behind the throne hall to the surface ruins
    lx,lz=30,-62; 
    for x in range(22,31): F.box(x,FY+1,lz,x,FY+3,lz+1,'air') if x<30 else None
    lift(F,None,lx,lz,FY+1,Y0,'south'); 
    F.pt('gate.nameless',0,yb,4,'south'); F.pt('dungeon.nameless',0,0,74,'north'); F.pt('boss.nameless',0,FY+1,az,'south'); F.pt('arena.nameless',0,FY+1,az+RA-4,'north'); W.pts['gate.box']=dict(x=-3,y=yb,z=7,x2=3,y2=yb+6,z2=9,yaw=0)
    for x,z in((-18,10),(18,12),(-22,-6),(24,-4),(0,14),(0,-4),(-34,18),(36,20),(-12,-14),(12,-14)): (F.mob('nameless',x,FY+1,z) if air(x,FY+1,z) and air(x,FY+2,z) else None)
    print('  nameless houses',cnt)
def hen():
    cx,cz=640,470; y=ground(cx,cz); F=Fr(cx,y,cz); rr=random.Random(181)
    disc(F,0,0,0,11,Mix('grass_block',4,'coarse_dirt',2,'hay_block',1)); Y_=Mix('yellow_wool',4,'gold_block',2,'yellow_concrete',2)
    for k in range(3): disc(F,0,1+k,-2,8-k*.6,Mix('hay_block',4,'spruce_wood',1) ,5.4-k*.4)
    ell(F,0,7,-2,6.5,5.5,7.5,Y_); ell(F,0,13,3,3.2,4.4,3.2,Y_); ell(F,0,16.5,4,3.1,3,3.2,Y_); ell(F,0,11,-9.5,2,4,2.4,Y_); 
    for s_ in(-1,1): ell(F,s_*6.2,7.5,-2.5,1.4,3.4,5,Mix('yellow_terracotta',2,'gold_block',1,'orange_wool',1)); F.set(s_*3,17,5,'black_concrete'); F.set(s_*3,18,5,'smooth_quartz')
    F.box(-1,16,7,1,16,9,'orange_concrete'); F.box(0,15,7,0,15,9,'orange_terracotta'); F.box(-1,14,7,1,14,7,'red_concrete'); F.box(0,19,2,0,21,2,'red_concrete'); F.box(0,19,4,0,22,4,'red_concrete'); F.box(0,19,6,0,20,6,'red_concrete')
    for k in range(9): a=k*40; x,z=pol(0,0,a,10); F.set(x,1,z,'smooth_quartz' if k%3 else 'gold_block'); F.set(x,2,z,'smooth_quartz_slab') if k%3 else None
    for a in(60,120,240,300): x,z=pol(0,0,a,11); lamp(F,x,1,z,'oak_fence','lantern',2)
    F.pt('npc.hen',0,1,9,'south',label='神雞天墜'); F.pt('hidden.hen',0,1,11,'north'); F.sign(3,1,10,['金雞聖殿','','牠看著你。','牠什麼都知道。'],'oak',0,glow=True,color='yellow')
    for z in range(12,30):
        for x in(-1,0,1): 
            if ground(cx+x,cz+z)<63: W.put(cx+x,63,cz+z,B('oak_planks')); (W.put(cx+x,62,cz+z,B('oak_log')) if z%4==0 and x else None); [W.put(cx+x,63+k,cz+z,0) for k in(1,2)]
            else: W.put(cx+x,ground(cx+x,cz+z),cz+z,B('dirt_path'))

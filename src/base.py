"""Fill the block world from the heightmap: strata, surfaces, water, trees, plants, road surface. Saves base.npy + meta.npz"""
import time, random, numpy as np, pickle
import terrain as T, trees as TR
from mc import B, Mix, NY, YMIN, WORK
N=T.N; HALF=T.HALF; SEA=T.SEA; t0=time.time()
Yf,M=T.build(); Yf,road,near,segs,droad=T.roads(Yf,M); print('terrain',round(time.time()-t0,1))
X,Z,zone,t,R=M['X'],M['Z'],M['zone'],M['t'],M['R']; H=np.round(Yf).astype(int)-1        # H = y of the top solid block
H=np.where(Yf<SEA,np.floor(Yf).astype(int)-1,np.maximum(H,SEA-1)); al=T.ALLI[zone]; rng=np.random.default_rng(3)
gy,gx=np.gradient(Yf); slope=np.hypot(gx,gy)
n1=T.fbm(X,Z,42,901,3); n2=T.fbm(X,Z,13,911,2); n3=rng.random((N,N)); n4=T.fbm(X,Z,90,921,3)
outer=(t+n2*.18)>.5; isl=R<100
water=H<SEA-1
L={}
def lay(name): L[name]=B(name); return L[name]
top=np.full((N,N),B('grass_block'),np.uint16); fill=np.full((N,N),B('dirt'),np.uint16); core=np.full((N,N),B('stone'),np.uint16)
def put(mask,a,f=None,c=None):
    if isinstance(a,(list,tuple)):
        ids=[B(q[0]) for q in a]; w=np.cumsum([q[1] for q in a],dtype=float); w/=w[-1]; pick=np.array(ids,np.uint16)[np.searchsorted(w,n3*.9999)]
        top[mask]=pick[mask]
    else: top[mask]=B(a)
    if f: fill[mask]=B(f)
    if c: core[mask]=B(c)
z=lambda k:(zone==k)&outer&~isl
steep=slope>1.15; mid=~outer&~isl
# inner ring
put(mid&(al==0)&(n1>.33),[('grass_block',5),('coarse_dirt',1)]); put(mid&(al==2)&(n1>.12),[('podzol',4),('grass_block',3),('coarse_dirt',1)]); put(mid&(al==2)&(n1<-.35),[('grass_block',3),('gravel',1),('stone',1)])
put(mid&(al==1)&(n1>.15),[('coarse_dirt',3),('grass_block',4),('packed_mud',1)]); put(mid&steep,[('stone',3),('andesite',2),('cobblestone',1),('grass_block',1)],'stone')
# 0 dwarf
m=z(0); put(m,'snow_block','dirt'); put(m&(slope>.85),[('stone',4),('andesite',2),('tuff',2),('snow_block',3)],'stone'); put(m&(slope>1.6),[('stone',4),('andesite',3),('tuff',2),('deepslate',1)],'stone'); put(m&(n1>.42)&~steep,'packed_ice','packed_ice')
# 1 angel
m=z(1); put(m&(slope>.8),[('calcite',4),('diorite',3),('grass_block',2)],'calcite'); put(m&(slope>1.3),[('calcite',5),('diorite',3),('white_concrete_powder',1)],'calcite'); put(m&(n1>.45)&~steep,[('calcite',2),('grass_block',3)],'calcite'); 
# 2 elf
m=z(2); put(m&(n1>.18),[('moss_block',5),('grass_block',2),('rooted_dirt',.5)]); put(m&(n1<-.3),[('podzol',4),('grass_block',3)]); put(m&steep,[('mossy_cobblestone',2),('moss_block',3),('stone',2)],'stone')
# 3 human, 4 halfling
m=z(3)|z(4); put(m&steep,[('stone',3),('grass_block',2),('andesite',1)],'stone')
# 5 demon
m=z(5); put(m,[('netherrack',6),('blackstone',2),('nether_wart_block',.4)],'netherrack','blackstone'); put(m&(n1>.1),[('crimson_nylium',7),('netherrack',2)],'netherrack'); put(m&(n1<-.28),[('blackstone',5),('basalt',2),('magma_block',.5),('gravel',1)],'blackstone'); put(m&(slope>1),[('blackstone',5),('basalt',3),('netherrack',2)],'blackstone')
# 6 dragon
m=z(6); put(m,[('tuff',4),('gravel',2),('basalt',2),('coarse_dirt',1)],'tuff','basalt'); put(m&(n1>.2),[('smooth_basalt',4),('basalt',3),('tuff',2)],'smooth_basalt'); put(m&(n1<-.3),[('gravel',3),('gray_concrete_powder',3),('tuff',2)],'tuff'); put(m&(slope>1),[('basalt',4),('smooth_basalt',3),('blackstone',3)],'basalt'); put((M['dv']<60)&(M['dv']>=22),[('blackstone',4),('basalt',4),('magma_block',1),('smooth_basalt',2)],'blackstone','basalt')
# 7 orc
m=z(7); put(m,[('red_sand',6),('coarse_dirt',1),('orange_terracotta',1)],'red_sandstone','terracotta'); put(m&(n1>.2),[('coarse_dirt',4),('red_sand',3),('packed_mud',1)],'terracotta'); bad=m&(slope>.75)
# 8 beast
m=z(8); put(m&(n1>.15),[('podzol',4),('grass_block',3),('moss_block',1)]); put(m&(n1<-.35),[('moss_block',4),('grass_block',3)]); put(m&steep,[('mossy_cobblestone',3),('stone',3),('moss_block',2)],'stone')
# 9 undead
m=z(9); put(m&(n1>.05),[('mud',4),('grass_block',3),('coarse_dirt',1)]); put(m&(n1<-.3),[('podzol',3),('grass_block',2),('mud',2)])
# 10 dark elf
m=z(10); put(m,[('mycelium',5),('podzol',2),('coarse_dirt',.6)],'dirt','deepslate'); put(m&(n1>.22),[('warped_nylium',6),('mycelium',1)],'dirt'); put(m&(n1<-.32),[('podzol',4),('moss_block',1),('mycelium',2)]); put(m&steep,[('deepslate',4),('tuff',2),('cobbled_deepslate',2)],'deepslate')
# 11 golem
m=z(11); put(m,[('stone',4),('andesite',3),('gravel',2),('tuff',2)],'stone'); put(m&(n1>.1)&~steep,[('grass_block',5),('gravel',1),('moss_block',1)]); put(m&(n1<-.35),[('gravel',4),('cobblestone',2),('andesite',2)],'stone'); put(m&steep,[('andesite',4),('stone',4),('tuff',3)],'stone')
# coast + water beds
sand=(H>=SEA-1)&(H<=SEA+1)&(M['e']<34)&(M['e']>-5)
for zs,a,f in(((5,6),[('blackstone',2),('basalt',2),('gravel',2)],'blackstone'),((7,),'red_sand','red_sandstone'),((0,11),[('gravel',3),('stone',2)],'stone')):
    put(sand&np.isin(zone,zs),a,f)
put(sand&~np.isin(zone,(5,6,7,0,11)),'sand','sandstone')
put(water,[('sand',3),('gravel',2),('clay',.4)],'sandstone'); put(water&(M['riv']<6),[('gravel',4),('sand',2),('stone',1),('clay',.6)],'gravel'); put(water&M['pool'],[('mud',4),('clay',1)],'mud'); put(water&(M['rl']<140),[('gravel',3),('stone',2),('sand',1)],'stone')
put(isl,[('stone_bricks',3),('cracked_stone_bricks',1),('cobblestone',2),('grass_block',3),('gravel',1)],'stone')
top[M['rift']]=B('lava'); fill[M['rift']]=B('blackstone')
# road surface
rs=lambda k:road&k&~water
put(rs(al==0),[('dirt_path',7),('coarse_dirt',2),('gravel',1),('cobblestone',.7)]); put(rs(al==2),[('gravel',4),('cobbled_deepslate',3),('stone',2),('cobblestone',2)],'stone'); put(rs(al==1),[('coarse_dirt',3),('packed_mud',3),('granite',1.5),('gravel',1)]); put(rs((zone==5)&outer),[('polished_blackstone_bricks',3),('blackstone',3),('gilded_blackstone',.2),('basalt',1)],'blackstone'); put(rs((zone==0)&outer),[('stone_bricks',2),('cobblestone',3),('snow_block',3),('gravel',2)]); put(rs((zone==1)&outer),[('smooth_quartz',3),('calcite',3),('diorite',1.5),('polished_diorite',1.5)]); put(rs((zone==7)&outer),[('cut_red_sandstone',2),('red_sandstone',2),('packed_mud',2),('coarse_dirt',2)])
A=np.zeros((NY,N,N),np.uint16); strata=[B(q) for q in('terracotta','orange_terracotta','orange_terracotta','terracotta','red_terracotta','yellow_terracotta','terracotta','orange_terracotta','brown_terracotta','white_terracotta','light_gray_terracotta','orange_terracotta')]
ds,st,bed,wat,air=B('deepslate'),core,B('bedrock'),B('water'),0
wob=np.round(n4*3).astype(int); badz=(zone==7)&outer
for y in range(YMIN,200):
    S=A[y-YMIN]
    if y==YMIN: S[:]=bed; continue
    if y<0: S[:]=ds; continue
    if y<30:
        S[:]=core; continue
    S[y<=H]=core[y<=H]; q=(y<H)&(y>=H-3); S[q]=fill[q]; q=(y==H); S[q]=top[q]
    q=badz&(y<=H)&(y<H-0)&(slope>.4)|(bad&(y<=H)); 
    if q.any(): S[q]=np.array(strata,np.uint16)[(y+wob[q])%len(strata)]
    q=(y>H)&(y<SEA)&water; S[q]=wat
print('fill',round(time.time()-t0,1))
# volcano lava
dv=M['dv']; lv=int(SEA+38); c=(dv<21); 
for y in range(lv-14,lv+1): S=A[y-YMIN]; q=c&(H<y); S[q]=B('lava'); 
# road steps: slabs where the neighbour is one higher
up=np.zeros((N,N),bool)
for a,s in((0,1),(0,-1),(1,1),(1,-1)): up|=(np.roll(H,s,a)==H+1)&np.roll(road,s,a)
slab=np.where(al==0,B('cobblestone_slab'),np.where(al==2,B('cobbled_deepslate_slab'),B('granite_slab'))); slab[(zone==5)&outer]=B('blackstone_slab'); slab[(zone==1)&outer]=B('smooth_quartz_slab'); slab[(zone==7)&outer]=B('red_sandstone_slab'); slab[(zone==0)&outer]=B('stone_brick_slab')
q=road&up&~water; zz,xx=np.nonzero(q); A[H[q]+1-YMIN,zz,xx]=slab[q]; dp=top[q]==B('dirt_path'); A[H[q][dp]-YMIN,zz[dp],xx[dp]]=B('coarse_dirt')
keep=near.copy()
for j,(x,zc,pr,br,_) in T.SITES.items(): keep|=np.hypot(X-x,Z-zc)<pr+1
keep|=isl|(np.hypot(X-T.CHICK[0],Z-T.CHICK[1])<20)|((np.abs(X)<14)&(Z>0)&(R<190))
# ---------- trees ----------
bk=TR.bank; V=[]
g=dict(
 plains=bk(TR.bigoak,5,1)+bk(TR.oak,5,2), meadow=bk(TR.oak,6,3)+bk(TR.birch,3,4)+bk(TR.bigoak,3,5), elf=bk(TR.silver,9,6)+bk(TR.birch,7,7)+bk(TR.bush,3,8,lv='azalea_leaves'), cherry=bk(TR.cherry,9,9),
 taiga=bk(TR.spruce,9,10)+bk(TR.spruce,4,11,big=True), snow=bk(TR.spruce,9,12), jung=bk(TR.jungle,7,13)+bk(TR.jungle,8,14,big=True)+bk(TR.bush,7,15), sav=bk(TR.acacia,10,16)+bk(TR.bush,2,17,lv='acacia_leaves'),
 swamp=bk(TR.swampoak,9,18)+bk(TR.dead,5,19), delf=bk(TR.shroom,8,20)+bk(TR.shroom,6,21,cap='warped_wart_block',stem='warped_stem')+bk(TR.shroom,4,22,cap='magenta_terracotta',flat=True)+bk(TR.bigoak,5,23,wood='dark_oak_log',lv=('dark_oak_leaves',)),
 demon=bk(TR.crimson,9,24)+bk(TR.spike,6,25,mat=['blackstone','basalt[axis=y]','blackstone']), ash=bk(TR.dead,7,26,wood='polished_basalt')+bk(TR.spike,6,27,mat=['basalt[axis=y]','smooth_basalt','blackstone']), orc=bk(TR.dead,5,28,wood='stripped_acacia_log')+bk(TR.spike,6,29,mat=['terracotta','orange_terracotta','red_sandstone']),
 golem=bk(TR.rock,9,30,mat=['andesite','stone','tuff','mossy_cobblestone'])+bk(TR.spruce,4,31), rocks=bk(TR.rock,8,32,mat=['stone','andesite','mossy_cobblestone']), palm=bk(TR.palm,6,33))
rr=random.Random(11); cnt=0
def scatter(mask,bankname,cell,prob,maxslope=1.1,ng=None,embed=0):
    global cnt
    tp=g[bankname]; jx=rng.random((N//cell+1,N//cell+1)); jz=rng.random((N//cell+1,N//cell+1)); pr=rng.random((N//cell+1,N//cell+1))
    for a in range(N//cell):
        for b in range(N//cell):
            xi,zi=int((b+jx[a,b])*cell),int((a+jz[a,b])*cell)
            if xi>=N or zi>=N or not mask[zi,xi] or keep[zi,xi] or water[zi,xi] or slope[zi,xi]>maxslope: continue
            p=prob if ng is None else prob*max(0,min(2,1+ng[zi,xi]*2.4))
            if pr[a,b]>p: continue
            h=H[zi,xi]
            if A[h-YMIN,zi,xi]==B('lava') or droad[zi,xi]<5: continue
            TR.stamp(A,H,xi-HALF,h+1-embed,zi-HALF,rr.choice(tp)); cnt+=1
grove=n4
scatter(z(3),'plains',16,.22,ng=grove); scatter(z(4),'plains',13,.2,ng=grove); scatter(z(2),'elf',7,.62); scatter(z(1),'cherry',11,.45,ng=grove); scatter(z(0)&(H<108),'snow',9,.35,ng=grove); scatter(z(8),'jung',7,.6); scatter(z(9),'swamp',10,.42); scatter(z(10),'delf',9,.6); scatter(z(5),'demon',11,.4,ng=grove); scatter(z(6)&(dv>75),'ash',13,.28); scatter(z(7),'orc',17,.3); scatter(z(11),'golem',14,.4,embed=1)
scatter(mid&(al==0),'meadow',11,.36,ng=grove); scatter(mid&(al==2),'taiga',9,.48,ng=grove); scatter(mid&(al==1),'sav',15,.4,ng=grove); scatter(mid,'rocks',34,.35,embed=1); scatter(sand&np.isin(zone,(7,8,4,3)),'palm',13,.3)
print('trees',cnt,round(time.time()-t0,1))
# ---------- plants ----------
zz,xx=np.nonzero(~water&~keep&(H<190)&(droad>3)); h=H[zz,xx]; tp=A[h-YMIN,zz,xx]; free=A[h+1-YMIN,zz,xx]==0; zz,xx,h,tp=zz[free],xx[free],h[free],tp[free]
zn=np.where(outer[zz,xx],zone[zz,xx],12+al[zz,xx]); r1=rng.random(len(zz)); fl=T.fbm(X,Z,22,955,2)[zz,xx]; gset=np.isin(tp,[B(q) for q in('grass_block','moss_block','podzol','mycelium','mud')])
def plant(m,items):   # items: (block, prob, flowerpatch?)
    acc=0.
    for b,p in items:
        q=m&(r1>=acc)&(r1<acc+p); acc+=p
        if b in('tall_grass','large_fern','lilac','rose_bush','peony','sunflower'):
            A[h[q]+1-YMIN,zz[q],xx[q]]=B(b+'[half=lower]'); u=A[h[q]+2-YMIN,zz[q],xx[q]]==0; A[h[q][u]+2-YMIN,zz[q][u],xx[q][u]]=B(b+'[half=upper]'); bad_=~u; A[h[q][bad_]+1-YMIN,zz[q][bad_],xx[q][bad_]]=0
        else: A[h[q]+1-YMIN,zz[q],xx[q]]=B(b)
G=gset; F=fl>.25
plant(G&(zn==3)&~F,[('short_grass',.22),('tall_grass',.02),('oxeye_daisy',.006),('cornflower',.006)]); plant(G&(zn==3)&F,[('short_grass',.2),('cornflower',.06),('poppy',.05),('oxeye_daisy',.04),('wheat[age=7]',.0)])
plant(G&(zn==4)&~F,[('short_grass',.2),('dandelion',.012),('azure_bluet',.01)]); plant(G&(zn==4)&F,[('short_grass',.16),('dandelion',.07),('poppy',.04),('sunflower',.02),('pink_tulip',.03),('orange_tulip',.03)])
plant(G&(zn==2)&~F,[('fern',.16),('short_grass',.08),('moss_carpet',.06),('large_fern',.015),('lily_of_the_valley',.015)]); plant(G&(zn==2)&F,[('lily_of_the_valley',.07),('allium',.06),('blue_orchid',.04),('fern',.12),('white_tulip',.04)])
pk=[B(f'pink_petals[facing={d},flower_amount={k}]') for d in('north','east') for k in(2,3,4)]
m=G&(zn==1); plant(m&~F,[('short_grass',.14),('white_tulip',.012)]); q=m&F&(r1<.5); A[h[q]+1-YMIN,zz[q],xx[q]]=np.array(pk,np.uint16)[rng.integers(0,len(pk),q.sum())]
plant(G&(zn==8),[('short_grass',.16),('fern',.14),('large_fern',.03),('tall_grass',.03),('moss_carpet',.03),('melon',.0015)]); plant(G&(zn==9),[('short_grass',.2),('fern',.05),('dead_bush',.02),('brown_mushroom',.012),('blue_orchid',.02)])
nyl=np.isin(tp,[B('warped_nylium'),B('crimson_nylium')]); plant(nyl&(zn==10),[('warped_roots',.2),('nether_sprouts',.16),('warped_fungus',.02)]); plant(G&(zn==10),[('brown_mushroom',.03),('red_mushroom',.015),('fern',.06),('allium',.012)]); plant(nyl&(zn==5),[('crimson_roots',.24),('crimson_fungus',.025)])
ds_=np.isin(tp,[B(q) for q in('red_sand','coarse_dirt','orange_terracotta')]); plant(ds_&((zn==7)|(zn==13)),[('dead_bush',.03)]); q=(tp==B('red_sand'))&(zn==7)&(r1>.994)
for a,b,c in zip(h[q],zz[q],xx[q]):
    if all(A[a+k-YMIN,b+dz,c+dx]==0 for k in(1,2,3) for dx,dz in((1,0),(-1,0),(0,1),(0,-1)) if 0<b+dz<N and 0<c+dx<N): A[a+1-YMIN:a+1-YMIN+rr.randint(1,3),b,c]=B('cactus')
plant(G&(zn==11),[('short_grass',.16),('fern',.04),('azure_bluet',.01)]); plant(G&(zn==12)&~F,[('short_grass',.22),('tall_grass',.015)]); plant(G&(zn==12)&F,[('short_grass',.16),('azure_bluet',.05),('dandelion',.04),('poppy',.03),('allium',.02)]); plant(G&(zn==13),[('short_grass',.26),('tall_grass',.05),('dead_bush',.006)]); plant(G&(zn==14),[('short_grass',.1),('fern',.16),('large_fern',.025),('sweet_berry_bush[age=3]',.008),('red_mushroom',.004)])
# seagrass, lily pads
zz,xx=np.nonzero(water&(H>SEA-24)&~M['pool']&(M['riv']>0)&(R>150)); h=H[zz,xx]; q=(rng.random(len(zz))<.12)&(A[h+1-YMIN,zz,xx]==wat)&(A[h+2-YMIN,zz,xx]==wat); A[h[q]+1-YMIN,zz[q],xx[q]]=B('seagrass')
zz,xx=np.nonzero(M['pool']&(rng.random((N,N))<.05)); q=A[SEA-YMIN,zz,xx]==0; q&=A[SEA-1-YMIN,zz,xx]==wat; A[SEA-YMIN,zz[q],xx[q]]=B('lily_pad')
gb=B('grass_block'); gs=B('grass_block[snowy=true]'); sn=B('snow_block'); m=z(0)&(H>=SEA); zz,xx=np.nonzero(m); h=H[zz,xx]
# snow on dwarf-zone leaves and ground
for y in range(60,190):
    S=A[y-YMIN]; U=A[y+1-YMIN]; q=m&(S==TR.leaf('spruce_leaves'))&(U==0); U[q]=B('snow[layers=1]')
# ---------- biomes ----------
BI=['minecraft:'+q for q in('snowy_slopes','cherry_grove','birch_forest','plains','meadow','crimson_forest','basalt_deltas','badlands','jungle','swamp','warped_forest','windswept_gravelly_hills','forest','savanna','taiga','river','ocean','windswept_hills','soul_sand_valley','deep_dark','beach')]
bi=np.where(outer,zone,12+al).astype(np.uint8); bi[water&(M['e']<8)]=16; bi[water&(M['riv']<4)&(R>138)]=15; bi[(M['rl']<140)]=15; bi[R<99]=17
TG={0:(0x80B497,0x60A17B,0x3D57D6),1:(0xB6DB61,0xB6DB61,0x5DB7EF),2:(0x88BB67,0x6BA941,0x3F76E4),3:(0x91BD59,0x77AB2F,0x3F76E4),4:(0x83BB6D,0x63A948,0x0E4ECF),5:(0xBFB755,0xAEA42A,0x905957),6:(0xBFB755,0xAEA42A,0x3F76E4),7:(0x90814D,0x9E814D,0x3F76E4),8:(0x59C93C,0x30BB0B,0x3F76E4),9:(0x6A7039,0x6A7039,0x617B64),10:(0xBFB755,0xAEA42A,0x3F76E4),11:(0x8AB689,0x6DA36B,0x3F76E4),12:(0x79C05A,0x59AE30,0x3F76E4),13:(0xBFB755,0xAEA42A,0x3F76E4),14:(0x86B783,0x68A464,0x3F76E4),15:(0x8EB971,0x71A74D,0x3F76E4),16:(0x8EB971,0x71A74D,0x3F76E4),17:(0x8AB689,0x6DA36B,0x3F76E4),18:(0xBFB755,0xAEA42A,0x3F76E4),19:(0x91BD59,0x77AB2F,0x3F76E4),20:(0x91BD59,0x77AB2F,0x3F76E4)}
lut=np.zeros((21,9),np.uint8)
for k,v in TG.items(): lut[k]=[(c>>s)&255 for c in v for s in(16,8,0)]
lut[bi].tofile(WORK+'/tint.bin')
np.save(WORK+'/base.npy',A); pickle.dump(dict(H=H,bi=bi,BI=BI,road=road,near=near,keep=keep,segs=segs,pads=M['pads'],zone=zone,outer=outer,al=al,water=water,riv=M['riv'],slope=slope,dv=dv,droad=droad),open(WORK+'/meta.pkl','wb')); print('done',round(time.time()-t0,1),A.nbytes/1e9, M['pads'])

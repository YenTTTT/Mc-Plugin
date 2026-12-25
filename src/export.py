"""Write the Java 1.21 world folder (DataVersion 3953)."""
import sys, os, struct, zlib, pickle, time, json, shutil, gzip
import numpy as np
from mc import *
import story as S
DV=3953
st=lambda s:struct.pack('>H',len(s.encode('utf-8')))+s.encode('utf-8')
def tag(t,n,p): return bytes([t])+st(n)+p
def T_s(n,v): return tag(8,n,st(v))
def T_i(n,v): return tag(3,n,struct.pack('>i',v))
def T_b(n,v): return tag(1,n,struct.pack('>b',v))
def T_l(n,v): return tag(4,n,struct.pack('>q',v))
def T_f(n,v): return tag(5,n,struct.pack('>f',v))
def T_d(n,v): return tag(6,n,struct.pack('>d',v))
def T_c(n,body): return tag(10,n,body+b'\0')
def lst(n,t,items): return tag(9,n,bytes([t if items else 0])+struct.pack('>i',len(items))+b''.join(items))
_sc={}
def statebytes(i):
    r=_sc.get(i)
    if r is None:
        nm,p=info(i); r=T_s('Name','minecraft:'+nm)
        if p: r+=T_c('Properties',b''.join(T_s(k,v) for k,v in p.items()))
        r=_sc[i]=r+b'\0'
    return r
def pack_bits(idx,bits):
    per=64//bits; n=(len(idx)+per-1)//per; a=np.zeros(n*per,np.uint64); a[:len(idx)]=idx; a=a.reshape(n,per); sh=(np.arange(per,dtype=np.uint64)*np.uint64(bits)); return np.bitwise_or.reduce(a<<sh,axis=1).astype('>u8').tobytes(),n
js=lambda o:json.dumps(o,ensure_ascii=False,separators=(',',':'))
AUTO={'chest':'chest','trapped_chest':'trapped_chest','barrel':'barrel','furnace':'furnace','blast_furnace':'blast_furnace','smoker':'smoker','bell':'bell','lectern':'lectern','campfire':'campfire','soul_campfire':'campfire','enchanting_table':'enchanting_table','brewing_stand':'brewing_stand','decorated_pot':'decorated_pot','conduit':'conduit','beacon':'beacon','jukebox':'jukebox','chiseled_bookshelf':'chiseled_bookshelf','ender_chest':'ender_chest','beehive':'beehive','bee_nest':'beehive','sculk_sensor':'sculk_sensor','dispenser':'dispenser','dropper':'dropper','hopper':'hopper'}
def beid(n):
    if n in AUTO: return AUTO[n]
    if n.endswith('_bed'): return 'bed'
    if 'hanging_sign' in n: return 'hanging_sign'
    if n.endswith('_sign'): return 'sign'
    if n.endswith('_banner'): return 'banner'
    if n.endswith(('_skull','_wall_skull')) or (n.endswith('_head') and n!='piston_head'): return 'skull'
    if 'shulker_box' in n: return 'shulker_box'
BEABLE=nameset(lambda n:beid(n) is not None)
def be_bytes(x,y,z,i,d):
    n=NAME[i]; o=T_s('id','minecraft:'+beid(n))+T_i('x',x)+T_i('y',y)+T_i('z',z)+T_b('keepPacked',0); d=d or {}; k=d.get('kind')
    if k=='sign' and beid(n) in('sign','hanging_sign'):
        ln=(d['lines']+['']*4)[:4]; side=lambda L:b''.join([T_b('has_glowing_text',1 if d['glow'] else 0),T_s('color',d['color']),lst('messages',8,[st(js({'text':q})) if q else st('""') for q in L])])
        o+=T_b('is_waxed',1)+T_c('front_text',side(ln))+T_c('back_text',side(['']*4))
    elif beid(n) in('sign','hanging_sign'): e=b''.join([T_b('has_glowing_text',0),T_s('color','black'),lst('messages',8,[st('""')]*4)]); o+=T_b('is_waxed',1)+T_c('front_text',e)+T_c('back_text',e)
    elif k=='lectern' and n=='lectern':
        pages=[T_s('raw',js({'text':p}))+b'\0' for p in d['pages']]; content=T_c('title',T_s('raw',d['title'][:32]))+T_s('author',d['author'])+T_i('generation',0)+T_b('resolved',1)+lst('pages',10,pages)
        o+=T_c('Book',T_s('id','minecraft:written_book')+T_i('count',1)+T_c('components',T_c('minecraft:written_book_content',content)))+T_i('Page',0)
    elif k=='chest' and beid(n) in('chest','barrel','trapped_chest') and d.get('table'): o+=T_s('LootTable','minecraft:'+d['table'])
    return o+b'\0'
def main(out,world='world.bin',final='final.pkl'):
    t0=time.time(); A=np.memmap(WORK+'/'+world,np.uint16,'r',shape=(NY,N,N)); D=pickle.load(open(WORK+'/'+final,'rb')); M=pickle.load(open(WORK+'/meta.pkl','rb')); bi,BI=M['bi'],M['BI']; BE=D['BE']; pts=D['pts']
    shutil.rmtree(out,ignore_errors=True); os.makedirs(out+'/region'); biname=[st(b) for b in BI]; soul=BI.index('minecraft:soul_sand_valley'); nb=0; lecfix=0
    airsec=lambda y,b:None
    for rx in range(-2,2):
        for rz in range(-2,2):
            loc=bytearray(4096); ts=bytearray(4096); body=[]; sec=2
            for cz in range(32):
                for cx in range(32):
                    X,Z=rx*32+cx,rz*32+cz
                    if not(-48<=X<48 and -48<=Z<48): continue
                    x0,z0=X*16+768,Z*16+768; C=np.ascontiguousarray(A[:,z0:z0+16,x0:x0+16]); b4=bi[z0+2:z0+16:4,x0+2:x0+16:4]; secs=[]; deep=(X*16+8)**2+(Z*16+8)**2<100**2
                    for sy in range(24):
                        Y=sy-4; p=T_b('Y',Y)
                        if sy<20:
                            s=C[sy*16:sy*16+16].ravel(); f=s[0]
                            if (s==f).all(): p+=T_c('block_states',lst('palette',10,[statebytes(int(f))]))
                            else:
                                u,inv=np.unique(s,return_inverse=True); bits=max(4,int(np.ceil(np.log2(len(u))))); data,n=pack_bits(inv.astype(np.uint64),bits); p+=T_c('block_states',lst('palette',10,[statebytes(int(q)) for q in u])+tag(12,'data',struct.pack('>i',n)+data))
                        else: p+=T_c('block_states',lst('palette',10,[statebytes(0)]))
                        b=np.broadcast_to(b4,(4,4,4)).ravel()
                        if deep and -3<=Y<=2: b=np.full(64,soul,np.uint8)
                        u,inv=np.unique(b,return_inverse=True)
                        if len(u)==1: p+=T_c('biomes',lst('palette',8,[biname[u[0]]]))
                        else: bits=max(1,int(np.ceil(np.log2(len(u))))); data,n=pack_bits(inv.astype(np.uint64),bits); p+=T_c('biomes',lst('palette',8,[biname[q] for q in u])+tag(12,'data',struct.pack('>i',n)+data))
                        secs.append(p+b'\0')
                    bes=[]; q=np.nonzero(BEABLE[C])
                    for yy,zz,xx in zip(*q): x,y,z=X*16+int(xx),int(yy)-64,Z*16+int(zz); bes.append(be_bytes(x,y,z,int(C[yy,zz,xx]),BE.get((x,y,z))))
                    nb+=len(bes)
                    root=b'\x0a\0\0'+T_i('DataVersion',DV)+T_i('xPos',X)+T_i('zPos',Z)+T_i('yPos',-4)+T_s('Status','minecraft:full')+T_l('LastUpdate',0)+T_l('InhabitedTime',0)+lst('sections',10,secs)+lst('block_entities',10,bes)+T_c('Heightmaps',b'')+lst('block_ticks',10,[])+lst('fluid_ticks',10,[])+tag(9,'PostProcessing',bytes([9])+struct.pack('>i',24)+(b'\0'+struct.pack('>i',0))*24)+T_c('structures',T_c('References',b'')+T_c('starts',b''))+b'\0'
                    z=zlib.compress(root,9); rec=struct.pack('>IB',len(z)+1,2)+z; ns=(len(rec)+4095)//4096; rec+=b'\0'*(ns*4096-len(rec)); k=(cx+cz*32)*4; loc[k:k+4]=struct.pack('>I',(sec<<8)|ns); ts[k:k+4]=struct.pack('>I',1766000000); body.append(rec); sec+=ns
            open(f'{out}/region/r.{rx}.{rz}.mca','wb').write(bytes(loc)+bytes(ts)+b''.join(body))
        print('region column',rx,round(time.time()-t0,1),flush=True)
    sp=pts['spawn']; rules=dict(doMobSpawning='false',mobGriefing='false',doFireTick='false',randomTickSpeed='0',keepInventory='true',doInsomnia='false',doPatrolSpawning='false',doTraderSpawning='false',doWardenSpawning='false',disableRaids='true',announceAdvancements='false',spawnRadius='0',commandBlockOutput='false',doVinesSpread='false',doDaylightCycle='true',doWeatherCycle='true')
    lay=lambda b,h:T_s('block','minecraft:'+b)+T_i('height',h)+b'\0'
    flat=T_s('type','minecraft:flat')+T_c('settings',lst('layers',10,[lay('bedrock',1),lay('deepslate',63),lay('stone',34),lay('sand',4),lay('water',25)])+T_s('biome','minecraft:ocean')+T_b('features',0)+T_b('lakes',0)+lst('structure_overrides',8,[]))
    noise=lambda t,bs:T_s('type','minecraft:noise')+T_s('settings','minecraft:'+t)+T_c('biome_source',bs)
    dims=T_c('minecraft:overworld',T_s('type','minecraft:overworld')+T_c('generator',flat))+T_c('minecraft:the_nether',T_s('type','minecraft:the_nether')+T_c('generator',noise('nether',T_s('type','minecraft:multi_noise')+T_s('preset','minecraft:nether'))))+T_c('minecraft:the_end',T_s('type','minecraft:the_end')+T_c('generator',noise('end',T_s('type','minecraft:the_end'))))
    data=b''.join([T_i('DataVersion',DV),T_c('Version',T_i('Id',DV)+T_s('Name','1.21')+T_s('Series','main')+T_b('Snapshot',0)),T_i('version',19133),T_s('LevelName','碎冠紀元'),T_c('DragonFight',b''),T_b('initialized',1),T_b('allowCommands',1),T_b('hardcore',0),T_b('Difficulty',2),T_b('DifficultyLocked',0),T_i('GameType',2),T_i('SpawnX',sp['x']),T_i('SpawnY',sp['y']),T_i('SpawnZ',sp['z']),T_f('SpawnAngle',180.),T_l('Time',0),T_l('DayTime',1000),T_l('LastPlayed',1766000000000),T_b('raining',0),T_i('rainTime',120000),T_b('thundering',0),T_i('thunderTime',120000),T_i('clearWeatherTime',0),T_d('BorderCenterX',0.),T_d('BorderCenterZ',0.),T_d('BorderSize',1536.),T_d('BorderSizeLerpTarget',1536.),T_l('BorderSizeLerpTime',0),T_d('BorderSafeZone',5.),T_d('BorderDamagePerBlock',.2),T_d('BorderWarningBlocks',5.),T_d('BorderWarningTime',15.),T_c('CustomBossEvents',b''),T_c('DataPacks',lst('Enabled',8,[st('vanilla')])+lst('Disabled',8,[st('file/crown_quests')])),T_c('GameRules',b''.join(T_s(k,v) for k,v in rules.items())),T_c('WorldGenSettings',T_l('seed',20261217)+T_b('generate_features',0)+T_b('bonus_chest',0)+T_c('dimensions',dims)),T_i('WanderingTraderSpawnChance',25),T_i('WanderingTraderSpawnDelay',24000),T_b('WasModded',0)])
    with gzip.open(out+'/level.dat','wb') as f: f.write(b'\x0a\0\0'+T_c('Data',data)+b'\0')
    print('block entities',nb,'secs',round(time.time()-t0,1),'MB',round(sum(os.path.getsize(out+'/region/'+f) for f in os.listdir(out+'/region'))/1e6,1))
if __name__=='__main__': main(OUT+'/crown_era')

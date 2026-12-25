"""Build renderer tables (geometry+textures) for every block state from the model data."""
import json, numpy as np, os
from PIL import Image
import mc
D=mc.ROOT+'/node_modules/minecraft-assets/minecraft-assets/data/1.21.1/'
SS=json.load(open(D+'blocks_states.json')); MM=json.load(open(D+'blocks_models.json'))
short=lambda m:m.replace('minecraft:','').replace('block/','')
_m={}
def model(n):
    n=short(n)
    if n in _m: return _m[n]
    m=MM.get(n,{}); tx={}; el=None
    if 'parent' in m and short(m['parent']) not in('block','builtin/entity'):
        pt,pe=model(m['parent']); tx.update(pt); el=pe
    tx.update(m.get('textures',{}))
    if 'elements' in m: el=m['elements']
    _m[n]=(tx,el); return _m[n]
TEX={}; TIM=[]
def tex(n):
    n=short(n)
    if n not in TEX:
        p=D+'blocks/'+n+'.png'
        if not os.path.exists(p): p=D+'blocks/stone.png'; 
        im=Image.open(p).convert('RGBA'); im=im.crop((0,0,im.width,im.width)).resize((16,16),Image.NEAREST); TEX[n]=len(TIM); TIM.append(np.asarray(im,np.uint8))
    return TEX[n]
FACES=['down','up','north','south','west','east']; NV={'down':(0,-1,0),'up':(0,1,0),'north':(0,0,-1),'south':(0,0,1),'west':(-1,0,0),'east':(1,0,0)}
def rv(v,rx,ry):
    x,y,z=v
    for _ in range(rx//90%4): y,z=z,-y
    for _ in range(ry//90%4): x,z=-z,x
    return (x,y,z)
def rp(p,rx,ry):
    q=rv((p[0]-.5,p[1]-.5,p[2]-.5),rx,ry); return [q[i]+.5 for i in range(3)]
GRASS={'grass_block','short_grass','fern','tall_grass','large_fern','potted_fern','sugar_cane'}
def tint(n):
    if n in GRASS: return 1
    if n=='birch_leaves': return 0x80A755
    if n=='spruce_leaves': return 0x619961
    if n in('lily_pad',): return 0x208030
    if n in('cherry_leaves','azalea_leaves','flowering_azalea_leaves'): return 0xFFFFFF
    if n.endswith('_leaves') or n=='vine': return 2
    if n in('water','bubble_column'): return 3
    return 0xFFFFFF+0
def prim(a,b,faces,kind=0):
    r=np.zeros((),PT); r['a']=[v-(.001 if abs(a[i]-b[i])<1e-5 else 0) for i,v in enumerate(a)]; r['b']=[v+(.001 if abs(a[i]-b[i])<1e-5 else 0) for i,v in enumerate(b)]; r['kind']=kind
    for k in range(6): r['f'][k]['tex']=-1
    for k,(p0,U,V,t,tn) in faces.items():
        f=r['f'][k]; f['p0']=p0; f['U']=U; f['V']=V; f['tex']=t; f['tint']=tn
    return r
FT=np.dtype([('p0','<f4',3),('U','<f4',3),('V','<f4',3),('tex','<i4'),('tint','<i4')]); PT=np.dtype([('a','<f4',3),('b','<f4',3),('kind','<i4'),('f',FT,6)])
def faceuv(f,fr,to,uv):
    (x0,y0,z0),(x1,y1,z1)=fr,to
    if uv is None:
        uv={'north':(1-x1,1-y1,1-x0,1-y0),'south':(x0,1-y1,x1,1-y0),'west':(z0,1-y1,z1,1-y0),'east':(1-z1,1-y1,1-z0,1-y0),'up':(x0,z0,x1,z1),'down':(x0,1-z1,x1,1-z0)}[f]
    else: uv=[q/16 for q in uv]
    e=lambda a,b:1/(b-a) if abs(b-a)>1e-6 else 0
    u0,v0,u1,v1=uv; du,dv=u1-u0,v1-v0
    if f=='north': p=(x1,y1,z0);U=(-e(x0,x1)*du,0,0);V=(0,-e(y0,y1)*dv,0)
    elif f=='south': p=(x0,y1,z1);U=(e(x0,x1)*du,0,0);V=(0,-e(y0,y1)*dv,0)
    elif f=='west': p=(x0,y1,z0);U=(0,0,e(z0,z1)*du);V=(0,-e(y0,y1)*dv,0)
    elif f=='east': p=(x1,y1,z1);U=(0,0,-e(z0,z1)*du);V=(0,-e(y0,y1)*dv,0)
    elif f=='up': p=(x0,y1,z0);U=(e(x0,x1)*du,0,0);V=(0,0,e(z0,z1)*dv)
    else: p=(x0,y0,z1);U=(e(x0,x1)*du,0,0);V=(0,0,-e(z0,z1)*dv)
    return p,U,V,u0,v0
def elems(n,ap):
    tx,el=model(ap['model']); rx,ry=ap.get('x',0),ap.get('y',0); out=[]; tn=tint(n); seen=0
    for e in el or []:
        fr=[q/16 for q in e['from']]; to=[q/16 for q in e['to']]
        ro=e.get('rotation'); kind=0
        if ro and abs(ro['angle'])==45 and ro['axis']=='y' and (abs(fr[0]-to[0])<1e-4 or abs(fr[2]-to[2])<1e-4): kind=1 if abs(fr[2]-to[2])<1e-4 else 2
        fs={}
        for f,d in e['faces'].items():
            t=d['texture']
            while t.startswith('#'): t=tx.get(t[1:],'stone')
            if isinstance(t,dict): t=t.get('sprite','stone')
            p,U,V,u0,v0=faceuv(f,fr,to,d.get('uv'))
            tt=tn if 'tintindex' in d else 0
            if tt==0xFFFFFF: tt=0
            ti=tex(t)
            if kind:
                u=d.get('uv',[0,0,16,16]); fs[3]=((0,to[1],0),(1,0,0),(0,-1/(to[1]-fr[1]) if to[1]>fr[1] else 0,0),ti,tt); continue
            P=rp(p,rx,ry); U=rv(U,rx,ry); V=rv(V,rx,ry)
            # shift so that u = u0 + U.(q-P)
            lu=sum(c*c for c in U); lv=sum(c*c for c in V)
            P=[P[i]-(U[i]*u0/lu if lu else 0)-(V[i]*v0/lv if lv else 0) for i in range(3)]
            nf=[k for k,q in NV.items() if tuple(round(c) for c in rv(NV[f],rx,ry))==q][0]
            fs[FACES.index(nf)]=(P,U,V,ti,tt)
        if kind: out.append(prim((0,fr[1],0),(1,to[1],1),fs,kind)); continue
        A,Bb=rp(fr,rx,ry),rp(to,rx,ry); out.append(prim([min(A[i],Bb[i]) for i in range(3)],[max(A[i],Bb[i]) for i in range(3)],fs))
    return out
def sbox(a,b,t,tn=0):
    a=[q/16 for q in a]; b=[q/16 for q in b]; ti=tex(t); fs={}
    for k,f in enumerate(FACES):
        p,U,V,u0,v0=faceuv(f,a,b,None); lu=sum(c*c for c in U); lv=sum(c*c for c in V)
        P=[p[i]-(U[i]*u0/lu if lu else 0)-(V[i]*v0/lv if lv else 0) for i in range(3)]; fs[k]=(P,U,V,ti,tn)
    return prim(a,b,fs)
def match(w,p):
    if 'OR' in w: return any(match(q,p) for q in w['OR'])
    if 'AND' in w: return all(match(q,p) for q in w['AND'])
    return all(p.get(k) in str(v).lower().split('|') for k,v in w.items())
def rbox(a,b,f):
    k=mc.DL.index(f); A=rp([q/16 for q in a],0,90*k); C=rp([q/16 for q in b],0,90*k)
    return [min(A[i],C[i])*16 for i in range(3)],[max(A[i],C[i])*16 for i in range(3)]
COL=['light_blue','light_gray','white','orange','magenta','yellow','lime','pink','gray','cyan','purple','blue','brown','green','red','black']
def build_state(i):
    n,p=mc.info(i)
    if n in('air','cave_air','void_air','barrier','light','structure_void','moving_piston'): return []
    c=next((q for q in COL if n.startswith(q+'_')),None)
    if n in('water','bubble_column'): return [sbox((0,0,0),(16,14.2 if p.get('level','0')=='0' else 16,16),'water_still',3)]
    if n=='lava': return [sbox((0,0,0),(16,14.2,16),'lava_still')]
    if n in('chest','trapped_chest','ender_chest'): return [sbox((1,0,1),(15,14,15),'obsidian' if 'ender' in n else 'barrel_side')]
    if n.endswith('_bed'): return [sbox((0,3,0),(16,9,16),c+'_wool' if p['part']=='foot' else 'white_wool')]
    if n.endswith('wall_banner'): a,b=rbox((1,-14,14.5),(15,14,15.5),p['facing']); return [sbox(a,b,c+'_wool')]
    if n.endswith('_banner'): 
        ns=int(p['rotation'])%8 in(0,1,7,6); return [sbox((1,2,7.5) if ns else (7.5,2,1),(15,30,8.5) if ns else (8.5,30,15),c+'_wool'),sbox((7.2,0,7.2),(8.8,31,8.8),'oak_planks')]
    if n.endswith('_sign') or 'hanging_sign' in n:
        wd=n.replace('_wall_hanging_sign','').replace('_hanging_sign','').replace('_wall_sign','').replace('_sign',''); t=wd+'_planks'
        if 'wall' in n: a,b=rbox((0,4.5,14),(16,12,16) if 'hanging' not in n else (16,10,9),p['facing']); return [sbox(a,b,t)]
        ns=int(p['rotation'])%8 in(0,1,7,6); r=[sbox((0,8,7) if ns else (7,8,0),(16,16,9) if ns else (9,16,16),t)]
        if 'hanging' not in n: r.append(sbox((7,0,7),(9,8,9),t))
        return r
    if n.endswith('_skull') or n.endswith('_head'): 
        return [sbox((4,0 if 'wall' not in n else 4,4),(12,8 if 'wall' not in n else 12,12),{'skeleton':'bone_block_side','wither':'coal_block','zombie':'green_terracotta','dragon':'black_concrete','piglin':'pink_terracotta','creeper':'lime_wool','player':'terracotta'}.get(n.split('_')[0],'bone_block_side'))]
    if n=='decorated_pot': return [sbox((1,0,1),(15,16,15),'terracotta')]
    if 'shulker_box' in n: return [sbox((0,0,0),(16,16,16),n)]
    if n=='conduit': return [sbox((5,5,5),(11,11,11),'prismarine')]
    s=SS.get(n)
    if not s: return []
    r=[]
    if 'variants' in s:
        for k,v in s['variants'].items():
            if not k or all(p.get(q.split('=')[0])==q.split('=')[1] for q in k.split(',')):
                r=elems(n,v[0] if isinstance(v,list) else v); break
    else:
        for m in s['multipart']:
            if 'when' not in m or match(m['when'],p): a=m['apply']; r+=elems(n,a[0] if isinstance(a,list) else a)
    return r
def save(path):
    st=np.zeros((mc.NSTATE,2),np.int32); pr=[]; fl=np.zeros(mc.NSTATE,np.uint8); em=np.zeros(mc.NSTATE,np.uint8); cache={}
    for b in mc._B:
        for k in range(b['n_states']):
            i=b['min']+k; r=build_state(i); st[i]=(len(pr),len(r)); pr+=r; n=b['n']
            f=0
            if mc.FULL[i] and not b['tr'] and not n.endswith('_leaves') and 'glass' not in n: f|=1
            if n in('water','bubble_column'): f|=2
            if 'stained_glass' in n or n in('ice','slime_block','honey_block','nether_portal','tinted_glass'): f|=4
            if n.endswith('_leaves'): f|=8
            if b['bb']=='block' and not f&15 and 'glass' not in n: f|=16
            fl[i]=f; p=mc.info(i)[1]
            e=b['em'] or 0
            if n in('redstone_lamp','furnace','blast_furnace','smoker','campfire','soul_campfire','candle') or n.endswith('_candle') or 'redstone_ore' in n: e=(e or {'redstone_lamp':15,'campfire':15,'soul_campfire':10}.get(n,13)) if p.get('lit')=='true' else 0
            if n.endswith('candle') and p.get('lit')=='true': e=3*int(p.get('candles',1))
            if n=='light': e=int(p['level'])
            if n=='respawn_anchor': e=[0,3,7,11,15][int(p['charges'])]
            if n=='glow_lichen': e=7
            if n in('cave_vines','cave_vines_plant'): e=14 if p['berries']=='true' else 0
            if n=='sea_pickle': e=0
            if n=='lava': e=15
            em[i]=e
    pr=np.array(pr,PT)
    with open(path,'wb') as f:
        f.write(np.array([mc.NSTATE,len(pr),len(TIM),PT.itemsize],np.int32).tobytes()); f.write(st.tobytes()); f.write(pr.tobytes()); f.write(fl.tobytes()); f.write(em.tobytes()); f.write(np.array(TIM,np.uint8).tobytes())
    print('prims',len(pr),'tex',len(TIM))
if __name__=='__main__': save(mc.WORK+'/rtab.bin')

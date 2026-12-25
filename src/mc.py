"""Voxel world toolkit: block states, frames with rotation, connection pass, region export (Java 1.21)."""
import json, math, random, struct, zlib, os, gzip
import numpy as np
HERE=os.path.dirname(os.path.abspath(__file__)); ROOT=os.path.dirname(HERE); DATA=ROOT+'/data'; WORK=ROOT+'/work'; OUT=ROOT+'/out'
for _d in(WORK,OUT): os.makedirs(_d,exist_ok=True)
_B=json.load(open(DATA+'/blocks.json')); BN={b['n']:b for b in _B}
N=1536; HALF=768; YMIN=-64; NY=320
def _vals(s):
    return ['true','false'] if s['type']=='bool' else [str(v) for v in s.get('values',range(s['num_values']))]
for b in _B:
    b['props']=[(s['name'],_vals(s)) for s in (b['st'] or [])]
    n=1
    for _,v in b['props']: n*=len(v)
    b['n_states']=n
NSTATE=max(b['min']+b['n_states'] for b in _B)
_info={}
def info(i):
    r=_info.get(i)
    if r is None:
        b=_find(i)
        k=i-b['min']; pr={}
        for nme,v in reversed(b['props']): pr[nme]=v[k%len(v)]; k//=len(v)
        r=_info[i]=(b['n'],dict(reversed(list(pr.items()))))
    return r
_sorted=sorted(_B,key=lambda b:b['min']); _smin=[b['min'] for b in _sorted]
import bisect
def _find(i): return _sorted[bisect.bisect_right(_smin,i)-1]
def make(name,props):
    b=BN[name]; d=dict(info(b['def'])[1])
    for k,v in props.items():
        if k not in d: raise KeyError(f'{name} has no property {k}')
        d[k]=str(v).lower() if isinstance(v,bool) else str(v)
    i=0
    for nme,vals in b['props']: i=i*len(vals)+vals.index(d[nme])
    return b['min']+i
_pc={}
def B(s):
    if isinstance(s,(int,np.integer)): return int(s)
    r=_pc.get(s)
    if r is None:
        nm,_,p=s.partition('['); nm=nm.replace('minecraft:','')
        if nm not in BN: raise KeyError('unknown block '+nm)
        pr=dict(q.split('=') for q in p.rstrip(']').split(',')) if p else {}
        r=_pc[s]=make(nm,pr) if pr else BN[nm]['def']
    return r
class Mix:
    def __init__(s,*a):
        s.b=[B(x) for x in a[0::2]]; w=np.array(a[1::2],float); s.p=w/w.sum(); s.c=list(np.cumsum(s.p))
    def pick(s,rng): return s.b[min(bisect.bisect_right(s.c,rng.random()),len(s.b)-1)]
DIR={'north':(0,-1),'east':(1,0),'south':(0,1),'west':(-1,0)}; DL=['north','east','south','west']
OPP={'north':'south','south':'north','east':'west','west':'east'}
_rc={}
_railmap={'north_south':'east_west','east_west':'north_south','ascending_north':'ascending_east','ascending_east':'ascending_south','ascending_south':'ascending_west','ascending_west':'ascending_north','north_east':'south_east','south_east':'south_west','south_west':'north_west','north_west':'north_east'}
def rot(i,r):
    r&=3
    if r==0 or i==0: return i
    k=(i,r); v=_rc.get(k)
    if v is None:
        nm,p=info(i); p=dict(p); q=dict(p)
        if p.get('facing') in DL: q['facing']=DL[(DL.index(p['facing'])+r)%4]
        if 'axis' in p and r%2 and p['axis'] in 'xz': q['axis']='z' if p['axis']=='x' else 'x'
        if 'rotation' in p: q['rotation']=str((int(p['rotation'])+4*r)%16)
        if 'north' in p:
            for j,d in enumerate(DL): q[DL[(j+r)%4]]=p[d]
        if 'shape' in p and p['shape'] in _railmap:
            for _ in range(r): q['shape']=_railmap[q['shape']]
        v=_rc[k]=make(nm,q)
    return v
class World:
    def __init__(s,A=None):
        s.A=np.zeros((NY,N,N),np.uint16) if A is None else A; s.BE={}; s.pts={}; s.mob={}; s.keep=np.zeros((N,N),bool); s.rng=random.Random(7); s.nrng=np.random.default_rng(7)
        s.H=None
    def get(s,x,y,z):
        if not(-HALF<=x<HALF and -HALF<=z<HALF and YMIN<=y<YMIN+NY): return 0
        return int(s.A[y-YMIN,z+HALF,x+HALF])
    def put(s,x,y,z,i):
        if -HALF<=x<HALF and -HALF<=z<HALF and YMIN<=y<YMIN+NY: s.A[y-YMIN,z+HALF,x+HALF]=i
W=World()
_air_like=None
def ids_where(f): return np.array([f(*info(i)) for i in range(NSTATE)],bool)
class Fr:
    """Local frame: x right, y up, z toward viewer (south) at rot 0. rot = clockwise quarter turns."""
    def __init__(s,x,y,z,r=0,w=None): s.x,s.y,s.z,s.r=int(x),int(y),int(z),r&3; s.w=w or W
    def p(s,x,y,z):
        r=s.r; x=round(x); y=round(y); z=round(z)
        if r==0: a,b=x,z
        elif r==1: a,b=-z,x
        elif r==2: a,b=-x,-z
        else: a,b=z,-x
        return s.x+a,s.y+y,s.z+b
    def sub(s,x,y,z,r=0): return Fr(*s.p(x,y,z),s.r+r,s.w)
    def bid(s,b):
        if isinstance(b,Mix): b=b.pick(s.w.rng)
        else: b=B(b)
        return rot(b,s.r)
    def set(s,x,y,z,b): s.w.put(*s.p(x,y,z),s.bid(b)); return s
    def soft(s,x,y,z,b):
        X=s.p(x,y,z)
        if s.w.get(*X)==0: s.w.put(*X,s.bid(b))
    def get(s,x,y,z): return s.w.get(*s.p(x,y,z))
    def box(s,x0,y0,z0,x1,y1,z1,b,only=None):
        a=s.p(min(x0,x1),min(y0,y1),min(z0,z1)); c=s.p(max(x0,x1),max(y0,y1),max(z0,z1))
        lo=[min(a[i],c[i]) for i in range(3)]; hi=[max(a[i],c[i]) for i in range(3)]
        lo=[max(lo[0],-HALF),max(lo[1],YMIN),max(lo[2],-HALF)]; hi=[min(hi[0],HALF-1),min(hi[1],YMIN+NY-1),min(hi[2],HALF-1)]
        if any(lo[i]>hi[i] for i in range(3)): return s
        sl=s.w.A[lo[1]-YMIN:hi[1]-YMIN+1,lo[2]+HALF:hi[2]+HALF+1,lo[0]+HALF:hi[0]+HALF+1]
        if isinstance(b,Mix):
            v=np.array([rot(i,s.r) for i in b.b],np.uint16)[s.w.nrng.choice(len(b.b),sl.shape,p=b.p)]
        else: v=s.bid(b)
        if only is None: sl[...]=v
        else:
            m=(sl==0) if only=='air' else only(sl)
            if isinstance(v,np.ndarray): sl[m]=v[m]
            else: sl[m]=v
        return s
    def walls(s,x0,y0,z0,x1,y1,z1,b):
        s.box(x0,y0,z0,x1,y1,z0,b); s.box(x0,y0,z1,x1,y1,z1,b); s.box(x0,y0,z0,x0,y1,z1,b); s.box(x1,y0,z0,x1,y1,z1,b); return s
    def be(s,x,y,z,d): s.w.BE[s.p(x,y,z)]=d
    def sign(s,x,y,z,lines,wood='oak',rotation=0,wall=None,color='black',glow=False,hang=False):
        if hang: b=f'{wood}_wall_hanging_sign[facing={wall}]' if wall else f'{wood}_hanging_sign[rotation={rotation}]'
        else: b=f'{wood}_wall_sign[facing={wall}]' if wall else f'{wood}_sign[rotation={rotation}]'
        s.set(x,y,z,b); s.be(x,y,z,dict(kind='sign',lines=list(lines)[:4],color=color,glow=glow,hang=hang))
    def lectern(s,x,y,z,facing,title,pages,author='碎冠大陸'):
        s.set(x,y,z,f'lectern[facing={facing},has_book=true]'); s.be(x,y,z,dict(kind='lectern',title=title,pages=pages,author=author))
    def chest(s,x,y,z,facing,items=None,table=None,block='chest'):
        s.set(x,y,z,f'{block}[facing={facing}]'); s.be(x,y,z,dict(kind='chest',items=items or [],table=table,block=block))
    def banner(s,x,y,z,color,patterns=(),rotation=0,wall=None):
        s.set(x,y,z,f'{color}_wall_banner[facing={wall}]' if wall else f'{color}_banner[rotation={rotation}]'); s.be(x,y,z,dict(kind='banner',patterns=list(patterns)))
    def door(s,x,y,z,facing,wood='oak',hinge='left',open_=False):
        o=str(open_).lower(); s.set(x,y,z,f'{wood}_door[facing={facing},half=lower,hinge={hinge},open={o}]'); s.set(x,y+1,z,f'{wood}_door[facing={facing},half=upper,hinge={hinge},open={o}]')
    def bed(s,x,y,z,facing,color='red'):
        dx,dz=DIR[facing]; s.set(x,y,z,f'{color}_bed[facing={facing},part=foot]'); s.set(x+dx,y,z+dz,f'{color}_bed[facing={facing},part=head]')
    def tall(s,x,y,z,b): s.set(x,y,z,f'{b}[half=lower]'); s.set(x,y+1,z,f'{b}[half=upper]')
    def pt(s,name,x,y,z,face='south',**kw):
        X=s.p(x,y,z); f=DL[(DL.index(face)+s.r)%4]; yaw={'south':0,'west':90,'north':180,'east':-90}[f]
        s.w.pts[name]=dict(x=X[0],y=X[1],z=X[2],yaw=yaw,**kw)
    def mob(s,name,x,y,z): s.w.mob.setdefault(name,[]).append(s.p(x,y,z))
# ---------- connection pass ----------
def _tables():
    t={}
    nm=np.empty(NSTATE,object); 
    for i in range(NSTATE): nm[i]=info(i)[0]
    sh=json.load(open(DATA+'/shapes.json')); full=np.zeros(NSTATE,bool)
    for b in _B:
        v=sh['blocks'].get(b['n'])
        for k in range(b['n_states']):
            sid=v[k] if isinstance(v,list) else v
            s_=sh['shapes'][str(sid)] if sid is not None else []
            full[b['min']+k]=(len(s_)==1 and s_[0]==[0,0,0,1,1,1])
    t['name']=nm; t['full']=full
    col=np.zeros(NSTATE,bool)
    for b in _B: col[b['min']:b['min']+b['n_states']]=(b['bb']=='block')
    t['solid']=col
    return t
T_=_tables(); NAME=T_['name']; FULL=T_['full']; SOLID=T_['solid']
def _set(f): return np.array([f(b['n']) for b in _B for _ in range(0)],bool)
def nameset(f):
    r=np.zeros(NSTATE,bool)
    for b in _B:
        if f(b['n']): r[b['min']:b['min']+b['n_states']]=True
    return r
IS_FENCE=nameset(lambda n:n.endswith('_fence')); IS_GATE=nameset(lambda n:n.endswith('fence_gate')); IS_WALL=nameset(lambda n:n.endswith('_wall') and 'sign' not in n and 'banner' not in n and 'head' not in n and 'torch' not in n and 'fan' not in n)
IS_PANE=nameset(lambda n:n.endswith('glass_pane') or n=='iron_bars'); IS_STAIR=nameset(lambda n:n.endswith('_stairs')); IS_LEAF=nameset(lambda n:n.endswith('_leaves'))
NOCON=IS_LEAF|nameset(lambda n:n in('pumpkin','carved_pumpkin','jack_o_lantern','melon','barrier') or 'shulker' in n)
def _sturdy(i,d):
    """face of block i toward direction d (from i) is a full square"""
    if FULL[i]: return not NOCON[i]
    if IS_STAIR[i]:
        p=info(i)[1]; return p['facing']==d and p['shape'] in('straight','inner_left','inner_right')
    n=NAME[i]
    if n.endswith('_trapdoor') : 
        p=info(i)[1]; return p['open']=='true' and p['facing']==OPP[d]
    if n.endswith('_slab'): return info(i)[1]['type']=='double'
    return False
def connect(w,x0=-HALF,z0=-HALF,x1=HALF-1,z1=HALF-1):
    A=w.A[:,z0+HALF:z1+HALF+1,x0+HALF:x1+HALF+1]
    need=IS_FENCE|IS_WALL|IS_PANE|IS_STAIR|IS_GATE
    ys,zs,xs=np.nonzero(need[A]); cnt=len(ys)
    G=w.get
    L=[(int(a)+x0,int(b)+YMIN,int(c)+z0) for a,b,c in zip(xs,ys,zs)]
    for x,y,z in L:   # stairs first
        i=G(x,y,z)
        if not IS_STAIR[i]: continue
        n,p=info(i); f=p['facing']; h=p['half']; dx,dz=DIR[f]; shp='straight'
        def can(d):
            ex,ez=DIR[d]; j=G(x+ex,y,z+ez)
            if not IS_STAIR[j]: return True
            q=info(j)[1]; return q['facing']!=f or q['half']!=h
        ccw=DL[(DL.index(f)-1)%4]
        j=G(x+dx,y,z+dz)
        if IS_STAIR[j]:
            q=info(j)[1]; d=q['facing']
            if q['half']==h and (d in('north','south'))!=(f in('north','south')) and can(OPP[d]): shp='outer_left' if d==ccw else 'outer_right'
        if shp=='straight':
            j=G(x-dx,y,z-dz)
            if IS_STAIR[j]:
                q=info(j)[1]; d=q['facing']
                if q['half']==h and (d in('north','south'))!=(f in('north','south')) and can(d): shp='inner_left' if d==ccw else 'inner_right'
        if shp!=p['shape']: w.put(x,y,z,make(n,{**p,'shape':shp}))
    walls=[]
    for x,y,z in L:
        i=G(x,y,z)
        if IS_STAIR[i]: continue
        n,p=info(i); q=dict(p)
        if IS_GATE[i]:
            f=p['facing']; a,b=(('east','west') if f in('north','south') else ('north','south'))
            q['in_wall']='true' if (IS_WALL[G(x+DIR[a][0],y,z+DIR[a][1])] or IS_WALL[G(x+DIR[b][0],y,z+DIR[b][1])]) else 'false'
            if q!=p: w.put(x,y,z,make(n,q))
            continue
        c={}
        for d in DL:
            j=G(x+DIR[d][0],y,z+DIR[d][1]); ok=False
            if j:
                if _sturdy(j,OPP[d]): ok=True
                elif IS_GATE[j] and not IS_PANE[i]:
                    gf=info(j)[1]['facing']; ok=(gf in('north','south'))==(d in('east','west'))
                elif IS_FENCE[i]: ok=IS_FENCE[j] and ((NAME[j]=='nether_brick_fence')==(n=='nether_brick_fence'))
                elif IS_WALL[i] or IS_PANE[i]: ok=IS_WALL[j] or IS_PANE[j]
            c[d]=ok
        if IS_WALL[i]: walls.append((x,y,z,n,q,c)); 
        for d in DL: q[d]=('low' if c[d] else 'none') if IS_WALL[i] else ('true' if c[d] else 'false')
        w.put(x,y,z,make(n,q))
    walls.sort(key=lambda t:-t[1])
    for x,y,z,n,q,c in walls:
        u=G(x,y+1,z); uf=FULL[u]; uw=IS_WALL[u]; up=info(u)[1] if uw else None
        for d in DL:
            if c[d]: q[d]='tall' if (uf or (uw and up[d]!='none') or (u and IS_STAIR[u]) or (u and NAME[u].endswith('_slab') and info(u)[1]['type']!='top')) else 'low'
        ns,ew=(c['north'],c['south']),(c['east'],c['west'])
        if uw and up['up']=='true': post=True
        elif not any(c.values()): post=True
        elif ns[0]!=ns[1] or ew[0]!=ew[1]: post=True
        elif all(ns) and all(ew): post=False if not u else True
        else: post=bool(u) and not(uf and 'tall' in (q['north'],q['east'])) and not(uw and up['up']=='false')
        q['up']='true' if post else 'false'; w.put(x,y,z,make(n,q))
    return cnt

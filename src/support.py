"""find attachable blocks without support (they would pop off on a block update)"""
import numpy as np, collections
from mc import *
from mc import _sturdy
def scan(w,fix=False):
    A=w.A; want=nameset(lambda n:n in('wall_torch','soul_wall_torch','ladder','torch','soul_torch','lantern','soul_lantern','vine','pointed_dripstone','hanging_roots','cave_vines','cave_vines_plant','campfire') or n.endswith(('_wall_sign','_wall_banner','_door','_bed','_carpet','pressure_plate','_banner','_sign','candle')) and 'hanging' not in n or n in('short_grass','fern','tall_grass','large_fern','wheat','carrots','potatoes','lily_pad','sunflower'))
    ys,zs,xs=np.nonzero(want[A]); bad=collections.Counter(); ex={}; rm=[]
    G=w.get; soil=nameset(lambda n:n in('grass_block','dirt','coarse_dirt','podzol','moss_block','mud','mycelium','rooted_dirt','farmland','muddy_mangrove_roots','clay'))
    centre_ok=lambda i:bool(i) and (FULL[i] and not IS_LEAF[i] or IS_FENCE[i] or IS_WALL[i] or IS_GATE[i] or NAME[i] in('chain','lightning_rod','end_rod','hopper','iron_bars') or NAME[i].endswith(('_slab','_stairs','glass','_trapdoor','_sign','pot','glass_pane')))
    for yy,zz,xx in zip(ys.tolist(),zs.tolist(),xs.tolist()):
        x,y,z=xx-HALF,yy+YMIN,zz-HALF; i=int(A[yy,zz,xx]); n,p=info(i); ok=True
        if n in('wall_torch','soul_wall_torch','ladder') or n.endswith(('_wall_sign','_wall_banner')):
            f=p['facing']; dx,dz=DIR[OPP[f]]; j=G(x+dx,y,z+dz); ok=bool(j) and (_sturdy(j,f) if n in('wall_torch','soul_wall_torch','ladder') else bool(SOLID[j]))
        elif n in('lantern','soul_lantern'): ok=centre_ok(G(x,y+1,z)) if p['hanging']=='true' else centre_ok(G(x,y-1,z))
        elif n in('torch','soul_torch') or n.endswith(('_carpet','candle','_banner','_sign','pressure_plate')): ok=G(x,y-1,z)!=0 and (SOLID[G(x,y-1,z)] or n.endswith('_carpet'))
        elif n.endswith('_door'): 
            if p['half']=='lower': ok=NAME[G(x,y+1,z)]==n and bool(SOLID[G(x,y-1,z)])
            else: ok=NAME[G(x,y-1,z)]==n
        elif n.endswith('_bed'):
            dx,dz=DIR[p['facing']]; s=1 if p['part']=='foot' else -1; ok=NAME[G(x+dx*s,y,z+dz*s)]==n
        elif n in('short_grass','fern','tall_grass','large_fern','sunflower') and p.get('half')!='upper': ok=bool(soil[G(x,y-1,z)]) or 'nylium' in NAME[G(x,y-1,z)]
        elif p.get('half')=='upper': ok=NAME[G(x,y-1,z)]==n
        elif n in('wheat','carrots','potatoes'): ok=NAME[G(x,y-1,z)]=='farmland'
        elif n=='lily_pad': ok=NAME[G(x,y-1,z)]=='water'
        if not ok: bad[n]+=1; ex.setdefault(n,[]).append((x,y,z)); rm.append((x,y,z,n))
    return bad,ex,rm
if __name__=='__main__':
    W.A=np.memmap(WORK+'/world.bin',np.uint16,'r',shape=(NY,N,N)); b,ex,rm=scan(W); print(sum(b.values()),b); print({k:v[:5] for k,v in ex.items()})

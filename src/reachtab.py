import json,numpy as np,mc
sh=json.load(open(mc.DATA+'/shapes.json')); K=np.zeros(mc.NSTATE,np.uint8); T=np.zeros(mc.NSTATE,np.uint8)
for b in mc._B:
    v=sh['blocks'].get(b['n']); n=b['n']
    for k in range(b['n_states']):
        i=b['min']+k; s=sh['shapes'][str(v[k] if isinstance(v,list) else v)] if v is not None else []
        p=mc.info(i)[1]; fl=0
        if n in('water','bubble_column','seagrass','tall_seagrass','kelp','kelp_plant') or p.get('waterlogged')=='true': fl|=16
        if n in('bubble_column','ladder','vine','scaffolding','cave_vines','cave_vines_plant','twisting_vines','weeping_vines'): fl|=32
        if n in('lava','fire','campfire','soul_campfire','magma_block','cactus','sweet_berry_bush','wither_rose') and n in('lava','fire'): fl|=64
        if n.endswith('_door') or n.endswith('fence_gate') or n=='ladder' or n=='cobweb' or (n.endswith('_trapdoor')): K[i]=fl; continue
        if not s: K[i]=fl; T[i]=1 if n=='bubble_column' else 0; continue
        top=max(q[4] for q in s); area=max((q[3]-q[0])*(q[5]-q[2]) for q in s)
        if n.endswith('_stairs') and p['half']=='bottom': K[i]=1|fl|128; T[i]=8; continue
        if top>1.01: K[i]=3|fl; continue
        bot=min(q[1] for q in s)
        if top<=.5625 and bot<.01: K[i]=1|fl; T[i]=round(top*16); continue
        if top>=.99: K[i]=2|fl; T[i]=16; continue
        K[i]=1|fl; T[i]=max(10,round(top*16))
with open(mc.WORK+'/reach.tab','wb') as f: f.write(np.array([mc.NSTATE],np.int32).tobytes()); f.write(K.tobytes()); f.write(T.tobytes())

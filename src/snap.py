import numpy as np, mc
raw=open(mc.WORK+'/reach.tab','rb').read(); n=int(np.frombuffer(raw[:4],np.int32)[0]); K=np.frombuffer(raw[4:4+n],np.uint8); T=np.frombuffer(raw[4+n:],np.uint8)
def stand(w,x,y,z):
    s=w.get(x,y,z); k=K[s]
    if k&64 or (k&16 and not k&32): return False
    if K[w.get(x,y+1,z)]&79 or K[w.get(x,y+1,z)]&16: return False
    if k&15==1: return T[s]<=9 and not K[w.get(x,y+2,z)]&15
    if k&15: return False
    b=w.get(x,y-1,z); kb=K[b]&15; return kb==2 or (kb==1 and T[b]>=14)
def snap(w,x,y,z,rh=4,rv=4):
    best=None
    for r in range(rh+1):
        for dx in range(-r,r+1):
            for dz in range(-r,r+1):
                if max(abs(dx),abs(dz))!=r: continue
                for dy in sorted(range(-rv,rv+1),key=abs):
                    if stand(w,x+dx,y+dy,z+dz):
                        c=(r*1.2+abs(dy),)
                        if best is None or c<best[0]: best=(c,(x+dx,y+dy,z+dz))
                        break
        if best and best[0][0]<=r: break
    return best[1] if best else None
def snap_all(w):
    bad=[]
    for k,v in w.pts.items():
        if k=='gate.box': continue
        big=k.startswith(('poi','wild','field')); q=snap(w,v['x'],v['y'],v['z'],7 if big else 3,7 if big else 3)
        if q is None: bad.append(k); continue
        if q!=(v['x'],v['y'],v['z']): v['moved']=(v['x'],v['y'],v['z']); v['x'],v['y'],v['z']=q
    for k,l in w.mob.items():
        o=[]
        for p in l:
            q=snap(w,*p,3,5)
            if q: o.append(q)
        w.mob[k]=o
    return bad

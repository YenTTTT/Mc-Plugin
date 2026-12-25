import sys,time,pickle
from sitekit import *
import s1,s2,s3,s4,s5
t=time.time(); load(); rr=0
for m,fs in((s1,['start','mill','half','human','inn','elf','kingtree','angel']),(s2,['bridge_north','dwarf','mine','golem','darkelf','undead','crypt','ferry']),(s3,['beast','orc','dragon','forge','demon','treaty']),(s4,['crown','nameless','hen']),(s5,['lamps_signs','waystones','wild','pois'])):
    for f in fs: getattr(m,f)(); print(f,round(time.time()-t,1),flush=True)
import support
for _ in range(4):
    b,ex,rm=support.scan(W)
    if not rm: break
    for x,y,z,n in rm: W.put(x,y,z,0); W.BE.pop((x,y,z),None)
print('unsupported left',len(support.scan(W)[2]))
n=connect(W); print('connected',n,round(time.time()-t,1))
import snap; print('unsnappable',snap.snap_all(W)); W.A.tofile(WORK+'/world.bin'); pickle.dump(dict(BE=W.BE,pts=W.pts,mob=W.mob,H=GND['H']),open(WORK+'/world.pkl','wb')); pickle.dump(dict(BE=W.BE,pts=W.pts,mob=W.mob,H=GND['H']),open(WORK+'/final.pkl','wb')); print('done',round(time.time()-t,1),'pts',len(W.pts),'BE',len(W.BE))

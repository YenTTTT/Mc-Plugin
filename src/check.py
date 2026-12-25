import pickle,subprocess,numpy as np
from mc import *; import snap; from ctools import exe
d=pickle.load(open(WORK+'/world.pkl','rb')); W.A=np.memmap(WORK+'/world.bin',np.uint16,'r',shape=(NY,N,N)); W.pts=d['pts']; W.mob=d['mob']
bad=snap.snap_all(W); print('unsnappable',bad); print('moved',{k:(v['moved'],(v['x'],v['y'],v['z'])) for k,v in W.pts.items() if 'moved' in v and not k.startswith(('poi','wild'))})
P=W.pts; L=['spawn']+[k for k in P if k!='spawn' and k!='gate.box']
open(WORK+'/pts.txt','w').write('\n'.join(f"{k} {P[k]['x']} {P[k]['y']} {P[k]['z']}" for k in L)+'\n'+'\n'.join(f"mob.{n}.{i} {a[0]} {a[1]} {a[2]}" for n,v in W.mob.items() for i,a in enumerate(v)))
for w in(0,1):
    r=subprocess.run([exe('reach'),WORK+'/world.bin',WORK+'/reach.tab',WORK+'/pts.txt',str(w)],capture_output=True,text=True); b=[q[:-3] for q in r.stdout.split('\n') if q.endswith(' -1')]; print('water',w,r.stderr.strip(),'unreached',len(b)); print(b)

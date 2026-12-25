"""Shared site helpers + harness"""
import sys, pickle, time, math, random
import numpy as np
from lib import *
import lib, mc
META=None
def load(path='base.npy'):
    global META
    W.A=np.load(WORK+'/'+path); META=pickle.load(open(WORK+'/meta.pkl','rb')); GND['H']=META['H']; return W
DOORS=[]
def lot(cx,cz,w,d,face='south',dy=0,y=None):
    r=FR[face]; hx,hz=(w-1)//2,(d-1)//2; t=Fr(0,0,0,r); a,_,b=t.p(hx,0,hz); gy=ground(cx,cz)+dy if y is None else y
    F=Fr(cx-a,gy,cz-b,r); X=F.p(hx,0,d+1); DOORS.append((X[0],X[2])); return F
def link_doors(pts,wd,b,maxd=26):
    """small paths from recorded doors to nearest point of given polyline points"""
    P=[]
    for (ax_,az),(bx,bz) in zip(pts,pts[1:]):
        n=int(math.hypot(bx-ax_,bz-az))+1; P+=[(ax_+(bx-ax_)*i/n,az+(bz-az)*i/n) for i in range(n+1)]
    for x,z in DOORS:
        q=min(P,key=lambda p:math.hypot(p[0]-x,p[1]-z))
        if math.hypot(q[0]-x,q[1]-z)<maxd: walk([(x,z),q],wd,b)
def finish(name,boxes=None,shots=()):
    from shot import shot,raw
    for b in boxes or []: connect(W,*b)
    raw(W.A)
    import subprocess
    for i,s in enumerate(shots): shot(f'{WORK}/{name}{i}.png',*s[:2],**(s[2] if len(s)>2 else {}))

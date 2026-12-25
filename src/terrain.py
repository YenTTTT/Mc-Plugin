"""Crown continent terrain: heights, zones, sites, roads. x east, z south."""
import numpy as np
from scipy.ndimage import gaussian_filter1d
from scipy.sparse import coo_matrix
from scipy.sparse.csgraph import dijkstra
from scipy.spatial import cKDTree
N=1536; HALF=768; SEA=63
RACES=['矮人','天使族','精靈','人類','半身人','惡魔族','龍裔','獸人','獸裔','不死族','暗精靈','魔像族']
ALLI=np.array([2,0,0,0,0,1,1,1,1,2,2,2])   # 0 dawn 1 ember 2 deep
P=np.array([(46,46,1.),(28,20,.4),(13,11,0),(8,6,0),(10,10,0),(18,16,.6),(20,14,.5),(20,15,.3),(12,13,.1),(2.5,3.5,0),(14,11,.1),(28,12,.2)])
# name: x,z,pad radius,blend radius,height above sea (None = keep local mean)
SITES=dict(start=(495,405,64,92,11),mill=(448,292,17,44,20),half=(560,185,46,74,12),human=(520,-35,80,104,10),inn=(500,-168,18,40,None),elf=(470,-290,54,84,14),
 tree=(318,-165,42,72,12),angel=(290,-478,52,84,28),dwarf=(-20,-500,42,64,38),mine=(-165,-395,34,60,20),golem=(-325,-480,56,84,30),delf=(-500,-290,54,82,14),
 undead=(-560,-25,50,76,3),crypt=(-432,-12,24,46,7),beast=(-485,255,52,80,12),orc=(-290,455,64,92,20),dragon=(-40,540,50,76,24),forge=(15,345,50,80,14),demon=(285,465,58,86,20),
 bne=(148,-314,24,46,7),bnw=(54,-314,24,46,7),bwn=(-325,16,24,44,5),bws=(-325,108,24,44,6),tsw=(170,262,34,60,6),tne=(268,232,20,44,6),lakes=(0,160,16,34,5))
SOFT={'start','half','human','elf','angel','mine','golem','delf','beast','orc','dragon','forge','demon','mill','tree'}
VOLC=(78,628); CHICK=(640,470)
def ss(a,b,x):
    t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)
def grad_noise(X,Z,scale,seed):
    rng=np.random.default_rng(seed); ang=rng.random((256,256))*2*np.pi; gx,gz=np.cos(ang).astype(np.float32),np.sin(ang).astype(np.float32)
    x=X/scale+1000; z=Z/scale+1000; xi=np.floor(x).astype(int); zi=np.floor(z).astype(int); xf=(x-xi).astype(np.float32); zf=(z-zi).astype(np.float32)
    u=xf**3*(xf*(xf*6-15)+10); v=zf**3*(zf*(zf*6-15)+10)
    def g(i,j):
        a,b=(zi+j)&255,(xi+i)&255; return gx[a,b]*(xf-i)+gz[a,b]*(zf-j)
    return ((g(0,0)*(1-u)+g(1,0)*u)*(1-v)+(g(0,1)*(1-u)+g(1,1)*u)*v)*1.5
def fbm(X,Z,scale,seed,octv=4):
    s=0;a=1;t=0
    for o in range(octv): s=s+a*grad_noise(X,Z,scale/2**o,seed+o); t+=a; a*=.5
    return s/t*1.6
RIVERS=[15,135,255]
def river_angle(base,r): return np.radians(base)+.10*np.sin(r/62+base)+.05*np.sin(r/27+base*2)
def build():
    c=(np.arange(N)-HALF).astype(np.float32); X,Z=np.meshgrid(c,c); R=np.hypot(X,Z); TH=np.arctan2(X,-Z)%(2*np.pi)
    wx=fbm(X,Z,170,11,4)*46; wz=fbm(X,Z,170,31,4)*46
    Rw=np.hypot(X+wx,Z+wz); Tw=np.degrees(np.arctan2(X+wx,-(Z+wz)))%360
    f=Tw/30; i0=np.floor(f).astype(int)%12; i1=(i0+1)%12; k=ss(.38,.62,f-np.floor(f))
    base,amp,rid=[(P[i0,j]*(1-k)+P[i1,j]*k).astype(np.float32) for j in range(3)]
    zone=np.where(k+fbm(X,Z,14,77,2)*.25>.5,i1,i0)
    # keep zones on their own side of the rift rivers
    for b,lo,hi in((15,0,1),(135,4,5),(255,8,9)):      # going clockwise: north river 0|1, SE river 4|5, west river 8|9
        dth=(TH-river_angle(b,R)+np.pi)%(2*np.pi)-np.pi; nr=np.abs(dth)<.7
        zone=np.where(nr&(dth<0)&(zone==hi),lo,np.where(nr&(dth>0)&(zone==lo),hi,zone))
    n=fbm(X,Z,150,101,5); rn=1-np.abs(fbm(X,Z,130,151,4))*2.2
    home=base+amp*(n*(1-rid)+(rn-.35)*rid)*1.1; mid=11+10*fbm(X,Z,180,201,4)
    t=ss(345,460,Rw); H=mid*(1-t)+home*t
    ter=np.round(H/6)*6; wb=(zone==7)*t; H=H*(1-.8*wb)+ter*.8*wb
    vx,vz=VOLC; dv=np.hypot(X-vx,Z-vz)+fbm(X,Z,50,301,3)*9
    cone=np.where(dv<22,78-(22-dv)*1.3,104*np.exp(-np.maximum(dv-22,0)/50)*.96+.5); H=np.where(dv<210,np.maximum(H,cone),H)
    # dwarf massif behind the gate
    q=np.hypot((X+20)/105,(Z+606)/62); mw=1-ss(.3,1.15,q); H=np.where(q<1.15,np.maximum(H,(122+fbm(X,Z,40,333,4)*14)*mw),H)
    H=np.maximum(H,2.5)
    coast=700+fbm(np.sin(TH)*400,-np.cos(TH)*400,120,401,4)*58
    coast=coast+62*np.exp(-((np.degrees(TH)-128)/9)**2)
    e=coast-R; land=ss(0,62,e); Y=SEA+H*land+1.2*(e>0)-ss(0,60,-e)*24-1.2*(e<=0)
    # volcano may reach the sea as a cliff
    Y=np.where((dv<120),np.maximum(Y,SEA-20+cone),Y)
    ci=np.hypot(X-CHICK[0],Z-CHICK[1])+fbm(X,Z,16,411,2)*4; Y=np.where(ci<34,np.maximum(Y,SEA-14+(34-ci)*.95),Y); Y=np.where(ci<15,SEA+4.2,Y)
    pads={}
    for j,(x,z,pr,br,h) in SITES.items():
        d=np.hypot(X-x,Z-z)+fbm(X,Z,30,450,2)*4; loc=float(np.median(Y[(d<br)])); m=loc if h is None else SEA+h; m=.75*loc+.25*m if j in SOFT else m; m=round(m); w=1-ss(pr,br,d); Y=Y*(1-w)+m*w; pads[j]=int(m)
    riv=np.full((N,N),999.,np.float32)
    for b in RIVERS:
        dth=(TH-river_angle(b,R)+np.pi)%(2*np.pi)-np.pi; riv=np.minimum(riv,np.where(np.abs(dth)<1,np.abs(dth)*R,999)-(8+R*.012))
    riv=riv+fbm(X,Z,24,501,2)*3
    Y=np.minimum(Y,np.where(riv>0,SEA+.6+riv*.7,SEA-5-np.clip(-riv,0,4)*.5))
    rl=R+fbm(X,Z,60,601,3)*8
    cut=np.where(rl<195,np.minimum(Y,SEA+1.2+np.maximum(rl-138,0)*.5),Y)
    axis=ss(26,12,np.abs(X))*(Z>0)           # keep the southern bridgehead flat
    Y=cut*(1-axis)+np.minimum(Y,np.maximum(cut,SEA+5))*axis
    Y=np.where(rl<138,SEA-10,Y); Y=np.where(R<97+fbm(X,Z,18,611,2)*2,SEA+6,Y)
    pool=(zone==9)&(e>45)&(t>.6)&(fbm(X,Z,26,701,3)>.17)&(R>200)
    for j in('undead','crypt','bwn'):
        x,z,pr,_,_=SITES[j]; pool&=np.hypot(X-x,Z-z)>pr+4
    Y=np.where(pool,SEA-2,Y)
    rift=(zone==5)&(t>.8)&(np.abs(fbm(X,Z,90,801,4))<.03)&(Y>SEA+3)&(e>30)
    rift&=np.hypot(X-285,Z-465)>70
    M=dict(X=X,Z=Z,R=R,TH=TH,zone=zone,t=t,i0=i0,i1=i1,k=k,e=e,riv=riv,rl=rl,pool=pool,rift=rift,dv=dv,pads=pads)
    return Y,M
# ---------------- roads ----------------
ROUTE=[ # main road, in quest order. Each leg: list of fixed waypoints (A* between them)
 [(495,336),(448,318)],[(448,268),(540,232)],[(560,135),(520,50)],[(520,-120),(500,-186)],[(500,-186),(470,-232)],[(424,-268),(352,-190)],[(300,-205),(290,-424)],[(270,-430),(172,-314)],
 [(30,-314),(-20,-456)],[(-50,-470),(-150,-428)],[(-185,-420),(-290,-452)],[(-370,-470),(-480,-338)],[(-510,-240),(-560,-78)],[(-508,-20),(-456,-12)],[(-408,-10),(-325,-4)],
 [(-325,132),(-452,215)],[(-480,305),(-340,420)],[(-228,470),(-90,545)],[(-10,500),(15,396)],[(62,362),(240,425)],[(270,408),(188,292)],[(150,250),(0,178)]]
SIDE=[[(318,-120),(330,60)],[(330,60),(286,214)],[(330,60),(470,-20)],[(-165,-360),(-200,-160)],[(-200,-160),(-330,-10)],[(0,178),(15,300)],[(0,178),(-190,170)],[(-190,170),(-310,128)]]
def roads(Y,M):
    s=8; n=N//s; h=Y.reshape(n,s,n,s).mean((1,3)); lo=Y.reshape(n,s,n,s).min((1,3)); riv=M['riv'].reshape(n,s,n,s).min((1,3)); rl=M['rl'].reshape(n,s,n,s).min((1,3))
    pen=np.where((lo<SEA)&(riv<3),900,0)+np.where(rl<142,900,0)+np.where(h<SEA,70,0)+np.where((lo<SEA)&(riv>=3),16,0)+np.where(M['rift'].reshape(n,s,n,s).any((1,3)),80,0)
    for j,(x,z,pr,_,_) in SITES.items():
        cx,cz=(np.arange(n)*s+s/2-HALF),(np.arange(n)*s+s/2-HALF); pen+=np.where(np.hypot(*np.meshgrid(cx-x,cz-z))<pr+4,60 if pr>30 else 0,0)
    idx=np.arange(n*n).reshape(n,n); used=np.ones((n,n))
    def path(a,b):
        I,J,V=[],[],[]
        for dz,dx in((0,1),(1,0),(1,1),(1,-1)):
            A=(slice(0,n-dz),slice(max(0,-dx),n-max(0,dx))); B_=(slice(dz,n),slice(max(0,dx),n-max(0,-dx)))
            L=np.hypot(dz,dx)*s; sl=np.abs(h[A]-h[B_])/L; w=(L*(1+(sl*4.2)**2)+(pen[A]+pen[B_])/2)*np.minimum(used[A],used[B_])
            I.append(idx[A].ravel());J.append(idx[B_].ravel());V.append(w.ravel())
        g=coo_matrix((np.concatenate(V),(np.concatenate(I),np.concatenate(J))),shape=(n*n,n*n)).tocsr()
        ca,cb=[idx[int((p[1]+HALF)//s),int((p[0]+HALF)//s)] for p in(a,b)]
        _,pr=dijkstra(g,directed=False,indices=ca,return_predecessors=True); o=[cb]
        while o[-1]!=ca: o.append(pr[o[-1]])
        o=o[::-1]; 
        for q in o: used[q//n,q%n]=.55
        pts=np.array([((q%n)*s+s/2-HALF,(q//n)*s+s/2-HALF) for q in o]); pts[0]=a; pts[-1]=b; return pts
    allp,allh,segs=[],[],[]
    for kind,legs in(('main',ROUTE),('side',SIDE)):
        for leg in legs:
            p=path(*leg); d=np.r_[0,np.cumsum(np.hypot(*np.diff(p,axis=0).T))]; u=np.linspace(0,d[-1],max(8,int(d[-1])))
            q=np.stack([np.interp(u,d,p[:,i]) for i in(0,1)],1); sm=gaussian_filter1d(q,9,axis=0,mode='nearest'); w=ss(0,22,np.minimum(u,d[-1]-u))[:,None]; q=q*(1-w)+sm*w
            hh=Y[np.clip((q[:,1]+HALF).astype(int),0,N-1),np.clip((q[:,0]+HALF).astype(int),0,N-1)]; hh=np.maximum(hh,SEA); hs=gaussian_filter1d(hh,9,mode='nearest')
            w=w[:,0]; hh=hh*(1-w)+hs*w
            for _ in range(3):      # limit slope to 0.5
                for i in range(1,len(hh)): hh[i]=min(max(hh[i],hh[i-1]-.5),hh[i-1]+.5)
                for i in range(len(hh)-2,-1,-1): hh[i]=min(max(hh[i],hh[i+1]-.5),hh[i+1]+.5)
            segs.append((kind,q,hh)); allp.append(q); allh.append(hh)
    Pn=np.concatenate(allp); Hn=np.concatenate(allh); kn=np.concatenate([np.full(len(s[1]),0 if s[0]=='main' else 1) for s in segs])
    d,i=cKDTree(Pn).query(np.stack([M['X'].ravel(),M['Z'].ravel()],1),distance_upper_bound=11); d=d.reshape(N,N); i=np.where(np.isfinite(d),i.reshape(N,N),0)
    side=kn[i]; wd=np.where(side==0,2.7,1.9); rh=Hn[i]; w=np.where(np.isfinite(d),1-ss(wd+.4,wd+8,d),0)
    river=(M['riv']<1)|(M['rl']<139); w=np.where(river,0,w); Y2=Y*(1-w)+rh*w
    road=np.isfinite(d)&(d<=wd)&~river; near=np.isfinite(d)&(d<=wd+2.5)
    return Y2,road,near,segs,d

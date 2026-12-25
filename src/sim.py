"""Replays the main quest through the generated functions (subset interpreter)."""
import re,sys,story as S
from mc import OUT
ROOT_=(sys.argv[1] if len(sys.argv)>1 else OUT+'/crown_quests').replace('\\','/'); R=ROOT_+'/data/crown/function/'; calls=set(); out=[]
st={'crown.q':None,'crown.k':None}; tags=set(); gave=[]; spawn=[]
def inr(v,r):
    if v is None: return False
    a,b=(r.split('..')+[None])[:2] if '..' in r else (r,r); return (a in('',None) or v>=int(a)) and (b in('',None) or v<=int(b))
def run(fn,depth=0):
    assert depth<40,fn; calls.add(fn)
    for l in open(R+fn.split(':')[1]+'.mcfunction',encoding='utf-8').read().split('\n'):
        if l and cmd(l,depth)=='RET': return
def cmd(l,d):
    m=re.match(r'scoreboard players (set|add) @s (\S+) (-?\d+)$',l)
    if m:
        a,o,n=m.groups(); st[o]=int(n) if a=='set' else (st.get(o) or 0)+int(n); return
    if l.startswith('function '): return run(l[9:],d+1)
    if l.startswith('tag @s '): _,_,a,t=l.split(); (tags.add if a=='add' else tags.discard)(t); return
    if l.startswith('give @s '): gave.append((st['crown.q'],l[8:])); return
    if l.startswith('spawnpoint'): spawn.append(l); return
    if l.startswith('execute '):
        c,_,r=l.partition(' run '); m=re.search(r'if score @s (\S+) matches (\S+)',c)
        if m and not inr(st.get(m[1]),m[2]): return
        m=re.search(r'as @a\[[^\]]*scores=\{(\S+?)=([^}]+)\}',c)
        if m and not inr(st.get(m[1]),m[2]): return
        if 'unless entity @s[tag=' in c and re.search(r'unless entity @s\[tag=([^\]]+)\]',c)[1] in tags: return
        if r.startswith('return run '): cmd(r[11:],d); return 'RET'
        return cmd(r,d)
run('crown:player/init'); assert st['crown.q']==1
for i,q in enumerate(S.Q,1):
    assert st['crown.q']==i,(i,st)
    # wrong events must not advance
    for n in ('guard','hen'): run(f'crown:npc/{n}/click')
    if q['k']!='boss': run('crown:boss/mill/win')
    assert st['crown.q']==i,('advanced early',i)
    if q['k']=='talk': run(f"crown:npc/{q['npc']}/click")
    elif q['k']=='kill':
        for k in range(q['n']): assert st['crown.q']==i; run(f"crown:kill/{q['m']}")
    elif q['k']=='boss': run(f"crown:boss/{q['b']}/win")
    else:
        sec=open(R+'loop/second.mcfunction',encoding='utf-8').read(); assert f'run function crown:quest/{i}/done' in sec; run(f'crown:quest/{i}/done')
    assert st['crown.q']==i+1 and st['crown.k']==0,(i,st)
print('quest chain ok, final step',st['crown.q'],'| items given',len(gave),'| respawn updates',len(spawn),'| functions touched',len(calls))
# every referenced function / advancement exists
import glob,os
fs={f.replace('\\','/')[len(R):-11] for f in glob.glob(R+'**/*.mcfunction',recursive=True)}; txt='\n'.join(open(f,encoding='utf-8').read() for f in glob.glob(R+'**/*.mcfunction',recursive=True)); ref=set(re.findall(r'function crown:([\w/.]+)',txt)); print('missing functions',ref-fs); adv=set(re.findall(r'only crown:([\w/]+)',txt)); af={f.replace('\\','/')[len(ROOT_+'/data/crown/advancement/'):-5] for f in glob.glob(ROOT_+'/data/crown/advancement/**/*.json',recursive=True)}; print('missing advancements',adv-af, 'unused adv',af-adv)

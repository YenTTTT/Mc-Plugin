# -*- coding: utf-8 -*-
import os, pickle, yaml, math, sys
import story as S, s1, terrain as T
from mc import WORK, OUT
class Flow(dict): pass
class FL(list): pass
class D(yaml.SafeDumper): pass
D.add_representer(Flow,lambda d,x:d.represent_mapping('tag:yaml.org,2002:map',x.items(),flow_style=True)); D.add_representer(FL,lambda d,x:d.represent_sequence('tag:yaml.org,2002:seq',x,flow_style=True))
d=pickle.load(open(WORK+'/final.pkl','rb')); P,M=d['pts'],d['mob']
def pos(k,yaw=True): p=P[k]; o=dict(x=int(p['x']),y=int(p['y']),z=int(p['z'])); o.update(yaw=int(p['yaw'])) if yaw else None; return o
RID=['human','elf','orc','dwarf','undead','demon','angel','dragonkin','beastkin','dark_elf','halfling','golem']
AL={'start':'中立','half':'曙光','human':'曙光','inn':'曙光','elf':'曙光','angel':'曙光','dwarf':'深岩','golem':'深岩','delf':'深岩','undead':'深岩','beast':'赤焰','orc':'赤焰','dragon':'赤焰','demon':'赤焰','crown':'中立'}
LOC=[('start','拾星村','village','npc.elder','start',0,'全種族共用'),('mill','老磨坊','dungeon','dungeon.mill','mill',1,None),('half','暖爐丘','village','way.half','half',1,'半身人'),('human','王盾城','castle','way.human','human',1,'人類'),('inn','旅人驛站','rest','npc.innkeep','inn',1,None),('elf','銀葉林','village','way.elf','elf',2,'精靈'),('tree','枯王樹','dungeon','dungeon.tree','tree',2,None),('angel','曦光天庭','castle','way.angel','angel',2,'天使族'),('north','霜鏡橋','battlefield','field.north','bne',3,None),('dwarf','鐵砧堡','castle','way.dwarf','dwarf',3,'矮人'),('mine','沉鐘礦坑','dungeon','dungeon.mine','mine',3,None),('golem','靜石原','village','way.golem','golem',3,'魔像族'),('delf','月蝕幽林','village','way.delf','delf',3,'暗精靈'),('undead','長眠沼','village','way.undead','undead',4,'不死族'),('crypt','長眠王陵','dungeon','dungeon.crypt','crypt',4,None),('west','灰燼渡口','battlefield','field.west','bws',4,None),('beast','群嘯叢林','village','way.beast','beast',4,'獸裔'),('orc','血岩寨','castle','way.orc','orc',4,'獸人'),('arena','血岩鬥技場','dungeon','dungeon.arena',None,4,None),('dragon','燼鱗火山','village','way.dragon','dragon',5,'龍裔'),('forge','龍骨鍛場','dungeon','dungeon.forge','forge',5,None),('demon','焦獄裂谷','castle','way.demon','demon',5,'惡魔族'),('treaty','斷盟平原','battlefield','arena.marshal','tsw',5,None),('crown','冠都','ruined_city','way.crown',None,5,None),('nameless','無名城','final_dungeon','dungeon.nameless',None,6,None),('hen','金雞聖殿','hidden','hidden.hen',None,0,None)]
o={}
o['map']=dict(name='碎冠紀元',world_folder='crown_era',minecraft='Java 1.21',size=1536,bounds=Flow(min=FL([-768,-64,-768]),max=FL([767,255,767])),spawn=Flow(pos('spawn')))
o['races']=[Flow(id=RID[i] if i<len(RID) else f'spare_{i-len(RID)+1}',name=s1.RACE[i] if i<len(RID) else '（預留）',skill=s1.RSK[i] if i<len(RID) else '',**pos(f'race.{i+1:02d}')) for i in range(16)]
o['talents']=[Flow(id=i+1,name=P[f'talent.{i+1:02d}']['label'],**pos(f'talent.{i+1:02d}')) for i in range(20)]
L=[]
for i,(k,n,t,pt,st,df,race) in enumerate(LOC,1):
    a=dict(id=k,name=n,order=i,type=t,difficulty=df,arrive=Flow(pos(pt)))
    if race: a['race']=race
    if k in AL: a['alliance']=AL[k]
    if st: x,z,r,*_=T.SITES[st]; a['area']=Flow(center=FL([x,z]),radius=r)
    elif k=='crown': a['area']=Flow(center=FL([0,0]),radius=96)
    elif k=='nameless': a['area']=Flow(center=FL([0,0]),radius=84,y=FL([-36,34]))
    elif k=='hen': a['area']=Flow(center=FL(list(T.CHICK)),radius=15)
    elif k=='arena': p=P['boss.arena']; a['area']=Flow(center=FL([p['x'],p['z']]),radius=24)
    L.append(a)
o['locations']=L
o['waystones']=[Flow(id=k[4:],name=v['label'],**pos(k)) for k,v in P.items() if k.startswith('way.')]
o['npcs']=[dict(id=k,name=S.NPC[k][0],pos=Flow(pos('npc.'+k)),idle_line=S.NPC[k][2]) for k in S.NPC]
def ctr(ps): return FL([round(sum(p[i] for p in ps)/len(ps)) for i in range(3)])
o['mob_areas']=[dict(id=k,name=v[0],difficulty=v[3],center=ctr(M[k]),radius=v[1],max_alive=v[2],spawn_points=FL([FL([int(c) for c in p]) for p in M[k]])) for k,v in S.MOB.items()]
o['bosses']=[dict(id=k,name=b[0],difficulty=b[8],pos=Flow(pos('boss.'+k)),arena_entry=Flow(pos('arena.'+k)),arena_radius={'mill':9,'tree':18,'mine':14,'crypt':16,'arena':14,'forge':15,'marshal':20,'nameless':22}[k],suggested_health=b[1],suggested_damage=b[2],suggested_scale=b[3],intro=b[7]) for k,b in S.BOSS.items()]
g=P['gate.box']; o['gates']=[dict(id='nameless_seal',name='無名城封印',note='主線第 37 步之前，玩家走進這個範圍應該被擋下',box=Flow(min=FL([g['x'],g['y'],g['z']]),max=FL([g['x2'],g['y2'],g['z2']])),send_back_to=Flow(x=int(P['npc.council']['x']),y=int(P['npc.council']['y']),z=int(P['npc.council']['z'])+3),unlock_step=37)]
o['special']=[Flow(id='seat_13',name='議事廳第十三席空位',**pos('seat.13')),Flow(id='seat_name',name='無名城王座前刻名石牌',**pos('seat.name'))]
qs=[]
for i,q in enumerate(S.Q,1):
    a=dict(step=i,chapter=S.CH[q['c']],title=q['t'],type={'talk':'talk','go':'reach','kill':'kill','boss':'boss'}[q['k']],objective=q['o'],place=q['p'])
    if q['k']=='talk': a['npc']=q['npc']; a['target']=Flow(pos('npc.'+q['npc'],False))
    else:
        a['target']=Flow(pos(q['at'],False))
        if q['k']=='go': a['radius']=q['r']
        if q['k']=='kill': a['mob_area']=q['m']; a['count']=q['n']
        if q['k']=='boss': a['boss']=q['b']
    if q.get('d'): a['dialogue' if q['k']=='talk' else 'on_complete']=q['d']
    qs.append(a)
o['quests']=qs
o['points_of_interest']=[Flow(name=v['label'],**pos(k,False)) for k,v in P.items() if k.startswith('poi.')]
NOTE={'races':'命運殿的種族基座。座標是玩家站的位置；spare_1 ~ spare_4 是空位','talents':'星碑園的天賦星碑。座標是玩家站的位置；18 ~ 20 是空位','locations':'依主線順序排列。type: village 村莊 / castle 城堡 / dungeon 野外副本 / battlefield 戰場 / final_dungeon 最終副本','waystones':'每座城鎮的傳送石','npcs':'idle_line 是沒有任務時說的話','mob_areas':'怪物生成區。difficulty 0 ~ 6 是建議難度','bosses':'生命值、傷害、體型都是建議值，請依天賦強度調整','gates':'需要由插件判斷進度的入口','special':'劇情用的特殊位置','quests':'主線 40 步，照 step 順序進行。type: talk 對話 / reach 抵達 / kill 擊殺 / boss 首領','points_of_interest':'路旁小景點，可放支線、採集或隨機事件'}
out='# 《碎冠紀元》地圖資料　Minecraft Java 1.21\n# 所有座標都是方塊座標，傳送玩家時建議用 x+0.5, y, z+0.5。\n# yaw: 0 南 / 90 西 / 180 北 / -90 東\n'
for k,v in o.items(): out+='\n'+(f'# {NOTE[k]}\n' if k in NOTE else '')+yaml.dump({k:v},Dumper=D,allow_unicode=True,sort_keys=False,width=4000)
open(OUT+'/crown-era-data.yml','w',encoding='utf-8',newline='\n').write(out)
# 插件打包時直接帶著同一份資料，改完地圖重新編譯插件就會一致
plug=os.path.join(os.path.dirname(os.path.abspath(__file__)),'main','resources','crown')
if os.path.isdir(plug): open(os.path.join(plug,'crown-era-data.yml'),'w',encoding='utf-8',newline='\n').write(out)
chk=yaml.safe_load(open(OUT+'/crown-era-data.yml',encoding='utf-8')); print({k:(len(v) if isinstance(v,list) else '') for k,v in chk.items()}, len(out)); assert [q['step'] for q in chk['quests']]==list(range(1,41))
ids={n['id'] for n in chk['npcs']}; ma={m['id'] for m in chk['mob_areas']}; bs={b['id'] for b in chk['bosses']}
for q in chk['quests']: assert q.get('npc') in ids|{None} and q.get('mob_area') in ma|{None} and q.get('boss') in bs|{None}

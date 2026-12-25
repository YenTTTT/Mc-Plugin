# -*- coding: utf-8 -*-
"""Datapack generator (optional main quest). Emits 1.21 files plus overlays for later 1.21.x formats."""
import json, os, shutil, math, pickle
import story as S
from mc import WORK, OUT
def js(o): return json.dumps(o,ensure_ascii=False,separators=(',',':'))
class V:
    """version-dependent syntax. v: 48 (1.21/1.21.1), 57 (1.21.2-1.21.4), 71 (1.21.5+)"""
    def __init__(s,v): s.v=v
    def attr(s,n): return ('minecraft:generic.'+n) if s.v<57 else 'minecraft:'+n
    def name(s,o): return js(o) if s.v>=71 else "'"+js(o).replace('\\','\\\\').replace("'","\\'")+"'"
    def dye(s,c): return str(c) if s.v>=71 else '{rgb:%d}'%c
    def item(s,i,nbt=True):
        """i = (id, {component:value-fn or str}, count)"""
        if i is None: return '{}'
        id_,comps,n=(i+(None,None))[:3] if isinstance(i,tuple) else (i,None,None); comps=comps or {}; n=n or 1
        c=[(k,(v(s) if callable(v) else v)) for k,v in comps.items()]
        if nbt: return '{id:"minecraft:%s",count:%d%s}'%(id_,n,(',components:{'+','.join('"minecraft:%s":%s'%q for q in c)+'}') if c else '')
        return 'minecraft:%s%s %d'%(id_,('['+','.join('minecraft:%s=%s'%q for q in c)+']') if c else '',n)
    def equip(s,e):
        e=e or {}
        if s.v>=71:
            o=','.join('%s:%s'%(k,s.item(e[k])) for k in('feet','legs','chest','head','mainhand','offhand') if e.get(k)); return 'equipment:{%s},drop_chances:{feet:0f,legs:0f,chest:0f,head:0f,mainhand:0f,offhand:0f}'%o
        return 'ArmorItems:[%s],ArmorDropChances:[0f,0f,0f,0f],HandItems:[%s],HandDropChances:[0f,0f]'%(','.join(s.item(e.get(k)) for k in('feet','legs','chest','head')),','.join(s.item(e.get(k)) for k in('mainhand','offhand')))
    def mob(s,type_,tags,name,color='gray',hp=20,dmg=None,speed=None,scale=None,kb=None,follow=None,eq=None,inv=False,extra='',vis=False,step=None,persist=False):
        a=[('max_health',hp)]; 
        for k,v in(('attack_damage',dmg),('movement_speed',speed),('scale',scale),('knockback_resistance',kb),('follow_range',follow),('step_height',step)):
            if v is not None: a.append((k,v))
        n='Tags:[%s],Team:"crown_mob",CustomName:%s,CustomNameVisible:%db,DeathLootTable:"minecraft:empty",attributes:[%s],Health:%gf'%(','.join('"%s"'%t for t in tags),s.name({'text':name,'color':color}),1 if vis else 0,','.join('{id:"%s",base:%gd}'%(s.attr(k),v) for k,v in a),hp)
        if persist: n+=',PersistenceRequired:1b'
        if inv: n+=',active_effects:[{id:"minecraft:invisibility",amplifier:0b,duration:-1,show_particles:0b}]'
        if eq is not None: n+=','+s.equip(eq)
        return 'summon minecraft:%s ~ ~ ~ {%s%s}'%(type_,n,(','+extra) if extra else '')
L=lambda c:{'dyed_color':lambda v:v.dye(c)}
def leather(c,head=True): d={k:('leather_'+n,L(c)) for k,n in(('feet','boots'),('legs','leggings'),('chest','chestplate'))}; d['head']=('leather_helmet',L(c)) if head else None; return d
def armor(m): return {'feet':(m+'_boots',),'legs':(m+'_leggings',),'chest':(m+'_chestplate',),'head':(m+'_helmet',)}
def trim(m,pat,mat): return {k:(t[0],{'trim':'{pattern:"minecraft:%s",material:"minecraft:%s"}'%(pat,mat)}) for k,t in armor(m).items()}
BLUE,RED,PUR,GRY,WHT=0x2B4C9B,0x9B2B22,0x5B2B86,0x55504A,0xE8E6DF
HUSK='IsBaby:0b,CanPickUpLoot:0b'
def templates(v):
    N=['crown','crown.mob','crown.new']; m=lambda *a,**k:v.mob(a[0],N,*a[1:],**k); T={}
    T['straw']=m('husk','稻草傀儡','yellow',10,1,.18,eq={**leather(0xD9B84A,False),'head':('carved_pumpkin',),'mainhand':('stick',)},extra=HUSK)
    T['scout']=m('husk','無面斥候','gray',16,3,.23,eq={**leather(GRY),'mainhand':('stone_sword',)},inv=True,extra=HUSK)
    T['slime']=m('slime','草坡史萊姆','green',6,extra='Size:1')
    T['bandit']=m('vindicator','黑旗盜匪','dark_gray',22,4,.3,eq={'mainhand':('iron_axe',)},extra='PatrolLeader:0b,CanJoinRaid:0b')
    T['bandit_x']=m('pillager','黑旗弩手','dark_gray',18,None,None,eq={'mainhand':('crossbow',)},extra='PatrolLeader:0b,CanJoinRaid:0b')
    T['spider']=m('spider','霧蛛','dark_aqua',20,3)
    T['rooter']=m('husk','腐根行者','dark_green',26,4,.22,eq={**leather(0x4A5A2A,False),'head':('oak_leaves',)},extra=HUSK)
    T['barkspider']=m('cave_spider','樹皮蛛','dark_green',14,2)
    for k,c,w in(('blue',BLUE,'iron_sword'),('purple',PUR,'iron_sword')): T['soldier_'+k]=m('husk','無面士兵','gray',28,5,.24,eq={**leather(c,False),'head':('chainmail_helmet',),'mainhand':(w,)},inv=True,extra=HUSK)
    T['archer']=m('stray','無面弓手','gray',20,eq={**leather(GRY,False),'head':('chainmail_helmet',),'mainhand':('bow',)},inv=True)
    T['miner']=m('husk','無面礦工','gray',30,5,.24,eq={**leather(0x6B5A3A,False),'head':('golden_helmet',),'mainhand':('iron_pickaxe',)},inv=True,extra=HUSK)
    T['cavespider']=m('cave_spider','洞窟蛛','dark_gray',14,2)
    T['bogged']=m('bogged','泥沼骸骨','dark_green',22,eq={'mainhand':('bow',),'head':('leather_helmet',L(0x3A4A2A))})
    T['tombguard']=m('husk','守陵骸骨','aqua',34,6,.24,eq={'head':('skeleton_skull',),'chest':('golden_chestplate',),'legs':('golden_leggings',),'mainhand':('golden_sword',)},inv=True,extra=HUSK)
    T['tombarcher']=m('skeleton','陪葬弓手','aqua',24,eq={'head':('golden_helmet',),'mainhand':('bow',)})
    for k,c in(('red','redstone'),('purple','amethyst')): T['heavy_'+k]=m('husk','無面重甲兵','gray',38,7,.21,kb=.4,eq={**trim('iron','sentry',c),'mainhand':('iron_axe',)},inv=True,extra=HUSK)
    T['hoglin']=m('hoglin','熔鬃獸','red',44,7,eq=None,extra='IsImmuneToZombification:1b,CannotBeHunted:1b,IsBaby:0b')
    T['magma']=m('magma_cube','焦土熔怪','red',16,extra='Size:2')
    T['forgehand']=m('husk','無面鍛工','gray',42,8,.23,eq={**leather(0x2A2622,False),'head':('netherite_helmet',),'mainhand':('iron_axe',)},inv=True,extra=HUSK)
    T['blaze']=m('blaze','爐中殘火','gold',24)
    T['imp']=m('wither_skeleton','小惡魔','red',26,6,.3,.62,eq={'mainhand':('golden_sword',)})
    for k,c in(('blue','lapis'),('red','redstone'),('purple','amethyst')): T['elite_'+k]=m('husk','無面精兵','gray',46,8,.25,kb=.3,eq={**trim('iron','sentry',c),'mainhand':('diamond_sword',)},inv=True,extra=HUSK)
    T['echo']=m('husk','冠都殘影','white',44,8,.26,eq={**leather(WHT),'mainhand':('iron_sword',)},inv=True,extra=HUSK)
    T['nameless']=m('husk','無名守衛','white',56,10,.25,kb=.3,eq={**trim('netherite','silence','quartz'),'mainhand':('diamond_sword',)},inv=True,extra=HUSK)
    T['nameless_bow']=m('stray','無名弓手','white',36,eq={**leather(WHT),'mainhand':('bow',{'enchantments':'{"minecraft:power":2}'})},inv=True)
    return T
def bosslook(v,id_):
    nm,hp,dmg,sc,look,*_=S.BOSS[id_]; tg=['crown','crown.boss','crown.boss.'+id_]; b=lambda t,c,sp,kb=.8,**k:v.mob(t,tg,nm,c,hp,dmg,sp,sc,kb,48,vis=True,step=1.1,persist=True,**k)
    if look=='b_scout': return b('husk','gray',.25,eq={**armor('chainmail'),'mainhand':('iron_sword',)},inv=True,extra=HUSK)
    if look=='b_tree': return b('husk','dark_green',.23,eq={**leather(0x5A4A2E,False),'head':('oak_log',),'mainhand':('mangrove_roots',)},extra=HUSK)
    if look=='b_bell': return b('husk','gold',.22,eq={**leather(0x8A6A3A,False),'head':('bell',),'mainhand':('golden_pickaxe',)},inv=True,extra=HUSK)
    if look=='b_tomb': return b('husk','aqua',.24,eq={**trim('golden','ward','diamond'),'head':('skeleton_skull',),'mainhand':('netherite_sword',)},inv=True,extra=HUSK)
    if look=='b_champ': return b('piglin_brute','gold',.34,eq={'chest':('leather_chestplate',L(0xB5622A)),'legs':('golden_leggings',),'feet':('leather_boots',L(0xB5622A)),'mainhand':('netherite_axe',)},extra='IsImmuneToZombification:1b')
    if look=='b_forge': return b('husk','gold',.2,1,eq={**armor('golden'),'head':('magma_block',),'mainhand':('mace',)},extra=HUSK)
    if look=='b_marshal': return b('husk','dark_red',.28,eq={**trim('netherite','spire','redstone'),'mainhand':('netherite_sword',)},inv=True,extra=HUSK)
    return b('husk','white',.27,1,eq={**trim('netherite','silence','gold'),'head':('golden_helmet',),'mainhand':('netherite_sword',{'enchantment_glint_override':'true'})},inv=True,extra=HUSK)
def npcsum(v,id_,yaw):
    nm,look,_=S.NPC[id_]; base='Tags:["crown","crown.npc","crown.n.%s"],CustomName:%s,CustomNameVisible:1b,Silent:1b,Invulnerable:1b,Rotation:[%df,0f]'%(id_,v.name({'text':nm,'color':'yellow' if id_ not in('council',) else 'gray'}),yaw); ai=',NoAI:1b,PersistenceRequired:1b,DeathLootTable:"minecraft:empty"'
    at=lambda sc,hp=None:',attributes:[{id:"%s",base:%gd}]'%(v.attr('scale'),sc)
    vil=lambda prof,ty='plains',sc=1.:'summon minecraft:villager ~ ~ ~ {%s%s%s,VillagerData:{type:"minecraft:%s",profession:"minecraft:%s",level:2},Offers:{Recipes:[]}}'%(base,ai,at(sc),ty,prof)
    if look=='trader': return 'summon minecraft:wandering_trader ~ ~ ~ {%s%s,DespawnDelay:0,Offers:{Recipes:[]}}'%(base,ai)
    if look in('librarian','weaponsmith','armorer','farmer'): return vil(look)
    if look=='villager': return vil('leatherworker')
    if look=='queen': return vil('cleric','snow')
    if look=='elf': return vil('fletcher','jungle',1.1)
    if look=='small_farmer': return vil('farmer','plains',.72)
    if look=='small_armorer': return vil('armorer','taiga',.8)
    if look=='small_smith': return vil('toolsmith','taiga',.8)
    if look=='dwarfking': return vil('armorer','snow',.85)
    if look=='allay': return 'summon minecraft:allay ~ ~ ~ {%s%s%s}'%(base,ai,at(2.2))
    if look=='allay_big': return 'summon minecraft:allay ~ ~ ~ {%s%s%s}'%(base,ai,at(3.4))
    if look=='golem': return 'summon minecraft:iron_golem ~ ~ ~ {%s%s%s}'%(base,ai,at(1.15))
    if look=='witch': return 'summon minecraft:witch ~ ~ ~ {%s%s}'%(base,ai)
    if look=='skeleton_priest': return 'summon minecraft:skeleton ~ ~ ~ {%s%s,%s}'%(base,ai,v.equip({'head':('golden_helmet',{'unbreakable':'{}'}),'chest':('leather_chestplate',L(0x2E5A5A)),'legs':('leather_leggings',L(0x1E3A3A)),'mainhand':('candle',)}))
    if look in('orc','orc_big'): return 'summon minecraft:piglin_brute ~ ~ ~ {%s%s%s,IsImmuneToZombification:1b,%s}'%(base,ai,at(1.1 if look=='orc' else 1.4),v.equip({'mainhand':('iron_axe',)}))
    if look=='wolf': return 'summon minecraft:wolf ~ ~ ~ {%s%s%s}'%(base,ai,at(2.3))
    if look=='hen': return 'summon minecraft:chicken ~ ~ ~ {%s%s%s,EggLayTime:2000000000}'%(base,ai,at(3.))
    if look=='echo': return 'summon minecraft:allay ~ ~ ~ {%s%s%s}'%(base,ai,at(.8))
    head,col,hand=(('dragon_head',),0x8A1F14,('blaze_rod',)) if look=='dragonkin' else (('wither_skeleton_skull',),0x3A0A0A,('golden_sword',))
    return 'summon minecraft:armor_stand ~ ~ ~ {%s,ShowArms:1b,NoBasePlate:1b,DisabledSlots:4144959%s,Pose:{RightArm:[-40f,0f,0f],LeftArm:[-12f,0f,-12f]},%s}'%(base,at(1.35),v.equip({'head':head,'chest':('leather_chestplate',L(col)),'legs':('leather_leggings',L(0x1A1414)),'feet':('leather_boots',L(0x1A1414)),'mainhand':hand}))
GOOD=lambda n,c='gold':{'custom_name':lambda v:v.name({'text':n,'color':c,'italic':False}),'unbreakable':'{}'}
REW={1:[('bread',None,8)],4:[('wooden_sword',GOOD('練習木劍','white'))],5:[('stone_sword',GOOD('老鐵的練習劍','white')),('leather_chestplate',),('leather_leggings',),('leather_boots',),('leather_helmet',)],6:[('torch',None,16)],8:[('iron_sword',GOOD('斥候長的劍')),('shield',GOOD('舊盾牌','white'))],9:[('cooked_beef',None,16)],11:[('chainmail_helmet',),('chainmail_chestplate',),('chainmail_leggings',),('chainmail_boots',)],14:[('bow',{**GOOD('枯枝長弓'),'enchantments':'{"minecraft:power":2}'}),('arrow',None,64),('golden_apple',None,2)],15:[('bread',None,16)],16:[('arrow',None,32)],
19:[('iron_helmet',),('iron_chestplate',),('iron_leggings',),('iron_boots',)],22:[('cooked_beef',None,16)],24:[('diamond_sword',{**GOOD('先王的證詞'),'enchantments':'{"minecraft:sharpness":2}'}),('golden_apple',None,3)],27:[('cooked_porkchop',None,32)],29:[('golden_apple',None,4),('arrow',None,64)],32:[('diamond_helmet',GOOD('鍛場頭盔')),('diamond_chestplate',GOOD('鍛場胸甲')),('diamond_leggings',GOOD('鍛場護腿')),('diamond_boots',GOOD('鍛場戰靴'))],33:[('golden_apple',None,4)],34:[('netherite_sword',{**GOOD('停戰之劍'),'enchantments':'{"minecraft:sharpness":4}'}),('cooked_beef',None,32)],36:[('golden_apple',None,6),('arrow',None,64)],38:[('enchanted_golden_apple',None,1)],39:[('nether_star',GOOD('第十三枚寶石','white'))]}
def ringpts(r,n): return [(r*math.cos(2*math.pi*i/n),r*math.sin(2*math.pi*i/n)) for i in range(n)]
def build(pts,mob,v,root):
    v=V(v); fn=root+'data/crown/function/'; adv=root+'data/crown/advancement/'; F={}; w=lambda p,l:F.setdefault(p,[]).extend(l if isinstance(l,list) else [l]); A={}
    P=lambda k:pts[k]; xyz=lambda p:'%g %g %g'%(p['x']+.5,p['y'],p['z']+.5); nq=len(S.Q); T=templates(v)
    tell=lambda o,t='@s':'tellraw %s %s'%(t,js(o)); click=(lambda c:{'click_event':{'action':'run_command','command':c}}) if v.v>=71 else (lambda c:{'clickEvent':{'action':'run_command','value':c}})
    QM={q['m']:i for i,q in enumerate(S.Q,1) if q['k']=='kill'}; QB={q['b']:i for i,q in enumerate(S.Q,1) if q['k']=='boss'}; ways={k[4:]:p for k,p in pts.items() if k.startswith('way.')}; wl=[k for k in S.WAYQ if k in ways]
    # ---- load / loops
    w('load',['scoreboard objectives add crown.q dummy','scoreboard objectives add crown.k dummy','scoreboard objectives add crown.t dummy','scoreboard objectives add quest trigger','scoreboard objectives add way trigger','team add crown_mob','team modify crown_mob friendlyFire false','scoreboard players add #beat crown.t 0']+['scoreboard players add #cd.%s crown.t 0'%b for b in S.BOSS]+['bossbar add crown:%s %s'%(b,js({'text':q[0],'color':'red'})) for b,q in S.BOSS.items()]+sum([['bossbar set crown:%s max %d'%(b,q[1]),'bossbar set crown:%s color red'%b,'bossbar set crown:%s visible false'%b] for b,q in S.BOSS.items()],[])+['schedule function crown:loop/slow 20t replace','schedule function crown:loop/fast 5t replace'])
    w('loop/slow',['schedule function crown:loop/slow 20t replace','execute in minecraft:overworld run function crown:loop/second'])
    w('loop/fast',['schedule function crown:loop/fast 5t replace','execute in minecraft:overworld run function crown:loop/quarter'])
    sec=['execute as @a[tag=!crown.init] run function crown:player/init','scoreboard players enable @a quest','scoreboard players enable @a way','execute as @a[scores={quest=1..}] run function crown:player/help','execute as @a[scores={way=1..}] at @s run function crown:way/go']
    for i,q in enumerate(S.Q,1):
        t=[{'text':'【主線】','color':'gold'},{'text':q['o'],'color':'white'}]
        if q['k']=='kill': t+=[{'text':'  ','color':'white'},{'score':{'name':'@s','objective':'crown.k'},'color':'yellow'},{'text':'/%d'%q['n'],'color':'yellow'}]
        sec.append('execute as @a[scores={crown.q=%d}] run title @s actionbar %s'%(i,js(t)))
        if q['k']=='go': sec.append('execute positioned %s as @a[distance=..%d,scores={crown.q=%d}] run function crown:quest/%d/done'%(xyz(P(q['at'])),q['r'],i,i))
    for n in S.NPC: sec.append('execute if loaded %s positioned %s if entity @a[distance=..48] unless entity @e[type=minecraft:interaction,tag=crown.click.%s,distance=..4] run function crown:npc/%s/spawn'%(' '.join(str(P('npc.'+n)[c]) for c in 'xyz'),xyz(P('npc.'+n)),n,n))
    for n in wl: sec.append('execute if loaded %s positioned %s if entity @a[distance=..48] unless entity @e[type=minecraft:interaction,tag=crown.stone.%s,distance=..4] run summon minecraft:interaction ~ ~ ~-2 {width:1.4f,height:3f,response:1b,Tags:["crown","crown.way","crown.stone.%s"]}'%(' '.join(str(ways[n][c]) for c in 'xyz'),xyz(ways[n]),n,n))
    sec+=['scoreboard players add #beat crown.t 1','execute if score #beat crown.t matches 2.. run function crown:loop/areas']
    for b in S.BOSS:
        p=P('boss.'+b); sec+=['execute if score #cd.%s crown.t matches 1.. run scoreboard players remove #cd.%s crown.t 1'%(b,b),'execute if loaded %s positioned %s if entity @a[distance=..%d,scores={crown.q=%d..},gamemode=!spectator] unless entity @e[tag=crown.boss.%s] if score #cd.%s crown.t matches ..0 run function crown:boss/%s/spawn'%(' '.join(str(p[c]) for c in 'xyz'),xyz(p),{'marshal':16,'nameless':18,'arena':13}.get(b,14),QB[b],b,b,b)]
    g=pts['gate.box']; gs=QM['nameless']-1; sec.append('execute as @a[x=%d,y=%d,z=%d,dx=%d,dy=%d,dz=%d,scores={crown.q=..%d},gamemode=!creative,gamemode=!spectator] run function crown:gate'%(g['x'],g['y'],g['z'],g['x2']-g['x'],g['y2']-g['y'],g['z2']-g['z'],gs)); w('loop/second',sec)
    c=pts['npc.council']; w('gate',['tp @s %g %g %g 0 0'%(c['x']+.5,c['y'],c['z']+3.5),'title @s actionbar '+js({'text':'封印還沒有打開。','color':'dark_purple'}),'playsound minecraft:block.respawn_anchor.deplete master @s ~ ~ ~ 1 0.6'])
    qt=['execute as @e[tag=crown.npc] at @s if entity @a[distance=..7,gamemode=!spectator] run tp @s ~ ~ ~ facing entity @p[gamemode=!spectator] eyes']
    for i,q in enumerate(S.Q,1):
        if q['k']=='talk': qt.append('execute positioned %s as @a[distance=..48,scores={crown.q=%d}] run particle minecraft:wax_on ~ ~2.9 ~ 0.12 0.3 0.12 0 2 force @s'%(xyz(P('npc.'+q['npc'])),i))
    qt+=['execute as @e[tag=crown.boss.%s,limit=1] at @s run function crown:boss/%s/ai'%(b,b) for b in S.BOSS]; w('loop/quarter',qt)
    # ---- player
    w('player/init',['tag @s add crown.init','scoreboard players set @s crown.q 1','scoreboard players set @s crown.k 0','title @s times 20 80 20','title @s subtitle '+js({'text':S.CH[0],'color':'aqua'}),'title @s title '+js({'text':'碎冠紀元','color':'gold','bold':True}),'function crown:quest/1/start'])
    w('player/help',['scoreboard players set @s quest 0']+['execute if score @s crown.q matches %d run function crown:quest/%d/info'%(i,i) for i in range(1,nq+1)]+['execute if score @s crown.q matches %d.. run %s'%(nq+1,tell({'text':'主線已經全部完成。','color':'gold'}))])
    w('admin/skip',['execute if score @s crown.q matches %d run return run function crown:quest/%d/done'%(i,i) for i in range(1,nq+1)]); w('admin/reset',['tag @s remove crown.init','scoreboard players reset @s crown.q','scoreboard players reset @s crown.k'])
    w('admin/uninstall',['schedule clear crown:loop/slow','schedule clear crown:loop/fast','kill @e[tag=crown]']+['bossbar remove crown:%s'%b for b in S.BOSS]+['scoreboard objectives remove %s'%o for o in('crown.q','crown.k','crown.t','quest','way')]+['team remove crown_mob'])
    # ---- quests
    def target(q): return P('npc.'+q['npc']) if q['k']=='talk' else P(q['at'])
    hub={0:'start',6:'start',9:'half',10:'human',12:'elf',15:'angel',17:'dwarf',20:'golem',21:'delf',22:'undead',26:'beast',28:'orc',30:'dragon',33:'demon',35:'crown',40:'start'}
    for i,q in enumerate(S.Q,1):
        t=target(q); d='quest/%d/'%i; st=[]
        if i==1 or S.Q[i-2]['c']!=q['c']:
            if i>1: a,b=S.CH[q['c']].split('・'); st+=['title @s times 15 70 20','title @s subtitle '+js({'text':b,'color':'aqua'}),'title @s title '+js({'text':a,'color':'gold'}),'playsound minecraft:ui.toast.challenge_complete master @s ~ ~ ~ 0.8 0.8']
        st+=['function crown:%sinfo'%d]; w(d+'start',st)
        comp={'lodestone_tracker':'{target:{pos:[I;%d,%d,%d],dimension:"minecraft:overworld"},tracked:false}'%(t['x'],t['y'],t['z']),'custom_data':'{crown_compass:1b}','custom_name':(lambda pl:lambda vv:vv.name({'text':'命運羅盤：'+pl,'color':'gold','italic':False}))(q['p'])}
        w(d+'info',[tell(['',{'text':'\n◆ 主線 %d/%d　'%(i,nq),'color':'gold'},{'text':q['t'],'color':'yellow','bold':True}]),tell(['',{'text':'　目標：','color':'gray'},{'text':q['o'],'color':'white'}]),tell(['',{'text':'　地點：','color':'gray'},{'text':q['p'],'color':'aqua'},{'text':'（%d, %d）'%(t['x'],t['z']),'color':'dark_gray'}]),'clear @s minecraft:compass[minecraft:custom_data~{crown_compass:1b}]','give @s '+v.item(('compass',comp,1),False)])
        done=['scoreboard players set @s crown.k 0','scoreboard players set @s crown.q %d'%(i+1)]
        if q['k'] in('boss','go'): done+=[tell({'text':l,'color':'gray','italic':True}) for l in q['d']]
        done.append('playsound minecraft:entity.player.levelup master @s ~ ~ ~ 0.7 1.2'); r=REW.get(i,[])
        if r: done+=['give @s '+v.item(x,False) for x in r]
        if i in hub and hub[i] in ways: p=ways[hub[i]]; done+=['spawnpoint @s %d %d %d'%(p['x'],p['y'],p['z'])]
        done.append('function crown:quest/%d/start'%(i+1) if i<nq else 'function crown:player/end'); w(d+'done',done)
        if q['k']=='talk': nm=S.NPC[q['npc']][0]; w(d+'talk',[tell('')]+[tell(['',{'text':nm,'color':'yellow'},{'text':'：'+l,'color':'white'}]) for l in q['d']]+['function crown:%sdone'%d])
        if q['k']=='kill': w(d+'add',['scoreboard players add @s crown.k 1','playsound minecraft:entity.experience_orb.pickup master @s ~ ~ ~ 0.5 1.4','execute if score @s crown.k matches %d.. run function crown:%sdone'%(q['n'],d)])
    w('player/end',['title @s times 20 120 40','title @s subtitle '+js({'text':'第十三席，有人坐了。','color':'aqua'}),'title @s title '+js({'text':'碎冠紀元','color':'gold','bold':True}),'playsound minecraft:ui.toast.challenge_complete master @s ~ ~ ~ 1 1',"clear @s minecraft:compass[minecraft:custom_data~{crown_compass:1b}]",tell(['',{'selector':'@s','color':'yellow'},{'text':' 完成了《碎冠紀元》主線！','color':'gold'}],'@a')])
    # ---- npcs
    for n,(nm,look,small) in S.NPC.items():
        p=P('npc.'+n); w('npc/%s/spawn'%n,['kill @e[tag=crown.n.%s]'%n,npcsum(v,n,p['yaw']),'summon minecraft:interaction ~ ~ ~ {width:1.6f,height:2.6f,response:1b,Tags:["crown","crown.n.%s","crown.click.%s"]}'%(n,n)])
        cl=['advancement revoke @s only crown:npc/%s'%n]+['execute if score @s crown.q matches %d run return run function crown:quest/%d/talk'%(i,i) for i,q in enumerate(S.Q,1) if q['k']=='talk' and q['npc']==n]
        if n=='hen': cl+=['execute unless entity @s[tag=crown.hen] run give @s '+v.item(('egg',GOOD('神雞天墜的蛋','yellow'),16),False),'tag @s add crown.hen','playsound minecraft:entity.chicken.ambient master @s ~ ~ ~ 1 0.5']
        cl.append(tell(['',{'text':nm,'color':'yellow'},{'text':'：'+small,'color':'gray'}])); w('npc/%s/click'%n,cl)
        A['npc/'+n]={'criteria':{'c':{'trigger':'minecraft:player_interacted_with_entity','conditions':{'entity':{'type':'minecraft:interaction','nbt':'{Tags:["crown.click.%s"]}'%n}}}},'rewards':{'function':'crown:npc/%s/click'%n}}
    # ---- waystones
    for n in wl: A['way/'+n]={'criteria':{'c':{'trigger':'minecraft:player_interacted_with_entity','conditions':{'entity':{'type':'minecraft:interaction','nbt':'{Tags:["crown.stone.%s"]}'%n}}}},'rewards':{'function':'crown:way/%s'%n}}; w('way/'+n,['advancement revoke @s only crown:way/%s'%n,'function crown:way/menu'])
    w('way/menu',[tell({'text':'\n◆ 傳送石：選一個去過的地方','color':'aqua'})]+['execute if score @s crown.q matches %d.. run %s'%(S.WAYQ[n]+1,tell({'text':'　▶ '+ways[n]['label'],'color':'white',**click('/trigger way set %d'%(k+1))})) for k,n in enumerate(wl)])
    w('way/go',['execute unless entity @e[type=minecraft:interaction,tag=crown.way,distance=..8] run title @s actionbar '+js({'text':'要站在傳送石旁邊才能使用。','color':'red'}),'execute unless entity @e[type=minecraft:interaction,tag=crown.way,distance=..8] run return run scoreboard players set @s way 0']+['execute if score @s way matches %d if score @s crown.q matches %d.. run tp @s %s %d 0'%(k+1,S.WAYQ[n]+1,xyz(ways[n]),0) for k,n in enumerate(wl)]+['scoreboard players set @s way 0','execute at @s run playsound minecraft:entity.enderman.teleport master @s ~ ~ ~ 0.6 1.2'])
    # ---- mob areas
    for t,c in T.items(): w('mob/'+t,c)
    ar=['scoreboard players set #beat crown.t 0']
    for n,(lab,R,cap,tier,tp) in S.MOB.items():
        ps=mob[n]; cxx=sum(p[0] for p in ps)/len(ps); cy=sum(p[1] for p in ps)/len(ps); cz=sum(p[2] for p in ps)/len(ps)
        ar.append('execute positioned %.1f %.1f %.1f if entity @a[distance=..%d,gamemode=!spectator] run function crown:area/%s/check'%(cxx,cy,cz,R,n))
        w('area/%s/check'%n,['execute store result score #n crown.t if entity @e[tag=crown.m.%s,distance=..%d]'%(n,R+30),'execute if score #n crown.t matches ..%d run function crown:area/%s/pick'%(cap-1,n)])
        w('area/%s/pick'%n,['execute store result score #r crown.t run random value 1..%d'%len(ps)]+['execute if score #r crown.t matches %d positioned %g %g %g unless entity @a[distance=..6,gamemode=!spectator] run function crown:area/%s/spawn'%(k+1,p[0]+.5,p[1],p[2]+.5,n) for k,p in enumerate(ps)])
        w('area/%s/spawn'%n,(['function crown:mob/'+tp[0]] if len(tp)==1 else ['execute store result score #p crown.t run random value 1..%d'%len(tp)]+['execute if score #p crown.t matches %d run function crown:mob/%s'%(k+1,t) for k,t in enumerate(tp)])+['tag @e[tag=crown.new,distance=..4] add crown.m.%s'%n,'tag @e[tag=crown.new,distance=..4] remove crown.new'])
        if n in QM: i=QM[n]; A['kill/'+n]={'criteria':{'k':{'trigger':'minecraft:player_killed_entity','conditions':{'entity':{'nbt':'{Tags:["crown.m.%s"]}'%n}}}},'rewards':{'function':'crown:kill/%s'%n}}; w('kill/'+n,['advancement revoke @s only crown:kill/%s'%n,'execute at @s as @a[distance=..32,scores={crown.q=%d}] run function crown:quest/%d/add'%(i,i)])
    w('loop/areas',ar)
    # ---- bosses. ai runs 4x per second; one cycle = 48 beats (12 s)
    for r,n in((5.5,26),(3,14),(9,36)): w('fx/ring%g'%r,['particle minecraft:dust{color:[1.0,0.25,0.1],scale:1.6} ~%.2f ~0.25 ~%.2f 0 0 0 0 1 force'%(x,z) for x,z in ringpts(r,n)])
    VIC='@a[distance=..%g,gamemode=!creative,gamemode=!spectator]'
    for b,(nm,hp,dmg,sc,look,sk,add,intro,tier) in S.BOSS.items():
        p=P('boss.'+b); i=QB[b]; sd=round(dmg*.9+2)
        w('boss/%s/spawn'%b,[bosslook(v,b),'scoreboard players set @e[tag=crown.boss.%s] crown.t 0'%b,'bossbar set crown:%s value %d'%(b,hp),'bossbar set crown:%s visible true'%b,'title @a[distance=..40] times 10 50 15','title @a[distance=..40] subtitle '+js({'text':intro,'color':'gray'}),'title @a[distance=..40] title '+js({'text':nm,'color':'dark_red'}),'playsound minecraft:entity.wither.spawn master @a[distance=..40] ~ ~ ~ 0.5 %g'%(1.3-tier*.1)])
        ai=['execute store result bossbar crown:%s value run data get entity @s Health'%b,'bossbar set crown:%s players @a[distance=..48]'%b,'execute unless entity @a[distance=..72,gamemode=!spectator] run return run function crown:boss/%s/reset'%b,'execute positioned %s unless entity @s[distance=..34] run tp @s ~ ~ ~'%xyz(p),'scoreboard players add @s crown.t 1']
        def at(a,c,b_=None): ai.append('execute if score @s crown.t matches %s run %s'%(a if b_ is None else '%d..%d'%(a,b_),c))
        if 'slam' in sk:
            for t0 in(8,32): at(t0,'function crown:fx/ring5.5',t0+3); at(t0,'playsound minecraft:block.anvil.land hostile @a[distance=..30] ~ ~ ~ 0.5 0.5'); at(t0+4,'function crown:boss/%s/slam'%b)
            w('boss/%s/slam'%b,['particle minecraft:explosion ~ ~0.5 ~ 2 0.2 2 0 14 force','playsound minecraft:entity.generic.explode hostile @a[distance=..40] ~ ~ ~ 0.8 0.8','execute as %s run damage @s %d minecraft:mob_attack'%(VIC%5.8,sd),'effect give %s minecraft:slowness 2 1'%(VIC%5.8)])
        if 'mark' in sk:
            at(18,'execute at @a[distance=..40,gamemode=!creative,gamemode=!spectator,limit=3,sort=random] run summon minecraft:marker ~ ~ ~ {Tags:["crown","crown.mark.%s"]}'%b); at(18,'execute at @e[type=minecraft:marker,tag=crown.mark.%s] run function crown:fx/ring3'%b,23); at(24,'execute as @e[type=minecraft:marker,tag=crown.mark.%s] at @s run function crown:boss/%s/mark'%(b,b))
            w('boss/%s/mark'%b,['particle minecraft:%s ~ ~1 ~ 1 1.5 1 0.05 60 force'%{'tree':'composter','forge':'lava','crypt':'soul','nameless':'sculk_soul'}.get(b,'crit'),'playsound minecraft:entity.evoker_fangs.attack hostile @a[distance=..24] ~ ~ ~ 1 0.6','execute as %s run damage @s %d minecraft:magic'%(VIC%3.2,sd),'kill @s'])
        if 'ring' in sk:
            at(40,'title @a[distance=..30] actionbar '+js({'text':'鐘聲將至——蹲下！','color':'red','bold':True}),45); at(40,'playsound minecraft:block.bell.use hostile @a[distance=..40] ~ ~ ~ 2 0.5'); at(43,'playsound minecraft:block.bell.use hostile @a[distance=..40] ~ ~ ~ 2 0.5'); at(46,'function crown:boss/%s/ring'%b)
            w('boss/%s/ring'%b,['playsound minecraft:block.bell.resonate hostile @a[distance=..40] ~ ~ ~ 2 0.6','particle minecraft:sonic_boom ~ ~1 ~ 6 0.5 6 0 20 force','execute as %s unless predicate crown:sneaking run damage @s %d minecraft:sonic_boom'%(VIC%30,sd)])
        if 'charge' in sk: at(20,'effect give @s minecraft:speed 3 3 true'); at(20,'playsound minecraft:entity.ravager.roar hostile @a[distance=..40] ~ ~ ~ 1 0.9'); at(20,'particle minecraft:angry_villager ~ ~2 ~ 0.6 0.6 0.6 0 4 force',30)
        if 'fire' in sk:
            at(40,'function crown:fx/ring9',43); at(44,'function crown:boss/%s/fire'%b); w('boss/%s/fire'%b,['particle minecraft:flame ~ ~0.6 ~ 5 0.2 5 0.08 240 force','playsound minecraft:item.firecharge.use hostile @a[distance=..40] ~ ~ ~ 1 0.6','execute as @a[distance=4..9.5,gamemode=!creative,gamemode=!spectator] run damage @s %d minecraft:lava'%sd])
        if 'adds' in sk:
            at(28,'function crown:boss/%s/adds'%b); w('boss/%s/adds'%b,['execute store result score #n crown.t if entity @e[tag=crown.add.%s,distance=..60]'%b]+['execute if score #n crown.t matches ..%d positioned ~%d ~ ~%d if block ~ ~ ~ #crown:open if block ~ ~1 ~ #crown:open run function crown:mob/%s'%(4-k,dx,dz,add) for k,(dx,dz) in enumerate(((4,0),(-4,0),(0,4)))]+['tag @e[tag=crown.new,distance=..8] add crown.add.%s'%b,'tag @e[tag=crown.new] remove crown.new'])
        half='execute if entity @s[tag=!crown.p2] store result score #hp crown.t run data get entity @s Health'; ai+=[half,'execute if entity @s[tag=!crown.p2] if score #hp crown.t matches ..%d run function crown:boss/%s/phase2'%(hp//2,b)]
        w('boss/%s/phase2'%b,['tag @s add crown.p2','effect give @s minecraft:speed infinite 0 true','effect give @s minecraft:strength infinite 0 true','bossbar set crown:%s color purple'%b,'title @a[distance=..40] times 5 40 10','title @a[distance=..40] subtitle '+js({'text':{'nameless':'「把名字，還給我們！」'}.get(b,'牠的動作變快了。'),'color':'red'}),'title @a[distance=..40] title '+js({'text':'','color':'red'}),'playsound minecraft:entity.ender_dragon.growl hostile @a[distance=..40] ~ ~ ~ 0.8 0.8'])
        if 'phase' in sk: ai+=['execute if entity @s[tag=crown.p2,tag=!crown.p3] store result score #hp crown.t run data get entity @s Health','execute if entity @s[tag=crown.p2,tag=!crown.p3] if score #hp crown.t matches ..%d run function crown:boss/%s/phase3'%(hp//5,b)]; w('boss/%s/phase3'%b,['tag @s add crown.p3','effect give @a[distance=..40] minecraft:darkness 8 0 true','title @a[distance=..40] subtitle '+js({'text':'「……我們，叫什麼名字？」','color':'white'}),'title @a[distance=..40] title '+js({'text':''}),'playsound minecraft:entity.warden.heartbeat hostile @a[distance=..40] ~ ~ ~ 2 0.6'])
        ai.append('execute if score @s crown.t matches 48.. run scoreboard players set @s crown.t 0'); w('boss/%s/ai'%b,ai)
        clean=['kill @e[tag=crown.add.%s]'%b,'kill @e[type=minecraft:marker,tag=crown.mark.%s]'%b,'bossbar set crown:%s players'%b,'bossbar set crown:%s visible false'%b,'bossbar set crown:%s color red'%b]
        w('boss/%s/reset'%b,clean+['tag @s remove crown.boss.%s'%b,'kill @s']); w('boss/%s/win'%b,['advancement revoke @s only crown:boss/%s'%b,'scoreboard players set #cd.%s crown.t 120'%b]+clean+['execute in minecraft:overworld positioned %s as @a[distance=..60,scores={crown.q=%d}] run function crown:quest/%d/done'%(xyz(p),i,i)])
        A['boss/'+b]={'criteria':{'k':{'trigger':'minecraft:player_killed_entity','conditions':{'entity':{'nbt':'{Tags:["crown.boss.%s"]}'%b}}}},'rewards':{'function':'crown:boss/%s/win'%b}}
    for k,l in F.items(): os.makedirs(os.path.dirname(fn+k),exist_ok=True); open(fn+k+'.mcfunction','w',encoding='utf-8',newline='\n').write('\n'.join(l)+'\n')
    for k,o in A.items(): os.makedirs(os.path.dirname(adv+k),exist_ok=True); json.dump(o,open(adv+k+'.json','w',encoding='utf-8'),ensure_ascii=False,indent=1)
    for p_,o in(('data/minecraft/tags/function/load.json',{'values':['crown:load']}),('data/crown/predicate/sneaking.json',{'condition':'minecraft:entity_properties','entity':'this','predicate':{'flags':{'is_sneaking':True}}}),('data/crown/tags/block/open.json',{'values':['minecraft:air','minecraft:cave_air','minecraft:light','minecraft:cobweb','minecraft:short_grass','minecraft:fern']})): os.makedirs(os.path.dirname(root+p_),exist_ok=True); json.dump(o,open(root+p_,'w'),indent=1)
    return F
def main(out):
    d=pickle.load(open(WORK+'/final.pkl','rb')); shutil.rmtree(out,ignore_errors=True); os.makedirs(out)
    F=build(d['pts'],d['mob'],48,out+'/'); 
    for v,name in((57,'v57'),(71,'v71')): build(d['pts'],d['mob'],v,f'{out}/{name}/')
    desc='《碎冠紀元》主線任務（可選）'
    json.dump({'pack':{'pack_format':48,'supported_formats':{'min_inclusive':48,'max_inclusive':999},'min_format':48,'max_format':999,'description':desc},'overlays':{'entries':[{'formats':{'min_inclusive':57,'max_inclusive':70},'min_format':57,'max_format':70,'directory':'v57'},{'formats':{'min_inclusive':71,'max_inclusive':999},'min_format':71,'max_format':999,'directory':'v71'}]}},open(out+'/pack.mcmeta','w',encoding='utf-8'),ensure_ascii=False,indent=1)
    return F
if __name__=='__main__':
    F=main(OUT+'/crown_quests'); print(len(F),'functions',sum(len(l) for l in F.values()),'commands')

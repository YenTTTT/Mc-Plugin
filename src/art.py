# -*- coding: utf-8 -*-
import sys,os,pickle
from shot import shot; from PIL import Image, ImageDraw, ImageFont; import numpy as np, terrain as T
from mc import WORK, OUT, DATA
P=pickle.load(open(WORK+'/final.pkl','rb'))['pts']; M=pickle.load(open(WORK+'/meta.pkl','rb'))
FONTS=[('/usr/share/fonts/opentype/noto/NotoSansCJK-Black.ttc',3),('C:/Windows/Fonts/msjhbd.ttc',0),('/System/Library/Fonts/PingFang.ttc',0),('/System/Library/Fonts/STHeiti Medium.ttc',0)]
fnt=next(f for f in FONTS if os.path.exists(f[0])); F=lambda s,b=None:ImageFont.truetype(fnt[0],s,index=fnt[1])
shot(WORK+'/top.png',(0,1000,.4),(0,0,0),60,(1536,1536),0,0,1536); im=Image.open(WORK+'/top.png').convert('RGB'); im.resize((64,64),Image.LANCZOS).save(DATA+'/icon.png')
im=im.resize((2048,2048),Image.LANCZOS); k=2048/1536; dr=ImageDraw.Draw(im); X=lambda x,z:((x+768)*k,(z+768)*k)
for kind,q,_ in M['segs']:
    if kind!='main': continue
    pts=[X(*p) for p in q[::4]]+[X(*q[-1])]; dr.line(pts,fill=(60,30,10),width=15,joint='curve')
for kind,q,_ in M['segs']:
    if kind!='main': continue
    pts=[X(*p) for p in q[::4]]+[X(*q[-1])]; dr.line(pts,fill=(255,226,110),width=8,joint='curve')
a,b=X(0,150),X(0,20); dr.line([a,b],fill=(60,30,10),width=15); dr.line([a,b],fill=(255,226,110),width=8)
L=[('拾星村',495,405,'s',0,1),('老磨坊',448,292,'d',-1,0),('暖爐丘',560,185,'v',0,1),('王盾城',520,-35,'v',0,-1),('旅人驛站',500,-168,'v',1,0),('銀葉林',470,-290,'v',0,-1),('枯王樹',318,-165,'d',-1,0),('曦光天庭',290,-478,'v',0,-1),('霜鏡橋',101,-314,'b',0,1),('鐵砧堡',-20,-510,'v',0,-1),('沉鐘礦坑',-165,-395,'d',0,1),('靜石原',-325,-480,'v',0,-1),('月蝕幽林',-500,-290,'v',0,-1),('長眠沼',-560,-25,'v',0,-1),('長眠王陵',-432,-12,'d',0,1),('灰燼渡口',-325,62,'b',0,1),('群嘯叢林',-485,255,'v',0,1),('血岩寨',-290,455,'v',0,1),('燼鱗火山',-40,540,'v',0,1),('龍骨鍛場',15,345,'d',-1,0),('焦獄裂谷',285,465,'v',0,1),('斷盟平原',168,262,'b',-1,0),('冠都・無名城',0,0,'f',0,-1)]
C={'s':(70,190,90),'v':(48,108,214),'d':(30,30,38),'b':(222,140,24),'f':(176,36,60)}
for i,(n,x,z,t,dx,dz) in enumerate(L,1):
    cx,cy=X(x,z); r=30; dr.ellipse([cx-r,cy-r,cx+r,cy+r],fill=C[t],outline=(255,255,255),width=5); dr.text((cx,cy-2),str(i),font=F(34),fill=(255,255,255),anchor='mm')
    f=F(44); w=dr.textlength(n,font=f); tx,ty=cx+dx*(r+14+w/2),cy+dz*(r+32); dr.text((tx,ty-3),n,font=f,fill=(255,255,255),anchor='mm',stroke_width=7,stroke_fill=(22,24,30))
cx,cy=X(*T.CHICK); dr.text((cx-10,cy+46),'？',font=F(52),fill=(255,226,110),anchor='mm',stroke_width=6,stroke_fill=(22,24,30))
W=2048; leg=Image.new('RGB',(W,120),(24,28,36)); d2=ImageDraw.Draw(leg); x=50
for c,n in(('s','起點'),('v','村莊・城堡'),('d','野外副本'),('b','戰場'),('f','最終首領')):
    d2.ellipse([x,40,x+40,80],fill=C[c],outline=(255,255,255),width=4); d2.text((x+54,58),n,font=F(42,'Bold'),fill=(240,240,240),anchor='lm'); x+=54+d2.textlength(n,font=F(42,'Bold'))+62
d2.line([x,60,x+70,60],fill=(255,226,110),width=10); d2.text((x+86,58),'主線路線',font=F(42,'Bold'),fill=(240,240,240),anchor='lm')
out=Image.new('RGB',(W,2048+120)); out.paste(im,(0,0)); out.paste(leg,(0,2048)); out.save(OUT+'/crown-era-map.jpg',quality=90); print(out.size)
V=[('拾星村（出生點）',(495,122,484),(495,74,398),62,110),('王盾城',(520,76,24),(520,78,-40),80,90),('枯王樹・樹心',(320,50,-147),(326,54,-125),95,60),('曦光天庭',(330,150,-375),(285,115,-490),72,120),('鐵砧堡',(-20,114,-458),(-20,122,-541),78,110),('月蝕幽林',(-470,112,-240),(-505,80,-295),75,100),('血岩鬥技場',(-294,90,470),(-294,80,492),85,70),('燼鱗火山',(-84,122,498),(-28,92,548),78,150),('龍骨鍛場',(60,110,400),(12,84,345),75,100),('焦獄裂谷',(230,135,410),(287,95,467),72,110),('無名城',(0,6,64),(0,-20,-40),80,95),('無名王的王座大廳',(0,-29,-28),(0,-22,-60),92,60)]
S=(960,600); sh=Image.new('RGB',(S[0]*2+20,(S[1]+20)*6-20),(24,28,36))
for i,(n,c,l,f,R) in enumerate(V):
    shot(WORK+'/v.png',c,l,f,S,1,0,0,R); t=Image.open(WORK+'/v.png').convert('RGB'); ImageDraw.Draw(t).text((24,S[1]-30),n,font=F(44),fill=(255,255,255),anchor='ls',stroke_width=6,stroke_fill=(20,22,28)); sh.paste(t,((i%2)*(S[0]+20),(i//2)*(S[1]+20)))
sh.save(OUT+'/crown-era-preview.jpg',quality=88); print(sh.size)

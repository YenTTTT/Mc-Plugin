"""Render a picture from the block data (needs: npm install, python make.py tools)."""
import subprocess, os
from PIL import Image
from mc import WORK
from ctools import exe
def shot(out,cam,look,fov=70,size=(960,600),light=1,night=0,ortho=0,R=110,world='world.bin'):
    ppm=WORK+'/shot.ppm'
    subprocess.run([exe('render'),WORK+'/'+world,WORK+'/rtab.bin',WORK+'/tint.bin',ppm,str(size[0]),str(size[1]),*map(str,cam),*map(str,look),str(fov),str(light),str(night),str(ortho),str(R)],check=True); Image.open(ppm).save(out)
def raw(A,path='world.bin'): A.tofile(WORK+'/'+path)

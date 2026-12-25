"""碎冠紀元 建置腳本。用法: python make.py <指令>

  setup   安裝 Python 套件
  all     地形 -> 建築 -> 資料包 -> YAML -> 檢查 -> 世界存檔 zip
  build   只重跑建築之後的步驟（沒改 terrain.py / trees.py / base.py 時用這個，比較快）
  quests  只改了 story.py 或 pack.py 時用：重做資料包、YAML 並重新打包
  check   走路可達性、任務流程、指令語法檢查
  shot X Y Z  LX LY LZ [視角]   從座標 X Y Z 看向 LX LY LZ，輸出 out/shot.png（需先 npm install）
  art     重畫路線圖與預覽圖（需先 npm install）
"""
import os, shutil, subprocess, sys, zipfile
ROOT=os.path.dirname(os.path.abspath(__file__)); SRC=os.path.join(ROOT,'src'); OUT=os.path.join(ROOT,'out'); WORK=os.path.join(ROOT,'work')
def run(*a): print('>',*a,flush=True); subprocess.run([sys.executable,'-X','utf8',os.path.join(SRC,a[0]),*a[1:]],cwd=SRC,check=True)
def package():
    w=os.path.join(OUT,'crown_era'); d=os.path.join(w,'datapacks','crown_quests'); shutil.rmtree(d,ignore_errors=True); shutil.copytree(os.path.join(OUT,'crown_quests'),d); shutil.copy(os.path.join(ROOT,'data','icon.png'),w)
    z=os.path.join(OUT,'crown-era-world-1.21.zip')
    with zipfile.ZipFile(z,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as f:
        f.write(os.path.join(ROOT,'data','README.txt'),'README.txt')
        for b,_,n in os.walk(w):
            for x in n: p=os.path.join(b,x); f.write(p,os.path.relpath(p,OUT))
    print('完成:',z,round(os.path.getsize(z)/1e6,1),'MB')
def check():
    for s in('reachtab.py','check.py','sim.py','validate.py'): run(s)
def renderer():
    if not os.path.exists(os.path.join(WORK,'rtab.bin')):
        if not os.path.isdir(os.path.join(ROOT,'node_modules','minecraft-assets')): sys.exit('先執行: npm install')
        run('rtab.py')
def world(): run('reachtab.py'); run('build.py'); run('pack.py'); run('yamlout.py'); run('export.py'); package()
c=sys.argv[1] if len(sys.argv)>1 else ''
if c=='setup': subprocess.run([sys.executable,'-m','pip','install','-r',os.path.join(ROOT,'requirements.txt')],check=True)
elif c=='all': run('base.py'); world(); check()
elif c=='build': world(); check()
elif c=='quests': run('pack.py'); run('yamlout.py'); run('sim.py'); run('validate.py'); package()
elif c=='check': check()
elif c=='art': renderer(); run('art.py')
elif c=='shot':
    renderer(); v=[float(x) for x in sys.argv[2:]]; sys.path.insert(0,SRC); from shot import shot; o=os.path.join(OUT,'shot.png'); shot(o,v[:3],v[3:6],v[6] if len(v)>6 else 75); print(o)
else: print(__doc__)

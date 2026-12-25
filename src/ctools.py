"""Compile and locate the two C helpers (reach = walking test, render = picture renderer)."""
import os, shutil, subprocess, sys
from mc import HERE, WORK
EXT='.exe' if os.name=='nt' else ''
def exe(n):
    p=WORK+'/'+n+EXT
    if not os.path.exists(p): build(n)
    return p
def build(n):
    out=WORK+'/'+n+EXT; cc=[[c] for c in('gcc','clang','cc') if shutil.which(c)]
    try: import ziglang; cc.append([sys.executable,'-m','ziglang','cc'])
    except ImportError: pass
    for c in cc:
        for omp in(['-fopenmp'],[]):
            r=subprocess.run([*c,'-O3','-ffast-math' if n=='render' else '-O3',*omp,'-o',out,HERE+'/'+n+'.c','-lm'],capture_output=True,text=True)
            if r.returncode==0: print('compiled',n,'with',' '.join(c[-2:]),*omp); return
    raise SystemExit('No C compiler found. Run: pip install ziglang')

import glob,sys
from mc import OUT
from mecha import Mecha, DiagnosticError
mc=Mecha(version='1.21'); bad=0; n=0
root=sys.argv[1] if len(sys.argv)>1 else OUT+'/crown_quests'
for f in sorted(glob.glob(root+'/data/crown/function/**/*.mcfunction',recursive=True)):
    for i,l in enumerate(open(f,encoding='utf-8').read().split('\n'),1):
        if not l.strip(): continue
        n+=1
        try: mc.parse(l)
        except Exception as e:
            bad+=1
            if bad<=14: print(f.split('function/')[1],i,l[:200]); print('   ',str(e)[:260].replace('\n',' '))
print('commands',n,'errors',bad); sys.exit(1 if bad else 0)

# Turns Mutopia LilyPond files into MIDI. Usage: python3 convert_mutopia.py <mutopia checkout> <midi dir> < list-of-ly-paths
import sys,re,subprocess,os,shutil,glob
from concurrent.futures import ThreadPoolExecutor
R,O=(os.path.abspath(a)+'/' for a in sys.argv[1:3])
def go(p):
    d=O+p[4:-3].replace('/','__'); 
    if glob.glob(d+'/*.mid*'):return p,'ok'
    for unfold in(1,0):
        shutil.rmtree(d,ignore_errors=True);shutil.copytree(R+os.path.dirname(p),d+'/src')
        f=d+'/src/'+os.path.basename(p)
        subprocess.run(['convert-ly','-e',f],capture_output=True,cwd=d+'/src',timeout=60)
        s=open(f,encoding='utf8',errors='replace').read()
        s=re.sub(r'\\applyMusic\s*#(\(lambda[^\n]*|unfold-repeats)',lambda m:'\\unfoldRepeats',s);open(f,'w',encoding='utf8').write(s)
        if unfold:
            s=re.sub(r'(\\score\s*\{)(?=\s*(?:%[^\n]*\n\s*)*(?:<<|\{|\\new|\\context|\\relative|\\simultaneous))',r'\1 \\unfoldRepeats ',s)
            open(f,'w',encoding='utf8').write(s)
        try: subprocess.run(['lilypond','-dsafe=#f','-dno-print-pages','-o',d+'/out',f],capture_output=True,cwd=d+'/src',timeout=100)
        except subprocess.TimeoutExpired: continue
        m=glob.glob(d+'/*.mid*')
        if m:return p,'ok%d n=%d'%(unfold,len(m))
    return p,'FAIL'
ps=sys.stdin.read().split()
with ThreadPoolExecutor(os.cpu_count()) as ex:
    for p,r in ex.map(go,ps):print(r,p,flush=True)

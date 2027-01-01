"""Draws every exercise and saves it for the app: python export.py [output folder]

ic_ex_<name>.webp is the round list picture, art_ex_<name>.webp the full numbered drawing,
ic_muscle_<name>.webp a close-up of a muscle group.
"""
import sys,re,os,importlib; from concurrent.futures import ProcessPoolExecutor
from kit import *; import numpy as np
RES=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../app/src/main/res/drawable-nodpi')
OUT=sys.argv[1] if len(sys.argv)>1 else RES
def key(n): return re.sub('_+','_',re.sub('[^a-z0-9]','_',n.lower())).strip('_')
def crop(im,ty,cx,cy,sp):
    c=COL[ty]; N=576; z=N/sp; o=Image.new('RGB',(N,N),mix(c,'#FFFFFF',.58)); ImageDraw.Draw(o).rectangle([0,min(N,int((G-5-cy+sp/2)*z)),N,N],fill=mix(c,'#FFFFFF',.12)); p,a,_=cut(im); sz=(int(W*z),int(H*z))
    o.paste(Image.composite(p,Image.new('RGB',p.size,INK),a).resize(sz,Image.LANCZOS),(int((sp/2-cx)*z),int((sp/2-cy)*z)),a.resize(sz,Image.LANCZOS)); return o.resize((288,288),Image.LANCZOS)
def icon(im,ty,n,given):
    _,_,b=cut(im); w,h=b[2]-b[0],b[3]-b[1]; cx,cy,sp=autofoc(im)
    sp=max(w*1.02,h*1.07,90)
    if h/w>1.35 and ty in('pu','pl') and 'Deadlift' not in n and n!='T-Bar Row':
        sp=max(h*.78,w*1.0,90); cy=b[1]+sp*.5-h*.045
    ov={'Lat Pulldown':(92,G-84,158),'Close-Grip Lat Pulldown':(92,G-84,158),'Tricep Pushdown (Cable)':(112,G-112,172),'Cable Bicep Curl':(112,G-112,172),'Face Pulls':(114,G-118,172),'T-Bar Row':(146,G-76,172)}
    if n in ov: cx,cy,sp=ov[n]
    return crop(im,ty,cx,cy,sp)
def run(mod):
    R=[]
    for e in importlib.import_module(mod).E:
        n,p,ty=e[:3]; k=key(n); ic=p[e[4] if len(e)>4 else (0 if n in('Skater Jumps','Step-ups') else 1 if n=='Burpees' else -1)]
        icon(ic,ty,n,None).save(f'{OUT}/ic_ex_{k}.webp',quality=90,method=6); scene(960,630,ty,p).save(f'{OUT}/art_ex_{k}.webp',quality=88,method=6); R.append((n,len(p)))
    return R
if __name__=='__main__':
    with ProcessPoolExecutor(3) as ex: R=sum(ex.map(run,['early','more','push','pull','legs','cardio']),[])
    from muscles import MUSCLES
    for k,v in MUSCLES.items(): crop(*v).save(f'{OUT}/ic_muscle_{k}.webp',quality=90,method=6)
    print(len(R),'exercises and',len(MUSCLES),'muscle groups drawn to',OUT)

from figure import *
FR='#8B789A'; FRD='#6F5C80'; PAD='#4A3160'; CAB='#3A2748'; WT='#2D1A3A'
def line(c,a,b,w,col):
    c.d.line([(a[0]*SS,a[1]*SS),(b[0]*SS,b[1]*SS)],fill=col,width=int(w*SS))
    for p in (a,b): c.dot(p,w/2,col)
def box(c,x0,y0,x1,y1,col,r=2): c.d.rounded_rectangle([x0*SS,y0*SS,x1*SS,y1*SS],int(r*SS),fill=col)
# ---- lat pulldown
hl=(80,G-49); fl_=(123,an); PX=84; TY_=G-196
def lat(stack):
    def f(c):
        box(c,140,G-4,186,G,FRD); line(c,(146,TY_),(146,G-4),5,FR); line(c,(180,TY_),(180,G-4),5,FR); line(c,(PX-4,TY_),(182,TY_),6,FR)
        line(c,(163,TY_+4),(163,G-60-stack),1.3,CAB)
        for k in range(8): box(c,151,G-12-k*7,175,G-6-k*7,'#B9A8C4' if k<4 else WT,1) if k<4 else box(c,151,G-12-k*7-stack,175,G-6-k*7-stack,WT,1)
        line(c,(80,G-36),(80,G-3),6,FR); box(c,64,G-4,98,G,FRD); box(c,60,G-38,102,G-31,PAD,3)
        line(c,(112,G-67),(146,G-67),4,FR)
        c.dot((PX,TY_+5),7,WT,RIM,1.2)
    return f
def lmid(hand):
    def f(c):
        line(c,(PX,TY_+10),(hand[0]+3,hand[1]-2),1.3,CAB); line(c,(hand[0]-9,hand[1]+4),(hand[0]-4,hand[1]+1.4),3.2,WT); line(c,(hand[0]-4,hand[1]+1.4),(hand[0]+12,hand[1]-4),3.2,WT); line(c,(hand[0]+12,hand[1]-4),(hand[0]+17,hand[1]-2.6),3.2,WT)
    return f
def lpad(c): c.dot((112,G-67),7.5,PAD,RIM,1)
def lp(ta,hand,elbow,st): return side(hl,ta,fl_,hand,1,-1,'lats',ha=ta*.5,elbow=elbow,pre=lat(st),mid=lmid(hand),post=lpad)
s1=d8(hl,-5,T-3); lh1=(PX,s1[1]-59); t2=-17; s2=d8(hl,t2,T-3); lh2=d8(d8(hl,t2,T*.86),t2+90,15); L1=lp(-5,lh1,None,0); L2=lp(t2,lh2,(lh2[0]-7,lh2[1]+25),26)

P=d8
def bn(hip,ta,seat=True):
    "bench whose back pad follows the torso"
    u=d8((0,0),ta,1); n=d8((0,0),ta-90,1); off=lambda t,o:(hip[0]+u[0]*t+n[0]*o,hip[1]+u[1]*t+n[1]*o)
    def f(c):
        a,b=off(-2 if ta>272 else -14,16.5),off(80,16.5); m=off(56,18); y=G-3
        line(c,m,(m[0]+(6 if ta>272 else 0),y),5,FR)
        if ta>272: line(c,(hip[0]+4,hip[1]+18),(hip[0]+4,y),5,FR); line(c,(hip[0]-4,hip[1]+17.5),(hip[0]+19,hip[1]+17.5),8,PAD)
        else: q=off(-6,18); line(c,q,(q[0],y),5,FR)
        line(c,(m[0]-8,y),(hip[0]+14,y),5,FRD); line(c,a,b,8,PAD)
    return f
def stack(st,x=140,py=None,hand=None,px=136):
    "weight stack on the right with a pulley at height py"
    def pre(c):
        box(c,x,G-4,x+46,G,FRD); line(c,(x+6,G-188),(x+6,G-4),5,FR); line(c,(x+40,G-188),(x+40,G-4),5,FR); line(c,(x+4,G-188),(x+42,G-188),6,FR)
        for k in range(8): u=0 if k<4 else st; box(c,x+11,G-12-k*7-u,x+35,G-6-k*7-u,'#B9A8C4' if k<4 else WT,1)
        line(c,(x+23,G-184),(x+23,G-61-st),1.3,CAB); c.dot((px,G-py),6.5,WT,RIM,1.2)
    return pre
def autofoc(im):
    _,_,b=cut(im); w,h=b[2]-b[0],b[3]-b[1]; return ((b[0]+b[2])/2,(b[1]+b[3])/2,max(w*1.02,h*1.1,90))
def thumb(im,ty,foc):
    c=COL[ty]; x,y,sp=foc; n=336; z=n/sp; o=Image.new('RGB',(n,n),mix(c,'#FFFFFF',.58)); ImageDraw.Draw(o).rectangle([0,min(n,int((G-5-y+sp/2)*z)),n,n],fill=mix(c,'#FFFFFF',.12)); p,a,_=cut(im); sz=(int(W*z),int(H*z))
    o.paste(Image.composite(p,Image.new('RGB',p.size,INK),a).resize(sz,Image.LANCZOS),(int((sp/2-x)*z),int((sp/2-y)*z)),a.resize(sz,Image.LANCZOS)); return o.resize((84,84),Image.LANCZOS)
def sheet(E,out_,cols=3):
    "E: (name, poses, type[, focus[, index of icon pose]])"
    f=ImageFont.truetype('arialbd.ttf',28); pw,ph,M=640,420,26; PH=ph+104; rows=-(-len(E)//cols); out=Image.new('RGB',(cols*(pw+M)+M,rows*(PH+M)+M),'#FFFFFF'); d=ImageDraw.Draw(out); m=Image.new('L',(336,336),0); ImageDraw.Draw(m).ellipse([0,0,335,335],fill=255); m=m.resize((84,84),Image.LANCZOS)
    for i,e in enumerate(E):
        n,p,ty=e[:3]; ic=p[e[4] if len(e)>4 else -1]; foc=(e[3] if len(e)>3 else None) or autofoc(ic)
        X,Y=M+i%cols*(pw+M),M+i//cols*(PH+M); t=scene(pw,ph,ty,p); out.paste(t,(X,Y),rnd(t,24)); out.paste(thumb(ic,ty,foc),(X+2,Y+ph+12),m); d.text((X+100,Y+ph+38),n,font=f,fill=INK)
    out.save(out_)
ang=lambda a,b,c: round(math.degrees(abs((math.atan2(a[1]-b[1],a[0]-b[0])-math.atan2(c[1]-b[1],c[0]-b[0])+math.pi)%(2*math.pi)-math.pi)))

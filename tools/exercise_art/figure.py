import math,sys
from PIL import Image,ImageDraw,ImageFont,ImageFilter
SS=6; W=230; H=250; G=232
BG='#00FF00'; SKIN='#9A5336'; SKSH='#7C3F2B'; FSK='#6A3528'; TOP='#FFF7EE'; TOPS='#E6D5DC'; SHO='#2D1A3A'; SHOS='#22122D'; FSHO='#1E1028'
SHOE='#FFF7EE'; FSHOE='#CDB9C6'; HAIR='#2D1A3A'; HOT='#FF4A36'; HOTL='#FF8A66'; IRON='#2D1A3A'; RIM='#5A3D6E'; STEEL='#FFF7EE'; FLOOR=BG
FAT=1.13
T,TH,SH,UA,FA=52,45,44,32,28
def d8(p,a,l): a=math.radians(a); return (p[0]+l*math.sin(a),p[1]-l*math.cos(a))
def ik(a,b,l1,l2,s):
    dx,dy=b[0]-a[0],b[1]-a[1]; D=max(1,min(math.hypot(dx,dy),l1+l2-.02)); t=math.atan2(dy,dx)
    c=math.acos(max(-1,min(1,(l1*l1+D*D-l2*l2)/(2*l1*D)))); return (a[0]+l1*math.cos(t+s*c),a[1]+l1*math.sin(t+s*c))
def cr(P,n=10,closed=True):
    R=[];m=len(P)
    for i in range(m if closed else m-1):
        g=(lambda k:P[k%m]) if closed else (lambda k:P[max(0,min(m-1,k))])
        a,b,c,d=g(i-1),g(i),g(i+1),g(i+2)
        for j in range(n):
            t=j/n; R.append(tuple(.5*(2*b[q]+(c[q]-a[q])*t+(2*a[q]-5*b[q]+4*c[q]-d[q])*t*t+(3*b[q]-a[q]-3*c[q]+d[q])*t**3) for q in range(2)))
    if not closed: R.append(P[-1])
    return R
# limb profiles: (t, front width, back width)
P_TH=[(-.06,8,10),(.1,10,11.5),(.35,10.5,9.5),(.7,8.2,7),(.93,6.6,5.8),(1.06,5,4.5)]
P_SH=[(-.07,5.2,4.5),(.06,6.2,5.8),(.3,5,8.2),(.6,4.1,5.6),(.88,3.4,3.6),(1.03,3.6,3.8)]
P_UA=[(-.25,.6,.6),(-.21,4,4),(-.12,6.6,6.6),(.03,7.6,7.6),(.28,6.6,6.6),(.55,6.2,6),(.85,4.6,4.8),(1.06,4,4.2)]
P_FA=[(-.1,3.8,3.8),(.08,5,4.8),(.3,5.2,4.8),(.65,3.9,3.6),(.95,2.8,2.8),(1.03,2.6,2.6)]
P_TO=[(-.2,2,3),(-.15,6,8),(.0,8.8,10.8),(.22,8.6,7.8),(.42,9,7.6),(.72,11.8,10),(.92,10,10),(1.07,5.5,6.5)]
class C:
    def __init__(s,fl=(14,W-14)):
        s.im=Image.new('RGB',(W*SS,H*SS),BG); s.d=ImageDraw.Draw(s.im); s.poly([(fl[0],G),(fl[1],G),(fl[1],G+1.6),(fl[0],G+1.6)],FLOOR)
    def poly(s,P,c,edge=0):
        Q=[(x*SS,y*SS) for x,y in P]
        if edge: s.d.line(Q+Q[:2],fill=BG,width=int(edge*2*SS),joint='curve')
        s.d.polygon(Q,fill=c)
    def dot(s,p,r,c,o=None,w=0): s.d.ellipse([(p[0]-r)*SS,(p[1]-r)*SS,(p[0]+r)*SS,(p[1]+r)*SS],fill=c,outline=o,width=int(w*SS))
    def shape(s,a,b,pr,flip=1,t0=None,t1=None,f=1,k=1,off=0):
        L=math.hypot(b[0]-a[0],b[1]-a[1]); u=((b[0]-a[0])/L,(b[1]-a[1])/L); n=(u[1]*flip,-u[0]*flip)
        fine=cr([(t,x*FAT) for t,x,_ in pr],8,False),cr([(t,y*FAT) for t,_,y in pr],8,False)
        A=[(t,x*f) for t,x in fine[0]];B=[(t,-y*k) for t,y in fine[1]]
        if t0 is not None: A=[q for q in A if t0<=q[0]<=t1];B=[q for q in B if t0<=q[0]<=t1]
        pt=lambda t,w:(a[0]+u[0]*L*t+n[0]*w,a[1]+u[1]*L*t+n[1]*w)
        return [pt(*q) for q in A]+[pt(*q) for q in reversed(B)]
    def limb(s,a,b,pr,c,sh=None,flip=1,edge=0):
        s.poly(s.shape(a,b,pr,flip),c,edge)
        if sh: s.poly(s.shape(a,b,pr,flip,f=-.35),sh)
    def patch(s,a,b,pts,c=HOT,flip=1,hl=True):
        "pts: (t, offset toward front)"
        L=math.hypot(b[0]-a[0],b[1]-a[1]); u=((b[0]-a[0])/L,(b[1]-a[1])/L); n=(u[1]*flip,-u[0]*flip)
        m=lambda P:[(a[0]+u[0]*L*t+n[0]*w,a[1]+u[1]*L*t+n[1]*w) for t,w in P]
        def clip(P,c):
            from PIL import ImageChops
            mk=Image.new('L',s.im.size,0); ImageDraw.Draw(mk).polygon([(x*SS,y*SS) for x,y in P],fill=255)
            df=ImageChops.difference(s.im,Image.new('RGB',s.im.size,BG)).convert('L').point(lambda v:255 if v>14 else 0)
            s.im.paste(c,(0,0),ImageChops.multiply(mk,df))
        clip(cr(m(pts)),c)
        if hl:
            ct=sum(p[0] for p in pts)/len(pts);cw=sum(p[1] for p in pts)/len(pts)
            clip(cr(m([(ct+(t-ct)*.5,cw+(w-cw)*.42+.5) for t,w in pts])),HOTL)
    def head(s,sh,na,ha,ctr=None):
        h=ctr or d8(d8(sh,na,13),ha,12); base=d8(h,ha,-5); b2=d8(base,ha+90,-2.5)
        s.poly(s.shape(sh,b2,[(-.1,6,6.5),(.4,4.8,5.4),(1,4.8,5)],-1),SKSH)
        a=math.radians(ha);R=lambda P:[(h[0]+.92*(x*math.cos(a)-y*math.sin(a)),h[1]+.92*(x*math.sin(a)+y*math.cos(a))) for x,y in P]
        s.poly(cr(R([(0,-12),(6,-10.5),(8.6,-6),(8.8,-2.2),(11,1.8),(9,3.4),(9.2,6),(8,10),(4.5,11),(-1,7.5),(-6,6.5),(-9.6,1),(-9.6,-5),(-6,-10.5)])),SKIN)
        s.poly(cr(R([(1,-13.2),(7,-11.4),(9.2,-7),(5,-6.6),(1.5,-5),(.5,-.5),(-1.5,1),(-3.5,5.5),(-7,6.6),(-10.6,1),(-10.6,-5.5),(-6.5,-11.6)])),HAIR)
        s.poly(cr(R([(-1.8,-1),(.6,-1.4),(.8,1.6),(-.8,3.2),(-2.2,1.6)])),SKSH)
    def shoe(s,an,a,c):
        r=math.radians(a-90);R=lambda P:[(an[0]+x*math.cos(r)-y*math.sin(r),an[1]+x*math.sin(r)+y*math.cos(r)) for x,y in P]
        s.poly(cr(R([(-4.6,-3.5),(3.6,-4),(7,0),(14,2.2),(17,5),(16,7),(5,7),(-5.5,7),(-6.6,3.5)])),c)
    def fist(s,p,c): s.poly(cr([(p[0]+x,p[1]+y) for x,y in ((-4.4,-3.6),(0,-4.8),(4.4,-3.4),(5,1),(3,4.6),(-2.6,4.6),(-5,1))]),c,.5)
    def plate(s,p,r=21): s.dot(p,r,IRON,RIM,1.5); s.dot(p,r*.62,IRON,'#55637F',1); s.dot(p,4.5,STEEL); 
def hbell(c,p,a=90,r=7.6):
    u=d8((0,0),a,1); v=(-u[1],u[0]); q=lambda x,y:((p[0]+u[0]*x+v[0]*y)*SS,(p[1]+u[1]*x+v[1]*y)*SS)
    c.d.polygon([q(-10,-1.7),q(10,-1.7),q(10,1.7),q(-10,1.7)],fill='#8B789A')
    for s_ in (1,-1):
        for x0,x1,h in ((6,11,r),(11,14,r*.72)): c.d.polygon([q(s_*x0,-h),q(s_*x1,-h),q(s_*x1,h),q(s_*x0,h)],fill=IRON,outline=RIM)
def side(hip,ta,foot,hand,elb,ks=-1,hot='',plate=None,ha=None,na=None,toe=90,elbow=None,hctr=None,fl=(14,W-14),open_=False,ghost=0,ftoe=None,arm_under=False,pre=None,mid=None,post=None,knee=None,far=None,db=False,dba=90,pr=17,top=None):
    c=C(fl);
    if pre: pre(c)
    sh=d8(hip,ta,T); sj=d8(sh,ta,-3); k=knee or ik(hip,foot,TH,SH,ks); e=elbow or ik(sj,hand,UA,FA,elb); o=lambda p:(p[0]+4.5,p[1]-1.5)
    ha=ta if ha is None else ha; na=(ta+ha)/2 if na is None else na
    fr=far or {}; h2=o(fr.get('hand',hand)); e2=o(fr['elbow'] if 'elbow' in fr else (ik(sj,fr['hand'],UA,FA,elb) if 'hand' in fr else e)); f2=o(fr.get('foot',foot)); k2=o(fr['knee'] if 'knee' in fr else (ik(hip,fr['foot'],TH,SH,ks) if 'foot' in fr else k)); hp2=o(hip)
    def bell(p):
        if db=='long': hbell(c,p,dba); return
        c.dot(p,8.8,IRON,RIM,1.3); c.dot(p,2.7,STEEL)
    c.limb(o(sj),e2,P_UA,FSK);c.limb(e2,h2,P_FA,FSK);c.dot(e2,5,FSK)
    fdb=db and not fr.get('nodb')
    if fdb and db=='long': bell(h2)
    if open_ and 'hand' not in fr: c.limb(h2,d8(h2,open_,10),[(0,2.8,2.8),(.4,3,3),(1,1.2,1.2)],FSK)
    else: c.fist(h2,FSK)
    if fdb and db!='long': bell((h2[0],h2[1]+1))
    c.limb(k2,f2,P_SH,FSK);c.shoe(f2,fr.get('toe',toe),FSHOE);c.limb(hp2,k2,P_TH,FSK);c.dot(k2,5.6,FSK);c.poly(c.shape(hp2,k2,P_TH,t0=-.1,t1=.55),FSHO)
    if plate=='back': c.plate(hand,pr)
    def arm():
        c.limb(sj,e,P_UA,SKIN,SKSH,edge=1.1);c.limb(e,hand,P_FA,SKIN,edge=.0);c.dot(e,5.3,SKIN)
        if 'delt' in hot: c.patch(sj,e,[(-.2,0),(-.1,6),(.1,7.6),(.3,5),(.5,.5),(.3,-5),(.1,-7.6),(-.1,-6)])
        if open_: c.limb(hand,d8(hand,open_,10),[(0,2.8,2.8),(.4,3,3),(1,1.2,1.2)],SKIN)
        else:
            if db=='long': bell(hand)
            c.fist(hand,SKIN)
        if 'bicep' in hot: c.patch(sj,e,[(.16,2.5),(.34,7.6),(.6,7.6),(.86,4),(.7,-.5),(.4,-1.5)])
        if db and db!='long': bell((hand[0],hand[1]+1))
        if 'tri' in hot: c.patch(sj,e,[(.06,-4),(.25,-8),(.5,-7.8),(.84,-5),(.72,-.6),(.35,0)])
        if 'rear' in hot: c.patch(sj,e,[(-.2,-1),(-.1,-6.5),(.1,-7.8),(.3,-6.8),(.44,-2.5),(.2,.5)])
    if arm_under: arm()
    c.head(sh,na,ha,hctr)
    c.limb(k,foot,P_SH,SKIN,SKSH,edge=1);c.shoe(foot,toe,SHOE)
    c.limb(hip,k,P_TH,SKIN,SKSH,edge=1)
    c.poly(c.shape(hip,k,P_TH,t0=.86,t1=1.06),SKIN); c.poly(c.shape(k,foot,P_SH,t0=-.07,t1=.2),SKIN); c.dot(k,5.4,SKIN)
    c.limb(hip,sh,P_TO,TOP,None,-1); c.poly(c.shape(hip,sh,P_TO,-1,f=-.35),TOPS)
    c.poly(c.shape(hip,sh,P_TO,-1,t0=-.2,t1=.17),SHO)
    c.poly(c.shape(hip,k,[(-.06,8,10),(.1,10.3,11.8),(.35,11,10),(.58,10.2,9)],),SHO)
    c.dot(d8(hip,ta-90,1.2),9.8,SHO)
    if 'quad' in hot: c.patch(hip,k,[(.1,6),(.25,10),(.5,10.2),(.75,7.6),(.95,4.5),(.8,1.5),(.5,.5),(.25,1)])
    if 'ham' in hot: c.patch(hip,k,[(.5,-10.5),(.62,-10),(.8,-8.2),(.97,-6),(.9,-1),(.72,.3),(.56,-1)]); c.patch(k,foot,[(.08,-6.6),(.28,-9.6),(.5,-7.6),(.66,-4.6),(.45,-1),(.2,-.8)])
    if 'glute' in hot: c.patch(hip,sh,[(-.24,-2),(-.2,-9),(-.02,-13),(.15,-11),(.2,-5.5),(.12,-1),(-.08,.5)],flip=-1)
    if 'calf' in hot: c.patch(k,foot,[(.06,-6),(.26,-9.6),(.5,-8),(.7,-4.8),(.5,-.6),(.2,-.4)])
    if 'trap' in hot: c.patch(hip,sh,[(.7,-10),(.95,-10.8),(1.12,-6.5),(1.16,-1),(1,2.5),(.82,-2)],flip=-1)
    if 'core' in hot: c.patch(hip,sh,[(.14,7),(.3,8.6),(.5,8.9),(.64,8.6),(.64,3),(.45,1),(.22,1.5)],flip=-1)
    if 'back' in hot: c.patch(hip,sh,[(.2,-7),(.5,-10),(.75,-12),(.97,-11),(1,-3),(.86,6),(.62,7),(.36,3)],flip=-1)
    if 'lats' in hot: c.patch(hip,sh,[(.2,-7),(.5,-10),(.8,-11.5),(.93,-7),(.86,4),(.66,9.5),(.45,8),(.28,2)],flip=-1)
    if 'chest' in hot: c.patch(hip,sh,[(.56,11),(.68,13.6),(.84,13.4),(.96,9.5),(.93,3.5),(.78,1.5),(.62,4)],flip=-1)
    base=c.im.copy()
    if mid: mid(c)
    if plate=='front': c.plate(hand,pr)
    if not arm_under: arm()
    if post: post(c)
    if ghost:
        c.im=Image.blend(base,c.im,ghost); c.d=ImageDraw.Draw(c.im); c.fist(hand,SKIN)
    return c.im
def front(aa,fa,bar=None,hot='delt',arms=None,split=0,pre=None,post=None,lift=0,legs=None,back=False,db=None,mid=None,sit=0,shrug=0,ts=1):
    c=C();
    hs=1
    if pre: pre(c)
    x0=W/2; an=G-7-lift; hy=an-TH-SH+1+sit; sy=hy-T*ts
    M0=lambda P,s:[(x0+s*x,y) for x,y in P]
    if legs:
        for s in (-1,1):
            lg=legs[s] if isinstance(legs,dict) else legs; h=(x0+s*9,hy+1); k=(x0+s*lg[0][0],hy+lg[0][1]); f=(x0+s*lg[1][0],hy+lg[1][1])
            sw=[(t,(x+y)/2,(x+y)/2) for t,x,y in P_SH]; tw=[(t,(x+y)/2,(x+y)/2) for t,x,y in P_TH]; near=k[1]-h[1]<26 and not (len(lg)>2)
            if near: c.limb(h,k,tw,SKIN,None,edge=1); c.limb(k,f,sw,SKIN,None,edge=1); c.dot(k,7.2,SKIN)
            else: c.limb(k,f,sw,SKIN,None,edge=1); c.limb(h,k,tw,SKIN,None,edge=1); c.dot(k,6.6,SKIN)
            if len(lg)>2 and lg[2]!='f': c.shoe(f,90+s*(lg[2]-90) if s==1 else 90,SHOE) if 0 else fshoe(c,f,SHOE,s)
            else: fshoe(c,f,SHOE,s)
            L=math.hypot(k[0]-h[0],k[1]-h[1]); c.poly(c.shape(h,k,[(-.15,10,10),(.25,11.3,11.3),(.6,10.2,10.2)]),SHO)
            if 'quad' in hot: c.patch(h,k,[(.15,0),(.3,6.6),(.6,7.2),(.92,3.5),(.96,-2),(.6,-7),(.3,-6)])
            if 'calf' in hot: c.patch(k,f,[(.06,0),(.22,6),(.45,6),(.66,0),(.45,-6),(.22,-6)])
        c.poly([(x0-17,hy-6),(x0+17,hy-6),(x0+19,hy+5),(x0+9,hy+12),(x0-9,hy+12),(x0-19,hy+5)],SHO)
    else:
      if 1:
        for s in (1,-1):
            M=lambda P,s:[(x0+s*x*(1-.18*(split!=0)*max(0,y-hy)/(an-hy)),y+s*split*max(0,y-hy)/(an-hy)) for x,y in P]
            h=(x0+s*9,hy);f=(x0+s*15,an);k=(x0+s*12.5,hy+TH)
            c.poly(cr(M([(11.5,an-3),(18.5,an-3),(21.5,an+4),(21,an+7),(12,an+7),(11,an+3)],s)),SHOE)
            c.poly(cr(M([(3,hy-2),(18.5,hy),(20.5,hy+14),(18.8,hy+32),(17.3,hy+44),(20,hy+56),(19,hy+68),(17.2,an-4),(17.5,an),(12.8,an),(12.8,an-6),(11,hy+62),(9.8,hy+52),(9.4,hy+43),(5,hy+28),(2,hy+12)],s)),SKIN)
            back or c.poly(cr(M([(13.8,hy+41),(16,hy+43),(15.4,hy+48),(12.8,hy+48)],s)),SKSH)
            c.poly(M([(0,hy-6),(17,hy-6),(20,hy+4),(21.6,hy+16),(21,hy+28),(3.6,hy+28),(1.2,hy+12),(0,hy+11)],s),SHO)
    M=M0
    c.poly(cr(M([(4.8,sy-17),(4.8,sy-7),(10,sy-2)],1)+M([(10,sy-2),(4.8,sy-7),(4.8,sy-17)],-1)),SKSH)
    half=[(7,sy-6-shrug*.6),(15,sy-2-shrug),(21,sy+4-shrug),(20.5,sy+14),(18,sy+24*ts),(14.6,sy+36*ts),(15.2,sy+44*ts),(17.5,hy+1)]
    c.poly(cr(M(half,1)+M(half[::-1],-1)),TOP)
    if not back: c.poly(cr(M([(6.5,sy-7),(4,sy+1),(0,sy+3)],1)+M([(4,sy+1),(6.5,sy-7)],-1)),SKSH)
    for s in (() if back else (1,-1)): c.poly(cr(M([(2,sy+19),(9,sy+20.5),(15.5,sy+16),(10,sy+18.6)],s)),TOPS)
    if hot=='chest' or 'chest' in hot:
        for s in (1,-1):
            P=[(1.4,sy+7),(8,sy+3.5),(16,sy+5),(19.5,sy+10),(17,sy+17),(9,sy+20.8),(1.6,sy+18.5)]
            c.poly(cr(M(P,s)),HOT); mx=sum(p[0] for p in P)/7; my=sum(p[1] for p in P)/7; c.poly(cr(M([(mx+(x-mx)*.5,my+(y-my)*.42) for x,y in P],s)),HOTL)
    PP=lambda P: [c.poly(cr(M(P,s)),HOT) or c.poly(cr(M([(sum(p[0] for p in P)/len(P)+(x-sum(p[0] for p in P)/len(P))*.5,sum(p[1] for p in P)/len(P)+(y-sum(p[1] for p in P)/len(P))*.5) for x,y in P],s)),HOTL) for s in (1,-1)]
    if 'lats' in hot: PP([(2,sy+17),(10,sy+10),(19,sy+12),(18,sy+23),(13.5,sy+34),(3,sy+40)])
    if 'glutes' in hot: PP([(1.5,hy-1),(9,hy-5),(17,hy-1),(19,hy+9),(11,hy+16),(2,hy+12)])
    if 'quads' in hot: PP([(5,hy+12),(12,hy+7),(19.5,hy+14),(18.5,hy+32),(14.5,hy+42),(9,hy+35)])
    if 'hams' in hot: PP([(5,hy+20),(12,hy+17),(19.5,hy+21),(18,hy+36),(14,hy+44),(9,hy+37)])
    if 'calves' in hot: PP([(11,hy+50),(15.5,hy+46),(20,hy+54),(19,hy+66),(15.5,hy+74),(11.8,hy+65)])
    if shrug: c.poly([(x0-8,sy-8),(x0+8,sy-8),(x0+9,sy+1),(x0-9,sy+1)],SKSH)
    if 'trap' in hot: PP([(2,sy-7),(7,sy-7-shrug*.7),(16,sy-1.5-shrug),(11,sy+4-shrug*.6),(6,sy+(18 if back else 3)),(1.5,sy+(24 if back else 1))])
    if 'core' in hot: PP([(1,sy+23),(7,sy+22),(8.5,sy+32),(7,sy+44),(1,sy+46)])
    h=(x0,sy-22)
    c.poly(cr([(h[0]+x,h[1]+y) for x,y in((0,-12),(6.5,-10),(8.4,-3),(7.6,4),(4.5,9.6),(0,11.4),(-4.5,9.6),(-7.6,4),(-8.4,-3),(-6.5,-10))]),SKIN)
    c.poly(cr([(h[0]+x,h[1]+y) for x,y in((0,-13.4),(7,-11.4),(9.4,-4),(8.2,.5),(7,-4.5),(3,-6.6),(-3,-6),(-7,-4.5),(-8.2,.5),(-9.4,-4),(-7,-11.4))]),HAIR)
    for s in (1,-1):
        E=lambda P,c_: c.poly(cr([(h[0]+s*x,h[1]+y) for x,y in P]),c_)
        E([(7.6,-3),(10,-3.6),(10.2,.4),(8.4,3.6),(7.2,2)],SKSH)
    if back: c.poly(cr([(h[0]+x,h[1]+y) for x,y in((0,-13.4),(7,-11.4),(9.2,-4),(8.4,4),(5.5,9.4),(0,10.4),(-5.5,9.4),(-8.4,4),(-9.2,-4),(-7,-11.4))]),HAIR)
    else: c.poly(cr([(h[0]-.4,h[1]-1),(h[0]+1.9,h[1]+3.6),(h[0]-.9,h[1]+3.9)]),SKSH)
    if bar: 
        by=bar[1][1]+sy
        def drawbar():
            R=lambda x,w,hh,c_,o=None: c.d.rounded_rectangle([(x0+x-w/2)*SS,(by-hh/2)*SS,(x0+x+w/2)*SS,(by+hh/2)*SS],int(1.6*SS),fill=c_,outline=o,width=int(1*SS))
            R(0,146,2.8,'#6B5A78')
            for q in (-1,1): R(q*56,6,42,IRON,RIM); R(q*62.5,5,32,IRON,RIM)
    if mid: mid(c)
    for s in (1,-1):
        p=(x0+s*21,sy+5-shrug);e=d8(p,s*aa,UA);hd=d8(e,s*fa,FA)
        if bar: e=(x0+s*bar[0][0],sy+bar[0][1]); hd=(x0+s*bar[1][0],sy+bar[1][1])
        if arms: a_=arms[s] if isinstance(arms,dict) else arms; e=(x0+s*a_[0][0],sy+a_[0][1]); hd=(x0+s*a_[1][0],sy+a_[1][1])
        for a,b,pr in((p,e,P_UA),(e,hd,P_FA)): c.limb(a,b,pr,SKIN,None,1,edge=.9 if pr is P_UA else 0)
        if arms: c.dot(e,5.2,SKIN)
        if 'upperarm' in hot: c.patch(p,e,[(.05,0),(.28,6.8),(.6,6.6),(.96,0),(.6,-6.6),(.28,-6.8)])
        if 'bicep' in hot: c.patch(p,e,[(.15,0),(.35,5.6),(.65,5.2),(.9,0),(.65,-5.2),(.35,-5.6)])
        if 'delt' in hot and (not isinstance(arms,dict) or s==hs): c.patch(p,e,[(-.27,0),(-.16,6.4),(.06,8.3),(.28,6.6),(.5,.4),(.28,-6.6),(.06,-8.3),(-.16,-6.4)])
        if bar:
            if s==-1:
                drawbar(); c.fist(hd,SKIN); c.fist((2*x0-hd[0],hd[1]),SKIN)
            continue
        if arms:
            if db=='h': hbell(c,hd,90)
            if db=='v': hbell(c,hd,0)
            c.fist(hd,SKIN)
            if db=='e': c.dot((hd[0],hd[1]+1),8.6,IRON,RIM,1.3); c.dot((hd[0],hd[1]+1),2.6,STEEL)
            continue
        c.fist(hd,SKIN); q=(hd[0],hd[1]+2.5); c.dot(q,8.6,IRON,RIM,1.3); c.dot(q,2.6,STEEL)
    if post: post(c)
    return c.im
an=G-7; F=(106,an); st=(105,an-TH-SH+.3); ssh=d8(st,0,T-3)
# plank
el=(152,G-4.5); psj=(150,el[1]-UA); pa=82.6; psh=d8(psj,pa,3); phip=d8(psh,pa+180,T); ptoe=d8(phip,pa+180,TH+SH-.03)
# row
rh=(86,an-85); rt=54; rs=d8(d8(rh,rt,T),rt,-3); end=d8(d8(rh,rt,T*.47),rt+90,13.5); rel=(end[0]-11,end[1]-27.5)
# bridge
bs=(50,G-9.5); ang=24.5; bh=d8(bs,90-ang,T); bk=d8(bs,90-ang,T+TH); bf=(bk[0]+1,an); b0=(bs[0]+T,G-12); hc=(bs[0]-24,G-11.5)
sqk=d8(F,28,SH); sqh=(sqk[0]-TH+.3,sqk[1]+1); sqs=d8(sqh,30,T-3)

from PIL import ImageChops
def rgb(h): return tuple(int(h[q:q+2],16) for q in (1,3,5)) if isinstance(h,str) else h
def mix(a,b,t): a,b=rgb(a),rgb(b); return tuple(round(x+(y-x)*t) for x,y in zip(a,b))
INK='#2D1A3A'; KEY=Image.new('RGB',(W*SS,H*SS),BG)
COL=dict(ca='#8EDCB5',pu='#FF9580',pl='#8FCDF2',le='#FFD264',fb='#CDB2F5')
TYPE=['fb','le','pu','pl','le','pu']
def cut(im):
    df=ImageChops.difference(im,KEY); a=ImageChops.lighter(ImageChops.lighter(*df.split()[:2]),df.split()[2]).point(lambda v:255 if v else 0)
    return im,a,[v/SS for v in a.getbbox()]
NF=ImageFont.truetype('arialbd.ttf',17*3)
def scene(w,h,ty,poses,thumb=False):
    q=3; w*=q;h*=q; c=COL[ty]; bg=mix(c,'#FFFFFF',.58); gr=mix(c,'#FFFFFF',.12)
    im=Image.new('RGB',(w,h),bg); d=ImageDraw.Draw(im); C_=[cut(p) for p in poses]; B=[b for *_,b in C_]
    wd=[b[2]-b[0] for b in B]; ht=[G-b[1] for b in B]; stack=len(B)==2 and max(ht)<80
    if thumb: z=min(w*.9/wd[0],h*.74/ht[0]); pos=[((w-wd[0]*z)/2,h*.5+ht[0]*z/2+(h*.02 if ht[0]>80 else 0))]
    elif stack: z=min(w*.74/max(wd),h*.36/max(ht)); pos=[(w*.17,h*.455),(w*.17,h*.93)]
    else:
        gap=w*.1; z=min((w*.9-gap*(len(B)-1))/sum(wd),h*.82/max(ht)); base=min(h*.93,h*.53+max(ht)*z/2)
        mg=(w-sum(wd)*z)/(2*len(B)); gap=2*mg; x=mg; pos=[]
        for v in wd: pos.append((x,base)); x+=v*z+gap
    for y in sorted({p[1] for p in pos}):
        if stack and y<h*.6: d.rectangle([0,y-5*z,w,h*.5],fill=gr)
        else: d.rectangle([0,y-5*z,w,h],fill=gr)
    for (p,a,b),(x,y) in zip(C_,pos):
        W2,H2=int(W*z),int(H*z); f_=Image.composite(p,Image.new('RGB',p.size,INK),a).resize((W2,H2),Image.LANCZOS)
        im.paste(f_,(int(x-b[0]*z),int(y-G*z)),a.resize((W2,H2),Image.LANCZOS))
    if len(B)>1 and not thumb:
        for n,(x,y) in enumerate(pos):
            L=0 if n==0 or stack else pos[n-1][0]+wd[n-1]*z+gap/2
            cx,cy=(26*q,(26*q if n==0 else h*.5+26*q)) if stack else (L+26*q,26*q)
            if n and not stack: d.rectangle([L-2*q,0,L+2*q,h],fill='#FFFFFF')
            d.ellipse([cx-15*q,cy-15*q,cx+15*q,cy+15*q],fill=INK); d.text((cx,cy),str(n+1),font=NF,fill='#FFFFFF',anchor='mm')
        if stack: d.rectangle([0,h*.5-2*q,w,h*.5+2*q],fill='#FFFFFF')
    return im.resize((w//q,h//q),Image.LANCZOS)
def rnd(im,rad):
    m=Image.new('L',(im.width*4,im.height*4),0); ImageDraw.Draw(m).rounded_rectangle([0,0,m.width-1,m.height-1],rad*4,fill=255); return m.resize(im.size,Image.LANCZOS)

def fhead(c,h,lean=0):
    a=math.radians(lean); R=lambda P:[(h[0]+x*math.cos(a)-y*math.sin(a),h[1]+x*math.sin(a)+y*math.cos(a)) for x,y in P]
    c.poly(cr(R([(-4.8,5),(4.8,5),(5.4,16),(0,21),(-5.4,16)])),SKSH)
    c.poly(cr(R(((0,-12),(6.5,-10),(8.4,-3),(7.6,4),(4.5,9.6),(0,11.4),(-4.5,9.6),(-7.6,4),(-8.4,-3),(-6.5,-10)))),SKIN)
    c.poly(cr(R(((0,-13.4),(7,-11.4),(9.4,-4),(8.2,.5),(7,-4.5),(3,-6.6),(-3,-6),(-7,-4.5),(-8.2,.5),(-9.4,-4),(-7,-11.4)))),HAIR)
    for s in (1,-1): c.poly(cr(R([(s*7.6,-3),(s*10,-3.6),(s*10.2,.4),(s*8.4,3.6),(s*7.2,2)])),SKSH)
    c.poly(cr(R([(-.4,-1),(1.9,3.6),(-.9,3.9)])),SKSH)
def fshoe(c,p,col,s=1): c.poly(cr([(p[0]+s*x,p[1]+y) for x,y in ((-4,-3),(4,-3),(7,4),(6.5,7),(-4.5,7),(-5,3))]),col)

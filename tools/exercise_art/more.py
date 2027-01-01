from kit import *; from PIL import ImageOps
P=lambda o,a,l: d8(o,a,l)
# 1 hollow hold
h0=(117.2,G-11); sj=P(h0,277,T-3); HO=side(h0,277,P(h0,86.5,88.97),P(sj,284,59.5),1,-1,'core',ha=291,na=300,toe=74,open_=283,arm_under=True,fl=(0,W))
# 2 skater jump (front view), landing on the foot at the right; other side is its mirror
def skater():
    c=C(); hx,hy=119,an-70; lean=12; a=math.radians(lean); R=lambda x,y:(hx+x*math.cos(a)-y*math.sin(a),hy+x*math.sin(a)+y*math.cos(a))
    sR,sL=R(20,-46),R(-20,-46)
    er=(sR[0]+24,sR[1]+17); hr=(er[0]+23,er[1]-11); c.limb(sR,er,P_UA,FSK); c.limb(er,hr,P_FA,FSK); c.dot(er,5,FSK); c.fist(hr,FSK)
    kl=(118,an-33); al=(157,an-15); hl_=R(-8,1)
    c.limb(kl,al,P_SH,FSK); c.shoe(al,140,FSHOE); c.limb(hl_,kl,P_TH,FSK); c.dot(kl,6,FSK); c.poly(c.shape(hl_,kl,P_TH,t0=-.1,t1=.62),FSHO)
    kr=(144,an-37); ar=(138,an); hr_=R(8,1)
    c.limb(kr,ar,P_SH,SKIN,None,edge=1); fshoe(c,ar,SHOE); c.limb(hr_,kr,P_TH,SKIN,None,edge=1); c.dot(kr,7,SKIN); c.poly(c.shape(hr_,kr,[(-.1,10,10),(.3,11,11),(.62,10,10)]),SHO)
    c.patch(hr_,kr,[(.12,0),(.25,7),(.55,8),(.85,5),(.95,0),(.85,-5),(.55,-7),(.25,-6)])
    half=[(7,-58),(15,-54),(21,-48),(20.5,-38),(18,-28),(14.6,-16),(15.2,-8),(17.5,1)]
    c.poly(cr([R(x,y) for x,y in half]+[R(-x,y) for x,y in half[::-1]]),TOP)
    c.poly(cr([R(-17.5,-6),R(17.5,-6),R(20.5,4),R(18,16),R(4,21),R(-8,17),R(-19,10),R(-20,3)]),SHO)
    for s in (1,-1): c.poly(cr([R(s*x,y) for x,y in ((2,-33),(9,-31.5),(15.5,-36),(10,-33.4))]),TOPS)
    fhead(c,R(0,-74),4)
    el=(sL[0]-3,sL[1]+29); hd=(el[0]+26,el[1]+13); c.limb(sL,el,P_UA,SKIN,None,edge=1); c.limb(el,hd,P_FA,SKIN,edge=1); c.dot(el,5.6,SKIN); c.fist(hd,SKIN)
    y=an-103; x0=52; line(c,(x0,y+62),(x0+26,y+62),3.4,FR); line(c,(x0+26,y+62),(x0+18,y+55),3.4,FR); line(c,(x0+26,y+62),(x0+18,y+69),3.4,FR)
    return c.im
SK=skater(); SK2=ImageOps.mirror(SK)
# 3 butt kicks
hb_=(105,an-88); sb=P(hb_,3,T-3); kd=P(hb_,166,TH); kk=P(kd,311,SH)
fwd=(P(sb,158,UA),); fw_e=P(sb,158,UA); fw_h=P(fw_e,62,FA); bk_e=P(sb,214,UA); bk_h=P(bk_e,122,FA); ft_=(104,an)
BK1=side(hb_,3,ft_,bk_h,1,-1,'ham',elbow=bk_e,ha=2,far=dict(foot=kk,knee=kd,toe=236,hand=fw_h,elbow=fw_e))
BK2=side(hb_,3,kk,fw_h,1,-1,'ham',elbow=fw_e,ha=2,knee=kd,toe=236,far=dict(foot=ft_,toe=90,hand=bk_h,elbow=bk_e))
# 4 burpee
f1=(92,an-2); h1=(82,an-36); s1_=P(h1,66,T-3); BU1=side(h1,66,f1,(s1_[0]+4,G-5),1,-1,'quad glute',ha=48,toe=97,open_=90)
psj=(150,G-64); pa=68.6; psh=P(psj,pa,3); ph_=P(psh,pa+180,T); pf=P(ph_,pa+180,TH+SH-.05); BU2=side(ph_,pa,pf,(151,G-5),1,1,'core chest',ha=66,na=68,toe=163,fl=(0,W),open_=90)
h3=(105,an-105); s3=P(h3,0,T-3); BU3=side(h3,0,(103,an-17),(s3[0]+5,s3[1]-59),1,-1,'quad glute',ha=-4,toe=128,open_=4)
# 5 cable curl
def cc(st,hand):
    def pre(c):
        box(c,140,G-4,186,G,FRD); line(c,(146,G-176),(146,G-4),5,FR); line(c,(180,G-176),(180,G-4),5,FR); line(c,(144,G-176),(182,G-176),6,FR)
        for k in range(8): u=0 if k<4 else st; box(c,151,G-12-k*7-u,175,G-6-k*7-u,'#B9A8C4' if k<4 else WT,1)
        line(c,(163,G-172),(163,G-61-st),1.3,CAB); c.dot((138,G-12),6.5,WT,RIM,1.2)
    def mid(c): line(c,(136,G-17),(hand[0]+3,hand[1]),1.4,CAB); line(c,(hand[0]-8,hand[1]+3),(hand[0]+13,hand[1]-4),3.4,WT)
    return pre,mid
hc_=(88,an-88.5); sc=P(hc_,0,T-3); fc=(88,an); e1=P(sc,176,UA); k1=P(e1,160,FA); k2_=P(e1,26,FA)
def curl(hand,st): a,b=cc(st,hand); return side(hc_,0,fc,hand,1,-1,'bicep',elbow=e1,ha=0,pre=a,mid=b)
CC1,CC2=curl(k1,0),curl(k2_,22)
# 6 T-bar row
FT=(150,an); rh=(130,an-85); rt=54; rs=P(P(rh,rt,T),rt,-3); pv=(8,G-4)
def tb(hand):
    dx,dy=hand[0]-pv[0],hand[1]+4-pv[1]; L=math.hypot(dx,dy); u=(dx/L,dy/L); q=lambda t:(pv[0]+u[0]*t,pv[1]+u[1]*t)
    def pre(c): box(c,1,G-7,15,G,FRD); line(c,pv,q(222),3.6,'#6B5A78')
    def post(c):
        m=q(207); n=(-u[1],u[0]); c.d.polygon([((m[0]+u[0]*a+n[0]*b)*SS,(m[1]+u[1]*a+n[1]*b)*SS) for a,b in ((-4,-16),(4,-16),(4,16),(-4,16))],fill=IRON,outline=RIM); c.d.polygon([((m[0]+u[0]*a+n[0]*b)*SS,(m[1]+u[1]*a+n[1]*b)*SS) for a,b in ((5,-11),(9,-11),(9,11),(5,11))],fill=IRON,outline=RIM)
    return dict(pre=pre,post=post)
t1=(rs[0]-1,rs[1]+59.5); t2_=P(P(rh,rt,T*.5),rt+90,16); te=(t2_[0]-12,t2_[1]-27)
TB1=side(rh,rt,FT,t1,1,hot='back',ha=40,**tb(t1)); TB2=side(rh,rt,FT,t2_,1,hot='back',ha=40,elbow=te,**tb(t2_))
# 7 close-grip pulldown
def vmid(hand): return lambda c:(line(c,(PX,TY_+10),(hand[0]+2,hand[1]-13),1.3,CAB),line(c,(hand[0]+2,hand[1]-13),(hand[0]-4,hand[1]),3,WT),line(c,(hand[0]+2,hand[1]-13),(hand[0]+9,hand[1]-1),3,WT))
g1=(PX,s1[1]-58); g2=P(P(hl,t2,T*.84),t2+90,19); ge=ik(s2,g2,UA,FA,1); ge=ge if ge[1]>s2[1] else ik(s2,g2,UA,FA,-1)
cg=lambda ta,h,e,st: side(hl,ta,fl_,h,1,-1,'lats',ha=ta*.5,elbow=e,pre=lat(st),mid=vmid(h),post=lpad)
CG1,CG2=cg(-5,g1,None,0),cg(t2,g2,ge,26)
# 8 dumbbell fly, seen from the head end
def fly(e,hd):
    c=C(); x0=115; y0=G-47
    for s in (1,-1):
        c.limb((x0+s*17,y0+3),(x0+s*26,G-9),P_SH,FSK); fshoe(c,(x0+s*26,G-8),FSHOE,s)
    line(c,(x0,G-28),(x0,G-4),8,FR); box(c,x0-20,G-4,x0+20,G,FRD); box(c,x0-17,G-35,x0+17,G-27,PAD,3)
    c.poly(cr([(x0+x,y0+y) for x,y in ((-23,2),(-21,-8),(-11,-13.5),(0,-12),(11,-13.5),(21,-8),(23,2),(17,11),(0,12.5),(-17,11))]),TOP)
    for s in (1,-1): c.poly(cr([(x0+s*x,y0+y) for x,y in ((1.5,-11.5),(10,-13.8),(19,-9.5),(21,-3),(12,-3.5),(2,-5))]),HOT)
    for s in (1,-1):
        a=(x0+s*21,y0-1); E_=(x0+s*e[0],y0+e[1]); H_=(x0+s*hd[0],y0+hd[1])
        c.limb(a,E_,P_UA,SKIN,None,edge=1); c.limb(E_,H_,P_FA,SKIN); c.dot(E_,5.4,SKIN); c.fist(H_,SKIN); c.dot(H_,9,IRON,RIM,1.3); c.dot(H_,2.7,STEEL)
    c.dot((x0,y0+1),10.6,SKIN); c.poly(cr([(x0+x,y0+1+y) for x,y in ((-10.5,-1),(-7,-8),(0,-7),(7,-8),(10.5,-1),(9,7),(0,11.4),(-9,7))]),HAIR)
    return c.im
FL1,FL2=fly((24,-33),(13,-59)),fly((51.5,4),(77,-7))
# 9 decline dumbbell press
hd_=(120,G-66); dt=251; ds=P(hd_,dt,T-3); dk_=(162,G-80); da=(170,G-37); n_=P((0,0),dt-90,1)
def dpre(c):
    u=P((0,0),dt,1); off=lambda t,o:(hd_[0]+u[0]*t+n_[0]*o,hd_[1]+u[1]*t+n_[1]*o)
    line(c,off(66,19),(off(66,19)[0],G-3),5,FR); line(c,off(-6,19),(off(-6,19)[0],G-3),5,FR); line(c,off(-6,19),(176,G-58),5,FR); line(c,(176,G-58),(176,G-32),5,FR); line(c,(off(66,19)[0]-8,G-3),(off(-6,19)[0]+12,G-3),5,FRD)
    line(c,off(-8,15),off(82,15),8,PAD)
def dpost(c): c.dot((178,G-45),6.5,PAD,RIM,1); c.dot((152,G-66),6.5,PAD,RIM,1)
dh1=(ds[0]+9,ds[1]-58.5); dh2=P(P(hd_,dt,T*.7),dt+90,11); DD=lambda h,e: side(hd_,dt,da,h,1,-1,'chest',ha=dt,na=dt,knee=dk_,toe=72,elbow=e,pre=dpre,post=dpost,db=True)
DD1,DD2=DD(dh1,None),DD(dh2,(dh2[0]-3,dh2[1]+25))
# 10 reverse lunge
RL1=side(st,0,F,(ssh[0]+5,ssh[1]+59),1,hot='quad glute',ha=0,open_=176)
lh_=(84,an-48); ls=P(lh_,6,T-3); RL2=side(lh_,6,(127,an),(ls[0]+5,ls[1]+59),1,-1,'quad glute',ha=2,open_=176,far=dict(knee=(77,an-5),foot=(34,an-8),toe=150))
# 11 step-ups
BH=39
def bx(c): box(c,104,G-BH,164,G,FR,2); box(c,104,G-BH,164,G-BH+6,FRD,2)
u1=(90,an-85); us=P(u1,11,T-3); SU1=side(u1,11,(127,an-BH),(us[0]+5,us[1]+59),1,-1,'quad glute',ha=6,open_=172,pre=bx,far=dict(foot=(80,an)))
u2=(128,an-BH-88.5); ut=P(u2,0,T-3); SU2=side(u2,0,(128,an-BH),(ut[0]+5,ut[1]+59),1,-1,'quad glute',ha=0,open_=176,pre=bx)
E=[('Hollow Body Hold',[HO],'pl'),('Skater Jumps',[SK,SK2],'fb'),('Butt Kicks',[BK1,BK2],'fb'),('Burpees',[BU1,BU2,BU3],'fb'),
('Cable Bicep Curl',[CC1,CC2],'pl'),('T-Bar Row',[TB1,TB2],'pl'),('Close-Grip Lat Pulldown',[CG1,CG2],'pl'),('Dumbbell Fly',[FL1,FL2],'pu'),
('Decline Dumbbell Press',[DD1,DD2],'pu'),('Reverse Lunge',[RL1,RL2],'le'),('Step-ups',[SU1,SU2],'le')]
ang=lambda a,b,c: round(math.degrees(abs((math.atan2(a[1]-b[1],a[0]-b[0])-math.atan2(c[1]-b[1],c[0]-b[0])+math.pi)%(2*math.pi)-math.pi)))
K=lambda h,f:ik(h,f,TH,SH,-1)

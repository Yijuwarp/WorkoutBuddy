from kit import *
E=[('Plank',[side(phip,pa,ptoe,d8(el,90,FA),1,1,'core',elbow=el,ha=80,na=82,toe=176,fl=(0,W-20),open_=90)]),
('Bodyweight Squats',[side(st,0,F,(ssh[0]+6,ssh[1]+59),1,hot='quad glute',ha=0,open_=172),side(sqh,30,F,(sqs[0]+59,sqs[1]-3),1,hot='quad glute',ha=8,na=22,open_=88)]),
('Barbell Overhead Press',[front(0,0,bar=((29,29),(27,2))),front(0,0,bar=((24.4,-26.6),(27.2,-54.4)))]),
('Barbell Row',[side(rh,rt,F,(rs[0]-1,rs[1]+59.9),1,hot='back',plate='back',ha=40),side(rh,rt,F,end,1,elbow=rel,hot='back',plate='back',ha=40)]),
('Glute Bridge',[side(b0,270,bf,(bs[0]+66,G-6),1,-1,'glute',ha=270,hctr=hc,open_=90,arm_under=True),side(bh,245.5,bf,(bs[0]+66,G-5.5),1,-1,'glute',ha=270,hctr=hc,open_=90,arm_under=True)]),
('Dumbbell Lateral Raises',[front(171,176),front(93,91)])]
EA=E
# ---- bench press (head left)
hb=(122,G-43); sjb=(hb[0]-T+3,hb[1]); ft=(163,an)
def bench(c):
    line(c,(64,G-26),(64,G-3),5,FR); line(c,(114,G-26),(114,G-3),5,FR); box(c,54,G-4,74,G,FRD); box(c,104,G-4,124,G,FRD)
    box(c,36,G-33,130,G-25,PAD,3)
def bp(hand,elbow): return side(hb,270,ft,hand,1,-1,'chest',ha=270,hctr=(hb[0]-T-24,G-44.5),elbow=elbow,pre=bench,plate='back')
bh1=(sjb[0]+1.5,sjb[1]-59.8); bh2=(hb[0]-T*.66,hb[1]-16)
B1=bp(bh1,None); B2=bp(bh2,(bh2[0]-1,bh2[1]+27.8))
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
# ---- cable fly
sy=an-TH-SH+1-T; X0=W/2; CX=92
def cab(hand):
    def f(c):
        for q in (1,-1):
            x=X0+q*CX; line(c,(x,sy-62),(x,G-3),6,FR); box(c,x-11,G-5,x+11,G,FRD); c.dot((x-q*5,sy-50),6,WT,RIM,1.2); hand and line(c,(x-q*6,sy-46),(X0+q*hand[0],sy+hand[1]),1.5,CAB)
    return f
def fcab(c):
    for q in (1,-1): line(c,(X0+q*(CX-9),sy-44),(X0+q*9,sy+31),1.5,CAB)
    for q in (1,-1): c.fist((X0+q*5.2,sy+33.5),SKIN)
a1=((52,9.5),(79,4)); a2=((18.6,20),(5.2,33.5))
F1=front(0,0,hot='chest',arms=a1,split=4.5,pre=cab(a1[1])); F2=front(0,0,hot='chest',arms=a2,split=4.5,pre=lambda c:cab(None)(c),post=fcab)
# ---- 45 degree leg press
hp=(82,G-38); lt=-57
def press(foot):
    def f(c):
        u=(math.sin(math.radians(45)),-math.cos(math.radians(45))); v=(-u[1],u[0]); P=lambda o,a,b:(o[0]+u[0]*a+v[0]*b,o[1]+u[1]*a+v[1]*b)
        line(c,P(hp,8,30),P(hp,142,30),5,FR); line(c,P(hp,138,30),(P(hp,138,30)[0],G-3),5,FR); line(c,(44,G-3),(P(hp,138,30)[0]+6,G-3),5,FRD); line(c,(58,G-24),(58,G-4),5,FR); line(c,P(hp,8,30),(P(hp,8,30)[0],G-4),5,FR)
        pl=P(foot,10.5,0); line(c,P(pl,0,-26),P(pl,0,28),6,FRD); line(c,P(pl,2,10),P(pl,26,26),5,FR); c.plate(P(pl,24,6),19)
        n=d8((0,0),lt-90,16); q=d8(hp,lt,-4); w=d8(hp,lt,T+24); line(c,(q[0]+n[0],q[1]+n[1]),(w[0]+n[0],w[1]+n[1]),8,PAD); line(c,(hp[0]-4,hp[1]+17),(hp[0]+16,hp[1]+13),8,PAD)
    return f
def lmidp(h): return lambda c: line(c,(h[0],h[1]-5),(h[0]+1,h[1]+9),3.5,FRD)
def legp(dist):
    ft=d8(hp,45,dist); h=(hp[0]+5,hp[1]+12)
    return side(hp,lt,ft,h,1,-1,'quad',ha=-40,na=-50,toe=-45,pre=press(ft),mid=lmidp(h))
dk=lambda k: math.sqrt(TH*TH+SH*SH-2*TH*SH*math.cos(math.radians(k)))
P1=legp(dk(162)); P2=legp(dk(90))

ty=dict(zip([e[0] for e in EA],['fb','le','pu','pl','le','pu']))
E=[(e[0],e[1],ty[e[0]]) for e in EA]+[('Barbell Bench Press',[B1,B2],'pu'),('Lat Pulldown',[L1,L2],'pl'),('Cable Chest Fly',[F1,F2],'pu'),('Leg Press',[P1,P2],'le')]

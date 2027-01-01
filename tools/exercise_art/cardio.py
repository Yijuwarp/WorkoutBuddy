from kit import *
X0=W/2; sy=an-TH-SH+1-T; LG='quad calf'
JJ=[front(0,0,hot='delt',arms=((25,36),(27,63))),front(0,0,hot='delt quad',arms=((41,-20),(34,-47)),legs=((25,42),(37,82)),lift=3)]
# upright gait helper: near/far leg and arm given separately
def gait(hip,ta,near,far,hot,swing,lift=0,**k):
    "near/far = (knee, foot, toe); swing = +1 near arm forward"
    s=P(hip,ta,T-3); big=k.pop('big',1)
    fe=P(s,155 if big else 166,UA); fh=P(fe,58 if big else 140,FA); be=P(s,222 if big else 198,UA); bh=P(be,128 if big else 176,FA)
    n,f=((fe,fh),(be,bh)) if swing>0 else ((be,bh),(fe,fh))
    return side(hip,ta,near[1],n[1],1,-1,hot,ha=ta*.6,elbow=n[0],knee=near[0],toe=near[2],far=dict(knee=far[0],foot=far[1],toe=far[2],elbow=f[0],hand=f[1]),**k)
hh=(100,an-88.5); up=((143,an-91),(139,an-47),95); dn=(ik(hh,(101,an),TH,SH,-1),(101,an),90)
HK=[gait(hh,3,dn,up,'quad core',1),gait(hh,3,up,dn,'quad core',-1)]
# mountain climbers
psj=(150,G-64); pa=68.6; psh=P(psj,pa,3); ph_=P(psh,pa+180,T); pf=P(ph_,pa+180,TH+SH-.05); pk=P(ph_,pa+180,TH); cn=((141,G-25),(103,G-14))
def mc(near): 
    k=dict(ha=66,na=68,fl=(0,W),open_=90); L=dict(knee=pk,foot=pf,toe=163); D=dict(knee=cn[0],foot=cn[1],toe=140); a,b=(D,L) if near else (L,D)
    return side(ph_,pa,a['foot'],(151,G-5),1,1,'core quad',knee=a['knee'],toe=a['toe'],far=b,**k)
MC=[mc(False),mc(True)]
# running and walking
rh=(104,an-90); rf_=((141,an-65),(133,an-22),84); rk=P(rh,203,TH); rb_=(rk,P(rk,222,SH),140)
RU=[gait(rh,7,rb_,rf_,LG,1),gait(rh,7,rf_,rb_,LG,-1)]
wh=(104,an-85.5); wf=(ik(wh,(127,an-1),TH,SH,-1),(127,an-1),74); wb=(ik(wh,(80,an-6),TH,SH,-1),(80,an-6),118)
WA=[gait(wh,2,wf,wb,LG,-1,big=0),gait(wh,2,wb,wf,LG,1,big=0)]
# cycling
bhp=(84,G-111); cra=(106,G-34); bs=P(bhp,40,T-3)
def bike(near_low):
    lo,hi=(cra[0]+3,cra[1]+15),(cra[0]-3,cra[1]-15); a,b=(lo,hi) if near_low else (hi,lo); A=lambda p:(p[0]-9,p[1]-8)
    def pre(c):
        for x in (46,172):
            c.dot((x,G-30),30,FRD); c.dot((x,G-30),26.5,BG); c.dot((x,G-30),3.5,FRD)
        st_=(90,G-82); hd=(154,G-90)
        for p,q in (((46,G-30),cra),((46,G-30),st_),(st_,cra),(st_,hd),(cra,(156,G-80)),(hd,(172,G-30)),(hd,(151,G-104)),((151,G-104),(163,G-105)),(st_,(86,G-96))): line(c,p,q,4,FR)
        line(c,(72,G-97),(98,G-97),6,PAD); line(c,cra,b,3.4,FRD); line(c,(b[0]-6,b[1]),(b[0]+8,b[1]),3.5,WT); c.dot(cra,7.5,FRD)
    def post(c): line(c,cra,a,3.4,WT); line(c,(a[0]-6,a[1]+.5),(a[0]+8,a[1]+.5),3.5,WT)
    return side(bhp,40,A(a),(158,G-108),1,-1,LG,ha=18,pre=pre,post=post,far=dict(foot=A(b)),fl=(0,W))
CY=[bike(True),bike(False)]; lowft=(cra[0]-6,cra[1]+7)
# elliptical
eh=(92,G-112); es=P(eh,3,T-3)
def ell(nf):
    fr_,bk=(118,G-31),(70,G-29); a,b=(fr_,bk) if nf else (bk,fr_); hF,hB=(es[0]+50,es[1]+12),(es[0]+34,es[1]+20); h,g=(hB,hF) if nf else (hF,hB)
    def pre(c):
        line(c,(40,G-3),(196,G-3),5,FRD); c.dot((172,G-32),25,FR); c.dot((172,G-32),17,FRD); line(c,(160,G-34),(158,G-150),5,FR); box(c,150,G-166,172,G-146,PAD,3)
        line(c,(g[0]+4,g[1]-9),(160,G-60),3.6,FRD); line(c,(b[0]-10,b[1]+9),(b[0]+18,b[1]+9),5,FRD); line(c,(b[0]+14,b[1]+9),(168,G-30),4,FRD)
    def mid(c): line(c,(h[0]+1,h[1]-10),(154,G-62),4,FR)
    def post(c): line(c,(a[0]-9,a[1]+9),(a[0]+19,a[1]+9),5,WT); line(c,(a[0]+19,a[1]+9),(166,G-34),4,FR)
    return side(eh,3,a,h,1,-1,LG,ha=0,pre=pre,mid=mid,post=post,far=dict(foot=b,hand=g),fl=(0,W))
EL=[ell(True),ell(False)]
# rowing machine
rf2=(160,G-31)
def row(hip,ta,hand,el):
    def pre(c): line(c,(22,G-20),(196,G-20),6,FR); line(c,(32,G-20),(32,G-3),5,FR); line(c,(24,G-3),(40,G-3),5,FRD); line(c,(186,G-3),(212,G-3),5,FRD); c.dot((198,G-38),25,FR); c.dot((198,G-38),17,FRD); line(c,(198,G-14),(198,G-3),5,FR); box(c,hip[0]-15,hip[1]+11,hip[0]+15,hip[1]+17,PAD,3); line(c,(rf2[0]+2,G-18),(rf2[0]+14,G-46),6,FRD)
    def mid(c): line(c,(196,G-62),hand,1.5,CAB); line(c,(hand[0]+1,hand[1]-6),(hand[0]+1,hand[1]+6),3.4,WT)
    return side(hip,ta,rf2,hand,1,-1,'back quad',ha=ta*.5,toe=35,elbow=el,pre=pre,mid=mid,fl=(0,W))
c1=(113,G-37); c2=(75,G-37); q1=P(c1,24,T-3); q2=P(c2,-20,T-3); RO=[row(c1,24,(q1[0]+57,q1[1]+16),None),row(c2,-20,(q2[0]+25,q2[1]+21),(q2[0]-3,q2[1]+31))]
# jump rope
def rope(over):
    lift=0 if over else 9; y0=sy-lift; H_=[(X0+s*45,y0+47) for s in (-1,1)]
    top=sy-48; Pn=[H_[0],(X0-66,y0+(5 if over else 75)),(X0-46,top+22 if over else G-12),(X0,top if over else G-1.5),(X0+46,top+22 if over else G-12),(X0+66,y0+(5 if over else 75)),H_[1]]
    def dr(c): Q=cr(Pn,14,False); [line(c,a,b,2.6,FRD) for a,b in zip(Q,Q[1:])]
    def post(c):
        for s,h in zip((-1,1),H_): line(c,h,(h[0]+s*9,h[1]+(-3 if over else 4)),3.8,WT); c.fist(h,SKIN)
        if not over: dr(c)
    return front(0,0,hot='calf',arms=((27,35.5),(45,47)),lift=lift,pre=dr if over else None,post=post,legs=((11,44),(11,87)))
JR=[rope(True),rope(False)]
# stair climber
def stair(nu):
    lo,hi=(86,G-29),(116,G-47); hip=(93,G-113); a,b=(hi,lo) if nu else (lo,hi)
    def pre(c):
        for k in range(4): y=G-4-18*(k+1); box(c,78+k*30,y,202,y+20,FR if k%2==0 else FRD,1)
        for k in range(4): y=G-4-18*(k+1); box(c,76+k*30,y,106+k*30,y+4,PAD,1)
        line(c,(202,G-6),(202,G-170),6,FR); line(c,(68,G-3),(210,G-3),5,FRD); box(c,190,G-184,210,G-164,PAD,3); line(c,(116,G-128),(200,G-142),4.5,FR); line(c,(168,G-136),(168,G-76),4,FR)
    s=P(hip,6,T-3); return side(hip,6,a,(138,G-134),1,-1,'quad glute calf',ha=3,pre=pre,far=dict(foot=b),fl=(0,W))
SC=[stair(True),stair(False)]
# battle ropes
bh_=(58,an-76); bf=(72,an); bq=P(bh_,20,T-3); HU,HD=(bq[0]+50,bq[1]-4),(bq[0]+42,bq[1]+36)
def wave(c,h,ph,col):
    Q=[]; n=60
    for i in range(n+1):
        t=i/n; x=h[0]+(222-h[0])*t; y=h[1]+(G-5-h[1])*t**.8+ph*math.sin(t*3*math.pi)*17*(1-t)**.7; Q.append((x,min(G-3,y)))
    [line(c,a,b,4.4,col) for a,b in zip(Q,Q[1:])]
def br(nu):
    h,g=(HU,HD) if nu else (HD,HU); s=-1 if nu else 1
    return side(bh_,20,bf,h,1,-1,'delt core',ha=10,pre=lambda c:(wave(c,(g[0]+4,g[1]-1),-s,FR),c.dot((220,G-6),6,FRD)),mid=lambda c:wave(c,h,s,WT),far=dict(hand=g),fl=(0,W))
BR=[br(True),br(False)]
E=[('Jumping Jacks',JJ,'fb'),('High Knees',HK,'fb'),('Mountain Climbers',MC,'fb'),('Running',RU,'ca'),('Walking',WA,'ca'),('Cycling',CY,'ca'),('Elliptical Trainer (EFX)',EL,'ca'),('Rowing Machine',RO,'ca'),('Jump Rope',JR,'ca'),('Stair Climber',SC,'ca'),('Battle Ropes',BR,'ca')]

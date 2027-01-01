from kit import *
# --- benches
def press(hip,ta,ft,at,out,hot,db=False,el=(-1,27.8),top=(0,-59.4),pre=None,post=None,knee=None,toe=90,**k):
    sj=P(hip,ta,T-3); h1=(sj[0]+top[0],sj[1]+top[1]); h2=P(P(hip,ta,T*at),ta+90,out); kw=dict(hot=hot,ha=ta,na=ta,pre=pre or bn(hip,ta),post=post,knee=knee,toe=toe,**k)
    kw.update(dict(db=db) if db else dict(plate='front'))
    return [side(hip,ta,ft,h1,1,-1,**kw),side(hip,ta,ft,h2,1,-1,elbow=(h2[0]+el[0],h2[1]+el[1]),**kw)]
hi=(118,G-49); fi=(160,an); hf=(122,G-43); ff_=(163,an); IA=303
IB=press(hi,IA,fi,.88,15,'chest'); DBP=press(hf,270,ff_,.8,16,'chest',db=True); IDB=press(hi,IA,fi,.86,13,'chest',db=True)
hd_=(120,G-66); dt=251; dk_=(162,G-80); da=(170,G-37); n_=P((0,0),dt-90,1)
def dpre(c):
    u=P((0,0),dt,1); off=lambda t,o:(hd_[0]+u[0]*t+n_[0]*o,hd_[1]+u[1]*t+n_[1]*o)
    line(c,off(66,19),(off(66,19)[0],G-3),5,FR); line(c,off(-6,19),(off(-6,19)[0],G-3),5,FR); line(c,off(-6,19),(176,G-58),5,FR); line(c,(176,G-58),(176,G-32),5,FR); line(c,(off(66,19)[0]-8,G-3),(off(-6,19)[0]+12,G-3),5,FRD)
    line(c,off(-8,15),off(82,15),8,PAD)
def dpost(c): c.dot((178,G-45),6.5,PAD,RIM,1); c.dot((152,G-66),6.5,PAD,RIM,1)
DBB=press(hd_,dt,da,.68,14.5,'chest',pre=dpre,post=dpost,knee=dk_,toe=72,top=(6,-59))
CG=press(hf,270,ff_,.66,16,'tri',el=(1,27.8),top=(4,-59))
# --- pullover: one dumbbell, both hands
hq=(158,G-43); fq=(199,an); sf=P(hq,270,T-3)
def pull(hand,elbow,a): return side(hq,270,fq,hand,1,-1,'chest lats',ha=270,na=270,elbow=elbow,fl=(0,W),pre=bn(hq,270),mid=lambda c:hbell(c,P(hand,a,9),a))
pe1=P(sf,8,UA); pe2=P(sf,288,UA); PO=[pull(P(pe1,352,FA),pe1,0),pull(P(pe2,268,FA),pe2,262)]
sf=P(hf,270,T-3)
# --- skull crushers
def sk(db,low):
    e1=P(sf,0,UA); e2=P(sf,354,UA); o=[]
    for e,a in ((e1,0),(e2,low)): o.append(side(hf,270,ff_,P(e,a,FA),1,-1,'tri',ha=270,na=270,elbow=e,pre=bn(hf,270),pr=12,**(dict(db='long',dba=a+90) if db else dict(plate='front'))))
    return o
SC=sk(False,250); DSC=sk(True,240)
# --- cable lateral raise
X0=W/2; sy=an-TH-SH+1-T
def clr(hand,st):
    def pre(c):
        x=14; box(c,x-6,G-5,x+40,G,FRD); line(c,(x,sy-38),(x,G-4),5,FR); line(c,(x+34,sy-38),(x+34,G-4),5,FR); line(c,(x-2,sy-38),(x+36,sy-38),6,FR)
        for k in range(8): u=0 if k<4 else st; box(c,x+5,G-12-k*7-u,x+29,G-6-k*7-u,'#B9A8C4' if k<4 else WT,1)
        line(c,(x+17,sy-34),(x+17,G-61-st),1.3,CAB); c.dot((x+42,G-13),6.5,WT,RIM,1.2)
    def mid(c): line(c,(60,G-17),(X0+hand[0],sy+hand[1]),1.5,CAB)
    return pre,mid
def CLR(e,h,st): a,b=clr(h,st); return front(0,0,hot='delt',arms={1:(e,h),-1:((27,35),(25,62))},pre=a,mid=b)
CL=[CLR((25,36),(12,58),0),CLR((51.5,7),(79,5),20)]
# --- pike push-up
ph=(158,G-5); pfoot=(54,G-12)
pk1=side((93,G-91),142.9,pfoot,ph,1,-1,'delt',ha=146,toe=150,open_=90)
ps2=P((112,G-79),135,T-3); pk2=side((112,G-79),135,pfoot,ph,1,-1,'delt',ha=152,na=140,toe=150,open_=90,elbow=ik(ps2,ph,UA,FA,1))
# --- pec deck and seated presses
LEG=((19,9),(20,42)); SIT=46
def seat(back=True):
    def f(c):
        hy=an-TH-SH+1+SIT; box(c,X0-4,hy+8,X0+4,G-3,FR); box(c,X0-22,G-5,X0+22,G,FRD); back and box(c,X0-13,hy-T-10,X0+13,hy+4,PAD,5); box(c,X0-24,hy+5,X0+24,hy+13,PAD,4)
    return f
sY=sy+SIT
def pd(x,y):
    def pre(c):
        line(c,(X0,sY-52),(X0,G-4),7,FR); line(c,(X0-46,sY-52),(X0+46,sY-52),6,FR); seat()(c)
        for s in (1,-1): line(c,(X0+s*46,sY-52),(X0+s*(x+2),sY-46),5,FR); line(c,(X0+s*(x+2),sY-46),(X0+s*(x+2),sY-18),4,FR)
    def post(c):
        for s in (1,-1): box(c,X0+s*(x+(6 if s>0 else 6))-4.5,sY+y-34,X0+s*(x+6)+4.5,sY+y-2,PAD,4)
    return dict(pre=pre,post=post)
PD=[front(0,0,hot='chest',arms=((51,9),(50,-18)),legs=LEG,sit=SIT,**pd(50,9)),front(0,0,hot='chest',arms=((17,15),(15,-10)),legs=LEG,sit=SIT,**pd(15,15))]
DSP=[front(0,0,arms=((41,27),(40,-1)),db='h'),front(0,0,arms=((29,-26),(25,-54)),db='h')]
ARN=[front(0,0,arms=((16,28),(13,2)),legs=LEG,sit=SIT,pre=seat(),db='h'),front(0,0,arms=((29,-26),(25,-54)),legs=LEG,sit=SIT,pre=seat(),db='h')]
# --- front raise, pushdown, overhead extension
FRZ=[side(st,0,F,(ssh[0]+13,ssh[1]+57.5),1,hot='delt',ha=0,db=True),side(st,0,F,(ssh[0]+58.5,ssh[1]+1),1,hot='delt',ha=0,db=True)]
hc_=(88,an-88.5); tp=8; sc=P(hc_,tp,T-3); fc=(88,an); e1=P(sc,182,UA)
def pdn(a,st):
    h=P(e1,a,FA)
    def mid(c): line(c,(133,G-176),(h[0]+2,h[1]-4),1.4,CAB); line(c,(h[0]-7,h[1]+3),(h[0]+12,h[1]-3),3.4,WT)
    return side(hc_,tp,fc,h,1,-1,'tri',elbow=e1,ha=2,pre=stack(st,py=180),mid=mid)
PDN=[pdn(72,0),pdn(172,22)]
oe=P(ssh,4,UA)
def ohe(a): h=P(oe,a,FA); return side(st,0,F,h,1,hot='tri',ha=0,elbow=oe,post=lambda c:(hbell(c,(h[0]+2,h[1]+ (-9 if a<90 else 9)),0,8.5),c.fist(h,SKIN)))
OHE=[ohe(0),ohe(222)]
# --- push-up
def pu(y,x,pa,el): 
    sj=(x,G-y); sh=P(sj,pa,3); hp=P(sh,pa+180,T); f=P(hp,pa+180,TH+SH-.05); return side(hp,pa,f,(151,G-5),1,1,'chest tri',ha=pa-3,na=pa,toe=163,fl=(0,W),open_=90,elbow=el)
PU=[pu(64,150,68.6,None),pu(25,155,85.5,(137,G-29))]
# --- dips
BY=G-96; hx=118
def bars(c): line(c,(62,BY+4),(172,BY+4),5,FR); [line(c,(x,BY+4),(x,G-3),5,FR) for x in (70,164)]; line(c,(58,G-3),(176,G-3),5,FRD)
def dip(sj,ta,e):
    hip=P(sj,ta+180,T-3); kn=P(hip,172,TH); ft=P(kn,262,SH); return side(hip,ta,ft,(hx,BY),1,-1,'tri',ha=ta*.4,elbow=e,knee=kn,toe=205,pre=bars)
DP=[dip((hx+3,BY-59),6,None),dip((hx+23,BY-29),16,(hx-8,BY-27))]
E=[('Incline Barbell Bench Press',IB,'pu'),('Dumbbell Bench Press',DBP,'pu'),('Incline Dumbbell Press',IDB,'pu'),('Decline Barbell Bench Press',DBB,'pu'),('Close-Grip Bench Press',CG,'pu'),('Dumbbell Pullover',PO,'pu'),('Cable Lateral Raise',CL,'pu'),('Pike Push-ups',[pk1,pk2],'pu'),('Pec Deck Machine',PD,'pu'),('Dumbbell Shoulder Press',DSP,'pu'),('Dumbbell Front Raises',FRZ,'pu'),('Arnold Press',ARN,'pu'),('Tricep Pushdown (Cable)',PDN,'pu'),('Overhead Tricep Extension',OHE,'pu'),('Skull Crushers',SC,'pu'),('Dumbbell Skull Crushers',DSC,'pu'),('Push-ups',PU,'pu'),('Dips',DP,'pu')]

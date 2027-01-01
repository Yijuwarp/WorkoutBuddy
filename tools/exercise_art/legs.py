from kit import *
X0=W/2; QG='quad glute'
def bb(hip,ta): sh=P(hip,ta,T); return P(P(hip,ta,T-1),ta-90,9)
def bar(hip,ta,**k):
    b=bb(hip,ta); sj=P(hip,ta,T-3); return dict(hand=(b[0]+4,b[1]+3),elbow=P(P(sj,ta+180,24),ta-90,5),mid=lambda c:c.plate(b,16),**k)
def sd(hip,ta,foot,hot,hand=None,**k): hand=hand or k.pop('hand'); return side(hip,ta,foot,hand,1,-1,hot,**k)
def sq(ta,shin):
    k=P(F,shin,SH); return (k[0]-TH+.3,k[1]+1),ta
# squats
h2,t2_=sq(33,29); BS=[sd(st,2,F,QG,ha=0,**bar(st,2)),sd(h2,33,F,QG,ha=14,**bar(h2,33))]
def fsq(hip,ta):
    sj=P(hip,ta,T-3); b=P(P(hip,ta,T-1),ta+90,13); return side(hip,ta,F,(b[0]-1,b[1]-1),1,-1,'quad',ha=4,elbow=P(sj,96,29),mid=lambda c:c.plate(b,16))
h3,_=sq(16,36); FS=[fsq(st,0),fsq(h3,16)]
def dsq(hip,ta):
    sj=P(hip,ta,T-3); return side(hip,ta,F,(sj[0]+15,sj[1]-7),1,-1,QG,ha=4,elbow=(sj[0]+21,sj[1]+20),db='long',dba=86)
h4,_=sq(22,33); DS=[dsq(st,0),dsq(h4,22)]
def gob(hip,ta):
    sj=P(hip,ta,T-3); h=P(P(hip,ta,T*.84),ta+90,19); return side(hip,ta,F,h,1,-1,QG,ha=4,elbow=P(P(hip,ta,T*.44),ta+90,11),mid=lambda c:hbell(c,(h[0]+3,h[1]+4),0,9))
GS=[gob(st,0),gob(h4,22)]
# hack squat
hf=(160,G-24); hx=-38
def hack(d):
    hip=P(P(hf,hx,d),hx-90,9); sj=P(hip,hx,T-3)
    def pre(c):
        u=lambda p,a,b: P(P(p,hx,a),hx-90,b)
        a_,b_=u(hf,-4,30),u(hf,172,30); line(c,a_,b_,5,FR); line(c,b_,(b_[0],G-3),5,FR); line(c,(b_[0]-8,G-3),(178,G-3),5,FRD); line(c,u(hf,-8,26),u(hf,-8,-22),6,FRD); line(c,u(hf,-8,-16),(u(hf,-8,-16)[0],G-3),5,FR)
        line(c,u(hip,-2,16.5),u(hip,70,16.5),8,PAD); line(c,u(hip,60,20),u(hip,60,30),5,FR)
    def post(c): q=P(P(hip,hx,T+4),hx+90,1); line(c,q,P(q,hx-90,14),8,PAD); line(c,q,P(q,hx+90,10),4,FRD)
    h=P(P(hip,hx,T+6),hx+90,12); return side(hip,hx,hf,h,1,-1,'quad',ha=-22,toe=90+hx+2,pre=pre,mid=post,elbow=P(sj,112,23))
HS=[hack(85),hack(60)]
# lunges
def arr(c,x,y,d): line(c,(x,y),(x+26*d,y),3,FR); line(c,(x+26*d,y),(x+19*d,y-6),3,FR); line(c,(x+26*d,y),(x+19*d,y+6),3,FR)
lh=(84,an-48); ls=P(lh,6,T-3); BK=dict(knee=(77,an-5),foot=(34,an-8),toe=150); hd_=lambda s:(s[0]+4,s[1]+59)
def lun(db,swap=False,ar=0):
    k=dict(ha=2,db=db,**({} if db else dict(open_=176)),pre=(lambda c:arr(c,34 if ar<0 else 116,an-52 if ar<0 else an-84,ar)) if ar else None)
    if swap: return side(lh,6,BK['foot'],hd_(ls),1,-1,QG,knee=BK['knee'],toe=150,far=dict(foot=(127,an),knee=ik(lh,(127,an),TH,SH,-1),toe=90),**k)
    return side(lh,6,(127,an),hd_(ls),1,-1,QG,far=BK,**k)
def std(db): return side(st,0,F,hd_(ssh),1,-1,QG,ha=0,db=db,**({} if db else dict(open_=176)))
DWL=[std('long'),lun('long',ar=1),lun('long',True,1)]; WL=[std(False),lun(False,ar=1),lun(False,True,1)]
def dl(ar): return lun('long',ar=ar)
DRL=[std('long'),side(lh,6,(127,an),hd_(ls),1,-1,QG,ha=2,far=BK,db='long',pre=lambda c:arr(c,62,an-62,-1))]
BL=[BS[0],sd(lh,4,(127,an),QG,ha=2,far=BK,**bar(lh,4))]
# calf raises on a step
def ank(B,a): t=math.radians(a-90); return (B[0]-11*math.cos(t)+7*math.sin(t),B[1]-11*math.sin(t)-7*math.cos(t))
CBp=(116,G-20)
def calf(a,db):
    A=ank(CBp,a); hip=(A[0]-1,A[1]-88.7); sj=P(hip,0,T-3); return side(hip,0,A,hd_(sj),1,-1,'calf',ha=0,toe=a,db=db,**({} if db else dict(open_=176)),pre=lambda c:(box(c,109,G-20,158,G,FR,2),box(c,109,G-20,158,G-14,FRD,2)))
DCR=[calf(72,'long'),calf(128,'long')]; SCR=[calf(72,False),calf(128,False)]
# step-ups with dumbbells
BH=39
def bx(c): box(c,104,G-BH,164,G,FR,2); box(c,104,G-BH,164,G-BH+6,FRD,2)
u1=(90,an-85); us=P(u1,11,T-3); u2=(128,an-BH-88.5); ut=P(u2,0,T-3)
DSU=[side(u1,11,(127,an-BH),(us[0]+4,us[1]+59),1,-1,QG,ha=6,db='long',pre=bx,far=dict(foot=(80,an))),side(u2,0,(128,an-BH),(ut[0]+4,ut[1]+59),1,-1,QG,ha=0,db='long',pre=bx)]
# Bulgarian split squat
def bul(hip,ta):
    sj=P(hip,ta,T-3); rf=(46,G-49); kn=ik(hip,rf,TH,SH,-1)
    return side(hip,ta,(128,an),hd_(sj),1,-1,QG,ha=ta*.5,db='long',far=dict(foot=rf,knee=kn,toe=262),pre=lambda c:(box(c,22,G-42,66,G-33,PAD,4),[line(c,(x,G-33),(x,G-3),5,FR) for x in (32,56)])),kn
(bu1,_),(bu2,bk_)=bul((107,an-83),4),bul((96,an-50),12); BU=[bu1,bu2]
# hinges
gh=(80,an-82.5); GM=[sd(st,2,F,'ham',ha=0,**bar(st,2)),sd(gh,76,F,'ham',ha=62,**bar(gh,76))]
DRD=[side(st,0,F,(ssh[0]+12,ssh[1]+58),1,hot='ham glute',ha=0,db=True),side(gh,77,F,(112,an-36),1,hot='ham glute',ha=65,db=True)]
# lying leg curl
ch=(112,G-64); ck=(67,G-62)
def lc(a):
    f=P(ck,a,SH)
    def pre(c): line(c,(54,G-44),(194,G-44),8,PAD); [line(c,(x,G-40),(x,G-3),5,FR) for x in (72,178)]; line(c,(50,G-3),(194,G-3),5,FRD); line(c,(178,G-40),(190,G-22),4,FR)
    def post(c): q=P(P(ck,a,38),a+90 if 0 else a-90 if a<200 else a+90,0); n=P(P(ck,a,37),a+90,9); m=P(ck,a,2); line(c,(m[0]+0,m[1]+12),P(P(ck,a,37),a+90,16),4,FR); c.dot(n,6.5,PAD,RIM,1)
    return side(ch,90,f,(188,G-26),1,-1,'ham',ha=84,knee=ck,toe=(a+270)%360,pre=pre,post=post,fl=(0,W),elbow=(176,G-50))
LC=[lc(268),lc(378)]
# leg extension
eh=(78,G-62); ek=(123,G-63)
def le(a):
    f=P(ek,a,SH); ta=-8; s=P(eh,ta,T-3)
    def pre(c): line(c,P(P(eh,ta,2),ta-90,16.5),P(P(eh,ta,62),ta-90,16.5),8,PAD); line(c,(60,G-44),(114,G-44),8,PAD); [line(c,(x,G-40),(x,G-3),5,FR) for x in (66,106)]; line(c,(56,G-3),(132,G-3),5,FRD)
    def post(c): line(c,(ek[0]-4,ek[1]+9),P(P(ek,a,36),a+90,-4) if 0 else P(P(ek,a,34),a+90,3),3.5,FR); c.dot(P(P(ek,a,35),a-90,8.5),6.5,PAD,RIM,1)
    return side(eh,ta,f,(eh[0]+11,G-50),1,-1,'quad',ha=0,knee=ek,toe=a-90,pre=pre,post=post,elbow=(s[0]-9,s[1]+30))
LE=[le(188),le(94)]
# hip thrust
def ht(hip,sh_):
    ta=math.degrees(math.atan2(sh_[0]-hip[0],hip[1]-sh_[1]))%360; h=(hip[0]+5,hip[1]-16)
    return side(hip,ta,(153,an),h,-1,-1,'glute',ha=ta+(18 if ta<290 else 20),na=ta+8,plate='front',pr=20,pre=lambda c:(box(c,26,G-44,64,G-34,PAD,4),[line(c,(x,G-34),(x,G-3),5,FR) for x in (34,56)])),h
HT=[ht((101,G-20),(66,G-58))[0],ht((110,G-52),(58,G-55))[0]]
# seated calf raise
sh_=(74,G-60); SB=(126,G-14)
def sc(a):
    A=ank(SB,a); k=ik(sh_,A,TH,SH,-1)
    def pre(c): box(c,48,G-45,92,G-37,PAD,4); line(c,(70,G-37),(70,G-3),6,FR); line(c,(52,G-3),(170,G-3),5,FRD); box(c,119,G-14,150,G-3,FR,2); line(c,(160,G-3),(160,G-64),5,FR)
    def post(c): line(c,(160,G-60),(k[0]-2,k[1]-15),4.5,FR); c.plate((160,G-62),14); box(c,k[0]-17,k[1]-17,k[0]+4,k[1]-8,PAD,4)
    s=P(sh_,4,T-3); return side(sh_,4,A,(k[0]-8,k[1]-19),1,-1,'calf',ha=2,toe=a,pre=pre,post=post)
SC=[sc(70),sc(122)]
# sumo
LO=dict(sit=50,ts=.78,legs=((37,2),(42,38))); HI=dict(sit=5,legs=((25,42),(39,83)))
SU=[front(0,0,hot=QG,bar=((21,36),(9,64.5)),**LO),front(0,0,hot=QG,bar=((21,36),(9,63)),**HI)]
def dbv(y): return lambda c: (hbell(c,(X0,y+9),0,10),c.fist((X0-4,y),SKIN),c.fist((X0+4,y),SKIN))
yl=an-88+50-T*.78; yh=an-88+5-T
DSU2=[front(0,0,hot=QG,arms=((19,36),(4,61)),post=dbv(yl+61),**LO),front(0,0,hot=QG,arms=((20,36),(4,65)),post=dbv(yh+66),**HI)]
# side plank: front view turned on its side
def splank():
    f=front(0,0,hot='core',arms={1:((51.5,15.5),(60.6,-11)),-1:((39,30),(21,49))},legs=((5.5,44),(3.5,87))); f.paste(BG,(0,int(G*SS),W*SS,H*SS)) if 0 else None
    r_=f.rotate(-71,resample=Image.NEAREST,expand=True,fillcolor=BG); df=ImageChops.difference(r_,Image.new('RGB',r_.size,BG)).convert('L').point(lambda v:255 if v>14 else 0); b=df.getbbox(); r_=r_.crop(b)
    c=C(); c.im.paste(r_,(int((W*SS-r_.width)/2),int((G+1.5)*SS-r_.height))); return c.im
SP=[splank()]
# ab wheel
def ab(hip,ta,hand):
    def whl(c): c.dot(hand,10,IRON,RIM,1.5); c.dot(hand,4,STEEL)
    return side(hip,ta,(22,G-9),hand,1,-1,'core',ha=ta-4,knee=(66,G-9),toe=200,pre=None,mid=whl,fl=(0,W))
AB=[ab((60,G-54),70,(112,G-11)),ab((103,G-35),82,(208,G-11))]
E=[('Barbell Back Squat',BS,'le'),('Front Squat',FS,'le'),('Dumbbell Squat',DS,'le'),('Goblet Squat',GS,'le'),('Hack Squat (Machine)',HS,'le'),('Dumbbell Walking Lunges',DWL,'le',None,1),('Dumbbell Reverse Lunge',DRL,'le'),('Dumbbell Calf Raise',DCR,'le'),('Dumbbell Step-ups',DSU,'le',None,0),('Walking Lunges',WL,'le',None,1),('Bulgarian Split Squat',BU,'le'),('Barbell Lunge',BL,'le'),('Good Mornings',GM,'le'),('Dumbbell Romanian Deadlift',DRD,'le'),('Leg Curl (Machine)',LC,'le'),('Leg Extension (Machine)',LE,'le'),('Hip Thrust',HT,'le'),('Standing Calf Raise',SCR,'le'),('Seated Calf Raise',SC,'le'),('Sumo Deadlift',SU,'le'),('Dumbbell Sumo Deadlift',DSU2,'le'),('Side Plank',SP,'le'),('Ab Wheel Rollout',AB,'le')]

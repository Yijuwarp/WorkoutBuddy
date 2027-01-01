from kit import *
X0=W/2; sy=an-TH-SH+1-T; I=lambda a,b,s: ik(a,b,UA,FA,s)
up=lambda c,x,y0,y1:(line(c,(x,y0),(x,y1),3,FR),line(c,(x,y1),(x-6,y1+7),3,FR),line(c,(x,y1),(x+6,y1+7),3,FR))
# hinges
def hinge(hip,ta,hand,hot,**k): return side(hip,ta,F,hand,1,hot=hot,ha=ta-12,**k)
stand=lambda hot,**k: side(st,0,F,(ssh[0]+12,ssh[1]+58),1,hot=hot,ha=0,**k)
dh=(74,G-57); BD=[hinge(dh,61,(113,G-21),'back ham glute',plate='front',pr=21),stand('back ham glute',plate='front',pr=21)]
DD=[stand('back ham glute',db=True),hinge((76,an-60),60,(115,an-25),'back ham glute',db=True)]
RD=[stand('ham glute',plate='front',pr=19),hinge((80,an-82.5),77,(112,an-36),'ham glute',plate='front',pr=19)]
# one-arm row on a bench
rhp=(88,G-94); rsj=P(rhp,82,T-3); fr=dict(knee=(90,G-51),foot=(48,G-51),toe=180,hand=(137,G-49),nodb=1)
def rb(c): box(c,38,G-45,164,G-37,PAD,4); [line(c,(x,G-37),(x,G-3),5,FR) for x in (52,150)]; line(c,(44,G-3),(158,G-3),5,FRD)
DR=[side(rhp,82,(82,an),(rsj[0]+1,rsj[1]+59),1,-1,'back',ha=72,db='long',far=fr,pre=rb),side(rhp,82,(82,an),(110,G-86),1,-1,'back',ha=72,db='long',far=fr,pre=rb,elbow=(106,G-114))]
# seated cable row
shp=(62,G-44); sft=(147,G-33)
def scr(ta,hand,el,stk):
    def pre(c): stack(stk,x=172,py=72,px=168)(c); line(c,(26,G-26),(160,G-26),6,FR); line(c,(40,G-26),(40,G-3),5,FR); line(c,(150,G-26),(150,G-3),5,FR); line(c,(30,G-3),(176,G-3),5,FRD); box(c,40,G-33,90,G-25,PAD,3); line(c,(154,G-16),(162,G-54),6,FRD)
    def mid(c): line(c,(164,G-72),(hand[0]+12,hand[1]),1.4,CAB); line(c,(hand[0]+12,hand[1]),(hand[0],hand[1]-4),3,WT); line(c,(hand[0]+12,hand[1]),(hand[0],hand[1]+5),3,WT)
    return side(shp,ta,sft,hand,1,-1,'back',ha=ta*.5,toe=14,elbow=el,pre=pre,mid=mid,fl=(0,W))
a=P(shp,12,T-3); b=P(shp,-3,T-3); SCR=[scr(12,(a[0]+56,a[1]+17),None,0),scr(-3,(b[0]+17,b[1]+31),(b[0]-10,b[1]+30),22)]
# pull-ups from behind, chin-ups from the side
def pbar(y): return lambda c:(line(c,(X0-66,y),(X0+66,y),4.5,FR),[line(c,(X0+s*66,y),(X0+s*66,G-3),5,FR) for s in (1,-1)],line(c,(X0-74,G-3),(X0-58,G-3),5,FRD),line(c,(X0+58,G-3),(X0+74,G-3),5,FRD))
LB=((11.5,44),(11,66)); by=sy-4-48
PU=[front(0,0,hot='lats',back=True,lift=4,legs=LB,arms=((37,-22),(47,-48)),pre=pbar(by)),front(0,0,hot='lats',back=True,lift=47,legs=LB,arms=((45,25),(47,-5)),pre=pbar(by))]
CB=(124,G-198)
def chin(sj,ta,el):
    hip=P(sj,ta+180,T-3); kn=P(hip,170,TH); ft=P(kn,238,SH)
    def pre(c): line(c,(CB[0]+18,CB[1]),(CB[0]+18,G-3),5,FR); line(c,(CB[0]+18,CB[1]),CB,4,FR); line(c,(CB[0]-2,G-3),(CB[0]+34,G-3),5,FRD)
    return side(hip,ta,ft,CB,1,-1,'lats bicep',ha=ta*.3,knee=kn,toe=180,elbow=el,pre=pre,mid=lambda c:c.dot(CB,5.6,WT,RIM,1))
CU=[chin((118,CB[1]+59),0,None),chin((106,CB[1]+13),-9,(125,CB[1]+33))]
# inverted row
hl_=(208,G-10)
def inv(a_,hand,el):
    hip=P(hl_,270+a_,TH+SH-.1); ta=270+a_
    def pre(c): line(c,(hand[0],hand[1]-26),(hand[0],G-3),5,FR); line(c,(hand[0]-16,G-3),(hand[0]+16,G-3),5,FRD)
    return side(hip,ta,hl_,hand,1,1,'back',ha=ta,na=ta,toe=12+a_,elbow=el,pre=pre,fl=(0,W),mid=lambda c:c.dot(hand,5.6,WT,RIM,1))
hp2=P(hl_,295,TH+SH-.1); hb=P(P(hp2,295,T*.9),25,15); IR=[inv(9,hb,None),inv(25,hb,(hb[0]+5,hb[1]+27.5))]
# face pull
fc=(84,an); fh=(83,an-88.5); fs=P(fh,0,T-3); py=G-(fs[1]-20)
def fp(hand,el,stk):
    def mid(c): line(c,(138,G-py),(hand[0]+14,hand[1]+(1 if stk else -1)),1.4,CAB); line(c,(hand[0]+14,hand[1]+(1 if stk else -1)),(hand[0]-5,hand[1]+1),3.2,'#CDB2F5' if 0 else FRD)
    return side(fh,0,fc,hand,1,-1,'rear trap',ha=0,elbow=el,pre=stack(stk,x=150,py=py,px=145),mid=mid)
FP=[fp((fs[0]+57,fs[1]-13),None,0),fp((fs[0]+9,fs[1]-21),(fs[0]-17,fs[1]-4),22)]
# curls
DC=[front(0,0,hot='bicep',arms=((26,36.5),(29,63)),db='e'),front(0,0,hot='bicep',arms=((26,36.5),(33,10)),db='h')]
ce=P(ssh,177,UA)
def cu(a,**k): return side(st,0,F,P(ce,a,FA),1,hot='bicep',ha=0,elbow=ce,**k)
BC=[cu(164,plate='front',pr=16),cu(30,plate='front',pr=16)]; HC=[cu(158,db='long',dba=84),cu(28,db='long',dba=112)]
# preacher
ph=(74,G-50); pta=14; ps=P(ph,pta,T-3); pe=P(ps,130,UA)
def pr_(a):
    n=P((0,0),220,10); q=lambda t:(P(ps,130,t)[0]+n[0],P(ps,130,t)[1]+n[1])
    def pre(c): line(c,q(38),(q(38)[0],G-3),6,FR); line(c,(56,G-3),(q(38)[0]+14,G-3),5,FRD); line(c,(70,G-31),(70,G-3),6,FR); box(c,52,G-38,92,G-31,PAD,3); line(c,q(12),q(44),9,PAD)
    return side(ph,pta,(117,an),P(pe,a,FA),1,-1,'bicep',ha=12,elbow=pe,pre=pre,plate='front',pr=12)
PC=[pr_(118),pr_(8)]
# chest-supported row
ch=(86,G-91); cs=P(ch,45,T-3)
def cpre(c):
    off=lambda t,o: P(P(ch,45,t),135,o); m=off(40,20); line(c,m,(m[0]+4,G-3),5,FR); line(c,(64,G-3),(146,G-3),5,FRD); line(c,off(2,20),(off(2,20)[0],G-3),5,FR); line(c,off(-4,16.5),off(52,16.5),8,PAD)
CS=[side(ch,45,(56,an),h,1,-1,'back',ha=42,db='long',elbow=e,pre=cpre) for h,e in (((cs[0]+2,cs[1]+59),None),((cs[0]-14,cs[1]+35),(cs[0]-23,cs[1]+9)))]
# reverse fly, from the front
def rf(e,hd):
    c=C(); y0=an-84
    for s in (1,-1):
        h=(X0+s*9,y0); k=(X0+s*13,an-43); f=(X0+s*14,an); c.limb(k,f,[(t,(x+y)/2,(x+y)/2) for t,x,y in P_SH],SKIN,None); fshoe(c,f,SHOE,s); c.limb(h,k,[(t,(x+y)/2,(x+y)/2) for t,x,y in P_TH],SKIN,None); c.poly(c.shape(h,k,[(-.15,10,10),(.25,11.3,11.3),(.6,10.2,10.2)]),SHO)
    c.poly(cr([(X0+x,y0+y) for x,y in ((-19,-14),(0,-18),(19,-14),(20,6),(0,10),(-20,6))]),SHO)
    c.poly(cr([(X0+x,y0+y) for x,y in ((-14,-14),(0,-15.5),(14,-14),(22,-7),(24,3),(15,11),(0,13),(-15,11),(-24,3),(-22,-7))]),TOP)
    for s in (1,-1):
        a_=(X0+s*21,y0-1); E_=(X0+s*e[0],y0+e[1]); H_=(X0+s*hd[0],y0+hd[1]); c.limb(a_,E_,P_UA,SKIN,None,edge=1); c.limb(E_,H_,P_FA,SKIN); c.dot(E_,5.2,SKIN)
        c.patch(a_,E_,[(-.27,0),(-.16,6.4),(.06,8.3),(.28,6.6),(.5,.4),(.28,-6.6),(.06,-8.3),(-.16,-6.4)]); c.fist(H_,SKIN); c.dot(H_,8.6,IRON,RIM,1.3); c.dot(H_,2.6,STEEL)
    c.poly(cr([(X0+x,y0+y) for x,y in ((-7,2),(7,2),(8,14),(-8,14))]),SKSH); c.dot((X0,y0+14),10.4,SKIN); c.poly(cr([(X0+x,y0+13+y) for x,y in ((-10.6,1),(-8.5,-7),(0,-11),(8.5,-7),(10.6,1),(7,4),(0,5.5),(-7,4))]),HAIR)
    return c.im
RF=[rf((25,30),(15,57)),rf((52,-3),(79,-9))]
# shrugs and upright rows
SA=((26,36),(28,63)); SR=[front(0,0,hot='trap',arms=SA,db='e'),front(0,0,hot='trap',arms=((26,28),(28,55)),db='e',shrug=8,pre=lambda c:[up(c,X0+s*50,sy+16,sy-10) for s in (1,-1)])]
DU=[front(0,0,hot='delt trap',arms=((25,36),(13,60)),db='h'),front(0,0,hot='delt trap',arms=((51,4),(27,19)),db='h')]
BU=[front(0,0,hot='delt trap',bar=((25,36),(13,62))),front(0,0,hot='delt trap',bar=((51,4),(24,17)))]
# concentration curl
kh=(82,G-50); ks_=P(kh,38,T-3); ke=(121,G-58)
def cc(h):
    def pre(c): box(c,48,G-33,100,G-25,PAD,3); [line(c,(x,G-26),(x,G-3),5,FR) for x in (56,90)]
    return side(kh,38,(104,an),h,1,-1,'bicep',ha=34,elbow=ke,knee=(110,G-48),far=dict(knee=(124,G-50),foot=(128,an),hand=(122,G-64),elbow=(104,G-66),nodb=1),db=True,pre=pre)
KC=[cc((123,G-30)),cc((133,G-83))]
E=[('Barbell Deadlift',BD,'pl'),('Dumbbell Deadlift',DD,'pl'),('Romanian Deadlift',RD,'pl'),('Dumbbell Row',DR,'pl'),('Seated Cable Row',SCR,'pl'),('Pull-ups',PU,'pl'),('Chin-ups',CU,'pl'),('Inverted Row',IR,'pl'),('Face Pulls',FP,'pl'),('Dumbbell Bicep Curls',DC,'pl'),('Barbell Bicep Curl',BC,'pl'),('Hammer Curls',HC,'pl'),('Preacher Curl',PC,'pl'),('Chest-Supported Row',CS,'pl'),('Reverse Fly (Dumbbell)',RF,'pl'),('Shrugs',SR,'pl'),('Dumbbell Upright Row',DU,'pl'),('Barbell Upright Row',BU,'pl'),('Concentration Curl',KC,'pl')]

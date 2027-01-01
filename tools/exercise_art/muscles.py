from kit import *
from cardio import RU
A=((32,33),(38,60))
def m(hot,back=False): return front(0,0,hot=hot,arms=A,back=back)
# muscle group: picture, colour of the workout it belongs to, centre x, centre y, width shown
MUSCLES={
 'chest':(m('chest'),'pu',115,97,76),'shoulders':(m('delt'),'pu',115,90,88),'triceps':(m('upperarm',True),'pu',115,94,112),
 'back':(m('lats trap',True),'pl',115,104,86),'lats':(m('lats',True),'pl',115,108,86),'traps':(m('trap',True),'pl',115,86,80),'biceps':(m('upperarm'),'pl',115,94,112),
 'quads':(m('quads'),'le',115,162,80),'hamstrings':(m('hams',True),'le',115,172,84),'glutes':(m('glutes',True),'le',115,144,80),'calves':(m('calves',True),'le',115,196,80),
 'core':(m('core'),'fb',115,112,82),'full_body':(front(0,0,hot='chest delt core quads',arms=((41,-20),(36,-47))),'fb',115,128,218),
 'cardio':(RU[0],'ca',110,G-88,196)}

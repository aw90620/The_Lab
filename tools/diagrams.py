"""Generates plan/diagrams.json: two-frame stick figures per movement pattern, as plain lines/circles/rects in a 100x100 box.
Angles are degrees from vertical; positive leans the segment toward the front (+x). Chain: ankle -> knee -> hip -> shoulder -> head; shoulder -> elbow -> wrist."""
import json, math
def seg(p, ang, L): a = math.radians(ang); return (p[0] + L * math.sin(a), p[1] - L * math.cos(a))
def pose(shin=0, thigh=0, torso=0, uarm=0, farm=0, load='bar', lying=False, ground=True, bench=False, extra=None, ankle=(50, 92)):
    L = dict(shin=20, thigh=20, torso=24, uarm=14, farm=14)
    knee = seg(ankle, shin, L['shin']); hip = seg(knee, thigh, L['thigh']); sh = seg(hip, torso, L['torso']); head = seg(sh, torso, 9)
    el = seg(sh, uarm, L['uarm']); wr = seg(el, farm, L['farm']); foot = (ankle[0] + 8, ankle[1])
    pts = dict(ankle=ankle, knee=knee, hip=hip, sh=sh, head=head, el=el, wr=wr, foot=foot)
    if lying:  # rotate 90° so the back lies on a bench: figure built upright then turned
        def rot(p): return (50 + (p[1] - 60) , 60 + (p[0] - 50) * -1 + 10)
        pts = {k: rot(v) for k, v in pts.items()}
    lines = [[*pts['foot'], *pts['ankle']], [*pts['ankle'], *pts['knee']], [*pts['knee'], *pts['hip']], [*pts['hip'], *pts['sh']], [*pts['sh'], *pts['el']], [*pts['el'], *pts['wr']]]
    circles = [[*pts['head'], 6]]
    rects = []
    if load == 'bar': circles.append([*pts['wr'], 4.5])
    if load == 'db': circles.append([*pts['wr'], 3])
    if load == 'bar' or load == 'db': pass
    if ground and not lying: lines.append([10, 92, 90, 92])
    if bench: rects.append([22, 66, 56, 5])
    if extra: lines += extra.get('lines', []); circles += extra.get('circles', []); rects += extra.get('rects', [])
    r = lambda v: round(v, 1)
    return dict(lines=[[r(x) for x in l] for l in lines], circles=[[r(x) for x in c] for c in circles], rects=[[r(x) for x in q] for q in rects])
D = {
 'squat': [pose(shin=0, thigh=0, torso=0, uarm=-150, farm=-60, load='bar'), pose(shin=35, thigh=-95, torso=30, uarm=-160, farm=-60, load='bar')],
 'hinge': [pose(shin=0, thigh=0, torso=0, uarm=180, farm=180, load='bar'), pose(shin=5, thigh=-25, torso=80, uarm=170, farm=180, load='bar')],
 'deadlift': [pose(shin=25, thigh=-70, torso=55, uarm=175, farm=180, load='bar'), pose(shin=0, thigh=0, torso=0, uarm=180, farm=180, load='bar')],
 'bench': [pose(shin=0, thigh=0, torso=0, uarm=90, farm=0, load='bar', lying=True, bench=True), pose(shin=0, thigh=0, torso=0, uarm=90, farm=90, load='bar', lying=True, bench=True)],
 'incline': [pose(shin=0, thigh=0, torso=0, uarm=110, farm=0, load='db', lying=True, bench=True), pose(shin=0, thigh=0, torso=0, uarm=120, farm=120, load='db', lying=True, bench=True)],
 'ohp': [pose(uarm=120, farm=-100, load='bar'), pose(uarm=5, farm=0, load='bar')],
 'pullup': [pose(uarm=0, farm=0, load='bar', ground=False, extra={'lines': [[20, 8, 80, 8]]}), pose(shin=15, thigh=-25, uarm=165, farm=-110, load='bar', ground=False, extra={'lines': [[20, 8, 80, 8]]}, ankle=(50, 80))],
 'row': [pose(shin=10, thigh=-30, torso=70, uarm=150, farm=180, load='bar'), pose(shin=10, thigh=-30, torso=70, uarm=-150, farm=100, load='bar')],
 'lunge': [pose(uarm=180, farm=180, load='db'), pose(shin=0, thigh=-90, torso=5, uarm=180, farm=180, load='db', extra={'lines': [[50, 72, 28, 92], [28, 92, 18, 88]]})],
 'hipthrust': [pose(shin=-60, thigh=90, torso=135, uarm=90, farm=100, load='bar', ground=True, ankle=(62, 92)), pose(shin=-10, thigh=95, torso=95, uarm=110, farm=120, load='bar', ankle=(62, 92))],
 'curl': [pose(uarm=180, farm=180, load='db'), pose(uarm=180, farm=-20, load='db')],
 'triceps': [pose(uarm=-10, farm=-165, load='db'), pose(uarm=-10, farm=-10, load='db')],
 'pushdown': [pose(uarm=180, farm=-90, load='db', extra={'lines': [[72, 8, 72, 60]]}), pose(uarm=180, farm=170, load='db', extra={'lines': [[72, 8, 72, 60]]})],
 'lateral': [pose(uarm=175, farm=175, load='db'), pose(uarm=85, farm=85, load='db')],
 'facepull': [pose(uarm=90, farm=90, load='db', extra={'lines': [[80, 14, 80, 60]]}), pose(uarm=-100, farm=90, load='db', extra={'lines': [[80, 14, 80, 60]]})],
 'fly': [pose(uarm=120, farm=120, load='db', ground=True), pose(uarm=20, farm=10, load='db')],
 'carry': [pose(uarm=180, farm=180, load='db', extra={'lines': [[60, 92, 72, 80]]}), pose(thigh=15, shin=-15, uarm=180, farm=180, load='db')],
 'jump': [pose(shin=30, thigh=-80, torso=35, uarm=170, farm=170, load='none'), pose(shin=-5, thigh=10, torso=-5, uarm=-30, farm=-20, load='none', ankle=(50, 60), extra={'rects': [[62, 72, 30, 20]]})],
 'plank': [pose(shin=70, thigh=90, torso=90, uarm=180, farm=90, load='none', ankle=(12, 92)), pose(shin=70, thigh=90, torso=90, uarm=180, farm=90, load='none', ankle=(12, 92))],
 'deadbug': [pose(shin=180, thigh=90, torso=90, uarm=180, farm=180, load='none', ankle=(70, 72)), pose(shin=120, thigh=100, torso=90, uarm=100, farm=100, load='none', ankle=(74, 80))],
 'calf': [pose(uarm=180, farm=180, load='bar', extra={'rects': [[40, 88, 20, 4]]}), pose(shin=-5, uarm=180, farm=180, load='bar', ankle=(52, 82), extra={'rects': [[40, 88, 20, 4]], 'lines': [[52, 82, 56, 92]]})],
 'legext': [pose(shin=180, thigh=90, torso=0, uarm=170, farm=170, load='none', ankle=(70, 82), extra={'rects': [[28, 60, 44, 6]]}), pose(shin=90, thigh=90, torso=0, uarm=170, farm=170, load='none', ankle=(90, 60), extra={'rects': [[28, 60, 44, 6]]})],
 'legcurl': [pose(shin=90, thigh=90, torso=0, uarm=170, farm=170, load='none', ankle=(90, 60), extra={'rects': [[28, 60, 44, 6]]}), pose(shin=170, thigh=90, torso=0, uarm=170, farm=170, load='none', ankle=(68, 80), extra={'rects': [[28, 60, 44, 6]]})],
 'dip': [pose(uarm=0, farm=0, load='none', ground=False, extra={'lines': [[30, 40, 70, 40]]}, ankle=(50, 95)), pose(shin=20, thigh=-30, torso=10, uarm=-100, farm=60, load='none', ground=False, extra={'lines': [[30, 40, 70, 40]]}, ankle=(50, 95))],
 'sled': [pose(shin=35, thigh=-20, torso=50, uarm=-50, farm=-40, load='none', extra={'rects': [[74, 70, 16, 22]]}), pose(shin=45, thigh=-30, torso=50, uarm=-50, farm=-40, load='none', ankle=(40, 92), extra={'rects': [[74, 70, 16, 22]]})],
 'clean': [pose(shin=25, thigh=-70, torso=55, uarm=175, farm=180, load='bar'), pose(shin=20, thigh=-60, torso=10, uarm=-110, farm=-170, load='bar')],
 'pushpress': [pose(shin=15, thigh=-25, torso=0, uarm=120, farm=-100, load='bar'), pose(uarm=5, farm=0, load='bar')],
 'nordic': [pose(shin=90, thigh=0, torso=0, uarm=150, farm=100, load='none', ankle=(70, 92)), pose(shin=90, thigh=60, torso=60, uarm=150, farm=100, load='none', ankle=(70, 92))],
 'strides': [pose(shin=-20, thigh=30, torso=-5, uarm=-60, farm=-80, load='none', ankle=(40, 92), extra={'lines': [[55, 72, 72, 86]]}), pose(shin=20, thigh=-30, torso=-5, uarm=60, farm=-70, load='none', ankle=(62, 92), extra={'lines': [[48, 72, 30, 84]]})],
 'mobility': [pose(shin=0, thigh=-90, torso=10, uarm=0, farm=0, load='none', extra={'lines': [[50, 72, 24, 92]]}), pose(shin=0, thigh=-90, torso=40, uarm=30, farm=0, load='none', extra={'lines': [[50, 72, 24, 92]]})],
}
def raw(lines, circles, rects=[]): return dict(lines=lines, circles=circles, rects=rects)
G=[10,92,90,92]
D['hipthrust'] = [raw([[14,54,22,54],[22,54,46,78],[46,78,64,68],[64,68,68,92],[46,78,52,62],G],[[9,50,6],[46,66,4.5]],[[8,54,16,6]]),
                  raw([[14,54,22,54],[22,54,46,56],[46,56,64,60],[64,60,68,92],[46,56,50,44],G],[[9,50,6],[46,46,4.5]],[[8,54,16,6]])]
D['deadbug'] = [raw([[22,86,52,86],[52,86,52,64],[52,64,70,64],[24,86,24,62],G],[[13,86,6]]),
                raw([[22,86,52,86],[52,86,84,78],[24,86,4,74],G],[[13,86,6]])]
D['legext'] = [raw([[36,34,36,60],[36,60,60,60],[60,60,60,84],[36,42,46,60],[36,60,36,78]],[[36,26,6]],[[30,60,30,5]]),
               raw([[36,34,36,60],[36,60,60,60],[60,60,84,58],[36,42,46,60],[36,60,36,78]],[[36,26,6]],[[30,60,30,5]])]
D['legcurl'] = [raw([[36,34,36,60],[36,60,60,60],[60,60,84,58],[36,42,46,60],[36,60,36,78]],[[36,26,6]],[[30,60,30,5]]),
                raw([[36,34,36,60],[36,60,60,60],[60,60,52,82],[36,42,46,60],[36,60,36,78]],[[36,26,6]],[[30,60,30,5]])]
D['jump'] = [pose(shin=30, thigh=-80, torso=35, uarm=170, farm=170, load='none'), pose(uarm=-20, farm=-10, load='none', ankle=(74, 72), extra={'rects': [[60, 72, 30, 20]]})]
D['ohp'] = [pose(uarm=160, farm=-170, load='bar'), pose(uarm=5, farm=0, load='bar')]
D['pushpress'] = [pose(shin=15, thigh=-25, uarm=160, farm=-170, load='bar'), pose(uarm=5, farm=0, load='bar')]
D['carry'] = [pose(uarm=180, farm=180, load='db'), pose(thigh=15, shin=-15, uarm=180, farm=180, load='db')]

# Hyrox stations
D['skierg'] = [pose(shin=5, thigh=-10, torso=10, uarm=-150, farm=-170, load='none', extra={'lines': [[78, 8, 78, 92], [74, 8, 82, 8]]}), pose(shin=15, thigh=-40, torso=45, uarm=120, farm=170, load='none', extra={'lines': [[78, 8, 78, 92], [74, 8, 82, 8]]})]
D['sledpush'] = D['sled']
D['sledpull'] = [pose(shin=-20, thigh=30, torso=-25, uarm=120, farm=160, load='none', extra={'rects': [[6, 74, 16, 18]], 'lines': [[22, 80, 48, 62]]}), pose(shin=-25, thigh=40, torso=-35, uarm=-100, farm=100, load='none', extra={'rects': [[12, 74, 16, 18]], 'lines': [[28, 80, 40, 70]]})]
D['burpeebj'] = [pose(shin=70, thigh=90, torso=90, uarm=180, farm=90, load='none', ankle=(12, 92)), pose(shin=-10, thigh=20, torso=-10, uarm=-40, farm=-30, load='none', ankle=(44, 62), extra={'lines': [[20, 96, 80, 96]]})]
D['rowerg'] = [pose(shin=120, thigh=-100, torso=20, uarm=160, farm=180, load='none', ankle=(76, 84), extra={'rects': [[12, 84, 76, 4]], 'lines': [[70, 84, 70, 72], [66, 72, 74, 72]]}), pose(shin=100, thigh=-80, torso=-20, uarm=-150, farm=90, load='none', ankle=(76, 84), extra={'rects': [[12, 84, 76, 4]], 'lines': [[70, 84, 70, 72], [66, 72, 74, 72]]})]
D['farmers'] = D['carry']
D['sandbaglunge'] = [pose(uarm=-120, farm=-150, load='none', extra={'rects': [[40, 24, 20, 8]]}), pose(shin=0, thigh=-90, torso=5, uarm=-120, farm=-150, load='none', extra={'lines': [[50, 72, 28, 92], [28, 92, 18, 88]], 'rects': [[40, 24, 20, 8]]})]
D['wallball'] = [pose(shin=35, thigh=-95, torso=30, uarm=-120, farm=-150, load='none', extra={'lines': [[86, 4, 86, 92]], 'circles': [[62, 48, 5]]}), pose(uarm=10, farm=0, load='none', extra={'lines': [[86, 4, 86, 92]], 'circles': [[80, 14, 5]]})]
json.dump(D, open('engine/src/main/resources/plan/diagrams.json', 'w'), separators=(',', ':'))
print(len(D), 'patterns')

"""Generate the four original, editable OneThing vector animations (no external assets)."""
import json
import math
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'app/src/main/res/raw'
ART = ROOT / 'docs/motion'
ORBIT = json.loads((ROOT / 'tools/completion-orbit.json').read_text(encoding='utf-8'))
def retime(ms):
    for (a,b),(c,d) in zip(ORBIT['retime'],ORBIT['retime'][1:]):
        if ms <= c: return b+(ms-a)/(c-a)*(d-b)
    return ORBIT['totalMs']

def orbit_position(ms):
    cx, cy = ORBIT['center']; hx, hy = ORBIT['home']
    if ms <= ORBIT['startMs'] or ms >= ORBIT['endMs']:
        return [hx, hy, 0]
    start = math.atan2(hy-cy, hx-cx)
    u = (ms-ORBIT['startMs'])/(ORBIT['endMs']-ORBIT['startMs'])
    eased = (1-math.cos(math.pi*u))/2
    a = start + ORBIT['sweepRadians']*eased
    r = math.hypot(hx-cx, hy-cy)
    return [round(cx+r*math.cos(a),6), round(cy+r*math.sin(a),6), 0]

def orbit_track(delay=0):
    times = [0] + list(range(ORBIT['startMs'], ORBIT['endMs']+delay+1, ORBIT['sampleMs'])) + [ORBIT['totalMs']]
    return [(t,orbit_position(t-delay)) for t in times]
PATH = 'M34,35 C34,32.5 35.4,30.7 37.6,29.4 L59.8,16.8 C62.1,15.5 65,15.3 67.3,16.4 C69.6,17.5 71,19.8 71,22.4 L71,84 C71,87.3 68.3,90 65,90 L57.6,90 C54.3,90 51.6,87.3 51.6,84 L51.6,40.2 L43.5,44.9 C40.9,46.4 37.6,45.9 35.6,43.7 C34.6,42.6 34,41.1 34,39.6 Z'

def color(h):
    return [int(h[i:i+2],16)/255 for i in (0,2,4)] + [1]

def fixed(v): return {'a':0,'k':v}

def track(points, linear=False):
    return {'a':1,'k':[{'t':(ms if linear else retime(ms))*0.06,'s':v if isinstance(v,list) else [v],
        **({'e':points[i+1][1] if isinstance(points[i+1][1],list) else [points[i+1][1]],
            'o':{'x':[0.33],'y':[0.33 if linear else 0]},'i':{'x':[0.67],'y':[0.67 if linear else 1]}} if i+1<len(points) else {})}
        for i,(ms,v) in enumerate(points)]}

def shape_from_path():
    tokens=re.findall(r'[MLCZ]|-?\d+(?:\.\d+)?',PATH)
    verts=[]; ins=[]; outs=[]; i=0
    while i<len(tokens):
        cmd=tokens[i]; i+=1
        if cmd=='Z': break
        n=6 if cmd=='C' else 2
        p=[float(t)*10 for t in tokens[i:i+n]]; i+=n
        end=p[-2:]
        if cmd=='C':
            outs[-1]=[p[j]-verts[-1][j] for j in (0,1)]
            incoming=[p[j+2]-end[j] for j in (0,1)]
        else: incoming=[0,0]
        verts.append(end); ins.append(incoming); outs.append([0,0])
    return {'v':verts,'i':ins,'o':outs,'c':True}

def fill(c): return {'ty':'fl','c':fixed(color(c)),'o':fixed(100),'r':1}

def layer(name,shapes,position=None,opacity=None,scale=None):
    return {'ddd':0,'ind':1,'ty':4,'nm':name,'sr':1,'ip':0,'op':180,'st':0,'bm':0,
        'ks':{'o':opacity or fixed(100),'r':fixed(0),'p':position or fixed([540,540,0]),
              'a':fixed([540,540,0]),'s':scale or fixed([100,100,100])},'shapes':shapes}

def ellipse(radius,c):
    return [{'ty':'el','p':fixed([540,540]),'s':fixed([radius*2,radius*2])},fill(c)]

def generate(milestone):
    # One shared circular arc around the logo; global easing, no per-sample stutter.
    travel=orbit_track()
    dot_shapes=ellipse(75,'FABF45')
    dot_shapes[-1]['c']=track([(0,color('FABF45')),(980,color('FABF45')),(1250,color('59AD5E'))])
    dot=layer('Brand dot • light / arc / green',dot_shapes,track(travel,linear=True),
        track([(0,0),(120,0),(260,100)]),
        track([(0,[85,85,100]),(260,[100,100,100]),(400,[125,125,100]),
               (520,[105,105,100]),(980,[100,100,100])]))
    check_shape={'v':[[508,540],[531,563],[577,515]],'i':[[0,0]]*3,'o':[[0,0]]*3,'c':False}
    check=layer('Completion check',[{'ty':'sh','ks':fixed(check_shape)},
        {'ty':'st','c':fixed(color('FFFFFF')),'o':fixed(100),'w':fixed(12),'lc':2,'lj':2}],
        fixed([820,780,0]),track([(0,0),(1110,0),(1250,100)]))
    logo=layer('A1 original logo',[{'ty':'sh','ks':fixed(shape_from_path())},fill('141414')],
        opacity=track([(0,0),(120,0),(260,100)]),
        scale=track([(0,[61.2,61.2,100]),(120,[61.2,61.2,100]),(260,[72,72,100])]))
    glow=layer('Soft vector glow',ellipse(100+milestone*0.1,'FFE9A8'),track(travel,linear=True),
        track([(0,0),(260,0),(400,32),(520,16),(980,10),(1250,0)]),
        track([(0,[90,90,100]),(400,[115,115,100]),(520,[100,100,100])]))
    particles=[]
    count={0:2,3:3,7:4,30:5}[milestone]
    for i in range(count):
        a=(i/count)*math.pi*2
        particles.append(layer('Soft light %d'%i,ellipse(6,'FABF45'),
            track([(0,[820,780,0]),(980,[820,780,0]),
                   (1330,[820+math.cos(a)*125,780+math.sin(a)*125,0])]),
            track([(0,0),(1000,0),(1120,35),(1400,0)])))
    trails=[layer('Open arc soft trail '+str(i),ellipse(50-i*9,'FABF45'),
        track(orbit_track(i*20),linear=True),
        track([(0,0),(520,0),(600,18-i*3),(880,18-i*3),(980,0)])) for i in range(1,4)]
    layers=[check,dot,logo,glow]+trails+particles
    for i,l in enumerate(layers): l['ind']=i+1
    return {'v':'5.12.2','fr':60,'ip':0,'op':180,'w':1080,'h':1080,'nm':'OneThing • '+str(milestone),
            'ddd':0,'assets':[],'layers':layers,'markers':[{'tm':108,'cm':'native_result_text','dr':0}]}

OUT.mkdir(parents=True,exist_ok=True); ART.mkdir(parents=True,exist_ok=True)
for n in (0,3,7,30):
    name='complete_success' if n==0 else f'complete_streak_{n}'
    data=json.dumps(generate(n),ensure_ascii=False,separators=(',',':'))
    assert len(data.encode()) < 200_000
    (OUT/f'{name}.json').write_text(data,encoding='utf-8')
    print(name,len(data.encode()),'bytes')

# Portable storyboard: the authoritative A1 curve remains editable SVG paths.
frames=[]
for i,(ms,label,c) in enumerate([(120,'按下 / 聚焦','FABF45'),(400,'黄点亮起','FABF45'),
        (700,'整圈绕行','FABF45'),(980,'归位变绿','FABF45'),(1250,'完成 / 文案','59AD5E'),(1650,'安静停留','59AD5E')]):
    x=30+(i%3)*370; y=80+(i//3)*405
    ms=round(retime(ms)); px,py,_=orbit_position(ms); dx=px/10; dy=py/10
    frames.append(f'<g transform="translate({x} {y})"><rect width="340" height="370" rx="24" fill="#FDFBF7"/>'
        f'<text x="24" y="36" font-size="16">{ms} ms · {label}</text><g transform="translate(62 58) scale(2)">'
        f'<path d="{PATH}" fill="#141414"/><circle cx="{dx}" cy="{dy}" r="7.5" fill="#{c}"/></g>'
        f'<text x="170" y="308" text-anchor="middle" font-size="22">'+('今天完成' if c=='59AD5E' else '')+'</text></g>')
(ART/'completion-keyframes.svg').write_text('<svg xmlns="http://www.w3.org/2000/svg" width="1140" height="920" viewBox="0 0 1140 920"><rect width="1140" height="920" fill="#EFECE6"/><g font-family="Microsoft YaHei, sans-serif" fill="#141414"><text x="30" y="42" font-size="26">一件 · Logo 点亮完成动效 / 3000 ms</text>'+''.join(frames)+'</g></svg>',encoding='utf-8')

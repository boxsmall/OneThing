"""Check exported Lottie geometry against the brand orbit, not just JSON validity."""
import json
import math
from pathlib import Path

root=Path(__file__).resolve().parents[1]
results=[]
reference=None
for path in sorted((root/'app/src/main/res/raw').glob('complete_*.json')):
    data=json.loads(path.read_text(encoding='utf-8'))
    dot=next(l for l in data['layers'] if l['nm'].startswith('Brand dot'))
    glow=next(l for l in data['layers'] if l['nm']=='Soft vector glow')
    keys=dot['ks']['p']['k']
    assert keys==glow['ks']['p']['k'], 'Glow must stay attached to the moving dot'
    assert reference is None or keys==reference, 'Milestones must use the same orbit'
    reference=keys
    moving=[k for k in keys if 600-1e-6 <= k['t']/0.06 <= 1800+1e-6]
    radius=math.hypot(280,280)
    logo=next(l for l in data['layers'] if l['nm']=='A1 original logo')
    scale=logo['ks']['s']['k'][-1]['s'][0]/100
    shape=logo['shapes'][0]['ks']['k']
    # The Bezier hull is inside this circle; reserve room for the pulsing dot.
    hull=[]
    for v,ins,outs in zip(shape['v'],shape['i'],shape['o']):
        hull.extend([[v[0]+h[0],v[1]+h[1]] for h in [[0,0],ins,outs]])
    ink_radius=max(math.hypot(540+(x-540)*scale-540,540+(y-540)*scale-500) for x,y in hull)
    assert radius-ink_radius>75*1.05, 'Full orbit must not cross the number 1'
    for key in moving:
        x,y,_=key['s']
        assert abs(math.hypot(x-540,y-500)-radius)<.001, 'Return must follow the arc, not a chord'
        assert 0<x-103 and x+103<1080 and y-103>0 and y+103<1080, 'Dot or glow clipped'
        assert key['o']['x']==key['o']['y'] and key['i']['x']==key['i']['y'], 'Per-sample easing causes stutter'
    top=min(moving,key=lambda k:k['s'][1])
    assert top['s'][1]<110, 'Orbit must reach above the number 1'
    angles=[math.atan2(k['s'][1]-500,k['s'][0]-540) for k in moving]
    swept=sum((b-a+math.pi)%(2*math.pi)-math.pi for a,b in zip(angles,angles[1:]))
    assert abs(swept+2*math.pi)<.001, 'Must travel a complete 360 degree circle exactly once'
    assert min(k['s'][0] for k in moving)<150 and max(k['s'][1] for k in moving)>890
    assert data['op']==180 and data['fr']==60
    assert moving[0]['s']==moving[-1]['s']==[820,780,0]
    assert len(path.read_bytes())<200_000
    results.append({'asset':path.name,'bytes':path.stat().st_size,'sampleCount':len(moving),'top':top['s'][:2],'end':moving[-1]['s'][:2]})
report={'source':'用户本轮明确选择完整绕一圈后归位；完成反馈延长至 3 秒，绕行占 1.2 秒','checks':['四种场景轨迹一致','光晕与黄点同路','恰好完整一圈 360°','经过上方、左侧、底部','精确回原点','点与光晕不裁切','采样之间线性插值避免逐段停顿','每个资源小于 200 KB','60 fps、180 帧、3 秒'],'assets':results}
(root/'docs/figma/orbit-verification.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(report,ensure_ascii=False))

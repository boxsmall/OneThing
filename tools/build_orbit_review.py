"""Publish the current Android Lottie resources, explicitly labelled as such."""
import json
import shutil
from pathlib import Path

root=Path(__file__).resolve().parents[1]
out=root/'docs/figma'
assets={p.stem:json.loads(p.read_text(encoding='utf-8')) for p in (root/'app/src/main/res/raw').glob('complete_*.json')}
html='''<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>一件 · 修正后的完成动效</title><style>
*{box-sizing:border-box}body{margin:0;background:#fdfbf7;color:#141414;font-family:system-ui,"Microsoft YaHei",sans-serif;text-align:center}.scene{height:75vh;display:flex;flex-direction:column;justify-content:center}#logo{width:min(64vw,250px);height:min(64vw,250px);margin:0 auto}h2{font-size:clamp(18px,6vw,26px);margin:14px 0}p{font-size:clamp(11px,4vw,15px);margin:12px}button{font:inherit;font-size:12px;border:1px solid #ddd7ca;border-radius:10px;background:transparent;padding:10px;cursor:pointer;margin:4px}small{font-size:10px;color:#77736d}input{width:80%;accent-color:#59ad5e}</style>
<div class="scene"><div id="logo"></div><div id="copy"><h2 id="title"></h2><p id="streak"></p><p id="hint"></p></div></div><input aria-label="动画时间轴" id="time" type="range" min="0" max="3000" step="10" value="2100"><div><button id="play">播放一次</button><button id="slow">慢速核对</button></div><small>App 实际动画资源 · 完整一圈 · 3 秒</small>
<script src="lottie.min.js"></script><script>const assets=ASSETS;const k=new URLSearchParams(location.search).get('variant')||'first',startup=k==='startup',special=['3','7','30'].includes(k),n=special?k:k==='first'?1:8;
document.getElementById('title').textContent=k==='first'?'你已经开始了':'今天完成';document.getElementById('streak').textContent='连续第 '+n+' 天';document.getElementById('hint').textContent=({first:'第一天，也很重要','3':'节奏开始形成了','7':'你已经坚持一周了','30':'这件事正在成为生活的一部分'})[k]||'明天继续';
const resource=structuredClone(assets[special?'complete_streak_'+k:'complete_success']);if(startup)resource.layers.find(l=>l.nm==='A1 original logo').ks.s={a:0,k:[100,100,100]};const animation=lottie.loadAnimation({container:document.getElementById('logo'),renderer:'svg',loop:false,autoplay:false,animationData:resource}),time=document.getElementById('time');let raf;const total=startup?1200:3000;if(startup){time.max=1200;document.getElementById('title').textContent='一件';document.getElementById('streak').textContent='一次，只坚持一件事。';document.getElementById('hint').textContent='';document.querySelector('small').textContent='品牌启动 · 1.2 秒 · 点击可进入';document.getElementById('logo').style.width='min(38vw,136px)';document.getElementById('logo').style.height='min(38vw,136px)';}
function render(ms){if(startup){animation.goToAndStop(18,true);const logo=document.getElementById('logo'),copy=document.getElementById('copy'),enter=Math.min(1,ms/420),fade=Math.min(1,(1200-ms)/180);logo.style.opacity=enter*fade;logo.style.transform='scale('+(.9+.1*enter)+')';copy.style.opacity=Math.max(0,Math.min(1,(ms-180)/360))*fade;time.value=ms;return;}animation.goToAndStop(Math.min(ms,2990)*.06,true);time.value=ms;document.getElementById('copy').style.opacity=Math.max(0,Math.min(1,(ms-1800)/300))}function play(speed){cancelAnimationFrame(raf);let start;function tick(t){start??=t;let ms=Math.min(total,(t-start)*speed);render(ms);if(ms<total)raf=requestAnimationFrame(tick)}raf=requestAnimationFrame(tick)}animation.addEventListener('DOMLoaded',()=>render(startup?900:2100));document.getElementById('play').onclick=()=>play(1);document.getElementById('slow').onclick=()=>play(.25);time.oninput=()=>{cancelAnimationFrame(raf);render(+time.value)};
</script></html>'''
(out/'motion-player.html').write_text(html.replace('ASSETS',json.dumps(assets,ensure_ascii=False,separators=(',',':'))),encoding='utf-8')
for name in ['lottie.min.js','lottie-web-LICENSE.md']:
    shutil.copyfile(root/'docs/motion'/name,out/name)
print('Current-resource review player ready')

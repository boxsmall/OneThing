"""Package an offline preview with the separately installed MIT lottie-web player."""
import json
import shutil
import sys
from pathlib import Path

root=Path(__file__).resolve().parents[1]
out=root/'docs/motion'
player=Path(sys.argv[1])
shutil.copyfile(player/'build/player/lottie.min.js',out/'lottie.min.js')
shutil.copyfile(player/'LICENSE.md',out/'lottie-web-LICENSE.md')
assets={p.stem:json.loads(p.read_text(encoding='utf-8')) for p in (root/'app/src/main/res/raw').glob('complete_*.json')}
html='''<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>一件 · 完成动效预览</title><style>
*{box-sizing:border-box}body{margin:0;background:#efece6;color:#141414;font-family:system-ui,"Microsoft YaHei",sans-serif}
main{max-width:1000px;margin:auto;padding:32px 24px}h1{font-size:28px}p{color:#67645d;line-height:1.7}.layout{display:flex;gap:40px;align-items:center;flex-wrap:wrap}
.phone{width:360px;max-width:100%;height:680px;border:1px solid #d8d4cb;border-radius:32px;background:#fdfbf7;overflow:hidden;display:flex;align-items:center;justify-content:center}
#scene{width:100%;text-align:center}#motion{width:250px;height:250px;margin:auto}#copy{min-height:128px;padding:0 20px}h2{font-size:26px;margin:12px 0}#streak{font-size:18px;font-weight:600}#subtitle{font-size:14px}
.controls{flex:1;min-width:240px}label{display:block;margin:20px 0 8px}select,button{font:inherit;border:1px solid #d8d4cb;background:#fdfbf7;border-radius:12px;padding:12px 16px}button{cursor:pointer;margin:12px 8px 0 0}button.primary{background:#141414;color:#fff}input[type=range]{width:100%;accent-color:#59ad5e}small{color:#67645d}a{color:inherit}
</style><main><h1>一件 · 点亮今天</h1><p>Logo 点亮完成动效 · 3000 ms · 离线预览</p><div class="layout"><div class="phone"><div id="scene"><div id="motion"></div><div id="copy"><h2 id="title"></h2><div id="streak"></div><p id="subtitle"></p></div></div></div><div class="controls">
<label for="variant">完成场景</label><select id="variant"><option value="first">首次完成</option><option value="normal">普通完成</option><option value="3">连续第 3 天</option><option value="7">连续第 7 天</option><option value="30">连续第 30 天</option></select>
<label for="time">关键帧 / <span id="stamp">0 ms</span></label><input id="time" type="range" min="0" max="3000" step="10" value="0"><button class="primary" id="play">播放一次</button><button id="result">查看结果</button>
<p><small>暖白背景由界面绘制，动态文字不嵌入动画。拖动时间轴检查各阶段；自动播放结束后保留结果供审阅。</small></p><a href="completion-keyframes.svg">打开可编辑关键帧</a></div></div></main>
<script src="lottie.min.js"></script><script>const assets=ASSETS;
const variant=document.getElementById('variant'),time=document.getElementById('time'),scene=document.getElementById('scene'),copy=document.getElementById('copy');let animation,raf;
function render(ms){time.value=ms;document.getElementById('stamp').textContent=Math.round(ms)+' ms';animation.goToAndStop(Math.min(ms,2800)*.06,true);scene.style.opacity=Math.min(1,ms/180);copy.style.opacity=Math.max(0,Math.min(1,(ms-1800)/300));}
function select(){cancelAnimationFrame(raf);if(animation)animation.destroy();const v=variant.value,n=['3','7','30'].includes(v)?Number(v):v==='first'?1:4;
document.getElementById('title').textContent=v==='first'?'你已经开始了':'今天完成';document.getElementById('streak').textContent='连续第 '+n+' 天';document.getElementById('subtitle').textContent=({'first':'第一天，也很重要','3':'节奏开始形成了','7':'你已经坚持一周了','30':'这件事正在成为生活的一部分'})[v]||'明天继续。';
animation=lottie.loadAnimation({container:document.getElementById('motion'),renderer:'svg',loop:false,autoplay:false,animationData:structuredClone(assets[['3','7','30'].includes(v)?'complete_streak_'+v:'complete_success'])});animation.addEventListener('DOMLoaded',()=>render(2800));}
variant.onchange=select;time.oninput=()=>{cancelAnimationFrame(raf);render(Number(time.value))};document.getElementById('result').onclick=()=>{cancelAnimationFrame(raf);render(2800)};document.getElementById('play').onclick=()=>{cancelAnimationFrame(raf);let start;function tick(t){start??=t;const ms=Math.min(t-start,3000);render(ms);if(ms<3000)raf=requestAnimationFrame(tick)}raf=requestAnimationFrame(tick)};select();
</script></html>'''
(out/'preview.html').write_text(html.replace('ASSETS',json.dumps(assets,ensure_ascii=False,separators=(',',':'))),encoding='utf-8')
print('Offline preview ready')

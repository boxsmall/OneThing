"""Package the actual Figma exports into an offline review page."""
import json
from pathlib import Path
from html import escape

ROOT = Path(__file__).resolve().parents[1] / 'docs' / 'figma'
state = json.loads((ROOT / 'rebuild-state.json').read_text(encoding='utf-8'))
gallery = json.loads((ROOT / 'gallery.json').read_text(encoding='utf-8'))
docs = [json.loads((ROOT / f'{p}-document.json').read_text(encoding='utf-8')) for p in ['main', 'motion', 'system']]
def walk(n):
    yield n
    for c in n.get('children', []):
        yield from walk(c)
nodes = {n['id']: n for d in docs for top in d['children'] for n in walk(top)}
node_pages = {n['id']: d['pageId'] for d in docs for top in d['children'] for n in walk(top)}
audit = json.loads((ROOT / 'verification.json').read_text(encoding='utf-8'))
# SVG GROUP coordinates need their own transform; only layout/clipping FRAME bounds are checked here.
audit['clipping'] = []
for n in nodes.values():
    if n['type'] != 'FRAME':
        continue
    for c in n.get('children', []):
        if not c.get('visible', True):
            continue
        if c['x'] < -.5 or c['y'] < -.5 or c['x'] + c['width'] > n['width'] + .5 or c['y'] + c['height'] > n['height'] + .5:
            audit['clipping'].append({'id': c['id'], 'parent': n['name'], 'name': c['name']})
audit['boundsCheckScope'] = 'FRAME 子节点边界；SVG GROUP 的变换不按布局容器计算'
audit['invalidDestinations'] = []
for entry in audit['reactions']:
    for reaction in entry['reactions']:
        for action in reaction.get('actions', []):
            dest = action.get('destinationId')
            if dest and (dest not in nodes or node_pages.get(entry['nodeId']) != node_pages.get(dest)):
                audit['invalidDestinations'].append({'source': entry['nodeId'], 'destination': dest})
(ROOT / 'verification.json').write_text(json.dumps(audit, ensure_ascii=False, indent=2), encoding='utf-8')
cards = []
for item in gallery:
    key = item['key']
    title = nodes[item['nodeId']]['name']
    category = 'icons' if key.startswith('iconPicker') else 'motion' if (key.startswith('motion') or key=='startup') else 'extra' if key in ['about','time','rename','createOff','invalid','settingsOff','denied'] else 'main'
    variant={'startup':'startup','motionFirst':'first','motionOrdinary':'normal','motion3':'3','motion7':'7','motion30':'30'}.get(key,'first')
    media = (f'<iframe loading="lazy" title="{escape(title)}：App 动画资源" src="motion-player.html?variant={variant}&revision=fullcircle3" style="width:100%;aspect-ratio:390/844;border:1px solid #e4dfd6;border-radius:20px"></iframe>'
             if category == 'motion' else f'<a href="{key}.png" target="_blank" aria-label="查看{escape(title)}大图"><img loading="lazy" src="{key}.png" alt="{escape(title)}"></a>')
    cards.append(f'<article data-category="{category}"><h2>{escape(title)}</h2>{media}</article>')
cards.append('<article data-category="icons" style="grid-column:1/-1;max-width:720px"><h2>八种卡通目标图标 · 与手机使用同一套原图</h2><img src="goal-icons.png" alt="走路、阅读、睡眠、喝水、拉伸、学习、吃药、其他" style="aspect-ratio:auto"></article>')
html = '''<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>一件 · Figma 设计交付</title>
<style>*{box-sizing:border-box}body{margin:0;background:#f4f1eb;color:#141414;font-family:"Segoe UI","Microsoft YaHei",sans-serif}header{padding:56px 6vw 30px;max-width:1450px;margin:auto}.brand{color:#59ad5e;font-size:32px;font-weight:800}h1{font-size:clamp(30px,4vw,48px);margin:20px 0 14px;letter-spacing:-1px}p{line-height:1.8;color:#77736d;max-width:900px}.meta{display:flex;gap:12px;flex-wrap:wrap;font-size:14px}.meta span{background:#fff;padding:9px 14px;border-radius:24px}nav{display:flex;gap:8px;margin:26px 0 0;flex-wrap:wrap}button{font:inherit;cursor:pointer;border:1px solid #d7d2c9;background:transparent;color:#141414;padding:10px 20px;border-radius:99px}button[aria-pressed=true]{background:#141414;color:#fff;border-color:#141414}main{padding:12px 6vw 64px;max-width:1450px;margin:auto;display:grid;grid-template-columns:repeat(auto-fit,minmax(235px,1fr));gap:28px}article{min-width:0;max-width:390px}h2{font-size:14px;font-weight:500;color:#77736d;margin:0 0 12px}img,video{display:block;width:100%;aspect-ratio:390/844;border:1px solid #e4dfd6;border-radius:20px;background:#fdfbf7;box-shadow:0 8px 24px #211b0d08}article[hidden]{display:none}a{color:inherit}footer{padding:24px 6vw 48px;color:#77736d;font-size:13px;line-height:1.8}</style>
<header><div class="brand">1.</div><h1>一件，从今天开始。</h1><p>这是新 Figma 文件的实际导出画面。页面文字、组件和布局可在 Figma 中继续编辑；下面可查看主流程、辅助状态，并播放五种完成动效和品牌启动。动效播放器使用与 Figma 共用路径参数的 App 实际资源，可慢速核对。</p><div class="meta"><span>3 个设计页面</span><span>36 个界面与状态画面</span><span>85 处原型连接</span><span>3 秒完成反馈 · 1.2 秒启动</span></div><nav aria-label="筛选画面"><button data-filter="main" aria-pressed="true">主流程</button><button data-filter="icons" aria-pressed="false">卡通图标</button><button data-filter="motion" aria-pressed="false">完成动效</button><button data-filter="extra" aria-pressed="false">辅助状态</button><button data-filter="all" aria-pressed="false">全部画面</button></nav></header><main>''' + ''.join(cards) + '''</main><footer>在 Figma 的「01 主流程」中选中「01 欢迎」，点击右上角播放即可预览。<br>此页面展示真实导出的设计；输入、统计与系统通知为示例状态。图标选择原型展示走路，八种图标的实际选择、保存和更换请在手机验收版体验。本次 Figma 后续视频导出超时；播放器已切换为修正后的 App 实际资源（60 fps），不展示旧路径视频。</footer><script>function filter(key){document.querySelectorAll('article').forEach(a=>a.hidden=key!=='all'&&a.dataset.category!==key);document.querySelectorAll('button').forEach(b=>b.setAttribute('aria-pressed',b.dataset.filter===key));document.querySelectorAll('video').forEach(v=>v.pause())}document.querySelectorAll('button').forEach(b=>b.onclick=()=>filter(b.dataset.filter));filter(['motion','icons','extra','all'].includes(location.hash.slice(1))?location.hash.slice(1):'main');</script></html>'''
(ROOT / 'index.html').write_text(html, encoding='utf-8')
print(json.dumps({'screens': len(state['screens']), 'gallery': len(gallery), 'reactionNodes': len(audit['reactions']), 'boundsIssues': len(audit['clipping']), 'invalidDestinations': len(audit['invalidDestinations'])}))

export async function polish(call,s,D,X){
  const svg='<svg xmlns="http://www.w3.org/2000/svg" width="64" height="14" viewBox="0 0 64 14"><g fill="#141414"><rect x="1" y="9" width="3" height="4" rx=".5"/><rect x="5" y="6" width="3" height="7" rx=".5"/><rect x="9" y="3" width="3" height="10" rx=".5"/><circle cx="27" cy="11" r="1.3"/><rect x="42" y="4" width="15" height="6" rx="1"/><rect x="61" y="5" width="2" height="4" rx=".5"/></g><g stroke="#141414" fill="none" stroke-width="1.4" stroke-linecap="round"><path d="M19 4Q27 -2 35 4M22 7Q27 3 32 7"/><rect x="40" y="2" width="20" height="10" rx="2"/></g></svg>';
  if(!s.components.SystemStatus){const r=await call('import_svg',{svg,parentId:s.systemBoard,name:'系统状态图标'});s.components.SystemStatus={id:(await call('create_component',{fromNodeId:r.nodeId,name:'状态/系统图标'})).nodeId};}
  for(const [key,id] of Object.entries(s.screens)){
    const r=(await call('get_node',{nodeId:id})).node;if(!r)continue;
    const bar=r.children.find(n=>n.name==='系统状态栏');if(bar&&!bar.children.some(n=>n.type==='INSTANCE')){const old=bar.children.find(n=>n.type==='TEXT'&&n.name!=='9:41');if(old)await call('delete_nodes',{nodeIds:[old.id]});await D.instance(bar.id,'SystemStatus');}
    const nodes=X.walk(r);
    if(['create','createOff','invalid','rename'].includes(key)){const box=nodes.find(n=>n.type==='FRAME'&&n.name==='走路 20 分钟');if(box){const arrow=box.children.find(n=>n.type==='TEXT'&&n.name==='›');if(arrow)await call('set_visible',{nodeId:arrow.id,visible:false});}}
    if(['record','settings','settingsOff','about','rename','time','historySettings','historyResult','historyCreate','end'].includes(key)){
      for(const n of nodes){if((n.type==='INSTANCE'&&n.name==='Back')||(n.type==='FRAME'&&['返回首页','返回设置','取消','返回','继续坚持','保存','确定'].includes(n.name))||(n.type==='INSTANCE'&&['取消','继续坚持','保存','确定'].includes(n.name)))await call('set_reactions',{nodeId:n.id,reactions:[{trigger:{type:'ON_CLICK'},actions:[{type:'BACK'}]}]});}
    }
    if(key.startsWith('motionDone')){const original='motion'+({1:'First',8:'Ordinary',3:'3',7:'7',30:'30'})[key.slice(10)];for(const n of nodes){if(n.type==='TEXT'&&n.name==='设置 ›')await call('set_text',{nodeId:n.id,characters:'反馈预览'});if(n.type==='FRAME'&&n.name==='查看记录 ›'){const t=n.children.find(c=>c.type==='TEXT');await call('set_text',{nodeId:t.id,characters:'重新播放反馈'});await call('set_reactions',{nodeId:n.id,reactions:[{trigger:{type:'ON_CLICK'},actions:[{type:'NODE',destinationId:s.screens[original],navigation:'NAVIGATE',transition:null}]}]});}}}
  }
  const guide=await D.frame(s.pages.system,'交付说明 · 2026-09-13',{w:1040,pad:40,gap:24,x:1000,y:0,fill:'Paper'});s.guide=guide;
  await D.text(guide,'一件 · V1 设计交付','H1');
  await D.note(guide,'根据已确认的产品范围与完成动效重建。主要画面为 390 × 844，中文文字可编辑，按钮和图标为组件，颜色绑定本地变量。');
  await D.text(guide,'从这里预览','H2');
  await D.note(guide,'01 主流程：选中“01 欢迎”，点击右上角播放。\n欢迎 → 创建目标 → 新目标首页 → 首次完成 → 已完成。\n设置、记录、结束目标及历史入口已连接；返回控件按来路返回。');
  await D.text(guide,'完成反馈 · 3 秒','H2');
  await D.note(guide,'02 完成反馈与动效：首次、普通、3 天、7 天、30 天五种版本，均带真实 Motion 时间轴；可播放或拖动时间轴查看。主流程另有对应动效画面，避免跨页跳转失效。');
  await D.note(guide,'120–300 ms 标识进入\n300–600 ms 黄点点亮\n600–1800 ms 完整一圈后归位\n1800–2100 ms 完成文案\n2100–2800 ms 停留\n2800–3000 ms 淡出');
  await D.text(guide,'原型与 App 的边界','H2');
  await D.note(guide,'原型用于预览页面与交互方向，输入、统计和系统通知采用示例状态。真实日期计算、数据库持久化、系统授权、关闭动画和后台恢复由 Android 应用实现；不把原型连接等同于真机测试。');
  await D.text(guide,'本地交付','H2');
  await D.note(guide,'项目：E:/01OneThing\n动效：app/src/main/res/raw/complete_*.json\n完整动效预览：docs/motion/preview.html\nFigma 重建记录与导出：docs/figma/\n全部保留 A1 原始曲线，未加入 14 天奖励、多目标、账号或云同步。');
  return guide;
}

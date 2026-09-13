// Reuse the product's approved raster illustrations in editable Figma components.
export async function buildGoalIcons(call, s, fs, D) {
  const icons=[['walk','走路'],['read','阅读'],['sleep','睡眠'],['water','喝水'],['stretch','拉伸'],['study','学习'],['medicine','吃药'],['other','其他']];
  s.goalIcons ??= {components:{},fields:{},reactions:[],updated:[]};
  const g=s.goalIcons;
  const save=()=>fs.writeFile('E:/01OneThing/docs/figma/rebuild-state.json',JSON.stringify(s,null,2));
  const link=async(id,target)=>{const reactions=[{trigger:{type:'ON_CLICK'},actions:[{type:'NODE',destinationId:target,navigation:'NAVIGATE',transition:null}]}];await call('set_reactions',{nodeId:id,reactions});g.reactions.push({nodeId:id,reactions});};
  async function instance(parent,key,size=64){const id=(await call('create_instance',{componentId:g.components[key],parentId:parent,name:'目标图标/'+key})).nodeId;await call('resize_nodes',{nodeIds:[id],width:size,height:size});return id;}
  if(!g.board){g.board=await D.frame(s.pages.system,'八种卡通目标图标',{w:720,pad:32,gap:24,fill:'Paper',x:1000,y:0});await D.text(g.board,'目标图标','H1');await D.note(g.board,'创建时选择，设置中更换。图标随目标保存，历史保留原选择。');await save();}
  for(let i=0;i<icons.length;i+=4){
    const missing=icons.slice(i,i+4).filter(([k])=>!g.components[k]);if(!missing.length)continue;
    const row=await D.frame(g.board,'图标组',{w:656,mode:'HORIZONTAL',gap:24});
    for(const [key,label] of missing){const cell=await D.frame(row,label,{w:146,align:'CENTER',gap:12});const img=await call('import_image',{data:(await fs.readFile(`E:/01OneThing/design/Android Adaptive Icon/goal-icons/master-png/ic_goal_${key}.png`)).toString('base64'),parentId:cell,name:'目标图标/'+label,width:96,height:96});await call('set_corner_radius',{nodeId:img.nodeId,radius:18});g.components[key]=(await call('create_component',{fromNodeId:img.nodeId,name:'目标图标/'+label})).nodeId;await D.text(cell,label,'Label');await save();}
  }
  async function field(key,index){if(g.fields[key])return;const n=(await call('get_node',{nodeId:s.screens[key]})).node;const b=n.children.find(c=>c.name==='页面内容');const r=await D.frame(b.id,'目标图标',{w:342,h:80,hug:false,pad:16,mode:'HORIZONTAL',align:'CENTER',gap:12,fill:'White'});await D.border(r);await call('set_corner_radius',{nodeId:r,radius:16});await instance(r,'walk',48);const col=await D.frame(r,'图标名称',{w:174,gap:2});await D.text(col,'目标图标','Body');await D.text(col,'走路','Caption','Muted');await D.text(r,'更换 ›','Body','Muted');await call('reparent_nodes',{nodeIds:[r],newParentId:b.id,index});g.fields[key]=r;g.updated.push(key);await save();}
  for(const k of ['create','createOff','invalid'])await field(k,5);
  for(const k of ['settings','settingsOff'])await field(k,1);
  for(const k of ['home','homeFirst','done','doneFirst','interrupted','motionDone1','motionDone8','motionDone3','motionDone7','motionDone30']){
    if(g.updated.includes(k))continue;const n=(await call('get_node',{nodeId:s.screens[k]})).node;const b=n.children.find(c=>c.name==='页面内容');if(!b)continue;const old=b.children.find(c=>c.name==='LogoYellow');const id=await instance(b.id,'walk');await call('reparent_nodes',{nodeIds:[id],newParentId:b.id,index:old?b.children.indexOf(old):1});if(old)await call('delete_nodes',{nodeIds:[old.id]});g.updated.push(k);await save();
  }
  for(const k of ['historySettings','historyCreate','historyResult']){
    if(g.updated.includes(k))continue;const n=(await call('get_node',{nodeId:s.screens[k]})).node;const b=n.children.find(c=>c.name==='页面内容');const cards=b.children.filter(c=>c.children?.[0]?.type==='TEXT'&&/分钟|睡觉/.test(c.name));
    for(let i=0;i<cards.length;i++){const card=cards[i];const title=card.children[0];const row=await D.frame(card.id,'图标与目标',{w:302,mode:'HORIZONTAL',gap:12,align:'CENTER'});await instance(row,['walk','read','sleep'][i],48);await call('reparent_nodes',{nodeIds:[title.id],newParentId:row});await call('reparent_nodes',{nodeIds:[row],newParentId:card.id,index:0});}
    g.updated.push(k);await save();
  }
  for(const [key,origin,index] of [['iconPickerCreate','create',24],['iconPickerSettings','settings',25]]){
    if(s.screens[key])continue;
    const {id,body}=await D.screen(key,'选择目标图标 · '+(origin==='create'?'创建':'设置'),index);const n=(await call('get_node',{nodeId:id})).node;const status=n.children[0];await call('delete_nodes',{nodeIds:[status.children[1].id]});await D.instance(status.id,'SystemStatus');
    await D.text(body,'选择目标图标','H2');
    for(let i=0;i<8;i+=2){const row=await D.frame(body,'图标选项',{w:342,mode:'HORIZONTAL',gap:12});for(const [k,label] of icons.slice(i,i+2)){const tile=await D.frame(row,label,{w:165,h:112,hug:false,pad:8,gap:8,align:'CENTER',fill:k==='walk'?'GreenSoft':'White'});await D.border(tile);await call('set_corner_radius',{nodeId:tile,radius:16});await instance(tile,k);await D.text(tile,label,'Body');if(k==='walk')await link(tile,s.screens[origin]);}}
    await D.gap(body,1,true);const cancel=await D.button(body,'取消',null,'Neutral');await link(cancel,s.screens[origin]);g.updated.push(key);await save();
  }
  for(const [k,id] of Object.entries(g.fields))await link(id,s.screens[k.startsWith('settings')?'iconPickerSettings':'iconPickerCreate']);
  await D.note(g.board,'彩色图案为原始 PNG，组件尺寸与布局可编辑。原型展示走路选项；八种选择、保存及更换均在 App 中实现。');
  await save();return g;
}

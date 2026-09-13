// Rebuild through the installed Figwright local Plugin API relay.
// The caller supplies a session-pinned, schema-validated RPC function.
export function designer(call, state) {
  const s=state;
  const C={Paper:'FDFBF7',Ink:'141414',Muted:'77736D',Green:'59AD5E',GreenSoft:'E8F3E8',Yellow:'F5B838',LogoYellow:'FABF45',Glow:'FFE9A8',Danger:'E05252',Border:'E9E4DB',White:'FFFFFF'};
  const rgb=h=>({r:parseInt(h.slice(0,2),16)/255,g:parseInt(h.slice(2,4),16)/255,b:parseInt(h.slice(4,6),16)/255});
  const op=(tool,params)=>({tool,params});
  // The installed 0.5 release has a narrower atomic-op allowlist than main.
  const batch=async ops=>{const results=[];for(const o of ops)results.push(await call(o.tool,o.params));return {ok:true,results};};
  const paint=k=>({type:'SOLID',color:rgb(C[k])});
  async function color(id,k){await batch([op('set_fills',{nodeId:id,fills:[paint(k)]}),op('bind_variable_to_paint',{nodeId:id,variableId:s.colors[k]})]);}
  async function border(id){await batch([op('set_strokes',{nodeId:id,strokes:[paint('Border')],strokeWeight:1,strokeAlign:'INSIDE'}),op('bind_variable_to_paint',{nodeId:id,target:'strokes',variableId:s.colors.Border})]);}
  async function frame(parent,name,{w=342,h=100,gap=16,pad=0,mode='VERTICAL',align='MIN',main='MIN',fill=null,hug=true,x,y,component=false}={}){
    const id=(await call(component?'create_component':'create_frame',{...(parent?{parentId:parent}:{}),name,width:w,height:h,...(x!==undefined?{x,y}:{} )})).nodeId;
    await batch([op('set_fills',{nodeId:id,fills:[]}),op('set_auto_layout',{nodeId:id,layoutMode:mode,itemSpacing:gap,paddingTop:pad,paddingBottom:pad,paddingLeft:pad,paddingRight:pad,counterAxisAlignItems:align,primaryAxisAlignItems:main}),op('set_layout_props',{nodeId:id,layoutSizingHorizontal:'FIXED',layoutSizingVertical:hug?'HUG':'FIXED'})]);
    if(fill)await color(id,fill);return id;
  }
  async function size(id,horizontal='FILL',vertical='HUG'){await call('set_layout_props',{nodeId:id,layoutSizingHorizontal:horizontal,layoutSizingVertical:vertical});}
  async function text(parent,characters,style='Body',c='Ink',fill=false){
    const id=(await call('create_text',{parentId:parent,characters})).nodeId;
    await call('apply_style_to_node',{nodeId:id,field:'text',styleId:s.styles[style]});await color(id,c);
    if(fill){await call('set_text_properties',{nodeId:id,textAutoResize:'HEIGHT'});await size(id);}
    return id;
  }
  async function gap(parent,h=16,grow=false){const id=await frame(parent,'间距',{w:1,h,hug:false});if(grow)await size(id,'FILL','FILL');return id;}
  async function instance(parent,key,label){const cmp=s.components[key];const id=(await call('create_instance',{componentId:cmp.id,parentId:parent,name:label||key})).nodeId;if(cmp.property&&label)await call('set_instance_properties',{instanceId:id,properties:{[cmp.property]:label}});return id;}
  async function button(parent,label,target=null,key='Primary'){const id=await instance(parent,key,label);await size(id,'FILL','FIXED');if(target)s.links.push({id,target});return id;}
  async function link(parent,label,target=null){const box=await frame(parent,label,{h:44,hug:false,align:'CENTER',main:'CENTER',gap:0});await size(box,'FILL','FIXED');await text(box,label,'Label');if(target)s.links.push({id:box,target});return box;}
  async function header(parent,title,target){const r=await frame(parent,title,{mode:'HORIZONTAL',align:'CENTER',gap:16,h:52,hug:false});await size(r,'FILL','FIXED');const back=await instance(r,'Back');if(target)s.links.push({id:back,target});await text(r,title,'H2');return r;}
  async function screen(key,name,index,page='main'){
    const id=await frame(s.pages[page],name,{w:390,h:844,pad:24,hug:false,gap:20,fill:'Paper',x:(index%4)*454,y:Math.floor(index/4)*944});s.screens[key]=id;
    const status=await frame(id,'系统状态栏',{mode:'HORIZONTAL',w:342,h:20,hug:false,main:'SPACE_BETWEEN',align:'CENTER',gap:0});await text(status,'9:41','Caption');await text(status,'▰  ▰  ▰','Caption');
    const body=await frame(id,'页面内容',{gap:20,align:'CENTER'});await size(body,'FILL','FILL');
    return {id,body};
  }
  async function row(parent,label,value,target=null,{danger=false,switchOn=null,disabled=false}={}){
    const r=await frame(parent,label,{mode:'HORIZONTAL',h:64,hug:false,pad:16,main:'SPACE_BETWEEN',align:'CENTER',fill:'White',gap:8});await size(r,'FILL','FIXED');await call('set_corner_radius',{nodeId:r,radius:16});await border(r);
    await text(r,label,'Body',danger?'Danger':disabled?'Muted':'Ink');
    if(switchOn!==null)await instance(r,switchOn?'SwitchOn':'SwitchOff');else await text(r,value||'›','Body','Muted');
    if(target)s.links.push({id:r,target});return r;
  }
  async function note(parent,content){return text(parent,content,'Body','Muted',true);}
  async function logo(parent,key='LogoGreen',w=144){const id=await instance(parent,key);await call('resize_nodes',{nodeIds:[id],width:w,height:w});return id;}
  async function init(){
    s.pages.motion??=(await call('add_page',{name:'02 完成反馈与动效'})).nodeId;
    s.pages.system??=(await call('add_page',{name:'03 组件与交付说明'})).nodeId;
    const collection=s.collection??await call('create_variable_collection',{name:'一件 · 颜色'});s.collection=collection;
    for(const [name,h] of Object.entries(C)){if(s.colors[name])continue;const v=await call('create_variable',{name:'color/'+name,collectionId:collection.collectionId,resolvedType:'COLOR'});s.colors[name]=v.variableId;await call('set_variable_value',{variableId:v.variableId,modeId:collection.defaultModeId,value:{...rgb(h),a:1}});}
    for(const [key,px,line,bold] of [['Display',52,60,true],['H1',30,38,true],['H2',24,32,true],['Title',20,28,true],['Body',15,22,false],['Large',17,26,false],['Label',16,22,true],['Caption',12,18,false]]){if(s.styles[key])continue;const r=await call('create_text_style',{name:'一件/'+key,fontName:{family:'Noto Sans SC',style:bold?'Bold':'Regular'},fontSize:px,lineHeight:{unit:'PIXELS',value:line}});s.styles[key]=r.styleId;}
    const board=await frame(s.pages.system,'基础组件 · 与 App 共用',{w:900,pad:32,gap:24,x:0,y:0,fill:'Paper'});s.systemBoard=board;
    await text(board,'一件 / 设计基础','H1');await note(board,'一次，只坚持一件事。暖白底色，绿色表示完成，黄色表示今天还可以行动。');
    for(const [key,c] of [['Primary','Green'],['Pending','Yellow'],['Danger','Danger'],['Neutral','Border']]){const id=await frame(board,'按钮/'+key,{w:342,h:52,hug:false,align:'CENTER',main:'CENTER',gap:0,fill:c,component:true});await call('set_corner_radius',{nodeId:id,radius:16});const tid=await text(id,'开始坚持','Label',key==='Primary'||key==='Danger'?'White':'Ink');const prop=await call('add_component_property',{componentId:id,name:'文案',type:'TEXT',defaultValue:'开始坚持'});await call('bind_component_property',{nodeId:tid,field:'characters',propertyId:prop.propertyId});s.components[key]={id,property:prop.propertyId};}
    const path='M34,35 C34,32.5 35.4,30.7 37.6,29.4 L59.8,16.8 C62.1,15.5 65,15.3 67.3,16.4 C69.6,17.5 71,19.8 71,22.4 L71,84 C71,87.3 68.3,90 65,90 L57.6,90 C54.3,90 51.6,87.3 51.6,84 L51.6,40.2 L43.5,44.9 C40.9,46.4 37.6,45.9 35.6,43.7 C34.6,42.6 34,41.1 34,39.6 Z';
    for(const [key,dot,check] of [['LogoGreen',C.Green,false],['LogoYellow',C.LogoYellow,false],['LogoSuccess',C.Green,true]]){const svg=`<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108"><path d="${path}" fill="#141414"/><circle cx="82" cy="78" r="7.5" fill="#${dot}"/>${check?'<path d="M78.8 78 L81.1 80.3 L85.7 75.5" fill="none" stroke="white" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round"/>':''}</svg>`;const r=await call('import_svg',{svg,name:key,parentId:board});const cmp=await call('create_component',{fromNodeId:r.nodeId,name:'标识/'+key});s.components[key]={id:cmp.nodeId};}
    for(const [key,svg,w,h] of [
      ['Back','<path d="M24 14L14 24L24 34" fill="none" stroke="#141414" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/>',44,44],
      ['Check','<path d="M17 46L37 65L77 24" fill="none" stroke="#59AD5E" stroke-width="7" stroke-linecap="square"/>',96,96],
      ['SwitchOn','<rect width="48" height="28" rx="14" fill="#59AD5E"/><circle cx="34" cy="14" r="10" fill="white"/>',48,28],
      ['SwitchOff','<rect width="48" height="28" rx="14" fill="#E9E4DB"/><circle cx="14" cy="14" r="10" fill="white"/>',48,28]]){const r=await call('import_svg',{svg:`<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}">${svg}</svg>`,name:key,parentId:board});s.components[key]={id:(await call('create_component',{fromNodeId:r.nodeId,name:'图标/'+key})).nodeId};}
    await note(board,'组件可复用，按钮文字为组件属性。页面主体使用自动布局，颜色绑定变量，中文字体 Noto Sans SC。');
  }
  async function welcome(){const {body:b}=await screen('welcome','01 欢迎',0);await gap(b,72);await logo(b,'LogoGreen',144);await text(b,'一件','H1');await text(b,'一次，只坚持一件事。','Body','Muted');await gap(b,1,true);await button(b,'开始使用','create');await gap(b,24);}
  async function create(key='create',index=1,error=false){const {body:b}=await screen(key,error?'12 创建目标 · 输入校验':'02 创建目标',index);await text(b,'你想坚持什么？','H1');await gap(b,20);await text(b,'我想每天','Large','Muted');await row(b,'走路 20 分钟',null);await text(b,error?'请输入想坚持的事（1–20 字）':'0 / 20','Caption',error?'Danger':'Muted');await row(b,'提醒我',null,'createOff',{switchOn:true});await row(b,'提醒时间','每天 20:00','time');await note(b,'只记录今天是否完成，让坚持简单一点。');await gap(b,1,true);await button(b,'开始坚持','home');await link(b,'查看我的历史 ›','historyCreate');}
  async function week(parent,done){const r=await frame(parent,'最近七天',{mode:'HORIZONTAL',main:'SPACE_BETWEEN',align:'CENTER',gap:0});await size(r);for(let i=0;i<7;i++){const c=await frame(r,'星期'+i,{w:30,gap:6,align:'CENTER'});const dot=(await call('create_ellipse',{parentId:c,width:10,height:10})).nodeId;await color(dot,i===6?(done?'Green':'Border'):(done?'Green':'Yellow'));await text(c,['一','二','三','四','五','六','日'][i],'Caption','Muted');}}
  async function home(key='home',index=2,done=false,interrupted=false){const {body:b}=await screen(key,done?'05 首页 · 已完成':interrupted?'07 中断后首页':'03 首页 · 未完成',index);const head=await frame(b,'日期与设置',{mode:'HORIZONTAL',main:'SPACE_BETWEEN',align:'CENTER'});await size(head);await text(head,'9月13日 星期日','Caption');const settings=await text(head,'设置 ›','Label');s.links.push({id:settings,target:'settings'});await text(b,'今天','H2');await text(b,'走路 20 分钟','H1');await gap(b,8);
    if(done){await instance(b,'Check');await text(b,'今天已完成','H1','Green');await text(b,'连续第 8 天','Large','Muted');}
    else if(interrupted){await gap(b,24);await text(b,'昨天没有完成','Title');await text(b,'过去 37 天，你完成了 36 天。','Body','Muted');await text(b,'今天继续。','H2','Green');await gap(b,24);}
    else{await logo(b,'LogoYellow',76);await text(b,'7','Display');await text(b,'连续坚持天数','Body','Muted');}
    await week(b,done);if(done){const c=await frame(b,'完成鼓励',{pad:20,align:'CENTER',fill:'White'});await size(c);await border(c);await call('set_corner_radius',{nodeId:c,radius:16});await text(c,'太棒了！明天继续。','Large');}
    await gap(b,1,true);if(!done)await button(b,'我完成了',interrupted?'motionOrdinary':'motionOrdinary','Pending');await link(b,'查看记录 ›','record');}
  async function settings(key='settings',index=7,off=false){const {body:b}=await screen(key,off?'13 设置 · 通知已关闭':'08 设置',index);await header(b,'设置','done');await row(b,'当前坚持','走路 20 分钟 ›','rename');await row(b,'提醒时间','每天 20:00 ›','time',{disabled:off});await row(b,'提醒通知',null,off?'settings':'settingsOff',{switchOn:!off});await row(b,'我的历史','›','historySettings');await row(b,'结束这件事','›','end',{danger:true});await row(b,'关于一件','›','about');await gap(b,1,true);await link(b,'返回首页','done');}
  async function end(result=false){const {body:b}=await screen(result?'result':'end',result?'10 结束结果':'09 结束目标确认',result?9:8);if(!result)await header(b,'结束这件事','settings');else{await gap(b,32);await instance(b,'Check');await text(b,'你完成了一段坚持','H2');}await text(b,'走路 20 分钟','H1');await gap(b,24);await text(b,result?'32 天里，完成了 27 天':'这件事坚持了 32 天','Title');if(!result){await text(b,'累计完成 27 天','Large');await text(b,'最长连续 14 天','Large');await note(b,'结束后，记录会保存在“我的历史”。');}await gap(b,1,true);if(result){await button(b,'开始下一件事','create');await link(b,'查看我的历史 ›','historyResult');}else{await button(b,'继续坚持','settings','Neutral');await button(b,'结束这件事','result','Danger');}}
  async function history(key,index,target){const {body:b}=await screen(key,'11 我的历史 · 返回'+({settings:'设置',result:'结束结果',create:'创建目标'}[target]),index);await header(b,'我的历史',target);for(const [title,dates,count,streak] of [['走路 20 分钟','2026.08.13 — 2026.09.13','32 天 · 完成 27 天','最长连续 14 天'],['读书 30 分钟','2026.07.01 — 2026.07.31','31 天 · 完成 26 天','最长连续 12 天'],['11 点前睡觉','2026.06.01 — 2026.06.30','30 天 · 完成 25 天','最长连续 10 天']]){const c=await frame(b,title,{pad:20,gap:8,fill:'White'});await size(c);await border(c);await call('set_corner_radius',{nodeId:c,radius:16});await text(c,title,'Title');await text(c,dates,'Caption','Muted');await text(c,count,'Body','Muted');await text(c,streak,'Label','Green');}await gap(b,1,true);await link(b,'返回',target);}
  async function record(){const {body:b}=await screen('record','06 坚持记录',5);await header(b,'我的坚持','done');await text(b,'2026年9月','Title');const grid=await frame(b,'九月月历',{gap:12,align:'CENTER'});await size(grid);for(let rowNo=0;rowNo<6;rowNo++){const r=await frame(grid,'周'+rowNo,{mode:'HORIZONTAL',gap:0,main:'SPACE_BETWEEN'});await size(r);for(let col=0;col<7;col++){const cell=await frame(r,'日期',{w:42,h:36,hug:false,gap:2,align:'CENTER',main:'CENTER'});if(rowNo===0){await text(cell,['一','二','三','四','五','六','日'][col],'Caption','Muted');continue;}const n=(rowNo-1)*7+col;const day=n===0||n>30?'':String(n);await text(cell,day,'Body',n===13?'Green':'Ink');if(n>=6&&n<=13){const dot=(await call('create_ellipse',{parentId:cell,width:4,height:4})).nodeId;await color(dot,'Green');}}}const metrics=await frame(b,'坚持统计',{mode:'HORIZONTAL',main:'SPACE_BETWEEN',pad:16,fill:'White',gap:8});await size(metrics);await call('set_corner_radius',{nodeId:metrics,radius:16});for(const [label,value] of [['最长连续','8天'],['累计完成','26天'],['坚持时长','32天']]){const col=await frame(metrics,label,{w:92,gap:8,align:'CENTER'});await text(col,label,'Caption','Muted');await text(col,value,'H2');}await note(b,'开始于 2026年8月13日\n正在坚持，这段记录会一直保留。');await gap(b,1,true);await link(b,'返回首页','done');}
  async function motion(key,index,n,first=false){const {body:b,id}=await screen(key,first?'首次完成':n===2?'普通完成':`连续 ${n} 天`,index,'motion');await gap(b,1,true);const mark=await logo(b,'LogoSuccess',250);await text(b,first?'你已经开始了':'今天完成','H1');await text(b,`连续第 ${first?1:n===2?8:n} 天`,'H2');const subtitle=first?'第一天，也很重要':({2:'明天继续。',3:'节奏开始形成了',7:'你已经坚持一周了',30:'这件事正在成为生活的一部分'})[n];await text(b,subtitle,n===30?'Body':'Large','Muted');await gap(b,1,true);s.links.push({id,target:'done',timeout:3});s.motionNodes??={};s.motionNodes[key]={frame:id,mark,body:b};return id;}
  return {s,C,op,batch,paint,color,border,frame,size,text,gap,instance,button,link,header,screen,row,note,logo,init,welcome,create,home,settings,end,history,record,motion};
}

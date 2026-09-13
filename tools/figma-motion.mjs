import {readFileSync} from 'node:fs';
const orbit=JSON.parse(readFileSync(new URL('./completion-orbit.json',import.meta.url),'utf8'));
function retime(t){const ms=t*1000;for(let i=1;i<orbit.retime.length;i++){const [a,b]=orbit.retime[i-1],[c,d]=orbit.retime[i];if(ms<=c)return (b+(ms-a)/(c-a)*(d-b))/1000;}return orbit.totalMs/1000;}
function orbitPoints(delay=0){
  const [cx,cy]=orbit.center,[hx,hy]=orbit.home,r=Math.hypot(hx-cx,hy-cy),start=Math.atan2(hy-cy,hx-cx);
  const points=[[0,0,0]];
  for(let t=orbit.startMs;t<=orbit.endMs+delay;t+=orbit.sampleMs){
    const ms=t-delay;
    let x=hx,y=hy;
    if(ms>orbit.startMs&&ms<orbit.endMs){
      const u=(ms-orbit.startMs)/(orbit.endMs-orbit.startMs);
      const a=start+orbit.sweepRadians*(1-Math.cos(Math.PI*u))/2;
      x=cx+r*Math.cos(a);y=cy+r*Math.sin(a);
    }
    points.push([t/1000,(x-hx)*250/1080,(y-hy)*250/1080]);
  }
  points.push([orbit.totalMs/1000,0,0]);return points;
}
export async function animateCompletion(call,s,key){
  const m=s.motionNodes[key];
  const emit=async(nodeId,name,points,type='FLOAT')=>{let base=points[0][1];if(name==='OPACITY')base=points.some(p=>p[1]===1)?1:0;if(type==='COLOR')base=points.at(-1)[1];if(name==='SCALE_XY'){type='VECTOR';base={x:points.at(-1)[1],y:points.at(-1)[1]};points=points.map(([t,v])=>[t,{x:v,y:v}]);}return call('apply_manual_keyframe_track',{nodeId,field:typeof name==='string'?{type:'PROPERTY',name}:name,track:{baseValue:{type,value:base},keyframes:points.map(([timelinePosition,value])=>({timelinePosition:retime(timelinePosition),value:{type,value},easing:{type:'EASE_IN_AND_OUT'}}))}});};
  if(!m.detached){const r=await call('detach_instance',{instanceId:m.mark});m.mark=r.nodeId||m.mark;m.detached=true;}
  const node=(await call('get_node',{nodeId:m.mark})).node;
  const ink=node.children.find(n=>n.name==='A1 原始曲线')||node.children[0];
  const dot=node.children.find(n=>n.name==='黄点 · 点亮半弧变绿')||node.children[1];
  const check=node.children.find(n=>n.name==='完成小勾')||node.children[2];
  if(!m.inkBaseBounds)m.inkBaseBounds={x:ink.x,y:ink.y,width:ink.width,height:ink.height};
  const bounds=m.inkBaseBounds;
  await call('resize_nodes',{nodeIds:[ink.id],width:bounds.width*.72,height:bounds.height*.72});
  await call('set_position',{nodeId:ink.id,x:125+(bounds.x-125)*.72,y:125+(bounds.y-125)*.72});
  await call('rename_node',{nodeId:ink.id,name:'A1 原始曲线'});
  await call('rename_node',{nodeId:dot.id,name:'黄点 · 点亮半弧变绿'});
  await call('rename_node',{nodeId:check.id,name:'完成小勾'});
  await emit(m.mark,'OPACITY',[[0,0],[.12,0],[.26,1],[1.65,1],[1.8,0]]);
  await emit(ink.id,'SCALE_XY',[[0,.85],[.12,.85],[.26,1],[1.8,1]]);
  await emit(dot.id,'SCALE_XY',[[0,.85],[.26,1],[.4,1.25],[.52,1.05],[.98,1],[1.8,1]]);
  const translate=async(id,delay=0)=>{const points=orbitPoints(delay);for(const [axis,index] of [['TRANSLATION_X',1],['TRANSLATION_Y',2]])await call('apply_manual_keyframe_track',{nodeId:id,field:{type:'PROPERTY',name:axis},track:{baseValue:{type:'FLOAT',value:0},keyframes:points.map(p=>({timelinePosition:p[0],value:{type:'FLOAT',value:p[index]},easing:{type:'LINEAR'}}))}});};
  await translate(dot.id);
  const yellow={r:250/255,g:191/255,b:69/255,a:1},green={r:89/255,g:173/255,b:94/255,a:1};
  await emit(dot.id,{type:'INDEXED_ITEM',collection:'fills',index:0},[[0,yellow],[.98,yellow],[1.25,green],[1.8,green]],'COLOR');
  // Keep the editable canvas in its finished state; the timeline still starts yellow.
  await call('set_fills',{nodeId:dot.id,fills:[{type:'SOLID',color:{r:green.r,g:green.g,b:green.b}}]});
  await call('bind_variable_to_paint',{nodeId:dot.id,variableId:s.colors.Green});
  await emit(check.id,'OPACITY',[[0,0],[1.11,0],[1.25,1],[1.8,1]]);
  if(!m.glow){m.glow=(await call('create_ellipse',{parentId:m.mark,name:'柔和光晕',width:51,height:51,x:164.3,y:155.1})).nodeId;await call('reparent_nodes',{nodeIds:[m.glow],newParentId:m.mark,index:0});}
  const glowRadius=(100+(key==='motion30'?3:key==='motion7'?.7:key==='motion3'?.3:0))*250/1080;
  await call('resize_nodes',{nodeIds:[m.glow],width:glowRadius*2,height:glowRadius*2});
  await call('set_position',{nodeId:m.glow,x:820*250/1080-glowRadius,y:780*250/1080-glowRadius});
  await call('set_fills',{nodeId:m.glow,fills:[{type:'SOLID',color:{r:1,g:233/255,b:168/255}}]});
  await call('bind_variable_to_paint',{nodeId:m.glow,variableId:s.colors.Glow});
  await emit(m.glow,'OPACITY',[[0,0],[.26,0],[.4,.32],[.52,.16],[.98,.1],[1.25,0],[1.8,0]]);
  await emit(m.glow,'SCALE_XY',[[0,.9],[.4,1.15],[.52,1],[1.8,1]]);
  await translate(m.glow);
  m.trails??=[];
  for(let i=1;i<=3;i++){
    const diameter=(50-i*9)*2*250/1080;
    if(!m.trails[i-1]){m.trails[i-1]=(await call('create_ellipse',{parentId:m.mark,name:'开放弧线淡拖尾 '+i,width:diameter,height:diameter,x:820*250/1080-diameter/2,y:780*250/1080-diameter/2})).nodeId;await call('reparent_nodes',{nodeIds:[m.trails[i-1]],newParentId:m.mark,index:0});}
    const id=m.trails[i-1];
    await call('set_fills',{nodeId:id,fills:[{type:'SOLID',color:{r:250/255,g:191/255,b:69/255}}]});
    await call('bind_variable_to_paint',{nodeId:id,variableId:s.colors.LogoYellow});
    await emit(id,'OPACITY',[[0,0],[.52,0],[.6,(18-i*3)/100],[.88,(18-i*3)/100],[.98,0],[1.8,0]]);
    await translate(id,i*20);
  }
  const body=(await call('get_node',{nodeId:m.body})).node;
  for(const t of body.children.filter(n=>n.type==='TEXT'))await emit(t.id,'OPACITY',[[0,0],[.98,0],[1.25,1],[1.65,1],[1.8,0]]);
  m.particles??=[];
  const count=key==='motion30'?5:key==='motion7'?4:key==='motion3'?3:2;
  for(let j=0;j<count;j++){
    const p=m.particles[j]||(await call('create_ellipse',{parentId:m.mark,name:'柔光点 '+(j+1),width:2.8,height:2.8,x:188.4,y:179.1})).nodeId;
    m.particles[j]=p;
    await call('set_fills',{nodeId:p,fills:[{type:'SOLID',color:{r:250/255,g:191/255,b:69/255}}]});
    await call('bind_variable_to_paint',{nodeId:p,variableId:s.colors.LogoYellow});
    await emit(p,'OPACITY',[[0,0],[1,0],[1.12,.35],[1.4,0],[1.8,0]]);
    const a=j/count*Math.PI*2;
    await emit(p,'TRANSLATION_X',[[0,0],[.98,0],[1.33,Math.cos(a)*29],[1.8,Math.cos(a)*29]]);
    await emit(p,'TRANSLATION_Y',[[0,0],[.98,0],[1.33,Math.sin(a)*29],[1.8,Math.sin(a)*29]]);
  }
  const motion=await call('get_node_motion',{nodeId:m.frame});
  const timeline=motion.motion.timelines[0];
  await call('set_timeline_duration',{nodeId:m.frame,timelineId:timeline.id,duration:3});
  const reactions=await call('get_reactions',{nodeId:m.frame});
  const list=reactions.reactions||[];
  for(const r of list)if(r.trigger?.type==='AFTER_TIMEOUT')r.trigger.timeout=3;
  if(list.length)await call('set_reactions',{nodeId:m.frame,reactions:list});
  m.animated=true;return {key,frame:m.frame,timeline:timeline.id,duration:3};
}

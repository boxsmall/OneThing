import {designer} from './figma-rebuild.mjs';
export async function startup(call,s){
  const D=designer(call,s);
  if(!s.startup){
    const {id,body}=await D.screen('startup','00 品牌启动 · 1.2 秒',24);
    await D.gap(body,1,true);
    const mark=await D.logo(body,'LogoYellow',136);
    const title=await D.text(body,'一件','H1');
    const subtitle=await D.text(body,'一次，只坚持一件事。','Body','Muted');
    await D.gap(body,1,true);
    s.startup={id,body,mark,title,subtitle};
  }
  const {id,body,mark,title,subtitle}=s.startup;
  const track=async(nodeId,name,points)=>call('apply_manual_keyframe_track',{nodeId,field:{type:'PROPERTY',name},track:{baseValue:{type:name==='SCALE_XY'?'VECTOR':'FLOAT',value:name==='SCALE_XY'?{x:1,y:1}:1},keyframes:points.map(([timelinePosition,v])=>({timelinePosition,value:{type:name==='SCALE_XY'?'VECTOR':'FLOAT',value:name==='SCALE_XY'?{x:v,y:v}:v},easing:{type:'LINEAR'}}))}});
  await track(body,'OPACITY',[[0,1],[1.02,1],[1.2,0]]);
  await track(mark,'OPACITY',[[0,0],[.42,1],[1.2,1]]);
  await track(mark,'SCALE_XY',[[0,.9],[.42,1],[1.2,1]]);
  for(const n of [title,subtitle])await track(n,'OPACITY',[[0,0],[.18,0],[.54,1],[1.2,1]]);
  await call('set_timeline_duration',{nodeId:id,timelineId:id,duration:1.2});
  const action={type:'NODE',destinationId:s.screens.welcome,navigation:'NAVIGATE',transition:null};
  await call('set_reactions',{nodeId:id,reactions:[{trigger:{type:'ON_CLICK'},actions:[action]},{trigger:{type:'AFTER_TIMEOUT',timeout:1.2},actions:[action]}]});
  return s.startup;
}

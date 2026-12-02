(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.ActionModel=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
'use strict';
const ids=['idle','walk','touch','feed','sleep','happy','drag','focus','edge_left','edge_right','walk_left','walk_right'];
const names=['待机','散步','摸头','进食','睡觉','开心','拖动','专注','贴边 · 左侧','贴边 · 右侧','向左走','向右走'];
function defaults(){return ids.map((id,i)=>({id,name:names[i],trigger:id==='touch'?'click1':['walk_left','walk_right','drag'].includes(id)?id:'manual',probability:100,holdMs:1000,fps:8,durationMs:4500}));}
function merge(saved,deleted=[]){const removed=new Set(deleted),items=new Map(defaults().filter(r=>!removed.has(r.id)).map(r=>[r.id,r]));for(const raw of saved||[])try{const r=validate({...raw,trigger:migrateTrigger(raw)});if(r.id==='edge_talk')continue;if(r.id==='edge_idle'){for(const id of ['edge_left','edge_right'])if(!removed.has(id))items.set(id,{...r,id,name:id==='edge_left'?'贴边 · 左侧':'贴边 · 右侧'});}else if(!removed.has(r.id))items.set(r.id,r);}catch(e){}return [...items.values()];}
function migrateTrigger(r){
 if(r.trigger==='walk'){const name=String(r.name||'').trim();return name==='向左走'?'walk_left':name==='向右走'?'walk_right':'manual';}
 return ['feed','sleep','happy','focus'].includes(r.trigger)?'manual':r.trigger;
}
function validate(r){
 if(!(ids.includes(r.id)||['edge_idle','edge_talk'].includes(r.id)||/^custom_[a-f0-9]{16}$/.test(r.id))||typeof r.name!=='string'||!r.name.trim()||r.name.trim().length>40||!(/^(click[1-8])$/.test(r.trigger)||['manual','hold','idle','walk_left','walk_right','drag','reply'].includes(r.trigger)))throw Error('动作名称需 1–40 字，触发方式无效');
 if(r.id.startsWith('edge_')&&r.trigger!=='manual')throw Error('贴边素材由贴边状态控制');
 for(const [key,low,high] of [['probability',0,100],['holdMs',100,10000],['fps',1,60],['durationMs',100,120000]])if(!Number.isInteger(r[key])||r[key]<low||r[key]>high)throw Error('请检查概率、按住时长、帧率和播放时长');
 const scalePercent=r.scalePercent===undefined?100:r.scalePercent;if(!Number.isInteger(scalePercent)||scalePercent<50||scalePercent>200)throw Error('素材大小需要50%–200%');
 const gifTiming=r.gifTiming===undefined?'original':r.gifTiming;if(!['original','uniform'].includes(gifTiming))throw Error('请选择GIF原始时长或统一帧率');
 const alignment={alignEnabled:r.alignEnabled??false,anchorX:r.anchorX??50,anchorY:r.anchorY??95,sizeTop:r.sizeTop??5};
 if(typeof alignment.alignEnabled!=='boolean'||!['anchorX','anchorY','sizeTop'].every(k=>Number.isInteger(alignment[k])&&alignment[k]>=0&&alignment[k]<=100)||alignment.anchorY-alignment.sizeTop<10)throw Error('请检查定位点与头顶基准');
 return {...r,name:r.name.trim(),scalePercent,gifTiming,...alignment};
}
function snapSide(x,width,screen,threshold=24){const left=Math.max(0,x),right=Math.max(0,screen-x-width);if(Math.min(left,right)>Math.max(0,threshold))return -1;return left===right?(x+width/2<screen/2?0:1):left<right?0:1;}
function playDuration(configured,fps,frames){return Math.max(configured,Math.ceil(frames*1000/fps));}
function matches(r,event,hold){return r.trigger===event&&(event!=='hold'||r.holdMs===hold);}
function choose(rules,event,hold,random=Math.random){const candidates=rules.filter(r=>matches(r,event,hold));const total=candidates.reduce((sum,r)=>sum+r.probability,0);if(!total)return null;let roll=Math.floor(random()*Math.max(100,total));for(const r of candidates){roll-=r.probability;if(roll<0)return r;}return null;}
function grid(columns,rows,count,width,height,first=0){if(![columns,rows,count,width,height,first].every(Number.isInteger)||columns<1||rows<1||columns>width||rows>height||count<1||count>512||first<0||first+count>columns*rows)throw Error('行列必须适合图片，帧数 1–512 且不超过网格数量');return Array.from({length:count},(_,i)=>{const actual=first+i,x=actual%columns,y=Math.floor(actual/columns);return [Math.floor(x*width/columns),Math.floor(y*height/rows),Math.floor((x+1)*width/columns),Math.floor((y+1)*height/rows)];});}
function guess(name,width,height,pixels){
 const match=/(?:^|[^0-9])(\d{1,6})[xX×](\d{1,6})(?:[^0-9]|$)/.exec(name||'');
 if(match){const c=Number(match[1]),r=Number(match[2]);if(c>0&&r>0&&c<=width&&r<=height)return [c,r];}
 if(pixels){const bands=columns=>{let prev=false,count=0,start=0,min=Infinity,max=0;const length=columns?width:height,cross=columns?height:width;for(let a=0;a<=length;a++){let visible=false;if(a<length)for(let b=0;b<cross;b++)if(pixels[4*(columns?b*width+a:a*width+b)+3]>16){visible=true;break;}if(visible&&!prev){count++;start=a;}if(!visible&&prev){min=Math.min(min,a-start);max=Math.max(max,a-start);}prev=visible;}return count>1&&max>0&&min>=max*.7?count:1;};const c=bands(true),r=bands(false);if(c*r>1)return [c,r];}
 if(width>height&&width%height===0)return [width/height,1];if(height>width&&height%width===0)return [1,height/width];return [1,1];
}
function directionalWalk(rules,counts,left,right,preferred,random=Math.random){
 const candidates=direction=>rules.filter(r=>(r.trigger===(direction===0?'walk_left':'walk_right')||(r.trigger==='walk'&&r.name.trim()===(direction===0?'向左走':'向右走')))&&(counts[r.id]||0)>0&&r.probability>0).map(r=>({...r,trigger:direction===0?'walk_left':'walk_right'}));
 const ls=left?candidates(0):[],rs=right?candidates(1):[];
 const direction=preferred===0?(ls.length?0:1):(rs.length?1:0);
 const rule=choose(direction===0?ls:rs,direction===0?'walk_left':'walk_right',0,random);
 return rule?{rule,direction}:null;
}
function timedIndex(elapsed,delays){const cycle=delays.reduce((a,b)=>a+b,0);if(!cycle)return 0;let at=Math.max(0,elapsed)%cycle;for(let i=0;i<delays.length;i++){if(at<delays[i])return i;at-=delays[i];}return 0;}
function gifTimingInfo(delays){if(!Array.isArray(delays)||!delays.length||!delays.every(n=>Number.isInteger(n)&&n>=20))return '此动作没有GIF帧时长，按FPS播放';const longest=Math.max(...delays),index=delays.indexOf(longest)+1,total=delays.reduce((a,b)=>a+b,0);return 'GIF共'+delays.length+'帧 · 一轮'+(total/1000).toFixed(2)+'秒 · 最长第'+index+'帧 '+(longest/1000).toFixed(2)+'秒';}
return {gifTimingInfo,timedIndex,ids,defaults,merge,validate,directionalWalk,snapSide,playDuration,matches,choose,grid,guess};
});

'use strict';
(()=>{
 const get=id=>document.getElementById(id),dialog=get('wallpaper-layout-dialog'),stage=get('wallpaper-layout-stage'),pet=get('wallpaper-layout-pet');
 let draft=null,meta=null,ticket=0,pointers=new Map(),gesture=null;
 const clamp=(value,min,max)=>Math.max(min,Math.min(max,value));
 function geometry(){
  const w=stage.clientWidth,h=stage.clientHeight,ratio=Number(meta?.baseRatio)||384/432;
  const unit=Math.min(w*.72/ratio,h*.42)*(draft?.size||100)/100;
  const refW=ratio*unit,refH=unit;
  const iw=pet.naturalWidth||384,ih=pet.naturalHeight||432,r=meta?.rule;
  const fit=(r?.alignEnabled?unit*(397/432)/(ih*(r.anchorY-r.sizeTop)/100):Math.min(ratio/iw,1/ih)*unit)*(Number(meta?.sourceScale)||100)/100;
  return {w,h,refW,refH,petW:iw*fit,petH:ih*fit};
 }
 function render(){
  if(!draft)return;
  const aspect=(Number(meta?.screenWidth)||390)/(Number(meta?.screenHeight)||844);
  stage.style.width=Math.min(260,Math.max(160,window.innerHeight*.4)*aspect,dialog.clientWidth-40)+'px';
  stage.style.aspectRatio=String(aspect);
  for(const key of ['x','y','size']){get('wallpaper-layout-'+key).value=String(draft[key]);get('wallpaper-layout-'+key+'-value').textContent=draft[key]+'%';}
  const g=geometry();
  const center=(screen,p)=>screen*p/100;
  pet.style.width=g.petW+'px';pet.style.height=g.petH+'px';
  const r=meta?.rule;
  if(r?.alignEnabled){pet.style.transform='none';pet.style.left=(center(g.w,draft.x)-g.petW*r.anchorX/100)+'px';pet.style.top=(center(g.h,draft.y)+g.refH*(414/432-.5)-g.petH*r.anchorY/100)+'px';}
  else{pet.style.transform='translate(-50%,-50%)';pet.style.left=center(g.w,draft.x)+'px';pet.style.top=center(g.h,draft.y)+'px';}
 }
 window.receiveWallpaperPreview=(id,value)=>{
  if(id!==ticket||!draft||!dialog.open)return;
  if(value.error){get('wallpaper-layout-status').textContent=value.error;return;}
  meta=value;stage.style.aspectRatio=(value.screenWidth||390)+' / '+(value.screenHeight||844);
  stage.style.backgroundImage=value.background?'url('+JSON.stringify(value.background)+')':'none';
  pet.onload=()=>{if(draft){pet.hidden=false;render();}};pet.src=value.pet;
  get('wallpaper-layout-status').textContent='拖动调位置，双指或滑块调大小';render();window.ActionScene?.ready(value);
 };
 async function browserPreview(id){
  try{
   const load=src=>new Promise((resolve,reject)=>{const img=new Image();img.onload=()=>resolve(img);img.onerror=reject;img.src=src;});
   const [body,head]=await Promise.all([load('live-pet/body.png'),load('live-pet/head.png')]);
   const canvas=document.createElement('canvas');canvas.width=head.naturalWidth;canvas.height=head.naturalHeight;
   const c=canvas.getContext('2d');c.drawImage(body,0,0);c.drawImage(head,0,0);
   window.receiveWallpaperPreview(id,{pet:canvas.toDataURL(),screenWidth:390,screenHeight:844,baseRatio:384/432,sourceScale:100});
  }catch(_){window.receiveWallpaperPreview(id,{error:'预览读取失败，可使用系统预览'});}
 }
 get('wallpaper-layout-open').addEventListener('click',()=>{
  draft={x:clamp(Number(state.wallpaperPetX??50),0,100),y:clamp(Number(state.wallpaperPetY??54),0,100),size:clamp(Number(state.wallpaperPetSize??100),50,150)};
  meta=null;pet.hidden=true;pet.removeAttribute('src');pointers.clear();gesture=null;
  dialog.showModal();render();get('wallpaper-layout-title').tabIndex=-1;get('wallpaper-layout-title').focus({preventScroll:true});dialog.scrollTop=0;get('wallpaper-layout-status').textContent='正在读取布局预览…';
  const id=++ticket;
  if(nativeMode&&typeof Native.scenePreview==='function')Native.scenePreview(state.appearance,window.ActionScene.defaultAction(),id);
  else if(nativeMode&&typeof Native.wallpaperPreview==='function')Native.wallpaperPreview(id);else if(window.ActionScene)ActionScene.load(window.ActionScene.defaultAction()).then(value=>window.receiveWallpaperPreview(id,value));else browserPreview(id);
 });
 dialog.addEventListener('close',()=>{window.ActionScene?.stopPreview();ticket++;draft=null;pointers.clear();gesture=null;});
 get('wallpaper-layout-cancel').addEventListener('click',()=>dialog.close());
 get('wallpaper-layout-reset').addEventListener('click',()=>{draft={x:50,y:54,size:100};render();});
 for(const key of ['x','y','size'])get('wallpaper-layout-'+key).addEventListener('input',event=>{if(draft){draft[key]=Number(event.target.value);render();}});
 get('wallpaper-layout-save').addEventListener('click',()=>{
  if(!draft)return;
  const value={x:Math.round(draft.x),y:Math.round(draft.y),size:Math.round(draft.size)};
  if(nativeMode){if(typeof Native.wallpaperLayout!=='function'){showToast('请更新安卓安装版');return;}const error=Native.wallpaperLayout(JSON.stringify(value));if(error){get('wallpaper-layout-status').textContent=error;return;}}
  else{Object.assign(browserState,{wallpaperPetX:value.x,wallpaperPetY:value.y,wallpaperPetSize:value.size});saveBrowser();refresh();}
  dialog.close();showToast('大形象布局已保存');
 });
 const distance=values=>Math.hypot(values[0].x-values[1].x,values[0].y-values[1].y);
 function begin(){const points=[...pointers.values()];gesture=points.length>=2?{type:'pinch',distance:Math.max(1,distance(points)),size:draft.size}:points.length?{type:'drag',point:points[0],x:draft.x,y:draft.y}:null;}
 stage.addEventListener('pointerdown',event=>{if(!draft)return;event.preventDefault();stage.setPointerCapture(event.pointerId);pointers.set(event.pointerId,{x:event.clientX,y:event.clientY});begin();});
 stage.addEventListener('pointermove',event=>{
  if(!draft||!pointers.has(event.pointerId)||!gesture)return;event.preventDefault();pointers.set(event.pointerId,{x:event.clientX,y:event.clientY});
  const points=[...pointers.values()];
  if(gesture.type==='pinch'&&points.length>=2)draft.size=Math.round(clamp(gesture.size*distance(points)/gesture.distance,50,150));
  else if(gesture.type==='drag'){
   const g=geometry();draft.x=Math.round(clamp(gesture.x+(points[0].x-gesture.point.x)/Math.max(1,g.w)*100,0,100));draft.y=Math.round(clamp(gesture.y+(points[0].y-gesture.point.y)/Math.max(1,g.h)*100,0,100));
  }
  render();
 });
 function end(event){if(!draft)return;pointers.delete(event.pointerId);if(stage.hasPointerCapture(event.pointerId))stage.releasePointerCapture(event.pointerId);begin();}
 stage.addEventListener('pointerup',end);stage.addEventListener('pointercancel',end);
 stage.addEventListener('wheel',event=>{if(draft){event.preventDefault();draft.size=Math.round(clamp(draft.size+(event.deltaY<0?5:-5),50,150));render();}},{passive:false});
 window.WallpaperLayoutUI={meta:()=>meta,open:()=>Boolean(draft&&dialog.open),showFrame:image=>{if(draft&&dialog.open){pet.src=image;render();}},select:action=>{if(!draft)return;window.ActionScene?.stopPreview();meta=null;pet.hidden=true;const id=++ticket;get('wallpaper-layout-status').textContent='正在读取动作…';if(nativeMode&&typeof Native.scenePreview==='function')Native.scenePreview(state.appearance,action,id);else window.ActionScene.load(action).then(value=>window.receiveWallpaperPreview(id,value));}};
 window.addEventListener('resize',render);
})();

'use strict';
(()=>{
 const $=id=>document.getElementById(id),builtin='wallpaper_builtin_idle';
 const pending=new Map();let serial=1000000,timer=0,playing=false,started=0,playGeneration=0,calibration=null,calTicket=0,formDrafts=null,optionsKey='';
 const counts=pack=>state?.customActionsByPack?.[pack]||{};
 const choices=()=>rulesFor().filter(r=>counts(state.appearance)[r.id]>0&&ActionAlignment.role(r));
 function options(select,auto){const chosen=select.value;select.replaceChildren();for(const [value,text] of [...(auto?[['auto','自动 · 同步与自主动作']]:[]),[builtin,'内置待机'],...choices().map(r=>[r.id,r.name])]){const o=document.createElement('option');o.value=value;o.textContent=text;select.appendChild(o);}select.value=[...select.options].some(o=>o.value===chosen)?chosen:(auto?'auto':defaultAction());}
 function defaultAction(){const list=choices();return [builtin,...list.map(r=>r.id)].includes(state.wallpaperAction)?state.wallpaperAction:list.find(r=>ActionAlignment.role(r)==='idle')?.id||builtin;}
 function refresh(){if(!state)return;const key=JSON.stringify([state.appearance,state.frameRevision,rulesFor(),counts(state.appearance)]);if(key!==optionsKey){optionsKey=key;options($('wallpaper-action'),true);options($('wallpaper-preview-action'),false);}if(document.activeElement!==$('wallpaper-action'))$('wallpaper-action').value=[...$('wallpaper-action').options].some(o=>o.value===state.wallpaperAction)?state.wallpaperAction:'auto';}
 function frame(pack,action,index,revision){
  if(!nativeMode){const values=previewFrames[frameKey(pack,action)]||[];return Promise.resolve(values.length?values[index%values.length]:'');}
  if(typeof Native.sceneFrame!=='function')return Promise.resolve(typeof Native.previewFrame==='function'?Native.previewFrame(pack,action,index):'');
  return new Promise((resolve,reject)=>{const id=++serial,timeout=setTimeout(()=>{pending.delete(id);reject(Error('预览读取超时，请重试'));},8000);pending.set(id,{resolve,reject,timeout});Native.sceneFrame(pack,action,index,revision,id);});
 }
 window.receiveSceneFrame=(id,value)=>{const p=pending.get(id);if(!p)return;pending.delete(id);clearTimeout(p.timeout);value?p.resolve(value):p.reject(Error('素材已变化或无法读取，请重新选择'));};
 async function load(action){
  try{
   const pack=state.appearance,r=rulesFor(pack).find(r=>r.id===action),isBuiltin=action===builtin;
   let image;
   if(isBuiltin){const read=src=>new Promise((resolve,reject)=>{const i=new Image();i.onload=()=>resolve(i);i.onerror=reject;i.src=src;});const [body,head]=await Promise.all([read('live-pet/body.png'),read('live-pet/head.png')]);const c=document.createElement('canvas');c.width=head.width;c.height=head.height;const ctx=c.getContext('2d');ctx.drawImage(body,0,0);ctx.drawImage(head,0,0);image=c.toDataURL();}
   else image=await frame(pack,action,0,state.frameRevision);
   if(!image)throw Error('没有可预览的素材');
   return {pet:image,pack,action,revision:state.frameRevision,count:isBuiltin?1:counts(pack)[action],fps:r?.fps||8,delays:[],rule:r||{},sourceScale:r?.scalePercent||100,screenWidth:390,screenHeight:844,baseRatio:isBuiltin||r?.alignEnabled?384/432:1/(pack==='normal'?1.65:1.1)};
  }catch(e){return {error:e.message||'预览读取失败'};}
 }
 function stopPreview(){playing=false;playGeneration++;clearTimeout(timer);$('wallpaper-preview-play').textContent='播放预览';}
 function ready(meta){stopPreview();if(meta.action&&[...$('wallpaper-preview-action').options].some(o=>o.value===meta.action))$('wallpaper-preview-action').value=meta.action;}
 async function step(generation){
  const m=window.WallpaperLayoutUI?.meta();if(!playing||generation!==playGeneration||document.hidden||!WallpaperLayoutUI.open()||!m)return;
  try{
   const elapsed=performance.now()-started,delays=m.rule?.gifTiming!=='uniform'&&m.delays?.length===m.count?m.delays:[];
   const index=delays.length?ActionModel.timedIndex(elapsed,delays):Math.floor(elapsed*(m.fps||8)/1000)%Math.max(1,m.count);
   const image=await frame(m.pack||state.appearance,m.action,index,m.revision);
   if(!playing||generation!==playGeneration||!WallpaperLayoutUI.open())return;
   WallpaperLayoutUI.showFrame(image);timer=setTimeout(()=>step(generation),100);
  }catch(e){if(generation===playGeneration&&WallpaperLayoutUI.open()){stopPreview();$('wallpaper-layout-status').textContent=e.message;}}
 }
 $('wallpaper-preview-action').addEventListener('change',e=>WallpaperLayoutUI.select(e.target.value));
 $('wallpaper-preview-play').addEventListener('click',()=>{if(playing){stopPreview();return;}const m=WallpaperLayoutUI.meta();if(!m||m.count<2){showToast('此动作是单张图片');return;}playing=true;started=performance.now();$('wallpaper-preview-play').textContent='暂停预览';step(++playGeneration);});
 $('wallpaper-preview-test').addEventListener('click',()=>{if(!nativeMode||typeof Native.wallpaperTest!=='function'){showToast('桌面测试请在安卓安装版使用');return;}const action=$('wallpaper-preview-action').value,error=Native.wallpaperTest(state.appearance,action);$('wallpaper-layout-status').textContent=error||'已安排测试，返回桌面查看；播完恢复原模式';});
 $('wallpaper-preview-stop').addEventListener('click',()=>{if(nativeMode&&typeof Native.stopWallpaperTest==='function')Native.stopWallpaperTest();$('wallpaper-layout-status').textContent='桌面测试已结束';});
 document.addEventListener('visibilitychange',()=>{if(document.hidden)stopPreview();});
 const dialog=$('action-alignment-dialog'),image=$('action-alignment-image'),stage=$('action-alignment-stage');
 function drawCalibration(){if(!calibration)return;const r=calibration.rule;for(const [id,k] of [['action-anchor-x','anchorX'],['action-anchor-y','anchorY'],['action-size-top','sizeTop']])$(id).value=r[k];$('action-alignment-enabled').checked=r.alignEnabled;$('action-anchor-handle').style.left=r.anchorX+'%';$('action-anchor-handle').style.top=r.anchorY+'%';$('action-top-handle').style.left=r.anchorX+'%';$('action-top-handle').style.top=r.sizeTop+'%';}
 function autoCalibration(){if(!calibration||!image.naturalWidth)return;const c=document.createElement('canvas');c.width=image.naturalWidth;c.height=image.naturalHeight;const ctx=c.getContext('2d');ctx.drawImage(image,0,0);const p=ctx.getImageData(0,0,c.width,c.height).data;let l=c.width,t=c.height,r=0,b=0;for(let y=0;y<c.height;y++)for(let x=0;x<c.width;x++)if(p[(y*c.width+x)*4+3]>16){l=Math.min(l,x);r=Math.max(r,x+1);t=Math.min(t,y);b=Math.max(b,y+1);}if(b<=t)return;let fl=c.width,fr=0;for(let y=Math.floor(b-(b-t)*.12);y<b;y++)for(let x=l;x<r;x++)if(p[(y*c.width+x)*4+3]>16){fl=Math.min(fl,x);fr=Math.max(fr,x+1);}const a=calibration.rule;a.anchorX=Math.round(((fr>fl?(fl+fr)/2:(l+r)/2)/c.width)*100);a.anchorY=Math.min(100,Math.round(b/c.height*100));a.sizeTop=Math.max(0,Math.min(a.anchorY-10,Math.round(t/c.height*100)));drawCalibration();}
 async function calibrate(pack,action){
  const r=rulesFor(pack).find(r=>r.id===action);if(!r)return;const id=++calTicket;calibration={pack,action,rule:ActionAlignment.validate(r)};$('action-alignment-title').textContent='定位与大小 · '+r.name;dialog.showModal();image.hidden=true;$('action-alignment-save').disabled=true;$('action-alignment-status').textContent='正在读取素材…';drawCalibration();
  try{const src=await frame(pack,action,0,state.frameRevision);if(id!==calTicket||!dialog.open)return;if(!src)throw Error('没有可校准的素材');image.onload=()=>{if(id!==calTicket||!calibration)return;stage.style.aspectRatio=image.naturalWidth+'/'+image.naturalHeight;image.hidden=false;if(!r.alignEnabled&&(r.anchorX??50)===50&&(r.anchorY??95)===95&&(r.sizeTop??5)===5)autoCalibration();calibration.rule.alignEnabled=true;drawCalibration();$('action-alignment-save').disabled=false;$('action-alignment-status').textContent='定位点放脚底，大小基准放头顶';};image.src=src;}
  catch(e){if(id===calTicket)$('action-alignment-status').textContent=e.message;}
 }
 for(const [id,k] of [['action-anchor-x','anchorX'],['action-anchor-y','anchorY'],['action-size-top','sizeTop']])$(id).addEventListener('input',e=>{if(calibration)calibration.rule[k]=Number(e.target.value);drawCalibration();});
 $('action-alignment-enabled').addEventListener('change',e=>{if(calibration)calibration.rule.alignEnabled=e.target.checked;});
 for(const [id,top] of [['action-anchor-handle',false],['action-top-handle',true]]){let held=false;$(id).addEventListener('pointerdown',e=>{held=true;e.preventDefault();$(id).setPointerCapture(e.pointerId);});$(id).addEventListener('pointermove',e=>{if(!held||!calibration)return;e.preventDefault();const box=stage.getBoundingClientRect(),r=calibration.rule,x=Math.round(Math.max(0,Math.min(100,(e.clientX-box.left)/box.width*100))),y=Math.round(Math.max(0,Math.min(100,(e.clientY-box.top)/box.height*100)));if(top)r.sizeTop=Math.min(y,r.anchorY-10);else{r.anchorX=x;r.anchorY=Math.max(y,r.sizeTop+10);}drawCalibration();});const end=()=>held=false;$(id).addEventListener('pointerup',end);$(id).addEventListener('pointercancel',end);$(id).addEventListener('lostpointercapture',end);}
 $('action-alignment-auto').addEventListener('click',autoCalibration);$('action-alignment-cancel').addEventListener('click',()=>dialog.close());dialog.addEventListener('close',()=>{calTicket++;calibration=null;image.onload=null;});
 $('action-alignment-save').addEventListener('click',async()=>{if(!calibration)return;try{const a=ActionAlignment.validate(calibration.rule),pack=calibration.pack;formDrafts={pack,rows:[...document.querySelectorAll('#action-library .library-card')].map(card=>({id:card.dataset.action,values:[...card.querySelectorAll('[data-rule]')].map(el=>[el.dataset.rule,el.value])}))};await changeAction({pack,id:calibration.action,operation:'alignment',...a});dialog.close();showToast('定位与大小已保存');}catch(e){formDrafts=null;$('action-alignment-status').textContent=e.message;}});
 function restoreDrafts(pack){if(!formDrafts||pack!==formDrafts.pack)return;for(const row of formDrafts.rows){const card=[...document.querySelectorAll('#action-library .library-card')].find(c=>c.dataset.action===row.id);if(card)for(const [k,v] of row.values){const el=card.querySelector('[data-rule="'+k+'"]');if(el)el.value=v;}card?.querySelector('[data-rule="trigger"]')?.dispatchEvent(new Event('change'));}formDrafts=null;}
 function alignHome(material){const rule=material?rulesFor(material.pack).find(r=>r.id===material.action):null;for(const img of document.querySelectorAll('#hero-pet .custom-pet,#floating-pet-touch .custom-pet')){
   if(rule?.alignEnabled&&img.naturalWidth){const host=img.parentElement,w=host.clientWidth,h=host.clientHeight,baseH=Math.min(h,w*(material.pack==='normal'?1.65:1.1));if(!w||!h)continue;const b=ActionAlignment.bounds(w,h,baseH,img.naturalWidth,img.naturalHeight,rule.scalePercent??100,rule);Object.assign(img.style,{inset:'auto',left:b.x+'px',top:b.y+'px',width:b.w+'px',height:b.h+'px',transform:'none',objectFit:'fill'});}
   else for(const key of ['inset','left','top','width','height','object-fit'])img.style.removeProperty(key);
  }}
 document.addEventListener('load',e=>{if(e.target instanceof HTMLImageElement&&e.target.classList.contains('custom-pet'))alignHome(displayedMaterial);},true);
 window.addEventListener('resize',()=>alignHome(displayedMaterial));
 window.ActionScene={alignHome,refresh,defaultAction,frame,load,ready,stopPreview,calibrate,restoreDrafts};refresh();
})();

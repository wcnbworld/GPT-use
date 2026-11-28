'use strict';
let gameQuietLoaded=false;
let gameQuietSignature='',batterySignature='',quietApps=[],quietSelected=new Set(),quietOptionsSignature='';
function renderQuietApps(){
 const filter=$('game-quiet-search').value.trim().toLocaleLowerCase(),list=$('game-quiet-apps');list.replaceChildren();
 const apps=new Map(quietApps.map(app=>[app.package,app]));for(const pkg of quietSelected)if(!apps.has(pkg))apps.set(pkg,{package:pkg,label:pkg});
 let shown=0;
 for(const app of apps.values()){
  if(filter&&!`${app.label} ${app.package}`.toLocaleLowerCase().includes(filter))continue;
  const label=document.createElement('label');label.className='auto-watch-app';const check=document.createElement('input');check.type='checkbox';check.checked=quietSelected.has(app.package);check.value=app.package;
  check.addEventListener('change',()=>{if(check.checked)quietSelected.add(app.package);else quietSelected.delete(app.package);$('game-quiet-selected').textContent=`已选择 ${quietSelected.size} 个应用`;$('game-quiet-save-status').textContent='有修改，尚未保存';});
  const text=document.createElement('span');text.textContent=app.label;const pkg=document.createElement('small');pkg.textContent=app.package;text.appendChild(pkg);label.append(check,text);list.appendChild(label);shown++;
 }
 if(!shown){const p=document.createElement('p');p.className='form-note';p.textContent=quietApps.length?'没有匹配应用':'安装版会列出可打开的应用';list.appendChild(p);}
 $('game-quiet-selected').textContent=`已选择 ${quietSelected.size} 个应用`;
}
window.renderAmbient=(game,battery,phone)=>{
 const g=game||(nativeMode?null:{enabled:true,automatic:true,dock:true,packages:[]}),b=battery||(nativeMode?null:{enabled:true,plug:true,full:true,low:true,threshold:20});
 if(g&&typeof g.enabled==='boolean')gameQuietLoaded=true;
 const signature=g?JSON.stringify([g.enabled,g.automatic,g.dock,[...(g.packages||[])].sort()]):gameQuietSignature;
 let changed=false;
 if(g&&signature!==gameQuietSignature){gameQuietSignature=signature;for(const key of ['enabled','automatic','dock'])$(`game-quiet-${key}`).checked=g[key]!==false;quietSelected=new Set(g.packages||[]);changed=true;}
 const apps=phone?.apps||[],options=JSON.stringify(apps);if(options!==quietOptionsSignature){quietOptionsSignature=options;quietApps=apps;changed=true;}
 if(changed)renderQuietApps();
 if(g)$('game-quiet-status').textContent=nativeMode?(g.status||'等待确认前台游戏'):'游戏免打扰需使用安卓安装版';
 if(b){const bs=JSON.stringify([b.enabled,b.plug,b.full,b.low,b.threshold]);if(bs!==batterySignature){batterySignature=bs;for(const key of ['enabled','plug','full','low'])$(`battery-${key}`).checked=b[key]!==false;$('battery-threshold').value=String(b.threshold||20);}
 $('battery-last').textContent=b.status||(b.last?`最近提醒：${b.last}`:'尚无充电提醒');}
 $('accessibility-connection-status').textContent=nativeMode?((phone?.status||'等待服务连接状态')+(phone?.oneShotScreenshot?'；单次截屏可用':'')):'后台运行设置请在安卓安装版使用';
};
$('game-quiet-search').addEventListener('input',renderQuietApps);
for(const id of ['game-quiet-enabled','game-quiet-automatic','game-quiet-dock'])$(id).addEventListener('change',()=>{$('game-quiet-save-status').textContent='有修改，尚未保存';});
$('game-quiet-form').addEventListener('submit',event=>{
 event.preventDefault();if(nativeMode&&!gameQuietLoaded){$('game-quiet-save-status').textContent='设置尚未读取，请稍后再保存';return;}const config={enabled:$('game-quiet-enabled').checked,automatic:$('game-quiet-automatic').checked,dock:$('game-quiet-dock').checked,packages:[...quietSelected]};
 if(config.packages.length>50){$('game-quiet-save-status').textContent='最多选择50个游戏应用';return;}
 if(!nativeMode||typeof Native.gameQuietConfigure!=='function'){$('game-quiet-save-status').textContent='请在新版安卓安装包中保存';return;}
 const error=Native.gameQuietConfigure(JSON.stringify(config));$('game-quiet-save-status').textContent=error||'已保存游戏免打扰设置';if(!error)refresh();
});
$('battery-form').addEventListener('submit',event=>{
 event.preventDefault();const threshold=Number($('battery-threshold').value);if(!Number.isInteger(threshold)||threshold<5||threshold>50){$('battery-save-status').textContent='低电量阈值需为5–50的整数';return;}
 const config={threshold};for(const key of ['enabled','plug','full','low'])config[key]=$(`battery-${key}`).checked;
 if(!nativeMode||typeof Native.batteryConfigure!=='function'){$('battery-save-status').textContent='请在新版安卓安装包中保存';return;}
 const error=Native.batteryConfigure(JSON.stringify(config));$('battery-save-status').textContent=error||'已保存充电提醒设置';if(!error)refresh();
});
$('accessibility-check').addEventListener('click',()=>{refresh();showToast('已刷新授权与服务连接状态');});
$('accessibility-open').addEventListener('click',()=>voiceCall('phoneControlSettings'));
$('background-battery').addEventListener('click',()=>voiceCall('backgroundSettings','battery'));
$('background-autostart').addEventListener('click',()=>voiceCall('backgroundSettings','autostart'));
window.renderAmbient(state?.gameQuiet||aiState.gameQuiet,state?.batteryReminders,state?.phoneControl);

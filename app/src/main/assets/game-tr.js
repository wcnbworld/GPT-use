let gameTrSignature='',gameTrAppsSignature='',gameTrApps=[],gameTrSelected=new Set();
function gameTrDirty(){$('game-tr-save-status').textContent='有修改，尚未保存';}
function gameTrSaveError(message){$('game-tr-save-status').textContent=message;showToast(message);}
function renderGameTrApps(){
 const query=$('game-tr-search').value.normalize('NFKC').trim().toLocaleLowerCase(),onlySelected=$('game-tr-selected-only').checked;
 const apps=gameTrApps.filter(app=>(!onlySelected||gameTrSelected.has(app.package))&&(!query||(app.label+' '+app.package).normalize('NFKC').toLocaleLowerCase().includes(query)));
 const list=$('game-tr-apps');list.replaceChildren();
 for(const app of apps){
  const row=document.createElement('label');row.className='auto-watch-app';
  const checkbox=document.createElement('input');checkbox.type='checkbox';checkbox.value=app.package;checkbox.checked=gameTrSelected.has(app.package);checkbox.setAttribute('aria-label',app.label+'（'+app.package+'）');
  const text=document.createElement('span'),name=document.createElement('b'),pkg=document.createElement('small');name.textContent=app.label;pkg.textContent=app.package;text.append(name,pkg);row.append(checkbox,text);list.append(row);
  checkbox.addEventListener('change',()=>{
   if(checkbox.checked&&gameTrSelected.size>=50){checkbox.checked=false;showToast('最多选择50个应用');return;}
   if(checkbox.checked)gameTrSelected.add(app.package);else gameTrSelected.delete(app.package);
   gameTrDirty();updateGameTrCount(apps.length);if(onlySelected&&!checkbox.checked)renderGameTrApps();
  });
 }
 if(!apps.length){const empty=document.createElement('p');empty.className='form-note';empty.textContent=query?'没有匹配的应用，试试其他名称或包名':onlySelected?'还没有选中的应用':'暂无可选择的应用，请在安卓安装版刷新';list.append(empty);}
 updateGameTrCount(apps.length);
}
function updateGameTrCount(shown){$('game-tr-count').textContent='已选 '+gameTrSelected.size+' / 50 · 当前显示 '+shown+' 个';}
window.renderGameTr=(value,apps)=>{
 if($("game-tr-stats")) $("game-tr-stats").textContent="GAME TR · 本次运行\n"+(value?.stats||"尚未启动");
 const v=value||{enabled:false,active:false,engine:'smart',intervalSeconds:2,leaveSeconds:15,packages:[],endSharingOnExit:false};
 $('game-tr-status').textContent=nativeMode?(v.status||'GAME TR 未开启'):'GAME TR 需要安卓安装版';
 $('game-tr-toggle').textContent=v.active?'停止 GAME TR':'共享画面并翻译';
 $('game-tr-now').disabled=!nativeMode||!v.active;
 $('game-tr-authorize').disabled=v.active || v.screenShared || !v.screenshotReady;
 $('game-tr-authorize').textContent=v.screenShared?'屏幕共享已开启':'改用无障碍截屏';
 if($('game-tr-opus-status'))$('game-tr-opus-status').textContent=nativeMode?(v.opusStatus||'未下载 OPUS-MT INT8 离线模型（约 113 MB）'):'离线模型仅支持安卓安装版';
 if($('game-tr-opus-download')){$('game-tr-opus-download').hidden=v.opusReady===true;$('game-tr-opus-download').disabled=!nativeMode||v.opusDownloading===true;$('game-tr-opus-download').textContent=v.opusDownloading?'正在下载 OPUS-MT INT8…':'下载 OPUS-MT INT8（约 113 MB）';}
 if($('game-tr-opus-remove')){$('game-tr-opus-remove').hidden=v.opusReady!==true;$('game-tr-opus-remove').disabled=!nativeMode||v.opusDownloading===true;}
 const options=JSON.stringify(apps||[]),signature=JSON.stringify([v.enabled,v.engine,v.onlineMode,v.showSource,v.intervalSeconds,v.leaveSeconds,v.endSharingOnExit===true,[...(v.packages||[])].sort()]);
 let changed=false;
 if(signature!==gameTrSignature){
  $('game-tr-enabled').checked=v.enabled===true;
  $('game-tr-engine').value=v.engine==='opus'?'opus':'smart';
  $('game-tr-online').value=v.onlineMode||'smart';
  $('game-tr-online-label').hidden=v.engine==='opus';
  $('game-tr-source').checked=v.showSource===true;
  $('game-tr-interval').value=String(v.intervalSeconds||2);
  $('game-tr-leave').value=String(v.leaveSeconds||15);
  $('game-tr-end-sharing').checked=v.endSharingOnExit===true;
  gameTrSelected=new Set(v.packages||[]);
  gameTrSignature=signature;changed=true;
  $('game-tr-save-status').textContent=nativeMode?'已读取保存的 GAME TR 设置':'请在安卓安装版保存设置';
 }
 if(options!==gameTrAppsSignature){gameTrApps=(apps||[]).filter(app=>typeof app.label==='string'&&typeof app.package==='string');gameTrAppsSignature=options;changed=true;}
 if(changed)renderGameTrApps();
};
$('game-tr-search').addEventListener('input',renderGameTrApps);
$('game-tr-search').addEventListener('keydown',event=>{if(event.key==='Enter')event.preventDefault();});
$('game-tr-selected-only').addEventListener('change',renderGameTrApps);
$('game-tr-enabled').addEventListener('change',gameTrDirty);
$('game-tr-engine').addEventListener('change',()=>{
 $('game-tr-online-label').hidden=$('game-tr-engine').value==='opus';
 gameTrDirty();
});
$('game-tr-online').addEventListener('change',gameTrDirty);
$('game-tr-source').addEventListener('change',gameTrDirty);
$('game-tr-interval').addEventListener('input',gameTrDirty);
$('game-tr-leave').addEventListener('input',gameTrDirty);
$('game-tr-end-sharing').addEventListener('change',gameTrDirty);
$('game-tr-toggle').addEventListener('click',()=>{
 if(!nativeMode||typeof Native.gameTrToggle!=='function'){showToast('GAME TR 请在安卓安装版开启');return;}
 const err=Native.gameTrToggle(!(aiState.gameTr&&aiState.gameTr.active));
 if(err)showToast(err);
 refresh();
});
$('game-tr-now').addEventListener('click',()=>{
 if(!nativeMode||typeof Native.gameTrNow!=='function')return;
 const err=Native.gameTrNow();
 showToast(err||'正在识别并翻译当前画面…');
});
$('game-tr-form').addEventListener('submit',event=>{
 event.preventDefault();
 const v={onlineMode:$('game-tr-online').value,showSource:$('game-tr-source').checked,enabled:$('game-tr-enabled').checked,engine:$('game-tr-engine').value,intervalSeconds:Number($('game-tr-interval').value),leaveSeconds:Number($('game-tr-leave').value),packages:[...gameTrSelected],endSharingOnExit:$('game-tr-end-sharing').checked};
 if(!Number.isInteger(v.intervalSeconds)||v.intervalSeconds<1||v.intervalSeconds>30){gameTrSaveError('检测间隔需要 1–30 秒');return;}
 if(!Number.isInteger(v.leaveSeconds)||v.leaveSeconds<1||v.leaveSeconds>600){gameTrSaveError('离开后停止时间需要 1–600 秒');return;}
 if(v.packages.length>50||v.enabled&&!v.packages.length){gameTrSaveError('开启自动触发时请选择 1–50 个应用');return;}
 if(!nativeMode||typeof Native.gameTrConfigure!=='function'){gameTrSaveError('请在新版安卓安装包中保存');return;}
 const error=Native.gameTrConfigure(JSON.stringify(v));
 if(error){gameTrSaveError('保存失败：'+error);return;}
 refresh();
 const receipt=v.enabled?'已保存：进入选定游戏自动开启 GAME TR（'+v.packages.length+'个应用）':'已保存：GAME TR 设置已更新';
 $('game-tr-save-status').textContent=receipt;showToast(receipt);
});
$('game-tr-authorize').addEventListener('click',()=>{
 if(nativeMode&&typeof Native.gameTrScreenshot==='function'){
  const error=Native.gameTrScreenshot();
  if(error)showToast(error);
  refresh();
 }
 else showToast('请在安卓安装版授权屏幕读取');
});
if($('game-tr-opus-download'))$('game-tr-opus-download').addEventListener('click',()=>{
 if(!nativeMode||typeof Native.gameTrOpusDownload!=='function'){showToast('请在安卓安装版下载离线模型');return;}
 const err=Native.gameTrOpusDownload();
 if(err)showToast(err);else showToast('已开始后台下载 OPUS-MT INT8 离线模型…');
 refresh();
});
if($('game-tr-opus-remove'))$('game-tr-opus-remove').addEventListener('click',()=>{
 if(!nativeMode||typeof Native.gameTrOpusRemove!=='function')return;
 const err=Native.gameTrOpusRemove();
 showToast(err||'已卸载 OPUS-MT INT8 离线模型');
 refresh();
});
renderGameTr(aiState.gameTr,state?.phoneControl?.apps);

let autoWatchSignature='',autoWatchAppsSignature='',autoWatchApps=[],autoWatchSelected=new Set();
function autoWatchDirty(){$('auto-watch-save-status').textContent='有修改，尚未保存';}
function autoWatchSaveError(message){$('auto-watch-save-status').textContent=message;showToast(message);}
function renderAutoWatchApps(){
 const query=$('auto-watch-search').value.normalize('NFKC').trim().toLocaleLowerCase(),onlySelected=$('auto-watch-selected-only').checked;
 const apps=autoWatchApps.filter(app=>(!onlySelected||autoWatchSelected.has(app.package))&&(!query||(app.label+' '+app.package).normalize('NFKC').toLocaleLowerCase().includes(query)));
 const list=$('auto-watch-apps');list.replaceChildren();
 for(const app of apps){
  const row=document.createElement('label');row.className='auto-watch-app';
  const checkbox=document.createElement('input');checkbox.type='checkbox';checkbox.value=app.package;checkbox.checked=autoWatchSelected.has(app.package);checkbox.setAttribute('aria-label',app.label+'（'+app.package+'）');
  const text=document.createElement('span'),name=document.createElement('b'),pkg=document.createElement('small');name.textContent=app.label;pkg.textContent=app.package;text.append(name,pkg);row.append(checkbox,text);list.append(row);
  checkbox.addEventListener('change',()=>{
   if(checkbox.checked&&autoWatchSelected.size>=50){checkbox.checked=false;showToast('最多选择50个应用');return;}
   if(checkbox.checked)autoWatchSelected.add(app.package);else autoWatchSelected.delete(app.package);
   autoWatchDirty();updateAutoWatchCount(apps.length);if(onlySelected&&!checkbox.checked)renderAutoWatchApps();
  });
 }
 if(!apps.length){const empty=document.createElement('p');empty.className='form-note';empty.textContent=query?'没有匹配的应用，试试其他名称或包名':onlySelected?'还没有选中的应用':'暂无可选择的应用，请在安卓安装版刷新';list.append(empty);}
 updateAutoWatchCount(apps.length);
}
function updateAutoWatchCount(shown){$('auto-watch-count').textContent='已选 '+autoWatchSelected.size+' / 50 · 当前显示 '+shown+' 个';}
window.renderAutoWatch=(value,apps)=>{
 const v=value||{enabled:false,packages:[],leaveSeconds:15};
 $('auto-watch-status').textContent=nativeMode?(v.status||'自动一起看未开启'):'自动一起看需要安卓安装版';
 const access=v.accessibilityConnected?'服务已连接':v.accessibilityAuthorized?'已授权但未连接':'未授权';
 $('auto-watch-health').textContent=nativeMode&&!value?'未收到自动一起看状态，请点击复制诊断核对实际配置':'已保存开关：'+(v.enabled?'开启':'关闭')+' · 已保存应用：'+(v.packages||[]).length+'个 · 无障碍：'+access+' · 取图：'+(v.captureMode==='screenshot'?'截屏'+(v.screenshotReady?'已就绪':'权限未就绪'):'屏幕共享')+' · 自动检查：'+(v.checks||0)+'次'+(v.fallbackMs?' · 兜底检测'+(v.fallbackMs/1000)+'秒':'')+(v.version?' · v'+v.version:'');
 const observed=v.lastObserved||{};$('auto-watch-observed').textContent=observed.at?'最近识别：'+(observed.verified?(observed.label+'（'+observed.package+'）'):'未能确认前台应用')+' · '+observed.status:'最近识别：'+(!v.enabled?'自动规则未开启，请打开开关并保存':v.checks?'尚未记录外部应用，请进入选定应用后返回查看':'尚未开始自动检查');$('auto-watch-observed').hidden=false;
 const last=v.lastDetection||{};$('auto-watch-last').textContent=last.package?'上次匹配：'+last.label+'（'+last.package+'） · '+last.status:'上次匹配：尚未匹配到已保存的应用';$('auto-watch-last').hidden=false;
 const screenshot=v.captureMode==='screenshot';$('auto-watch-authorize').disabled=screenshot?v.screenshotReady===true:v.screenShared===true;$('auto-watch-authorize').textContent=screenshot?(v.screenshotReady?'无障碍截屏已就绪':'开启无障碍截屏权限'):v.screenShared?'屏幕共享已开启':'开启屏幕读取授权';
 const options=JSON.stringify(apps||[]),signature=JSON.stringify([v.enabled,[...(v.packages||[])].sort(),v.leaveSeconds,v.endSharingOnExit===true]);let changed=false;
 if(signature!==autoWatchSignature){$('auto-watch-enabled').checked=v.enabled===true;$('auto-watch-end-sharing').checked=v.endSharingOnExit===true;$('auto-watch-leave').value=String(v.leaveSeconds||15);autoWatchSelected=new Set(v.packages||[]);autoWatchSignature=signature;changed=true;$('auto-watch-save-status').textContent=nativeMode?'已读取保存的设置':'请在安卓安装版保存设置';}
 if(options!==autoWatchAppsSignature){autoWatchApps=(apps||[]).filter(app=>typeof app.label==='string'&&typeof app.package==='string');autoWatchAppsSignature=options;changed=true;}
 if(changed)renderAutoWatchApps();
};
$('auto-watch-search').addEventListener('input',renderAutoWatchApps);
$('auto-watch-search').addEventListener('keydown',event=>{if(event.key==='Enter')event.preventDefault();});
$('auto-watch-selected-only').addEventListener('change',renderAutoWatchApps);
$('auto-watch-enabled').addEventListener('change',autoWatchDirty);
$('auto-watch-end-sharing').addEventListener('change',autoWatchDirty);
$('auto-watch-leave').addEventListener('input',autoWatchDirty);
$('auto-watch-form').addEventListener('submit',event=>{
 event.preventDefault();const v={enabled:$('auto-watch-enabled').checked,leaveSeconds:Number($('auto-watch-leave').value),packages:[...autoWatchSelected],endSharingOnExit:$('auto-watch-end-sharing').checked};
 if(!Number.isInteger(v.leaveSeconds)||v.leaveSeconds<1||v.leaveSeconds>600){autoWatchSaveError('停止时间需要1–600秒');return;}
 if(v.packages.length>50||v.enabled&&!v.packages.length){autoWatchSaveError('开启时请选择1–50个应用');return;}
 if(!nativeMode||typeof Native.autoWatchConfigure!=='function'){autoWatchSaveError('请在新版安卓安装包中保存');return;}
 const error=Native.autoWatchConfigure(JSON.stringify(v));if(error){autoWatchSaveError('保存失败：'+error);return;}refresh();const receipt=v.enabled?'已保存：自动开启规则已启用，已选'+v.packages.length+'个应用':'已保存：自动开关关闭，不会自动启动';$('auto-watch-save-status').textContent=receipt;showToast(receipt);
});
$('auto-watch-authorize').addEventListener('click',()=>{if(aiState.autoWatch?.captureMode==='screenshot'){if(nativeMode&&typeof Native.phoneControlSettings==='function')Native.phoneControlSettings();else showToast('请在安卓系统设置开启桌宠无障碍服务');return;}if(nativeMode&&typeof Native.screenShare==='function')Native.screenShare(true);else showToast('请在安卓安装版授权屏幕读取');});
$('auto-watch-copy').addEventListener('click',()=>{if(!nativeMode||typeof Native.autoWatchCopyDiagnostics!=='function'){showToast('请使用新版安卓安装包复制诊断');return;}const error=Native.autoWatchCopyDiagnostics();showToast(error||'诊断已复制，可粘贴发送给开发者；不包含密钥、截图或聊天');});
renderAutoWatch(aiState.autoWatch,state?.phoneControl?.apps);

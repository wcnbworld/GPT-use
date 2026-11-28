'use strict';
let cloudState={},cloudSignature='',cloudPreviewId='';
function cloudCall(method,...args){if(!nativeMode||typeof Native[method]!=='function'){showToast('请在新版安卓安装版使用Google账号与同步');return;}Native[method](...args);}
window.renderCloud=value=>{
  cloudState=value||{};const signature=JSON.stringify(cloudState);if(signature===cloudSignature)return;cloudSignature=signature;
  $('cloud-account').textContent=cloudState.email?'Google账号：'+cloudState.email:'尚未登录 Google';
  $('cloud-permission').textContent=cloudState.driveAuthorized?'已获得Drive应用数据权限':'Drive应用数据权限尚未确认，手动操作时申请';
  $('cloud-status').textContent=cloudState.status||'尚未配置真实Google登录；本地功能可正常使用。';
  for(const id of ['cloud-login','cloud-backup','cloud-list','cloud-restore'])$(id).disabled=!!cloudState.busy||(['cloud-backup','cloud-list'].includes(id)&&!cloudState.signedIn);
  $('cloud-logout').disabled=!cloudState.signedIn||!!cloudState.restoring;$('cloud-cancel').disabled=!cloudState.busy||!!cloudState.restoring;
  if($('cloud-web-client').dataset.saved!==String(cloudState.webClientId||'')){$('cloud-web-client').dataset.saved=cloudState.webClientId||'';$('cloud-web-client').value=cloudState.webClientId||'';}
  const files=$('cloud-files');files.replaceChildren();
  for(const file of cloudState.files||[]){const row=document.createElement('div');row.className='cloud-file';const info=document.createElement('span');info.textContent=file.name+' · '+file.createdTime;const button=document.createElement('button');button.type='button';button.className='text-button';button.textContent='选择并预览';button.disabled=!!cloudState.busy;button.addEventListener('click',()=>cloudCall('cloudAction','preview',file.id));row.append(info,button);files.append(row);}
  const archive=cloudState.archive||{};$('cloud-archive-count').textContent='上次校验同步档案：'+(archive.messages||0)+'条完整消息；聊天界面展示最近记录。';
  $('cloud-archive-summary').textContent='保留的跨端摘要：'+(archive.summary||'无');
  const pins=$('cloud-archive-pins');pins.replaceChildren();for(const text of archive.pins||[]){const row=document.createElement('li');row.textContent=text;pins.append(row);}
  const preview=cloudState.preview;$('cloud-preview').hidden=!preview;
  if(preview){
    if(cloudPreviewId!==preview.id){cloudPreviewId=preview.id;$('cloud-restore-settings').checked=false;}
    $('cloud-preview-info').textContent='备份时间：'+preview.created_at+'；设备：'+preview.device+'；新增消息 '+preview.added+' 条，合并后 '+preview.total+' 条，置顶记忆 '+preview.pins+' 条。';
    $('cloud-preview-summary').textContent='跨端摘要：'+(preview.summary||'无');
    $('cloud-preview-settings').textContent='人设：'+(preview.persona||'使用默认')+'；定时问候：'+(preview.proactive_enabled?'开启':'关闭')+'，间隔 '+preview.idle_seconds+' 秒；电脑版冷却间隔 '+preview.cooldown_seconds+' 秒。';
  }
};
$('cloud-config').addEventListener('submit',event=>{event.preventDefault();cloudCall('cloudConfigure',$('cloud-web-client').value.trim());});
$('cloud-login').addEventListener('click',()=>cloudCall('cloudLogin'));
$('cloud-logout').addEventListener('click',()=>cloudCall('cloudLogout'));
$('cloud-cancel').addEventListener('click',()=>cloudCall('cloudCancel'));
$('cloud-backup').addEventListener('click',()=>{if(window.confirm('目标Google账号：'+(cloudState.email||'未登录')+'\n将本机聊天、摘要、置顶记忆及人设/问候设置备份到该账号的Drive隐藏区域。切换账号不会隔离本机已合并的数据。\n不包含密钥、令牌或截图。'))cloudCall('cloudAction','backup','');});
$('cloud-list').addEventListener('click',()=>cloudCall('cloudAction','list',''));
$('cloud-restore').addEventListener('click',()=>{const preview=cloudState.preview;if(!preview)return;const settings=$('cloud-restore-settings').checked;if(window.confirm('确认合并这份备份？\n备份时间：'+preview.created_at+'\n新增消息：'+preview.added+'条\n'+(settings?'替换本机人设与主动问候设置。':'保留本机人设与主动问候设置。')+'\n恢复前会备份本机原数据。'))cloudCall('cloudRestore',preview.id,settings);});

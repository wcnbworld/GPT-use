let notificationSignature='',notificationAppsSignature='';
let notificationLoaded=false;
window.renderNotifications=(value,apps)=>{
  if(nativeMode&&(!value||typeof value.enabled!=='boolean'))return;
  const v=value||{enabled:false,system:true,model:true,packages:[]};notificationLoaded=true;
  $('notification-status').textContent=nativeMode?(v.status||'通知转告未开启'):'通知转告请在安卓安装版设置';
  const options=JSON.stringify(apps||[]),saved=JSON.stringify({enabled:v.enabled,system:v.system,model:v.model,packages:[...(v.packages||[])].sort()});
  if(notificationAppsSignature!==options||notificationSignature!==saved){
    const selected=notificationSignature===saved?new Set([...$('notification-apps').selectedOptions].map(o=>o.value)):new Set(v.packages||[]);
    const available=new Map((apps||[]).map(app=>[app.package,app.label]));
    for(const pkg of [...(v.packages||[]),...selected])if(!available.has(pkg))available.set(pkg,pkg);
    $('notification-apps').replaceChildren();
    for(const [pkg,label] of available){const option=new Option(label,pkg);option.selected=selected.has(pkg);$('notification-apps').add(option);}
    notificationAppsSignature=options;
  }
  if(notificationSignature!==saved){
    $('notification-enabled').checked=v.enabled===true;$('notification-system').checked=v.system!==false;$('notification-model').checked=v.model!==false;
    const selected=new Set(v.packages||[]);for(const option of $('notification-apps').options)option.selected=selected.has(option.value);notificationSignature=saved;
  }
};
$('notification-access').addEventListener('click',()=>{if(!nativeMode||typeof Native.notificationAccess!=='function'){showToast('请在安卓安装版开启通知使用权');return;}Native.notificationAccess();});
$('notification-form').addEventListener('submit',event=>{
  event.preventDefault();
  if(nativeMode&&!notificationLoaded){showToast('设置尚未读取，请稍后再保存');return;}
  const config={enabled:$('notification-enabled').checked,system:$('notification-system').checked,model:$('notification-model').checked,packages:[...$('notification-apps').selectedOptions].map(o=>o.value)};
  if(config.packages.length>30){showToast('最多选择30个应用');return;}
  if(config.enabled&&!config.system&&!config.packages.length){showToast('请选择系统提醒或至少一个应用');return;}
  if(!nativeMode||typeof Native.notificationConfigure!=='function'){showToast('此设置请在安卓安装版保存');return;}
  const error=Native.notificationConfigure(JSON.stringify(config));if(error){showToast(error);return;}refresh();showToast('通知转告设置已保存');
});
window.renderNotifications(state?.notificationForwarding,state?.phoneControl?.apps);

$('mail-reminder-open').addEventListener('click',()=>{
  if(nativeMode&&typeof Native.mailReminderOpen==='function')Native.mailReminderOpen();
  else showToast('请在安卓桌宠中设置邮件提醒');
});

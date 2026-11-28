'use strict';
let newsSignature='',gameNewsSignature='',gameAppsSignature='';
function renderGameNews(value){
 const gate=value||{enabled:true,packages:[]},apps=state?.phoneControl?.apps||[],options=JSON.stringify(apps);
 if(gameAppsSignature!==options){const draft=new Set([...$('news-game-apps').selectedOptions].map(o=>o.value));$('news-game-apps').replaceChildren();for(const app of apps){const option=new Option(app.label,app.package);option.selected=draft.has(app.package);$('news-game-apps').add(option);}gameAppsSignature=options;gameNewsSignature='';}
 const signature=JSON.stringify([gate.enabled!==false,[...(gate.packages||[])].sort()]);
 if(gameNewsSignature!==signature){$('news-game-enabled').checked=gate.enabled!==false;const selected=new Set(gate.packages||[]);for(const option of $('news-game-apps').options)option.selected=selected.has(option.value);gameNewsSignature=signature;}
 $('news-game-status').textContent=nativeMode?(gate.status||'自动识别需开启无障碍服务，可补选游戏应用'):'游戏识别需要安卓安装版';
}

const announcementOptions = [
 ['headphone-announcements','enabled',false],
 ['announcement-headphones-only','headphonesOnly',true],
 ['announcement-play-over-media','playOverMedia',false],
];
window.renderHeadphoneAnnouncements=announcement=>{
 const supported=nativeMode&&announcement?.supported===true;
 const editable=supported&&typeof Native.announcementOption==='function';
 for(const [id,key,fallback] of announcementOptions){
  $(id).checked=announcement?.[key]??fallback;
  $(id).disabled=!editable;
 }
 const needsPermission=editable&&announcement.enabled&&announcement.headphonesOnly!==false&&!announcement.permission;
 $('announcement-bluetooth-permission').hidden=!needsPermission;
 $('headphone-preview').disabled=!editable||!announcement.enabled||needsPermission||typeof Native.headphonePreview!=='function';
 const status=$('headphone-announcements-status');
 if(!supported)status.textContent='需 Android 13 或更新版本';
 else if(needsPermission)status.textContent='仅蓝牙耳机播报需要附近设备权限';
 else if(!announcement.enabled)status.textContent='语音播报已关闭';
 else status.textContent=announcement.status||(
  (announcement.headphonesOnly!==false?'通过蓝牙耳机播报':'通过当前媒体输出播报，可能使用扬声器')+
  (announcement.playOverMedia?' · 播报时系统可暂时降低其他媒体音量':' · 媒体播放时跳过')
 );
};
 
window.renderNews=snapshot=>{
 const news=snapshot||{enabled:true,source:'mixed',seconds:3600},signature=JSON.stringify([news.enabled,news.source,news.seconds]);
 if(signature!==newsSignature){newsSignature=signature;$('news-enabled').checked=!!news.enabled;$('news-source').value=news.source||'mixed';$('news-minutes').value=String((news.seconds||3600)/60);}
 $('news-status').textContent=nativeMode?(news.status||'等待下一次新闻，也可以试播一条'):'新闻播报需要安卓安装版；浏览器不读取新闻源';
 renderGameNews(news.gameGate);
 const article=news.latest||{};$('news-latest').textContent=article.summary||'';
$('news-preview').disabled=!!aiState.busy;
};
$('news-form').addEventListener('submit',event=>{event.preventDefault();const minutes=Number($('news-minutes').value);if(!Number.isInteger(minutes)||minutes<5||minutes>1440){showToast('新闻间隔为5到1440分钟');return;}if(!nativeMode||typeof Native.newsConfigure!=='function'){showToast('新闻播报需要安卓安装版');return;}const error=Native.newsConfigure($('news-enabled').checked,$('news-source').value,minutes*60);if(error){showToast(error);return;}refresh();showToast('新闻设置已保存');});
$('news-preview').addEventListener('click',()=>{if(nativeMode&&typeof Native.newsPreview==='function')Native.newsPreview();else showToast('安卓安装版可读取真实新闻');});
renderNews(aiState.news);

$('news-game-form').addEventListener('submit',event=>{event.preventDefault();const config={enabled:$('news-game-enabled').checked,packages:[...$('news-game-apps').selectedOptions].map(o=>o.value)};if(config.packages.length>50){showToast('最多补选50个游戏应用');return;}if(!nativeMode||typeof Native.newsGameConfigure!=='function'){showToast('此设置需要新版安卓安装包');return;}const error=Native.newsGameConfigure(JSON.stringify(config));if(error){showToast(error);return;}refresh();showToast('游戏新闻设置已保存');});

for(const [id,key,fallback] of announcementOptions)$(id).addEventListener('change',event=>{
 const desired=event.target.checked;
 event.target.checked=state?.headphoneAnnouncements?.[key]??fallback;
 if(nativeMode&&typeof Native.announcementOption==='function')Native.announcementOption(key,desired);
});
$('announcement-bluetooth-permission').addEventListener('click',()=>{
 if(nativeMode&&typeof Native.announcementBluetoothPermission==='function')Native.announcementBluetoothPermission();
});
$('headphone-preview').addEventListener('click',()=>{if(nativeMode&&typeof Native.headphonePreview==='function')Native.headphonePreview();});

'use strict';
const nativeMode = typeof window.Native !== 'undefined';
const $ = id => document.getElementById(id);
const actionNames = { edge_left:'贴边 · 左侧', edge_right:'贴边 · 右侧', idle: '待机', walk: '散步', walk_left:'向左走',walk_right:'向右走', touch: '摸头', feed: '进食', sleep: '睡觉', happy: '开心', drag: '拖动', focus: '专注' };
const actionNotes = { idle: '安安静静地待在身边', walk: '小步移动时的动作', touch: '被轻轻摸头时的回应', feed: '享用零食时的动作', sleep: '休息时的安静模样', happy: '分享好心情时的动作', drag: '被拖动时的动作', focus: '专注陪伴时的动作' };
const actionIcons = { feed: 'cookie', touch: 'hand', sleep: 'moon', wake: 'spark', walk: 'walk', happy: 'heart', focus: 'clock' };
let localLineHistory=[];
try{localLineHistory=JSON.parse(localStorage.getItem('pet-local-lines-v1')||'[]');}catch(_){}
const localLineDeck=LocalLines.create(localLineHistory);
let localLineKey='',localLineText='';
function localSaying(action){
 const now=Date.now(),hour=new Date(now).getHours(),night=hour>=23||hour<6;
 if(state.touchReply&&(action==='touch'||state.touchReplyAt&&now>=state.touchReplyAt&&now-state.touchReplyAt<8000))return state.touchReply;
 const idle=action==='idle'||action!=='touch'&&!LocalLines.pools[action];
 if(nativeMode&&idle&&state.idleReply)return state.idleReply;
 const pool=idle?(state.focusRunning?'idle_focus':night?'idle_night':'idle_day'):action==='touch'?(state.focusRunning?'touch_focus':night?'touch_night':'touch_day'):action;
 const key=pool+'|'+(idle?Math.floor(now/45000):[state.actionSequence,state.actionStartedAt,state.actionUntil].join(':'));
 if(key!==localLineKey){localLineKey=key;localLineText=localLineDeck.next(pool);try{localStorage.setItem('pet-local-lines-v1',JSON.stringify(localLineDeck.recent()));}catch(_){}}
 return localLineText;
}
let petPageActive=true;
window.setPetPageActive=value=>{petPageActive=value===true;};
let state, currentTab = 'home', lastRevision = -1, pendingImport = 'idle', pendingPack = 'q', libraryPack = 'q';
let browserState, database, previewFrames = {}, thumbnailCache = {};
let gifTimingKey="",gifTimings=[],lastPreviewScale="",displayedMaterial=null;
let toastTimeout, currentFrameAction = '', lastImageSrc = '', lastImagePack='', lastCatalog = '', frameOriginKey='', frameOrigin=0, pendingSprite = false, spriteSource = null;

function showToast(message) {
  $('toast').textContent = message; $('toast').classList.add('show');
  clearTimeout(toastTimeout); toastTimeout = setTimeout(() => $('toast').classList.remove('show'), 3000);
}
window.showToast = showToast;
function saveBrowser() {
  try {
    const save = { ...browserState, overlayActive: false };
    localStorage.setItem('requiem-sample-v1', JSON.stringify(save));
  } catch (_) { /* A browser may disable local storage; interaction still works. */ }
}
function nativeSnapshot() { return JSON.parse(window.Native.snapshot()); }
function refresh() {
  if(!petPageActive||document.hidden)return;
  if (nativeMode) { try { state = nativeSnapshot(); } catch (_) { return; } }
  else { browserState.customActions = browserState.customActionsByPack[browserState.appearance || 'q']; state = PetModel.snapshot(browserState, Date.now()); saveBrowser(); }
  if(!nativeMode&&state&&state.focusRunning){PetModel.focus(browserState,"cancel",0,Date.now());state=PetModel.snapshot(browserState,Date.now());saveBrowser();}
  render();
}
window.applyNative = value => { state = value; render(); };
function mutate(kind, ...args) {
  if (nativeMode) { window.Native[kind](...args); return; }
  const now = Date.now();
  if (kind === 'interact') PetModel.interact(browserState, args[0], now);
  if (kind === 'focus') PetModel.focus(browserState, args[0], args[1], now);
  if (kind === 'setting') browserState[args[0]] = ['edgeMode', 'appearance', 'petName', 'wallpaperAutonomy', 'wallpaperAction', 'wallpaperMode', 'overlayMode'].includes(args[0]) ? args[1] : ['size', 'opacity', 'wallpaperPetSize'].includes(args[0]) ? Number(args[1]) : args[1] === 'true';
  if(kind==='playAction') { browserState.appearance=args[0]; playBrowserAction(args[1]); }
  if (kind === 'overlay') {
    PetModel.tick(browserState, now); browserState.lastTick = now;
    browserState.overlayActive = args[0];
    showToast(args[0] ? '网页内模拟已开启；安卓安装版可跨应用悬浮' : '已收起模拟桌宠');
  }
  refresh();
}
function tab(name) {
  const openChat = name === 'chat';
  if (openChat) name = 'home';
  if(name==='companion')name='clock';
  if (!['home', 'clock', 'notes', 'actions', 'settings','note-detail'].includes(name)) return;
  if(currentTab==='note-detail'&&name!=='note-detail'&&!$('tasks-form').hidden){if(!saveNoteDraft()||!closeTaskEditor())return;}
  currentTab = name;
  document.querySelectorAll('.page').forEach(page => page.classList.toggle('active', page.id === 'page-' + name));
  document.querySelectorAll('.bottom-nav button').forEach(button => button.classList.toggle('selected', button.dataset.tab === name));
  const settingsButton = document.querySelector('.settings-button');
  settingsButton.classList.toggle('selected', name === 'settings'||name === 'actions');
  if (name === 'settings'||name === 'actions') settingsButton.setAttribute('aria-current', 'page');
  else settingsButton.removeAttribute('aria-current');
  if (openChat) $('chat-section').scrollIntoView({ block: 'start' });
  else window.scrollTo(0, 0);
  if (name === 'actions') renderLibrary();
  if (name === 'notes') renderJournal();
}
function renderedAction() {
  return state.action;
}
function render() {
  if(!state)return;
  window.ActionScene?.refresh();
  if(document.activeElement!==$('wallpaper-autonomy'))$('wallpaper-autonomy').value=state.wallpaperAutonomy||'balanced';
  if($('overlay-mode')&&document.activeElement!==$('overlay-mode'))$('overlay-mode').value=state.overlayMode||'sprite';
  if($('wallpaper-mode')&&document.activeElement!==$('wallpaper-mode'))$('wallpaper-mode').value=state.wallpaperMode||'sprite';
  $('wallpaper-bg-status').textContent=state.wallpaperBackground?'已设置自选背景':'使用默认背景';
  $('wallpaperPetSize-output').textContent=(state.wallpaperPetSize??100)+'%';
  const floatingRead=$('floating-chat-read');
  if(typeof state.floatingChatRead==='boolean')floatingRead.checked=state.floatingChatRead;
  floatingRead.disabled=!nativeMode||typeof Native.floatingChatRead!=='function'||typeof state.floatingChatRead!=='boolean';
  const floatingVoice=$('floating-chat-read-voice');
  floatingVoice.value=state.floatingChatReadVoice||'system';
  floatingVoice.disabled=!nativeMode||typeof Native.floatingChatReadVoice!=='function'||!state.floatingChatReadVoice;
  const kokoro=state.kokoroVoicePack;
  $('floating-chat-read-voice-kokoro').disabled=!kokoro?.installed;
  const kokoroBusy=!!kokoro?.busy;
  $('kokoro-voice-actions').hidden=!nativeMode||!kokoro;
  const kokoroDownload=$('kokoro-voice-download');
  const kokoroImport=$('kokoro-voice-import');
  const kokoroRemove=$('kokoro-voice-remove');
  kokoroDownload.hidden=!nativeMode||!kokoro||kokoro.installed;
  kokoroDownload.disabled=!nativeMode||typeof Native.downloadKokoroVoice!=='function'||kokoroBusy;
  kokoroImport.hidden=!nativeMode||!kokoro||kokoro.installed||typeof Native.importKokoroVoice!=='function';
  kokoroImport.disabled=kokoroBusy;
  kokoroRemove.hidden=!nativeMode||!(kokoro?.installed||kokoro?.removable)||typeof Native.removeKokoroVoice!=='function';
  kokoroRemove.disabled=kokoroBusy;
  $('kokoro-voice-status').textContent=kokoro?.status||'';
  const kokoroSmooth=$('kokoro-smooth');
  $('kokoro-smooth-setting').hidden=floatingVoice.value!=='kokoro-xiaoxiao'||!kokoro?.installed;
  kokoroSmooth.checked=state.kokoroSmooth===true;
  kokoroSmooth.disabled=!nativeMode||typeof Native.kokoroSmooth!=='function'||typeof state.kokoroSmooth!=='boolean';
  const doubao=state.doubaoVoice;
  $('floating-chat-read-voice-doubao').disabled=!nativeMode||!doubao||typeof Native.saveDoubaoVoice!=='function';
  $('doubao-voice-form').hidden=floatingVoice.value!=='doubao-online'||!doubao;
  const doubaoSpeaker=$('doubao-voice-speaker');
  if(doubao?.speaker&&doubaoSpeaker.dataset.saved!==doubao.speaker){
    doubaoSpeaker.value=doubao.speaker;
    doubaoSpeaker.dataset.saved=doubao.speaker;
  }
  for(const [id,saved] of [
    ['doubao-voice-version',doubao?.version||'preset'],['doubao-clone-id',doubao?.cloneId||''],
    ['doubao-voice-speed',doubao?.speed??100],['doubao-voice-pitch',doubao?.pitch??0],
    ['doubao-voice-volume',doubao?.volume??100]
  ]){
    const field=$(id),value=String(saved);
    if(field.dataset.saved!==value){field.dataset.saved=value;field.value=value;}
  }
  updateDoubaoVoiceFields();
  $('doubao-voice-key').placeholder=doubao?.hasKey?'已保存，留空继续使用':'从火山引擎语音控制台获取';
  $('doubao-voice-clear').hidden=!doubao?.hasKey;
  $('floating-chat-read-preview').disabled=!nativeMode||typeof Native.floatingChatReadPreview!=='function';
  $('floating-chat-read-status').textContent=state.floatingChatReadStatus||'';
  if(window.renderHeadphoneAnnouncements)window.renderHeadphoneAnnouncements(state.headphoneAnnouncements);
  if(window.renderNotifications)window.renderNotifications(state.notificationForwarding,state.phoneControl?.apps);
  if(window.renderAmbient)window.renderAmbient(state.gameQuiet||state.ai?.gameQuiet,state.batteryReminders,state.phoneControl);
  if(typeof window.renderWake==='function')window.renderWake(state.wake);
  if(typeof window.renderLife==='function')window.renderLife(state.life);
  if (!state) return;
  const action = renderedAction();
  const petName=state.petName||'桌宠';document.querySelectorAll('[data-pet-name]').forEach(el=>el.textContent=petName);
  if(document.activeElement!==$('pet-name'))$('pet-name').value=petName;
  $('hero-pet').setAttribute('aria-label','互动：'+petName);
  $('appearance-label').textContent = '形象 · ' + (Object.values(state.customActionsByPack?.[state.appearance || 'q'] || state.customActions || {}).some(Boolean) ? '自定义' : '样本');
  for (const el of [$('hero-pet'), $('floating-pet')]) {
    for (const key of Object.keys(actionNames)) el.classList.toggle('action-' + key, key === action);
  }
  const touchRecent=state.touchReplyAt&&Date.now()>=state.touchReplyAt&&Date.now()-state.touchReplyAt<8000;
  const newerReply=state.touchReplyAt&&state.ai?.latestAt>state.touchReplyAt;
  const reply = (!touchRecent||newerReply) && (action !== 'touch'||newerReply) && state.ai?.latestAt && Date.now() - state.ai.latestAt < 15000 ? state.ai.latestReply : '';
  const saying = reply?'':localSaying(action);
  $('speech').textContent = reply ? (reply.length > 18 ? reply.slice(0, 18) + '…' : reply) : saying;
  const tail = document.createElement('span'); $('speech').appendChild(tail);
  const overlayRequested=nativeMode?(state.overlayLifecycle?.requested??state.overlayActive):state.overlayActive;
  $('overlay-switch').setAttribute('aria-checked', String(overlayRequested));
  $('overlay-description').textContent = nativeMode ? (state.overlayLifecycle?.waiting?'悬浮暂不可用，保留开启状态，等待系统恢复':overlayRequested&&!state.overlayActive?'悬浮会话已开启，正在恢复窗口':state.overlayActive ? '单击互动 · 双击悬浮聊天 · 长按进入首页对话' : state.overlayPermission ? '已授权悬浮窗，开启即可陪伴' : '首次开启需要系统授予悬浮窗权限') : '浏览器样本仅演示页面内悬浮效果';
  $('overlay-title').textContent = nativeMode ? '带我去手机桌面' : '试试模拟悬浮';
  $('mode-note').textContent = nativeMode ? '临时样本用于验证功能，正式角色素材可稍后替换。' : '浏览器交互样本 · 跨应用悬浮需要安卓安装版。';
  $('floating-pet').hidden = nativeMode || !state.overlayActive;
  $('floating-pet').style.width = state.size + 'px';
  $('floating-pet-touch').style.height = state.size * 1.1 + 'px';
  $('floating-pet').style.opacity = state.opacity / 100;
  document.body.classList.toggle('reduced-motion', state.reduceMotion);
  renderTasks();
  const widget=state.widgetSupport;
  const widgetInfo=!nativeMode?'安卓安装版可添加系统桌面小部件':widget?`版本 ${widget.version} · ${widget.status} · 桌面：${widget.launcher}`:'请更新到含小部件的新版本';
  $('widget-status').textContent=widgetInfo;
  if(widget?.version)$('app-version').textContent='Android · v'+widget.version;
  const countdown=state.countdown;
  $('countdown-status').textContent=countdown?.ringing?'时间到了，正在响铃':countdown?.external?'已请求系统时钟计时，打开系统时钟查看':countdown?.running?`软件倒计时剩余 ${Math.ceil(countdown.remaining/1000)} 秒`:'暂无软件倒计时';
  $('interaction-total').replaceChildren(document.createTextNode(state.interactions), unit('次'));
  $('companion-total').replaceChildren(document.createTextNode(Math.floor(state.companionSeconds / 60)), unit('分钟'));
  if (document.activeElement !== $('edge-mode')) $('edge-mode').value = state.edgeMode || 'head';
  $('size-output').textContent = state.size + ' dp'; $('opacity-output').textContent = state.opacity + '%';
  for (const el of document.querySelectorAll('[data-setting]')) {
    if(el.dataset.setting==='wallpaperAction')continue;
    const value = state[el.dataset.setting]??(['naturalBlink','desktopProactiveBubble'].includes(el.dataset.setting)?true:undefined);
    if (el.matches('input,select')) { if (document.activeElement !== el) el.value = value ?? (el.dataset.setting==='wallpaperPetSize'?100:el.dataset.setting==='wallpaperAutonomy'?'balanced':el.dataset.setting==='wallpaperMode'||el.dataset.setting==='overlayMode'?'sprite':''); }
    else el.setAttribute('aria-checked', String(value));
  }
  libraryPack=state.appearance||'q';
  const catalog=JSON.stringify(state.actionCatalog||{});
  if(lastCatalog!==catalog){lastCatalog=catalog;if(currentTab==='actions')renderLibrary();}
  if (lastRevision !== state.frameRevision) {
    lastRevision = state.frameRevision;thumbnailRequests.clear();thumbnailInFlight.clear();thumbnailRetry.clear(); thumbnailCache = {}; previewCacheBytes=0; currentFrameAction = '';
    if (currentTab === 'actions') renderLibrary();
  }
  if (currentTab === 'notes') renderJournal();
  renderFrame();
  if (window.renderAI) window.renderAI(state.ai);
  if(window.renderCloud)window.renderCloud(state.cloud);
  const calendar=state.calendarAccess;
  $('calendar-summary').textContent=calendar?.enabled&&calendar?.permission?'已启用只读日程':'未启用个人日历';
  $('calendar-status').textContent=nativeMode?(calendar?.status||'未收到日历状态，请更新安卓安装版'):'个人日历需要安卓安装版系统授权';
  $('calendar-enable').disabled=!nativeMode||Boolean(calendar?.enabled&&calendar?.permission);
  $('calendar-disable').disabled=!nativeMode||!calendar?.enabled;
  $('calendar-test').disabled=!nativeMode||Boolean(calendar?.testing);
  $('calendar-test-result').textContent=calendar?.testResult||'尚未测试读取';

}
$('calendar-test').addEventListener('click',()=>{if(nativeMode&&typeof Native.calendarTest==='function')Native.calendarTest();else showToast('请使用更新后的安卓安装版测试读取');});
$('calendar-enable').addEventListener('click',()=>{if(nativeMode&&typeof Native.calendarEnable==='function')Native.calendarEnable(true);else showToast('请使用更新后的安卓安装版');});
$('calendar-disable').addEventListener('click',()=>{if(nativeMode&&typeof Native.calendarEnable==='function')Native.calendarEnable(false);});
function unit(text) { const small = document.createElement('small'); small.textContent = text; return small; }
function icon(name) { return `<svg class="icon" aria-hidden="true"><use href="#i-${name}"/></svg>`; }
function frameKey(pack, action) { return pack === 'normal' ? 'normal:' + action : action; }
let thumbnailTicket=0;const thumbnailRequests=new Map(),thumbnailInFlight=new Map(),thumbnailRetry=new Map();
function getThumbnail(action, pack = state.appearance || 'q') {
  const key=frameKey(pack,action);if(key in thumbnailCache)return thumbnailCache[key];
  if(nativeMode&&typeof Native.requestThumbnail==='function'){
    const counts=state.customActionsByPack?.[pack]||(pack===state.appearance?state.customActions:{});
    if(!(counts?.[action]>0))return '';
    const requestKey=key+':'+state.frameRevision;
    if(thumbnailInFlight.has(requestKey)||Date.now()<(thumbnailRetry.get(requestKey)||0))return '';
    const ticket=++thumbnailTicket;thumbnailRequests.set(ticket,{key,requestKey,pack,action,revision:state.frameRevision});thumbnailInFlight.set(requestKey,ticket);
    try{Native.requestThumbnail(pack,action,state.frameRevision,ticket);}catch(unavailable){thumbnailRequests.delete(ticket);thumbnailInFlight.delete(requestKey);thumbnailRetry.set(requestKey,Date.now()+2000);}
    return '';
  }
  const value=nativeMode?Native.thumbnail(pack,action):previewFrames[key]?.[0]||'';if(value||!nativeMode)thumbnailCache[key]=value;return value;
}
window.receiveThumbnail=(ticket,value)=>{
  const request=thumbnailRequests.get(ticket);if(!request)return;thumbnailRequests.delete(ticket);thumbnailInFlight.delete(request.requestKey);
  if(!state||request.revision!==state.frameRevision)return;
  if(typeof value!=='string'||!/^data:image\/(png|jpeg|webp|gif);base64,/.test(value)){thumbnailRetry.set(request.requestKey,Date.now()+2000);return;}
  cachePreview(request.key,value);thumbnailRetry.delete(request.requestKey);
  if(libraryPack===request.pack){
    const card=Array.from(document.querySelectorAll('.library-card')).find(node=>node.dataset.action===request.action),preview=card?.querySelector('.library-preview');
    if(preview){let image=preview.querySelector('img');if(!image){image=document.createElement('img');image.alt='动作预览';preview.prepend(image);}image.src=value;const sample=preview.querySelector('svg');if(sample)sample.setAttribute('hidden','');}
  }
  renderFrame();
};
let nativePresentedKey='',nativePresentationPending='';
let pendingVisualSrc='',preparedVisualSrc='';
function reportNativeFrame(pack,action,sequence,authored,src){
  if(!nativeMode||typeof window.Native.framePresented!=='function'||!Number.isFinite(sequence)||action==='idle')return;
  const key=pack+':'+action+':'+sequence;
  if(nativePresentedKey===key||nativePresentationPending===key)return;
  const hero=$('hero-pet'),image=hero.querySelector('img');
  if(!hero.getClientRects().length)return;
  nativePresentationPending=key;
  const ready=()=>requestAnimationFrame(()=>{
    if(nativePresentationPending===key)nativePresentationPending='';
    if(!state||state.appearance!==pack||renderedAction()!==action||state.actionSequence!==sequence||!hero.getClientRects().length)return;
    if(src&&(image.getAttribute('src')!==src||!image.complete||!image.naturalWidth))return;
    nativePresentedKey=key;frameOrigin=Date.now();window.Native.framePresented(pack,action,sequence,authored);
  });
  if(!src||image.complete&&image.naturalWidth)ready();
  else image.addEventListener('load',ready,{once:true});
}
let previewTicket=0,pendingPreview=null,previewCacheBytes=0;
function cachePreview(key,value){
  if(key in thumbnailCache)previewCacheBytes-=thumbnailCache[key].length*2;
  thumbnailCache[key]=value;previewCacheBytes+=value.length*2;
  while(Object.keys(thumbnailCache).length>192||previewCacheBytes>12*1024*1024){
    const oldest=Object.keys(thumbnailCache)[0];if(oldest===key)break;
    previewCacheBytes-=thumbnailCache[oldest].length*2;delete thumbnailCache[oldest];
  }
}
window.receivePreviewFrame=(ticket,value)=>{
  if(!pendingPreview||pendingPreview.ticket!==ticket)return;
  const pending=pendingPreview;pendingPreview=null;
  if(state&&pending.revision===state.frameRevision)cachePreview(pending.key,value||'');
  renderFrame();
};
function applyMaterialScale(material){
  const percent=material?(rulesFor(material.pack).find(rule=>rule.id===material.action)?.scalePercent??100):100;
  const key=(material?material.pack+':'+material.action:'sample')+':'+percent;
  if(lastPreviewScale===key){window.ActionScene?.alignHome(material);return;}lastPreviewScale=key;
  for(const view of document.querySelectorAll('#hero-pet .custom-pet,#floating-pet-touch .custom-pet'))view.style.transform=percent===100?'none':'scale('+(percent/100)+')';
  window.ActionScene?.alignHome(material);
}
function renderFrame() {
  if (!state||!petPageActive||document.hidden||(currentTab!=='home'&&(nativeMode||!state.overlayActive))) return;
  const action = renderedAction(), pack=state.appearance||'q';
  applyMaterialScale(displayedMaterial);
  const counts=state.customActionsByPack?.[pack]||state.customActions||{};
  const fallback=counts.idle?'idle':Object.keys(counts).find(id=>counts[id]>0&&!id.startsWith('edge_'))||'idle';
  const target=counts[action]?action:fallback, count=counts[target]||0;
  const sourceRule=rulesFor(pack).find(rule=>rule.id===target);const fps=sourceRule?.fps||8;
  const started=state.actionStartedAt||0;
  const originKey=pack+':'+action+':'+state.frameRevision+':'+started;
  if(originKey!==frameOriginKey){frameOriginKey=originKey;frameOrigin=action!=='idle'&&started?started:Date.now();}
  const timingKey=pack+':'+target+':'+state.frameRevision;
  if(timingKey!==gifTimingKey){gifTimingKey=timingKey;gifTimings=[];if(nativeMode&&typeof Native.frameTimings==='function')try{const values=JSON.parse(Native.frameTimings(pack,target));if(Array.isArray(values)&&values.length===count&&values.every(n=>Number.isInteger(n)&&n>=20))gifTimings=values;}catch(unavailable){}}
  const index=state.reduceMotion||(nativeMode&&action!=='idle'&&Number.isFinite(state.actionSequence)&&nativePresentedKey!==pack+':'+action+':'+state.actionSequence)?0:gifTimings.length&&sourceRule?.gifTiming!=='uniform'?ActionModel.timedIndex(Date.now()-frameOrigin,gifTimings):Math.floor(Math.max(0,Date.now()-frameOrigin)*fps/1000)%Math.max(1,count);
  let src = '',resolvedSourceAction=target;
  if (nativeMode) {
    if(count && (typeof window.Native.requestPreviewFrame==='function'||typeof window.Native.previewFrame==='function')){
      const key=frameKey(pack,target)+'#'+index;
      if(!(key in thumbnailCache)){
        if(typeof window.Native.requestPreviewFrame==='function'){
          if(!pendingPreview){pendingPreview={key,ticket:++previewTicket,revision:state.frameRevision};window.Native.requestPreviewFrame(pack,target,index,previewTicket);}
          return; // Retain the visible frame while the worker prepares the next one.
        }
        const value=window.Native.previewFrame(pack,target,index);if(value)cachePreview(key,value);
      }
      src=thumbnailCache[key];
    }
    else {src=getThumbnail(action);resolvedSourceAction=action;if(!src&&action!=='idle'){src=getThumbnail('idle');resolvedSourceAction='idle';}}
  }
  else {
    const frames = previewFrames[frameKey(pack,target)] || [];
    if (frames.length) src = frames[state.reduceMotion ? 0 : index % frames.length];
  }
  if(nativeMode&&!src){src=getThumbnail(fallback);resolvedSourceAction=fallback;}
  if(!src&&Object.values(counts).some(n=>n>0)&&lastImageSrc&&lastImagePack===pack){
    // Keep the last valid custom image; acknowledge only a fallback, never authored frames.
    reportNativeFrame(pack,action,state.actionSequence,false,lastImageSrc);return;
  }
  // Decode the next image before replacing the visible role; loading is not a fallback.
  if(src&&src!==lastImageSrc&&preparedVisualSrc!==src){
    if(pendingVisualSrc!==src){
      pendingVisualSrc=src;const candidate=new Image();
      candidate.onload=()=>{if(pendingVisualSrc===src){preparedVisualSrc=src;pendingVisualSrc='';renderFrame();}};
      candidate.onerror=()=>{if(pendingVisualSrc===src)pendingVisualSrc='';};
      candidate.src=src;
    }
    return;
  }
  displayedMaterial=src?{pack,action:resolvedSourceAction}:null;applyMaterialScale(displayedMaterial);
  if (lastImageSrc === src && currentFrameAction === (state.appearance + ':' + action)) {reportNativeFrame(pack,action,state.actionSequence,resolvedSourceAction===action&&Boolean(src),src);return;}
  currentFrameAction = state.appearance + ':' + action; lastImageSrc = src; lastImagePack=pack;
  for (const container of [$('hero-pet'), $('floating-pet-touch')]) {
    container.querySelector('svg').toggleAttribute('hidden',Boolean(src));
    container.querySelector('svg use').setAttribute('href', state.appearance === 'normal' ? '#pet-normal-art' : '#pet-art');
    const image = container.querySelector('img'); image.hidden = !src;
    if (src) image.src = src;
  }
  reportNativeFrame(pack,action,state.actionSequence,resolvedSourceAction===action&&Boolean(src),src);
}
function renderJournal() {
  const target = $('journal'); target.replaceChildren();
  if (!state.journal?.length) {
    target.innerHTML = '<div class="empty-state">还没有留下足迹。<br>摸摸脑袋，我们的故事从这里开始。</div>'; return;
  }
  for (const entry of state.journal) {
    const row = document.createElement('div'); row.className = 'journal-item';
    const badge = document.createElement('span'); badge.className = 'action-icon lilac'; badge.innerHTML = icon(actionIcons[entry.kind] || 'spark');
    const copy = document.createElement('div'); copy.textContent = entry.title;
    const date = new Date(entry.time); const small = document.createElement('small');
    small.textContent = date.toLocaleDateString('zh-CN', { month: 'long', day: 'numeric' }) + ' · ' + date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' });
    copy.appendChild(small); row.append(badge, copy); target.appendChild(row);
  }
}
function rulesFor(pack=state?.appearance||'q') {return state?.actionCatalog?.[pack]?.items||ActionModel.defaults();}
function ruleInput(form,label,type,value,key,min,max) {
  const wrap=document.createElement('label');wrap.textContent=label;const input=document.createElement('input');input.type=type;input.value=value;input.dataset.rule=key;
  if(min!==undefined)input.min=min;if(max!==undefined)input.max=max;input.required=true;if(type==='number')input.step=key==='holdMs'||key==='durationMs'?'0.1':'1';else input.maxLength=40;
  wrap.appendChild(input);form.appendChild(wrap);return input;
}
async function changeAction(command) {
  if(nativeMode){const error=window.Native.actionChange(JSON.stringify(command));if(error)throw Error(error);return;}
  const pack=command.pack;const catalog=browserState.actionCatalog[pack];
  if(command.operation==='title') {if(!command.title.trim()||command.title.trim().length>40)throw Error('动作库名称需要 1–40 字');catalog.title=command.title.trim();}
  else if(command.operation==='delete') {
    if(!catalog.items.some(r=>r.id===command.id))throw Error('动作已删除，请刷新');
    (catalog.deletedIds ||= []).push(command.id);
    const key=frameKey(pack,command.id);await dbWrite(key,null);delete previewFrames[key];delete browserState.customActionsByPack[pack][command.id];
    catalog.items=catalog.items.filter(r=>r.id!==command.id);browserState.frameRevision++;
    if(browserState.appearance===pack&&browserState.action===command.id){browserState.action='idle';browserState.actionUntil=0;}
  } else {
    const items=catalog.items;
    if(!command.id){if(items.length>=64)throw Error('每套最多 64 个动作');command.id='custom_'+Array.from(crypto.getRandomValues(new Uint8Array(8)),n=>n.toString(16).padStart(2,'0')).join('');}
    const old=items.find(r=>r.id===command.id);
    const value=ActionModel.validate(command.operation==='alignment'?{...old,...ActionAlignment.validate(command)}:{...old,...command}),index=items.findIndex(r=>r.id===value.id);if(index<0)items.push(value);else items[index]=value;
  }
  refresh();
}
function renderLibrary() {
  if(!state)return;
  const rules=rulesFor(libraryPack),library=$('action-library');library.replaceChildren();let customCount=0;
  $('library-title').value=state.actionCatalog?.[libraryPack]?.title||(libraryPack==='normal'?'正常版':'Q 版');
  for(const rule of rules) {
    const action=rule.id,name=rule.name,count=(state.customActionsByPack?.[libraryPack]||(libraryPack===(state.appearance||'q')?state.customActions:{}))?.[action]||0;if(count)customCount++;
    const card=document.createElement('div');card.className='library-card';card.dataset.action=action;
    const preview=document.createElement('div');preview.className='library-preview action-'+action;
    const badge=document.createElement('span');badge.className='library-badge';badge.textContent=count?`${count} 帧 · 已导入`:'样本';
    const thumb=getThumbnail(action,libraryPack);if(thumb){const image=document.createElement('img');image.src=thumb;image.alt=name+'动作预览';preview.appendChild(image);}else preview.innerHTML=`<svg class="pet-illustration" aria-hidden="true"><use href="${libraryPack==='normal'?'#pet-normal-art':'#pet-art'}"/></svg>`;
    preview.appendChild(badge);
    const info=document.createElement('div');info.className='library-info';const title=document.createElement('b');title.textContent=name;info.appendChild(title);
    const form=document.createElement('form');form.className='action-rule-form';
    ruleInput(form,'动作名称','text',name,'name');ruleInput(form,'概率 %','number',rule.probability,'probability',0,100);
    const label=document.createElement('label');label.textContent='触发方式';const select=document.createElement('select');select.dataset.rule='trigger';
    const options={manual:'只手动预览',idle:'待机时随机',click1:'点击宠物 1 次',click2:'连续点击 2 次',click3:'连续点击 3 次',click5:'连续点击 5 次',click6:'连续点击 6 次',click7:'连续点击 7 次',click8:'连续点击 8 次',hold:'按住宠物',drag:'拖动宠物',reply:'回复时',walk_left:'向左散步时',walk_right:'向右散步时'};
    for(const [value,text] of Object.entries(options)){const option=document.createElement('option');option.value=value;option.textContent=text;select.appendChild(option);}select.value=rule.trigger;select.disabled=action.startsWith('edge_');label.style.gridColumn='1/-1';label.appendChild(select);form.appendChild(label);
    const hold=ruleInput(form,'按住时长（秒）','number',rule.holdMs/1000,'holdMs',.1,10);hold.parentElement.hidden=select.value!=='hold';select.addEventListener('change',()=>hold.parentElement.hidden=select.value!=='hold');
    ruleInput(form,'素材大小 %','number',rule.scalePercent??100,'scalePercent',50,200);ruleInput(form,'帧率 FPS','number',rule.fps,'fps',1,60);ruleInput(form,'最短停留（秒）','number',rule.durationMs/1000,'durationMs',.1,120);
    const timingLabel=document.createElement('label');timingLabel.textContent='GIF播放时序';const timingSelect=document.createElement('select');timingSelect.dataset.rule='gifTiming';
    for(const [value,text] of [['original','原始帧时长（不使用FPS）'],['uniform','统一帧率（使用FPS）']]){const option=document.createElement('option');option.value=value;option.textContent=text;timingSelect.appendChild(option);}timingSelect.value=rule.gifTiming||'original';timingLabel.appendChild(timingSelect);form.appendChild(timingLabel);
    form.querySelector('[data-rule="fps"]').addEventListener('input',()=>{timingSelect.value='uniform';});
    if(count){const inspect=document.createElement('button');inspect.type='button';inspect.className='text-button';inspect.textContent='查看GIF帧时长';const detail=document.createElement('p');detail.className='form-note';detail.hidden=true;detail.setAttribute('role','status');
      inspect.onclick=()=>{detail.hidden=false;try{detail.textContent=nativeMode&&typeof Native.frameTimings==='function'?ActionModel.gifTimingInfo(JSON.parse(Native.frameTimings(libraryPack,action))):'帧时长检查请在安卓安装版使用';}catch(unavailable){detail.textContent='暂时无法读取帧时长，请稍后再试';}};form.append(inspect,detail);}
    const save=document.createElement('button');save.type='submit';save.className='small-primary';save.textContent='保存动作设置';form.appendChild(save);
    form.addEventListener('submit',async event=>{event.preventDefault();const command={...rulesFor(libraryPack).find(r=>r.id===action),pack:libraryPack,id:action,operation:'save'};for(const el of form.querySelectorAll('[data-rule]'))command[el.dataset.rule]=el.type==='number'?Number(el.value):el.value;command.holdMs=Math.round(command.holdMs*1000);command.durationMs=Math.round(command.durationMs*1000);try{ActionModel.validate(command);await changeAction(command);showToast('动作设置已保存');}catch(e){showToast(e.message);}});
    if(count&&!action.startsWith('edge_')){const align=document.createElement('button');align.type='button';align.className='text-button action-alignment-open';align.textContent=rule.alignEnabled?'定位与大小 · 已校准':'定位与大小';align.onclick=()=>window.ActionScene?.calibrate(libraryPack,action);form.appendChild(align);}
    const buttons=document.createElement('div');buttons.className='library-buttons';
    const load=document.createElement('button');load.type='button';load.innerHTML=icon('upload')+(count?'替换图片 / GIF':'导入图片 / GIF');load.setAttribute('aria-label','导入'+name+'图片');load.onclick=()=>importAction(action,false);buttons.appendChild(load);
    const sprite=document.createElement('button');sprite.type='button';sprite.textContent='精灵图';sprite.setAttribute('aria-label','导入'+name+'精灵图');sprite.onclick=()=>importAction(action,true);buttons.appendChild(sprite);
    if(count){const reset=document.createElement('button');reset.type='button';reset.className='reset-action';reset.textContent='恢复样本';reset.onclick=()=>resetAction(action);buttons.appendChild(reset);}
    const tryButton=document.createElement('button');tryButton.type='button';tryButton.textContent='预览';tryButton.onclick=()=>{if(action.startsWith('edge_')){showToast('左、右贴边素材用于对应屏幕边缘；建议和待机图使用相同画布与角色尺寸');return;}mutate('playAction',libraryPack,action);tab('home');};buttons.appendChild(tryButton);
    {const remove=document.createElement('button');remove.type='button';remove.textContent='删除动作';remove.onclick=async()=>{if(!confirm('删除这个动作及它的素材？'))return;try{await changeAction({pack:libraryPack,id:action,operation:'delete'});showToast('动作已删除');}catch(e){showToast(e.message);}};buttons.appendChild(remove);}
    info.append(form,buttons);card.append(preview,info);library.appendChild(card);
  }
  window.ActionScene?.restoreDrafts(libraryPack);
  $('pack-count').textContent=`${customCount} / ${rules.length} 已替换`;
}
function importAction(action,sprite=false) {
  if(nativeMode){window.Native[sprite?'selectSprite':'selectImages'](libraryPack,action);return;}
  pendingPack=libraryPack;pendingImport=action;pendingSprite=sprite;$('image-picker').multiple=!sprite;$('image-picker').value='';$('image-picker').click();
}
async function resetAction(action) {
  const pack=libraryPack,key=frameKey(pack,action);if(!confirm(`恢复${pack==='normal'?'正常版':'Q 版'}的这个动作？仅移除这套形象的该动作图片。`))return;
  if(nativeMode){window.Native.resetImages(pack,action);return;}
  try{await dbWrite(key,null);delete previewFrames[key];delete browserState.customActionsByPack[pack][action];browserState.frameRevision++;refresh();renderLibrary();showToast('该动作已恢复样本');}catch(e){showToast('保存失败，原动作保持不变');}
}
function openDatabase() {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open('requiem-frames', 1);
    request.onupgradeneeded = () => request.result.createObjectStore('actions');
    request.onsuccess = () => resolve(request.result); request.onerror = () => reject(request.error);
  });
}
function dbWrite(action, frames) {
  return new Promise((resolve, reject) => {
    if (!database) { reject(new Error('当前浏览器无法保存素材，请用 http://localhost 预览或使用安卓版本')); return; }
    const tx = database.transaction('actions', 'readwrite');
    if (frames) tx.objectStore('actions').put(frames, action); else tx.objectStore('actions').delete(action);
    tx.oncomplete = resolve; tx.onerror = () => reject(tx.error); tx.onabort = () => reject(tx.error);
  });
}
async function readImage(file) {
  if(!['image/gif','image/png','image/webp','image/jpeg'].includes(file.type))throw Error('使用 GIF / PNG / WebP / JPEG');if(file.type==='image/gif'&&file.size>32*1024*1024)throw Error('GIF不能超过32MB');
  const data=await new Promise((resolve,reject)=>{const reader=new FileReader();reader.onload=()=>resolve(reader.result);reader.onerror=()=>reject(Error('图片读取失败'));reader.readAsDataURL(file);});
  const image=await new Promise((resolve,reject)=>{const image=new Image();image.onload=()=>resolve(image);image.onerror=()=>reject(Error('图片损坏'));image.src=data;});return {data,image};
}
async function storeBrowserFrames(pack,action,images) {
  if(!rulesFor(pack).some(r=>r.id===action))throw Error('动作已删除，未导入素材');
  const key=frameKey(pack,action);await dbWrite(key,images);previewFrames[key]=images;browserState.customActionsByPack[pack][action]=images.length;browserState.frameRevision++;refresh();renderLibrary();showToast(`已导入 ${images.length} 帧动作图片`);
}
function cellData(image,rect) {
  const w=rect[2]-rect[0],h=rect[3]-rect[1],scale=Math.min(1,512/Math.max(w,h)),canvas=document.createElement('canvas');canvas.width=Math.max(1,Math.round(w*scale));canvas.height=Math.max(1,Math.round(h*scale));canvas.getContext('2d').drawImage(image,rect[0],rect[1],w,h,0,0,canvas.width,canvas.height);return canvas.toDataURL('image/png');
}
function spriteCells() {return ActionModel.grid(Number($('sprite-columns').value),Number($('sprite-rows').value),Number($('sprite-count').value),spriteSource.image.width,spriteSource.image.height,Number($('sprite-first').value)-1);}
function updateSpritePreview(){if(!spriteSource)return;try{$('sprite-preview').src=cellData(spriteSource.image,spriteCells()[0]);$('sprite-error').textContent='首帧预览；按从左到右、从上到下播放。';}catch(e){$('sprite-error').textContent=e.message;}}
$('image-picker').addEventListener('change',async()=>{
 const files=Array.from($('image-picker').files);if(!files.length)return;if(files.length>512){showToast('每个动作最多 512 帧');return;}
 const action=pendingImport,pack=pendingPack,sprite=pendingSprite;
 try{
  showToast('正在读取动作图片…');const sources=[];for(const file of files)sources.push(await readImage(file));
  if(sources.length===1&&files[0].type!=='image/gif'){const source=sources[0],canvas=document.createElement('canvas'),scale=Math.min(1,512/Math.max(source.image.width,source.image.height));canvas.width=Math.max(1,Math.round(source.image.width*scale));canvas.height=Math.max(1,Math.round(source.image.height*scale));const context=canvas.getContext('2d');context.drawImage(source.image,0,0,canvas.width,canvas.height);const guess=ActionModel.guess(files[0].name,canvas.width,canvas.height,context.getImageData(0,0,canvas.width,canvas.height).data);
   if(sprite||guess[0]*guess[1]>1){spriteSource={...source,action,pack};$('sprite-columns').value=guess[0];$('sprite-rows').value=guess[1];$('sprite-count').value=Math.min(512,guess[0]*guess[1]);$('sprite-first').value=1;$('sprite-dimensions').textContent=`图片 ${source.image.width} × ${source.image.height}，识别结果可修改。`;$('sprite-dialog').showModal();updateSpritePreview();return;}
  }
  await storeBrowserFrames(pack,action,sources.map(s=>s.data));
 }catch(e){showToast(e.message||'导入失败，原动作保持不变');}
});
for(const id of ['sprite-columns','sprite-rows','sprite-count','sprite-first'])$(id).addEventListener('input',updateSpritePreview);
$('sprite-form').addEventListener('submit',async event=>{event.preventDefault();try{const source=spriteSource,images=spriteCells().map(rect=>cellData(source.image,rect));await storeBrowserFrames(source.pack,source.action,images);$('sprite-dialog').close();}catch(e){$('sprite-error').textContent=e.message;}});
$('sprite-single').addEventListener('click',async()=>{try{const source=spriteSource;await storeBrowserFrames(source.pack,source.action,[source.data]);$('sprite-dialog').close();}catch(e){$('sprite-error').textContent=e.message;}});
$('sprite-cancel').addEventListener('click',()=>$('sprite-dialog').close());$('sprite-dialog').addEventListener('close',()=>{spriteSource=null;$('image-picker').value='';});
function playBrowserAction(id) {const rule=rulesFor(browserState.appearance).find(r=>r.id===id);if(!rule)return;browserState.actionStartedAt=Date.now();browserState.action=id;browserState.actionUntil=id==='sleep'&&rule.trigger==='manual'?0:Date.now()+ActionModel.playDuration(rule.durationMs,rule.fps,browserState.customActionsByPack[browserState.appearance]?.[id]||0);}
function runGesture(event,hold=0) {
 if(event==='click4'){if(nativeMode&&typeof window.Native.gesture==='function')window.Native.gesture(event,hold);else openOutside();return;}
 if(nativeMode){if(typeof window.Native.gesture==='function')window.Native.gesture(event,hold);else if(event==='click1')mutate('interact','touch');else if(event==='click2'||event==='hold')tab('chat');return;}
 if(event==='click1'){const hour=new Date().getHours();browserState.touchReply=localLineDeck.next(browserState.focusRunning?'touch_focus':hour>=23||hour<6?'touch_night':'touch_day');browserState.touchReplyAt=Date.now();try{localStorage.setItem('pet-local-lines-v1',JSON.stringify(localLineDeck.recent()));}catch(_){}}
 const rules=rulesFor(),bound=rules.some(r=>ActionModel.matches(r,event,hold));
 if((event==='drag'||event==='hold')&&/^click[1-8]$/.test(rules.find(r=>r.id===browserState.action)?.trigger||'')){browserState.action='idle';browserState.actionUntil=0;}
 if(bound){const selected=ActionModel.choose(rules,event,hold);if(selected)playBrowserAction(selected.id);else {browserState.action='idle';browserState.actionUntil=0;}refresh();}
 else if(event==='click1'){refresh();}else if(event==='click2'||event==='hold')tab('chat');
}
const busyGestureTargets=new Set();
function installDrag(target,touchTarget,hero) {
 let drag=null,taps=0,tapTimer,held=false,holdTimers=[],maximum=4,tapAt=0,tapX=0,tapY=0,suppressPointerClickUntil=0;
 const syncBusy=()=>{if(drag||taps)busyGestureTargets.add(touchTarget);else busyGestureTargets.delete(touchTarget);};
 const cancelTaps=()=>{clearTimeout(tapTimer);taps=0;syncBusy();};
 const cancelHolds=()=>{holdTimers.forEach(clearTimeout);holdTimers=[];};
 const cancel=()=>{suppressPointerClickUntil=Date.now()+400;cancelHolds();cancelTaps();drag=null;held=false;syncBusy();if(hero)target.style.transform='';};
 const tapped=event=>{clearTimeout(tapTimer);taps++;tapAt=Date.now();tapX=event.clientX;tapY=event.clientY;if(taps===maximum){const count=taps;cancelTaps();runGesture('click'+count);}else tapTimer=setTimeout(()=>{const count=taps;taps=0;syncBusy();runGesture('click'+count);},200);syncBusy();};
 const move=event=>{
  if(!drag||event.pointerId!==drag.id||held)return;
  const dx=event.clientX-drag.x,dy=event.clientY-drag.y;
  if(Math.hypot(dx,dy)<=10&&!drag.moved)return;
  if(!drag.moved)runGesture('drag');drag.moved=true;cancelHolds();cancelTaps();
  if(hero)target.style.transform=`translate(${Math.max(-70,Math.min(70,dx))}px,${Math.max(-20,Math.min(20,dy))}px)`;
  else{target.style.right='auto';target.style.bottom='auto';target.style.left=Math.max(0,Math.min(innerWidth-target.offsetWidth,drag.left+dx))+'px';target.style.top=Math.max(0,Math.min(innerHeight-target.offsetHeight,drag.top+dy))+'px';}
 };
 touchTarget.addEventListener('pointerdown',event=>{
  if(drag){cancel();return;}
  if(event.button!==0||!event.isPrimary)return;
  const continues=taps&&Date.now()-tapAt<=200&&Math.hypot(event.clientX-tapX,event.clientY-tapY)<=24;
  if(taps&&!continues){const count=taps;cancelTaps();runGesture('click'+count);}
  clearTimeout(tapTimer);held=false;cancelHolds();
  maximum=Math.max(4,...rulesFor().map(r=>/^click[1-8]$/.test(r.trigger)?Number(r.trigger.slice(5)):0));
  const configured=[...new Set(rulesFor().filter(r=>r.trigger==='hold').map(r=>r.holdMs))].sort((a,b)=>a-b);
  const thresholds=configured.length?configured:[600],rect=target.getBoundingClientRect();
  drag={id:event.pointerId,x:event.clientX,y:event.clientY,left:rect.left,top:rect.top,moved:false,started:Date.now(),thresholds};
  for(const duration of thresholds)holdTimers.push(setTimeout(()=>{if(drag&&!drag.moved){held=true;cancelTaps();runGesture('hold',duration);}},duration));
  syncBusy();touchTarget.setPointerCapture(event.pointerId);
 });
 touchTarget.addEventListener('pointermove',event=>{
  for(const sample of event.getCoalescedEvents?.()||[])move(sample);
  move(event);
 });
 touchTarget.addEventListener('pointerup',event=>{
  if(!drag||event.pointerId!==drag.id)return;
  suppressPointerClickUntil=Date.now()+400;move(event);const elapsed=Date.now()-drag.started;
  if(!drag.moved&&!held&&elapsed>=drag.thresholds[0]){held=true;cancelTaps();for(const duration of drag.thresholds.filter(t=>t<=elapsed))runGesture('hold',duration);}
  cancelHolds();
  if(hero)target.style.transform='';else if(state.snap&&drag.moved){const side=ActionModel.snapSide(target.getBoundingClientRect().left,target.offsetWidth,innerWidth);if(side>=0)target.style.left=side===0?'0px':Math.max(0,innerWidth-target.offsetWidth)+'px';}
  if(!drag.moved&&!held&&elapsed<=Math.min(450,drag.thresholds[0]-1))tapped(event);else cancelTaps();
  drag=null;syncBusy();
 });
 touchTarget.addEventListener('pointercancel',cancel);
 touchTarget.addEventListener('lostpointercapture',()=>{if(drag)cancel();});
 touchTarget.addEventListener('keydown',event=>{if(event.key==='Enter'||event.key===' ')suppressPointerClickUntil=0;});
 touchTarget.addEventListener('click',event=>{if(event.detail===0&&!drag&&!event.pointerType&&Date.now()>suppressPointerClickUntil)runGesture('click1');});
}
document.querySelectorAll('[data-tab]').forEach(button => button.addEventListener('click', () => tab(button.dataset.tab)));
document.querySelectorAll('[data-settings-category]').forEach(button=>button.addEventListener('click',()=>{tab('settings');const category=document.getElementById('settings-category-'+button.dataset.settingsCategory);if(category){category.open=true;category.scrollIntoView({block:'start'});}}));
document.querySelector('.brand').addEventListener('click', event => { event.preventDefault(); tab('home'); });
document.querySelectorAll('[data-action]').forEach(button => button.addEventListener('click', () => mutate('interact', button.dataset.action)));
$('overlay-switch').addEventListener('click', () => mutate('overlay', $('overlay-switch').getAttribute('aria-checked')!=='true'));
$('close-floating').addEventListener('click', () => mutate('overlay', false));
document.querySelectorAll('[data-setting]').forEach(el => {
  if (el.matches('select')) {
    el.addEventListener('change', () => mutate('setting', el.dataset.setting, el.value));
  } else if (el.matches('input')) {
    el.addEventListener('input', () => $(el.dataset.setting + '-output').textContent = el.value + (el.dataset.setting === 'size' ? ' dp' : '%'));
    el.addEventListener('change', () => mutate('setting', el.dataset.setting, el.value));
  } else el.addEventListener('click', () => mutate('setting', el.dataset.setting, String(!(state[el.dataset.setting]??(['naturalBlink','desktopProactiveBubble'].includes(el.dataset.setting))))));
});
installDrag($('hero-pet'), $('hero-pet'), true);
installDrag($('floating-pet'), $('floating-pet-touch'), false);
function rulesForPackHas(pack,id){return browserState.actionCatalog[pack].items.some(r=>r.id===id);}
$('floating-chat-read').addEventListener('change',event=>{
  const desired=event.target.checked;
  event.target.checked=state?.floatingChatRead!==false;
  if(nativeMode&&typeof Native.floatingChatRead==='function')Native.floatingChatRead(desired);
});
$('floating-chat-read-voice').addEventListener('change',event=>{
  if(nativeMode&&typeof Native.floatingChatReadVoice==='function')Native.floatingChatReadVoice(event.target.value);
});
$('kokoro-voice-download').addEventListener('click',()=>{
  if(nativeMode&&typeof Native.downloadKokoroVoice==='function')Native.downloadKokoroVoice();
});
$('kokoro-voice-import').addEventListener('click',()=>{
  if(nativeMode&&typeof Native.importKokoroVoice==='function')Native.importKokoroVoice();
});
$('kokoro-voice-remove').addEventListener('click',()=>{
  if(nativeMode&&typeof Native.removeKokoroVoice==='function'&&confirm('卸载晓晓并清理下载文件？'))Native.removeKokoroVoice();
});
$('kokoro-smooth').addEventListener('change',event=>{
  if(nativeMode&&typeof Native.kokoroSmooth==='function')Native.kokoroSmooth(event.target.checked);
});
function updateDoubaoVoiceFields(){
  const clone=$('doubao-voice-version').value!=='preset';
  $('doubao-preset-field').hidden=clone;
  $('doubao-clone-field').hidden=!clone;
  $('doubao-clone-id').disabled=!clone;
  $('doubao-clone-id').required=clone;
}
$('doubao-voice-version').addEventListener('change',updateDoubaoVoiceFields);
$('doubao-voice-form').addEventListener('submit',event=>{
  event.preventDefault();
  if(!nativeMode||typeof Native.saveDoubaoVoice!=='function')return;
  const key=$('doubao-voice-key');
  const error=Native.saveDoubaoVoice($('doubao-voice-speaker').value,key.value.trim(),
    $('doubao-voice-version').value,$('doubao-clone-id').value.trim(),
    $('doubao-voice-speed').valueAsNumber,$('doubao-voice-pitch').valueAsNumber,$('doubao-voice-volume').valueAsNumber);
  if(!error)key.value='';
  $('doubao-voice-save-status').textContent=error||'已保存，可以试听';
});
$('doubao-voice-clear').addEventListener('click',()=>{
  if(!nativeMode||typeof Native.clearDoubaoVoice!=='function')return;
  const error=Native.clearDoubaoVoice();
  $('doubao-voice-save-status').textContent=error||'密钥已移除';
});
$('floating-chat-read-preview').addEventListener('click',()=>{
  if(nativeMode&&typeof Native.floatingChatReadPreview==='function')Native.floatingChatReadPreview();
});
async function boot() {
  if (!nativeMode) {
    browserState = PetModel.create(Date.now());
    try { const saved = JSON.parse(localStorage.getItem('requiem-sample-v1')); if (saved) browserState = { ...browserState, ...saved, overlayActive: false, native: false }; } catch (_) { }
    browserState.singleAppearancePack ||= browserState.appearance === 'normal' ? 'normal' : 'q';
    browserState.appearance=browserState.singleAppearancePack;
    browserState.customActionsByPack ||= { q: {}, normal: {} };
    browserState.actionCatalog ||= {q:{title:'Q 版',items:ActionModel.defaults()},normal:{title:'正常版',items:ActionModel.defaults()}};
    for(const pack of ['q','normal']){const c=browserState.actionCatalog[pack];c.items=ActionModel.merge(c.items,c.deletedIds).map(r=>r.trigger==='click4'?{...r,trigger:'manual'}:r);}
    browserState.lastTick = Date.now();
    try {
      database = await openDatabase();
      await new Promise((resolve, reject) => {
        const tx = database.transaction('actions', 'readonly'); const request = tx.objectStore('actions').openCursor();
        browserState.customActionsByPack = { q: {}, normal: {} };
        request.onsuccess = () => { const cursor = request.result; if (!cursor) { resolve(); return; } previewFrames[cursor.key] = cursor.value; const normal = String(cursor.key).startsWith('normal:'); browserState.customActionsByPack[normal ? 'normal' : 'q'][normal ? String(cursor.key).slice(7) : cursor.key] = cursor.value.length; cursor.continue(); };
        request.onerror = () => reject(request.error);
      });
    } catch (_) { browserState.customActions = {}; }
  }
  if(!nativeMode){for(const pack of ['q','normal'])for(const id of ['edge_left','edge_right']){const key=frameKey(pack,id),legacy=previewFrames[frameKey(pack,'edge_idle')];if(legacy&&!previewFrames[key]&&rulesForPackHas(pack,id)&&!browserState.edgeMigrated?.[pack]?.[id]){await dbWrite(key,legacy);previewFrames[key]=legacy;browserState.customActionsByPack[pack][id]=legacy.length;}browserState.edgeMigrated ||= {};browserState.edgeMigrated[pack] ||= {};browserState.edgeMigrated[pack][id]=true;}}
  refresh(); renderLibrary();
  setInterval(refresh, 1000); setInterval(renderFrame, 16);
  if (!nativeMode) setInterval(() => {
    if (!state.overlayActive || !state.wander || state.reduceMotion || state.action !== 'idle' || document.hidden || busyGestureTargets.size) return;
    const pet = $('floating-pet'), rect = pet.getBoundingClientRect();
    const max=innerWidth-pet.offsetWidth,choice=ActionModel.directionalWalk(rulesFor(),state.customActionsByPack?.[state.appearance]||{},rect.left>0,rect.left<max,Math.random()>.5?0:1);
    if(!choice)return;
    playBrowserAction(choice.rule.id);refresh();
    pet.style.right='auto';pet.style.bottom='auto';pet.style.left=rect.left+'px';pet.style.top=rect.top+'px';
    const pack=state.appearance,started=browserState.actionStartedAt,direction=choice.direction===0?-1:1;
    const step=()=>{
      if(browserState.action!==choice.rule.id||browserState.actionStartedAt!==started||browserState.appearance!==pack)return;
      if(!browserState.overlayActive||!browserState.wander||browserState.reduceMotion||document.hidden||busyGestureTargets.size||Date.now()>=browserState.actionUntil){browserState.action='idle';browserState.actionUntil=0;refresh();return;}
      const before=pet.getBoundingClientRect().left,max=Math.max(0,innerWidth-pet.offsetWidth);
      const next=Math.max(0,Math.min(max,before+direction*3));pet.style.left=next+'px';
      if(next===before||next===0||next===max){browserState.action='idle';browserState.actionUntil=0;refresh();return;}
      setTimeout(step,Math.max(16,1000/choice.rule.fps));
    };
    step();
  }, 12000);
  document.addEventListener('visibilitychange', () => { if (!document.hidden) refresh(); else if (!nativeMode) saveBrowser(); });
}
boot().catch(() => showToast('初始化失败，请重新打开样本'));

$('edge-mode').addEventListener('change', () => mutate('setting', 'edgeMode', $('edge-mode').value));

function openOutside() {
  if(nativeMode&&typeof window.Native.lookOutside==='function')window.Native.lookOutside();
  else showToast('看看外面需要在安卓安装版中使用');
}
$('outside-open').addEventListener('click',openOutside);

$('pet-name-form').addEventListener('submit',event=>{event.preventDefault();const name=$('pet-name').value.trim();if(!name||name.length>40){showToast('桌宠名称需要 1–40 字');return;}mutate('setting','petName',name);showToast('桌宠名称已保存');});
$('library-title-form').addEventListener('submit',async event=>{event.preventDefault();try{await changeAction({pack:libraryPack,operation:'title',title:$('library-title').value});showToast('动作库名称已保存');}catch(e){showToast(e.message);}});
$('add-action').addEventListener('click',async()=>{try{await changeAction({pack:libraryPack,operation:'save',id:'',name:'新动作',trigger:'manual',probability:100,holdMs:1000,fps:8,durationMs:4500});showToast('已新增动作，可设置名称与触发');}catch(e){showToast(e.message);}});
let nextBrowserIdle=0;
setInterval(()=>{if(!nativeMode&&state&&state.overlayActive&&state.action==='idle'&&!state.focusRunning&&!document.hidden&&Date.now()>=nextBrowserIdle){nextBrowserIdle=Date.now()+15000;runGesture('idle');}},1000);

$('countdown-form').addEventListener('submit',event=>{
  event.preventDefault();const seconds=Number($('countdown-length').value)*Number($('countdown-unit').value);
  if(!Number.isInteger(seconds)||seconds<1||seconds>86400){showToast('请选择1秒到24小时');return;}
  if(!nativeMode||typeof window.Native.timerStart!=='function'){showToast('闹钟功能需要安卓安装版');return;}
  window.Native.timerStart(seconds,$('countdown-backend').value==='system');
});
for(const [id,method] of [['countdown-cancel','timerCancel'],['countdown-clock','timerClock'],['countdown-silence','timerSilence']])$(id).addEventListener('click',()=>{
  if(nativeMode&&typeof window.Native[method]==='function')window.Native[method]();else showToast('闹钟功能需要安卓安装版');
});

var tasksRendered='',taskEditing='';
function renderTasks(){
  if(window.renderNotebook)window.renderNotebook();
  refreshDraftHint();
  const tasks=state.tasks||{items:[]},all=tasks.items||[];
  const todoMode=$('tasks-type-filter').value==='todo';$('notes-state-filter').hidden=!todoMode;if(!todoMode)$('tasks-filter').value='all';$('todo-overview').hidden=!todoMode;$('tasks-panel').dataset.view=todoMode?'todo':'notes';const pendingTodos=all.filter(r=>r.kind==='todo'&&!r.done),startToday=new Date().setHours(0,0,0,0),endToday=new Date().setHours(24,0,0,0);
  $('todo-counts').textContent=`未完成 ${pendingTodos.length} · 今天 ${pendingTodos.filter(r=>r.due>=startToday&&r.due<endToday).length} · 已逾期 ${pendingTodos.filter(r=>r.due>0&&r.due<Date.now()).length}`;
  $('todo-notice').textContent=!tasks.notifications||tasks.notificationBlocked?'通知未开启或通知渠道被关闭，到期通知可能无法显示。点提醒权限检查。':!tasks.exact?'通知已开启；准时提醒权限未开启，后台通知可能延迟。':'通知已就绪；新建待办默认静音，完成与否由你勾选。';
  $('tasks-status').textContent=tasks.error||(!nativeMode?'闹钟与笔记需要安卓安装版':tasks.scheduleFailed?'后台提醒安排失败，请检查权限':!tasks.notifications?'请开启通知，以接收到时提醒':!tasks.exact?'未允许准时提醒，后台可能延迟':'本机提醒已就绪');
  $('clock-permission-status').textContent=$('tasks-status').textContent;
  const selectedTag=$('tasks-tag-filter').value,tags=NoteTags.options(all);
  if(JSON.stringify(tags)!==$('tasks-tag-filter').dataset.tags){
    $('tasks-tag-filter').dataset.tags=JSON.stringify(tags);$('tasks-tag-filter').replaceChildren(new Option('全部标签',''),...tags.map(tag=>new Option(tag,tag)));const retained=tags.find(value=>NoteTags.key(value)===NoteTags.key(selectedTag));if(retained)$('tasks-tag-filter').value=retained;
  }
  const filter=$('tasks-filter').value,type=$('tasks-type-filter').value,tag=$('tasks-tag-filter').value,query=$('notes-search').value.trim().toLocaleLowerCase();
  const alarmRows=all.filter(row=>row.kind==='alarm');
  const alarms=alarmRows.filter(row=>row.due>0&&!row.done&&!row.delivered).sort((a,b)=>a.due-b.due);
  $('alarm-status').textContent=alarms.length?`下一次响铃：${new Date(alarms[0].due).toLocaleString()}`:'暂无待响铃的闹钟';
  const rows=all.filter(row=>(!window.noteFolderMatches||window.noteFolderMatches(row))&&(row.kind||'todo')!=='alarm'&&(type==='all'||(row.kind||'todo')===type)&&NoteTags.matches(row,tag)&&(filter==='all'||(filter==='done'?row.done:(row.kind==='note'||!row.done)))&&(!query||[row.text,...(row.tags||[])].join('\n').toLocaleLowerCase().includes(query))&&(type!=='todo'||$('todo-due-filter').value==='all'||($('todo-due-filter').value==='today'?row.due>=startToday&&row.due<endToday:$('todo-due-filter').value==='overdue'?row.due>0&&row.due<Date.now()&&!row.done:!row.due))).sort((a,b)=>type!=='todo'?(Number(Boolean(b.pinned))-Number(Boolean(a.pinned))||(b.created||0)-(a.created||0)):Number(Boolean(a.done))-Number(Boolean(b.done))||((a.due||Number.MAX_SAFE_INTEGER)-(b.due||Number.MAX_SAFE_INTEGER))||(b.created||0)-(a.created||0));
  document.querySelectorAll('[data-task-type]').forEach(button=>button.setAttribute('aria-pressed',String(button.dataset.taskType===type)));
  const signature=JSON.stringify([rows,alarmRows,filter,type,tag,query,window.noteFolderSelected||'',$('todo-due-filter').value,new Date().toDateString(),type==='todo'?Math.floor(Date.now()/60000):0]);if(signature===tasksRendered)return;tasksRendered=signature;
  function entry(row,alarm){
    const item=document.createElement('div');item.dataset.taskId=row.id;item.className='task-row'+(row.kind==='note'?' note-card':!alarm?' todo-card':'');item.classList.toggle('task-done',Boolean(row.done));
    if(row.kind==='note'){
      const marker=document.createElement('span');marker.className='note-row-mark';marker.textContent='▤';marker.setAttribute('aria-hidden','true');item.appendChild(marker);
      const lines=row.text.split('\n'),title=document.createElement('button');title.type='button';title.className='note-card-title';title.textContent=(row.pinned?'置顶 · ':'')+lines[0].replace(/^#{1,6}\s+/,'').slice(0,60);title.addEventListener('click',()=>openTaskEditor(row));item.appendChild(title);
      const preview=document.createElement('p');preview.className='note-card-preview';preview.textContent=lines.slice(1).join('\n').slice(0,180)||'点击打开笔记';item.appendChild(preview);
      item.addEventListener('click',event=>{if(!event.target.closest('button,details'))openTaskEditor(row);});
    }else if(!alarm){
      const label=document.createElement('label');label.className='todo-check';const checkbox=document.createElement('input');checkbox.type='checkbox';checkbox.checked=Boolean(row.done);checkbox.setAttribute('aria-label',(row.done?'恢复待办：':'标记完成：')+row.text);
      checkbox.addEventListener('change',()=>{const operation=checkbox.checked?'done':'undo';checkbox.checked=Boolean(row.done);if(nativeMode&&typeof Native.taskChange==='function')Native.taskChange(row.id,operation);else showToast('待办需要安卓安装版');});
      const text=document.createElement('span');text.textContent=row.text;label.append(checkbox,text);item.appendChild(label);
      const badge=document.createElement('span');badge.className='todo-kind';badge.textContent=row.due?(row.reminderMode==='silent'?'静音通知':'响铃提醒'):'未设提醒';item.classList.toggle('todo-overdue',!!row.due&&!row.done&&!row.delivered&&row.due<Date.now());item.appendChild(badge);
    }else{const text=document.createElement('p');text.textContent=row.text;item.appendChild(text);}
    const detail=document.createElement('small');detail.textContent=row.kind==='note'?(row.folder?row.folder+' · ':'')+new Date(row.updated||row.created||Date.now()).toLocaleDateString():row.done?(row.kind==='alarm'?'已取消':'已完成'):row.due?new Date(row.due).toLocaleString()+(row.delivered?' · 已提醒':' · 待提醒'):'待办 · 无定时提醒';item.appendChild(detail);
    if(row.kind==='note'){const tags=NoteTags.effective(row);if(tags.length)detail.textContent+=' · '+tags.slice(0,2).map(value=>'#'+value).join(' ');}
    const labels=document.createElement('div');labels.className='task-tags';for(const tag of NoteTags.effective(row)){const badge=document.createElement('span');badge.textContent=tag;labels.appendChild(badge);}item.appendChild(labels);
    const controls=document.createElement('div');controls.className='config-buttons';
    const actions=alarm?(!row.done&&!row.delivered?[['取消闹钟','done']]:[]):row.kind==='note'?[[row.pinned?'取消置顶':'置顶',row.pinned?'unpin':'pin']]:[];
    if(!alarm)actions.push([row.kind==='todo'?'编辑 / 提醒':'编辑','edit']);if(row.kind==='todo'&&!row.done&&row.delivered)actions.push(['10分钟后提醒','snooze']);actions.push(['删除','delete']);
    for(const [label,operation] of actions){
      const button=document.createElement('button');button.type='button';button.className='text-button';button.textContent=label;
      button.addEventListener('click',()=>{
        const menu=button.closest('details');if(menu)menu.open=false;
        if(operation==='edit'){openTaskEditor(row,true);return;}
        if(operation==='snooze'){if(nativeMode&&typeof Native.todoSnooze==='function')Native.todoSnooze(row.id);return;}
        if(operation==='delete'&&!confirm('删除这条内容？'))return;if(nativeMode&&typeof Native.taskChange==='function')Native.taskChange(row.id,operation);
      });controls.appendChild(button);
    }if(row.kind==='note'){const menu=document.createElement('details');menu.className='note-row-menu';const summary=document.createElement('summary');summary.textContent='⋯';summary.setAttribute('aria-label','更多操作：'+row.text.split('\n')[0].slice(0,80));menu.append(summary,controls);menu.addEventListener('toggle',()=>{if(menu.open)document.querySelectorAll('.note-row-menu[open]').forEach(other=>{if(other!==menu)other.open=false;});});item.appendChild(menu);}else item.appendChild(controls);return item;
  }
  for(const [root,entries,alarm] of [[$('tasks-list'),rows,false],[$('alarm-list'),alarmRows,true]]){root.classList.toggle('note-grid',!alarm&&type!=='todo');root.replaceChildren();if(!entries.length){const empty=document.createElement('p');empty.className='notes-empty';empty.textContent=!alarm&&(query||tag)?'没有找到匹配的内容。':!alarm&&window.noteFolderSelected?'本层没有笔记，可进入子文件夹，或在这里新建。':alarm?'添加一个闹钟，或长按说出提醒时间。':type==='note'?'还没有笔记，点右上角新建，记下第一个想法。':type==='all'?'还没有记录，点新建笔记或长按宠物设置提醒。':'还没有待办，点右上角添加。';root.appendChild(empty);}for(const row of entries)root.appendChild(entry(row,alarm));}
}
$('notes-search').addEventListener('input',()=>renderTasks());
for(const id of ['tasks-filter','tasks-type-filter','tasks-tag-filter','todo-due-filter'])$(id).addEventListener('change',()=>renderTasks());
function renderTodoReminder(){const todo=$('task-kind').value==='todo',enabled=todo&&$('todo-remind').checked;$('todo-remind-label').hidden=!todo;$('task-when-label').hidden=!enabled;$('todo-mode-label').hidden=!enabled;$('task-when').disabled=!enabled;$('task-when').required=enabled;}
$('todo-remind').addEventListener('change',renderTodoReminder);
$('task-kind').addEventListener('change',()=>{if($('task-kind').value==='note')$('task-when').value='';renderTodoReminder();});
$('tasks-form').addEventListener('submit',event=>{
  event.preventDefault();if($('task-kind').value==='note'&&window.commitNotebookNote&&nativeMode&&typeof Native.noteSave==='function'){if(window.commitNotebookNote())closeTaskEditor();return;}if(!nativeMode||typeof Native.taskAdd!=='function'){showToast('闹钟与笔记需要安卓安装版');return;}
  if($('task-kind').value==='todo'&&typeof Native.todoSave==='function'){Native.todoSave(taskEditing,$('task-text').value,$('task-tags').value,$('todo-remind').checked?$('task-when').value:'',$('todo-reminder-mode').value);return;}
  if(taskEditing){if(typeof Native.taskUpdate==='function')Native.taskUpdate(taskEditing,$('task-text').value,$('task-tags').value);return;}
  Native.taskAdd($('task-text').value,$('task-kind').value==='note'?'':$('task-when').value,$('task-kind').value,$('task-tags').value);
});
for(const id of ['tasks-permissions','clock-permissions','todo-permissions'])$(id).addEventListener('click',()=>{if(nativeMode&&typeof Native.taskPermissions==='function')Native.taskPermissions();else showToast('闹钟与笔记需要安卓安装版');});
window.taskAdded=()=>{if($('task-kind').value==='note')writeNoteDraft(taskEditing||'new','');closeTaskEditor();};
function closeTaskEditor(){if(window.flushNotebookNote&&!window.flushNotebookNote())return false;taskEditing='';$('task-text').value='';$('task-when').value='';$('task-tags').value='';$('task-kind').disabled=false;$('task-when').disabled=false;$('tasks-form').hidden=true;$('notes-list-view').hidden=false;$('new-note').hidden=false;if(window.notebookClosed)window.notebookClosed();refreshDraftHint();return true;}
function openTaskEditor(row,editing=false){
  taskEditing=row?row.id:'';const selectedKind=row?(row.kind||'todo'):$('tasks-type-filter').value,kind=selectedKind==='todo'?'todo':'note';
  $('tasks-form').classList.toggle('todo-editor',kind==='todo');$('task-kind').value=kind==='todo'?'todo':'note';$('task-text').value=row?row.text:'';$('task-tags').value=(row?.tags||[]).join('，');$('note-folder').value=row?.folder||'';$('task-when').value=row?.due?new Date(row.due-new Date(row.due).getTimezoneOffset()*60000).toISOString().slice(0,16):'';$('todo-remind').checked=!!row?.due;$('todo-reminder-mode').value=row?(row.reminderMode||'ring'):'silent';renderTodoReminder();$('task-text').rows=kind==='todo'?3:12;$('task-text').maxLength=kind==='todo'?200:20000;
  $('note-editor-heading').textContent=row?'编辑内容':kind==='todo'?'添加待办':'写一篇笔记';$('task-save').textContent=kind==='todo'?'保存待办':'保存笔记';$('task-text').placeholder=kind==='todo'?'写下要做的事…':'标题写在第一行，下面记录你的想法…';
  if(kind==='note'){const draft=readNoteDraft(taskEditing||'new');if(draft){$('task-text').value=draft.text;$('task-tags').value=draft.tags;$('note-folder').value=draft.folder||'';}$('note-autosave-status').textContent=draft?'已恢复自动保存的草稿':'编辑内容会自动保存为本机草稿';}else $('note-autosave-status').textContent='';$('note-discard-draft').hidden=kind!=='note';
  $('tasks-form').hidden=false;$('notes-list-view').hidden=true;$('new-note').hidden=true;$('tasks-form').dataset.baseline=JSON.stringify([$('task-text').value,$('task-tags').value,$('task-when').value,$('todo-remind').checked,$('todo-reminder-mode').value]);if(window.notebookOpened)window.notebookOpened(row,editing);if(!$('task-text').hidden&&(kind!=='note'||!row||editing))$('task-text').focus();
}

function readNoteDraft(id){try{const raw=nativeMode&&typeof Native.noteDraftRead==='function'?Native.noteDraftRead(id):localStorage.getItem('pet.noteDraft.'+id);const value=raw?JSON.parse(raw):null;return value&&typeof value.text==='string'&&typeof value.tags==='string'?value:null;}catch(error){return null;}}
function writeNoteDraft(id,raw){try{if(nativeMode&&typeof Native.noteDraftWrite==='function'){if(!Native.noteDraftWrite(id,raw))throw new Error('write');}else if(raw)localStorage.setItem('pet.noteDraft.'+id,raw);else localStorage.removeItem('pet.noteDraft.'+id);return true;}catch(error){$('note-autosave-status').textContent='草稿保存失败，请不要关闭编辑页，尝试点保存笔记';return false;}}
function refreshDraftHint(){const draft=readNoteDraft('new');$('note-draft-hint').textContent=draft?'有未完成的草稿，点“新建笔记”继续编辑。':'';}
function saveNoteDraft(){if($('tasks-form').hidden||$('task-kind').value!=='note'||window.notebookUnchanged?.())return true;const text=$('task-text').value,tags=$('task-tags').value,folder=$('note-folder').value;const ok=writeNoteDraft(taskEditing||'new',text||tags||taskEditing?JSON.stringify({text,tags,folder,baseUpdated:window.notebookBaseUpdated||0}):'');if(ok){$('note-autosave-status').textContent='草稿已自动保存到本机';if(window.scheduleNotebookSave)window.scheduleNotebookSave();}return ok;}
for(const id of ['task-text','task-tags','note-folder'])$(id).addEventListener('input',()=>{saveNoteDraft();if(id==='task-text'&&window.fitNoteDocument)window.fitNoteDocument();if(window.updateInlineTags)window.updateInlineTags();});
document.addEventListener('visibilitychange',()=>{if(document.hidden)saveNoteDraft();});
window.addEventListener('pagehide',saveNoteDraft);
$('note-discard-draft').addEventListener('click',()=>{if(confirm('丢弃自动保存的草稿？已保存的笔记不受影响。')&&writeNoteDraft(taskEditing||'new','')){if(window.cancelNotebookDraft)window.cancelNotebookDraft();closeTaskEditor();}});

$('new-note').addEventListener('click',()=>openTaskEditor());
$('task-edit-cancel').addEventListener('click',()=>{const draft=JSON.stringify([$('task-text').value,$('task-tags').value,$('task-when').value,$('todo-remind').checked,$('todo-reminder-mode').value]);if($('task-kind').value==='note'){if(!saveNoteDraft())return;closeTaskEditor();return;}if(draft!==$('tasks-form').dataset.baseline&&!confirm('放弃未保存的修改？'))return;closeTaskEditor();});
$('alarm-form').addEventListener('submit',event=>{event.preventDefault();if(nativeMode&&typeof Native.alarmAdd==='function')Native.alarmAdd($('alarm-time').value,$('alarm-text').value);else showToast('闹钟需要安卓安装版');});
window.alarmAdded=()=>{$('alarm-text').value='';};

document.querySelectorAll('[data-task-type]').forEach(button=>button.addEventListener('click',()=>{
  if(!$('tasks-form').hidden){const draft=JSON.stringify([$('task-text').value,$('task-tags').value,$('task-when').value,$('todo-remind').checked,$('todo-reminder-mode').value]);if($('task-kind').value==='note'){if(!saveNoteDraft())return;closeTaskEditor();}else{if(draft!==$('tasks-form').dataset.baseline&&!confirm('放弃未保存的修改？'))return;closeTaskEditor();}}
  if(button.dataset.taskType==='all')window.noteFolderSelected='';$('tasks-type-filter').value=button.dataset.taskType;$('task-kind').value=button.dataset.taskType==='todo'?'todo':'note';$('notes-state-filter').hidden=button.dataset.taskType!=='todo';$('tasks-filter').value=button.dataset.taskType==='todo'?'pending':'all';$('new-note').textContent=button.dataset.taskType==='todo'?'＋ 添加待办':'＋ 新建笔记';$('task-kind').dispatchEvent(new Event('change'));renderTasks();
}));

for(const id of ['widget-add'])$(id).addEventListener('click',()=>{if(nativeMode&&typeof Native.widgetPin==='function')Native.widgetPin();else showToast('安卓安装版可添加桌面小部件');});
for(const id of ['widget-check'])$(id).addEventListener('click',()=>{if(nativeMode&&typeof Native.widgetCheck==='function')Native.widgetCheck();else showToast('请使用最新版安卓安装包检测小部件');});

// Reveal hidden configuration fields before browser validation focuses them.
document.addEventListener('invalid',event=>{for(let parent=event.target.parentElement;parent;parent=parent.parentElement)if(parent.tagName==='DETAILS')parent.open=true;},true);

$('todo-quick-add').addEventListener('submit',event=>{event.preventDefault();const text=$('todo-quick-text').value.trim();if(!text)return;if(nativeMode&&typeof Native.todoSave==='function')Native.todoSave('',text,'','','silent');else showToast('请在新版安卓安装版添加待办');});
window.todoSaved=text=>{if($('todo-quick-text').value.trim()===text.trim())$('todo-quick-text').value='';if(!$('tasks-form').hidden&&$('task-kind').value==='todo')closeTaskEditor();};
window.openTodos=id=>{tab('notes');document.querySelector('[data-task-type="todo"]').click();$('tasks-filter').value='all';$('todo-due-filter').value='all';$('notes-search').value='';$('tasks-tag-filter').value='';renderTasks();if(id){const row=document.querySelector('[data-task-id="'+CSS.escape(id)+'"]');if(row){row.classList.add('todo-highlight');row.scrollIntoView({block:'center'});}}};

document.getElementById('wallpaper-apply-btn')?.addEventListener('click',()=>{if(nativeMode&&typeof Native.openWallpaperPicker==='function')Native.openWallpaperPicker();else showToast('请在安卓安装版中设置动态壁纸');});
document.getElementById('wallpaper-bg-pick-btn')?.addEventListener('click',()=>{if(nativeMode&&typeof Native.pickWallpaperBg==='function')Native.pickWallpaperBg();else showToast('请在安卓安装版中选择背景图片');});
document.getElementById('wallpaper-bg-clear-btn')?.addEventListener('click',()=>{if(nativeMode&&typeof Native.clearWallpaperBg==='function')Native.clearWallpaperBg();});

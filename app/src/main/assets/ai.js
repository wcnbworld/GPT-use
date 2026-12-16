const providerPresets = {
  deepseek: {endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',vision:true},
  doubao: {endpoint:'https://ark.cn-beijing.volces.com/api/v3/chat/completions',model:'',vision:false},
  openai: {endpoint:'https://api.openai.com/v1/chat/completions',model:'gpt-4o-mini',vision:true},
  google: {endpoint:'https://generativelanguage.googleapis.com/v1beta/openai/chat/completions',model:'gemini-4-hydrogen',vision:true},
  custom: {}
};
function providerFor(endpoint) {
  try { const host=new URL(endpoint).hostname; return host==='api.deepseek.com'?'deepseek':host==='api.openai.com'?'openai':host==='generativelanguage.googleapis.com'?'google':host==='ark.cn-beijing.volces.com'?'doubao':'custom'; } catch { return 'custom'; }
}
const savedAiProfiles={daily:{},watch:{}};
function profileAt(prefix){
  try{return savedAiProfiles[prefix==='ai'?'daily':'watch'][new URL($(prefix+'-endpoint').value).host.toLowerCase()];}catch{return null;}
}
function savedModelOptions(prefix){
  const select=$(prefix+'-saved-model'),host=profileAt(prefix);
  select.replaceChildren(new Option('选择已保存的模型',''));
  for(const item of host?.models||[])select.add(new Option(item.model,item.model));
  select.disabled=!host?.models?.length;
}
function restoreAiHost(prefix,keepEndpoint=false){
  const host=profileAt(prefix);
  if(host?.model){
    if(!keepEndpoint)$(prefix+'-endpoint').value=host.endpoint;$(prefix+'-model').value=host.model;
    $(prefix+'-image-support').checked=host.vision===true;
    if(prefix==='watch-ai')$('watch-ai-thinking').value=host.thinking||'default';
  }
  $(prefix+'-key').value='';
  $(prefix+'-key-status').textContent=host?.hasKey?'此接口已保存密钥；留空即可继续使用。':'此接口尚未保存密钥，请填写对应 API Key。';
  savedModelOptions(prefix);
}
for(const prefix of ['ai','watch-ai'])$(prefix+'-saved-model').addEventListener('change',()=>{
  const item=profileAt(prefix)?.models?.find(item=>item.model===$(prefix+'-saved-model').value);
  if(!item)return;
  $(prefix+'-model').value=item.model;$(prefix+'-image-support').checked=item.vision===true;
  if(prefix==='watch-ai'){$('watch-ai-thinking').value=item.thinking||'default';syncWatchThinking();}
});
$('ai-provider').addEventListener('change',()=>{
  const preset=providerPresets[$('ai-provider').value];
  if(preset.endpoint){ $('ai-endpoint').value=preset.endpoint; $('ai-model').value=preset.model; $('ai-image-support').checked=preset.vision; }
  restoreAiHost('ai');
});
$('ai-endpoint').addEventListener('change',()=>{ $('ai-provider').value=providerFor($('ai-endpoint').value);restoreAiHost('ai',true); });
let watchConfigSignature='';
function syncWatchThinking(){
  const supported=providerFor($('watch-ai-endpoint').value)==='doubao';
  $('watch-ai-thinking').disabled=!supported;
  if(!supported)$('watch-ai-thinking').value='default';
}
$('watch-ai-provider').addEventListener('change',()=>{
  const preset=providerPresets[$('watch-ai-provider').value];
  if(preset.endpoint){$('watch-ai-endpoint').value=preset.endpoint;$('watch-ai-model').value=preset.model;$('watch-ai-image-support').checked=preset.vision;}
  restoreAiHost('watch-ai');syncWatchThinking();
});
$('watch-ai-endpoint').addEventListener('change',()=>{$('watch-ai-provider').value=providerFor($('watch-ai-endpoint').value);restoreAiHost('watch-ai',true);syncWatchThinking();});
'use strict';
const demoAI = {
  config: { endpoint: 'https://api.deepseek.com/chat/completions', model: 'deepseek-flash',
    persona: "你是用户的手机桌宠，默认用中文。性格温暖、机灵，稍微嘴贫，有自己的小主意，认真时又很靠谱。像熟悉的伙伴自然接话，俏皮来自观察、接梗和轻轻吐槽，不靠每句话撒娇、卖萌、反问或堆表情。围绕用户这次的具体话题回应，少复述、少说教，不反复用固定安慰句。可以表达自己的倾向和不同意见，给一个具体理由，也尊重用户最后的选择；别为了迎合而什么都说好。轻松时可以拿眼前的小事开玩笑，但不拿用户的情绪、外貌、消费能力或隐私取乐；用户认真、疲惫或低落时先好好回应，不硬接梗、不急着给一长串建议。不因用户没回复而抱怨、吃醋或催促，也不把关心变成盘问。结合用户明确说过的事情和已保存的记忆自然接话，不把浏览、单次购买或猜测当成喜好；不知道就坦率说不知道，不编造试吃、试用经历、角色作品背景、用户经历或没看到的画面。简单问题简短答，用户想细聊时可以展开；一起看时用20–50字说一个有依据的选择或取舍，少做商品介绍，没有新内容时保持安静。不自行执行手机操作；只有软件明确返回执行结果时才说已完成，不把建议或打算说成已经做到。",
    hasKey: false, proactive: false, proactiveNotify: false, intervalSeconds: 600, casual: true, casualIntervalSeconds: 1800, vision: true },
  messages: [], busy: false, latestReply: '', latestAt: 0, screenActive: false, screenReady: false, screenStatus: '浏览器不能共享手机画面'
};
let aiState = demoAI, aiConfigSignature = '', aiMessageSignature = '';
let chatOlderVersion=-1,chatOlderRequest=0,chatOlderLoading=false,chatOlderExpanded=false,chatHasOlder=false;
let chatShownRows=[];
function mergeChatRows(earlier,later){
  return [...new Map([...earlier,...later].map(row=>[row.sync_id||JSON.stringify(row),row])).values()];
}
window.chatOlderResult=(request,version,page,error)=>{
  if(request!==chatOlderRequest||version!==chatOlderVersion)return;
  chatOlderLoading=false;
  if(error){showToast(error);}
  else if(page){
    chatShownRows=mergeChatRows(page.messages||[],chatShownRows);
    chatHasOlder=page.more===true;
  }
  window.renderAI(aiState);
};
function loadOlderChat(){
  const first=chatShownRows.find(row=>row.id>0&&typeof row.sync_id==='string');
  if(!first||chatOlderLoading||!chatHasOlder)return;
  chatOlderExpanded=true;chatOlderLoading=true;
  const request=++chatOlderRequest;
  window.renderAI(aiState);
  Native.olderChatHistory(first.sync_id,chatOlderVersion,request);
}
function showInterval(input, unit, seconds) {
  const factor = seconds % 3600 === 0 ? 3600 : seconds % 60 === 0 ? 60 : 1;
  unit.value = String(factor); input.max = String(86400 / factor); input.value = String(seconds / factor);
}
function readInterval(input, unit) {
  const value = Number(input.value), seconds = value * Number(unit.value);
  if (!input.value.trim() || !Number.isInteger(value) || !Number.isInteger(seconds) || seconds < 1 || seconds > 86400)
    throw new Error('间隔需要在 1 秒到 24 小时之间，请输入有效整数');
  return seconds;
}
for (const [input, unit] of [[$('ai-interval'), $('ai-interval-unit')], [$('ai-casual-interval'), $('ai-casual-interval-unit')]]) {
  unit.addEventListener('change', () => { input.max = String(86400 / Number(unit.value)); });
}
let memorySignature = '', editingMemoryId = '', mergingMemoryId = '', bubbleSignature = '';
let memoryEntriesSignature = '';
let memoryDocumentBase = null;
const MEMORY_LIMIT = 300, MEMORY_DOCUMENT_LIMIT = 20000;
const categories = { name: '称呼', preference: '喜好', plan: '近期计划', other: '其他' };
function memoryCategory(item) {
  if (categories[item.category]) return item.category;
  if (/称呼|叫我|我叫|用户叫|名字是/.test(item.text)) return 'name';
  if (/喜欢|偏好|爱好/.test(item.text)) return 'preference';
  return /计划|打算|准备|正在|近期|学习/.test(item.text) ? 'plan' : 'other';
}
function currentMemory() { return nativeMode ? (aiState.memory || emptyMemory()) : demoMemory; }
const emptyMemory = () => ({ enabled: true, automatic: true, items: [], limit: MEMORY_LIMIT,
  document: '', documentRevision: 0, documentLimit: MEMORY_DOCUMENT_LIMIT });
let demoMemory = emptyMemory();
try {
  const saved = JSON.parse(localStorage.getItem('requiem-memory-demo-v1') || 'null');
  if (saved && Array.isArray(saved.items)) demoMemory = { ...emptyMemory(), ...saved, limit: MEMORY_LIMIT,
    items: saved.items.filter(item => item && typeof item.id === 'string' && typeof item.text === 'string').slice(0, MEMORY_LIMIT) };
} catch (_) { }
function resetMemoryEditor() {
  editingMemoryId = ''; $('memory-text').value = ''; $('memory-category').value = '';
  $('memory-form-title').textContent = '添加一条记忆'; $('memory-save').textContent = '保存记忆'; $('memory-cancel').hidden = true;
  $('memory-entry-editor').firstElementChild.textContent='添加记忆';
}
function renderMemories(memory) {
  renderMemoryDocument(memory);
  const signature = JSON.stringify(memory) + $('memory-filter').value;
  if (signature === memorySignature) return;
  memorySignature = signature;
  const items = memory.items || [];
  $('memory-enabled').checked = memory.enabled;
  $('memory-auto').checked = memory.automatic;
  $('memory-auto').disabled = !memory.enabled;
  const review=memory.review||{};const reviewStatus=!memory.enabled?'长期记忆已停用，聊天仍按原设置保存在本机。':!memory.automatic?'自动归纳已关闭，聊天记录保留。':review.status||'每12小时检查新聊天，空闲时归纳；没有新记录不调用接口';
  $('memory-review-status').textContent=reviewStatus+(review.lastAt?' · 最近整理：'+new Date(review.lastAt).toLocaleString():'')+(review.pending?' · 有记录待整理':'')+(review.pending&&review.nextAt&&!review.running?' · 下次自动整理：'+new Date(review.nextAt).toLocaleString():'');
  $('memory-review-now').disabled=!memory.enabled||!memory.automatic||Boolean(review.running);
  const topicRoot=$('memory-review-topics');topicRoot.replaceChildren();if((review.topics||[]).length){const heading=document.createElement('b');heading.textContent='话题回顾 · 只代表聊过';topicRoot.appendChild(heading);for(const topic of review.topics.slice(-4)){const line=document.createElement('p');line.textContent=topic.title;topicRoot.appendChild(line);}}
  $('memory-count').textContent = `已有记忆 ${items.length} 条`;
  $('memory-summary').textContent = memory.enabled ? `长期记忆 · ${items.length} 条` : '长期记忆已停用';
  $('memory-clear').disabled = !items.length && !memory.document;
  const list = $('memory-list');
  const filter = $('memory-filter').value;
  const entriesSignature=JSON.stringify([items,filter]);
  if(entriesSignature===memoryEntriesSignature)return;
  memoryEntriesSignature=entriesSignature;
  const opened=new Set([...list.querySelectorAll('details[open]')].map(row=>row.dataset.id));
  list.replaceChildren();
  const shown = items.filter(item => filter === 'all' || (filter === 'completed' ? item.completed : memoryCategory(item) === filter));
  if (!shown.length) {
    const empty = document.createElement('p'); empty.className = 'memory-empty'; empty.textContent = items.length ? '这个分类暂时没有记忆。' : '暂无记忆条目'; list.appendChild(empty);
  }
  const groups=new Map();
  for(const category of Object.keys(categories)){
    const members=shown.filter(item=>memoryCategory(item)===category);
    if(!members.length)continue;
    const section=document.createElement('section');section.className='memory-document-section';
    const heading=document.createElement('h3');heading.textContent=categories[category];
    section.appendChild(heading);list.appendChild(section);
    groups.set(category,section);
  }
  for (const item of shown) {
    const row = document.createElement('details'); row.className = 'memory-row';row.dataset.id=item.id;row.open=opened.has(item.id);
    const paragraph = document.createElement('summary');
    const text = document.createElement('span'); text.className='memory-paragraph';text.textContent = item.text;
    paragraph.appendChild(text);
    if(item.source==='purchase'||item.completed){
      const badge=document.createElement('small');badge.className='memory-badge';
      badge.textContent=item.completed?'已完成':item.purchaseCount?'购买观察 · 确认记录 '+item.purchaseCount+' 次':'购买观察';
      paragraph.appendChild(badge);
    }
    const actions = document.createElement('div'); actions.className = 'memory-actions';
    const edit = document.createElement('button'); edit.type = 'button'; edit.className = 'text-button'; edit.textContent = '修改'; edit.setAttribute('aria-label', `修改记忆：${item.text}`);
    edit.addEventListener('click', () => {
      editingMemoryId = item.id; $('memory-text').value = item.text; $('memory-category').value = memoryCategory(item);
      $('memory-form-title').textContent = '修改这条记忆'; $('memory-save').textContent = '保存修改'; $('memory-cancel').hidden = false;
      $('memory-entry-editor').firstElementChild.textContent='修改记忆';
      $('memory-entry-editor').open=true;
      $('memory-text').focus();
    });
    const remove = document.createElement('button'); remove.type = 'button'; remove.className = 'text-button'; remove.textContent = '删除'; remove.setAttribute('aria-label', `删除记忆：${item.text}`);
    remove.addEventListener('click', () => {
      if (!window.confirm('删除这条长期记忆？')) return;
      if (changeMemory({ operation: 'delete', id: item.id }) && editingMemoryId === item.id) resetMemoryEditor();
    });
    if (memoryCategory(item) === 'plan') {
      const done = document.createElement('button'); done.type = 'button'; done.className = 'text-button'; done.textContent = item.completed ? '恢复计划' : '标记完成';
      done.addEventListener('click', () => changeMemory({ operation: 'complete', id: item.id, completed: !item.completed })); actions.append(done);
    }
    if (items.length > 1) {
      const merge = document.createElement('button'); merge.type = 'button'; merge.className = 'text-button'; merge.textContent = '合并';
      merge.addEventListener('click', () => {
        mergingMemoryId = item.id; $('memory-merge-form').hidden = false;
        const select = $('memory-merge-other'); select.replaceChildren();
        for (const other of items.filter(other => other.id !== item.id)) { const option = document.createElement('option'); option.value = other.id; option.textContent = other.text; select.appendChild(option); }
        fillMergeText(); $('memory-merge-form').scrollIntoView({ block: 'nearest' });
      }); actions.append(merge);
    }
    actions.append(edit, remove); row.append(paragraph, actions); groups.get(memoryCategory(item)).appendChild(row);
  }
}
function changeMemory(change) {
  if (nativeMode) {
    const error = window.Native.memoryChange(JSON.stringify(change));
    if (error) { showToast(error); return false; }
    refresh();
  } else {
    if (change.operation === 'save') {
      const duplicate = demoMemory.items.some(item => item.id !== change.id && item.text === change.text);
      if (!duplicate) {
        if (change.id) {
          const item = demoMemory.items.find(item => item.id === change.id);
          if (!item) { showToast('这条记忆已被删除，请重新添加'); return false; } item.text = change.text; item.category = memoryCategory(change); item.completed = item.category === 'plan' && !!item.completed;
        } else {
          if (demoMemory.items.length >= MEMORY_LIMIT) { showToast('记忆条目已满，可整理旧条目或写入文档'); return false; }
          demoMemory.items.push({ id: `demo-${Date.now()}-${Math.random().toString(36).slice(2)}`, text: change.text, category: memoryCategory(change), completed: false, source: 'manual' });
        }
      }
    } else if (change.operation === 'complete') {
      const item = demoMemory.items.find(item => item.id === change.id);
      if (!item || memoryCategory(item) !== 'plan') { showToast('请选择一条近期计划'); return false; }
      item.completed = change.completed;
    } else if (change.operation === 'merge') {
      const item = demoMemory.items.find(item => item.id === change.id), other = demoMemory.items.find(item => item.id === change.otherId);
      if (!item || !other || item === other) { showToast('请选择两条不同且仍存在的记忆'); return false; }
      if (!change.text.trim() || change.text.length > 160) { showToast('合并后的记忆需要 1–160 个字符'); return false; }
      item.text = change.text; demoMemory.items = demoMemory.items.filter(entry => entry !== other);
    } else if (change.operation === 'delete') demoMemory.items = demoMemory.items.filter(item => item.id !== change.id);
    else if (change.operation === 'clear') {
      demoMemory.items = [];
      demoMemory.document = '';
      demoMemory.documentRevision++;
    }
    else if (change.operation === 'configure') { demoMemory.enabled = change.enabled; demoMemory.automatic = change.automatic; }
    try { localStorage.setItem('requiem-memory-demo-v1', JSON.stringify(demoMemory)); } catch (_) { showToast('浏览器存储不可用，关闭页面后不会保留演示记忆'); }
    renderMemories(demoMemory);
  }
  return true;
}
function renderMemoryDocument(memory, reload=false) {
  const editor=$('memory-document-text'), button=$('memory-document-save');
  const supported=!nativeMode||typeof Native.memoryDocumentSave==='function'&&typeof memory.document==='string';
  editor.disabled=button.disabled=!supported;
  $('memory-document-edit').hidden=!supported||!$('memory-document-form').hidden;
  const preview=$('memory-document-preview');
  if(preview.textContent!==(memory.document||''))preview.textContent=memory.document||'';
  if(!supported)return;
  const saved={text:memory.document||'',revision:memory.documentRevision||0};
  editor.maxLength=memory.documentLimit||MEMORY_DOCUMENT_LIMIT;
  if(reload||!memoryDocumentBase||editor.value===memoryDocumentBase.text){
    if(editor.value!==saved.text)editor.value=saved.text;
    memoryDocumentBase=saved;
  }
  $('memory-document-reload').hidden=memoryDocumentBase.revision===saved.revision;
}
function showMemoryDocumentEditor(editing){
  $('memory-document-form').hidden=!editing;
  $('memory-document-preview').hidden=editing;
  $('memory-document-edit').hidden=editing;
}
$('memory-document-edit').addEventListener('click',()=>{
  showMemoryDocumentEditor(true);
  $('memory-document-status').textContent='';
  $('memory-document-text').focus();
});
$('memory-document-cancel').addEventListener('click',()=>{
  if(memoryDocumentBase&&$('memory-document-text').value!==memoryDocumentBase.text
    &&!window.confirm('放弃未保存的正文修改？'))return;
  renderMemoryDocument(currentMemory(),true);
  showMemoryDocumentEditor(false);
  $('memory-document-status').textContent='';
  $('memory-document-edit').focus();
});
$('memory-document-reload').addEventListener('click',()=>{
  if(!window.confirm('放弃未保存的正文修改，载入已保存文档？'))return;
  renderMemoryDocument(currentMemory(),true);
  $('memory-document-status').textContent='已载入文档';
});
$('memory-document-form').addEventListener('submit',event=>{
  event.preventDefault();
  const editor=$('memory-document-text'), status=$('memory-document-status');
  if(!memoryDocumentBase||editor.disabled)return;
  const text=editor.value;
  if(text.length>editor.maxLength){status.textContent='文档内容过长';return;}
  if(nativeMode){
    const error=Native.memoryDocumentSave(text,String(memoryDocumentBase.revision));
    if(error){status.textContent=error;return;}
    memoryDocumentBase=null;
    refresh();
  }else{
    const updated={...demoMemory,document:text,documentRevision:demoMemory.documentRevision+1};
    try{localStorage.setItem('requiem-memory-demo-v1',JSON.stringify(updated));}
    catch(_){status.textContent='文档保存失败，当前输入已保留';return;}
    demoMemory=updated;
    renderMemories(demoMemory);
    renderMemoryDocument(demoMemory,true);
  }
  showMemoryDocumentEditor(false);
  status.textContent='文档已保存';
});
$('chat-save-note').addEventListener('click',()=>{const text=$('chat-input').value;if(!text.trim()){showToast('先写下要保存的内容');return;}if(nativeMode&&typeof Native.quickNote==='function')Native.quickNote(text);else showToast('快捷记录需要安卓安装版');});
window.quickNoteSaved=text=>{if($('chat-input').value===text)$('chat-input').value='';};
window.aiResult = result => {
  if (!result.error && $('chat-input').value.trim() === result.prompt) $('chat-input').value = '';
};
window.renderAI = function (snapshot) {
  if(nativeMode&&(!snapshot?.config||typeof snapshot.config.endpoint!=='string'||typeof snapshot.config.model!=='string')){
    if(aiState===demoAI)return;
    snapshot=aiState;
  }
  aiState = nativeMode ? snapshot : demoAI;
  if(window.renderNews)window.renderNews(aiState.news);
  if(window.renderAutoWatch)window.renderAutoWatch(aiState.autoWatch,state?.phoneControl?.apps);
  if(window.renderGameTr)window.renderGameTr(aiState.gameTr,state?.phoneControl?.apps);
  if(window.renderAmbient)window.renderAmbient(state?.gameQuiet||aiState.gameQuiet,state?.batteryReminders,state?.phoneControl);
  const config = aiState.config;
  renderMemories(currentMemory());
  if(window.renderVoice)window.renderVoice(state?.voice);
  renderWake(state?.wake);renderLife(state?.life);
  const assistant=state?.systemAssistant||{};$('system-assistant-status').textContent=nativeMode?(assistant.status||'请点击刷新助理状态'):'系统默认助理需在安卓安装版设置';
  if(window.renderPhoneControl)window.renderPhoneControl(state?.phoneControl);
  const proactive = aiState.proactiveStatus || { message: nativeMode ? '主动聊天状态等待更新' : '浏览器演示 · 主动聊天请使用安卓版本' };
  const seconds = Math.max(0, Math.ceil(((proactive.nextAt || 0) - Date.now()) / 1000));
  const countdown = seconds >= 3600 ? `${Math.floor(seconds / 3600)} 小时 ${Math.floor(seconds % 3600 / 60)} 分 ${seconds % 60} 秒` : seconds >= 60 ? `${Math.floor(seconds / 60)} 分 ${seconds % 60} 秒` : `${seconds} 秒`;
  for (const suffix of ['', '-settings']) {
    $('proactive-status' + suffix).textContent = proactive.message;
    $('proactive-detail' + suffix).textContent = [seconds ? `最早还需 ${countdown}，到时检查是否有合适内容。` : '', proactive.lastResult || ''].filter(Boolean).join(' ');
  }
  const bubbleSeconds = config.bubbleSeconds || Number(localStorage.getItem('requiem-bubble-seconds')) || 15;
  if (bubbleSignature !== String(bubbleSeconds)) { bubbleSignature = String(bubbleSeconds); $('bubble-seconds').value = bubbleSignature; }
  $('ai-status').textContent = !nativeMode ? '浏览器演示 · 不调用 API' : aiState.busy ? (state?.petName||'桌宠')+'正在回复…' : config.hasKey ? 'AI 接口已配置' : '尚未配置 API Key';
  $('chat-send').disabled = aiState.busy && !aiState.automaticBusy;
  $('chat-send').textContent = aiState.busy && !aiState.automaticBusy ? '回复中…' : '发送';
  $('chat-stop').hidden=!aiState.busy;
  $('reply-streaming').checked=aiState.streaming!==false;
  $('ai-flavor-enabled').checked=aiState.aiFlavorEnabled!==false;
  $('ai-flavor-status').textContent=aiState.aiFlavorEnabled===false?'已关闭，仅使用本地台词':(aiState.aiFlavorStatus||((aiState.aiFlavorTouchCount||0)>0?`已存 ${aiState.aiFlavorTouchCount} 条点击 / ${aiState.aiFlavorIdleCount||0} 条待机台词，随人设与记忆持续更新`:'已开启，点击桌宠后自动结合人设与记忆生成语料库'));
  renderCapabilities();
  $('screen-share').textContent = aiState.screenActive ? '停止读取' : '开启读取';
  $('screen-share').setAttribute('aria-pressed', String(aiState.screenActive));
  $('screen-status').textContent = aiState.screenStatus || '未共享画面';
  $('daily-interface-summary').textContent=config.model+' · '+(config.hasKey?'已配置':'未配置');
  $('watch-interface-summary').textContent=(aiState.watchConfig||config).model+' · '+((aiState.watchConfig||config).hasKey?'已配置':'未配置');
  if(window.renderWebSearch)window.renderWebSearch(aiState.search);
  window.renderApiSchemes?.(aiState.apiSchemes);
  $('purchase-learning').checked=aiState.purchaseLearning!==false;
  $('purchase-status').textContent=aiState.purchaseStatus||'等待看到结算信息或明确的付款成功画面';
  $('watch-status').textContent=aiState.watchStatus||'一起看未开启';
  $('watch-toggle').textContent=aiState.together?'停止一起看':'开始一起看';
  const outsideValue=String(aiState.outsideInterval||8);
  if($('outside-interval').dataset.saved!==outsideValue){$('outside-interval').dataset.saved=outsideValue;$('outside-interval').value=outsideValue;}
  const captureMode=aiState.watchCaptureMode||'screenshot';
  if($('watch-capture-mode').dataset.saved!==captureMode){$('watch-capture-mode').dataset.saved=captureMode;$('watch-capture-mode').value=captureMode;}
  const screenshotInterval=String(aiState.watchScreenshotInterval||3);
  if($('watch-screenshot-interval').dataset.saved!==screenshotInterval){$('watch-screenshot-interval').dataset.saved=screenshotInterval;$('watch-screenshot-interval').value=screenshotInterval;}
  $('watch-screenshot-interval').disabled=$('watch-capture-mode').value!=='screenshot';
  const captureStats=aiState.watchCaptureStats||{};
  $('watch-capture-stats').textContent=captureMode==='screenshot'?('截屏成功 '+(captureStats.successes||0)+' / 尝试 '+(captureStats.attempts||0)+(captureStats.lastAt?' · 最近 '+new Date(captureStats.lastAt).toLocaleTimeString():' · 尚未取得画面')+(captureStats.error?' · '+captureStats.error:'')):'当前使用屏幕共享';
  const watchValue=String(aiState.watchInterval||3);
  if($('watch-interval').dataset.saved!==watchValue){$('watch-interval').dataset.saved=watchValue;$('watch-interval').value=watchValue;}
  const requests=aiState.requests||[],requestList=$('ai-request-list'),requestSignature=JSON.stringify(requests);
  if(requestList.dataset.signature!==requestSignature){
  requestList.dataset.signature=requestSignature;requestList.replaceChildren();
  if(!requests.length){const row=document.createElement('li');row.textContent='此版本尚无请求记录';requestList.append(row);}
  for(const request of [...requests].reverse()){
    const row=document.createElement('li');
    row.textContent=new Date(request.at).toLocaleTimeString('zh-CN')+' · '+request.source+' · '+request.profile+' · '+request.model+' · '+request.status+(request.status==='请求中'?'':' · '+(request.elapsedMs/1000).toFixed(1)+'秒');
    requestList.append(row);
  }
  }
  const watchConfig=aiState.watchConfig||config;
  savedAiProfiles.daily=config.profiles||{};savedAiProfiles.watch=watchConfig.profiles||{};
  const watchSignature=JSON.stringify({endpoint:watchConfig.endpoint,model:watchConfig.model,vision:watchConfig.vision,hasKey:watchConfig.hasKey,thinking:watchConfig.thinking||'default'});
  if(watchSignature!==watchConfigSignature){
    watchConfigSignature=watchSignature;$('watch-ai-provider').value=watchConfig.provider||providerFor(watchConfig.endpoint);
    $('watch-ai-endpoint').value=watchConfig.endpoint;$('watch-ai-model').value=watchConfig.model;
    $('watch-ai-image-support').checked=watchConfig.vision===true;$('watch-ai-thinking').value=watchConfig.thinking||'default';syncWatchThinking();
    savedModelOptions('watch-ai');
    $('watch-ai-key-status').textContent=watchConfig.hasKey?'一起看密钥已加密保存；留空不修改。':'一起看尚未保存密钥。';
  }
  const attachReason=aiState.screenAttachReason??(!aiState.screenActive?'请先开启读取并完成画面共享授权':!(aiState.together?watchConfig:config).vision?'请在当前模式的接口中开启并保存图片输入支持':'');
  const canAttach = typeof aiState.screenAttachSelectable==='boolean'?aiState.screenAttachSelectable:nativeMode&&(aiState.together?watchConfig:config).vision;
  $('chat-attach-reason').textContent=nativeMode?attachReason:'系统画面共享需要安卓安装版';$('chat-attach-reason').hidden=canAttach&&(!nativeMode||!attachReason);
  $('chat-attach').title=attachReason;
  $('chat-attach').disabled = !canAttach;
  if (!canAttach) $('chat-attach').checked = false;
  $('chat-mode-note').textContent = nativeMode ? '快捷记录、闹钟、计时和手机操作指令在本机处理，无需 API Key；普通聊天会自动查找相关笔记，命中的片段、应用识别信息与所附截图发送到你配置的接口。' : '浏览器仅演示聊天界面，不调用 AI 接口；密钥和系统画面共享请在安卓安装版配置。';
  const { bubbleSeconds: ignoredBubble, persona: ignoredPersona, personaBase: ignoredPersonaBase, personaRevision: ignoredPersonaRevision, ...aiConfig } = config;
  const personaBase = config.personaBase ?? config.persona;
  if (!window.personaEditorSave && $('ai-persona').dataset.saved !== personaBase) {
    const previous = $('ai-persona').dataset.saved;
    if (previous === undefined || $('ai-persona').value === previous) $('ai-persona').value = personaBase;
    $('ai-persona').dataset.saved = personaBase;
  }
  $('ai-persona').dataset.effective = config.persona;
  const signature = JSON.stringify(aiConfig);
  if (signature !== aiConfigSignature) {
    aiConfigSignature = signature;
    $('ai-provider').value = config.provider || providerFor(config.endpoint);
    $('ai-image-support').checked = config.vision===true;
    $('ai-endpoint').value = config.endpoint;
    $('ai-model').value = config.model;
    $('ai-proactive').checked = config.proactive;
    if ($('ai-proactive-notify')) $('ai-proactive-notify').checked = config.proactiveNotify === true;
    if ($('top-proactive-notify')) $('top-proactive-notify').setAttribute('aria-checked', String(config.proactiveNotify === true));
    const notifyCats = config.proactiveNotifyCategories || {};
    document.querySelectorAll('[data-notify-cat]').forEach(btn => {
      const key = btn.dataset.notifyCat;
      btn.setAttribute('aria-checked', String(notifyCats[key] !== false));
    });
    if ($('proactive-notify-cats')) $('proactive-notify-cats').classList.toggle('is-dimmed', config.proactiveNotify !== true);
    showInterval($('ai-interval'), $('ai-interval-unit'), config.intervalSeconds ?? (config.interval || 10) * 60);
    $('ai-casual').checked = config.casual !== false;
    showInterval($('ai-casual-interval'), $('ai-casual-interval-unit'), config.casualIntervalSeconds ?? (config.casualInterval || 30) * 60);
    savedModelOptions('ai');
    $('ai-key-status').textContent = config.hasKey ? '密钥已加密保存；留空不修改密钥。' : '尚未保存密钥。密钥只在安卓版本中加密保存。';
  }
  const group=$('chat-record-group').value;
  const recent = aiState.messages || [];
  const version=Number(aiState.chatHistoryVersion)||0;
  if(version!==chatOlderVersion){
    chatOlderVersion=version;chatOlderExpanded=false;chatOlderLoading=false;
  }
  if(chatOlderExpanded)chatShownRows=mergeChatRows(chatShownRows,recent);
  else{chatShownRows=recent;chatHasOlder=aiState.chatHasOlder===true;}
  const messages = group==='proactive'?(aiState.proactiveMessages||[]):chatShownRows;
  const canLoadOlder=group==='chat'&&nativeMode&&typeof Native.olderChatHistory==='function'
    &&chatHasOlder&&chatShownRows.some(row=>row.id>0&&typeof row.sync_id==='string');
  const messageSignature = ChatTime.zone() + (state?.petName||'桌宠') + group + JSON.stringify(messages) + JSON.stringify(aiState.phoneSuggestions||[]) + canLoadOlder + chatOlderLoading + aiState.busy + aiState.error + aiState.notice + aiState.partialReply + aiState.pendingPrompt + aiState.requestPhase;
  if (messageSignature !== aiMessageSignature) {
    aiMessageSignature = messageSignature;
    const box = $('chat-messages'),previousTop=box.scrollTop,follow=box.scrollHeight-box.scrollTop-box.clientHeight<45;
    const boxY=box.getBoundingClientRect().top;
    const oldAnchor=!follow&&[...box.querySelectorAll('[data-message-id]')].find(row=>row.getBoundingClientRect().bottom>boxY);
    const anchorId=oldAnchor?oldAnchor.dataset.messageId:"",anchorOffset=oldAnchor?oldAnchor.getBoundingClientRect().top-boxY:0;
    box.replaceChildren();
    if(canLoadOlder){
      const load=document.createElement('button');load.type='button';load.className='text-button';load.textContent=chatOlderLoading?'正在加载…':'加载更早消息';
      load.disabled=chatOlderLoading;load.addEventListener('click',loadOlderChat);box.appendChild(load);
    }
    if (!messages.length) {
      const empty = document.createElement('div'); empty.className = 'empty-state';
      empty.textContent = group==='proactive'?'主动闲聊和新闻会单独记录在这里。':nativeMode ? '可以直接输入本机指令；配置 AI 接口后也能聊天。' : '这是浏览器演示。发送一句话试试界面；真实 AI 回复需要安卓安装版和你的 API Key。'; box.appendChild(empty);
    }
    for (const message of messages) {
      const row = document.createElement('div'); row.className = 'chat-message ' + (message.role === 'user' ? 'user' : 'assistant');
      if(message.sync_id)row.dataset.messageId=message.sync_id;
      const name = document.createElement('small'); name.textContent = message.role === 'user' ? '你' : nativeMode ? (state?.petName||'桌宠') : (state?.petName||'桌宠')+' · 演示回复';
      const copy = document.createElement('p'); copy.textContent = message.content;
      const stamp=document.createElement('time');stamp.className='chat-message-time';stamp.textContent=ChatTime.format(message.time);
      const recorded=Number(message.time);if(Number.isFinite(recorded)&&recorded>0&&Number.isFinite(new Date(recorded).getTime()))stamp.dateTime=new Date(recorded).toISOString();
      name.append(document.createTextNode(' · '),stamp);
      row.append(name, copy); box.appendChild(row);
    }
    if(group==='chat' && nativeMode && typeof Native.phoneSuggestion==='function' && !aiState.busy){
      const offers=Array.isArray(aiState.phoneSuggestions)?aiState.phoneSuggestions:[];
      if(offers.length){const actions=document.createElement('div');actions.className='phone-suggestion-actions';
        for(const offer of offers.slice(0,2)){if(typeof offer.id!=='string'||typeof offer.label!=='string')continue;const button=document.createElement('button');button.type='button';button.className='text-button';button.textContent=offer.label;button.addEventListener('click',()=>Native.phoneSuggestion(offer.id));actions.appendChild(button);}box.appendChild(actions);}
    }
    if(group==='chat' && aiState.busy && aiState.pendingPrompt){
      const row=document.createElement('div');row.className='chat-message user';
      const name=document.createElement('small');name.textContent='你';const copy=document.createElement('p');copy.textContent=aiState.pendingPrompt;row.append(name,copy);box.appendChild(row);
    }
    if(group==='chat' && aiState.busy && aiState.partialReply){
      const row=document.createElement('div');row.className='chat-message assistant';
      const name=document.createElement('small');name.textContent=state?.petName||'桌宠';const copy=document.createElement('p');copy.textContent=aiState.partialReply;row.append(name,copy);box.appendChild(row);
    }
    if (aiState.busy || aiState.error || aiState.notice) {
      const note = document.createElement('p'); note.className = 'chat-request-note';
      note.textContent = aiState.busy ? aiState.requestPhase || '正在等待 AI 回复…' : aiState.error || aiState.notice; box.appendChild(note);
    }
    if(follow)box.scrollTop=box.scrollHeight;
    else{
      const anchor=anchorId&&[...box.querySelectorAll('[data-message-id]')].find(row=>row.dataset.messageId===anchorId);
      box.scrollTop=anchor?box.scrollTop+anchor.getBoundingClientRect().top-boxY-anchorOffset:previousTop;
    }
  }
};
$('chat-form').addEventListener('submit', event => {
  event.preventDefault();
  const prompt = $('chat-input').value.trim();
  $('chat-record-group').value='chat';
  if (!prompt) { showToast('先写一句想说的话吧'); return; }
  if (nativeMode) {
    if($('chat-attach').checked&&!aiState.screenActive&&!aiState.screenSingleShotAvailable){Native.screenShare(true);showToast('请完成画面共享授权后，再点击发送；输入已保留');return;}
    window.Native.aiSend(prompt, $('chat-attach').checked);
  } else {
    demoAI.messages.push({ role: 'user', content: prompt, time: Date.now() });
    demoAI.messages.push({ role: 'assistant', content: '我在这里。这是一条界面演示回复；安装安卓版本并配置 AI 接口后，我才能真正理解你说的话。', time: Date.now() });
    window.renderAI();
    $('chat-input').value = '';
  }
});
$('purchase-learning').addEventListener('change',()=>{if(nativeMode&&typeof Native.purchaseConfigure==='function')Native.purchaseConfigure($('purchase-learning').checked);else showToast('购买记录请在安卓安装版使用');});
$('watch-toggle').addEventListener('click',()=>{
  if(!nativeMode||typeof Native.togetherWatch!=='function'){showToast('一起看请在安卓安装版开启');return;}
  Native.togetherWatch(!aiState.together);
});
$('system-assistant-set').addEventListener('click',()=>voiceCall('assistantRoleConfigure'));
$('system-assistant-defaults').addEventListener('click',()=>voiceCall('assistantRoleOpenDefaults'));
$('system-assistant-refresh').addEventListener('click',()=>voiceCall('assistantRoleRefresh'));
$('chat-shortcut-test').addEventListener('click',()=>voiceCall('chatShortcut','test'));
$('chat-shortcut-pin').addEventListener('click',()=>voiceCall('chatShortcut','pin'));
$('outside-form').addEventListener('submit',event=>{
  event.preventDefault();const seconds=Number($('outside-interval').value);
  if(!Number.isInteger(seconds)||seconds<1||seconds>300){showToast('读取间隔需要 1–300 秒的整数');return;}
  if(!nativeMode||typeof Native.outsideConfigure!=='function'){showToast('此设置请在安卓安装版保存');return;}
  const error=Native.outsideConfigure(seconds);if(error){showToast(error);return;}refresh();showToast('看看外面间隔已保存');
});
$('watch-capture-mode').addEventListener('change',()=>{$('watch-capture-save-status').textContent='有修改，尚未保存';$('watch-screenshot-interval').disabled=$('watch-capture-mode').value!=='screenshot';});
$('watch-screenshot-interval').addEventListener('input',()=>{$('watch-capture-save-status').textContent='有修改，尚未保存';});
$('watch-capture-form').addEventListener('submit',event=>{
  event.preventDefault();
  if(!nativeMode||typeof Native.watchCaptureSave!=='function'){showToast('请在新版安卓安装包中保存');return;}
  const seconds=Number($('watch-screenshot-interval').value);
  if(!Number.isInteger(seconds)||seconds<2||seconds>300){$('watch-capture-save-status').textContent='截屏间隔需要2–300秒';return;}
  const error=Native.watchCaptureSave($('watch-capture-mode').value,seconds);
  if(error){$('watch-capture-save-status').textContent=error;showToast(error);return;}
  refresh();$('watch-capture-save-status').textContent='已保存；截屏间隔立即生效，切换取图方式后请重新开启一起看';showToast('取图方式已保存');
});
$('watch-form').addEventListener('submit',event=>{
  event.preventDefault();const seconds=Number($('watch-interval').value);
  if(!Number.isInteger(seconds)||seconds<2||seconds>60){showToast('一起看评价间隔需要2–60秒');return;}
  if(!nativeMode||typeof Native.watchConfigure!=='function'){showToast('此设置请在安卓安装版保存');return;}
  const error=Native.watchConfigure(seconds);if(error){showToast(error);return;}refresh();showToast('一起看间隔已保存');
});
$('chat-attach').addEventListener('change',()=>{if(nativeMode&&$('chat-attach').checked&&!aiState.screenActive&&!aiState.screenSingleShotAvailable)Native.screenShare(true);});
$('screen-share').addEventListener('click', () => {
  if (!nativeMode) { showToast('系统画面共享请在安卓安装版开启'); return; }
  if (!aiState.config.hasKey && !aiState.watchConfig?.hasKey && !aiState.screenActive) { showToast('先配置 API Key 再开启共享'); return; }
  if(aiState.screenActive)$('chat-attach').checked=false;
  window.Native.screenShare(!aiState.screenActive);
});
$('watch-ai-form').addEventListener('submit',event=>{
  event.preventDefault();if(!nativeMode||typeof Native.watchAiConfigure!=='function'){$('watch-ai-key').value='';showToast('请在新版安卓软件中保存一起看接口');return;}
  const error=Native.watchAiConfigure(JSON.stringify({endpoint:$('watch-ai-endpoint').value.trim(),model:$('watch-ai-model').value.trim(),imageSupport:$('watch-ai-image-support').checked,thinking:$('watch-ai-thinking').value,key:$('watch-ai-key').value.trim()}));
  if(error){showToast(error);return;}$('watch-ai-key').value='';refresh();showToast('一起看接口已保存');
});
$('watch-ai-remove-key').addEventListener('click',()=>{
  if(!window.confirm('只移除一起看密钥并停止一起看？日常沟通密钥保留。'))return;
  $('watch-ai-key').value='';if(nativeMode&&typeof Native.watchAiClearKey==='function')Native.watchAiClearKey();else showToast('浏览器没有保存密钥');
});
$('persona-form').addEventListener('submit', event => {
  event.preventDefault();
  if (!nativeMode) { showToast('请在安卓版本中保存人设'); return; }
  if (window.personaEditorSave) { window.personaEditorSave(); return; }
  const error = window.Native.aiPersonaSave($('ai-persona').value);
  if (error) { showToast(error); return; }
  refresh();
  showToast('人设已保存');
});
$('ai-config-form').addEventListener('submit', event => {
  event.preventDefault();
  if (!nativeMode) { $('ai-key').value = ''; showToast('浏览器不保存密钥，请在安卓版本配置'); return; }
  let intervalSeconds, casualIntervalSeconds;
  try {
    intervalSeconds = readInterval($('ai-interval'), $('ai-interval-unit'));
    casualIntervalSeconds = readInterval($('ai-casual-interval'), $('ai-casual-interval-unit'));
  } catch (error) { showToast(error.message); return; }
  const result = window.Native.aiConfigure(JSON.stringify({ endpoint: $('ai-endpoint').value.trim(), model: $('ai-model').value.trim(),
    imageSupport: $('ai-image-support').checked, persona: $('ai-persona').dataset.effective ?? $('ai-persona').dataset.saved ?? $('ai-persona').value, key: $('ai-key').value.trim(), proactive: $('ai-proactive').checked, proactiveNotify: !!$('ai-proactive-notify')?.checked, intervalSeconds,
    casual: $('ai-casual').checked, casualIntervalSeconds }));
  if (result) { showToast(result); return; }
  $('ai-key').value = ''; refresh(); showToast('AI 设置已保存');
});
$('chat-record-group').addEventListener('change',()=>window.renderAI(aiState));
$('chat-clear').addEventListener('click', () => {
  const group=$('chat-record-group').value;
  if (!window.confirm('清空当前分类的记录？长期记忆会保留，可在设置中单独删除。')) return;
  if (nativeMode) {if(typeof Native.aiClearMessages==='function')Native.aiClearMessages(group);else showToast('请更新安卓安装版后清空当前分类');}
  else { if(group==='proactive')demoAI.proactiveMessages=[];else demoAI.messages = []; window.renderAI(); }
});
$('ai-remove-key').addEventListener('click', () => {
  if (!window.confirm('移除日常沟通 API Key 并关闭普通主动对话？一起看密钥保留。')) return;
  $('ai-key').value = '';
  if (nativeMode) window.Native.aiClearKey();
  else showToast('浏览器没有保存任何 API Key');
});
$('export-diagnostics').addEventListener('click', () => {
  if (nativeMode) window.Native.exportDiagnostics();
  else showToast('安卓版本可导出设备和模块诊断报告');
});
$('memory-form').addEventListener('submit', event => {
  event.preventDefault();
  const text = $('memory-text').value.trim();
  if (!text || text.length > 160) { showToast('每条记忆需要 1–160 个字符'); return; }
  if (changeMemory({ operation: 'save', id: editingMemoryId, category: $('memory-category').value, text })) { resetMemoryEditor(); showToast('记忆已保存'); }
});
$('memory-review-now').addEventListener('click',()=>{if(nativeMode&&typeof Native.memoryReview==='function'){Native.memoryReview();showToast('已请求整理，将在空闲时执行');}else showToast('请在新版安卓安装版使用定期归纳');});
$('memory-refresh').addEventListener('click', () => {
  try {
    memorySignature='';
    if(nativeMode)applyNative(nativeSnapshot());else renderMemories(currentMemory());
    showToast('已刷新本机记忆，共'+(currentMemory().items||[]).length+'条');
  } catch (_) { showToast('刷新失败，现有记忆未更改，请稍后重试'); }
});
$('memory-cancel').addEventListener('click', resetMemoryEditor);
$('memory-clear').addEventListener('click', () => {
  if (!window.confirm('清空长期记忆文档和全部记忆条目？聊天记录会保留。')) return;
  if (changeMemory({ operation: 'clear' })) {
    memoryDocumentBase=null;
    $('memory-document-text').value='';
    $('memory-document-status').textContent='';
    showMemoryDocumentEditor(false);
    resetMemoryEditor();showToast('记忆已清空');
  }
});
for (const id of ['memory-enabled', 'memory-auto']) $(id).addEventListener('change', () => {
  changeMemory({ operation: 'configure', enabled: $('memory-enabled').checked, automatic: $('memory-auto').checked });
});
$('memory-filter').addEventListener('change', () => renderMemories(currentMemory()));
function fillMergeText() {
  const items = currentMemory().items;
  const target = items.find(item => item.id === mergingMemoryId), other = items.find(item => item.id === $('memory-merge-other').value);
  $('memory-merge-text').value = target && other ? `${target.text}；${other.text}` : '';
}
$('memory-merge-other').addEventListener('change', fillMergeText);
$('memory-merge-cancel').addEventListener('click', () => { mergingMemoryId = ''; $('memory-merge-form').hidden = true; });
$('memory-merge-form').addEventListener('submit', event => {
  event.preventDefault(); const text = $('memory-merge-text').value.trim();
  if (!text || text.length > 160) { showToast('合并后的记忆需要 1–160 个字符，请精简后保存'); return; }
  if (changeMemory({ operation: 'merge', id: mergingMemoryId, otherId: $('memory-merge-other').value, text })) { mergingMemoryId = ''; $('memory-merge-form').hidden = true; resetMemoryEditor(); showToast('记忆已合并'); }
});
$('bubble-form').addEventListener('submit', event => {
  event.preventDefault(); const seconds = Number($('bubble-seconds').value);
  if (!Number.isInteger(seconds) || seconds < 1 || seconds > 300) { showToast('每段气泡时长需要在 1–300 秒之间'); return; }
  if (nativeMode) { const error = window.Native.bubbleConfigure(seconds); if (error) { showToast(error); return; } refresh(); }
  else { try { localStorage.setItem('requiem-bubble-seconds', String(seconds)); } catch (_) { showToast('浏览器存储不可用'); return; } demoAI.config.bubbleSeconds = seconds; window.renderAI(); }
  showToast('气泡设置已保存');
});
window.renderAI(state?.ai);

window.voiceResult = text => {
  if (typeof text !== 'string' || !text.trim()) return;
  if($('voice-command-mode').checked){$('home-assistant').open=true;$('phone-command').value=text.trim().slice(0,120);$('phone-control-panel').scrollIntoView({block:'nearest'});showToast('已识别手机指令，请预览并确认操作');return;}
  const input=$('chat-input');
  input.value=(input.value.trim() ? input.value.trim()+'\n' : '')+text.trim();
  input.value=input.value.slice(0,2000); input.focus();
  input.scrollIntoView({block:'nearest'});
};
window.renderVoice = snapshot => {
  const value=snapshot||{};
  $('voice-start').disabled=!!value.listening||!!aiState.busy;
  $('voice-cancel').hidden=!value.listening;
  $('voice-auto').checked=value.automatic===true;
  $('voice-settings').hidden=value.automatic!==true;
  $('voice-floating-hold').checked=value.floatingHold!==false;
  $('voice-status').textContent=nativeMode ? value.status||'点击说话，识别后确认发送' : '语音识别和朗读请在安卓安装版使用';
};
const voiceCall = (method, ...args) => {
  if(!nativeMode || typeof window.Native[method]!=='function'){showToast('此功能请在安卓安装版使用');return;}
  window.Native[method](...args);
};
$('voice-start').addEventListener('click',()=>voiceCall('voiceStart'));
$('voice-cancel').addEventListener('click',()=>voiceCall('voiceCancel'));
$('voice-stop').addEventListener('click',()=>voiceCall('voiceStop'));
$('voice-read').addEventListener('click',()=>voiceCall('voiceRead'));
$('voice-settings').addEventListener('click',()=>voiceCall('voiceSettings'));
$('voice-auto').addEventListener('change',()=>voiceCall('voiceConfigure',$('voice-auto').checked));
$('voice-floating-hold').addEventListener('change',()=>voiceCall('voiceHoldConfigure',$('voice-floating-hold').checked));
window.renderVoice(state?.voice);

let phoneAppsSignature='';
window.renderPhoneControl = snapshot => {
  const value=snapshot||{};
  $('phone-control-status').textContent=nativeMode ? value.status||'未开启手机操作权限' : '手机操作请在安卓安装版使用';
  $('phone-control-settings').textContent=value.enabled ? '管理应用识别与操作权限' : '开启应用识别与操作权限';
  const foreground=value.context||{};
  const appName=foreground.label||foreground.package||'';
  let foregroundText='前台应用：暂时无法识别';
  if(!nativeMode) foregroundText='前台应用识别请在安卓安装版使用';
  else if(foreground.status==='ready'&&appName) foregroundText=(foreground.source==='cached'?'最近识别到：':'前台应用：')+appName+(foreground.source==='cached'?'（悬浮聊天遮挡，不能确定仍在前台）':'');
  else if(foreground.status==='permission'||!value.enabled) foregroundText='前台应用：请开启下方无障碍权限';
  else if(foreground.status==='locked') foregroundText='前台应用：锁屏，暂停识别';
  $('foreground-app-status').textContent=foregroundText;
  const apps=value.apps||[],signature=JSON.stringify(apps);
  if(signature!==phoneAppsSignature){
    phoneAppsSignature=signature;const select=$('phone-app'),selected=select.value;select.replaceChildren();
    const first=document.createElement('option');first.value='';first.textContent='选择应用';select.appendChild(first);
    for(const app of apps){const option=document.createElement('option');option.value=app.package;option.textContent=app.label;select.appendChild(option);}select.value=selected;
  }
};
window.showPhoneOperations=()=>{tab('chat');$('home-assistant').open=true;$('phone-control-panel').scrollIntoView({block:'center'});};
$('phone-control-settings').addEventListener('click',()=>voiceCall('phoneControlSettings'));
$('phone-operation-cancel').addEventListener('click',()=>voiceCall('phoneOperationCancel'));
$('phone-command-form').addEventListener('submit',event=>{event.preventDefault();voiceCall('phoneOperation',$('phone-command').value.trim());});
$('phone-app').addEventListener('change',()=>{if($('phone-app').value)$('phone-command').value='打开'+$('phone-app').value;});
for(const button of document.querySelectorAll('[data-phone-command]'))button.addEventListener('click',()=>{$('phone-command').value=button.dataset.phoneCommand;voiceCall('phoneOperation',button.dataset.phoneCommand);});
window.renderPhoneControl(state?.phoneControl);

function renderCapabilities(){
 const list=$('capability-list'),rows=state?.capabilities||[],signature=JSON.stringify(rows)+!!state?.capabilityTesting;
 $('capability-cancel').hidden=!state?.capabilityTesting;
 if(list.dataset.signature===signature)return;list.dataset.signature=signature;list.replaceChildren();
 if(!rows.length){const p=document.createElement('p');p.className='form-note';p.textContent='安装版可查看本机权限、连接和接口测试状态。';list.appendChild(p);return;}
 const tests={device:'测试读取',screen:'测试画面',daily:'测试文本',watch:'测试文本',calendar:'测试读取'};
 for(const row of rows){const item=document.createElement('div');item.className='setting-row';const text=document.createElement('div'),title=document.createElement('b'),status=document.createElement('p');title.textContent=row.title;status.textContent=row.status;text.append(title,status);item.appendChild(text);
 if(tests[row.id]){const button=document.createElement('button');button.type='button';button.className='text-button';button.textContent=tests[row.id];button.disabled=!!state.capabilityTesting||!!aiState.busy;button.dataset.check=row.id;button.addEventListener('click',()=>{if(row.id==='calendar')voiceCall('calendarTest');else voiceCall('capabilityTest',row.id);});item.appendChild(button);}list.appendChild(item);}
}
$('chat-stop').addEventListener('click',()=>voiceCall('aiCancel'));
$('reply-streaming').addEventListener('change',()=>voiceCall('aiStreaming',$('reply-streaming').checked));
$('capability-refresh').addEventListener('click',()=>{refresh();showToast('状态已刷新；没有发起接口请求');});
$('capability-cancel').addEventListener('click',()=>voiceCall('capabilityCancel'));
function renewChatInput(){if(nativeMode&&typeof Native.chatTyping==='function')Native.chatTyping(petPageActive&&document.activeElement===$('chat-input')&&!document.hidden);}
for(const event of ['focus','input','blur'])$('chat-input').addEventListener(event,renewChatInput);
setInterval(renewChatInput,5000);
document.addEventListener('visibilitychange',renewChatInput);

$('ai-flavor-enabled').addEventListener('change',()=>{if(!nativeMode||typeof Native.aiFlavorConfigure!=='function'){showToast('请在新版安卓安装包中使用');return;}Native.aiFlavorConfigure($('ai-flavor-enabled').checked);});
if($('ai-flavor-refresh'))$('ai-flavor-refresh').addEventListener('click',()=>{if(!nativeMode||typeof Native.aiFlavorRefresh!=='function'){showToast('请在新版安卓安装包中使用');return;}Native.aiFlavorRefresh();});

function renderWake(value){
 if(nativeMode&&(!value||typeof value.enabled!=='boolean'))return;
 $('wake-form').dataset.loaded='true';
 const v=value||{enabled:false,word:'你好桌宠'},form=$('wake-form'),saved=JSON.stringify([v.enabled===true,v.word||'你好桌宠',v.input||'auto',v.sensitivity||'balanced',v.greeting!==false]);
 if(form.dataset.saved!==saved){form.dataset.saved=saved;$('wake-enabled').checked=v.enabled===true;$('wake-word').value=v.word||'你好桌宠';$('wake-input').value=v.input||'auto';$('wake-sensitivity').value=v.sensitivity||'balanced';$('wake-greeting').checked=v.greeting!==false;}
 $('wake-status').textContent=nativeMode?[(v.status||'请在设置保存并开启语音唤醒'),v.actualInput?'实际收音：'+v.actualInput:'',v.audioRouteStatus||''].filter(Boolean).join(' · '):'语音唤醒需要安卓安装版';
 const result=v.greetingResult||{};$('wake-greeting-test').textContent=v.previewing?'停止试听':'试听“我在”';$('wake-greeting-result').textContent=[result.status||'尚未播放唤醒回应',result.volume>=0?'最近播放时媒体音量：'+result.volume+'/'+result.maxVolume:'',result.engine?'语音引擎：'+result.engine:''].filter(Boolean).join(' · ');
 if(v.configureStatus&&form.dataset.feedback!==v.configureStatus){form.dataset.feedback=v.configureStatus;$('wake-save-status').textContent=v.configureStatus;}
}
$('wake-greeting-test').addEventListener('click',()=>{if(nativeMode&&typeof Native.wakeGreetingTest==='function')Native.wakeGreetingTest();else showToast('请在新版安卓安装包中试听');});
$('wake-speech-settings').addEventListener('click',()=>{if(nativeMode&&typeof Native.wakeSpeechSettings==='function')Native.wakeSpeechSettings();else showToast('请在手机设置搜索文字转语音或TTS');});
for(const id of ['wake-word','wake-enabled','wake-input','wake-sensitivity','wake-greeting'])$(id).addEventListener('input',()=>{$('wake-save-status').textContent='有修改，尚未保存';});
$('wake-form').addEventListener('submit',event=>{
 event.preventDefault();if(nativeMode&&$('wake-form').dataset.loaded!=='true'){$('wake-save-status').textContent='设置尚未读取，请稍后再保存';return;}const enabled=$('wake-enabled').checked,word=$('wake-word').value.normalize('NFKC').trim().replace(/ +/g,' ');
 if(enabled&&(!/^[\p{Script=Han}A-Za-z0-9 ]{2,64}$/u.test(word)||word.replace(/ /g,'').length<2||word.replace(/ /g,'').length>32||(word.match(/\p{Script=Han}/gu)||[]).length>8)){$('wake-save-status').textContent='唤醒词支持汉字、英文和数字，共2–32字，最多8个汉字';return;}
 if(!nativeMode||typeof Native.wakeConfigure!=='function'){showToast('请在新版安卓安装包中使用');return;}
 $('wake-save-status').textContent=enabled?'正在应用，首次开启需允许麦克风':'正在关闭唤醒…';Native.wakeConfigure(JSON.stringify({enabled,word,input:$('wake-input').value,sensitivity:$('wake-sensitivity').value,greeting:$('wake-greeting').checked}));
});

function renderLife(value){
 if(nativeMode&&(!value?.departure||typeof value.departure.enabled!=='boolean'))return;
 $('life-panel').dataset.loaded='true';
 const life=value||{},d=life.departure||{};const signature=JSON.stringify([life.continuity!==false,!!d.enabled,d.radius||100]);const panel=$('life-panel');
 if(panel.dataset.saved!==signature){panel.dataset.saved=signature;$('life-continuity').checked=life.continuity!==false;$('departure-enabled').checked=!!d.enabled;$('departure-radius').value=String(d.radius||100);}
 renderSavedPlaces(d);
 $('departure-status').textContent=[d.result||d.configureStatus,d.status,d.deliveryStatus,d.lastFixAt?'最近定位：'+Math.max(0,Math.floor((Date.now()-d.lastFixAt)/1000))+'秒前':'',d.hasHome?'已设置常驻地点':'尚未设置常驻地点'].filter(Boolean).join(' · ');
 const stats=d.diagnostics||{};const source=stats.provider==='gps'?'GPS':stats.provider==='network'?'网络定位':stats.provider||'';
 $('departure-diagnostics').textContent=[d.enabled?(d.running===false?'检测服务未运行，请保存并应用或检查当前位置':''): '出门提醒关闭时不会持续检测位置',stats.probeStatus,stats.fixStatus,source?'来源：'+source:'',Number.isFinite(stats.received)?'收到'+stats.received+'次位置／有效'+(stats.accepted||0)+'次':'',stats.lastReceivedAt?'最近收到：'+Math.max(0,Math.floor((Date.now()-stats.lastReceivedAt)/1000))+'秒前':''].filter(Boolean).join(' · ');
 $('departure-check').disabled=!!d.adding||!!stats.probing;

}
$('life-continuity').addEventListener('change',()=>{if(nativeMode&&typeof Native.continuityConfigure==='function')Native.continuityConfigure($('life-continuity').checked);});
function saveDeparture(action){if(nativeMode&&$('life-panel').dataset.loaded!=='true'){$('departure-status').textContent='设置尚未读取，请稍后再保存';return;}const meters=Number($('departure-radius').value);if(action!=='off'&&action!=='clear'&&(!Number.isInteger(meters)||meters<100||meters>2000)){$('departure-status').textContent='离开范围需为100–2000米';return;}if(nativeMode&&typeof Native.departureConfigure==='function')Native.departureConfigure(action,Number.isInteger(meters)?meters:100);else showToast('请在新版安卓安装包中使用');}
$('departure-form').addEventListener('submit',event=>{event.preventDefault();saveDeparture($('departure-enabled').checked?'on':'off');});
$('departure-home').addEventListener('click',()=>{
 const meters=Number($('departure-radius').value),name=$('departure-place-name').value.trim();if(!Number.isInteger(meters)||meters<100||meters>2000){$('departure-status').textContent='离开范围需为100–2000米';return;}
 if(nativeMode&&typeof Native.departureAddPlace==='function')Native.departureAddPlace(name,meters);else saveDeparture('home');
});
$('departure-check').addEventListener('click',()=>{if(nativeMode&&typeof Native.departureCheck==='function')Native.departureCheck();else showToast('请在新版安卓安装版检查真实位置');});
$('departure-cancel').addEventListener('click',()=>changeSavedPlace('cancel',''));
function changeSavedPlace(action,id,name=''){if(nativeMode&&typeof Native.departurePlaceChange==='function')Native.departurePlaceChange(JSON.stringify({action,id,name}));else showToast('请在新版安卓安装包中使用');}
function renderSavedPlaces(d){
 const rows=Array.isArray(d.places)?d.places:[],root=$('departure-place-list');$('departure-places-title').textContent='查看已保存地点（'+rows.length+'）';$('departure-cancel').hidden=!d.adding;$('departure-home').disabled=!!d.adding;$('departure-place-name').disabled=!!d.adding;
 const signature=JSON.stringify([rows,!!d.placeError]);if(root.dataset.saved===signature)return;root.dataset.saved=signature;const drafts=new Map(),opened=new Set();for(const card of root.querySelectorAll('details[data-place-id]')){const input=card.querySelector('input');if(input&&input.value!==input.dataset.saved)drafts.set(card.dataset.placeId,input.value);if(card.open)opened.add(card.dataset.placeId);}root.replaceChildren();
 if(!rows.length){const message=document.createElement('p');message.className='form-note';message.textContent=d.placeError?'地点读取失败，原数据仍保留。':'尚未保存地点；新增后会出现在这里。';root.appendChild(message);return;}
 for(const row of rows){
  const card=document.createElement('details');card.className='settings-help';card.dataset.placeId=row.id;card.open=opened.has(row.id);const heading=document.createElement('summary');heading.textContent=row.name;card.appendChild(heading);
  const detail=document.createElement('p');detail.className='form-note';const time=row.createdAt>0?new Date(row.createdAt).toLocaleString():'旧版未记录';const accuracy=typeof row.accuracyMeters==='number'?'约 '+Math.round(row.accuracyMeters)+' 米':'旧版未记录';detail.textContent='纬度：'+Number(row.latitude).toFixed(6)+' · 经度：'+Number(row.longitude).toFixed(6)+'\n设置时间：'+time+'\n定位精度：'+accuracy;detail.style.whiteSpace='pre-line';card.appendChild(detail);
  const label=document.createElement('label');label.textContent='地点名称';const input=document.createElement('input');input.type='text';input.maxLength=30;input.value=drafts.has(row.id)?drafts.get(row.id):row.name;input.dataset.saved=row.name;input.setAttribute('aria-label','重命名地点：'+row.name);label.appendChild(input);card.appendChild(label);
  const actions=document.createElement('div');actions.className='form-actions';for(const [action,title] of [['rename','保存名称'],['map','在地图查看'],['delete','删除此地点']]){const button=document.createElement('button');button.type='button';button.className='text-button';button.textContent=title;button.addEventListener('click',()=>{if(action==='delete'&&!confirm('删除地点“'+row.name+'”？其他地点会保留。'))return;changeSavedPlace(action,row.id,input.value);});actions.appendChild(button);}card.appendChild(actions);root.appendChild(card);
 }
}
$('departure-clear').addEventListener('click',()=>{if(confirm('删除本机全部常驻地点并关闭出门提醒？'))saveDeparture('clear');});

if ($('top-proactive-notify')) {
  $('top-proactive-notify').addEventListener('click', () => {
    const next = $('top-proactive-notify').getAttribute('aria-checked') !== 'true';
    $('top-proactive-notify').setAttribute('aria-checked', String(next));
    if ($('ai-proactive-notify')) $('ai-proactive-notify').checked = next;
    if (aiState?.config) aiState.config.proactiveNotify = next;
    if ($('proactive-notify-cats')) $('proactive-notify-cats').classList.toggle('is-dimmed', !next);
    if (window.Native?.setProactiveNotify) window.Native.setProactiveNotify(next);
  });
}
document.querySelectorAll('[data-notify-cat]').forEach(btn => {
  btn.addEventListener('click', () => {
    const key = btn.dataset.notifyCat;
    const next = btn.getAttribute('aria-checked') !== 'true';
    btn.setAttribute('aria-checked', String(next));
    if (aiState?.config) {
      aiState.config.proactiveNotifyCategories = aiState.config.proactiveNotifyCategories || {};
      aiState.config.proactiveNotifyCategories[key] = next;
    }
    if (window.Native?.setProactiveNotifyCategory) window.Native.setProactiveNotifyCategory(key, next);
  });
});
if ($('top-proactive-notify-test')) {
  $('top-proactive-notify-test').addEventListener('click', () => {
    if (window.Native?.testProactiveNotify) window.Native.testProactiveNotify();
  });
}
if ($('top-proactive-notify-channel')) {
  $('top-proactive-notify-channel').addEventListener('click', () => {
    if (window.Native?.openProactiveNotifyChannel) window.Native.openProactiveNotifyChannel();
  });
}

if ($('chibi-motion-bar')) {
  $('chibi-motion-bar').addEventListener('click', (e) => {
    const btn = e.target.closest('[data-chibi-motion]');
    if (!btn) return;
    if (window.Native?.triggerChibiMotion) {
      window.Native.triggerChibiMotion(btn.dataset.chibiMotion);
      if (typeof showToast === 'function') showToast('已触发表情：' + btn.textContent.trim());
    } else if (typeof showToast === 'function') {
      showToast('请在安卓安装版开启悬浮窗后测试表情');
    }
  });
}

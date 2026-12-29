'use strict';
// Offline Markdown notebook. All rendered content is constructed as DOM text, never HTML.
window.noteFolderSelected='';
window.notebookBaseUpdated=0;
let noteListScroll=0,noteFitFrame=0;
let noteRecoveredDraft='',noteSaveTimer=0,noteSavedValue='',noteDiscarded=false,noteFolderSignature='',noteCloudSignature='';
const noteValue=()=>JSON.stringify([$('task-text').value,$('task-tags').value,$('note-folder').value]);
window.notebookUnchanged=()=>noteValue()===noteSavedValue;
const notebookRows=()=> (state?.tasks?.items||[]).filter(row=>row.kind==='note');
const noteTitle=row=>row.text.split('\n')[0].replace(/^#{1,6}\s+/,'').trim();
const notePath=row=>(row.folder?row.folder+'/':'')+noteTitle(row);
window.noteFolderMatches=row=>{
  if($('tasks-type-filter').value==='todo')return true;
  if(row.kind!=='note')return !noteFolderSelected;
  return !noteFolderSelected||(noteFolderSelected==='/'?!row.folder:row.folder===noteFolderSelected);
};
function enterNoteFolder(value){
  noteFolderSelected=value;
  if(value&&$('tasks-type-filter').value==='all')document.querySelector('[data-task-type="note"]').click();else renderTasks();
}
window.renderNotebook=()=>{
  const todosOnly=$('tasks-type-filter').value==='todo';$('notes-sync-area').hidden=todosOnly;$('notes-cloud-bar').hidden=todosOnly;$('notes-drive-target').hidden=todosOnly;
  const rows=notebookRows(),folders=[...new Set(rows.flatMap(row=>{const parts=(row.folder||'').split('/').filter(Boolean);return parts.map((_,i)=>parts.slice(0,i+1).join('/'));}))].sort();
  $('notes-library-count').textContent=rows.length+' 篇笔记'+(folders.length?' · '+folders.length+' 个文件夹':'');
  if(noteFolderSelected&&noteFolderSelected!=='/'&&!folders.includes(noteFolderSelected)){
    const parts=noteFolderSelected.split('/');while(parts.length&&!folders.includes(parts.join('/')))parts.pop();noteFolderSelected=parts.join('/')||'/';
  }
  const sig=JSON.stringify([folders,rows.map(row=>[row.id,row.folder||'']),noteFolderSelected]);
  if(sig!==noteFolderSignature){
    noteFolderSignature=sig;const root=$('notes-folders');root.replaceChildren();
    const navigation=document.createElement('div');navigation.className='note-folder-navigation';
    const crumbs=document.createElement('div');crumbs.className='note-folder-crumbs';crumbs.setAttribute('aria-label','笔记目录位置');navigation.appendChild(crumbs);
    const destination=(value,label)=>{const button=document.createElement('button');button.type='button';button.className='note-folder-button';button.textContent=label;button.dataset.folder=value;button.setAttribute('aria-pressed',String(noteFolderSelected===value));if(noteFolderSelected===value)button.setAttribute('aria-current','page');button.addEventListener('click',()=>enterNoteFolder(value));return button;};
    crumbs.appendChild(destination('','全部笔记'));const arrow=()=>{const icon=document.createElement('span');icon.textContent='›';icon.setAttribute('aria-hidden','true');crumbs.appendChild(icon);};
    arrow();crumbs.appendChild(destination('/','根目录'));
    if(noteFolderSelected&&noteFolderSelected!=='/'){const parts=noteFolderSelected.split('/');parts.forEach((part,i)=>{arrow();crumbs.appendChild(destination(parts.slice(0,i+1).join('/'),part));});}
    if(noteFolderSelected){const parts=noteFolderSelected==='/'?[]:noteFolderSelected.split('/');parts.pop();const parent=noteFolderSelected==='/'?'':parts.join('/')||'/';const up=destination(parent,'↑ 上一级');up.className='note-folder-up';navigation.appendChild(up);}
    root.appendChild(navigation);
    const prefix=noteFolderSelected&&noteFolderSelected!=='/'?noteFolderSelected+'/':'';
    const children=folders.filter(folder=>folder.startsWith(prefix)&&!folder.slice(prefix.length).includes('/'));
    if(children.length){
      const grid=document.createElement('div');grid.className='note-directory-grid';
      for(const folder of children){
        const count=rows.filter(row=>row.folder===folder||row.folder?.startsWith(folder+'/')).length,button=destination(folder,folder.split('/').pop());button.className='note-directory';button.setAttribute('aria-label','打开文件夹：'+folder+'，'+count+'篇笔记');button.title=folder;
        const name=document.createElement('span');name.textContent=folder.split('/').pop();name.className='note-directory-name';
        const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');svg.setAttribute('class','icon');svg.setAttribute('aria-hidden','true');const use=document.createElementNS('http://www.w3.org/2000/svg','use');use.setAttribute('href','#i-folder');svg.appendChild(use);
        const total=document.createElement('small');total.textContent=count+' 篇';button.replaceChildren(svg,name,total);grid.appendChild(button);
      }root.appendChild(grid);
    }
    requestAnimationFrame(()=>{if(noteFolderSelected&&crumbs.isConnected)crumbs.scrollLeft=crumbs.scrollWidth;});
    $('note-folder-options').replaceChildren(...folders.map(folder=>new Option(folder,folder)));
  }
  const cloud=state?.cloud||{},signature=JSON.stringify([cloud.email,cloud.busy,cloud.status,cloud.notesStatus,cloud.operation,cloud.notesFolder,$('tasks-form').hidden]);
  if(signature!==noteCloudSignature){noteCloudSignature=signature;
    $('notes-cloud-account').textContent=cloud.email||'本机笔记库';
    $('notes-cloud-status').textContent=(cloud.busy||!cloud.email?cloud.status:cloud.notesStatus)||cloud.notesStatus||'离线可用，登录 Google 后手动同步';
    $('notes-google-login').textContent=cloud.email?'账号设置':'登录 Google';$('notes-google-login').disabled=!!cloud.busy;
    $('notes-sync').disabled=!!cloud.busy||!$('tasks-form').hidden;$('notes-sync-cancel').hidden=!cloud.busy;
    const folder=cloud.notesFolder||{};$('notes-folder-current').textContent=folder.connected?'已连接：'+folder.name+' · '+(cloud.email||''):'当前使用原隐藏应用数据区';$('notes-folder-pick').disabled=!!cloud.busy||!cloud.email||!$('tasks-form').hidden;$('notes-folder-unlink').hidden=!folder.connected;$('notes-folder-unlink').disabled=!!cloud.busy;
  }
};
window.scheduleNotebookSave=()=>{clearTimeout(noteSaveTimer);if($('task-kind').value==='note'&&nativeMode&&typeof Native.noteSave==='function')noteSaveTimer=setTimeout(()=>commitNotebookNote(),700);};
window.commitNotebookNote=()=>{
  clearTimeout(noteSaveTimer);if($('tasks-form').hidden||$('task-kind').value!=='note'||noteDiscarded)return true;
  if(noteValue()===noteSavedValue)return true;
  if(!$('task-text').value.trim()){$('note-autosave-status').textContent='空白内容保留为草稿；不会覆盖已保存的笔记';return false;}
  if(!nativeMode||typeof Native.noteSave!=='function')return saveNoteDraft();
  try{
    const old=taskEditing||'new',result=JSON.parse(Native.noteSave(taskEditing,$('task-text').value,$('task-tags').value,$('note-folder').value));
    if(result.error)throw Error(result.error);if(!result.id)throw Error('保存未返回笔记标识');
    taskEditing=result.id;notebookBaseUpdated=result.updated||0;noteSavedValue=noteValue();writeNoteDraft(old,'');writeNoteDraft(taskEditing,'');if(noteRecoveredDraft){writeNoteDraft(noteRecoveredDraft,'');noteRecoveredDraft='';}
    $('note-autosave-status').textContent='已自动保存到本机 · '+new Date().toLocaleTimeString([],{hour:'2-digit',minute:'2-digit'});return true;
  }catch(error){$('note-autosave-status').textContent=(error.message||'保存失败')+'；草稿保留';return false;}
};
window.flushNotebookNote=()=>{
  clearTimeout(noteSaveTimer);if(noteDiscarded||!nativeMode||typeof Native.noteSave!=='function')return true;
  // An empty new note is harmless; an emptied existing note must not silently replace its saved text.
  if(!taskEditing&&!$('task-text').value.trim())return true;return commitNotebookNote();
};
window.cancelNotebookDraft=()=>{clearTimeout(noteSaveTimer);noteDiscarded=true;if(noteRecoveredDraft){writeNoteDraft(noteRecoveredDraft,'');noteRecoveredDraft='';}};
window.notebookClosed=()=>{
  clearTimeout(noteSaveTimer);noteDiscarded=false;
  if(document.body.classList.contains('note-document-open')){
    document.body.classList.remove('note-document-open');$('tasks-form').classList.remove('note-read-mode');
    $('task-editor-slot').after($('tasks-form'));$('task-save-slot').after($('task-save'));$('note-status-slot').after($('note-autosave-status'));
    $('task-text').style.height='';$('task-edit-cancel').textContent='返回列表';tab('notes');requestAnimationFrame(()=>{if(currentTab==='notes')window.scrollTo(0,noteListScroll);});
  }
  renderNotebook();
};
window.handleNoteBack=()=>{if(currentTab!=='note-detail'||$('tasks-form').hidden)return false;if(saveNoteDraft())closeTaskEditor();return true;};
// Measure offscreen so a long document never collapses underneath the keyboard.
let noteMeasure;
function measureNote(input){
  if(!noteMeasure){
    noteMeasure=document.createElement('div');
    noteMeasure.setAttribute('aria-hidden','true');
    noteMeasure.style.cssText='position:fixed;top:0;left:0;visibility:hidden;pointer-events:none;white-space:pre-wrap;overflow-wrap:break-word;box-sizing:border-box;overflow:hidden';
    document.body.appendChild(noteMeasure);
  }
  const mirror=noteMeasure, style=getComputedStyle(input);
  for(const key of ['fontFamily','fontSize','fontStyle','fontWeight','lineHeight','letterSpacing','wordSpacing','wordBreak','tabSize','padding','textIndent','direction','textAlign'])mirror.style[key]=style[key];
  mirror.style.width=input.clientWidth+'px';
  const value=input.value,pos=input.selectionEnd;
  const marker=document.createElement('span');
  marker.textContent='\u200b';
  mirror.replaceChildren(value.slice(0,pos),marker,value.slice(pos),'\u200b');
  const result={height:mirror.scrollHeight,top:marker.offsetTop,line:parseFloat(style.lineHeight)};
  mirror.textContent='';
  return result;
}
window.fitNoteDocument=()=>{
  cancelAnimationFrame(noteFitFrame);
  noteFitFrame=requestAnimationFrame(()=>{
    const input=$('task-text');
    if(!document.body.classList.contains('note-document-open')||input.hidden||!input.clientWidth)return;
    const caret=measureNote(input);
    input.style.height=caret.height+'px';
    if(input.scrollHeight>input.clientHeight)input.style.height=input.scrollHeight+'px';
    input.scrollTop=0;
    $('note-editor-heading').textContent=noteTitle({text:input.value})||'新笔记';
    if(document.activeElement!==input||input.selectionStart!==input.selectionEnd)return;
    const viewport=window.visualViewport;
    const offset=viewport?.offsetTop||0;
    const bottom=offset+(viewport?.height||innerHeight)-16;
    const top=Math.max(offset,$('tasks-form').querySelector('.note-editor-header').getBoundingClientRect().bottom)+8;
    const y=input.getBoundingClientRect().top+caret.top;
    const delta=y+caret.line>bottom?y+caret.line-bottom:y<top?y-top:0;
    if(delta)window.scrollBy(0,Math.round(delta));
  });
};
$('task-text').addEventListener('keyup',event=>{
  if(/^(Arrow|Home|End|Page)/.test(event.key))window.fitNoteDocument();
});
$('task-text').addEventListener('compositionend',()=>window.fitNoteDocument());
window.addEventListener('resize',()=>window.fitNoteDocument());
if(window.visualViewport)visualViewport.addEventListener('resize',()=>window.fitNoteDocument());
window.updateInlineTags=()=>{
  const root=$('note-inline-tags'),isNote=$('task-kind').value==='note',tags=isNote?NoteTags.inline($('task-text').value):[];
  root.hidden=!tags.length;root.replaceChildren();if(!tags.length)return;
  const title=document.createElement('span');title.className='inline-tag-label';title.textContent='正文标签';root.appendChild(title);
  for(const tag of tags){const chip=document.createElement('span');chip.className='inline-tag';chip.textContent='#'+tag;root.appendChild(chip);}
};
window.notebookOpened=(row,editing=false)=>{
  clearTimeout(noteSaveTimer);noteDiscarded=false;noteRecoveredDraft='';notebookBaseUpdated=row?.updated||0;const isNote=$('task-kind').value==='note';$('note-markdown-tools').hidden=!isNote;$('note-folder-label').hidden=!isNote;$('note-backlinks').hidden=!isNote;
  $('note-screenshot').hidden=!row?.localScreenshot;$('note-screenshot').dataset.id=row?.id||'';
  const draft=row&&isNote?readNoteDraft(row.id):null;
  if(draft&&nativeMode&&typeof Native.noteSave==='function'&&draft.baseUpdated!==(row.updated||0)){
    noteRecoveredDraft=row.id;taskEditing='';notebookBaseUpdated=0;const input=$('task-text'),body=input.value,at=body.indexOf('\n'),title=at<0?body:body.slice(0,at);const text=title+'（草稿副本）'+(at<0?'':body.slice(at));if(text.length<=20000)input.value=text;row=null;$('note-editor-heading').textContent='恢复草稿副本';
  }
  noteSavedValue=JSON.stringify([row?.text||'',(row?.tags||[]).join('，'),row?.folder||'']);
  if(!row&&noteFolderSelected&&noteFolderSelected!=='/'&&!$('note-folder').value)$('note-folder').value=noteFolderSelected;
  if(isNote){
    if(currentTab!=='note-detail')noteListScroll=window.scrollY;
    $('page-note-detail').appendChild($('tasks-form'));document.body.classList.add('note-document-open');
    if(row&&!draft)$('note-autosave-status').textContent=(row.folder?row.folder+' · ':'')+'更新于 '+new Date(row.updated||row.created||Date.now()).toLocaleDateString();
    const header=$('tasks-form').querySelector('.note-editor-header');header.appendChild($('task-save'));header.appendChild($('note-autosave-status'));
    $('task-edit-cancel').textContent='‹ 笔记';$('task-save').textContent='完成';tab('note-detail');
  }
  setNoteMode(false);window.updateInlineTags();renderBacklinks();renderNotebook();if(isNote&&noteValue()!==noteSavedValue)scheduleNotebookSave();
};
function resolveNote(target){return notebookRows().filter(row=>notePath(row)===target||noteTitle(row)===target);}
function goNote(target){
  const matches=resolveNote(target);if(!matches.length){showToast('还没有这篇笔记，可新建同名标题');return;}
  if(!flushNotebookNote())return;
  if(matches.length>1){const root=$('note-backlinks');root.replaceChildren();const title=document.createElement('b');title.textContent='找到多篇同名笔记，请选择：';root.appendChild(title);matches.forEach(row=>root.appendChild(noteLink(row)));return;}
  openTaskEditor(matches[0]);setNoteMode(true);
}
function noteLink(row){const button=document.createElement('button');button.type='button';button.className='text-button';button.textContent=notePath(row);button.addEventListener('click',()=>{if(flushNotebookNote()){openTaskEditor(row);setNoteMode(true);}});return button;}
function renderBacklinks(){
  const root=$('note-backlinks');root.replaceChildren();if($('task-kind').value!=='note'||!taskEditing)return;
  const target=notebookRows().find(row=>row.id===taskEditing);if(!target)return;
  const rows=notebookRows().filter(row=>row.id!==target.id&&[...row.text.matchAll(/\[\[([^\]\n]{1,300})\]\]/g)].some(match=>{const ref=match[1].split('|')[0].trim();return ref===notePath(target)||ref===noteTitle(target);}));
  const outgoing=[...new Set([...target.text.matchAll(/\[\[([^\]\n]{1,300})\]\]/g)].map(match=>match[1].split('|')[0].trim()))];if(outgoing.length){const title=document.createElement('b');title.textContent='链接到 · '+outgoing.length;root.appendChild(title);for(const ref of outgoing){const link=document.createElement('button');link.type='button';link.className='text-button';link.textContent=ref;link.addEventListener('click',()=>goNote(ref));root.appendChild(link);}}
  const heading=document.createElement('b');heading.textContent='反向链接 · '+rows.length;root.appendChild(heading);rows.forEach(row=>root.appendChild(noteLink(row)));
}
function inlineMarkdown(root,text){
  const pattern=/(`[^`\n]+`|\[\[[^\]\n]{1,300}\]\]|\*\*[^*\n]+\*\*|\*[^*\n]+\*|\[[^\]\n]+\]\(https?:\/\/[^\s)]+\))/g;let at=0,match;
  while((match=pattern.exec(text))){root.appendChild(document.createTextNode(text.slice(at,match.index)));const token=match[0];let node;
    if(token.startsWith('[[')){const [target,label]=token.slice(2,-2).split('|');node=document.createElement('button');node.type='button';node.className='note-wikilink';node.textContent=label||target;node.addEventListener('click',()=>goNote(target.trim()));}
    else if(token.startsWith('`')){node=document.createElement('code');node.textContent=token.slice(1,-1);}
    else if(token.startsWith('**')){node=document.createElement('strong');node.textContent=token.slice(2,-2);}
    else if(token.startsWith('*')){node=document.createElement('em');node.textContent=token.slice(1,-1);}
    else{const split=token.indexOf('](');node=document.createElement('a');node.textContent=token.slice(1,split);node.href=token.slice(split+2,-1);node.rel='noopener noreferrer';node.target='_blank';node.addEventListener('click',event=>{if(nativeMode&&typeof Native.noteOpenLink==='function'){event.preventDefault();Native.noteOpenLink(node.href);}});}
    root.appendChild(node);at=pattern.lastIndex;
  }
  root.appendChild(document.createTextNode(text.slice(at)));
}
function renderMarkdown(){
  const root=$('note-preview');root.replaceChildren();const lines=$('task-text').value.split('\n');let code=null,list=null;
  lines.forEach((line,index)=>{
    if(/^\s*```/.test(line)){if(code)code=null;else{const pre=document.createElement('pre');code=document.createElement('code');pre.appendChild(code);root.appendChild(pre);}list=null;return;}
    if(code){code.appendChild(document.createTextNode(line+'\n'));return;}
    const heading=line.match(/^(#{1,6})\s+(.+)$/),task=line.match(/^\s*[-*]\s+\[([ xX])\]\s+(.*)$/),bullet=line.match(/^\s*(?:[-*]|\d+\.)\s+(.+)$/);let node;
    if(task||bullet){if(!list){list=document.createElement('ul');root.appendChild(list);}node=document.createElement('li');list.appendChild(node);
      if(task){node.className='note-preview-task';const box=document.createElement('input');box.type='checkbox';box.checked=task[1]!==' ';box.setAttribute('aria-label',task[2]);box.addEventListener('change',()=>{const current=$('task-text').value.split('\n');current[index]=current[index].replace(/\[([ xX])\]/,box.checked?'[x]':'[ ]');$('task-text').value=current.join('\n');saveNoteDraft();});node.appendChild(box);inlineMarkdown(node,task[2]);}
      else inlineMarkdown(node,bullet[1]);return;
    }
    list=null;if(!line.trim()){root.appendChild(document.createElement('br'));return;}
    if(/^\s*---+\s*$/.test(line)){root.appendChild(document.createElement('hr'));return;}
    node=document.createElement(heading?'h'+heading[1].length:line.startsWith('> ')?'blockquote':'p');inlineMarkdown(node,heading?heading[2]:line.replace(/^> /,''));root.appendChild(node);
  });
}
function setNoteMode(){
  $('tasks-form').classList.remove('note-read-mode');$('task-text').hidden=false;$('note-preview').hidden=true;
  if($('task-kind').value==='note')$('note-editor-heading').textContent=noteTitle({text:$('task-text').value})||'新笔记';
  window.fitNoteDocument();
}
for(const button of document.querySelectorAll('[data-note-insert]'))button.addEventListener('click',()=>{setNoteMode(false);const input=$('task-text'),start=input.selectionStart,end=input.selectionEnd;input.setRangeText(button.dataset.noteInsert,start,end,'end');input.focus();saveNoteDraft();window.fitNoteDocument();});
$('notes-google-login').addEventListener('click',()=>{if(state?.cloud?.email){tab('settings');for(let node=$('cloud-login');node;node=node.parentElement)if(node.tagName==='DETAILS')node.open=true;$('cloud-login').scrollIntoView({block:'center'});}else cloudCall('cloudLogin');});
$('notes-sync').addEventListener('click',()=>{if(!state?.cloud?.email){showToast('请先登录 Google');return;}if(!$('tasks-form').hidden){showToast('先返回笔记列表再同步');return;}if(confirm('同步到 Google 账号：'+state.cloud.email+'\n同步位置：'+(state.cloud.notesFolder?.connected?state.cloud.notesFolder.name:'原隐藏应用数据区')+'\n上传已保存的笔记正文、文件夹、标签和置顶，合并云端修改及删除记录。连接文件夹时会自动导入目录及子目录的 .md，不改动原文件；首次需额外 Drive 只读授权。并发冲突保留副本；不上传待办、闹钟、草稿或密钥。'))cloudCall('cloudAction','notes','');});
$('note-import').addEventListener('click',()=>{if(nativeMode&&typeof Native.noteImport==='function')Native.noteImport();else showToast('请在安卓安装版导入 UTF-8 Markdown 文件');});
$('notes-sync-cancel').addEventListener('click',()=>cloudCall('cloudCancel'));
$('notes-restore-local').addEventListener('click',()=>{if(!nativeMode||typeof Native.noteRestoreBeforeSync!=='function'){showToast('请在安卓安装版使用');return;}if(!confirm('将上次同步前的笔记作为新的恢复副本加入本机，保留现有内容。继续？'))return;const error=Native.noteRestoreBeforeSync();$('notes-restore-status').textContent=error||'已找回笔记副本，请在列表中查看';});
$('note-export').addEventListener('click',()=>{if(!flushNotebookNote())return;const title=$('task-text').value.split('\n')[0].replace(/^#+\s*/, '').slice(0,60)||'未命名笔记';if(nativeMode&&typeof Native.noteExport==='function'){Native.noteExport(title,$('task-text').value);return;}const url=URL.createObjectURL(new Blob([$('task-text').value],{type:'text/markdown;charset=utf-8'}));const a=document.createElement('a');a.href=url;a.download=title+'.md';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);});
window.addEventListener('pagehide',()=>flushNotebookNote());document.addEventListener('visibilitychange',()=>{if(document.hidden)flushNotebookNote();});
renderNotebook();

$('note-screenshot').addEventListener('click',()=>{if(nativeMode&&typeof Native.noteScreenshot==='function')Native.noteScreenshot($('note-screenshot').dataset.id);});

$('notes-folder-pick').addEventListener('click',()=>{if(!state?.cloud?.email){showToast('请先登录Google');return;}cloudCall('cloudAction','notes-folder-pick','');});
$('notes-folder-unlink').addEventListener('click',()=>{if(confirm('断开当前文件夹？云端文件保留，下次同步将使用原隐藏应用数据区。'))cloudCall('cloudAction','notes-folder-unlink','');});

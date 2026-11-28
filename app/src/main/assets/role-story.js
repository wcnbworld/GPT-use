(() => {
  'use strict';
  const $=id=>document.getElementById('role-story-'+id),dialog=$('dialog');
  if(!dialog)return;
  let revision=0,saved='',dirty=false,older=false,running=false,loaded=false,nextBefore=0,historyDirty=true;
  const chapterNodes=new Map();
  const chapters=new Map();
  const native=window.Native;
  const fields=()=>({seed:$('seed').value,current:$('current').value,enabled:$('enabled').checked,intervalHours:Number($('interval').value)});
  const stamp=value=>value?new Date(value).toLocaleString('zh-CN',{hour12:false}):'暂无';
  function editState(){dirty=JSON.stringify(fields())!==saved;$('draft').textContent=dirty?'有未保存的修改':'已保存';$('save').disabled=!dirty;}
  function command(value){if(!native?.storyCommand)throw new Error('请在安卓版本中使用');const error=native.storyCommand(JSON.stringify(value));if(error)throw new Error(error);}
  function renderHistory(){
    $('older').hidden=!older;
    if(!historyDirty)return;
    historyDirty=false;
    const container=$('chapters'),edge=dialog.getBoundingClientRect();
    const anchor=[...container.children].find(node=>node.tagName==='DETAILS'&&node.getBoundingClientRect().bottom>edge.top&&node.getBoundingClientRect().top<edge.bottom);
    const anchorTop=anchor?.getBoundingClientRect().top;
    const rows=[...chapters.values()].sort((a,b)=>b.id-a.id);
    container.querySelector('[data-empty-story]')?.remove();
    if(!rows.length){const p=document.createElement('p');p.dataset.emptyStory='';p.textContent='还没有章节，保存底稿后可以开始续写。';container.append(p);return;}
    rows.forEach((row,index)=>{
      let nodes=chapterNodes.get(row.id);
      if(!nodes){const article=document.createElement('details'),title=document.createElement('summary'),time=document.createElement('p'),body=document.createElement('p');time.className='role-story-chapter-date';article.dataset.chapterId=String(row.id);article.append(title,time,body);nodes={article,title,time,body};chapterNodes.set(row.id,nodes);}
      const title='第'+row.id+'章 · '+row.title,date=stamp(row.at);
      if(nodes.title.textContent!==title)nodes.title.textContent=title;
      if(nodes.time.textContent!==date)nodes.time.textContent=date;
      if(nodes.body.textContent!==row.content)nodes.body.textContent=row.content;
      if(container.children[index]!==nodes.article)container.insertBefore(nodes.article,container.children[index]||null);
    });
    if(anchor?.isConnected)dialog.scrollTop+=anchor.getBoundingClientRect().top-anchorTop;
  }
  function load(before=0){
    if(!dialog.open)return;
    try{
      if(!native?.storySnapshot)throw new Error('请在安卓版本中使用角色故事');
      const state=JSON.parse(native.storySnapshot(before));if(state.error)throw new Error(state.error);
      const value={seed:state.seed||'',current:state.current||'',enabled:state.enabled!==false,intervalHours:state.intervalHours||24};
      if(!dirty){if($('seed').value!==value.seed)$('seed').value=value.seed;if($('current').value!==value.current)$('current').value=value.current;$('enabled').checked=value.enabled;$('interval').value=String(value.intervalHours);revision=state.revision;saved=JSON.stringify(fields());}
      else if(saved===JSON.stringify(value))revision=state.revision;
      $('reload').hidden=!dirty||revision===state.revision;
      running=Boolean(state.running);const queued=Boolean(state.queued);$('write').disabled=running||queued;$('write').textContent=running?'正在续写…':queued?'等待空闲…':'现在续写';$('cancel-queued').hidden=!queued;
      $('status').textContent=(running?'正在续写角色故事':state.status||'先填写故事底稿')+'\n上次新增：'+stamp(state.lastAt)+(state.enabled&&state.seed?'\n下次检查：'+stamp(state.nextAt):'');
      $('summary').textContent=state.summary||'后续会随着章节积累剧情梗概。';
      const incoming=state.chapters||[];
      let previousHead=0;for(const id of chapters.keys())previousHead=Math.max(previousHead,id);
      const lowest=incoming.length?Math.min(...incoming.map(row=>row.id)):0;
      if(!loaded||before||!chapters.size||(previousHead&&lowest>previousHead+1)){older=Boolean(state.older);nextBefore=older?lowest:0;}
      for(const row of incoming){if(JSON.stringify(chapters.get(row.id))!==JSON.stringify(row)){chapters.set(row.id,row);historyDirty=true;}}
      loaded=true;
      renderHistory();editState();
    }catch(error){$('status').textContent=error.message||String(error);}
  }
  $('open').addEventListener('click',()=>{dialog.showModal();load();});
  $('close').addEventListener('click',()=>dialog.close());
  for(const name of ['seed','current','enabled','interval'])$(name).addEventListener('input',editState);
  $('form').addEventListener('submit',event=>{event.preventDefault();try{command({operation:'save',expectedRevision:revision,...fields()});dirty=false;load();}catch(error){$('status').textContent=error.message;}});
  $('reload').addEventListener('click',()=>{dirty=false;load();});
  $('from-persona').addEventListener('click',()=>{try{if(!native?.personaSnapshot)throw new Error('请在安卓版本中使用');const persona=JSON.parse(native.personaSnapshot());if(!persona.sections?.base)throw new Error('当前没有可填入的角色设定');if($('seed').value.trim()&&!confirm('用现有人设替换尚未保存的底稿内容？'))return;$('seed').value=persona.sections.base;editState();}catch(error){$('status').textContent=error.message;}});
  $('write').addEventListener('click',()=>{if(dirty){$('status').textContent='请先保存故事设置，再续写';return;}try{command({operation:'write'});load();}catch(error){$('status').textContent=error.message;}});
  $('cancel-queued').addEventListener('click',()=>{try{command({operation:'cancelQueued'});load();}catch(error){$('status').textContent=error.message;}});
  $('export').addEventListener('click',()=>{if(!native?.storyExport){$('status').textContent='请在安卓版本中导出';return;}native.storyExport();});
  $('cloud-sync')?.addEventListener('click',()=>{if(!native?.cloudAction){$('status').textContent='请在安卓版本中同步角色故事';return;}if(dirty){$('status').textContent='请先保存故事设置，再同步到云端';return;}$('status').textContent='正在同步角色故事到 Google Drive…';native.cloudAction('story','');});
  $('older').addEventListener('click',()=>{if(nextBefore)load(nextBefore);});
  setInterval(()=>{if(dialog.open&&document.visibilityState==='visible')load();},5000);
  const previousNoteBack=window.handleNoteBack;
  window.handleNoteBack=()=>{if(dialog.open){dialog.close();return true;}return previousNoteBack?.()||false;};
  window.addEventListener('focus',()=>{if(dialog.open)load();});
})();

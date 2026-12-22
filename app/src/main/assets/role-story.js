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
  $('import')?.addEventListener('click',()=>{if(!native?.storyImport){$('status').textContent='请在安卓版本中导入';return;}if(!confirm('导入 .md / .json 全稿会覆盖当前本机全部章节，建议先导出备份。确定继续？'))return;native.storyImport();});
  $('cloud-replace')?.addEventListener('click',()=>{if(!native?.cloudAction){$('status').textContent='请在安卓版本中操作';return;}if(!confirm('用 Google Drive 上最新的故事文件覆盖本机全部章节、底稿和当前剧情？'))return;$('status').textContent='正在从 Google Drive 覆盖本机故事…';native.cloudAction('story-replace','');});
  $('reset')?.addEventListener('click',()=>{
    if(!confirm('确定清空全部章节、当前剧情和梗概并重新开始？\n（点击“确定”会保留当前故事底稿，并同步清空置顶笔记）'))return;
    try{command({operation:'reset',keepSeed:true});chapters.clear();chapterNodes.clear();$('chapters').replaceChildren();dirty=false;loaded=false;historyDirty=true;load();}
    catch(error){$('status').textContent=error.message||String(error);}
  });
  $('export').addEventListener('click',()=>{if(!native?.storyExport){$('status').textContent='请在安卓版本中导出';return;}native.storyExport();});
  $('cloud-sync')?.addEventListener('click',()=>{if(!native?.cloudAction){$('status').textContent='请在安卓版本中同步角色故事';return;}if(dirty){$('status').textContent='请先保存故事设置，再同步到云端';return;}$('status').textContent='正在同步角色故事到 Google Drive…';native.cloudAction('story','');});
  $('older').addEventListener('click',()=>{if(nextBefore)load(nextBefore);});
  setInterval(()=>{if(dialog.open&&document.visibilityState==='visible')load();},5000);
  const previousNoteBack=window.handleNoteBack;
  window.handleNoteBack=()=>{if(dialog.open){dialog.close();return true;}return previousNoteBack?.()||false;};
  window.addEventListener('focus',()=>{if(dialog.open)load();});

  const fullDialog=$('full-dialog');
  let fullData=null,fullDesc=false,fullMarkdown='';
  function buildFullMarkdown(data,desc){
    const lines=['# 角色故事（虚构）'];
    if(data.seed?.trim())lines.push('','## 故事底稿','',data.seed.trim());
    if(data.current?.trim())lines.push('','## 当前剧情','',data.current.trim());
    const rows=[...(data.chapters||[])].sort((a,b)=>desc?b.id-a.id:a.id-b.id);
    for(const row of rows){
      lines.push('','## 第'+row.id+'章 · '+(row.title||''),stamp(row.at),'',(row.content||'').trim());
    }
    return lines.join('\n');
  }
  function renderFull(){
    if(!fullData||!fullDialog)return;
    const rows=[...(fullData.chapters||[])].sort((a,b)=>fullDesc?b.id-a.id:a.id-b.id);
    const totalChars=rows.reduce((sum,row)=>sum+(row.content||'').replace(/\s+/g,'').length,0);
    $('full-meta').textContent='共 '+rows.length+' 章 · 约 '+totalChars+' 字 · 更新：'+stamp(fullData.lastAt);
    $('full-order').textContent=fullDesc?'倒序（最新章起）':'正序（第1章起）';
    fullMarkdown=buildFullMarkdown(fullData,fullDesc);
    const jump=$('full-jump');
    jump.replaceChildren();
    const defOpt=document.createElement('option');defOpt.value='';defOpt.textContent='跳转章节…';jump.append(defOpt);
    for(const row of rows){
      const opt=document.createElement('option');opt.value=String(row.id);opt.textContent='第'+row.id+'章 · '+(row.title||'');jump.append(opt);
    }
    const body=$('full-body');
    body.replaceChildren();
    if(fullData.seed?.trim()){
      const sec=document.createElement('details');sec.className='role-story-full-aside';
      const sum=document.createElement('summary');sum.textContent='故事底稿（固定设定）';
      const p=document.createElement('p');p.textContent=fullData.seed.trim();
      sec.append(sum,p);body.append(sec);
    }
    if(fullData.current?.trim()){
      const sec=document.createElement('section');sec.className='role-story-full-current';
      const h=document.createElement('h3');h.textContent='当前剧情';
      const p=document.createElement('p');p.textContent=fullData.current.trim();
      sec.append(h,p);body.append(sec);
    }
    if(!rows.length){
      const p=document.createElement('p');p.className='role-story-full-empty';p.textContent='还没有已生成的章节。';body.append(p);
      return;
    }
    for(const row of rows){
      const sec=document.createElement('section');sec.className='role-story-full-chapter';sec.id='role-story-full-ch-'+row.id;
      const h=document.createElement('h3');h.textContent='第'+row.id+'章 · '+(row.title||'');
      const time=document.createElement('p');time.className='role-story-chapter-date';time.textContent=stamp(row.at);
      sec.append(h,time);
      const paras=(row.content||'').trim().split(/\n\s*\n+/);
      for(const para of paras){
        const text=para.trim();if(!text)continue;
        const p=document.createElement('p');p.textContent=text;sec.append(p);
      }
      body.append(sec);
    }
  }
  function openFull(){
    if(!fullDialog)return;
    const tip=$('full-tip');tip.hidden=true;tip.textContent='';
    try{
      if(native?.storyFullManuscript){
        const parsed=JSON.parse(native.storyFullManuscript());
        if(parsed.error)throw new Error(parsed.error);
        fullData=parsed;
      }else{
        fullData={seed:$('seed').value,current:$('current').value,lastAt:0,chapters:[...chapters.values()]};
      }
      if(!fullDialog.open)fullDialog.showModal();
      renderFull();
      fullDialog.scrollTop=0;
    }catch(error){
      if(!fullDialog.open)fullDialog.showModal();
      tip.hidden=false;tip.textContent=error.message||String(error);
    }
  }
  $('full-open')?.addEventListener('click',openFull);
  $('full-close')?.addEventListener('click',()=>fullDialog?.close());
  $('full-order')?.addEventListener('click',()=>{fullDesc=!fullDesc;renderFull();fullDialog.scrollTop=0;});
  $('full-top')?.addEventListener('click',()=>{if(fullDialog)fullDialog.scrollTop=0;});
  $('full-bottom')?.addEventListener('click',()=>{if(fullDialog)fullDialog.scrollTop=fullDialog.scrollHeight;});
  $('full-jump')?.addEventListener('change',event=>{
    const id=event.target.value;if(!id)return;
    const el=document.getElementById('role-story-full-ch-'+id);
    if(el)el.scrollIntoView({behavior:'smooth',block:'start'});
  });
  $('full-export')?.addEventListener('click',()=>{if(!native?.storyExport){const tip=$('full-tip');tip.hidden=false;tip.textContent='请在安卓版本中导出';return;}native.storyExport();});
  $('full-copy')?.addEventListener('click',async()=>{
    const tip=$('full-tip');tip.hidden=false;
    try{
      if(navigator.clipboard?.writeText){await navigator.clipboard.writeText(fullMarkdown);}
      else{const ta=document.createElement('textarea');ta.value=fullMarkdown;ta.style.position='fixed';ta.style.opacity='0';document.body.append(ta);ta.select();document.execCommand('copy');ta.remove();}
      tip.textContent='已复制全稿（约 '+fullMarkdown.length+' 字符）';
    }catch(err){tip.textContent='复制失败，可使用「导出 .md」';}
  });
  const previousStoryBack=window.handleNoteBack;
  window.handleNoteBack=()=>{if(fullDialog?.open){fullDialog.close();return true;}return previousStoryBack?.()||false;};
})();

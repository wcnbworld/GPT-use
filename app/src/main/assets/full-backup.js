(() => {
  const panel=document.getElementById('full-backup-panel');
  if(!panel)return;
  const status=document.getElementById('full-backup-status');
  const stamp=value=>value?new Date(value).toLocaleString('zh-CN',{hour12:false}):'暂无';
  function load(){try{
    if(!window.Native?.fullBackupStatus){status.textContent='请在安卓版本中使用完整备份';return;}
    const state=JSON.parse(window.Native.fullBackupStatus());
    status.textContent='上次备份：'+stamp(state.exportedAt)+'\n上次导入：'+stamp(state.importedAt)+'\n导入来源日期：'+stamp(state.sourceCreatedAt)+(state.lastError?'\n'+state.lastError:'');
  }catch(e){status.textContent='备份记录暂不可读';}}
  for(const [id,mode] of [['full-backup-export','export'],['full-backup-import','import']])
    document.getElementById(id).addEventListener('click',()=>{if(window.Native?.fullBackupOpen)window.Native.fullBackupOpen(mode);else status.textContent='请在安卓版本中使用完整备份';});
  panel.addEventListener('toggle',load);window.addEventListener('focus',load);load();
})();

'use strict';
(()=>{
  const byId=id=>document.getElementById(id);
  window.renderApiSchemes=value=>{
    const data=value||{active:0,pending:-1,slots:[]},slots=data.slots||[];
    byId('api-scheme-summary').textContent='当前：'+(slots[data.active]?.name||'方案1');
    byId('api-scheme-status').textContent=data.pending>=0?'本次回复结束后切换为 '+(slots[data.pending]?.name||'另一方案'):(data.status||'先保存两套接口，再使用桌面小部件切换');
    for(let n=0;n<2;n++){
      const row=slots[n],input=byId('api-scheme-name-'+n),name=row?.name||'方案'+(n+1);
      if(input.dataset.saved!==name){input.dataset.saved=name;input.value=name;}
      byId('api-scheme-detail-'+n).textContent=row?.saved?('聊天：'+row.dailyModel+' · 一起看：'+row.watchModel+' · '+new Date(row.at).toLocaleString()):'尚未保存';
      document.querySelector('[data-scheme-switch="'+n+'"]').disabled=!row?.saved||(data.pending<0&&data.active===n);
      document.querySelector('[data-scheme-save="'+n+'"]').disabled=data.pending>=0;
    }
  };
  function change(operation,slot){
    if(!nativeMode||typeof Native.apiSchemeChange!=='function'){showToast('请在新版安卓软件中使用接口方案');return;}
    const send=()=>{
      try{
        const result=Native.apiSchemeChange(JSON.stringify({operation,slot,name:byId('api-scheme-name-'+slot).value.trim()}));
        if(result){showToast(result);return;}refresh();showToast(operation==='save'?'接口方案已保存':'已提交切换；正在回复时会等待完成');
      }catch{showToast('接口方案操作失败，请重试');}
    };
    if(operation==='save'&&!confirm('将已保存的聊天、一起看和搜索接口保存为此方案？'))return;
    send();
  }
  document.querySelectorAll('[data-scheme-save]').forEach(button=>button.addEventListener('click',()=>change('save',Number(button.dataset.schemeSave))));
  document.querySelectorAll('[data-scheme-switch]').forEach(button=>button.addEventListener('click',()=>change('switch',Number(button.dataset.schemeSwitch))));
  window.renderApiSchemes();
})();

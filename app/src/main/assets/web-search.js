'use strict';
(()=>{
  const node=id=>document.getElementById(id);let signature='';
  function provider(){
    const backend=node('web-search-backend').value;node('web-search-tavily').hidden=backend!=='tavily';
  }
  window.renderWebSearch=value=>{
    const state=value||{enabled:false,backend:'deepseek',mode:'auto',status:'联网搜索未开启',sources:[]};
    const config=JSON.stringify([state.enabled,state.backend,state.mode,state.hasKey]);
    if(config!==signature){signature=config;node('web-search-enabled').checked=!!state.enabled;node('web-search-backend').value=state.backend||'deepseek';node('web-search-mode').value=state.mode||'auto';node('web-search-key').value='';}
    node('web-search-summary').textContent=state.enabled?'已开启 · '+(state.backend==='google'?'Gemini':state.backend==='deepseek'?'DeepSeek':state.backend==='tavily'?'Tavily':state.backend==='doubao-plugin'?'豆包插件':'豆包Custom'):'已关闭';
    node('web-search-status').textContent=state.status||'等待搜索请求';
    node('web-search-key-status').textContent=state.hasKey?'搜索Key已加密保存；留空保留。':'尚未保存Tavily搜索Key。';
    const list=node('web-search-sources');list.replaceChildren();
    for(const [i,item] of (state.sources||[]).slice(0,5).entries()){
      const row=document.createElement('p');let host='';try{host=new URL(item.url).hostname;}catch{}row.textContent='['+(i+1)+'] '+(item.title||'网页来源')+(host?' · '+host:'');list.appendChild(row);
    }
    if(!list.children.length)list.textContent='暂无搜索来源';
    const suggestion=(state.sources||[]).find(item=>typeof item.search_suggestions==='string')?.search_suggestions;
    if(suggestion){
      const frame=document.createElement('iframe');frame.title='Google 搜索建议';
      frame.setAttribute('sandbox','allow-popups allow-popups-to-escape-sandbox');
      frame.setAttribute('referrerpolicy','no-referrer');frame.style.cssText='border:0;width:100%;height:180px';
      frame.srcdoc='<meta http-equiv="Content-Security-Policy" content="default-src \'none\'; style-src \'unsafe-inline\'; img-src https://www.google.com https://www.gstatic.com; base-uri \'none\'; form-action \'none\'">'+suggestion;list.appendChild(frame);
    }provider();
  };
  node('web-search-backend').addEventListener('change',provider);
  node('web-search-form').addEventListener('submit',event=>{
    event.preventDefault();
    if(!nativeMode||typeof Native.searchConfigure!=='function'){showToast('联网搜索请在安卓安装版使用；浏览器不保存搜索Key');return;}
    try{
      const error=Native.searchConfigure(JSON.stringify({enabled:node('web-search-enabled').checked,backend:node('web-search-backend').value,mode:node('web-search-mode').value,key:node('web-search-key').value}));
      if(error){showToast(error);return;}node('web-search-key').value='';signature='';applyNative(nativeSnapshot());showToast('联网搜索设置已保存');
    }catch{showToast('搜索设置保存失败，输入保留，请重试');}
  });
  node('web-search-clear-key').addEventListener('click',()=>{
    if(!nativeMode||typeof Native.searchClearKey!=='function'){showToast('此操作请在安卓安装版使用');return;}
    if(!confirm('移除本机Tavily搜索Key并关闭联网搜索？DeepSeek和豆包模型Key保留。'))return;
    try{const error=Native.searchClearKey();if(error){showToast(error);return;}signature='';applyNative(nativeSnapshot());showToast('Tavily搜索Key已移除');}catch{showToast('移除失败，请重试');}
  });
  window.renderWebSearch();
})();

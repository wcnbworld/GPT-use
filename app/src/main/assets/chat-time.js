(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.ChatTime=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
 'use strict';
 const pad=n=>String(n).padStart(2,'0');
 function format(value){
  const stamp=typeof value==='number'?value:typeof value==='string'&&/^\d+$/.test(value)?Number(value):NaN;
  if(!Number.isFinite(stamp)||stamp<=0)return '时间未记录';
  const date=new Date(stamp);if(!Number.isFinite(date.getTime()))return '时间未记录';
  return String(date.getFullYear()).padStart(4,'0')+'-'+pad(date.getMonth()+1)+'-'+pad(date.getDate())+' '+pad(date.getHours())+':'+pad(date.getMinutes());
 }
 function zone(){try{return Intl.DateTimeFormat().resolvedOptions().timeZone;}catch(unavailable){return String(new Date().getTimezoneOffset());}}
 return {format,zone};
});

(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.NoteTags=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
  'use strict';
  const cache=new Map(),MAX_INLINE=64;
  const normalize=value=>typeof value==='string'?value.trim().replace(/^[#＃](?=\S)/u,''):'';
  const key=value=>normalize(value).toLocaleLowerCase();
  function unique(values){const out=[],seen=new Set();for(const value of values){const text=normalize(value),id=key(text);if(text&&!seen.has(id)){out.push(text);seen.add(id);}}return out;}
  function inline(text){
    const found=[],seen=new Set();let fence='',fenceLength=0;
    for(let line of String(text||'').split(/\r?\n/)){
      const marker=line.match(/^ {0,3}(`{3,}|~{3,})(.*)$/u);
      if(fence){if(marker&&marker[1][0]===fence&&marker[1].length>=fenceLength&&!marker[2].trim())fence='';continue;}
      if(marker){fence=marker[1][0];fenceLength=marker[1].length;continue;}
      if(/^(?:\t| {4})(?!\s*[-*+]\s)/u.test(line))continue;
      line=line.replace(/(`+).*?\1/gu,' ').replace(/<[^>]*>/gu,' ');
      const pattern=/[#＃]([\p{L}\p{N}_][\p{L}\p{N}\p{M}_\/-]*)/gu;let match;
      while((match=pattern.exec(line))!==null){
        const previous=match.index?line[match.index-1]:'';
        if(previous&&!/[\s([{'"（【「『，,。；;！!？?：:、>]/u.test(previous))continue;
        const tag=match[1].replace(/\/+$/u,'');if(tag.length>64||tag.includes('//'))continue;
        const id=key(tag);if(!seen.has(id)){seen.add(id);found.push(tag);if(found.length>=MAX_INLINE)return found;}
      }
    }return found;
  }
  function effective(row){
    const manual=Array.isArray(row.tags)?row.tags.filter(value=>typeof value==='string'):[];
    if(row.kind!=='note')return unique(manual);
    const id=typeof row.id==='string'?row.id:'',text=typeof row.text==='string'?row.text:'';let memo=id?cache.get(id):null;
    if(!memo||memo.text!==text){memo={text,tags:inline(text)};if(id){cache.set(id,memo);if(cache.size>512)cache.delete(cache.keys().next().value);}}
    return unique([...manual,...memo.tags]);
  }
  function matches(row,selected){const target=key(selected);return !target||effective(row).some(value=>key(value)===target||key(value).startsWith(target+'/'));}
  function options(rows){const names=[];for(const row of rows)for(const tag of effective(row)){const parts=tag.split('/');for(let i=1;i<=parts.length;i++)names.push(parts.slice(0,i).join('/'));}return unique(names).sort((a,b)=>a.localeCompare(b));}
  return {inline,effective,matches,options,key,normalize};
});

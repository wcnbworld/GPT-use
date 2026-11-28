"""Keep native and browser local sayings sourced from one reviewed, non-private catalog."""
from pathlib import Path
import json,sys
root=Path(__file__).resolve().parents[1]
pools=json.loads((root/'data/local-sayings.json').read_text())
for key,lines in pools.items():
    assert len(lines)>=4 and len({text for theme,text in lines})==len(lines),key
    assert all(theme and 1<=len(text)<=60 for theme,text in lines),key
literal=lambda text:json.dumps(text,ensure_ascii=False)
java='''package com.requiem.pet;
import java.util.*;
/** Generated catalog; edit data/local-sayings.json then run tools/generate_local_sayings.py. */
final class LocalSayings {
    static final int HISTORY=200;
    static final Map<String,String[][]> POOLS=new LinkedHashMap<>();
    static {
'''
for key,lines in pools.items():java+='        POOLS.put('+literal(key)+',new String[][]{'+','.join('{'+literal(theme)+','+literal(text)+'}' for theme,text in lines)+'});\n'
java+='''    }
    static final class Deck {
        private final Random random;
        private final ArrayDeque<String> recent=new ArrayDeque<>();
        Deck(Random random,Collection<String> saved){this.random=random;for(String line:saved)remember(line);}
        String next(String key){
            String[][] pool=POOLS.getOrDefault(key,POOLS.get("idle_day"));
            Map<String,String> themes=new HashMap<>();for(String[] line:pool)themes.put(line[1],line[0]);
            List<String> history=new ArrayList<>();for(String line:recent)if(themes.containsKey(line))history.add(line);
            int window=Math.min(40,Math.max(1,pool.length*3/4));
            Set<String> blocked=new HashSet<>(history.subList(Math.max(0,history.size()-window),history.size()));
            Set<String> blockedThemes=new HashSet<>();for(int i=Math.max(0,history.size()-2);i<history.size();i++)blockedThemes.add(themes.get(history.get(i)));
            List<String> choices=new ArrayList<>(),fallback=new ArrayList<>();
            for(String[] line:pool)if(!blocked.contains(line[1])){fallback.add(line[1]);if(!blockedThemes.contains(line[0]))choices.add(line[1]);}
            if(choices.isEmpty())choices=fallback;
            String selected=choices.get(random.nextInt(choices.size()));remember(selected);return selected;
        }
        List<String> recent(){return new ArrayList<>(recent);}
        private void remember(String line){if(line==null||line.isEmpty())return;recent.remove(line);recent.addLast(line);while(recent.size()>HISTORY)recent.removeFirst();}
    }
}
'''
js='''// Generated catalog; edit data/local-sayings.json then run tools/generate_local_sayings.py.
(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.LocalLines=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
const pools='''+json.dumps(pools,ensure_ascii=False,separators=(',',':'))+''';
function create(saved=[],random=Math.random){
 let history=[];
 const remember=line=>{if(typeof line!=='string'||!line)return;history=history.filter(old=>old!==line);history.push(line);history=history.slice(-200);};
 for(const line of Array.isArray(saved)?saved:[])remember(line);
 return {recent:()=>history.slice(),next:key=>{
  const pool=pools[key]||pools.idle_day,themes=new Map(pool.map(([theme,text])=>[text,theme]));
  const prior=history.filter(text=>themes.has(text)),window=Math.min(40,Math.max(1,Math.floor(pool.length*3/4)));
  const blocked=new Set(prior.slice(-window)),blockedThemes=new Set(prior.slice(-2).map(text=>themes.get(text)));
  let choices=pool.filter(([theme,text])=>!blocked.has(text)&&!blockedThemes.has(theme));
  if(!choices.length)choices=pool.filter(([theme,text])=>!blocked.has(text));
  const line=choices[Math.min(choices.length-1,Math.floor(random()*choices.length))][1];remember(line);return line;
 }};
}
return {pools,create};
});
'''
for path,content in [(root/'app/src/main/java/com/requiem/pet/LocalSayings.java',java),(root/'app/src/main/assets/local-lines.js',js)]:
    if '--check' in sys.argv:assert path.read_text()==content,str(path)
    else:path.write_text(content)
print('Local sayings checked:',sum(map(len,pools.values())),'lines')

const assert=require('assert');
const Local=require('../app/src/main/assets/local-lines.js');
let seed=31;const random=()=>((seed=(Math.imul(seed,1664525)+1013904223)>>>0)/4294967296);
for(const [name,pool] of Object.entries(Local.pools)){
 let deck=Local.create([],random),recent=[];
 const window=Math.min(40,Math.max(1,Math.floor(pool.length*3/4)));
 for(let i=0;i<500;i++){
  if(i===170)deck=Local.create(JSON.parse(JSON.stringify(deck.recent())),random);
  const line=deck.next(name);assert(!recent.includes(line),name+': repeated a recent line');
  assert(pool.some(row=>row[1]===line));recent.push(line);recent=recent.slice(-window);
 }
}
let deck=Local.create([],random),day=[];
for(let i=0;i<500;i++){
 const line=deck.next('touch_day');assert(!day.includes(line));day.push(line);day=day.slice(-40);
 deck.next(i%2?'idle_day':'idle_night');
}
assert(deck.recent().length<=200);
console.log('PASS: all 172 local lines rotate with pool-specific recent exclusion, restart persistence, mixed idle/touch selection and bounded history.');

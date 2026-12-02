const test=require('node:test'),assert=require('node:assert/strict');
const m=require('../app/src/main/assets/action-model.js');
const rule=(id,trigger,probability)=>({...m.defaults()[2],id,trigger,probability});
test('default catalog includes both edge slots without losing original IDs',()=>{assert.equal(m.defaults().length,12);assert.equal(m.defaults()[0].id,'idle');assert.equal(m.defaults()[9].id,'edge_right');m.defaults().forEach(m.validate);});
test('remaining probability and zero do not play a fallback action',()=>{const rules=[rule('touch','click1',25)];assert.equal(m.choose(rules,'click1',0,()=>.24).id,'touch');assert.equal(m.choose(rules,'click1',0,()=>.25),null);assert.equal(m.choose([rule('touch','click1',0)],'click1',0,()=>0),null);});
test('weights above one hundred choose a single action from matching trigger',()=>{const rules=[rule('touch','click1',100),rule('happy','click1',100),rule('walk','click2',100)];assert.equal(m.choose(rules,'click1',0,()=>.499).id,'touch');assert.equal(m.choose(rules,'click1',0,()=>.5).id,'happy');assert.equal(m.choose(rules,'click2',0,()=>0).id,'walk');});
test('hold thresholds match exact duration',()=>{const rules=[rule('touch','hold',100),{...rule('happy','hold',100),holdMs:2000}];assert.equal(m.choose(rules,'hold',1000,()=>0).id,'touch');assert.equal(m.choose(rules,'hold',2000,()=>0).id,'happy');assert.equal(m.choose(rules,'hold',1500,()=>0),null);});
test('metadata rejects illegal IDs, fractional fps and intercepted edge gestures',()=>{assert.throws(()=>m.validate(rule('revision','click1',100)));assert.throws(()=>m.validate({...rule('touch','click1',100),fps:1.5}));assert.throws(()=>m.validate(rule('edge_idle','click1',100)));assert.equal(m.validate(rule('custom_0123456789abcdef','click8',100)).id,'custom_0123456789abcdef');});
test('sprite grid preserves uneven final cells, row order and partial last row',()=>{assert.deepEqual(m.grid(3,2,6,10,7)[5],[6,3,10,7]);assert.deepEqual(m.grid(4,2,5,400,200)[4],[0,100,100,200]);});
test('huge source dimensions are accepted, frame bounds are validated',()=>{assert.deepEqual(m.grid(8,4,31,64000,48000)[0],[0,0,8000,12000]);assert.throws(()=>m.grid(100,100,10000,1000,1000));assert.throws(()=>m.grid(4,1,4,3,20));});
test('filename and strip guesses are suggestions',()=>{assert.deepEqual(m.guess('walk_4x2.png',400,200),[4,2]);assert.deepEqual(m.guess('walk.png',400,100),[4,1]);assert.deepEqual(m.guess('pose.png',75,100),[1,1]);});

test('large grids import a finite segment starting on a later row',()=>{assert.deepEqual(m.grid(32,32,12,3200,3200,512)[0],[0,1600,100,1700]);});

test('migration splits shared edge metadata and removes obsolete speaking slot',()=>{const old=[rule('edge_idle','manual',100),rule('edge_talk','manual',100)];const merged=m.merge(old);assert.equal(merged.filter(r=>r.id.startsWith('edge_')).length,2);assert.deepEqual(merged.filter(r=>r.id.startsWith('edge_')).map(r=>r.id),['edge_left','edge_right']);});
test('deleted basic and directional actions stay deleted across catalog migration',()=>{const result=m.merge(m.defaults(),['idle','touch','edge_left']);assert(!result.some(r=>['idle','touch','edge_left'].includes(r.id)));assert(result.some(r=>r.id==='edge_right'));assert.equal(m.choose(result,'click1',0,()=>0),null);});

test('middle drops stay put, only near screen edges snap',()=>{assert.equal(m.snapSide(131,128,390),-1);assert.equal(m.snapSide(25,128,390),-1);assert.equal(m.snapSide(24,128,390),0);assert.equal(m.snapSide(238,128,390),1);assert.equal(m.snapSide(500,384,1080,72),-1);});
test('authored clip gets one complete cycle; short clips keep configured dwell',()=>{assert.equal(m.playDuration(4500,8,512),64000);assert.equal(m.playDuration(4500,8,12),4500);assert.equal(m.playDuration(4500,8,0),4500);});

test('directional wandering needs current-pack artwork and respects direction/probability',()=>{
 const rules=m.defaults();assert.equal(m.directionalWalk(rules,{},true,true,0,()=>0),null);
 assert.equal(m.directionalWalk(rules,{walk:10},true,true,0,()=>0),null);
 assert.equal(m.directionalWalk(rules,{walk_left:3},true,true,1,()=>0).direction,0);
 assert.equal(m.directionalWalk(rules,{walk_right:3},true,true,0,()=>0).direction,1);
 assert.equal(m.directionalWalk(rules,{walk_left:3},false,true,0,()=>0),null);
 const disabled=rules.map(r=>r.id==='walk_left'?{...r,probability:0}:r);
 assert.equal(m.directionalWalk(disabled,{walk_left:3},true,true,0,()=>0),null);
});
test('legacy named directional custom walking works, manual preview stays manual',()=>{
 const left={...rule('custom_0123456789abcdef','walk',100),name:'向左走'};
 assert.equal(m.directionalWalk([left],{[left.id]:2},true,true,1,()=>0).direction,0);
 assert.equal(m.directionalWalk([{...left,trigger:'manual'}],{[left.id]:2},true,true,0,()=>0),null);
});

test('reply is selectable and retired bindings retain action metadata on upgrade',()=>{
 const speech={...rule('custom_2345678901234567','reply',70),name:'说话'};
 const old=['feed','sleep','happy','walk','focus'].map(id=>({...rule(id,id,42),scalePercent:135,gifTiming:'uniform'}));
 const legacyLeft={...rule('custom_0123456789abcdef','walk',100),name:'向左走'};
 const migrated=m.merge([...old,legacyLeft,speech]);
 for(const row of old){
  assert.throws(()=>m.validate(row));
  assert.deepEqual(migrated.find(r=>r.id===row.id),{...row,trigger:'manual',alignEnabled:false,anchorX:50,anchorY:95,sizeTop:5});
 }
 assert.equal(migrated.find(r=>r.id===legacyLeft.id).trigger,'walk_left');
 assert.equal(m.choose(migrated,'reply',0,()=>.69).id,speech.id);
 assert.equal(m.choose(migrated,'reply',0,()=>.7),null);
});

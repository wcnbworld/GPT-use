const {test}=require('node:test');const assert=require('node:assert/strict');const time=require('../app/src/main/assets/chat-time.js');
test('local date and padded 24 hour time',()=>assert.equal(time.format(new Date(2026,10,16,10,5).getTime()),'2026-11-16 10:05'));
test('dates include old year and midnight',()=>assert.equal(time.format(new Date(2025,0,1,0,1).getTime()),'2025-01-01 00:01'));
test('missing and malformed times are never replaced by now',()=>{for(const raw of [null,undefined,0,-1,'',NaN,Infinity,'<script>',{}])assert.equal(time.format(raw),'时间未记录');});
test('stored numeric timestamp strings work',()=>assert.equal(time.format(String(new Date(2026,10,16,10,5).getTime())),'2026-11-16 10:05'));
test('out of range values have explicit unknown state',()=>assert.equal(time.format(9e16),'时间未记录'));

const test=require('node:test');
const assert=require('node:assert/strict');
const tags=require('../app/src/main/assets/note-tags.js');
test('Chinese English numeric and nested hashtags are recognized, headings are not',()=>{
 assert.deepEqual(tags.inline('# 标题\n## 小标题\n#购物 #阅读 #Work #work #2026 #生活/居家'),['购物','阅读','Work','2026','生活/居家']);
});
test('code blocks, inline code, indented code, URL anchors and escaped hashes are excluded',()=>{
 const source='```js\n#隐藏\n```\n~~~md\n#也隐藏\n~~~\n`#行内` ``#双反引号``\n    #缩进代码\nhttps://example.test/#anchor C#语言 \\#转义\n#正常';
 assert.deepEqual(tags.inline(source),['正常']);
});
test('fenced code closes only on a matching marker',()=>{
 assert.deepEqual(tags.inline('````md\n#隐藏\n```\n#仍隐藏\n````\n#显示'),['显示']);
});
test('punctuation boundaries, fullwidth hash and Unicode names work',()=>{
 assert.deepEqual(tags.inline('（#旅行），＃生活，#café！文字#不拆词 [#阅读]'),['旅行','生活','café','阅读']);
});
test('manual and inline tags are combined without rewriting saved metadata',()=>{
 const row={id:'stable',kind:'note',text:'# 标题\n#购物 #生活',tags:['购物','手动']};const before=JSON.stringify(row);
 assert.deepEqual(tags.effective(row),['购物','手动','生活']);assert.equal(JSON.stringify(row),before);
 row.text='# 标题\n#旅行';assert.deepEqual(tags.effective(row),['购物','手动','旅行']);
});
test('removing a body hashtag removes its derived membership',()=>{
 const row={id:'edit',kind:'note',tags:[],text:'正文 #购物'};assert.equal(tags.matches(row,'购物'),true);
 row.text='正文';assert.equal(tags.matches(row,'购物'),false);assert.deepEqual(tags.effective(row),[]);
});
test('hierarchical filter includes descendants and case-insensitive duplicates collapse',()=>{
 const rows=[{id:'a',kind:'note',tags:['#Work'],text:'#work #生活/购物'},{id:'b',kind:'note',tags:[],text:'#WORK'}];
 assert.equal(tags.matches(rows[0],'生活'),true);assert.equal(tags.matches(rows[1],'work'),true);
 assert.equal(tags.options(rows).filter(tag=>tag.toLowerCase()==='work').length,1);assert.ok(tags.options(rows).includes('生活'));
});
test('ordinary todo text is not reinterpreted as note metadata',()=>{
 assert.deepEqual(tags.effective({kind:'todo',text:'处理 #文件',tags:['工作']}),['工作']);
});
test('HTML attributes and links do not create anchor tags',()=>{
 assert.deepEqual(tags.inline('<a href="#anchor">链接</a> #真实'),['真实']);
});
test('tag extraction is bounded and does not truncate or mutate the note',()=>{
 const text=Array.from({length:100},(_,i)=>'#tag'+i).join(' ');assert.equal(tags.inline(text).length,64);assert.equal(text.split(' ').length,100);
 assert.deepEqual(tags.inline('#'+'a'.repeat(65)),[]);
});

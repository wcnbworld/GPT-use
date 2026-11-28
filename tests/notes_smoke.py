import re
"""Notebook UI and native-bridge simulation; this does not prove real Google OAuth/Drive access."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
    def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True);page=browser.new_page(viewport={'width':390,'height':844});errors=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        page.add_init_script('''let sample;window.calls=[];const drafts={};window.savedDrafts=drafts;
        function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.tasks={items:[{id:'a',kind:'note',text:'# 读书\\n这是 **重点** 和 [[日记]]\\n- [ ] 看完\\n<img src=x onerror=window.BAD=1>\\n#阅读 #生活/读书',tags:['读书'],folder:'生活/读书',created:1000},{id:'b',localScreenshot:true,kind:'note',text:'# 日记\\n链接到 [[生活/读书/读书]]',tags:[],folder:'生活',created:2000},{id:'t',kind:'todo',text:'买牛奶',tags:[],due:0,created:2000}]};sample.cloud={email:'person@example.test',signedIn:true,busy:false,notesStatus:'等待手动同步'};}return JSON.stringify(sample);}
        window.Native={snapshot,noteScreenshot:id=>calls.push(['screenshot',id]),thumbnail:()=>'',noteDraftRead:id=>drafts[id]||'',noteDraftWrite:(id,text)=>{if(text)drafts[id]=text;else delete drafts[id];return true;},noteSave:(id,text,tags,folder)=>{calls.push(['save',id,text,tags,folder]);if(window.failSave)return JSON.stringify({error:'存储不可用'});let row=sample.tasks.items.find(r=>r.id===id);if(!row){id='new-'+Date.now();row={id,kind:'note',created:Date.now()};sample.tasks.items.push(row);}Object.assign(row,{text,tags:tags?tags.split('，'):[],folder,updated:Date.now()});setTimeout(()=>applyNative(JSON.parse(snapshot())),0);return JSON.stringify({id,updated:Date.now()});},cloudAction:(action,file)=>{calls.push(['cloud',action,file]);sample.cloud.busy=true;sample.cloud.notesStatus='正在同步笔记';applyNative(JSON.parse(snapshot()));},cloudCancel:()=>{calls.push(['cancel']);sample.cloud.busy=false;applyNative(JSON.parse(snapshot()));},noteExport:(title,text)=>calls.push(['export',title,text]),noteRestoreBeforeSync:()=>{calls.push(['restore']);return '';}};
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/');page.locator('[data-tab=notes]').click()
        expect(page.locator('#notes-cloud-account')).to_have_text('person@example.test');expect(page.locator('#notes-state-filter')).to_be_hidden()
        page.locator('#tasks-tag-filter').select_option('阅读');expect(page.locator('#tasks-list .note-card')).to_have_count(1);page.locator('#tasks-tag-filter').select_option('')
        assert page.evaluate("Boolean(document.querySelector('#tasks-list').compareDocumentPosition(document.querySelector('#notes-sync-area')) & Node.DOCUMENT_POSITION_FOLLOWING)")
        expect(page.locator('.note-row-menu').first.locator('button').first).to_be_hidden()
        page.locator('.note-row-menu summary').first.click();expect(page.locator('.note-row-menu').first.get_by_role('button',name='置顶',exact=True)).to_be_visible();expect(page.locator('#tasks-form')).to_be_hidden();page.locator('.note-row-menu summary').first.click()
        page.locator('#tasks-list .note-card-title').filter(has_text=re.compile('^日记$')).click()
        expect(page.locator('#page-note-detail')).to_have_class('page note-document-page active');expect(page.locator('.bottom-nav')).to_be_hidden();expect(page.locator('#task-text')).to_be_visible();expect(page.locator('#note-preview')).to_be_hidden();expect(page.locator('#note-mode-edit,#note-mode-preview')).to_have_count(0)
        expect(page.locator('#note-screenshot')).to_be_visible();page.locator('#note-screenshot').click();assert page.evaluate("calls.some(c=>c[0]==='screenshot'&&c[1]==='b')")
        page.evaluate('handleNoteBack()');expect(page.locator('.bottom-nav')).to_be_visible();expect(page.locator('#page-notes')).to_have_class('page active')

        page.locator('.note-directory[data-folder="生活"]').click();expect(page.locator('.note-directory[data-folder="生活/读书"]')).to_be_visible();expect(page.locator('#tasks-list .note-card')).to_have_count(1)
        page.locator('.note-directory[data-folder="生活/读书"]').click();expect(page.locator('.note-folder-crumbs')).to_contain_text('生活');expect(page.locator('.note-folder-crumbs')).to_contain_text('读书');expect(page.locator('#tasks-list .note-card')).to_have_count(1)
        page.locator('#tasks-list .note-card-title').click();expect(page.locator('#notes-sync')).to_be_disabled()
        expect(page.locator('#note-inline-tags')).to_contain_text('#阅读');expect(page.locator('#task-text')).to_have_value(re.compile(r'^# 读书'));assert '**重点**' in page.locator('#task-text').input_value();expect(page.locator('#page-note-detail img')).to_have_count(0);assert not page.evaluate('window.BAD')
        expect(page.locator('#note-backlinks')).to_contain_text('反向链接 · 1')
        page.locator('#task-text').fill(page.locator('#task-text').input_value().replace('- [ ] 看完','- [x] 看完'));page.wait_for_timeout(1000)
        assert page.evaluate("JSON.parse(Native.snapshot()).tasks.items.find(r=>r.id==='a').text.includes('- [x] 看完')")
        page.locator('#note-backlinks').get_by_role('button',name='日记',exact=True).click();expect(page.locator('#task-text')).to_have_value(re.compile(r'^# 日记'))
        page.locator('#task-text').fill('# 日记\n已经保存的新正文');page.locator('#note-folder').fill('生活/随想');page.wait_for_timeout(1000)
        expect(page.locator('#note-autosave-status')).to_contain_text('已自动保存到本机')
        assert page.evaluate("JSON.parse(Native.snapshot()).tasks.items.find(r=>r.id==='b').folder==='生活/随想'")
        page.locator('#task-edit-cancel').click();expect(page.locator('#tasks-form')).to_be_hidden()
        page.locator('#notes-folders button').filter(has_text='全部笔记').click();page.locator('#notes-search').fill('已经保存');expect(page.locator('#tasks-list .note-card')).to_have_count(1)
        page.locator('#notes-search').fill('');page.locator('#new-note').click();page.locator('#task-text').fill('# 新笔记\n支持自动保存');page.wait_for_timeout(1000)
        assert page.evaluate("JSON.parse(Native.snapshot()).tasks.items.filter(r=>r.text?.includes('支持自动保存')).length===1")
        page.locator('#task-text').fill('# 新笔记\n再次修改');page.wait_for_timeout(1000)
        assert page.evaluate("JSON.parse(Native.snapshot()).tasks.items.filter(r=>r.text?.includes('新笔记')).length===1")
        expect(page.locator('#note-screenshot')).to_be_hidden()
        page.locator('#note-export').click();assert page.evaluate("calls.some(c=>c[0]==='export'&&c[1]==='新笔记')")
        page.evaluate('window.failSave=true');page.locator('#task-text').fill('# 新笔记\n失败时保留草稿');page.wait_for_timeout(1000)
        expect(page.locator('#note-autosave-status')).to_contain_text('草稿保留');assert page.evaluate("Object.values(window.savedDrafts).some(t=>t.includes('失败时保留草稿'))")
        page.evaluate('window.failSave=false');page.locator('#task-edit-cancel').click()
        page.on('dialog',lambda dialog:dialog.accept());page.locator('#notes-sync').click()
        assert page.evaluate("calls.some(c=>c[0]==='cloud'&&c[1]==='notes')")
        expect(page.locator('#notes-sync')).to_be_disabled();page.locator('#notes-sync-cancel').click();expect(page.locator('#notes-sync')).to_be_enabled()
        # A stale draft from before a cloud update must become a copy, not overwrite the cloud version.
        page.evaluate("window.savedDrafts['a']=JSON.stringify({text:'# 旧草稿\\n保留这段文字',tags:'读书',folder:'生活',baseUpdated:1})")
        page.locator('#tasks-list .note-card').filter(has_text='读书').locator('.note-row-menu summary').click();page.locator('#tasks-list .note-card').filter(has_text='读书').get_by_role('button',name='编辑',exact=True).click();page.wait_for_timeout(1000)
        assert page.evaluate("JSON.parse(Native.snapshot()).tasks.items.find(r=>r.id==='a').text.startsWith('# 读书')")
        assert page.evaluate("JSON.parse(Native.snapshot()).tasks.items.some(r=>r.id!=='a'&&r.text.includes('旧草稿（草稿副本）'))")
        page.locator('#task-edit-cancel').click()
        for width in [320,390,768]:
            page.set_viewport_size({'width':width,'height':900});assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
        page.set_viewport_size({'width':390,'height':844});page.screenshot(path=str(root/'artifacts/笔记库-v0.2.126.png'),full_page=True)
        page.set_viewport_size({'width':390,'height':844});page.locator('[data-task-type=note]').click();page.locator('#notes-search').fill('');page.locator('#notes-folders button').filter(has_text='全部笔记').click();page.evaluate('window.scrollTo(0,0)');page.screenshot(path=str(root/'artifacts/笔记手机界面-v0.2.155.png'))
        assert not errors,errors;browser.close();print('PASS: independent full-page editor, no mode controls, safe Markdown source, linked-note navigation, task-text edits, autosave/new-note identity/failure drafts, back-to-list, export/account-bound manual sync and narrow layouts (mock only).')
finally:server.shutdown();server.server_close()

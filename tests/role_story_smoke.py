"""Story notebook entry, isolated drafts/history, scheduling controls and safe rendering."""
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
        browser=p.chromium.launch(headless=True);page=browser.new_page(viewport={'width':390,'height':844})
        errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
        page.add_init_script('''
        let sample;window.storyCalls=[];window.storyMock={revision:1,enabled:true,intervalHours:24,seed:'离乡寻找姐姐的小雅',current:'抵达港口',summary:'刚开始的冒险',queued:false,lastAt:Date.UTC(2026,10,27),nextAt:Date.now()+86400000,status:'按周期续写',running:false,chapters:[{id:2,title:'来信',content:'<img src=x onerror=alert(1)>',at:Date.UTC(2026,10,27)}],older:true};
        window.Native={snapshot:()=>{if(!sample){sample=PetModel.create(Date.now());sample.native=true;}return JSON.stringify(sample);},thumbnail:()=>'',
          personaSnapshot:()=>JSON.stringify({sections:{base:'角色原始背景'}}),
          storySnapshot:before=>{(window.storyReads??=[]).push(before);return JSON.stringify(before?{...storyMock,chapters:[{id:1,title:'起程',content:'离开故乡',at:Date.UTC(2026,10,26)}],older:false}:storyMock);},
          storyCommand:text=>{const c=JSON.parse(text);storyCalls.push(c);if(c.operation==='write'){storyMock.queued=true;storyMock.status='已排队，等待空闲时续写';}if(c.operation==='cancelQueued'){storyMock.queued=false;storyMock.status='已取消排队';}if(c.operation==='save'){if(c.expectedRevision!==storyMock.revision)return '故事已更新，请先载入最新内容';Object.assign(storyMock,c);storyMock.revision++;}return '';},storyExport:()=>storyCalls.push({operation:'export'})};
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/');page.evaluate("tab('notes')")
        page.locator('#role-story-open').click();dialog=page.locator('#role-story-dialog');expect(dialog).to_be_visible()
        expect(dialog.locator('#role-story-seed')).to_have_value('离乡寻找姐姐的小雅');expect(dialog.locator('#role-story-interval')).to_have_value('24')
        expect(dialog.locator('#role-story-status')).to_contain_text('2026/11/27')
        dialog.locator('#role-story-chapters summary').click();expect(dialog.locator('#role-story-chapters')).to_contain_text('<img src=x onerror=alert(1)>');assert dialog.locator('img').count()==0
        dialog.locator('#role-story-older').click();expect(dialog.locator('#role-story-chapters details')).to_have_count(2)
        dialog.locator('#role-story-current').fill('正在辨认旧印章')
        dialog.locator('#role-story-write').click();expect(dialog.locator('#role-story-status')).to_contain_text('请先保存')
        dialog.locator('#role-story-save').click();assert page.evaluate("storyCalls.some(c=>c.operation==='save'&&c.current==='正在辨认旧印章'&&c.expectedRevision===1)")
        dialog.locator('#role-story-write').click();assert page.evaluate("storyCalls.some(c=>c.operation==='write')")
        expect(dialog.locator('#role-story-write')).to_have_text('等待空闲…')
        page.evaluate("window.dispatchEvent(new Event('focus'))")
        expect(dialog.locator('#role-story-cancel-queued')).to_be_visible()
        dialog.locator('#role-story-cancel-queued').click();assert page.evaluate("storyCalls.some(c=>c.operation==='cancelQueued')")
        expect(dialog.locator('#role-story-write')).to_be_enabled()
        # A new chapter must not collapse an open chapter already being read.
        page.evaluate("storyMock.chapters.unshift({id:3,title:'新的线索',content:'抵达灯塔',at:Date.UTC(2026,10,28)});storyMock.sequence=3;window.dispatchEvent(new Event('focus'))")
        assert dialog.locator('[data-chapter-id="2"]').evaluate('n=>n.open')
        # A long background gap must expose the missing middle pages again.
        page.evaluate("storyMock.chapters=Array.from({length:20},(_,i)=>({id:100-i,title:'章节'+(100-i),content:'新进展',at:Date.UTC(2026,10,29)}));storyMock.older=true;window.dispatchEvent(new Event('focus'))")
        expect(dialog.locator('#role-story-older')).to_be_visible()
        dialog.locator('#role-story-older').click();assert page.evaluate('storyReads.at(-1)')==81
        dialog.locator('#role-story-export').click();assert page.evaluate("storyCalls.some(c=>c.operation==='export')")
        dialog.locator('#role-story-seed').fill('尚未保存的底稿')
        page.evaluate("storyMock.current='后台新增剧情';storyMock.revision++;window.dispatchEvent(new Event('focus'))")
        expect(dialog.locator('#role-story-seed')).to_have_value('尚未保存的底稿');expect(dialog.locator('#role-story-reload')).to_be_visible()
        dialog.locator('#role-story-save').click();expect(dialog.locator('#role-story-status')).to_contain_text('故事已更新')
        dialog.locator('#role-story-reload').click();expect(dialog.locator('#role-story-current')).to_have_value('后台新增剧情')
        dialog.locator('#role-story-enabled').uncheck();dialog.locator('#role-story-save').click();assert page.evaluate("storyCalls.some(c=>c.operation==='save'&&c.enabled===false)")
        for width in [320,390,430]:
            page.set_viewport_size({'width':width,'height':844});assert dialog.evaluate('n=>n.scrollWidth<=n.clientWidth+1')
        assert dialog.locator('textarea').first.evaluate('n=>getComputedStyle(n).fontSize')=='15px'
        assert page.evaluate('window.handleNoteBack()') is True;expect(dialog).not_to_be_visible()
        page.locator('#role-story-open').click();expect(dialog).to_be_visible()
        # Starting from an empty timeline must still offer older pages after a long gap.
        page.reload();page.evaluate("tab('notes');storyMock.chapters=[];storyMock.older=false")
        page.locator('#role-story-open').click();expect(dialog.locator('#role-story-chapters')).to_contain_text('还没有章节')
        page.evaluate("storyMock.chapters=Array.from({length:20},(_,i)=>({id:40-i,title:'新章',content:'内容',at:Date.UTC(2026,10,29)}));storyMock.older=true;window.dispatchEvent(new Event('focus'))")
        expect(dialog.locator('#role-story-older')).to_be_visible();dialog.locator('#role-story-older').click();assert page.evaluate('storyReads.at(-1)')==21
        assert not errors,errors
        browser.close();print('PASS: fixed notebook story entry, daily controls, manual writing/export, paged chapters, dates, safe text, draft/revision protection, pause and back navigation; 320–430px layout.')
finally:
    server.shutdown();server.server_close()

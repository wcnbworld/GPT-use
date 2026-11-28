"""Advanced settings backup entry: date labels, native dispatch and phone layout."""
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
        let sample;window.backupCalls=[];window.backupState={exportedAt:Date.UTC(2026,10,26,3),importedAt:Date.UTC(2026,10,26,4),sourceCreatedAt:Date.UTC(2026,10,25,3)};
        window.Native={snapshot:()=>{if(!sample){sample=PetModel.create(Date.now());sample.native=true;}return JSON.stringify(sample);},thumbnail:()=>'',
          fullBackupStatus:()=>JSON.stringify(backupState),fullBackupOpen:mode=>backupCalls.push(mode)};
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/');page.evaluate("tab('settings')")
        panel=page.locator('#settings-category-advanced #full-backup-panel')
        panel.evaluate("n=>{for(let p=n;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true}")
        status=panel.get_by_role('status');expect(status).to_contain_text('上次备份：');expect(status).to_contain_text('上次导入：');expect(status).to_contain_text('导入来源日期：');expect(status).to_contain_text('2026/11/25')
        panel.get_by_role('button',name='一键完整备份',exact=True).click()
        panel.get_by_role('button',name='导入完整备份',exact=True).click()
        assert page.evaluate('backupCalls')==['export','import']
        assert panel.get_by_role('button').first.evaluate('n=>getComputedStyle(n).fontSize')=='14px'
        for width in [320,390,430]:
            page.set_viewport_size({'width':width,'height':844});assert page.evaluate('document.documentElement.scrollWidth<=innerWidth+1')
        page.evaluate("backupState={};window.dispatchEvent(new Event('focus'))")
        expect(status).to_contain_text('暂无')
        assert not errors,errors
        browser.close();print('PASS: advanced-only full backup entry, export/import dates and source date, independent native dispatch, consistent font and 320–430px layout.')
finally:
    server.shutdown();server.server_close()

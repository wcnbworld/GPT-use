"""Scheme UI bridge saves/toggles, pending state and draft preservation (mock only)."""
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
          let sample;window.schemeCalls=[];window.mockSchemeFail=false;
          window.schemeData={active:0,pending:-1,slots:[{name:'Google',saved:true,at:1796198400000,dailyModel:'gemini-4-hydrogen',watchModel:'gemini-4-hydrogen'},{name:'备用',saved:false}]};
          function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.ai={config:{endpoint:'https://generativelanguage.googleapis.com/v1beta/openai/chat/completions',model:'gemini-4-hydrogen',persona:'人设',hasKey:true,intervalSeconds:600,casualIntervalSeconds:1800},messages:[],busy:false};}sample.ai.apiSchemes=schemeData;return JSON.stringify(sample);}
          window.Native={snapshot,thumbnail:()=>'',apiSchemeChange:raw=>{const c=JSON.parse(raw);schemeCalls.push(c);if(mockSchemeFail)return '模拟保存失败';if(c.operation==='save'){schemeData.slots[c.slot]={name:c.name,saved:true,at:Date.now(),dailyModel:'deepseek-flash',watchModel:'doubao-test'};schemeData.active=c.slot;}else schemeData.pending=c.slot===schemeData.active?-1:c.slot;return '';}};
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/index.html')
        page.locator('.app-header [data-tab="settings"]').click()
        page.locator('#settings-category-chat').evaluate('(e)=>e.open=true')
        page.locator('#api-scheme-panel').evaluate('(e)=>e.open=true')
        page.evaluate('window.renderApiSchemes(schemeData)')
        expect(page.locator('#api-scheme-summary')).to_contain_text('Google')
        expect(page.locator('[data-scheme-switch="1"]')).to_be_disabled()
        page.locator('#api-scheme-name-1').fill('DeepSeek备用')
        page.evaluate('window.renderApiSchemes(schemeData)')
        expect(page.locator('#api-scheme-name-1')).to_have_value('DeepSeek备用')
        page.once('dialog',lambda d:d.dismiss());page.locator('[data-scheme-save="1"]').click()
        assert page.evaluate('schemeCalls.length')==0
        page.once('dialog',lambda d:d.accept());page.locator('[data-scheme-save="1"]').click()
        assert page.evaluate('schemeCalls.at(-1).name')=='DeepSeek备用'
        expect(page.locator('#api-scheme-summary')).to_contain_text('DeepSeek备用')
        page.locator('[data-scheme-switch="0"]').click()
        expect(page.locator('#api-scheme-status')).to_contain_text('本次回复结束后切换为 Google')
        expect(page.locator('[data-scheme-save="0"]')).to_be_disabled()
        page.locator('[data-scheme-switch="1"]').click()
        expect(page.locator('[data-scheme-save="0"]')).to_be_enabled()
        page.locator('#api-scheme-name-0').fill('未保存草稿');page.evaluate('mockSchemeFail=true')
        page.once('dialog',lambda d:d.accept());page.locator('[data-scheme-save="0"]').click()
        expect(page.locator('#api-scheme-name-0')).to_have_value('未保存草稿')
        page.evaluate("schemeData.slots[0].name='<img src=x onerror=BAD=1>';renderApiSchemes(schemeData)")
        assert page.locator('#api-scheme-summary img').count()==0
        assert not errors,errors
        print('PASS: two scheme names, save confirmation/cancellation, queued switch/cancel, unsaved target disabled, draft preservation and safe labels (mock bridge only).')
        browser.close()
finally:server.shutdown()

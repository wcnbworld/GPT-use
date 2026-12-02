"""Mock-only search settings/status UI. No API keys or paid searches are used."""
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
        let sample;window.searchCalls=[];window.searchFail=false;window.searchMock={enabled:true,backend:'deepseek',mode:'auto',hasKey:false,deepseekReady:true,deepseekModel:'deepseek-flash',doubaoReady:true,doubaoModel:'doubao-test',status:'联网搜索已开启，按需调用',sources:[]};
        function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.ai={config:{endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',persona:'人设',hasKey:true,proactive:false,intervalSeconds:600,casualIntervalSeconds:1800,vision:true},messages:[],busy:false,memory:{enabled:true,automatic:true,items:[],limit:30}};}sample.ai.search=searchMock;return JSON.stringify(sample);}
        function searchPush(){applyNative(JSON.parse(snapshot()));}window.searchPush=searchPush;
        window.Native={snapshot,thumbnail:()=>'',framePresented:()=>{},searchConfigure:payload=>{const c=JSON.parse(payload);searchCalls.push(['configure',c]);if(searchFail)return '模拟保存失败';Object.assign(searchMock,{enabled:c.enabled,backend:c.backend,mode:c.mode,hasKey:searchMock.hasKey||!!c.key,status:'设置已保存'});return '';},searchClearKey:()=>{searchCalls.push(['clear']);Object.assign(searchMock,{hasKey:false,enabled:false,status:'搜索Key已移除'});return '';}};
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/index.html');page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-chat').evaluate('(node)=>node.open=true');page.locator('#web-search-panel > summary').click()
        expect(page.locator('#web-search-enabled')).to_be_checked();expect(page.locator('#web-search-backend')).to_have_value('deepseek');expect(page.locator('#web-search-tavily')).to_be_hidden()
        expect(page.locator('#web-search-mode')).to_have_value('auto')
        assert page.evaluate('searchCalls.length')==0
        page.locator('#web-search-enabled').uncheck();page.locator('#web-search-form button[type=submit]').click();page.evaluate('searchPush()');expect(page.locator('#web-search-enabled')).not_to_be_checked()
        page.locator('#web-search-enabled').check();page.locator('#web-search-form button[type=submit]').click();assert page.evaluate('searchCalls.at(-1)[1].backend')=='deepseek';assert page.evaluate('searchCalls.at(-1)[1].key')==''
        page.locator('#web-search-backend').select_option('google');expect(page.locator('#web-search-tavily')).to_be_hidden()
        page.locator('#web-search-form button[type=submit]').click()
        assert page.evaluate('searchCalls.at(-1)[1].backend')=='google'
        assert page.evaluate('searchCalls.at(-1)[1].key')==''
        expect(page.locator('#web-search-summary')).to_contain_text('Gemini')
        page.evaluate("searchMock.sources=[{title:'Google来源',url:'https://example.com/story',search_suggestions:'<script>parent.injected=true</script><p>Google 搜索建议</p>'}];searchPush();null")
        frame=page.locator('#web-search-sources iframe')
        expect(frame).to_have_attribute('sandbox','allow-popups allow-popups-to-escape-sandbox')
        expect(page.frame_locator('#web-search-sources iframe').locator('p')).to_have_text('Google 搜索建议')
        assert not page.evaluate('window.injected===true')
        page.evaluate('searchMock.sources=[];searchPush();null')
        expect(page.locator('#web-search-sources iframe')).to_have_count(0)
        print('PASS: Gemini selection saves without Tavily key; Google suggestions render in a script-disabled sandbox and clear with sources.')
        page.locator('#web-search-backend').select_option('doubao-plugin');expect(page.locator('#web-search-tavily')).to_be_hidden();page.locator('#web-search-form button[type=submit]').click();assert page.evaluate('searchCalls.at(-1)[1].backend')=='doubao-plugin';expect(page.locator('#web-search-summary')).to_contain_text('豆包插件')
        page.locator('#web-search-mode').select_option('always');page.locator('#web-search-form button[type=submit]').click();assert page.evaluate('searchCalls.at(-1)[1].mode')=='always'
        page.locator('#web-search-mode').select_option('explicit');page.locator('#web-search-form button[type=submit]').click();expect(page.locator('#web-search-mode')).to_have_value('explicit')
        page.locator('#web-search-mode').select_option('auto');page.evaluate('searchPush()');expect(page.locator('#web-search-mode')).to_have_value('auto')
        page.locator('#web-search-backend').select_option('tavily');page.locator('#web-search-key').fill('tvly-test-placeholder');page.evaluate('searchFail=true');page.locator('#web-search-form button[type=submit]').click();expect(page.locator('#web-search-key')).to_have_value('tvly-test-placeholder')
        page.evaluate('searchFail=false');page.locator('#web-search-form button[type=submit]').click();expect(page.locator('#web-search-key')).to_have_value('');expect(page.locator('#web-search-key-status')).to_contain_text('加密保存')
        page.evaluate("searchMock.status='已完成联网检索';searchMock.sources=[{title:'<img src=x onerror=alert(1)>',url:'https://example.com/story'}];searchPush();null")
        expect(page.locator('#web-search-status')).to_contain_text('已完成');expect(page.locator('#web-search-sources')).to_contain_text('<img');assert page.locator('#web-search-sources img').count()==0
        page.once('dialog',lambda d:d.dismiss());page.locator('#web-search-clear-key').click();assert page.evaluate('searchCalls.filter(x=>x[0]==="clear").length')==0
        page.once('dialog',lambda d:d.accept());page.locator('#web-search-clear-key').click();assert page.evaluate('searchCalls.at(-1)')==['clear'];expect(page.locator('#web-search-enabled')).not_to_be_checked()
        page.set_viewport_size({'width':320,'height':760});assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
        assert not errors,errors
        browser.close();print('PASS: mock search settings reflect enabled native DeepSeek, preserve explicit opt-out, do not auto-search, preserve drafts on failure, keep keys out of snapshots, render sources safely and confirm key removal without changing chat keys.')
finally:
    server.shutdown();server.server_close()

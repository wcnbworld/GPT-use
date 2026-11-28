"""Automatic watch settings with a mock native bridge; no screen is captured."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(QuietHandler,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True)
        page=browser.new_page(viewport={'width':390,'height':844});errors=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        page.add_init_script('''let sample;window.calls=[];
          window.Native={thumbnail:()=>'',snapshot:()=>{if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.phoneControl={apps:[{package:'com.example.game',label:'游戏 <文字>'},{package:'com.example.reader',label:'阅读'}]};}return JSON.stringify(sample);}};''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.evaluate('''window.autoWatch={enabled:false,packages:[],leaveSeconds:15,status:'自动一起看未开启'};
          const baseSnapshot=Native.snapshot;Native.snapshot=()=>{const root=JSON.parse(baseSnapshot());root.ai={...aiState,autoWatch};return JSON.stringify(root);};
          window.copyCalls=0;Native.autoWatchCopyDiagnostics=()=>{copyCalls++;return '';};window.authorizationCalls=0;Native.screenShare=show=>{authorizationCalls++;autoWatch.screenShared=show;applyNative(JSON.parse(Native.snapshot()));};
          Native.autoWatchConfigure=payload=>{if(window.saveError)return saveError;autoWatch={...autoWatch,...JSON.parse(payload)};calls.push(JSON.parse(payload));return '';};applyNative(JSON.parse(Native.snapshot()));''')
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-senses').evaluate('(node)=>node.open=true');page.locator('#page-settings details.settings-fold').filter(has=page.locator('#auto-watch-form')).locator('summary').first.click()
        expect(page.locator('#auto-watch-enabled')).not_to_be_checked()
        expect(page.locator('#auto-watch-end-sharing')).not_to_be_checked()
        expect(page.locator('#auto-watch-observed')).to_be_visible()
        expect(page.locator('#auto-watch-observed')).to_contain_text('自动规则未开启')
        expect(page.locator('#auto-watch-last')).to_be_visible()
        page.locator('#auto-watch-copy').click();assert page.evaluate('copyCalls')==1
        page.locator('#auto-watch-authorize').click();assert page.evaluate('authorizationCalls')==1
        expect(page.locator('#auto-watch-authorize')).to_be_disabled()
        page.evaluate("autoWatch.captureMode='screenshot';autoWatch.screenshotReady=false;window.accessCalls=0;Native.phoneControlSettings=()=>{accessCalls++;};applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#auto-watch-authorize')).to_have_text('开启无障碍截屏权限')
        page.locator('#auto-watch-authorize').click()
        assert page.evaluate('accessCalls')==1 and page.evaluate('authorizationCalls')==1
        page.evaluate("autoWatch.screenshotReady=true;applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#auto-watch-authorize')).to_be_disabled()
        expect(page.locator('#auto-watch-authorize')).to_have_text('无障碍截屏已就绪')
        expect(page.locator('#auto-watch-apps b').first).to_have_text('游戏 <文字>')
        page.locator('#auto-watch-enabled').check();page.locator('#auto-watch-leave').fill('30')
        page.locator('#auto-watch-search').fill('游戏')
        page.locator('#auto-watch-apps input[value="com.example.game"]').check()
        page.locator('#auto-watch-search').fill('EXAMPLE.READER')
        expect(page.locator('#auto-watch-apps input')).to_have_count(1)
        page.locator('#auto-watch-apps input[value="com.example.reader"]').check()
        page.locator('#auto-watch-search').fill('无匹配')
        expect(page.locator('#auto-watch-apps')).to_contain_text('没有匹配')
        expect(page.locator('#auto-watch-count')).to_contain_text('已选 2')
        page.locator('#auto-watch-search').fill('')
        page.locator('#auto-watch-apps input[value="com.example.reader"]').uncheck()
        page.locator('#auto-watch-selected-only').check()
        expect(page.locator('#auto-watch-apps input')).to_have_count(1)
        page.evaluate("autoWatch.status='等待识别';applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#auto-watch-apps input[value="com.example.game"]')).to_be_checked()
        expect(page.locator('#auto-watch-leave')).to_have_value('30')
        expect(page.locator('#auto-watch-save-status')).to_contain_text('尚未保存')
        page.locator('#auto-watch-save').click()
        assert page.evaluate('calls[0]')=={'enabled':True,'packages':['com.example.game'],'leaveSeconds':30,'endSharingOnExit':False}
        expect(page.locator('#auto-watch-save-status')).to_contain_text('已保存：自动开启规则已启用')
        expect(page.locator('#auto-watch-health')).to_contain_text('已保存应用：1个')
        expect(page.locator('#auto-watch-observed')).to_contain_text('尚未开始自动检查')
        page.evaluate("autoWatch.automaticSession=true;autoWatch.lastDetection={label:'游戏 <文字>',package:'com.example.game',status:'系统未打开授权页面，请点击通知授权'};autoWatch.status='已进入选定应用，自动一起看已开启';applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#auto-watch-status')).to_have_text('已进入选定应用，自动一起看已开启')
        expect(page.locator('#auto-watch-last')).to_contain_text('系统未打开授权页面')
        page.locator('#auto-watch-end-sharing').check()
        page.locator('#auto-watch-enabled').uncheck();page.evaluate("window.saveError='保存失败'")
        page.locator('#auto-watch-save').click();assert page.evaluate('calls.length')==1
        expect(page.locator('#auto-watch-save-status')).to_contain_text('保存失败')
        expect(page.locator('#auto-watch-enabled')).not_to_be_checked()
        page.evaluate("window.saveError=''");page.locator('#auto-watch-save').click()
        assert page.evaluate('calls[1].enabled') is False
        assert page.evaluate('calls[1].endSharingOnExit') is True
        expect(page.locator('#auto-watch-save-status')).to_contain_text('自动开关关闭，不会自动启动')
        page.locator('#auto-watch-enabled').check();page.locator('#auto-watch-apps .auto-watch-app').first.click()
        expect(page.locator('#auto-watch-apps input')).to_have_count(0)
        page.locator('#auto-watch-save').click();assert page.evaluate('calls.length')==2
        page.evaluate("autoWatch.fallbackMs=5000;applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#auto-watch-health')).to_contain_text('兜底检测5秒')
        assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
        assert not errors,errors
        browser.close();print('PASS: auto watch search by name/package, cross-filter selection retention, empty results, selected-only view, saved selection, defaults, draft preservation, validation and save failure (mock only).')
finally:server.shutdown()

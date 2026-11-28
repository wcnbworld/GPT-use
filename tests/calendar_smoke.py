"""Mock calendar opt-in UI; no actual Android permission or personal provider is accessed."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright, expect
root=Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
    def log_message(self,*args): pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True)
        page=browser.new_page(viewport={'width':390,'height':844}); errors=[]
        page.on('pageerror',lambda error: errors.append(str(error)))
        page.add_init_script('''let sample;window.calls=[];window.calendarAllowed=false;
          window.calendarState={enabled:false,permission:false,status:'未启用个人日历读取'};
          window.Native={thumbnail:()=>'',snapshot:()=>{sample ||= PetModel.create(Date.now());sample.calendarAccess=calendarState;return JSON.stringify(sample);},
            calendarEnable:enabled=>{calls.push(enabled);calendarState=enabled?(calendarAllowed?{enabled:true,permission:true,status:'已启用只读个人日历'}:{enabled:false,permission:false,status:'用户取消日历授权'}):{enabled:false,permission:calendarState.permission,status:'已停用个人日历读取'};applyNative(JSON.parse(Native.snapshot()));}};''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-account').evaluate('(node)=>node.open=true');page.locator('#device-calendar-panel > summary').click()
        expect(page.locator('#calendar-enable')).to_be_enabled();expect(page.locator('#calendar-disable')).to_be_disabled()
        assert page.evaluate('calls.length')==0
        page.evaluate("window.probeCalls=0;Native.calendarTest=()=>{probeCalls++;calendarState.testing=true;applyNative(JSON.parse(Native.snapshot()));};window.finishTest=()=>{calendarState.testing=false;calendarState.testResult=calendarState.enabled?'本机读取成功：今天起7天内2条日程':'个人日历需要授权';applyNative(JSON.parse(Native.snapshot()));};")
        page.locator('#calendar-test').click();expect(page.locator('#calendar-test')).to_be_disabled();page.evaluate('finishTest()');expect(page.locator('#calendar-test-result')).to_contain_text('需要授权')
        page.locator('#calendar-enable').click();expect(page.locator('#calendar-status')).to_contain_text('取消');expect(page.locator('#calendar-enable')).to_be_enabled()
        page.evaluate('calendarAllowed=true');page.locator('#calendar-enable').click()
        expect(page.locator('#calendar-enable')).to_be_disabled();expect(page.locator('#calendar-disable')).to_be_enabled();expect(page.locator('#calendar-summary')).to_contain_text('已启用')
        page.locator('#calendar-test').click();page.evaluate('finishTest()');expect(page.locator('#calendar-test-result')).to_contain_text('2条日程');assert page.evaluate('probeCalls')==2
        page.locator('#calendar-disable').click();expect(page.locator('#calendar-disable')).to_be_disabled();expect(page.locator('#calendar-status')).to_contain_text('停用')
        assert page.evaluate('JSON.stringify(calls)')=='[true,true,false]'
        assert not errors,errors
        browser.close();print('PASS: calendar remains opt-in; canceled permission does not enable access; explicit enable/disable and status rendering work (mock only).')
finally:
    server.shutdown()

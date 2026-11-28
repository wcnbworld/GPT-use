"""Mock settings integration for game DND, battery reminders and background settings links."""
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
        page.on('pageerror',lambda error:errors.append(str(error)))
        page.add_init_script('''let sample;window.calls=[];
        function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.gameQuiet={enabled:true,automatic:true,dock:true,packages:[]};sample.phoneControl={status:'无障碍授权仍在，服务暂未连接',authorized:true,enabled:false,apps:[{package:'com.example.game',label:'游戏 <文字>'},{package:'com.example.reader',label:'阅读器'}]};sample.batteryReminders={enabled:true,plug:true,full:true,low:true,threshold:20};}return JSON.stringify(sample);}
        window.Native={snapshot,thumbnail:()=>'',gameQuietConfigure:payload=>{if(window.failSave)return '保存失败';const v=JSON.parse(payload);calls.push(['game',v]);sample.gameQuiet={...v,status:'等待进入游戏'};sample.ai={...aiState,gameQuiet:{...v,status:'等待进入游戏'}};return '';},batteryConfigure:payload=>{if(window.failSave)return '保存失败';const v=JSON.parse(payload);calls.push(['battery',v]);sample.batteryReminders=v;return '';},backgroundSettings:kind=>calls.push(['background',kind]),phoneControlSettings:()=>calls.push(['accessibility'])};
        window.pushAmbient=()=>applyNative(JSON.parse(snapshot()));
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/');page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-company').evaluate('(node)=>node.open=true')
        page.locator('#game-quiet-panel > summary').click()
        expect(page.locator('#game-quiet-enabled')).to_be_checked();expect(page.locator('#game-quiet-apps')).to_contain_text('游戏 <文字>')
        assert not page.evaluate('!!window.BAD')
        page.locator('#game-quiet-search').fill('game');page.locator('#game-quiet-apps input').check()
        page.locator('#game-quiet-search').fill('reader');page.locator('#game-quiet-apps input').check()
        expect(page.locator('#game-quiet-selected')).to_contain_text('2')
        page.locator('#game-quiet-automatic').uncheck();page.evaluate('pushAmbient()');expect(page.locator('#game-quiet-automatic')).not_to_be_checked()
        page.locator('#game-quiet-form button[type=submit]').click();saved=page.evaluate('calls.find(x=>x[0]==="game")[1]')
        assert saved=={'enabled':True,'automatic':False,'dock':True,'packages':['com.example.game','com.example.reader']}
        page.locator('#game-quiet-enabled').uncheck();page.evaluate('window.failSave=true');page.locator('#game-quiet-form button[type=submit]').click()
        expect(page.locator('#game-quiet-save-status')).to_have_text('保存失败');expect(page.locator('#game-quiet-enabled')).not_to_be_checked()
        page.evaluate('window.failSave=false');page.locator('#game-quiet-form button[type=submit]').click()
        page.locator('#battery-panel > summary').click();page.locator('#battery-threshold').fill('15');page.locator('#battery-plug').uncheck();page.evaluate('pushAmbient()')
        expect(page.locator('#battery-threshold')).to_have_value('15');expect(page.locator('#battery-plug')).not_to_be_checked()
        page.locator('#battery-form button[type=submit]').click()
        assert page.evaluate('calls.find(x=>x[0]==="battery")[1]')=={'threshold':15,'enabled':True,'plug':False,'full':True,'low':True}
        page.locator('#battery-threshold').fill('4');page.locator('#battery-form').evaluate('(form)=>form.dispatchEvent(new Event("submit",{cancelable:true}))')
        expect(page.locator('#battery-save-status')).to_contain_text('5–50');assert page.evaluate('calls.filter(x=>x[0]==="battery").length')==1
        page.locator('#settings-category-account').evaluate('(node)=>node.open=true');page.locator('#accessibility-connection-panel > summary').click();expect(page.locator('#accessibility-connection-status')).to_contain_text('授权仍在')
        page.locator('#accessibility-check').click();assert page.evaluate('calls.filter(x=>x[0]==="background").length')==0
        page.locator('#accessibility-open').click();page.locator('#background-battery').click();page.locator('#background-autostart').click()
        assert page.evaluate('calls.some(x=>x[0]==="accessibility")')
        assert page.evaluate('calls.filter(x=>x[0]==="background").map(x=>x[1])')==['battery','autostart']
        for width in [320,390,430]:
            page.set_viewport_size({'width':width,'height':844});assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
        assert not errors,errors;browser.close();print('PASS: game app search retains selections, save/opt-out/errors preserve drafts, battery threshold/toggles validate and save, accessibility state and user-click background links, responsive layout (mock only).')
finally:server.shutdown();server.server_close()

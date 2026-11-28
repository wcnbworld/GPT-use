"""Notification settings with a mock native bridge; no real notices or network calls."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright, expect
root=Path(__file__).resolve().parents[1]
class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(QuietHandler,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True)
        page=browser.new_page(viewport={'width':390,'height':844})
        errors=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        page.add_init_script('''
        let sample;window.accessCalls=0;window.saved=[];
        function snapshot(){
          if(!sample){sample=PetModel.create(Date.now());sample.native=true;
            sample.phoneControl={apps:[{package:'com.example.mail',label:'Mail <unsafe>'},{package:'com.example.chat',label:'Chat'}]};
            sample.notificationForwarding={enabled:false,system:true,model:true,packages:[],authorized:false,connected:false,status:'通知转告已关闭'};}
          return JSON.stringify(sample);
        }
        window.Native={snapshot,thumbnail:()=>'',notificationAccess:()=>{accessCalls++;},
          notificationConfigure:payload=>{if(window.saveError)return window.saveError;const v=JSON.parse(payload);saved.push(v);sample.notificationForwarding={...sample.notificationForwarding,...v};return '';},
          mockNotice:v=>{sample.notificationForwarding={...sample.notificationForwarding,...v};applyNative(JSON.parse(snapshot()));}};
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-company').evaluate('(node)=>node.open=true')
        page.locator('#notification-panel summary').click()
        expect(page.locator('#notification-enabled')).not_to_be_checked()
        expect(page.locator('#notification-model')).to_be_checked()
        expect(page.locator('#notification-status')).to_have_text('通知转告已关闭')
        expect(page.locator('#notification-apps option')).to_have_count(2)
        expect(page.locator('#notification-apps option').first).to_have_text('Mail <unsafe>')
        page.locator('#notification-access').click()
        assert page.evaluate('accessCalls')==1
        page.locator('#notification-enabled').check()
        page.locator('#notification-system').uncheck()
        page.locator('#notification-apps').select_option(['com.example.mail'])
        page.evaluate("Native.mockNotice({status:'等待连接',authorized:true,connected:false})")
        expect(page.locator('#notification-status')).to_have_text('等待连接')
        expect(page.locator('#notification-enabled')).to_be_checked()
        assert page.locator('#notification-apps').input_value()=='com.example.mail'
        page.locator('#notification-form button[type=submit]').click()
        assert page.evaluate('saved[0]')=={'enabled':True,'system':False,'model':True,'packages':['com.example.mail']}
        page.locator('#notification-model').uncheck()
        page.evaluate("window.saveError='保存失败，请重试'")
        page.locator('#notification-form button[type=submit]').click()
        assert page.evaluate('saved.length')==1
        page.evaluate("window.saveError=''")
        page.locator('#notification-form button[type=submit]').click()
        assert page.evaluate('saved[1].model') is False
        page.locator('#notification-apps').select_option([])
        page.locator('#notification-form button[type=submit]').click()
        assert page.evaluate('saved.length')==2
        assert not errors,errors
        browser.close()
        print('PASS: notification settings defaults, sources, access entry, draft preservation, model toggle, save errors and validation (mock only).')
finally:server.shutdown()

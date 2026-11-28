"""Mock-only account/sync UI checks. No real Google account, token, or network Drive operation."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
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
        errors=[];page.on('pageerror',lambda error:errors.append(str(error)))
        page.add_init_script('''
        let sample;window.cloudCalls=[];window.cloudMock={email:'',signedIn:false,driveAuthorized:false,busy:false,status:'尚未登录',files:[],preview:null};
        function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;}sample.cloud=cloudMock;return JSON.stringify(sample);}
        function cloudPush(){applyNative(JSON.parse(snapshot()));}window.cloudPush=cloudPush;
        window.Native={snapshot,thumbnail:()=>'',framePresented:()=>{},cloudConfigure:id=>{cloudCalls.push(['configure',id]);cloudMock.webClientId=id;cloudPush();},
          cloudLogin:()=>{cloudCalls.push(['login']);Object.assign(cloudMock,{busy:true,status:'Google登录处理中'});cloudPush();},
          cloudCancel:()=>{cloudCalls.push(['cancel']);Object.assign(cloudMock,{busy:false,status:'用户取消登录'});cloudPush();},
          cloudLogout:()=>{cloudCalls.push(['logout']);Object.assign(cloudMock,{email:'',signedIn:false,driveAuthorized:false,files:[],preview:null,status:'已退出本机登录'});cloudPush();},
          cloudAction:(action,file)=>{cloudCalls.push([action,file]);cloudMock.status='处理中';cloudPush();},
          cloudRestore:(id,settings)=>{cloudCalls.push(['restore',id,settings]);cloudMock.status='模拟恢复已提交';cloudPush();}};
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/index.html');page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-account').evaluate('(node)=>node.open=true')
        page.locator('#cloud-panel summary').first.click()
        page.locator('#cloud-login').click();expect(page.locator('#cloud-cancel')).to_be_enabled();page.locator('#cloud-cancel').click();expect(page.locator('#cloud-status')).to_contain_text('用户取消')
        page.evaluate("Object.assign(cloudMock,{email:'user@example.test',signedIn:true,driveAuthorized:false,busy:false,status:'模拟身份登录，尚未Drive授权'});cloudPush();null")
        expect(page.locator('#cloud-account')).to_contain_text('user@example.test');expect(page.locator('#cloud-permission')).to_contain_text('尚未确认')
        assert page.evaluate('cloudCalls.filter(x=>x[0]==="backup"||x[0]==="list").length')==0
        page.locator('#cloud-list').click();assert page.evaluate('cloudCalls.at(-1)')==['list','']
        page.evaluate("Object.assign(cloudMock,{driveAuthorized:true,status:'模拟列表读取',files:[{id:'desktop-file',name:'desktop-example.json',createdTime:'2026-10-14T10:00:00Z'}]});cloudPush();null")
        expect(page.locator('#cloud-permission')).to_contain_text('已获得');page.get_by_role('button',name='选择并预览',exact=True).click();assert page.evaluate('cloudCalls.at(-1)')==['preview','desktop-file']
        page.evaluate("cloudMock.preview={id:'preview-one',created_at:'2026-10-14T10:00:00Z',device:'desktop-example',added:2,total:5,pins:1,persona:'<img src=x onerror=alert(1)>',summary:'电脑摘要',proactive_enabled:true,idle_seconds:300,cooldown_seconds:120};cloudPush();null")
        expect(page.locator('#cloud-preview-info')).to_contain_text('新增消息 2 条');expect(page.locator('#cloud-restore-settings')).not_to_be_checked()
        assert page.locator('#cloud-preview img').count()==0
        page.once('dialog',lambda dialog:dialog.dismiss());page.locator('#cloud-restore').click();assert page.evaluate('cloudCalls.filter(x=>x[0]==="restore").length')==0
        page.locator('#cloud-restore-settings').check()
        confirmations=[]
        def confirm_restore(dialog):
            confirmations.append(dialog.message)
            dialog.accept()
        page.once('dialog',confirm_restore);page.locator('#cloud-restore').click()
        assert '替换本机人设与主动问候设置' in confirmations[0]
        assert page.evaluate('cloudCalls.at(-1)')==['restore','preview-one',True]
        page.locator('#cloud-logout').click();expect(page.locator('#cloud-account')).to_contain_text('尚未登录');expect(page.locator('#cloud-preview')).to_be_hidden();assert page.locator('.cloud-file').count()==0
        for width in [320,360,390,430]:
            page.set_viewport_size({'width':width,'height':844});assert page.evaluate('document.documentElement.scrollWidth<=innerWidth+1')
        assert not errors,errors
        browser.close();print('PASS: mock Google identity/Drive status separation, login cancellation, no automatic upload, desktop listing, preview confirmation/options, safe text, logout cache clearing and narrow-screen layout.')
finally:
    server.shutdown();server.server_close()

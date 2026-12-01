"""Desktop overlay controls use existing settings without exposing wallpaper actions."""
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
        page=browser.new_page(viewport={'width':390,'height':844})
        errors=[]
        page.on('pageerror',lambda error:errors.append(str(error)))
        page.add_init_script('''
            let saved;window.calls=[];window.permissionCalls=0;
            window.Native={
                snapshot:()=>{if(!saved)saved=JSON.parse(localStorage.getItem('desktop-test')||'null');if(!saved){saved=PetModel.create(Date.now());saved.desktopLargePet=false;saved.desktopLargePetSize=100;saved.desktopLargePetStatus='已关闭';}return JSON.stringify(saved);},
                thumbnail:()=>'',
                phoneControlSettings:()=>{permissionCalls++;},
                setting:(key,value)=>{calls.push({key,value});saved[key]=key==='desktopLargePet'?value==='true':Number(value);saved.desktopLargePetStatus=saved.desktopLargePet?'等待返回桌面':'已关闭';localStorage.setItem('desktop-test',JSON.stringify(saved));applyNative(JSON.parse(Native.snapshot()));}
            };
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.evaluate("tab('settings')")
        toggle=page.locator('[data-setting="desktopLargePet"]')
        toggle.evaluate("el=>{for(let p=el.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true}")
        expect(toggle).to_have_attribute('aria-checked','false')
        toggle.click()
        assert page.evaluate('calls[calls.length-1]')=={'key':'desktopLargePet','value':'true'}
        expect(toggle).to_have_attribute('aria-checked','true')
        expect(page.locator('#desktop-large-pet-status')).to_have_text('等待返回桌面')
        page.locator('#desktop-large-pet-size').evaluate("el=>{el.value='125';el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));}")
        expect(page.locator('#desktopLargePetSize-output')).to_have_text('125%')
        assert page.evaluate('calls[calls.length-1]')=={'key':'desktopLargePetSize','value':'125'}
        page.locator('#desktop-large-pet-permission').click()
        assert page.evaluate('permissionCalls')==1
        page.reload()
        expect(toggle).to_have_attribute('aria-checked','true')
        expect(page.locator('#desktop-large-pet-size')).to_have_value('125')
        assert page.locator('#wallpaper-apply-btn,#wallpaper-page-mode,#wallpaper-bg-pick-btn').count()==0
        assert not errors,errors
        browser.close()
        print('PASS: desktop overlay switch, scale, permission entry and persisted state; wallpaper controls removed.')
finally:
    server.shutdown();server.server_close()

"""Wallpaper page selectors must send string values and display persisted state."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright, expect

root = Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
    def log_message(self, *args): pass
server = ThreadingHTTPServer(('127.0.0.1', 0), partial(Quiet, directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever, daemon=True).start()
try:
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        page = browser.new_page()
        errors = []
        page.on('pageerror', lambda error: errors.append(str(error)))
        page.add_init_script('''
            let saved; window.settingCalls=[];
            window.Native={
                snapshot:()=>{if(!saved)saved=JSON.parse(localStorage.getItem('wallpaper-test')||'null');if(!saved){saved=PetModel.create(Date.now());saved.wallpaperPageMode='left';saved.wallpaperPageStatus='桌面未提供有效页码，当前只显示背景';}return JSON.stringify(saved);},
                thumbnail:()=>'',
                setting:(key,value)=>{settingCalls.push({key,value});saved[key]=value;localStorage.setItem('wallpaper-test',JSON.stringify(saved));applyNative(JSON.parse(Native.snapshot()));}
            };
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.evaluate("tab('settings')")
        # Open the relevant ancestor regardless of category id in future layouts.
        page.locator('#wallpaper-page-mode').evaluate("el=>{for(let p=el.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true}")
        selector=page.locator('#wallpaper-page-mode')
        expect(selector).to_have_value('left')
        expect(page.locator('#wallpaper-page-status')).to_have_text('桌面未提供有效页码，当前只显示背景')
        selector.click()
        assert page.evaluate('settingCalls.length')==0
        for value in ['all','left','right']:
            selector.select_option(value)
            assert page.evaluate('settingCalls[settingCalls.length-1]')=={'key':'wallpaperPageMode','value':value}
            expect(selector).to_have_value(value)
        page.reload()
        expect(selector).to_have_value('right')
        assert not errors, errors
        browser.close()
        print('PASS: wallpaper page selector preserves string settings, emits one change and displays detection status.')
finally:
    server.shutdown()
    server.server_close()

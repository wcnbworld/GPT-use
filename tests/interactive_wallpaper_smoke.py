"""Wallpaper controls route to native picker/background bridge; old overlay controls are absent."""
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
  page.add_init_script('''
   let saved;window.calls=[];
   window.Native={
    snapshot:()=>{if(!saved)saved=JSON.parse(localStorage.getItem('wallpaper-test')||'null');if(!saved){saved=PetModel.create(Date.now());saved.wallpaperPetSize=100;saved.wallpaperBackground=false;}return JSON.stringify(saved);},
    thumbnail:()=>'',
    setting:(key,value)=>{calls.push([key,value]);saved[key]=Number(value);localStorage.setItem('wallpaper-test',JSON.stringify(saved));applyNative(JSON.parse(Native.snapshot()));},
    openWallpaperPicker:()=>{calls.push(['picker']);},
    pickWallpaperBg:()=>{calls.push(['background']);saved.wallpaperBackground=true;applyNative(JSON.parse(Native.snapshot()));},
    clearWallpaperBg:()=>{calls.push(['clear']);saved.wallpaperBackground=false;applyNative(JSON.parse(Native.snapshot()));}
   };
  ''')
  page.goto(f'http://127.0.0.1:{server.server_port}/');page.evaluate("tab('settings')")
  page.locator('#wallpaper-apply-btn').evaluate("el=>{for(let p=el.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true}")
  page.locator('#wallpaper-apply-btn').click();assert page.evaluate('calls[calls.length-1]')==['picker']
  page.locator('#wallpaper-bg-pick-btn').click();expect(page.locator('#wallpaper-bg-status')).to_have_text('已设置自选背景')
  page.locator('#wallpaper-bg-clear-btn').click();expect(page.locator('#wallpaper-bg-status')).to_have_text('使用默认背景')
  page.locator('#wallpaper-pet-size').evaluate("el=>{el.value='120';el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));}")
  assert page.evaluate('calls[calls.length-1]')==['wallpaperPetSize','120']
  expect(page.locator('#wallpaperPetSize-output')).to_have_text('120%')
  page.reload();expect(page.locator('#wallpaper-pet-size')).to_have_value('120')
  assert page.locator('[data-setting="desktopLargePet"],#wallpaper-page-mode,#desktop-large-pet-permission').count()==0
  assert not errors,errors
  browser.close();print('PASS: interactive wallpaper picker, background selection/reset and persisted size; no foreground overlay or page inference controls.')
finally:server.shutdown();server.server_close()

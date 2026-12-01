"""Real pointer/pinch gestures edit a draft; saving submits one bounded layout."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright,expect
from PIL import Image
import io,base64,json
root=Path(__file__).resolve().parents[1]
body=Image.open(root/'app/src/main/assets/live-pet/body.png').convert('RGBA');head=Image.open(root/'app/src/main/assets/live-pet/head.png').convert('RGBA');body.alpha_composite(head);buf=io.BytesIO();body.save(buf,format='PNG');pet='data:image/png;base64,'+base64.b64encode(buf.getvalue()).decode()
class Quiet(SimpleHTTPRequestHandler):
 def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
 with sync_playwright() as p:
  browser=p.chromium.launch(headless=True);context=browser.new_context(viewport={'width':390,'height':844},is_mobile=True,has_touch=True);page=context.new_page();errors=[]
  page.on('pageerror',lambda error:errors.append(str(error)))
  page.add_init_script('''
   let saved;window.layoutCalls=[];window.settingCalls=[];window.lastPreview=0;
   window.Native={
    snapshot:()=>{if(!saved)saved=JSON.parse(localStorage.getItem('wallpaper-layout-test')||'null');if(!saved){saved=PetModel.create(Date.now());Object.assign(saved,{wallpaperPetX:50,wallpaperPetY:57,wallpaperPetSize:100,wallpaperAutonomy:'balanced'});}return JSON.stringify(saved);},
    thumbnail:()=>'',
    setting:(key,value)=>{settingCalls.push([key,value]);saved[key]=value;localStorage.setItem('wallpaper-layout-test',JSON.stringify(saved));applyNative(JSON.parse(Native.snapshot()));},
    wallpaperLayout:raw=>{const v=JSON.parse(raw);layoutCalls.push(v);Object.assign(saved,{wallpaperPetX:v.x,wallpaperPetY:v.y,wallpaperPetSize:v.size});localStorage.setItem('wallpaper-layout-test',JSON.stringify(saved));applyNative(JSON.parse(Native.snapshot()));return '';},
    wallpaperPreview:ticket=>{window.lastPreview=ticket;receiveWallpaperPreview(ticket,{pet:PET_IMAGE,screenWidth:1080,screenHeight:2400,baseRatio:384/432,sourceScale:100});}
   };
  '''.replace('PET_IMAGE',json.dumps(pet)))
  page.goto(f'http://127.0.0.1:{server.server_port}/');page.evaluate("tab('settings')")
  page.locator('#wallpaper-layout-open').evaluate("el=>{for(let p=el.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true}")
  page.locator('#wallpaper-autonomy').select_option('lively');assert page.evaluate('settingCalls[settingCalls.length-1]')==['wallpaperAutonomy','lively']
  page.locator('#wallpaper-layout-open').click();expect(page.locator('#wallpaper-layout-pet')).to_be_visible();stage=page.locator('#wallpaper-layout-stage');stage.scroll_into_view_if_needed();box=stage.bounding_box();x=box['x']+box['width']*.5;y=box['y']+box['height']*.5
  page.mouse.move(x,y);page.mouse.down();page.mouse.move(x+25,y+30,steps=5);page.mouse.up()
  assert int(page.locator('#wallpaper-layout-x').input_value())>50
  assert int(page.locator('#wallpaper-layout-y').input_value())>57
  assert page.evaluate('layoutCalls.length')==0
  cdp=context.new_cdp_session(page)
  cdp.send('Input.dispatchTouchEvent',{'type':'touchStart','touchPoints':[{'x':x-25,'y':y,'id':0},{'x':x+25,'y':y,'id':1}]})
  cdp.send('Input.dispatchTouchEvent',{'type':'touchMove','touchPoints':[{'x':x-45,'y':y,'id':0},{'x':x+45,'y':y,'id':1}]})
  cdp.send('Input.dispatchTouchEvent',{'type':'touchEnd','touchPoints':[]})
  assert int(page.locator('#wallpaper-layout-size').input_value())>100
  page.locator('#wallpaper-layout-save').click();assert page.evaluate('layoutCalls.length')==1
  saved=page.evaluate('layoutCalls[0]');assert 0<=saved['x']<=100 and 0<=saved['y']<=100 and 50<=saved['size']<=150
  page.locator('#wallpaper-layout-open').click();old_ticket=page.evaluate('lastPreview');page.locator('#wallpaper-layout-reset').click();page.locator('#wallpaper-layout-cancel').click();assert page.evaluate('layoutCalls.length')==1
  page.locator('#wallpaper-layout-open').click();page.evaluate('t=>receiveWallpaperPreview(t,{error:"旧请求"})',old_ticket);expect(page.locator('#wallpaper-layout-status')).to_have_text('拖动调位置，双指或滑块调大小')
  expect(page.locator('#wallpaper-layout-size')).to_have_value(str(saved['size']))
  page.screenshot(path=str(root/'artifacts/wallpaper-layout-preview.png'))
  page.locator('#wallpaper-layout-cancel').click();page.reload();expect(page.locator('#wallpaper-pet-size')).to_have_value(str(saved['size']));expect(page.locator('#wallpaper-autonomy')).to_have_value('lively')
  assert not errors,errors
  browser.close();print('PASS: wallpaper layout pointer drag, true multi-touch pinch, atomic save, cancel/reset draft, stale preview callback and preset persistence.')
finally:server.shutdown();server.server_close()

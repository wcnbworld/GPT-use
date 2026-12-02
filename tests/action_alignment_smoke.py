"""Exercise calibration persistence, stale callbacks, bounded preview, and isolated testing."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright,expect
from PIL import Image,ImageDraw
import io,base64,json
root=Path(__file__).resolve().parents[1]
def picture(w,h,other=False):
 im=Image.new('RGBA',(w,h));d=ImageDraw.Draw(im);d.rectangle((w*.3,h*.05,w*.7,h*.95),fill='#39764e');
 if other:d.rectangle((2,h*.4,w-2,h*.55),fill='#7f9c7c')
 b=io.BytesIO();im.save(b,format='PNG');return 'data:image/png;base64,'+base64.b64encode(b.getvalue()).decode()
images=[picture(96,160),picture(60,140),picture(60,140,True)]
class Quiet(SimpleHTTPRequestHandler):
 def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')));Thread(target=server.serve_forever,daemon=True).start()
try:
 with sync_playwright() as p:
  browser=p.chromium.launch(headless=True);page=browser.new_page(viewport={'width':390,'height':844},is_mobile=True,has_touch=True);errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
  page.add_init_script('''
   window.calls={frames:[],tests:[],stops:0,small:0,alignment:[]};let saved;
   window.Native={
    snapshot:()=>{if(!saved){saved=PetModel.create(Date.now());saved.actionCatalog={q:{items:ActionModel.defaults()},normal:{items:ActionModel.defaults()}};saved.actionCatalog.q.items[0]=Object.assign(saved.actionCatalog.q.items[0],{alignEnabled:true,anchorX:50,anchorY:95,sizeTop:5});Object.assign(saved,{appearance:'q',wallpaperPetX:50,wallpaperPetY:54,wallpaperPetSize:100,wallpaperAction:'auto',frameRevision:7,customActionsByPack:{q:{idle:1,feed:2,walk_left:3},normal:{}}});}return JSON.stringify(saved);},
    thumbnail:(pack,action)=>action==='feed'?IMAGES[1]:IMAGES[0],
    actionChange:raw=>{const c=JSON.parse(raw),rows=saved.actionCatalog[c.pack].items,i=rows.findIndex(r=>r.id===c.id);if(c.operation==='alignment'){calls.alignment.push(c);rows[i]={...rows[i],...ActionAlignment.validate(c)};}else rows[i]=ActionModel.validate({...rows[i],...c});applyNative(JSON.parse(Native.snapshot()));return '';},
    setting:(k,v)=>{saved[k]=v;applyNative(JSON.parse(Native.snapshot()));},
    scenePreview:(pack,action,ticket)=>{const r=saved.actionCatalog[pack].items.find(r=>r.id===action);const v={pet:action==='feed'?IMAGES[1]:IMAGES[0],pack,action,revision:7,count:action==='feed'?2:1,fps:8,delays:action==='feed'?[100,300]:[],rule:r||{},sourceScale:r?.scalePercent||100,baseRatio:r?.alignEnabled?384/432:1/1.1,screenWidth:1080,screenHeight:2400};setTimeout(()=>receiveWallpaperPreview(ticket,v),20);},
    sceneFrame:(pack,action,index,revision,ticket)=>{calls.frames.push({pack,action,index,ticket});setTimeout(()=>receiveSceneFrame(ticket,action==='feed'?IMAGES[1+index%2]:IMAGES[0]),35);},
    wallpaperTest:(pack,action)=>{calls.tests.push({pack,action});return '';},stopWallpaperTest:()=>calls.stops++,
    wallpaperLayout:()=>'',playAction:()=>calls.small++
   };
  '''.replace('IMAGES',json.dumps(images)))
  page.goto(f'http://127.0.0.1:{server.server_port}/');page.evaluate("tab('actions')")
  feed=page.locator('.library-card[data-action="feed"]');idle=page.locator('.library-card[data-action="idle"]')
  feed.locator('[data-rule="name"]').fill('吃饭草稿');idle.locator('[data-rule="name"]').fill('待机草稿')
  feed.locator('.action-alignment-open').click();expect(page.locator('#action-alignment-image')).to_be_visible();expect(page.locator('#action-alignment-save')).to_be_enabled()
  stage=page.locator('#action-alignment-stage');stage.scroll_into_view_if_needed();handle=page.locator('#action-anchor-handle');box=handle.bounding_box();page.mouse.move(box['x']+box['width']/2,box['y']+box['height']/2);page.mouse.down();page.mouse.move(box['x']+box['width']/2-16,box['y']+box['height']/2-12,steps=4);page.mouse.up();assert page.locator('#action-anchor-x').input_value()!='50'
  for k,v in [('action-anchor-x','50'),('action-anchor-y','95'),('action-size-top','5')]:page.locator('#'+k).fill(v)
  page.locator('#action-alignment-save').click();expect(page.locator('#action-alignment-dialog')).not_to_be_visible()
  expect(feed.locator('[data-rule="name"]')).to_have_value('吃饭草稿');expect(idle.locator('[data-rule="name"]')).to_have_value('待机草稿')
  assert page.evaluate('calls.alignment[0].alignEnabled') is True
  feed.locator('.action-alignment-open').click();expect(page.locator('#action-alignment-save')).to_be_enabled();page.locator('#action-anchor-x').fill('22');page.locator('#action-alignment-cancel').click();assert page.evaluate('calls.alignment.length')==1
  feed.locator('button[type=submit]').click();assert page.evaluate("JSON.parse(Native.snapshot()).actionCatalog.q.items.find(r=>r.id==='feed').alignEnabled") is True
  page.evaluate("tab('settings')");page.locator('#wallpaper-layout-open').evaluate("el=>{for(let p=el.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true}")
  assert page.locator('#wallpaper-action option[value=walk_left]').count()==0
  page.locator('#wallpaper-action').select_option('feed');assert page.evaluate('JSON.parse(Native.snapshot()).wallpaperAction')=='feed'
  page.locator('#wallpaper-layout-open').click();expect(page.locator('#wallpaper-layout-pet')).to_be_visible();expect(page.locator('#wallpaper-preview-action')).to_have_value('feed')
  def foot():return page.locator('#wallpaper-layout-pet').evaluate("e=>({x:parseFloat(e.style.left)+parseFloat(e.style.width)*.5,y:parseFloat(e.style.top)+parseFloat(e.style.height)*.95,head:parseFloat(e.style.top)+parseFloat(e.style.height)*.05})")
  a=foot();page.locator('#wallpaper-preview-action').select_option('idle');page.wait_for_timeout(100);b=foot();assert abs(a['x']-b['x'])<.1 and abs(a['y']-b['y'])<.1 and abs(a['head']-b['head'])<.1,(a,b)
  page.locator('#wallpaper-preview-action').select_option('feed');page.wait_for_timeout(100);n=page.evaluate('calls.frames.length');page.locator('#wallpaper-preview-play').click();page.wait_for_timeout(650);assert 2<=page.evaluate('calls.frames.length')-n<=7
  page.locator('#wallpaper-preview-test').click();assert page.evaluate('calls.tests[0].action')=='feed';assert page.evaluate('calls.small')==0
  page.locator('#wallpaper-preview-stop').click();assert page.evaluate('calls.stops')==1
  page.locator('#wallpaper-layout-cancel').click();n=page.evaluate('calls.frames.length');page.wait_for_timeout(300);assert page.evaluate('calls.frames.length')==n
  page.locator('#wallpaper-layout-open').click();page.wait_for_timeout(100);page.locator('#wallpaper-preview-play').click();page.locator('#wallpaper-layout-cancel').click();page.wait_for_timeout(150);assert page.evaluate('calls.small')==0
  assert not errors,errors
  browser.close();print('PASS: calibration pointer drag, save/cancel, draft preservation, fixed selection, shared head/foot geometry, bounded asynchronous preview, close cancellation and isolated desktop test.')
finally:server.shutdown();server.server_close()

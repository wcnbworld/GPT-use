"""Actual displayed material owns its scale, including fallback and delayed loading."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
import io,base64
from PIL import Image
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
 def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
def png(color):
 b=io.BytesIO();Image.new('RGBA',(24,32),color).save(b,format='PNG');return b.getvalue()
frames=['data:image/png;base64,'+base64.b64encode(png((i*13,80,150,255))).decode() for i in range(16)]
idle='data:image/png;base64,'+base64.b64encode(png('#227755')).decode();normal='data:image/png;base64,'+base64.b64encode(png('#5555aa')).decode()
try:
 with sync_playwright() as p:
  browser=p.chromium.launch(headless=True);page=browser.new_page(viewport={'width':390,'height':844});errors=[]
  page.on('pageerror',lambda e:errors.append(str(e)));pending=[];page.route('**/slow-scaled-touch.png',lambda route:pending.append(route))
  page.goto(f'http://127.0.0.1:{server.server_port}')
  page.evaluate('''args=>{browserState.wander=false;browserState.actionCatalog.q.items=ActionModel.defaults().map(r=>({...r,durationMs:120000,scalePercent:r.id==='touch'?175:r.id==='drag'?180:100}));browserState.actionCatalog.normal.items=ActionModel.defaults().map(r=>({...r,durationMs:120000,scalePercent:r.id==='idle'?110:60}));browserState.customActionsByPack={q:{idle:1,touch:1},normal:{idle:1}};previewFrames={idle:[args.idle],touch:['/slow-scaled-touch.png'],'normal:idle':[args.normal]};browserState.appearance='q';playBrowserAction('idle');refresh();tab('home');}''',{'idle':idle,'normal':normal})
  image=page.locator('#hero-pet img');expect(image).to_have_attribute('src',idle);expect(image).to_have_css('transform','none')
  page.evaluate("playBrowserAction('drag');refresh()")
  expect(image).to_have_attribute('src',idle);expect(image).to_have_css('transform','none')
  page.evaluate("playBrowserAction('touch');refresh()")
  page.wait_for_function("pendingVisualSrc.endsWith('/slow-scaled-touch.png')")
  expect(image).to_have_attribute('src',idle);expect(image).to_have_css('transform','none')
  assert pending;pending[0].fulfill(status=200,content_type='image/png',body=png('#cc5544'))
  expect(image).to_have_attribute('src','/slow-scaled-touch.png');expect(image).to_have_css('transform','matrix(1.75, 0, 0, 1.75, 0, 0)')
  page.evaluate("playBrowserAction('idle');refresh()")
  expect(image).to_have_attribute('src',idle);expect(image).to_have_css('transform','none')
  page.evaluate("browserState.appearance='normal';playBrowserAction('idle');refresh()")
  expect(image).to_have_attribute('src',normal);expect(image).to_have_css('transform','matrix(1.1, 0, 0, 1.1, 0, 0)')
  page.evaluate("browserState.appearance='q';playBrowserAction('idle');refresh()")
  expect(image).to_have_attribute('src',idle);expect(image).to_have_css('transform','none')
  assert page.evaluate("rulesFor('q').find(r=>r.id==='touch').scalePercent")==175
  assert page.evaluate("rulesFor('normal').find(r=>r.id==='idle').scalePercent")==110
  # Freeze only the subsequent automatic drawing after each explicit production render.
  page.evaluate("""args=>{previewFrames.idle=args.frames;browserState.customActionsByPack.q.idle=args.frames.length;browserState.actionCatalog.q.items.find(r=>r.id==='idle').fps=8;browserState.actionCatalog.q.items.find(r=>r.id==='drag').fps=24;playBrowserAction('drag');refresh();pendingVisualSrc='';preparedVisualSrc=args.frames[6];frameOrigin=Date.now()-750;renderFrame();petPageActive=false;}""",{'frames':frames})
  expect(image).to_have_attribute('src',frames[6])
  page.evaluate("""args=>{petPageActive=true;playBrowserAction('idle');refresh();gifTimingKey='q:idle:'+state.frameRevision;gifTimings=Array(16).fill(42);browserState.actionCatalog.q.items.find(r=>r.id==='idle').gifTiming='original';pendingVisualSrc='';preparedVisualSrc=args.frames[5];frameOrigin=Date.now()-210;renderFrame();petPageActive=false;}""",{'frames':frames})
  expect(image).to_have_attribute('src',frames[5])
  page.evaluate("""args=>{petPageActive=true;browserState.actionCatalog.q.items.find(r=>r.id==='idle').gifTiming='uniform';pendingVisualSrc='';preparedVisualSrc=args.frames[1];frameOrigin=Date.now()-210;renderFrame();petPageActive=false;}""",{'frames':frames})
  expect(image).to_have_attribute('src',frames[1])
  page.evaluate("""args=>{petPageActive=true;browserState.actionCatalog.q.items.find(r=>r.id==='idle').fps=24;pendingVisualSrc='';preparedVisualSrc=args.frames[5];frameOrigin=Date.now()-210;renderFrame();petPageActive=false;}""",{'frames':frames})
  expect(image).to_have_attribute('src',frames[5])
  assert not errors,errors
  browser.close();print('PASS: missing and pending actions do not resize the visible idle; loaded actions apply their own scale, return resets correctly and packs remain independent; fallback FPS belongs to the source and GIF original/uniform timelines select the expected actual frame.')
finally:server.shutdown();server.server_close()

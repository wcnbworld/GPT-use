"""Natural blink has its own persisted switch, independent of eye tracking."""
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
  page.add_init_script('''let saved;window.calls=[];window.Native={snapshot:()=>{if(!saved)saved=JSON.parse(localStorage.getItem('blink-test')||'null');if(!saved){saved=PetModel.create(Date.now());saved.naturalBlink=true;saved.eyeTracking=false;}return JSON.stringify(saved);},thumbnail:()=>'',setting:(key,value)=>{calls.push([key,value]);saved[key]=value==='true';localStorage.setItem('blink-test',JSON.stringify(saved));applyNative(JSON.parse(Native.snapshot()));}};''')
  page.goto(f'http://127.0.0.1:{server.server_port}/');page.evaluate("tab('settings')")
  toggle=page.locator('[data-setting="naturalBlink"]');toggle.evaluate("el=>{for(let p=el.parentElement;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true}")
  expect(toggle).to_have_attribute('aria-checked','true');expect(page.locator('[data-setting="eyeTracking"]')).to_have_attribute('aria-checked','false')
  toggle.click();assert page.evaluate('calls')==[['naturalBlink','false']]
  page.reload();expect(toggle).to_have_attribute('aria-checked','false');expect(page.locator('[data-setting="eyeTracking"]')).to_have_attribute('aria-checked','false')
  assert not errors,errors
  browser.close();print('PASS: natural blink switch persists and does not change eye tracking.')
finally:server.shutdown();server.server_close()

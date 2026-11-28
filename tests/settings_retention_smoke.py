"""Targeted WebView-state mock: persisted switches must not be replaced by absent snapshots."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright
root=Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
 def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
 with sync_playwright() as p:
  browser=p.chromium.launch(headless=True);page=browser.new_page();errors=[]
  page.on('pageerror',lambda e:errors.append(str(e)))
  page.add_init_script('''
  let sample;window.calls=[];window.dropSettings=false;
  function snapshot(){
   if(!sample){sample=PetModel.create(Date.now());sample.native=true;
    sample.gameQuiet={enabled:false,automatic:false,dock:false,packages:['com.example.game'],status:'已关闭'};
    sample.wake={enabled:true,word:'你好桌宠',input:'auto',sensitivity:'careful',greeting:false,status:'设置保留'};
    sample.life={continuity:false,departure:{enabled:true,radius:650,hasHome:true,places:[],status:'设置保留'}};
    sample.notificationForwarding={enabled:true,system:false,model:false,packages:['com.hidden.app'],status:'等待连接'};
    sample.phoneControl={apps:[{package:'com.example.mail',label:'Mail'}]};
    sample.ai={config:{endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',persona:'持久化的人设',hasKey:false,proactive:false,casual:true,intervalSeconds:600,casualIntervalSeconds:1800},gameQuiet:sample.gameQuiet,messages:[],busy:false};
   }
   const v=JSON.parse(JSON.stringify(sample));if(window.dropSettings)for(const k of ['gameQuiet','wake','life','notificationForwarding','ai'])delete v[k];return JSON.stringify(v);
  }
  window.Native={snapshot,thumbnail:()=>'',notificationConfigure:raw=>{const c=JSON.parse(raw);calls.push(c);sample.notificationForwarding=c;return '';}};
  ''')
  page.goto(f'http://127.0.0.1:{server.server_port}/')
  page.wait_for_function("document.getElementById('wake-form').dataset.loaded==='true'")
  def check():
   assert not page.locator('#game-quiet-enabled').is_checked()
   assert not page.locator('#game-quiet-automatic').is_checked()
   assert page.locator('#wake-enabled').is_checked()
   assert page.locator('#wake-word').input_value()=='你好桌宠'
   assert page.locator('#departure-enabled').is_checked()
   assert page.locator('#departure-radius').input_value()=='650'
   assert page.locator('#notification-enabled').is_checked()
   assert page.evaluate("[...document.getElementById('notification-apps').selectedOptions].map(o=>o.value)")==['com.hidden.app']
  check()
  page.evaluate("window.dropSettings=true;applyNative(JSON.parse(Native.snapshot()));renderAI();renderNotifications(undefined,[]);renderWake(undefined);renderLife(undefined);renderAmbient(undefined,undefined,undefined)")
  check();assert page.evaluate('calls.length')==0
  page.evaluate("window.dropSettings=false;applyNative(JSON.parse(Native.snapshot()))")
  page.evaluate("renderNotifications(state.notificationForwarding,[])");check()
  page.evaluate("document.getElementById('notification-model').checked=true;renderNotifications(state.notificationForwarding,[{package:'com.other.app',label:'Other'}])")
  assert page.locator('#notification-model').is_checked()
  page.evaluate("document.getElementById('notification-form').requestSubmit()")
  assert page.evaluate('calls[0].packages')==['com.hidden.app']
  assert page.evaluate('calls[0].model') is True
  page.reload();page.wait_for_function("document.getElementById('wake-form').dataset.loaded==='true'");check()
  assert not errors,errors
  browser.close()
 print('PASS: saved DND, notification, location and wake controls survive incomplete snapshots and page restart; missing app choices remain selected; updates do not silently save defaults. Mock UI, not an Android upgrade test.')
finally:server.shutdown()

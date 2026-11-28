"""An asynchronously loaded action thumbnail replaces, rather than accompanies, its sample SVG."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
import base64,io
from PIL import Image
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
 def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
buffer=io.BytesIO();Image.new('RGBA',(8,8),'#31845e').save(buffer,format='PNG');data='data:image/png;base64,'+base64.b64encode(buffer.getvalue()).decode()
try:
 with sync_playwright() as p:
  browser=p.chromium.launch(headless=True);page=browser.new_page(viewport={'width':390,'height':844})
  page.goto(f'http://127.0.0.1:{server.server_port}');page.evaluate("tab('actions')")
  card=page.locator('.library-card[data-action="idle"]');expect(card.locator('.library-preview svg')).to_be_visible()
  draft=card.locator('[data-rule="name"]');draft.fill('保留未保存的名称')
  page.evaluate("""value=>{const ticket=901;thumbnailRequests.set(ticket,{key:frameKey(libraryPack,'idle'),requestKey:'test',pack:libraryPack,action:'idle',revision:state.frameRevision});thumbnailInFlight.set('test',ticket);receiveThumbnail(ticket,value);}""",data)
  expect(card.locator('img')).to_be_visible();expect(card.locator('.library-preview svg')).to_be_hidden();expect(draft).to_have_value('保留未保存的名称')
  page.evaluate('receiveThumbnail(901,"ignored")');assert card.locator('img').count()==1
  browser.close();print('PASS: async action thumbnails hide the default SVG, keep one imported image, ignore duplicate callbacks and preserve unsaved form text.')
finally:server.shutdown();server.server_close()

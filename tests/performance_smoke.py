"""Preview scheduling with a mock bridge; checks work counts, not device frame rates."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parents[1]
class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self, *args): pass
server = ThreadingHTTPServer(('127.0.0.1', 0), partial(QuietHandler, directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever, daemon=True).start()
try:
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        page = browser.new_page()
        errors = []
        page.on('pageerror', lambda error: errors.append(str(error)))
        page.add_init_script('''let sample;window.Native={thumbnail:()=>'',snapshot:()=>{
          sample ||= PetModel.create(Date.now());return JSON.stringify(sample);}};''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.wait_for_function('typeof window.receivePreviewFrame === "function" && Boolean(state)')
        page.evaluate('''() => {
          window.previewCalls=[];
          Native.previewFrame=()=>{throw new Error('Synchronous decode must not run');};
          Native.requestPreviewFrame=(...args)=>previewCalls.push(args);
          state.customActions={idle:84};state.customActionsByPack={q:{idle:84}};
          state.appearance='q';state.action='idle';state.frameRevision=900;
          thumbnailCache={};previewCacheBytes=0;pendingPreview=null;
          currentTab='settings';renderFrame();
          if(previewCalls.length)throw new Error('Hidden home decoded a frame');
          currentTab='home';renderFrame();
          for(let i=0;i<100;i++)renderFrame();
          if(previewCalls.length!==1)throw new Error('Requests were not single flight');
          const first=pendingPreview;
          state.frameRevision=901;
          receivePreviewFrame(first.ticket,'old-frame');
          if(thumbnailCache[first.key])throw new Error('Stale revision was installed');
          if(previewCalls.length!==2)throw new Error('New revision did not request a frame');
          const second=pendingPreview;
          receivePreviewFrame(first.ticket,'late-result');
          if(pendingPreview.ticket!==second.ticket)throw new Error('Old callback cleared new work');
          currentTab='settings';receivePreviewFrame(second.ticket,'');
          if(pendingPreview)throw new Error('Completed work remained pending');
          thumbnailCache={};previewCacheBytes=0;
          for(let i=0;i<140;i++)cachePreview('frame#'+i,'valid-frame');
          if(Object.keys(thumbnailCache).length!==140)throw new Error('Cache was cleared at 96 frames');
          for(let i=140;i<220;i++)cachePreview('frame#'+i,'valid-frame');
          if(Object.keys(thumbnailCache).length!==192||!thumbnailCache['frame#219'])throw new Error('Cache eviction not bounded');
          setPetPageActive(false);Native.snapshot=()=>{throw new Error('Paused activity polled native state');};
          currentTab='home';refresh();renderFrame();setPetPageActive(true);
          Object.defineProperty(document,'hidden',{configurable:true,get:()=>true});
          Native.snapshot=()=>{throw new Error('Hidden page polled native state');};
          currentTab='home';refresh();renderFrame();
          delete document.hidden;
        }''')
        assert not errors, errors
        browser.close()
        print('PASS: no hidden preview/native polling; asynchronous single-flight decode; stale callbacks rejected; long-clip cache retained and bounded (mock, no device frame-rate measurement).')
finally:
    server.shutdown()

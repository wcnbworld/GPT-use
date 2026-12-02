"""Google presets and separate native-bridge saves; no real API key or phone."""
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
        page = browser.new_page(viewport={'width':390,'height':844})
        errors=[]
        page.on('pageerror', lambda error: errors.append(str(error)))
        page.add_init_script('''
          let sample;window.savedCalls=[];
          window.Native={snapshot:()=>{
            if(!sample){sample=PetModel.create(Date.now());sample.native=true;
              const config={endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',persona:'原有人设',hasKey:true,vision:true,intervalSeconds:600,casualIntervalSeconds:1800};
              sample.ai={config:{...config},watchConfig:{...config},messages:[],busy:false};}
            return JSON.stringify(sample);
          },aiConfigure:raw=>save('config',raw),watchAiConfigure:raw=>save('watchConfig',raw),thumbnail:()=>'',previewFrame:()=>''};
          function save(kind,raw){const c=JSON.parse(raw);savedCalls.push({kind,...c});sample.ai[kind]={...sample.ai[kind],...c,vision:c.imageSupport,hasKey:true};delete sample.ai[kind].key;return '';}
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}')
        page.locator('.app-header [data-tab="settings"]').click()
        page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        endpoint='https://generativelanguage.googleapis.com/v1beta/openai/chat/completions'
        for prefix,form,kind in [('ai','ai-config-form','config'),('watch-ai','watch-ai-form','watchConfig')]:
            page.locator('#'+prefix+'-key').fill('old-provider-placeholder')
            page.locator('#'+prefix+'-provider').select_option('google')
            expect(page.locator('#'+prefix+'-endpoint')).to_have_value(endpoint)
            expect(page.locator('#'+prefix+'-model')).to_have_value('gemini-flash-latest')
            expect(page.locator('#'+prefix+'-image-support')).to_be_checked()
            expect(page.locator('#'+prefix+'-key')).to_have_value('')
            if prefix=='watch-ai':
                expect(page.locator('#watch-ai-thinking')).to_be_disabled()
                expect(page.locator('#watch-ai-thinking')).to_have_value('default')
            page.locator('#'+prefix+'-key').fill('google-test-placeholder')
            page.locator('#'+prefix+'-model').fill('gemini-flash-latest')
            page.locator('#'+form+' button[type=submit]').click()
            call=page.evaluate('savedCalls.at(-1)')
            assert call['kind']==kind and call['endpoint']==endpoint and call['imageSupport']
            assert call['key']=='google-test-placeholder'
            expect(page.locator('#'+prefix+'-provider')).to_have_value('google')
            expect(page.locator('#'+prefix+'-key')).to_have_value('')
        snapshot=page.evaluate('JSON.parse(Native.snapshot()).ai')
        assert snapshot['config']['endpoint']==snapshot['watchConfig']['endpoint']==endpoint
        assert snapshot['config']['persona']=='原有人设'
        page.locator('#watch-ai-model').fill('my-google-model')
        page.locator('#watch-ai-form button[type=submit]').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.model')=='gemini-flash-latest'
        page.locator('#ai-endpoint').fill('https://generativelanguage.googleapis.com.example.com/v1')
        page.locator('#ai-endpoint').dispatch_event('change')
        expect(page.locator('#ai-provider')).to_have_value('custom')
        assert not errors,errors
        print('PASS: Google in both entrances, endpoint/model autofill, image support, key clearing, independent saves, custom model and exact hostname detection; mocked bridge only.')
        browser.close()
finally:
    server.shutdown()

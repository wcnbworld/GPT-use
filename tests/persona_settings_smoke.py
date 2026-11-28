"""Persona saves use their own bridge and preserve drafts in the API settings."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright, expect
root=Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
    def log_message(self,*args): pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True)
        page=browser.new_page(viewport={'width':390,'height':844})
        page.add_init_script("""
        let sample;
        window.personaSaves=[];
        window.apiSaves=[];
        function snapshot(){
          if(!sample){sample=PetModel.create(Date.now());sample.native=true;
            sample.ai={config:{endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',
              persona:'原来的人设',hasKey:false,proactive:false,intervalSeconds:600,casualIntervalSeconds:1800,vision:false},
              memory:{enabled:true,automatic:true,items:[],limit:300},messages:[],busy:false};
          }
          return JSON.stringify(sample);
        }
        function push(){applyNative(JSON.parse(snapshot()));}
        window.Native={snapshot,thumbnail:()=>'',aiPersonaSave:value=>{
          personaSaves.push(value);sample.ai.config.persona=value;push();return '';
        },aiConfigure:payload=>{apiSaves.push(JSON.parse(payload));return '';}};
        """)
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.evaluate("tab('settings')")
        page.locator('#persona-panel').evaluate("(node)=>{for(let p=node;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true;}")
        expect(page.locator('#settings-category-chat #persona-panel')).to_have_count(1)
        expect(page.locator('#settings-category-chat #memory-panel')).to_have_count(1)
        expect(page.locator('#ai-config-form #ai-persona')).to_have_count(0)
        expect(page.locator('#ai-persona')).to_have_value('原来的人设')
        # Changing the persona should not flush an unfinished API draft.
        page.locator('#ai-model').evaluate("(el)=>el.value='unfinished-model'")
        page.locator('#ai-persona').fill('温暖、直接，有自己的主见')
        page.get_by_role('button',name='保存人设',exact=True).click()
        assert page.evaluate("personaSaves.length===1&&apiSaves.length===0")
        expect(page.locator('#ai-model')).to_have_value('unfinished-model')
        # Saving API settings must use the saved persona, not an unrelated persona draft.
        page.locator('#ai-persona').fill('尚未保存的人设草稿')
        page.locator('#ai-config-form').evaluate("(form)=>form.dispatchEvent(new Event('submit',{cancelable:true,bubbles:true}))")
        assert page.evaluate("apiSaves[0].persona==='温暖、直接，有自己的主见'")
        expect(page.locator('#ai-persona')).to_have_value('尚未保存的人设草稿')
        browser.close()
        print('PASS: persona and memory share chat settings; separate persona save preserves API drafts and API save preserves persona drafts')
finally:
    server.shutdown();server.server_close()

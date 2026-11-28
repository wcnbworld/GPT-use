"""Mock UI integration: streaming drafts, manual priority, input leases and explicit self-tests."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright,expect

root=Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
    def log_message(self,*args): pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True)
        page=browser.new_page(viewport={'width':390,'height':844});errors=[]
        page.on('pageerror',lambda error:errors.append(str(error)))
        page.add_init_script('''let sample;window.calls=[];
        function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.ai={config:{endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',persona:'测试',hasKey:true,proactive:false,interval:10,vision:true},messages:[],busy:false,streaming:true,error:'',screenActive:false,memory:{enabled:true,automatic:true,items:[],limit:30}};sample.ai.watchConfig={...sample.ai.config};sample.capabilities=[{id:'daily',title:'日常接口',status:'已配置，尚未实测'},{id:'screen',title:'屏幕画面',status:'未开启画面读取'}];}return JSON.stringify(sample);}
        function push(){applyNative(JSON.parse(snapshot()));}
        window.mutateReply=c=>{Object.assign(sample.ai,c);push();};
        window.Native={snapshot,thumbnail:()=>'',chatTyping:active=>calls.push(['typing',active]),
          aiStreaming:enabled=>{calls.push(['stream',enabled]);sample.ai.streaming=enabled;push();},
          aiCancel:()=>{calls.push(['stop']);Object.assign(sample.ai,{busy:false,partialReply:'',pendingPrompt:'',requestPhase:''});push();},
          aiSend:(text,screen)=>{calls.push(['send',text,screen]);Object.assign(sample.ai,{busy:true,automaticBusy:false,pendingPrompt:text,requestPhase:'正在生成回复…'});push();},
          capabilityTest:kind=>{calls.push(['test',kind]);sample.capabilityTesting=true;sample.capabilities[0].status='检测中…';push();},
          capabilityCancel:()=>{calls.push(['cancel-test']);sample.capabilityTesting=false;sample.capabilities[0].status='检测已取消';push();}}
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-advanced').evaluate('(node)=>node.open=true');page.locator('#capability-panel > summary').click()
        expect(page.locator('#capability-list')).to_contain_text('尚未实测')
        assert page.evaluate("calls.filter(x=>x[0]==='test').length")==0
        page.locator('[data-check=daily]').click();expect(page.locator('[data-check=daily]')).to_be_disabled()
        page.locator('#capability-cancel').click();expect(page.locator('#capability-list')).to_contain_text('检测已取消')
        page.locator('#reply-streaming').uncheck();assert page.evaluate('JSON.parse(Native.snapshot()).ai.streaming') is False
        page.locator('#reply-streaming').check();assert page.evaluate('JSON.parse(Native.snapshot()).ai.streaming') is True
        page.evaluate("tab('chat')")
        page.locator('#chat-input').fill('保留我的草稿');assert page.evaluate("calls.some(x=>x[0]==='typing'&&x[1])")
        page.evaluate('setPetPageActive(false);renewChatInput()')
        assert page.evaluate("calls.filter(x=>x[0]==='typing').at(-1)[1]") is False
        page.evaluate('setPetPageActive(true);renewChatInput()')
        assert page.evaluate("calls.filter(x=>x[0]==='typing').at(-1)[1]") is True
        page.evaluate("mutateReply({watchStatus:'一起看：当前画面已处理，等待新内容'})")
        expect(page.locator('#watch-status')).to_contain_text('等待新内容')
        page.evaluate("mutateReply({busy:true,automaticBusy:true,requestPhase:'一起看正在评价'})")
        expect(page.locator('#chat-send')).to_be_enabled();page.locator('#chat-send').click()
        assert page.evaluate("calls.some(x=>x[0]==='send'&&x[1]==='保留我的草稿')")
        page.evaluate("mutateReply({partialReply:'先显示的一句话 <script>window.BAD=true</script>',requestPhase:'正在回复…'})")
        expect(page.locator('#chat-messages')).to_contain_text('先显示的一句话')
        assert not page.evaluate('!!window.BAD')
        expect(page.locator('#chat-messages')).to_contain_text('正在回复…')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.messages.length')==0
        page.locator('#chat-stop').click();expect(page.locator('#chat-input')).to_have_value('保留我的草稿')
        expect(page.locator('#chat-stop')).to_be_hidden()
        page.evaluate("mutateReply({busy:false,partialReply:'',pendingPrompt:'',messages:[{role:'user',content:'问题'},{role:'assistant',content:'最终完整回复。'}]})")
        assert page.locator('#chat-messages .assistant').count()==1
        page.evaluate("mutateReply({busy:true,pendingPrompt:'继续',messages:Array.from({length:20},(_,i)=>({role:'assistant',content:'历史消息'.repeat(25)+i})),partialReply:'新文字'});document.getElementById('chat-messages').scrollTop=0;mutateReply({partialReply:'新文字继续'});")
        assert page.locator('#chat-messages').evaluate('(e)=>e.scrollTop')<10
        assert not errors,errors
        print('PASS: mock progressive drafts stay transient, safe text rendering, stage labels, manual-send priority, typing callbacks, stop keeps draft, explicit capability tests/cancel and scroll preservation.')
        browser.close()
finally:
    server.shutdown();server.server_close()

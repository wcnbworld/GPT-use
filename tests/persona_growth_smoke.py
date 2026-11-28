"""Persona sections, hourly controls, observation permissions and version restoration."""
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
        browser=p.chromium.launch(headless=True);page=browser.new_page(viewport={'width':390,'height':844})
        page.add_init_script("""
        let sample;window.calls=[];let revision=1;
        const sections={base:'当前基础人设',address:'',tone:'自然',style:'简短',personality:'',relationship:'',other:''};
        const state={revision:1,enabled:true,intervalHours:1,sections,versions:[{version:1,at:1000,source:'initial',reason:'建立基础',sections:{...sections},changes:[]}],logs:[],
          permissions:{usage:false,screen:false,vision:false},nextAt:Date.now()+3600000};
        window.personaTestState=state;
        function currentText(){return Object.values(state.sections).filter(Boolean).join(' / ');}
        function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.ai={config:{
          endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',persona:'当前基础人设',personaBase:sections.base,personaRevision:state.revision,
          hasKey:false,proactive:false,intervalSeconds:600,casualIntervalSeconds:1800,vision:false},memory:{enabled:true,automatic:true,items:[],limit:300},messages:[],busy:false};}
          sample.ai.config.persona=currentText();sample.ai.config.personaBase=currentText();sample.ai.config.personaRevision=state.revision;return JSON.stringify(sample);}
        window.Native={snapshot,thumbnail:()=>'',personaSnapshot:()=>JSON.stringify({...state,text:currentText()}),personaCommand:json=>{
          const c=JSON.parse(json);calls.push(c);
          if(c.operation==='save'){if(c.expectedRevision!==state.revision)return '人设已更新，请先载入最新内容';state.sections={...c.sections};state.revision++;}
          if(c.operation==='configure'){Object.assign(state,c);state.revision++;}
          if(c.operation==='restore'){state.sections={...state.versions[0].sections};state.revision++;}
          return '';
        },personaUsagePermission:()=>calls.push({operation:'usagePermission'}),screenShare:value=>calls.push({operation:'screen',value})};
        """)
        page.goto(f'http://127.0.0.1:{server.server_port}/');page.evaluate("tab('settings')")
        panel=page.locator('#persona-panel')
        panel.evaluate("(node)=>{for(let p=node;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true;}")
        expect(panel.locator('textarea')).to_have_count(8)
        expect(panel.locator('.persona-section')).to_have_count(6)
        expect(panel.locator('#ai-persona')).to_have_value('当前基础人设')
        expect(panel.locator('#persona-tone')).to_have_value('自然')
        expect(panel.locator('#persona-style')).to_have_value('简短')
        expect(panel.get_by_label('评估周期')).to_have_value('1')
        expect(panel.get_by_label('允许助手主动调整人设')).to_be_checked()
        panel.locator('#ai-persona').fill('完整人设新版：简洁、有主见')
        panel.locator('.persona-section').filter(has=page.locator('#persona-voice')).locator('summary').click()
        panel.locator('#persona-voice').fill('朗读音色名称是小雅')
        panel.get_by_role('button',name='保存人设',exact=True).click()
        assert page.evaluate("calls.some(c=>c.operation==='save'&&c.sections.base==='完整人设新版：简洁、有主见'&&c.sections.tone==='自然'&&c.sections.style==='简短'&&c.sections.voice==='朗读音色名称是小雅'&&c.expectedRevision===1)")
        panel.get_by_text('参考资料（发送给日常模型）',exact=True).click()
        panel.get_by_label('应用使用统计',exact=True).check()
        assert page.evaluate("calls.some(c=>c.operation==='configure'&&c.useUsage===true)")
        panel.get_by_role('button',name='授权应用使用记录',exact=True).click()
        panel.get_by_role('button',name='授权屏幕共享',exact=True).click()
        assert page.evaluate("calls.some(c=>c.operation==='usagePermission')&&calls.some(c=>c.operation==='screen'&&c.value)")
        panel.get_by_text('人设版本与修改记录',exact=True).click()
        panel.locator('summary').filter(has_text='版本 1 · 初始').click()
        panel.get_by_role('button',name='恢复此版本',exact=True).click()
        assert page.evaluate("calls.some(c=>c.operation==='restore'&&c.version===1)")
        expect(panel.locator('#persona-style')).to_have_value('简短')
        expect(panel.locator('#persona-voice')).to_have_value('')
        panel.get_by_role('button',name='现在评估',exact=True).click()
        assert page.evaluate("calls.some(c=>c.operation==='evaluate')")
        panel.locator('#ai-persona').fill('尚未保存的角色身份')
        page.evaluate("personaTestState.sections.voice='新的声音约定';personaTestState.revision++;window.dispatchEvent(new Event('focus'));")
        expect(panel.locator('#ai-persona')).to_have_value('尚未保存的角色身份')
        expect(panel.get_by_role('button',name='载入最新内容')).to_be_visible()
        panel.get_by_role('button',name='保存人设',exact=True).click()
        expect(panel.get_by_role('status').first).to_contain_text('人设已更新')
        panel.get_by_role('button',name='载入最新内容').click()
        expect(panel.locator('#persona-voice')).to_have_value('新的声音约定')
        for width in [320,390,430]:
            page.set_viewport_size({'width':width,'height':844})
            assert page.evaluate('document.documentElement.scrollWidth<=innerWidth+1')
        # Scoped typography and touch targets must be stable at phone widths.
        assert panel.locator('#ai-persona').evaluate("n=>getComputedStyle(n).fontSize")=='15px'
        for selector in ['.persona-status','.persona-button','.persona-edit-state']:
            assert panel.locator(selector).first.evaluate("n=>getComputedStyle(n).fontSize")=='14px'
        assert panel.locator('.persona-section > summary').first.evaluate("n=>getComputedStyle(n).fontSize")=='15px'
        evaluate=panel.get_by_role('button',name='现在评估',exact=True)
        organize=panel.get_by_role('button',name='按板块整理',exact=True)
        assert evaluate.bounding_box()['height']>=44
        assert abs(evaluate.bounding_box()['y']-organize.bounding_box()['y'])<2
        panel.locator('#ai-persona').fill('一段未保存的草稿')
        evaluate.click()
        expect(panel.get_by_role('status').first).to_contain_text('请先保存或撤销')
        panel.get_by_role('button',name='撤销修改',exact=True).click()
        expect(panel.locator('#ai-persona')).not_to_have_value('一段未保存的草稿')
        expect(panel.get_by_role('button',name='保存人设',exact=True)).to_be_disabled()
        organize.click()
        assert page.evaluate("calls.some(c=>c.operation==='organize'&&c.expectedRevision===personaTestState.revision)")
        page.set_viewport_size({'width':390,'height':844})
        panel.screenshot(path=str(root/'artifacts/persona-v0.2.236-layout.png'))
        browser.close()
        print('PASS: six persona groups preserving existing sections, separate voice agreements and concurrent drafts, hourly automatic assessment, optional permission controls, independent saves and version restoration')
finally:
    server.shutdown();server.server_close()

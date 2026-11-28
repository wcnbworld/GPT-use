"""Exercise the settings bridge, draft handling, event controls and safe document rendering."""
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
        page = browser.new_page(viewport={'width': 390, 'height': 844})
        errors = []
        page.on('pageerror', lambda e: errors.append(str(e)))
        page.add_init_script("""
        window.commands=[];
        const automation={config:{memory:true,search:false,notify:false,briefing:false,zone:'Asia/Shanghai',
          checkMinutes:30,reviewMinutes:30,briefHour:9,quietStart:23,quietEnd:8,maxQueries:12,maxModels:16,maxTokens:100000,
          weeklyDays:7,monthlyDays:30,dormantAfter:12,maxRetries:3,mergeMinutes:10,dayHour:0,channel:'notification',
          temporalHours:24,eventHours:0,taskHours:168,periods:{breaking:30,focus:120,developing:360,news:1440,product:1440,policy:4320,industry:10080}},
          usage:{date:'2026-11-25',queries:1,models:2,reservedTokens:30000},
          events:{one:{id:'one',title:'公开产品发布',query:'公开产品 官方发布',kind:'product',priority:2,status:'active',timeline:[]}},
          days:{'2026-11-25':{date:'2026-11-25',status:'open',facts:[{id:'m1',text:'<img src=x onerror=window.BAD=1>'}],topics:[],notes:''}}};
        window.Native={
          memoryAutomationSnapshot:()=>JSON.stringify(automation),
          memoryAutomationCommand:json=>{const c=JSON.parse(json);commands.push(c);if(c.operation==='configure')Object.assign(automation.config,c);return '';},
          memoryAutomationExport:()=>commands.push({operation:'export'})
        };
        """)
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.evaluate("tab('settings')")
        page.locator('#memory-panel').evaluate("(node)=>{for(let p=node;p;p=p.parentElement)if(p.tagName==='DETAILS')p.open=true;}")
        panel = page.locator('#memory-automation')
        expect(panel).to_be_visible()
        assert page.locator('#memory-panel #memory-automation').count() == 1
        expect(panel.locator('form').first.locator('input')).to_have_count(3)
        expect(panel.locator('input[name=search]')).not_to_be_checked()
        expect(panel.locator('input[name=maxQueries],input[name=zone],input[name=period-news]')).to_have_count(0)
        panel.locator('input[name=search]').check()
        panel.get_by_role('button', name='保存设置', exact=True).click()
        assert page.evaluate("commands.some(c=>c.operation==='configure'&&c.search===true&&!('maxQueries' in c)&&!('periods' in c)&&!('zone' in c))")
        panel.locator('input[name=notify]').check()
        panel.get_by_role('button', name='刷新记录', exact=True).click()
        expect(panel.locator('input[name=notify]')).to_be_checked()
        event = panel.locator('details').filter(has=page.locator('summary', has_text='公开产品发布'))
        event.locator(':scope > summary').click()
        event.get_by_role('button', name='暂停', exact=True).click()
        assert page.evaluate("commands.some(c=>c.operation==='pause'&&c.id==='one')")
        # Refresh replaces event nodes, but does not rebuild the editable settings form.
        day = panel.locator('details').filter(has=page.locator('summary', has_text='2026-11-25'))
        day.locator(':scope > summary').click()
        expect(day.locator('pre')).to_contain_text('<img src=x onerror=window.BAD=1>')
        assert page.evaluate('!window.BAD')
        day.locator('textarea').fill('今天的补充笔记')
        day.get_by_role('button', name='保存每日笔记', exact=True).click()
        assert page.evaluate("commands.some(c=>c.operation==='dayEdit'&&c.notes==='今天的补充笔记')")
        # Editing a tracking query preserves its hidden schedule and priority.
        event = panel.locator('details').filter(has=page.locator('summary', has_text='公开产品发布'))
        event.locator(':scope > summary').click()
        event.get_by_role('button', name='修改', exact=True).click()
        query = panel.get_by_label('公开事件或关键词')
        query.fill('公开产品 官方新公告')
        panel.get_by_role('button', name='保存追踪', exact=True).click()
        assert page.evaluate("commands.some(c=>c.operation==='add'&&c.title==='公开产品发布'&&c.kind==='product'&&c.priority===2&&c.query==='公开产品 官方新公告')")
        query.fill('新的软件版本发布')
        panel.get_by_role('button', name='开始联网追踪', exact=True).click()
        assert page.evaluate("commands.some(c=>c.operation==='add'&&c.title==='新的软件版本发布'&&c.kind==='product'&&c.priority===1)")
        panel.get_by_role('button', name='导出自动记忆与追踪记录').click()
        assert page.evaluate("commands.some(c=>c.operation==='export')")
        assert not errors, errors
        browser.close()
        print('PASS: embedded long-term-memory controls, hidden-setting retention, automatic event categories, draft preservation, event actions, daily notes, export and escaped source content')
finally:
    server.shutdown()
    server.server_close()

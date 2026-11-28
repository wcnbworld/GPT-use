"""Local browser checks. Native overlay and Android system permission flows need a device."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from tempfile import TemporaryDirectory
from datetime import datetime, timezone
import json
from PIL import Image
from playwright.sync_api import sync_playwright, expect

root = Path(__file__).resolve().parents[1]
assets = root / 'app/src/main/assets'
output = root / 'artifacts'

class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self, format, *args):
        pass

server = ThreadingHTTPServer(('127.0.0.1', 0), partial(QuietHandler, directory=str(assets)))
Thread(target=server.serve_forever, daemon=True).start()
url = f'http://127.0.0.1:{server.server_port}'
checks = []

try:
    with sync_playwright() as playwright, TemporaryDirectory() as temporary:
        browser = playwright.chromium.launch(headless=True)
        context = browser.new_context(viewport={'width': 390, 'height': 844}, device_scale_factor=2)
        page = context.new_page()
        errors = []
        page.on('pageerror', lambda error: errors.append(str(error)))
        page.clock.install(time=datetime(2026, 10, 4, 12, 0, tzinfo=timezone.utc))
        page.goto(url)
        expect(page.locator('#status-label')).to_have_count(0)
        assert page.evaluate('state.action') == 'idle'
        assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
        page.screenshot(path=str(output / '首页预览.png'), full_page=True,style='.bottom-nav{position:absolute;bottom:0}')
        checks.append('390px layout loads without horizontal overflow')
        assert page.evaluate("document.getElementById('chat-form').compareDocumentPosition(document.getElementById('home-assistant')) & Node.DOCUMENT_POSITION_FOLLOWING")
        assert page.evaluate("document.querySelector('#chat-section .section-heading').nextElementSibling.id")=='chat-messages'
        expect(page.locator('#home-assistant')).not_to_have_attribute('open','')
        page.locator('.app-header [data-tab="settings"]').click()
        assert page.evaluate("document.querySelectorAll('#page-settings > details.settings-category').length")==6
        assert page.evaluate("document.querySelectorAll('#page-settings > details[open]').length")==0
        page.screenshot(path=str(output/'设置页精简预览.png'),full_page=True,style='.bottom-nav{position:absolute;bottom:0}')
        page.locator('#settings-category-chat').evaluate('(node)=>node.open=true')
        page.locator('#page-settings .settings-fold').filter(has=page.locator('#ai-model')).locator('summary').first.click()
        expect(page.locator('#ai-model')).to_be_visible()
        page.locator('#ai-model').fill('未保存的模型草稿')
        page.locator('#page-settings .settings-fold').filter(has=page.locator('#ai-model')).locator('summary').first.click()
        page.locator('#page-settings .settings-fold').filter(has=page.locator('#ai-model')).locator('summary').first.click()
        expect(page.locator('#ai-model')).to_have_value('未保存的模型草稿')
        page.reload()
        checks.append('chat input precedes optional speech/phone controls; settings start folded, expand on demand and preserve unsaved fields')


        assert page.locator('.vitals, .interaction-grid, .focus-banner').count() == 0
        expect(page.locator('#page-home #chat-form')).to_be_visible()
        expect(page.locator('#page-home #screen-share')).to_be_visible()
        assert page.locator('nav button').count() == 3
        assert page.locator('nav button').evaluate_all("nodes=>nodes.map(n=>n.dataset.tab)")==['home','notes','clock']
        assert page.locator('nav button span').all_text_contents() == ['桌宠','笔记','时钟']
        assert page.locator('.app-header [data-tab="settings"]').count() == 1
        expect(page.locator('.app-header [data-tab="settings"]')).to_be_visible()
        page.locator('#hero-pet').click()
        page.wait_for_function("state.action === 'touch'")
        expect(page.locator('#status-label')).to_have_count(0)
        page.clock.fast_forward(5000)
        expect(page.locator('#status-label')).to_have_count(0)
        assert page.evaluate('state.action') == 'idle'
        checks.append('home integrates chat and screen reading, removes retired controls, keeps one top-right settings entry, and supports touching the pet')

        page.locator('nav [data-tab="clock"]').click()
        assert page.locator('.focus-panel, #focus-primary, #timer-value, #focus-total').count()==0
        expect(page.locator('#alarm-panel')).to_be_visible()
        page.locator('#alarm-time').fill('08:30');page.locator('#alarm-text').fill('起床');page.locator('#alarm-form button').click()
        expect(page.locator('#toast')).to_contain_text('安卓安装版')
        assert page.locator('#page-clock #tasks-panel').count()==0
        page.locator('nav [data-tab="notes"]').click()
        expect(page.locator('#page-notes #tasks-panel')).to_be_visible()
        assert page.locator('#page-notes #alarm-panel, #page-notes #countdown-panel').count()==0
        expect(page.locator('#tasks-form')).to_be_hidden()
        expect(page.locator('#tasks-type-filter')).to_have_value('all')
        assert page.locator('#task-kind').get_attribute('type')=='hidden'
        page.locator('[data-task-type="note"]').click()
        expect(page.locator('#task-kind')).to_have_value('note');expect(page.locator('#task-when-label')).to_be_hidden()
        page.locator('[data-task-type="todo"]').click()
        page.locator('#new-note').click()
        expect(page.locator('#task-kind')).to_have_value('todo');expect(page.locator('#task-when-label')).to_be_hidden();page.locator('#todo-remind').check();expect(page.locator('#task-when-label')).to_be_visible()
        page.locator('#task-edit-cancel').click()
        checks.append('clock and notes have independent navigation, separate alarms from tagged todos/notes, and explains Android-only scheduling')

        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('[data-setting="touchThrough"]')).to_have_attribute('aria-checked','false')
        page.locator('#opacity-setting').evaluate("el => { el.value='65'; el.dispatchEvent(new Event('change',{bubbles:true})); }")
        expect(page.locator('#opacity-output')).to_have_text('65%')
        page.locator('[data-setting="touchThrough"]').click()
        expect(page.locator('[data-setting="touchThrough"]')).to_have_attribute('aria-checked','true')
        page.locator('[data-setting="snap"]').click()
        expect(page.locator('[data-setting="snap"]')).to_have_attribute('aria-checked', 'false')
        page.locator('#size-setting').evaluate("el => { el.value='160'; el.dispatchEvent(new Event('change',{bubbles:true})); }")
        expect(page.locator('#size-output')).to_have_text('160 dp')
        page.reload()
        expect(page.locator('#status-label')).to_have_count(0)
        assert page.evaluate('state.action') == 'idle'
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('[data-setting="snap"]')).to_have_attribute('aria-checked', 'false')
        expect(page.locator('#size-output')).to_have_text('160 dp')
        expect(page.locator('#opacity-output')).to_have_text('65%')
        expect(page.locator('[data-setting=touchThrough]')).to_have_attribute('aria-checked','true')
        page.locator('[data-setting=touchThrough]').click()
        page.locator('#opacity-setting').evaluate("el => { el.value='100'; el.dispatchEvent(new Event('change',{bubbles:true})); }")
        expect(page.locator('#opacity-output')).to_have_text('100%')
        expect(page.locator('#edge-mode')).to_have_value('head')
        page.locator('#edge-mode').select_option('tab')
        page.reload()
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('#edge-mode')).to_have_value('tab')
        page.locator('#edge-mode').select_option('full')
        page.reload()
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('#edge-mode')).to_have_value('full')
        checks.append('settings including head/tab/full edge modes persist across reload')

        page.locator('nav [data-tab="home"]').click()
        page.locator('#overlay-switch').click()
        expect(page.locator('#floating-pet')).to_be_visible()
        page.locator('#close-floating').click()
        expect(page.locator('#floating-pet')).to_be_hidden()
        checks.append('browser overlay can be started and dismissed')

        page.evaluate("tab('chat')")
        expect(page.locator('.page.active')).to_have_attribute('id', 'page-home')
        assert page.locator('#chat-section').bounding_box()['y'] >= 70
        assert page.locator('#chat-section').bounding_box()['y'] < 160
        expect(page.locator('#ai-status')).to_have_text('浏览器演示 · 不调用 API')
        page.locator('#chat-input').fill('你好，我今天有点累')
        page.locator('#chat-send').click()
        expect(page.locator('#chat-messages')).to_contain_text('界面演示回复')
        page.locator('#screen-share').click()
        expect(page.locator('#toast')).to_have_text('系统画面共享请在安卓安装版开启')
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        page.locator('#ai-key').fill('test-placeholder-key')
        page.get_by_role('button', name='保存 AI 设置').click()
        expect(page.locator('#ai-key')).to_have_value('')
        assert 'test-placeholder-key' not in page.evaluate('JSON.stringify(localStorage)')
        checks.append('chat demo is labeled, screen sharing is unavailable in browser, and keys are not stored by the browser')

        page.locator('#memory-entry-editor').evaluate('(editor)=>editor.open=true')
        page.locator('#memory-text').fill('我喜欢科幻小说，称呼我小林。')
        page.locator('#memory-save').click()
        expect(page.locator('#memory-list')).to_contain_text('我喜欢科幻小说')
        expect(page.locator('#memory-count')).to_have_text('1 / 30 条')
        page.reload()
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('#memory-list')).to_contain_text('小林')
        page.locator('#memory-list details').filter(has_text='我喜欢科幻小说，称呼我小林。').evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button', name='修改记忆：我喜欢科幻小说，称呼我小林。', exact=True).click()
        page.locator('#memory-entry-editor').evaluate('(editor)=>editor.open=true')
        page.locator('#memory-text').fill('<img src=x onerror="window.memoryInjected=true"> 我现在喜欢推理小说')
        page.locator('#memory-save').click()
        expect(page.locator('#memory-list')).to_contain_text('我现在喜欢推理小说')
        assert page.locator('#memory-list img').count() == 0
        assert page.evaluate('Boolean(window.memoryInjected)') is False
        page.locator('#memory-enabled').uncheck()
        expect(page.locator('#memory-auto')).to_be_disabled()
        page.reload()
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('#memory-enabled')).not_to_be_checked()
        expect(page.locator('#memory-list')).to_contain_text('推理小说')
        page.locator('#memory-enabled').check()
        page.on('dialog', lambda dialog: dialog.accept())
        page.locator('#memory-clear').click()
        expect(page.locator('#memory-count')).to_have_text('0 / 30 条')
        checks.append('memory demo supports persisted add/edit, safe text rendering, disable without deletion, and clear')

        page.locator('#memory-category').select_option('plan')
        page.locator('#memory-entry-editor').evaluate('(editor)=>editor.open=true')
        page.locator('#memory-text').fill('本周读完一本书')
        page.locator('#memory-save').click()
        page.locator('#memory-list details').filter(has=page.locator('button',has_text='标记完成')).first.evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button', name='标记完成', exact=True).click()
        page.locator('#memory-filter').select_option('completed')
        expect(page.locator('#memory-list')).to_contain_text('已完成')
        page.reload()
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('#memory-list')).to_contain_text('已完成')
        page.locator('#memory-list details').filter(has=page.locator('button',has_text='恢复计划')).first.evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button', name='恢复计划', exact=True).click()
        page.locator('#memory-category').select_option('plan')
        page.locator('#memory-entry-editor').evaluate('(editor)=>editor.open=true')
        page.locator('#memory-text').fill('每天读十页')
        page.locator('#memory-save').click()
        page.locator('#memory-list details').first.evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button', name='合并', exact=True).first.click()
        page.locator('#memory-merge-text').fill('本周读完一本书，每天读十页')
        page.locator('#memory-merge-form').get_by_role('button', name='保存合并', exact=True).click()
        expect(page.locator('#memory-count')).to_have_text('1 / 30 条')
        expect(page.locator('#memory-list')).to_contain_text('每天读十页')
        page.locator('#memory-filter').select_option('preference')
        expect(page.locator('#memory-list')).to_contain_text('这个分类暂时没有记忆')
        page.locator('#memory-filter').select_option('all')
        page.locator('#bubble-seconds').fill('30')
        page.get_by_role('button', name='保存气泡设置', exact=True).click()
        page.reload()
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('#bubble-seconds')).to_have_value('30')
        expect(page.locator('#memory-list')).to_contain_text('每天读十页')
        expect(page.locator('#proactive-status-settings')).to_contain_text('浏览器演示')
        checks.append('memory categories, completed plans, restore, selected merge and bubble duration persist across reload')

        images = []
        for index, color in enumerate(['#8875a4', '#b39ac5']):
            file = Path(temporary) / f'{index:03}.png'
            Image.new('RGBA', (64, 64), color).save(file)
            images.append(str(file))
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
        page.get_by_role('button', name='导入待机图片', exact=True).click()
        page.locator('#image-picker').set_input_files(images)
        expect(page.locator('#pack-count')).to_have_text('1 / 12 已替换')
        expect(page.locator('.library-card').first.locator('.library-badge')).to_have_text('2 帧 · 已导入')
        page.reload()
        expect(page.locator('#status-label')).to_have_count(0)
        assert page.evaluate('state.action') == 'idle'
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
        expect(page.locator('#pack-count')).to_have_text('1 / 12 已替换')
        expect(page.locator('.library-card').first.locator('.library-badge')).to_have_text('2 帧 · 已导入')
        # One active library survives four taps and reload; browser cannot access camera.
        expect(page.locator('#library-pack')).to_have_count(0)
        page.locator('nav [data-tab="home"]').click()
        expect(page.locator('#appearance-switch')).to_have_count(0)
        expect(page.locator('#appearance-label')).to_have_text('形象 · 自定义')
        before=page.evaluate('state.interactions')
        page.locator('#hero-pet').click(click_count=4, delay=70)
        page.clock.fast_forward(500)
        expect(page.locator('#toast')).to_contain_text('安卓安装版')
        assert page.evaluate('state.appearance')=='q'
        assert page.evaluate('state.interactions')==before
        page.reload()
        expect(page.locator('#appearance-label')).to_have_text('形象 · 自定义')
        assert page.evaluate('state.customActions.idle')==2
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
        expect(page.locator('.library-card').first.locator('.library-badge')).to_have_text('2 帧 · 已导入')
        checks.append('single library preserves imported frames; four taps invoke outside without switching appearance or leaking single clicks')

        page.get_by_role('button', name='导入进食图片', exact=True).click()
        page.locator('#image-picker').set_input_files({'name': 'broken.png', 'mimeType': 'image/png', 'buffer': b'not a real image'})
        expect(page.locator('#toast')).to_have_text('图片损坏')
        expect(page.locator('#pack-count')).to_have_text('1 / 12 已替换')
        page.locator('.library-card').first.get_by_role('button', name='恢复样本').click()
        expect(page.locator('#pack-count')).to_have_text('0 / 12 已替换')
        checks.append('multi-frame import persists, invalid files preserve old actions, reset removes imported frames')

        for width in [320, 360, 430]:
            page.set_viewport_size({'width': width, 'height': 844})
            for name in ['home', 'clock', 'notes', 'actions', 'settings']:
                selector = '.app-header [data-tab="settings"]' if name == 'settings' else f'nav [data-tab="{name}"]'
                if name=='actions':
                    page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
                else:page.locator(selector).click()
                assert page.evaluate('document.documentElement.scrollWidth <= innerWidth'), f'Overflow on {name} at {width}px'
        checks.append('all five pages including integrated home chat have no horizontal overflow at 320, 360, 390 and 430px')
        assert not errors, errors
        # Simulate upgrading a user who last selected the legacy normal pack.
        page.evaluate("delete browserState.singleAppearancePack;browserState.appearance='normal';browserState.actionCatalog.normal.items[2].trigger='click4';browserState.actionCatalog.normal.items[2].fps=24;saveBrowser()")
        page.reload()
        assert page.evaluate('state.appearance')=='normal'
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
        assert page.evaluate("rulesFor().find(r=>r.id==='touch').trigger")=='manual'
        assert page.evaluate("rulesFor().find(r=>r.id==='touch').fps")==24
        expect(page.locator('#library-pack')).to_have_count(0)
        page.reload()
        assert page.evaluate('state.appearance')=='normal'
        assert not errors,errors
        checks.append('legacy selected normal appearance survives migration and reload; old click4 action keeps its metadata as manual preview')
        checks.append('no browser JavaScript errors during checks')
        browser.close()
finally:
    server.shutdown()
    server.server_close()

(output / 'browser-checks.json').write_text(json.dumps({'passed': checks}, ensure_ascii=False, indent=2))
for check in checks:
    print('PASS:', check)

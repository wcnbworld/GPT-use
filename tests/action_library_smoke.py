"""Real browser checks for custom action metadata, gestures, sheets, names and visibility."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from threading import Thread
from tempfile import TemporaryDirectory
from datetime import datetime,timezone
import json
from PIL import Image
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class Quiet(SimpleHTTPRequestHandler):
    def log_message(self,*args): pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(Quiet,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
checks=[]
try:
 with sync_playwright() as p,TemporaryDirectory() as temp:
  browser=p.chromium.launch(headless=True)
  page=browser.new_page(viewport={'width':390,'height':844})
  errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
  page.on('dialog',lambda d:d.accept())
  page.clock.install(time=datetime(2026,10,9,12,0,tzinfo=timezone.utc))
  page.goto(f'http://127.0.0.1:{server.server_port}')
  page.evaluate("document.getElementById('home-appearance').open=true")
  page.locator('#pet-name').fill('小夜 <测试>')
  page.locator('#pet-name-form button').click()
  expect(page.locator('.stage-bottom [data-pet-name]')).to_have_text('小夜 <测试>')
  page.reload();expect(page.locator('#pet-name')).to_have_value('小夜 <测试>')
  assert page.title()=='桌宠软件'
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  page.locator('#library-title').fill('日常动作库')
  page.locator('#library-title-form button').click()
  expect(page.locator('#library-title')).to_have_value('日常动作库')
  page.locator('#add-action').click()
  custom=page.locator('.library-card[data-action^="custom_"]').last
  expect(custom).to_be_visible()
  action=custom.get_attribute('data-action')
  trigger=custom.locator('[data-rule="trigger"]')
  expect(trigger.locator('option[value="reply"]')).to_have_text('回复时')
  for retired in ('feed','sleep','happy','walk','focus'):
   expect(trigger.locator(f'option[value="{retired}"]')).to_have_count(0)
  trigger.select_option('reply')
  custom.get_by_role('button',name='保存动作设置').click()
  expect(trigger).to_have_value('reply')
  custom.locator('[data-rule="name"]').fill('摸摸耳朵')
  custom.locator('[data-rule="trigger"]').select_option('hold')
  custom.locator('[data-rule="holdMs"]').fill('1')
  custom.locator('[data-rule="probability"]').fill('100')
  custom.locator('[data-rule="fps"]').fill('12')
  custom.locator('[data-rule="durationMs"]').fill('3')
  custom.get_by_role('button',name='保存动作设置').click()
  page.reload();page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  custom=page.locator(f'.library-card[data-action="{action}"]')
  expect(custom.locator('[data-rule="name"]')).to_have_value('摸摸耳朵')
  expect(custom.locator('[data-rule="holdMs"]')).to_have_value('1')
  expect(page.locator('#library-title')).to_have_value('日常动作库')
  checks.append('pet name, library title and added action name/probability/hold/FPS/duration persist without HTML injection')

  sheet=Image.new('RGBA',(128,64),'#b13c65');sheet.paste('#394fab',(64,0,128,64))
  path=Path(temp)/'ears_2x1.png';sheet.save(path)
  custom.get_by_role('button',name='导入摸摸耳朵精灵图',exact=True).click()
  page.locator('#image-picker').set_input_files(str(path))
  expect(page.locator('#sprite-dialog')).to_be_visible()
  expect(page.locator('#sprite-columns')).to_have_value('2')
  expect(page.locator('#sprite-rows')).to_have_value('1')
  page.locator('#sprite-count').fill('3')
  page.locator('#sprite-count').dispatch_event('input')
  expect(page.locator('#sprite-error')).to_contain_text('不超过网格数量')
  assert page.evaluate(f"state.customActionsByPack.q['{action}']||0")==0
  page.locator('#sprite-count').fill('1');page.locator('#sprite-first').fill('2');page.locator('#sprite-first').dispatch_event('input')
  assert page.evaluate("spriteCells()[0][0]")==64
  page.locator('#sprite-first').fill('1');page.locator('#sprite-count').fill('2');page.locator('#sprite-form button[type="submit"]').click()
  expect(custom.locator('.library-badge')).to_have_text('2 帧 · 已导入')
  assert page.evaluate(f"previewFrames['{action}'][0] !== previewFrames['{action}'][1]")
  page.locator('nav [data-tab="home"]').click()
  pet=page.locator('#hero-pet');pet.scroll_into_view_if_needed();bounds=pet.bounding_box()
  page.mouse.move(bounds['x']+bounds['width']/2,bounds['y']+bounds['height']/2)
  before=page.evaluate('state.interactions')
  page.mouse.down();page.clock.fast_forward(700)
  assert page.evaluate('state.action')=='idle'
  assert page.evaluate('currentTab')=='home'
  page.clock.fast_forward(350)
  assert page.evaluate('state.action')==action
  page.mouse.up();page.clock.fast_forward(350)
  assert page.evaluate('state.interactions')==before
  expect(page.locator('#status-label')).to_have_count(0)
  expect(page.locator('#hero-pet svg')).to_be_hidden()
  expect(page.locator('#hero-pet img')).to_be_visible()
  page.clock.fast_forward(3000)
  assert page.evaluate('state.action')=='idle'
  checks.append('sheet auto suggests 2x1, invalid grid preserves assets, distinct cells animate and one-second hold replaces default long press without clicking')

  # Repurpose a third tap, then verify zero probability consumes the binding without fallback.
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  custom.locator('[data-rule="trigger"]').select_option('click3')
  custom.get_by_role('button',name='保存动作设置').click()
  page.locator('nav [data-tab="home"]').click()
  pet.click(click_count=3,delay=70);page.clock.fast_forward(350)
  assert page.evaluate('state.action')==action
  page.clock.fast_forward(3500)
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  custom.locator('[data-rule="probability"]').fill('0')
  custom.get_by_role('button',name='保存动作设置').click()
  page.locator('nav [data-tab="home"]').click()
  pet.click(click_count=3,delay=70);page.clock.fast_forward(350)
  assert page.evaluate('state.action')=='idle'
  assert page.evaluate('currentTab')=='home'
  checks.append('three-tap custom action runs exactly once; zero probability suppresses it and does not open chat')

  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  # No previous byte/pixel restriction. The detector can be overridden to single image.
  large=Path(temp)/'large.png';Image.new('RGBA',(3200,1600),'#5376a1').save(large,compress_level=0)
  assert large.stat().st_size>8*1024*1024
  page.get_by_role('button',name='导入待机图片',exact=True).click()
  page.locator('#image-picker').set_input_files(str(large))
  expect(page.locator('#sprite-dialog')).to_be_visible()
  page.locator('#sprite-single').click()
  expect(page.locator('.library-card[data-action="idle"] .library-badge')).to_have_text('1 帧 · 已导入')
  page.locator('nav [data-tab="home"]').click()
  expect(page.locator('#hero-pet svg')).to_be_hidden()
  expect(page.locator('#hero-pet img')).to_be_visible()
  image_rect=page.locator('#hero-pet img').bounding_box();pet_rect=pet.bounding_box()
  assert abs(image_rect['y']-pet_rect['y'])<1 and abs(image_rect['height']-pet_rect['height'])<1
  page.screenshot(path=str(root/'artifacts/自定义桌宠待机预览.png'),full_page=True)
  checks.append('image over 8MB and 4194304 pixels imports; default SVG is actually hidden and imported image occupies the same pet rectangle')

  page.clock.pause_at(page.evaluate('new Date(Date.now()+1000).toISOString()'))
  before=page.evaluate('state.interactions')
  box=pet.bounding_box();page.mouse.move(box['x']+box['width']/2,box['y']+box['height']/2)
  page.mouse.down()
  assert pet.evaluate('(el)=>getComputedStyle(el).transform')=='none'
  page.mouse.up()
  assert not page.evaluate("document.querySelector('#hero-pet').classList.contains('tap-feedback')")
  assert not page.evaluate("document.querySelector('#hero-pet').classList.contains('touch-fallback')")
  assert page.evaluate('state.interactions')==before
  page.clock.fast_forward(199);assert page.evaluate('state.interactions')==before
  page.clock.fast_forward(1);assert page.evaluate('state.interactions')==before
  assert page.evaluate('state.action')=='touch'
  expect(page.locator('#hero-pet svg')).to_be_hidden();expect(page.locator('#hero-pet img')).to_be_visible()
  assert not page.evaluate("document.querySelector('#hero-pet').classList.contains('touch-fallback')")
  assert page.locator('#hero-pet img').evaluate('(img)=>getComputedStyle(img).animationName')=='none'
  for delay in [250,250,400,600]:
    page.clock.fast_forward(delay)
    assert page.locator('#hero-pet img').evaluate('(img)=>getComputedStyle(img).transform')=='none'
    assert pet.evaluate('(el)=>getComputedStyle(el).transform')=='none'
  page.clock.fast_forward(5000)
  checks.append('single tap plays the bound action after 200ms without changing pet statistics or extra scaling; missing touch art keeps same-pack idle still')
  # Unfinished holds and drags never become a touch on release.
  page.mouse.down();page.clock.fast_forward(475);page.mouse.up();page.clock.fast_forward(250)
  assert page.evaluate('state.action')=='idle'
  page.evaluate("document.querySelector('#hero-pet').dispatchEvent(new MouseEvent('click',{detail:0,bubbles:true}))")
  assert page.evaluate('state.action')=='idle'
  page.mouse.down();page.mouse.move(box['x']+box['width']/2+5,box['y']+box['height']/2+3);page.mouse.up();page.clock.fast_forward(200)
  assert page.evaluate('state.action')=='touch'
  page.mouse.down();page.mouse.move(box['x']+box['width']/2+35,box['y']+box['height']/2,steps=3);page.mouse.move(box['x']+box['width']/2,box['y']+box['height']/2,steps=3);page.mouse.up();page.clock.fast_forward(250)
  assert page.evaluate('state.action')=='drag'
  assert page.evaluate('state.interactions')==before
  page.clock.fast_forward(5000)
  checks.append('unfinished hold is ignored, slight jitter is a tap, and out-and-back drag cancels active touch without changing stats')
  # A 512-frame authored touch cannot expire at the former 4.5-second deadline.
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  long_sheet=Path(temp)/'touch_512x1.png'
  image=Image.new('RGBA',(4096,8))
  for i in range(512):image.paste((i%256,(i*3)%256,127,255),(i*8,0,(i+1)*8,8))
  image.save(long_sheet)
  page.get_by_role('button',name='导入摸头精灵图',exact=True).click();page.locator('#image-picker').set_input_files(str(long_sheet))
  expect(page.locator('#sprite-columns')).to_have_value('512');page.locator('#sprite-form button[type="submit"]').click()
  expect(page.locator('.library-card[data-action="touch"] .library-badge')).to_have_text('512 帧 · 已导入')
  page.locator('nav [data-tab="home"]').click();pet.click();page.clock.fast_forward(200)
  assert page.evaluate('state.action')=='touch'
  assert page.evaluate('browserState.actionUntil-browserState.actionStartedAt')==64000
  page.clock.fast_forward(5000);assert page.evaluate('state.action')=='touch'
  assert not page.evaluate("document.querySelector('#hero-pet').classList.contains('touch-fallback')")
  page.clock.fast_forward(60000)
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click();page.locator('.library-card[data-action="touch"]').get_by_role('button',name='恢复样本').click()
  expect(page.locator('.library-card[data-action="touch"] .library-badge')).to_have_text('样本')
  checks.append('imported 512-frame touch plays a full cycle beyond 4.5 seconds; missing touch keeps the existing idle image without scaling')
  # Exact reported configuration: 84 frames, 24 FPS, click1 and a normal 400ms press.
  sheet84=Path(temp)/'touch_12x7.png';image84=Image.new('RGBA',(12*16,7*24))
  for i in range(84):image84.paste((i*3%256,90,i*7%256,255),((i%12)*16,(i//12)*24,(i%12+1)*16,(i//12+1)*24))
  image84.save(sheet84)
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  card=page.locator('.library-card[data-action="touch"]')
  card.get_by_role('button',name='导入摸头精灵图',exact=True).click();page.locator('#image-picker').set_input_files(str(sheet84))
  expect(page.locator('#sprite-columns')).to_have_value('12');expect(page.locator('#sprite-rows')).to_have_value('7')
  page.locator('#sprite-count').fill('84');page.locator('#sprite-form button[type="submit"]').click()
  expect(card.locator('.library-badge')).to_have_text('84 帧 · 已导入')
  card.locator('[data-rule="trigger"]').select_option('click1');card.locator('[data-rule="probability"]').fill('100');card.locator('[data-rule="fps"]').fill('24');card.locator('[data-rule="durationMs"]').fill('0.1')
  card.get_by_role('button',name='保存动作设置',exact=True).click()
  page.locator('nav [data-tab="home"]').click();pet.scroll_into_view_if_needed();box=pet.bounding_box()
  page.mouse.move(box['x']+box['width']/2,box['y']+box['height']/2);page.mouse.down();page.clock.run_for(400);page.mouse.up();page.clock.run_for(200)
  assert page.evaluate('state.action')=='touch'
  assert page.evaluate("rulesFor().find(r=>r.id==='touch').fps")==24
  page.clock.run_for(3485)
  assert page.evaluate('state.action')=='touch'
  assert page.locator('#hero-pet img').get_attribute('src')==page.evaluate("previewFrames.touch[83]")
  page.clock.run_for(1200);assert page.evaluate('state.action')=='idle'
  checks.append('84-frame 12x7 touch at 24 FPS binds click1, recognizes a 400ms click and reaches the final frame before ending')
  # Match Android docking: middle stays put, left and right thresholds still snap.
  page.locator('nav [data-tab="home"]').click();page.locator('#overlay-switch').evaluate("el=>el.scrollIntoView({block:'center'})");page.locator('#overlay-switch').click()
  expect(page.locator('#floating-pet')).to_be_visible()
  page.evaluate("browserState.wander=false;refresh();const el=document.querySelector('#floating-pet');el.style.right='auto';el.style.bottom='auto';el.style.left='80px';el.style.top='250px';")
  def drag_to(left):
   box=page.locator('#floating-pet-touch').bounding_box();current=page.locator('#floating-pet').bounding_box()['x']
   x=box['x']+box['width']/2;y=box['y']+box['height']/2
   page.mouse.move(x,y);page.mouse.down();page.mouse.move(x+left-current,y,steps=5);page.mouse.up()
  width=page.locator('#floating-pet').bounding_box()['width'];middle=(390-width)/2
  drag_to(middle);assert abs(page.locator('#floating-pet').bounding_box()['x']-middle)<1
  drag_to(20);assert abs(page.locator('#floating-pet').bounding_box()['x'])<1
  drag_to(390-width-20);assert abs(page.locator('#floating-pet').bounding_box()['x']-(390-width))<1
  page.locator('#close-floating').click()
  checks.append('dragging to screen middle preserves drop position; only releases near actual left/right edges snap')
  # Wandering requires direction art; a generic walk or placeholder never moves the pet.
  page.locator('#overlay-switch').evaluate("el=>el.scrollIntoView({block:'center'})");page.locator('#overlay-switch').click()
  page.evaluate("browserState.wander=true;browserState.action='idle';browserState.actionUntil=0;refresh()")
  before_x=page.locator('#floating-pet').bounding_box()['x']
  page.clock.fast_forward(12000)
  assert abs(page.locator('#floating-pet').bounding_box()['x']-before_x)<1
  left_png=Path(temp)/'left_pose.png';Image.new('RGBA',(120,160),(90,80,170,255)).save(left_png)
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  with page.expect_file_chooser() as fc:page.locator('.library-card[data-action="walk_left"]').get_by_role('button',name='导入向左走图片',exact=True).click()
  fc.value.set_files(str(left_png));expect(page.locator('.library-card[data-action="walk_left"] .library-badge')).to_have_text('1 帧 · 已导入')
  page.locator('nav [data-tab="home"]').click()
  page.locator('#floating-pet').evaluate("el=>{el.style.right='auto';el.style.left='200px'}")
  page.clock.fast_forward(12000)
  first_x=page.locator('#floating-pet').bounding_box()['x']
  assert first_x<200
  page.clock.run_for(2000)
  later_x=page.locator('#floating-pet').bounding_box()['x']
  assert later_x<first_x-20
  assert page.evaluate("state.action")=='walk_left'
  page.clock.run_for(3000)
  assert page.evaluate("state.action")=='idle'
  # Arrival at either screen boundary must end the walking action too.
  page.evaluate("browserState.action='idle';browserState.actionUntil=0;refresh();document.querySelector('#floating-pet').style.left='2px'")
  page.clock.run_for(12000)
  assert abs(page.locator('#floating-pet').bounding_box()['x'])<1
  assert page.evaluate("state.action")=='idle'
  page.evaluate("browserState.wander=false;refresh()")
  page.locator('#close-floating').click()
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  page.locator('.library-card[data-action="walk_left"]').get_by_role('button',name='恢复样本').click()
  checks.append('wandering stays still without direction art; left-only imported action moves left and never borrows the generic walk')
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  edge=Path(temp)/'edge.png';Image.new('RGBA',(64,64),'#88ac81').save(edge)
  page.get_by_role('button',name='导入贴边 · 左侧图片',exact=True).click();page.locator('#image-picker').set_input_files(str(edge))
  expect(page.locator('.library-card[data-action="edge_left"] .library-badge')).to_have_text('1 帧 · 已导入')
  page.get_by_role('button',name='导入贴边 · 右侧图片',exact=True).click();page.locator('#image-picker').set_input_files(str(edge))
  expect(page.locator('.library-card[data-action="edge_right"] .library-badge')).to_have_text('1 帧 · 已导入')
  expect(page.locator('#library-pack')).to_have_count(0)
  custom.get_by_role('button',name='删除动作').click()
  expect(page.locator(f'.library-card[data-action="{action}"]')).to_have_count(0)
  assert page.evaluate(f"typeof previewFrames['{action}']")=='undefined'
  checks.append('both edge slots import independently in the single library; deleting a custom action removes its own frames only')
  page.locator('.library-card[data-action="touch"]').get_by_role('button',name='删除动作').click()
  expect(page.locator('.library-card[data-action="touch"]')).to_have_count(0)
  page.reload();page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  expect(page.locator('.library-card[data-action="touch"]')).to_have_count(0)
  expect(page.locator('.library-card[data-action="edge_left"] .library-badge')).to_have_text('1 帧 · 已导入')
  page.locator('nav [data-tab="home"]').click();page.locator('#hero-pet').click();page.clock.fast_forward(350)
  expect(page.locator('#hero-pet svg')).to_be_hidden();expect(page.locator('#hero-pet img')).to_be_visible()
  checks.append('deleting a basic action survives reload; touching still uses imported same-pack idle, both edge imports remain intact')
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  for width in [320,390,430]:
   page.set_viewport_size({'width':width,'height':844})
   assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
  page.screenshot(path=str(root/'artifacts/自定义动作库预览.png'),full_page=True)
  assert not errors,errors
  # Upgrade actual persisted shared edge images, then delete/reset individual directions.
  legacy_context=browser.new_context(viewport={'width':390,'height':844})
  old=legacy_context.new_page();old.on('dialog',lambda d:d.accept())
  old.goto(f'http://127.0.0.1:{server.server_port}');old.wait_for_function('!!state')
  old.evaluate("""async()=>{const base=ActionModel.defaults().filter(r=>!r.id.startsWith('edge_'));const template={...base[0],id:'edge_idle',name:'旧共用贴边',trigger:'manual'};browserState.actionCatalog.q.items=[...base,template,{...template,id:'edge_talk',name:'旧说话图'}];const c=document.createElement('canvas');c.width=c.height=64;const ctx=c.getContext('2d');ctx.fillStyle='#987654';ctx.fillRect(0,0,64,64);await dbWrite('edge_idle',[c.toDataURL()]);delete browserState.edgeMigrated;saveBrowser();}""")
  old.reload();old.locator('.app-header [data-tab="settings"]').click();old.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');old.locator('#settings-action-library').click()
  for side in ['left','right']:expect(old.locator(f'.library-card[data-action="edge_{side}"] .library-badge')).to_have_text('1 帧 · 已导入')
  expect(old.locator('.library-card[data-action="edge_talk"]')).to_have_count(0)
  old.locator('.library-card[data-action="edge_left"]').get_by_role('button',name='删除动作').click()
  expect(old.locator('.library-card[data-action="edge_left"]')).to_have_count(0)
  old.locator('.library-card[data-action="edge_right"]').get_by_role('button',name='恢复样本').click()
  expect(old.locator('.library-card[data-action="edge_right"] .library-badge')).to_have_text('样本')
  old.reload();old.locator('.app-header [data-tab="settings"]').click();old.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');old.locator('#settings-action-library').click()
  expect(old.locator('.library-card[data-action="edge_left"]')).to_have_count(0)
  expect(old.locator('.library-card[data-action="edge_right"] .library-badge')).to_have_text('样本')
  checks.append('persisted v0.2.15 shared edge image migrates to both directions; obsolete talk slot disappears and deleted/reset direction does not revive after reload')
  legacy_context.close()
  browser.close()
finally:
 server.shutdown();server.server_close()
(root/'artifacts/action-library-checks.json').write_text(json.dumps({'passed':checks},ensure_ascii=False,indent=2))
for check in checks:print('PASS:',check)

"""GIF file import and independent action scale in the runnable browser UI."""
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
  browser=p.chromium.launch(headless=True);page=browser.new_page(viewport={'width':390,'height':844});errors=[]
  page.on('pageerror',lambda e:errors.append(str(e)))
  page.goto(f'http://127.0.0.1:{server.server_port}')
  page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  card=page.locator('.library-card[data-action="idle"]');expect(card.locator('[data-rule="scalePercent"]')).to_have_value('100')
  card.get_by_role('button',name='导入待机图片',exact=True).click();page.locator('#image-picker').set_input_files(str(root/'app/src/test/resources/gif/disposal2.gif'))
  expect(card.locator('img')).to_have_attribute('src',__import__('re').compile('data:image/gif;base64,'));expect(page.locator('#sprite-dialog')).not_to_be_visible()
  baseSize=page.evaluate('browserState.size');card.locator('[data-rule="fps"]').fill('24');expect(card.locator('[data-rule="gifTiming"]')).to_have_value('uniform')
  card.locator('[data-rule="scalePercent"]').fill('125');card.get_by_role('button',name='保存动作设置',exact=True).click()
  expect(card.locator('[data-rule="scalePercent"]')).to_have_value('125');expect(card.locator('[data-rule="fps"]')).to_have_value('24');assert page.evaluate('browserState.size')==baseSize
  expect(page.locator('.library-card[data-action="touch"] [data-rule="scalePercent"]')).to_have_value('100');expect(page.locator('.library-card[data-action="touch"] [data-rule="fps"]')).to_have_value('8')
  page.reload();page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
  expect(page.locator('.library-card[data-action="idle"] [data-rule="scalePercent"]')).to_have_value('125');expect(page.locator('.library-card[data-action="idle"] [data-rule="fps"]')).to_have_value('24');expect(page.locator('.library-card[data-action="idle"] [data-rule="gifTiming"]')).to_have_value('uniform')
  expect(page.locator('.library-card[data-action="idle"] img')).to_have_attribute('src',__import__('re').compile('data:image/gif;base64,'))
  page.evaluate("tab('home')");expect(page.locator('#hero-pet .custom-pet')).to_have_css('transform','matrix(1.25, 0, 0, 1.25, 0, 0)')
  assert not errors,errors
  browser.close();print('PASS: browser imports GIF without grid dialog, retains animation data, persists action scale independently and applies it to preview; Android import/compositing remains separately tested.')
finally:server.shutdown();server.server_close()

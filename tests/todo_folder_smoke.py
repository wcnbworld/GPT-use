"""Mock-native UI checks, not real Android notifications, OAuth or Drive authorization."""
from pathlib import Path
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from functools import partial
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
  page.on('pageerror',lambda e:errors.append(str(e)));page.on('dialog',lambda d:d.accept())
  page.add_init_script('''let sample;window.calls=[];let seq=0;
  function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.tasks={notifications:true,exact:true,items:[{id:'late',kind:'todo',text:'取快递',tags:['生活'],due:Date.now()-60000,created:1,done:false,delivered:false,reminderMode:'silent'},{id:'note1',kind:'note',text:'笔记正文',folder:'生活',tags:[],created:1}]};sample.cloud={email:'person@example.test',busy:false,notesStatus:'等待同步',notesFolder:{connected:false}};}return JSON.stringify(sample);}
  const push=()=>applyNative(JSON.parse(snapshot()));window.pushTasks=push;
  window.Native={snapshot,thumbnail:()=>'',taskAdd:()=>{throw Error('new todo path must not use legacy add')},todoSave:(id,text,tags,when,mode)=>{calls.push(['save',id,text,when,mode]);if(window.failTodo)return;let row=sample.tasks.items.find(r=>r.id===id);if(!row){row={id:'todo'+(++seq),kind:'todo',created:Date.now()};sample.tasks.items.push(row);}Object.assign(row,{text,tags:tags?tags.split(/[,，]/):[],due:when?new Date(when).getTime():0,reminderMode:mode,done:false,delivered:false});todoSaved(text);push();},taskChange:(id,op)=>{calls.push([op,id]);let row=sample.tasks.items.find(r=>r.id===id);if(op==='delete')sample.tasks.items=sample.tasks.items.filter(r=>r.id!==id);else row.done=op==='done';push();},todoSnooze:id=>{calls.push(['snooze',id]);Object.assign(sample.tasks.items.find(r=>r.id===id),{due:Date.now()+600000,delivered:false});push();},taskPermissions:()=>calls.push(['permissions']),cloudAction:(action)=>{calls.push([action]);if(action==='notes-folder-unlink'){sample.cloud.notesFolder={connected:false};push();return;}sample.cloud.busy=true;sample.cloud.status='正在选择文件夹';push();},cloudCancel:()=>{sample.cloud.busy=false;push();}};
  window.pickFolder=name=>{sample.cloud.notesFolder={connected:true,id:'folder1',name};sample.cloud.busy=false;push();};
  window.deliverTodo=id=>{sample.tasks.items.find(r=>r.id===id).delivered=true;push();};
  window.blockNotifications=()=>{sample.tasks.notifications=false;push();};
  ''')
  page.goto(f'http://127.0.0.1:{server.server_port}/');page.locator('nav [data-tab=notes]').click();page.locator('[data-task-type=todo]').click()
  expect(page.locator('#todo-overview')).to_be_visible();expect(page.locator('#notes-cloud-bar')).to_be_hidden();expect(page.locator('#notes-folders')).to_be_hidden()
  page.locator('#todo-quick-text').fill('买牛奶');page.locator('#todo-quick-add button').click();expect(page.locator('#todo-quick-text')).to_have_value('')
  assert page.evaluate('calls.at(-1)[4]')=='silent'
  row=page.locator('[data-task-id=todo1]');row.get_by_role('button',name='编辑 / 提醒',exact=True).click()
  expect(page.locator('#todo-remind')).not_to_be_checked();expect(page.locator('#task-when-label')).to_be_hidden()
  assert page.locator('#task-text').get_attribute('maxlength')=='200'
  page.locator('#todo-remind').check();expect(page.locator('#task-when-label')).to_be_visible();expect(page.locator('#todo-reminder-mode')).to_have_value('silent')
  page.locator('#task-when').fill('2030-01-02T15:00');page.evaluate('window.failTodo=true');page.locator('#task-save').click()
  expect(page.locator('#tasks-form')).to_be_visible();expect(page.locator('#task-text')).to_have_value('买牛奶')
  page.evaluate('window.failTodo=false');page.locator('#task-save').click();expect(page.locator('#tasks-form')).to_be_hidden();expect(row).to_contain_text('静音通知')
  page.locator('#todo-due-filter').select_option('overdue');expect(page.locator('#tasks-list')).to_contain_text('取快递');expect(page.locator('#tasks-list')).not_to_contain_text('买牛奶')
  page.evaluate('openTodos("todo1")');expect(row).to_have_class('task-row todo-card todo-highlight')
  page.evaluate('deliverTodo("todo1")');row.get_by_role('button',name='10分钟后提醒',exact=True).click();assert page.evaluate('calls.at(-1)')==['snooze','todo1']
  row.get_by_role('checkbox').check();assert page.evaluate('calls.at(-1)')==['done','todo1']
  page.evaluate('blockNotifications()');expect(page.locator('#todo-notice')).to_contain_text('通知未开启');page.locator('#todo-permissions').click();assert page.evaluate('calls.at(-1)')==['permissions']
  for width in [320,390,768]:
   page.set_viewport_size({'width':width,'height':900});assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
  page.set_viewport_size({'width':390,'height':844});page.screenshot(path=str(root/'artifacts/待办通知-v0.2.152.png'),full_page=True)
  page.locator('[data-task-type=note]').click();page.locator('#notes-drive-target summary').click();page.locator('#notes-folder-pick').click();expect(page.locator('#notes-folder-pick')).to_be_disabled()
  page.evaluate('Native.cloudCancel()');expect(page.locator('#notes-folder-current')).to_contain_text('原隐藏应用数据区')
  page.locator('#notes-folder-pick').click();page.evaluate('pickFolder("生活 <img src=x>")');expect(page.locator('#notes-folder-current')).to_contain_text('生活 <img src=x>');assert page.locator('#notes-folder-current img').count()==0
  page.locator('#notes-folder-pick').click();page.evaluate('Native.cloudCancel()');expect(page.locator('#notes-folder-current')).to_contain_text('生活 <img src=x>')
  page.locator('#notes-folder-unlink').click();expect(page.locator('#notes-folder-current')).to_contain_text('原隐藏应用数据区')
  assert not errors,errors
  browser.close();print('PASS: mock todo quick-add, silent default, editable time, failure input preservation, filters/completion/snooze, notification entry and permissions; folder pick/cancel keeps prior binding, explicit unlink, safe names and narrow layouts. Android notification delivery and real Google folder selection remain untested.')
finally:server.shutdown();server.server_close()

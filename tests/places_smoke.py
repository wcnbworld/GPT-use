"""Saved places UI with mock native storage; no GPS, map network or Android permission test."""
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
        accept={'value':True};page.on('dialog',lambda d:d.accept() if accept['value'] else d.dismiss())
        page.add_init_script('''let sample;window.calls=[];
        function snapshot(){if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.life={continuity:true,departure:{enabled:false,radius:100,hasHome:true,places:[{id:'old',name:'原常驻地点',latitude:31.2304,longitude:121.4737,accuracyMeters:null,createdAt:0,updatedAt:0}],status:'未开启'}};}return JSON.stringify(sample);}
        const push=()=>applyNative(JSON.parse(snapshot()));
        window.Native={snapshot,departureCheck:()=>{calls.push(['check']);const d=sample.life.departure;d.diagnostics=d.enabled?{probing:true,probeStatus:'正在检查当前位置'}:{probing:false,probeStatus:'请先开启出门提醒'};push();},thumbnail:()=>'',departureAddPlace:(name,meters)=>{calls.push(['add',name,meters]);sample.life.departure.adding=true;sample.life.departure.result='正在定位';push();},departureConfigure:(action,meters)=>{calls.push([action,meters]);const d=sample.life.departure;d.radius=meters;if(action==='clear'){d.places=[];d.hasHome=false;d.enabled=false;}else d.enabled=action==='on';push();},departurePlaceChange:payload=>{const v=JSON.parse(payload),d=sample.life.departure;calls.push([v.action,v.id,v.name]);if(v.action==='rename'){if(!v.name.trim()){d.result='地点名称不能为空';push();return;}d.places.find(r=>r.id===v.id).name=v.name;}if(v.action==='delete'){d.places=d.places.filter(r=>r.id!==v.id);d.hasHome=d.places.length>0;if(!d.hasHome)d.enabled=false;}if(v.action==='cancel')d.adding=false;push();}};
        window.finishPlace=()=>{const d=sample.life.departure;d.adding=false;d.hasHome=true;d.result='已保存地点';d.places.push({id:'work',name:'公司 <b>',latitude:31.24,longitude:121.48,accuracyMeters:18,createdAt:1793240000000,updatedAt:1793240000000});push();};window.pushPlaces=push;window.finishCheck=valid=>{const d=sample.life.departure;d.running=true;d.diagnostics={probing:false,received:2,accepted:valid?1:0,lastReceivedAt:Date.now(),provider:'gps',fixStatus:valid?'已收到有效定位':'定位精度不足，等待更准确位置',probeStatus:valid?'已取得更新的准确位置':'检查结束'};if(valid){d.lastFixAt=Date.now();d.status='距最近地点约20米，定位精度约15米';d.deliveryStatus='已确认在地点范围内，等待离开';}push();};
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/');page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-company').evaluate('(node)=>node.open=true');page.locator('#life-panel > summary').click();page.locator('#departure-places > summary').click()
        expect(page.locator('#departure-places-title')).to_have_text('查看已保存地点（1）')
        expect(page.locator('#departure-radius')).to_have_value('100')
        expect(page.locator('#departure-radius')).to_have_attribute('min','100')
        expect(page.locator('#departure-enabled')).not_to_be_checked()
        expect(page.locator('#departure-diagnostics')).to_contain_text('关闭时不会持续检测')
        page.locator('#departure-check').click();expect(page.locator('#departure-diagnostics')).to_contain_text('请先开启');expect(page.locator('#departure-enabled')).not_to_be_checked()
        page.locator('#departure-enabled').check();page.locator('#departure-form button[type=submit]').click()
        page.locator('#departure-check').click();expect(page.locator('#departure-check')).to_be_disabled();expect(page.locator('#departure-diagnostics')).to_contain_text('正在检查')
        page.evaluate('finishCheck(false)');expect(page.locator('#departure-diagnostics')).to_contain_text('精度不足');expect(page.locator('#departure-diagnostics')).to_contain_text('有效0次')
        page.locator('#departure-check').click();page.evaluate('finishCheck(true)');expect(page.locator('#departure-diagnostics')).to_contain_text('有效1次');expect(page.locator('#departure-status')).to_contain_text('已确认在地点范围内')
        expect(page.locator('#departure-check')).to_be_enabled()
        page.locator('#departure-enabled').uncheck();page.locator('#departure-form button[type=submit]').click()

        old=page.locator('[data-place-id=old]');old.locator('summary').click();expect(old).to_contain_text('31.230400');expect(old).to_contain_text('121.473700');expect(old).to_contain_text('旧版未记录')
        rename=old.locator('input');rename.fill('我家');page.evaluate('pushPlaces()');expect(rename).to_have_value('我家')
        old.get_by_role('button',name='保存名称',exact=True).click();expect(old.locator('summary')).to_have_text('我家')
        page.locator('#departure-place-name').fill('公司');page.locator('#departure-home').click();assert page.evaluate('calls.at(-1)')==['add','公司',100]
        expect(page.locator('#departure-cancel')).to_be_visible();expect(page.locator('#departure-home')).to_be_disabled();page.locator('#departure-cancel').click();expect(page.locator('#departure-cancel')).to_be_hidden()
        page.locator('#departure-home').click();page.evaluate('finishPlace()');expect(page.locator('#departure-places-title')).to_have_text('查看已保存地点（2）')
        expect(old.locator('summary')).to_have_text('我家');work=page.locator('[data-place-id=work]');work.locator('summary').click();expect(work).to_contain_text('18 米');assert work.locator('summary b').count()==0
        work.get_by_role('button',name='在地图查看',exact=True).click();assert page.evaluate('calls.at(-1).slice(0,2)')==['map','work']
        work.locator('input').fill('名称草稿');page.evaluate('pushPlaces()');expect(work.locator('input')).to_have_value('名称草稿')
        accept['value']=False;work.get_by_role('button',name='删除此地点',exact=True).click();expect(page.locator('#departure-places-title')).to_have_text('查看已保存地点（2）')
        accept['value']=True;work.get_by_role('button',name='删除此地点',exact=True).click();expect(page.locator('#departure-places-title')).to_have_text('查看已保存地点（1）');expect(old.locator('summary')).to_have_text('我家')
        page.locator('#departure-clear').click();expect(page.locator('#departure-places-title')).to_have_text('查看已保存地点（0）');expect(page.locator('#departure-enabled')).not_to_be_checked()
        for width in [320,390,768]:page.set_viewport_size({'width':width,'height':900});assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
        assert not errors,errors;browser.close();print('PASS: migrated coordinate/unknown metadata display, multiple add/cancel, names as safe text, rename and draft preservation, explicit map bridge, confirmed single/all deletion and responsive layout (mock only; manual check/disabled-default, fresh/low-accuracy status and busy button verified).')
finally:server.shutdown();server.server_close()

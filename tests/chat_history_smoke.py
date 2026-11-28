"""Exercise the normal-history paging query and a mocked Android chat page."""
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import re
import sqlite3
from threading import Thread

from playwright.sync_api import expect, sync_playwright

root = Path(__file__).resolve().parents[1]
archive = (root / 'app/src/main/java/com/requiem/pet/CloudArchive.java').read_text()
clause = archive.split('private static final String CHAT_BEFORE=', 1)[1].split(';', 1)[0]
where = ''.join(re.findall(r'"([^"]*)"', clause))
order = re.search(r'CHAT_BEFORE\+"(ORDER BY m\.time[^"]+)"', archive)[1]
with sqlite3.connect(':memory:') as db:
    db.execute('CREATE TABLE messages(sync_id TEXT PRIMARY KEY, category TEXT, time TEXT, origin_device TEXT, origin_order INTEGER)')
    db.execute('INSERT INTO messages VALUES("anchor","chat","2026-11-23 12:00:00","phone",70)')
    for i in range(70):
        db.execute('INSERT INTO messages VALUES(?,?,?,?,?)', (f'm{i}', 'chat', '2026-11-23 12:00:00', 'phone', i))
    db.execute('INSERT INTO messages VALUES("departure","proactive","2026-11-23 12:00:00","phone",69)')
    rows = db.execute('SELECT m.sync_id' + where + order, ('anchor',)).fetchall()
    assert rows == [(f'm{i}',) for i in range(69, 38, -1)]
    assert db.execute('SELECT 1' + where + 'LIMIT 1', ('m0',)).fetchone() is None


class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass


server = ThreadingHTTPServer(('127.0.0.1', 0), partial(QuietHandler, directory=str(root / 'app/src/main/assets')))
Thread(target=server.serve_forever, daemon=True).start()
try:
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        page = browser.new_page(viewport={'width': 390, 'height': 844})
        errors = []
        page.on('pageerror', lambda error: errors.append(str(error)))
        page.add_init_script('''
            let sample;
            const row=i=>({id:i,sync_id:'m'+i,role:'assistant',content:'第 '+i+' 条普通消息',time:1763900000000+i*1000});
            window.recent=Array.from({length:40},(_,i)=>row(i+31));
            window.historyVersion=0;
            window.historyRequests=[];
            function snapshot(){
                if(!sample){sample=PetModel.create(Date.now());sample.native=true;}
                sample.ai={config:{endpoint:'',model:''},messages:recent,chatHistoryVersion:historyVersion,chatHasOlder:recent.length>0,
                    proactiveMessages:[{role:'assistant',content:'出门提醒',time:1763900000000}]};
                return JSON.stringify(sample);
            }
            window.pushHistory=()=>applyNative(JSON.parse(snapshot()));
            window.Native={snapshot,thumbnail:()=>'',framePresented:()=>{},
                olderChatHistory:(...args)=>historyRequests.push(args)};
            window.deliverHistory=()=>{
                const [before,version,token]=historyRequests.at(-1);
                chatOlderResult(token,version,{messages:Array.from({length:30},(_,i)=>row(i+1)),more:false},'');
            };
        ''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.evaluate("pushHistory()")
        assert not errors, errors
        records = page.locator('#chat-messages')
        load = records.get_by_role('button', name='加载更早消息', exact=True)
        page.evaluate("document.querySelector('#chat-messages').scrollTop=0")
        load.click()
        assert page.evaluate('historyRequests.at(-1)[0]') == 'm31'
        expect(records.get_by_role('button', name='正在加载…')).to_be_disabled()
        page.evaluate("recent=recent.slice(1);recent.push({id:71,sync_id:'m71',role:'assistant',content:'新回复'});pushHistory();deliverHistory()")
        expect(records.locator('[data-message-id]')).to_have_count(71)
        expect(records.locator('[data-message-id]').first).to_have_attribute('data-message-id', 'm1')
        expect(records.locator('[data-message-id="m31"]')).to_have_count(1)
        expect(load).to_have_count(0)
        page.locator('#chat-record-group').select_option('proactive')
        expect(records).to_contain_text('出门提醒')
        expect(records.locator('[data-message-id]')).to_have_count(0)
        expect(load).to_have_count(0)
        page.locator('#chat-record-group').select_option('chat')
        expect(records.locator('[data-message-id="m1"]')).to_have_count(1)
        page.evaluate('historyVersion++;recent=[];pushHistory();deliverHistory()')
        expect(records.locator('[data-message-id]')).to_have_count(0)
        assert not errors, errors
        browser.close()
        print('PASS: SQLite keyset order and category, older-chat loading, new-message merge, proactive isolation and stale page rejection.')
finally:
    server.shutdown()
    server.server_close()

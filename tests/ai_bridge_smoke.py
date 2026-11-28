"""Test native bridge UI behavior with a mock transport, without keys or Android device."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright, expect

root = Path(__file__).resolve().parents[1]
class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self, format, *args): pass
server = ThreadingHTTPServer(('127.0.0.1', 0), partial(QuietHandler, directory=str(root / 'app/src/main/assets')))
Thread(target=server.serve_forever, daemon=True).start()
try:
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True)
        context = browser.new_context(viewport={'width':390,'height':844})
        context.add_init_script('''
        window.mockRequests = [];
        window.mockFail = false;
        let sample; window.packCalls = [];
        function snapshot() {
          if (!sample) {
            sample = PetModel.create(Date.now()); sample.native = true;sample.actionSequence=0;sample.actionCatalog={q:{title:'Q 版',items:ActionModel.defaults()},normal:{title:'正常版',items:ActionModel.defaults()}};
            sample.ai = {config:{endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',
              persona:'温柔的安魂曲',hasKey:false,proactive:false,interval:10,vision:true},messages:[],busy:false,
              latestAt:0,latestReply:'',error:'',screenActive:false,screenReady:false,screenStatus:'未共享画面',
              memory:{enabled:true,automatic:true,items:[],limit:30}};
          }
          if(!sample.ai.watchConfig)sample.ai.watchConfig={...sample.ai.config};
          return JSON.stringify(sample);
        }
        function push() { window.applyNative(JSON.parse(snapshot())); }
        window.Native = {
          snapshot, thumbnail:(pack,action)=>{packCalls.push(['thumbnail',pack,action]);return '';},
          selectImages:(pack,action)=>{packCalls.push(['selectImages',pack,action]);},
          selectSprite:(pack,action)=>{packCalls.push(['selectSprite',pack,action]);},
          previewFrame:(pack,action,index)=>{packCalls.push(['previewFrame',pack,action,index]);return window.mockPreviewData||'';},
          actionChange:payload=>{const c=JSON.parse(payload),catalog=sample.actionCatalog[c.pack];packCalls.push(['actionChange',c.pack,c]);if(c.operation==='title')catalog.title=c.title;else if(c.operation==='delete'){catalog.items=catalog.items.filter(r=>r.id!==c.id);delete sample.customActionsByPack[c.pack][c.id];sample.frameRevision++;}else{if(!c.id)c.id='custom_0000000000000001';const rule=ActionModel.validate(c),i=catalog.items.findIndex(r=>r.id===c.id);if(i<0)catalog.items.push(rule);else catalog.items[i]=rule;}push();return '';},
          playAction:(pack,id)=>{sample.appearance=pack;sample.action=id;sample.actionStartedAt=Date.now();sample.actionSequence++;push();},
          framePresented:(pack,action,sequence,authored)=>{packCalls.push(['framePresented',pack,action,sequence,authored]);},
          gesture:(event,duration)=>{packCalls.push(['gesture',event,duration]);if(event==='click1')sample.touchReply='摸头收到。先做完手边这一步，等会儿再聊。';const rules=sample.actionCatalog[sample.appearance].items;if(rules.some(r=>ActionModel.matches(r,event,duration))){sample.action=ActionModel.choose(rules,event,duration)?.id||'idle';sample.actionStartedAt=Date.now();}else if(event==='click4')packCalls.push(['outside']);push();},
          resetImages:(pack,action)=>{packCalls.push(['resetImages',pack,action]);delete sample.customActionsByPack[pack][action];sample.frameRevision++;push();},
          mockFrames:(pack,action,count)=>{sample.customActionsByPack[pack][action]=count;sample.frameRevision++;push();},
          outsideConfigure:seconds=>{if(!Number.isInteger(seconds)||seconds<1||seconds>300)return '间隔无效';sample.ai.outsideInterval=seconds;push();return '';},
          bubbleConfigure: seconds=>{if(seconds<1||seconds>300)return '时长无效';sample.ai.config.bubbleSeconds=seconds;push();return '';},
          setProactiveStatus:status=>{sample.ai.proactiveStatus=status;push();},
          mockRequestLog:rows=>{sample.ai.requests=rows;push();},
          aiConfigure: payload => { const c=JSON.parse(payload); sample.ai.config={...sample.ai.config,...c,hasKey:Boolean(c.key)||sample.ai.config.hasKey}; delete sample.ai.config.key; push(); return ''; },
          watchAiConfigure: payload=>{const c=JSON.parse(payload);sample.ai.watchConfig={...sample.ai.watchConfig,...c,vision:c.imageSupport,hasKey:Boolean(c.key)||sample.ai.watchConfig.hasKey};delete sample.ai.watchConfig.key;push();return '';},
          wakeGreetingTest:()=>{window.greetingTestCalls=(window.greetingTestCalls||0)+1;sample.wake=sample.wake||{enabled:false,word:'你好桌宠'};sample.wake.previewing=!sample.wake.previewing;sample.wake.greetingResult={status:sample.wake.previewing?'正在准备系统中文语音…':'唤醒回应或试听已取消',volume:5,maxVolume:15,engine:'mock.tts'};push();},
          wakeSpeechSettings:()=>{window.speechSettingsCalls=(window.speechSettingsCalls||0)+1;},
          assistantRoleConfigure:()=>{window.assistantRoleCalls=(window.assistantRoleCalls||0)+1;sample.systemAssistant={verified:true,selected:false,status:'请在系统选择默认助理'};push();},
          assistantRoleOpenDefaults:()=>{window.assistantDefaultsCalls=(window.assistantDefaultsCalls||0)+1;},
          assistantRoleRefresh:()=>{sample.systemAssistant={verified:true,selected:false,status:'尚未将桌宠软件设为系统默认助理'};push();},
          chatShortcut:action=>{window.chatShortcutCalls=(window.chatShortcutCalls||[]);chatShortcutCalls.push(action);},
          wakeConfigure:payload=>{const c=JSON.parse(payload);window.wakeCalls=(window.wakeCalls||0)+1;const old=sample.wake||{enabled:false,word:'你好桌宠'};sample.wake={...old,enabled:c.enabled,input:c.input||old.input||'auto',sensitivity:c.sensitivity||old.sensitivity||'balanced',greeting:c.greeting!==false,word:/^[\\p{Script=Han}A-Za-z0-9 ]{2,64}$/u.test(c.word)?c.word:old.word,running:c.enabled,status:c.enabled?'模拟唤醒状态':'语音唤醒已关闭',configureStatus:'已保存'+wakeCalls};push();},
          mockDeparture:value=>{sample.life=sample.life||{};sample.life.departure={...(sample.life.departure||{}),...value};push();},
          continuityConfigure:enabled=>{sample.life=sample.life||{};sample.life.continuity=enabled;push();},
          departureConfigure:(action,meters)=>{window.departureCalls=(window.departureCalls||[]);departureCalls.push([action,meters]);sample.life=sample.life||{};const old=sample.life.departure||{};sample.life.departure={...old,radius:meters,enabled:action==='on',hasHome:action==='clear'?false:action==='home'?true:!!old.hasHome,status:'模拟定位状态'};push();},
          aiFlavorConfigure:enabled=>{sample.ai.aiFlavorEnabled=enabled;sample.ai.aiFlavorStatus=enabled?'已开启备用台词':'已关闭，仅本地台词';push();},
          watchCaptureSave:(mode,seconds)=>{if(window.captureSaveError)return captureSaveError;if(!Number.isInteger(seconds)||seconds<2||seconds>300)return '截屏间隔需要2–300秒';sample.ai.watchCaptureMode=mode;sample.ai.watchScreenshotInterval=seconds;sample.ai.together=false;push();return '';},
          mockCaptureStats:stats=>{sample.ai.watchCaptureStats=stats;push();},
          watchAiClearKey:()=>{sample.ai.watchConfig.hasKey=false;sample.ai.together=false;push();},
          aiSend: (prompt,useScreen) => {
            if(!sample.ai.config.hasKey&&!/^(设定闹钟|倒计时|打开微信)/.test(prompt)){window.aiResult({prompt,reply:'',error:'请先在 AI 设置中保存 API Key'});return;}
            mockRequests.push({prompt,useScreen}); sample.ai.busy=true; push();
            setTimeout(()=>{
              sample.ai.busy=false;
              if (mockFail) { sample.ai.error=window.mockErrorText||'API Key 无效或已失效，请在设置里更新';sample.ai.notice=''; }
              else {
                sample.ai.error='';sample.ai.notice=window.mockReplyNotice||'';
                sample.ai.messages.push({role:'user',content:prompt,time:Date.now()},{role:'assistant',content:'<img src=x onerror="window.injected=true"> 你好，我在这里',time:Date.now()});
                sample.ai.latestAt=Date.now();sample.ai.latestReply='刚刚的AI回复';
              }
              push(); window.aiResult({prompt,error:sample.ai.error,reply:'模拟接口回复'});
            },50);
          },
          mockSingleShot:ready=>{sample.ai.screenSingleShotAvailable=ready;push();},
          mockScreenReady:ready=>{sample.ai.screenReady=ready;push();},
          screenShare: active => {if(active&&window.denyScreenShare){sample.ai.screenActive=false;sample.ai.screenReady=false;push();return;}sample.ai.screenActive=active;sample.ai.screenReady=active;sample.ai.screenStatus=active?'画面已就绪':'未共享画面';push();},
          aiClearHistory:()=>{sample.ai.messages=[];push();},
          aiClearKey:()=>{sample.ai.config.hasKey=false;sample.ai.config.proactive=false;push();},
          mockAiFields:value=>{Object.assign(sample.ai,value);push();},
          mockPhoneSuggestions:value=>{sample.ai.phoneSuggestions=value;push();},
          phoneSuggestion:id=>{window.suggestionCalls=window.suggestionCalls||[];suggestionCalls.push(id);sample.ai.phoneSuggestions=[];push();},
          mockPhoneControl:value=>{sample.phoneControl=value;push();},
          mockMemoryReview:value=>{sample.ai.memory.review=value;push();},
          memoryReview:()=>{window.reviewCalls=(window.reviewCalls||0)+1;sample.ai.memory.review={...sample.ai.memory.review,running:true,status:'正在归纳'};push();},
          memoryChange:payload=>{
            const change=JSON.parse(payload), memory=sample.ai.memory;
            if(window.mockMemoryFail) return '记忆保存失败，请重试';
            if(change.operation==='save') {
              if(change.id) {const item=memory.items.find(item=>item.id===change.id);if(!item)return '这条记忆已被删除';item.text=change.text;item.category=change.category;}
              else memory.items.push({id:'m-'+Date.now(),text:change.text,category:change.category,source:'manual'});
            } else if(change.operation==='complete') {memory.items.find(item=>item.id===change.id).completed=change.completed;}
            else if(change.operation==='merge') {memory.items.find(item=>item.id===change.id).text=change.text;memory.items=memory.items.filter(item=>item.id!==change.otherId);}
            else if(change.operation==='delete') memory.items=memory.items.filter(item=>item.id!==change.id);
            else if(change.operation==='clear') memory.items=[];
            else if(change.operation==='configure') {memory.enabled=change.enabled;memory.automatic=change.automatic;}
            push();return '';
          },
          exportDiagnostics:()=>{}, setting:(key,value)=>{sample[key]=value;push();}, overlay:()=>{},
          interact:kind=>{PetModel.interact(sample,kind,Date.now());sample.touchReply='摸头收到。先做完手边这一步，等会儿再聊。';push();},focus:()=>{}
        };
        ''')
        page=context.new_page(); errors=[]
        confirm_decision={'accept':True}
        page.on('dialog',lambda dialog:dialog.accept() if confirm_decision['accept'] else dialog.dismiss())
        page.on('pageerror',lambda error: errors.append(str(error)))
        page.goto(f'http://127.0.0.1:{server.server_port}')
        expect(page.locator('#page-home #chat-form')).to_be_visible()
        expect(page.locator('#page-home #screen-share')).to_have_text('开启读取')
        expect(page.locator('#voice-auto')).not_to_be_checked()
        expect(page.locator('#voice-settings')).to_be_hidden()
        for command in ['设定闹钟明天早上7点','倒计时5分钟','打开微信']:
            page.locator('#chat-input').fill(command);page.locator('#chat-send').click()
            assert page.evaluate('mockRequests.at(-1).prompt')==command
            page.wait_for_function('!JSON.parse(Native.snapshot()).ai.busy')
        page.evaluate('mockRequests.length=0')
        page.locator('#chat-input').fill('未配置时不要发送')
        page.locator('#chat-send').click()
        assert page.evaluate('mockRequests.length') == 0
        expect(page.locator('#chat-input')).to_have_value('未配置时不要发送')
        page.evaluate("window.foregroundState={};window.foregroundSnapshotBase=Native.snapshot;Native.snapshot=()=>{const root=JSON.parse(foregroundSnapshotBase());root.phoneControl=foregroundState;return JSON.stringify(root);};null")
        page.evaluate("window.foregroundState={enabled:true,status:'手机操作已就绪',context:{status:'ready',source:'window',package:'com.sankuai.meituan',label:'美团'}};applyNative(JSON.parse(Native.snapshot()));null")
        expect(page.locator('#foreground-app-status')).to_have_text('前台应用：美团')
        page.evaluate("window.foregroundState={enabled:true,context:{status:'ready',source:'cached',package:'com.tencent.mm',label:'微信'}};applyNative(JSON.parse(Native.snapshot()));null")
        expect(page.locator('#foreground-app-status')).to_contain_text('不能确定仍在前台')
        page.evaluate("window.foregroundState={enabled:true,context:{status:'locked'}};applyNative(JSON.parse(Native.snapshot()));null")
        expect(page.locator('#foreground-app-status')).to_contain_text('锁屏')
        page.evaluate("window.foregroundState={enabled:false,context:{status:'permission'}};applyNative(JSON.parse(Native.snapshot()));null")
        expect(page.locator('#foreground-app-status')).to_contain_text('请开启')
        page.evaluate("Native.snapshot=foregroundSnapshotBase;applyNative(JSON.parse(Native.snapshot()));null")
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        page.locator('#ai-key').fill('draft-secret-never-reused')
        page.locator('#ai-provider').select_option('openai')
        expect(page.locator('#ai-endpoint')).to_have_value('https://api.openai.com/v1/chat/completions')
        expect(page.locator('#ai-model')).to_have_value('gpt-4o-mini')
        expect(page.locator('#ai-image-support')).to_be_checked()
        expect(page.locator('#ai-key')).to_have_value('')
        page.locator('#ai-provider').select_option('doubao')
        expect(page.locator('#ai-endpoint')).to_have_value('https://ark.cn-beijing.volces.com/api/v3/chat/completions')
        expect(page.locator('#ai-model')).to_have_value('')
        expect(page.locator('#ai-image-support')).not_to_be_checked()
        page.locator('#ai-provider').select_option('deepseek')
        page.evaluate("window.watchCalls=[];Native.togetherWatch=enabled=>{watchCalls.push(enabled);const base=Native.snapshot;Native.snapshot=()=>{const value=JSON.parse(base());value.ai.together=enabled;value.ai.watchStatus=enabled?'一起看中，画面变化后评价':'一起看已停止';return JSON.stringify(value);};applyNative(JSON.parse(Native.snapshot()));};Native.watchConfigure=seconds=>{watchCalls.push(seconds);const base=Native.snapshot;Native.snapshot=()=>{const value=JSON.parse(base());value.ai.watchInterval=seconds;return JSON.stringify(value);};return '';};null")
        page.locator('#watch-toggle').click();expect(page.locator('#watch-toggle')).to_have_text('停止一起看');expect(page.locator('#watch-status')).to_contain_text('一起看中')
        page.locator('#watch-toggle').click();expect(page.locator('#watch-toggle')).to_have_text('开始一起看')
        page.locator('#watch-interval').fill('15');page.get_by_role('button',name='保存一起看间隔',exact=True).click()
        assert page.evaluate('watchCalls')==[True,False,15], page.evaluate('watchCalls')
        expect(page.locator('#watch-interval')).to_have_value('15')
        page.locator('#watch-interval').fill('1');page.get_by_role('button',name='保存一起看间隔',exact=True).click()
        assert page.evaluate('watchCalls')==[True,False,15]
        page.locator('#watch-interval').fill('15')
        page.evaluate("window.purchaseCalls=[];Native.purchaseConfigure=enabled=>{purchaseCalls.push(enabled);const base=Native.snapshot;Native.snapshot=()=>{const value=JSON.parse(base());value.ai.purchaseLearning=enabled;return JSON.stringify(value);};applyNative(JSON.parse(Native.snapshot()));};null")
        page.locator('#purchase-learning').uncheck();assert page.evaluate('purchaseCalls')==[False]
        page.locator('#purchase-learning').check();assert page.evaluate('purchaseCalls')==[False,True]
        daily_before=page.evaluate('JSON.parse(Native.snapshot()).ai.config')
        page.locator('#watch-ai-provider').select_option('openai')
        page.locator('#watch-ai-key').fill('watch-test-placeholder')
        page.get_by_role('button',name='保存一起看接口',exact=True).click()
        expect(page.locator('#watch-ai-key')).to_have_value('')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config')==daily_before
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.watchConfig.model')=='gpt-4o-mini'
        assert 'watch-test-placeholder' not in page.evaluate('Native.snapshot()')
        assert 'watch-test-placeholder' not in page.evaluate('JSON.stringify(localStorage)')
        page.locator('#watch-ai-remove-key').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.watchConfig.hasKey') is False
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config')==daily_before
        page.locator('#watch-ai-key').fill('watch-second-placeholder');page.get_by_role('button',name='保存一起看接口',exact=True).click()
        page.locator('#watch-ai-provider').select_option('doubao')
        page.locator('#watch-ai-model').fill('doubao-seed-2-1-lite-260915')
        expect(page.locator('#watch-ai-thinking')).to_be_enabled()
        for mode in ['disabled','enabled','default']:
            page.locator('#watch-ai-thinking').select_option(mode)
            page.get_by_role('button',name='保存一起看接口',exact=True).click()
            assert page.evaluate('JSON.parse(Native.snapshot()).ai.watchConfig.thinking')==mode
            page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
            expect(page.locator('#watch-ai-thinking')).to_have_value(mode)
            assert page.evaluate('JSON.parse(Native.snapshot()).ai.config')==daily_before
        page.locator('#watch-ai-thinking').select_option('enabled')
        page.locator('#watch-ai-provider').select_option('openai')
        expect(page.locator('#watch-ai-thinking')).to_be_disabled()
        expect(page.locator('#watch-ai-thinking')).to_have_value('default')
        page.evaluate("window.profileSnapshotBase=Native.snapshot;Native.snapshot=()=>{const root=JSON.parse(profileSnapshotBase());root.ai.watchConfig.profiles={'ark.cn-beijing.volces.com':{endpoint:'https://ark.cn-beijing.volces.com/api/v3/chat/completions',model:'doubao-seed-2-1-lite-260915',vision:true,thinking:'disabled',hasKey:true,models:[{model:'doubao-seed-2-1-lite-260915',vision:true,thinking:'disabled'},{model:'ep-saved-test',vision:true,thinking:'enabled'}]},'api.deepseek.com':{endpoint:'https://api.deepseek.com/chat/completions',model:'deepseek-flash',vision:true,thinking:'default',hasKey:true,models:[{model:'deepseek-flash',vision:true,thinking:'default'}]}};return JSON.stringify(root);};applyNative(JSON.parse(Native.snapshot()));null")
        page.locator('#watch-ai-provider').select_option('doubao')
        expect(page.locator('#watch-ai-model')).to_have_value('doubao-seed-2-1-lite-260915')
        expect(page.locator('#watch-ai-thinking')).to_have_value('disabled')
        expect(page.locator('#watch-ai-key-status')).to_contain_text('已保存密钥')
        expect(page.locator('#watch-ai-key')).to_have_value('')
        page.locator('#watch-ai-saved-model').select_option('ep-saved-test')
        expect(page.locator('#watch-ai-model')).to_have_value('ep-saved-test')
        expect(page.locator('#watch-ai-thinking')).to_have_value('enabled')
        page.locator('#watch-ai-provider').select_option('deepseek')
        expect(page.locator('#watch-ai-model')).to_have_value('deepseek-flash')
        expect(page.locator('#watch-ai-key-status')).to_contain_text('已保存密钥')
        expect(page.locator('#watch-ai-thinking')).to_have_value('default')
        page.locator('#watch-ai-provider').select_option('doubao')
        expect(page.locator('#watch-ai-model')).to_have_value('doubao-seed-2-1-lite-260915')
        page.locator('#watch-ai-endpoint').fill('https://ark.cn-beijing.volces.com/alternate/v3/chat/completions')
        page.locator('#watch-ai-endpoint').press('Tab')
        expect(page.locator('#watch-ai-endpoint')).to_have_value('https://ark.cn-beijing.volces.com/alternate/v3/chat/completions')
        expect(page.locator('#watch-ai-model')).to_have_value('doubao-seed-2-1-lite-260915')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config')==daily_before
        page.evaluate("const value=JSON.parse(Native.snapshot());value.ai.requests=[{source:'自动新闻总结',profile:'日常接口',model:'daily-model',at:1000,elapsedMs:2200,status:'已返回'},{source:'一起看评价',profile:'一起看接口',model:'<b>watch-model</b>',at:2000,elapsedMs:0,status:'请求中'}];Native.mockRequestLog(value.ai.requests);null")
        expect(page.locator('#ai-request-list')).to_contain_text('自动新闻总结')
        expect(page.locator('#ai-request-list')).to_contain_text('2.2秒')
        expect(page.locator('#ai-request-list')).to_contain_text('一起看评价')
        assert page.locator('#ai-request-list b').count()==0
        page.locator('#ai-persona').fill('尚未保存的角色设定')
        page.locator('#bubble-seconds').fill('25')
        page.get_by_role('button',name='保存气泡设置',exact=True).click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.bubbleSeconds') == 25
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.hasKey') is False
        expect(page.locator('#ai-persona')).to_have_value('尚未保存的角色设定')
        page.locator('#bubble-seconds').fill('301')
        page.get_by_role('button',name='保存气泡设置',exact=True).click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.bubbleSeconds') == 25
        page.locator('#bubble-seconds').fill('25')
        page.evaluate("Native.setProactiveStatus({message:'等待下一次自然闲聊',nextAt:Date.now()+120000,lastResult:'上轮保持安静或略过了重复内容'})")
        expect(page.locator('#proactive-detail-settings')).to_contain_text('最早还需')
        expect(page.locator('#proactive-detail-settings')).to_contain_text('上轮保持安静')
        page.evaluate("Native.setProactiveStatus({message:'专注中，暂停主动聊天',nextAt:0})")
        expect(page.locator('#proactive-status-settings')).to_have_text('专注中，暂停主动聊天')
        expect(page.locator('#proactive-detail-settings')).to_have_text('')
        # Old minute-based snapshot renders unchanged before saving the new seconds-based config.
        expect(page.locator('#ai-interval')).to_have_value('10')
        expect(page.locator('#ai-interval-unit')).to_have_value('60')
        page.locator('#ai-key').fill('unit-test-placeholder')
        page.locator('#ai-casual').uncheck()
        page.locator('#ai-interval-unit').select_option('1')
        page.locator('#ai-interval').fill('45')
        page.locator('#ai-casual-interval-unit').select_option('3600')
        page.locator('#ai-casual-interval').fill('2')
        page.get_by_role('button',name='保存 AI 设置').click()
        expect(page.locator('#ai-key')).to_have_value('')
        assert 'unit-test-placeholder' not in page.evaluate('Native.snapshot()')
        assert 'unit-test-placeholder' not in page.evaluate('JSON.stringify(localStorage)')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.casual') is False
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.intervalSeconds') == 45
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.casualIntervalSeconds') == 7200
        page.evaluate('window.applyNative(JSON.parse(Native.snapshot()))')
        expect(page.locator('#ai-interval')).to_have_value('45')
        expect(page.locator('#ai-interval-unit')).to_have_value('1')
        expect(page.locator('#ai-casual-interval')).to_have_value('2')
        expect(page.locator('#ai-casual-interval-unit')).to_have_value('3600')
        page.locator('#ai-interval-unit').select_option('60')
        page.locator('#ai-interval').fill('7')
        page.locator('#ai-casual-interval-unit').select_option('60')
        page.locator('#ai-casual-interval').fill('13')
        page.get_by_role('button',name='保存 AI 设置').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.intervalSeconds') == 420
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.casualIntervalSeconds') == 780
        # Browser validation must reject the value instead of saving/clamping it.
        page.locator('#ai-interval').fill('0')
        page.get_by_role('button',name='保存 AI 设置').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.intervalSeconds') == 420
        page.locator('#ai-interval').fill('7')
        page.locator('#memory-entry-editor').evaluate('(editor)=>editor.open=true')
        page.locator('#memory-text').fill('称呼我小林')
        page.locator('#memory-save').click()
        expect(page.locator('#memory-list')).to_contain_text('称呼我小林')
        page.locator('#memory-list details').filter(has_text='称呼我小林').evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button',name='修改记忆：称呼我小林',exact=True).click()
        page.locator('#memory-entry-editor').evaluate('(editor)=>editor.open=true')
        page.locator('#memory-text').fill('称呼我小林，我喜欢科幻小说')
        page.evaluate('mockMemoryFail=true')
        page.locator('#memory-save').click()
        expect(page.locator('#memory-text')).to_have_value('称呼我小林，我喜欢科幻小说')
        expect(page.locator('#memory-list')).not_to_contain_text('科幻小说')
        page.evaluate('mockMemoryFail=false')
        page.locator('#memory-save').click()
        expect(page.locator('#memory-list')).to_contain_text('科幻小说')
        page.locator('#memory-enabled').uncheck()
        expect(page.locator('#memory-auto')).to_be_disabled()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.memory.enabled') is False
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.memory.items.length') == 1
        page.locator('#memory-enabled').check()
        page.locator('#memory-category').select_option('plan')
        page.locator('#memory-entry-editor').evaluate('(editor)=>editor.open=true')
        page.locator('#memory-text').fill('本周读书')
        page.locator('#memory-save').click()
        page.locator('#memory-list details').filter(has=page.locator('button',has_text='标记完成')).first.evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button',name='标记完成',exact=True).click()
        page.locator('#memory-filter').select_option('completed')
        expect(page.locator('#memory-list')).to_contain_text('已完成')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.memory.items.at(-1).completed') is True
        page.locator('#memory-list details').filter(has=page.locator('button',has_text='恢复计划')).first.evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button',name='恢复计划',exact=True).click()
        expect(page.locator('#memory-list')).to_contain_text('这个分类暂时没有记忆')
        page.locator('#memory-filter').select_option('plan')
        page.locator('#memory-list details').filter(has_text='本周读书').evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button',name='删除记忆：本周读书',exact=True).click()
        page.locator('#memory-filter').select_option('all')
        page.evaluate("tab('chat')")
        expect(page.locator('.page.active')).to_have_attribute('id', 'page-home')
        page.locator('#chat-input').fill('你好')
        page.locator('#chat-send').click()
        expect(page.locator('#chat-input')).to_have_value('')
        expect(page.locator('#chat-messages')).to_contain_text('<img src=x')
        assert page.evaluate('Boolean(window.injected)') is False
        assert page.locator('#chat-messages img').count() == 0
        page.locator('#hero-pet').click()
        expect(page.locator('#speech')).to_have_text('摸头收到。先做完手边这一步，等会儿再聊。')
        page.set_viewport_size({'width':320,'height':844})
        # A tap overrides an older AI line, but never hides a newer answer.
        result=page.evaluate("""()=>{const before=state,now=Date.now();state={...before,action:'touch',touchReplyAt:now-1000,ai:{...before.ai,latestAt:now-2000,latestReply:'先前的回复'}};render();const old=document.getElementById('speech').textContent;state.ai.latestAt=now-500;state.ai.latestReply='刚刚收到的新回复';render();const fresh=document.getElementById('speech').textContent;state=before;render();return {old,fresh};}""")
        assert result['old']=='摸头收到。先做完手边这一步，等会儿再聊。'
        assert result['fresh']=='刚刚收到的新回复'
        stage=page.locator('#pet-stage').bounding_box(); speech=page.locator('#speech').bounding_box()
        assert speech['x'] >= stage['x'] and speech['x']+speech['width'] <= stage['x']+stage['width']
        page.set_viewport_size({'width':390,'height':844})
        page.evaluate('mockFail=true')
        page.locator('#chat-input').fill('失败时保留这句话')
        page.locator('#chat-send').click()
        expect(page.locator('#chat-messages')).to_contain_text('API Key 无效')
        expect(page.locator('#chat-input')).to_have_value('失败时保留这句话')
        page.evaluate('mockFail=false')
        page.locator('#screen-share').click()
        expect(page.locator('#screen-share')).to_have_text('停止读取')
        expect(page.locator('#screen-share')).to_have_attribute('aria-pressed', 'true')
        expect(page.locator('#chat-attach')).to_be_enabled()
        expect(page.locator('#chat-attach')).not_to_be_checked()
        page.locator('#chat-attach').check()
        page.evaluate('Native.mockScreenReady(false)')
        expect(page.locator('#chat-attach')).to_be_enabled()
        expect(page.locator('#chat-attach')).to_be_checked()
        page.evaluate('Native.mockScreenReady(true)')
        page.locator('#chat-attach').uncheck()
        page.locator('#chat-input').fill('只发送文字')
        page.locator('#chat-send').click()
        expect(page.locator('#chat-input')).to_have_value('')
        assert page.evaluate('mockRequests.at(-1).useScreen') is False
        page.locator('#chat-attach').check()
        page.locator('#chat-input').fill('看看当前画面')
        page.locator('#chat-send').click()
        expect(page.locator('#chat-input')).to_have_value('')
        assert page.evaluate('mockRequests.at(-1).useScreen') is True
        page.locator('#screen-share').click()
        expect(page.locator('#screen-share')).to_have_text('开启读取')
        expect(page.locator('#screen-share')).to_have_attribute('aria-pressed', 'false')
        expect(page.locator('#chat-attach')).to_be_enabled()
        expect(page.locator('#chat-attach')).not_to_be_checked()
        # Ordinary attachment with accessibility capture must neither start projection
        # on checkbox change nor on Send. Text-only sends remain text-only.
        page.evaluate('Native.mockSingleShot(true);window.denyScreenShare=true')
        page.locator('#chat-attach').check()
        expect(page.locator('#screen-share')).to_have_attribute('aria-pressed', 'false')
        page.locator('#chat-input').fill('单次截图看看这个页面')
        page.locator('#chat-send').click()
        expect(page.locator('#chat-input')).to_have_value('')
        assert page.evaluate('mockRequests.at(-1).useScreen') is True
        expect(page.locator('#screen-share')).to_have_attribute('aria-pressed', 'false')
        page.locator('#chat-attach').uncheck()
        page.locator('#chat-input').fill('这次只发文字')
        page.locator('#chat-send').click()
        expect(page.locator('#chat-input')).to_have_value('')
        assert page.evaluate('mockRequests.at(-1).useScreen') is False
        page.evaluate('Native.mockSingleShot(false)')
        # Capture-mode setting defaults to screenshots, persists a sharing selection,
        # and keeps the user's draft when native validation fails.
        page.locator('.app-header [data-tab="settings"]').click()
        page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        page.locator('#system-assistant-set').click()
        assert page.evaluate('assistantRoleCalls')==1
        assert page.evaluate('JSON.parse(Native.snapshot()).systemAssistant.selected') is False
        expect(page.locator('#system-assistant-status')).to_contain_text('请在系统选择')
        page.locator('#system-assistant-defaults').click()
        assert page.evaluate('assistantDefaultsCalls')==1
        page.locator('#system-assistant-refresh').click()
        expect(page.locator('#system-assistant-status')).to_contain_text('尚未将桌宠软件设为')
        page.evaluate("const v=JSON.parse(Native.snapshot());v.systemAssistant={verified:true,selected:true,status:'桌宠软件已设为系统默认助理'};applyNative(v)")
        expect(page.locator('#system-assistant-status')).to_have_text('桌宠软件已设为系统默认助理')
        page.locator('#chat-shortcut-test').click();page.locator('#chat-shortcut-pin').click()
        assert page.evaluate('chatShortcutCalls')==['test','pin']
        expect(page.locator('#life-continuity')).to_be_checked()
        page.locator('#life-continuity').uncheck();assert page.evaluate('JSON.parse(Native.snapshot()).life.continuity') is False
        page.locator('#life-continuity').check()
        expect(page.locator('#departure-enabled')).not_to_be_checked()
        page.locator('#departure-radius').fill('450');page.locator('#departure-home').click()
        assert page.evaluate('departureCalls.at(-1)')==['home',450]
        expect(page.locator('#departure-status')).to_contain_text('已设置常驻地点')
        page.locator('#departure-enabled').check();page.locator('#departure-form button[type=submit]').click()
        assert page.evaluate('departureCalls.at(-1)')==['on',450]
        page.evaluate("Native.mockDeparture({status:'距最近地点约380米，定位精度约20米',lastFixAt:Date.now()-45000,deliveryStatus:'已确认离开，等待解锁后提醒'})")
        expect(page.locator('#departure-status')).to_contain_text('380米')
        expect(page.locator('#departure-status')).to_contain_text('等待解锁后提醒')
        expect(page.locator('#departure-status')).to_contain_text('最近定位：45秒前')
        page.locator('#departure-radius').fill('650');page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(page.locator('#departure-radius')).to_have_value('650')
        page.locator('#departure-enabled').uncheck();page.locator('#departure-form button[type=submit]').click()
        assert page.evaluate('departureCalls.at(-1)')==['off',650]
        page.locator('#departure-clear').click();assert page.evaluate('departureCalls.at(-1)')==['clear',650]
        expect(page.locator('#departure-status')).to_contain_text('尚未设置常驻地点')

        page.locator('#wake-greeting-test').click()
        expect(page.locator('#wake-greeting-test')).to_have_text('停止试听')
        expect(page.locator('#wake-greeting-result')).to_contain_text('正在准备系统中文语音')
        expect(page.locator('#wake-greeting-result')).to_contain_text('5/15')
        page.locator('#wake-greeting-test').click()
        expect(page.locator('#wake-greeting-result')).to_contain_text('已取消')
        assert page.evaluate('window.wakeCalls||0')==0
        assert page.evaluate('JSON.parse(Native.snapshot()).wake.enabled') is False
        page.locator('#wake-speech-settings').click()
        assert page.evaluate('speechSettingsCalls')==1
        page.evaluate("const v=JSON.parse(Native.snapshot());v.wake.greetingResult={status:'系统引擎没有可用中文语音，请安装中文语音包后重试',volume:5,maxVolume:15,engine:'mock.tts'};applyNative(v)")
        expect(page.locator('#wake-greeting-result')).to_contain_text('没有可用中文语音')
        expect(page.locator('#wake-enabled')).not_to_be_checked()
        expect(page.locator('#wake-word')).to_have_value('你好桌宠')
        expect(page.locator('#wake-input')).to_have_value('auto')
        page.locator('#wake-input').select_option('phone');page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(page.locator('#wake-input')).to_have_value('phone')

        expect(page.locator('#wake-greeting')).to_be_checked()
        page.locator('#wake-greeting').uncheck();page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(page.locator('#wake-greeting')).not_to_be_checked()
        expect(page.locator('#wake-sensitivity')).to_have_value('balanced')
        page.locator('#wake-sensitivity').select_option('sensitive');page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(page.locator('#wake-sensitivity')).to_have_value('sensitive')
        page.locator('#wake-enabled').check();page.locator('#wake-word').fill('hello@')
        page.locator('#wake-form button').click()
        expect(page.locator('#wake-save-status')).to_contain_text('汉字、英文和数字')
        assert page.evaluate('window.wakeCalls||0')==0
        page.locator('#wake-word').fill('hello 123');page.locator('#wake-form button').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).wake.word')=='hello 123'
        assert page.evaluate('JSON.parse(Native.snapshot()).wake.input')=='phone'
        assert page.evaluate('JSON.parse(Native.snapshot()).wake.sensitivity')=='sensitive'
        assert page.evaluate('JSON.parse(Native.snapshot()).wake.greeting') is False
        page.locator('#wake-word').fill('你好小伙伴');page.locator('#wake-form button').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).wake.word')=='你好小伙伴'
        page.locator('#wake-word').fill('小桌宠你好')
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(page.locator('#wake-word')).to_have_value('小桌宠你好')
        page.locator('#wake-form button').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).wake.word')=='小桌宠你好'
        page.locator('#wake-word').fill('a');page.locator('#wake-enabled').uncheck()
        page.locator('#wake-form button').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).wake.enabled') is False
        expect(page.locator('#wake-status')).to_contain_text('已关闭')
        expect(page.locator('#ai-flavor-enabled')).to_be_checked()
        page.locator('#ai-flavor-enabled').uncheck()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.aiFlavorEnabled') is False
        expect(page.locator('#ai-flavor-status')).to_contain_text('已关闭')
        page.locator('#ai-flavor-enabled').check()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.aiFlavorEnabled') is True
        expect(page.locator('#watch-capture-mode')).to_have_value('screenshot')
        expect(page.locator('#watch-screenshot-interval')).to_have_value('3')
        page.locator('#watch-screenshot-interval').fill('12')
        page.locator('#watch-capture-form button').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.watchScreenshotInterval')==12
        page.locator('#watch-capture-mode').select_option('sharing')
        expect(page.locator('#watch-screenshot-interval')).to_be_disabled()
        page.locator('#watch-capture-form button').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.watchCaptureMode')=='sharing'
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(page.locator('#watch-capture-mode')).to_have_value('sharing')
        page.evaluate("window.captureSaveError='设置保存失败，请重试'")
        page.locator('#watch-capture-mode').select_option('screenshot')
        expect(page.locator('#watch-screenshot-interval')).to_be_enabled()
        page.locator('#watch-screenshot-interval').fill('7')
        page.locator('#watch-capture-form button').click()
        expect(page.locator('#watch-capture-save-status')).to_contain_text('设置保存失败')
        expect(page.locator('#watch-capture-mode')).to_have_value('screenshot')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.watchCaptureMode')=='sharing'
        page.evaluate("window.captureSaveError=''")
        page.locator('#watch-capture-form button').click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.watchCaptureMode')=='screenshot'
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.watchScreenshotInterval')==7
        page.evaluate("Native.mockCaptureStats({attempts:3,successes:2,lastAt:Date.now(),error:'<img src=x onerror=window.injected=true>'})")
        expect(page.locator('#watch-capture-stats')).to_contain_text('截屏成功 2 / 尝试 3')
        assert page.locator('#watch-capture-stats img').count()==0
        page.locator('[data-tab="home"]').first.click()
        page.locator('#chat-input').fill('取消授权时保留这句话')
        page.evaluate('window.denyScreenShare=true;window.requestsBeforeConsent=mockRequests.length')
        page.locator('#chat-attach').check()
        expect(page.locator('#screen-share')).to_have_attribute('aria-pressed', 'false')
        expect(page.locator('#chat-attach')).to_be_checked()
        page.locator('#chat-send').click()
        expect(page.locator('#chat-input')).to_have_value('取消授权时保留这句话')
        assert page.evaluate('mockRequests.length===requestsBeforeConsent')
        page.locator('#chat-attach').uncheck()
        page.evaluate('window.denyScreenShare=false')
        page.locator('#chat-attach').check()
        expect(page.locator('#screen-share')).to_have_attribute('aria-pressed', 'true')
        expect(page.locator('#chat-attach')).to_be_checked()
        page.locator('#screen-share').click()
        page.evaluate("mockFail=true;mockErrorText='记忆格式和普通回复均未成功：接口没有返回可显示的回复，请检查模型名称及接口兼容性后重试'")
        page.locator('#chat-input').fill('空回复时保留我的问题')
        page.locator('#chat-send').click()
        expect(page.locator('#chat-messages')).to_contain_text('普通回复均未成功')
        expect(page.locator('#chat-input')).to_have_value('空回复时保留我的问题')
        expect(page.locator('#chat-send')).to_be_enabled()
        page.evaluate("mockFail=false;mockReplyNotice='本轮已改用普通回复，未自动整理新记忆。'")
        page.locator('#chat-send').click()
        expect(page.locator('#chat-input')).to_have_value('')
        expect(page.locator('#chat-messages')).to_contain_text('本轮已改用普通回复')
        expect(page.locator('#chat-send')).to_be_enabled()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.memory.items.length') == 1
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        page.screenshot(path=str(root/'artifacts/长期记忆预览.png'), full_page=True)
        message_count=page.evaluate('JSON.parse(Native.snapshot()).ai.messages.length')
        page.locator('#memory-list details').filter(has_text='称呼我小林，我喜欢科幻小说').evaluate('(entry)=>entry.open=true')
        page.locator('#memory-list').get_by_role('button',name='删除记忆：称呼我小林，我喜欢科幻小说',exact=True).click()
        expect(page.locator('#memory-count')).to_have_text('已有记忆 0 条')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.messages.length') == message_count
        page.locator('nav [data-tab="home"]').click()
        page.evaluate("document.getElementById('home-appearance').open=true")
        expect(page.locator('#appearance-switch')).to_have_count(0)
        expect(page.locator('#appearance-label')).to_have_text('形象 · 样本')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.messages.length') == message_count
        page.evaluate("window.outsideCalls=0;Native.lookOutside=()=>{outsideCalls++};null")
        page.locator('.app-header [data-tab="settings"]').click()
        page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('#outside-interval')).to_have_value('8')
        page.locator('#outside-interval').fill('2')
        page.get_by_role('button',name='保存看看外面间隔',exact=True).click()
        expect(page.locator('#outside-interval')).to_have_value('2')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.outsideInterval')==2
        page.locator('#outside-interval').fill('300')
        page.get_by_role('button',name='保存看看外面间隔',exact=True).click()
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.outsideInterval')==300
        page.locator('#outside-interval').fill('15')
        page.evaluate('refresh()')
        expect(page.locator('#outside-interval')).to_have_value('15')
        page.get_by_role('button',name='保存看看外面间隔',exact=True).click()
        page.locator('#outside-open').click()
        page.wait_for_function('outsideCalls===1')
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
        expect(page.locator('#library-pack')).to_have_count(0)
        page.get_by_role('button', name='导入待机图片', exact=True).click()
        assert page.evaluate("packCalls.some(c=>c[0]==='selectImages'&&c[1]==='q'&&c[2]==='idle')")
        page.evaluate("Native.mockFrames('q','idle',2)")
        expect(page.locator('.library-card').first.locator('.library-badge')).to_have_text('2 帧 · 已导入')
        page.locator('.library-card').first.get_by_role('button', name='恢复样本').click()
        assert page.evaluate("packCalls.some(c=>c[0]==='resetImages'&&c[1]==='q'&&c[2]==='idle')")
        expect(page.locator('#pack-count')).to_have_text('0 / 12 已替换')
        page.locator('nav [data-tab="home"]').click()
        page.evaluate("document.getElementById('home-appearance').open=true")
        page.locator('#pet-name').fill('小夜')
        page.locator('#pet-name-form button').click()
        expect(page.locator('.stage-bottom [data-pet-name]')).to_have_text('小夜')
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.messages.length') == message_count
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
        page.locator('#add-action').click()
        custom=page.locator('.library-card[data-action^="custom_"]').last
        custom.locator('[data-rule="name"]').fill('伸懒腰')
        custom.locator('[data-rule="trigger"]').select_option('hold')
        custom.locator('[data-rule="holdMs"]').fill('1')
        custom.get_by_role('button',name='保存动作设置').click()
        action=custom.get_attribute('data-action')
        assert page.evaluate("packCalls.some(c=>c[0]==='actionChange'&&c[2].trigger==='hold'&&c[2].holdMs===1000)")
        custom.get_by_role('button',name='导入伸懒腰精灵图').click()
        assert page.evaluate("packCalls.some(c=>c[0]==='selectSprite'&&c[1]==='q')")
        page.evaluate("window.mockPreviewData='data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aD1sAAAAASUVORK5CYII=';")
        page.evaluate(f"Native.mockFrames('q','{action}',2)")
        custom.get_by_role('button',name='预览',exact=True).click()
        expect(page.locator('#hero-pet svg')).to_be_hidden()
        expect(page.locator('#hero-pet img')).to_be_visible()
        assert page.evaluate("packCalls.some(c=>c[0]==='previewFrame'&&c[1]==='q'&&c[2].startsWith('custom_'))")
        page.evaluate("Native.gesture('hold',1000)")
        assert page.evaluate('JSON.parse(Native.snapshot()).action')==action
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.hasKey') is True
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-appearance').evaluate('(node)=>node.open=true');page.locator('#settings-action-library').click()
        # A presented action is acknowledged once after a paint, even when its art is cached.
        page.evaluate("tab('home');Native.playAction('q','touch')")
        page.wait_for_function("packCalls.some(c=>c[0]==='framePresented'&&c[1]==='q'&&c[2]==='touch')")
        seq=page.evaluate('state.actionSequence')
        page.evaluate('renderFrame();renderFrame()')
        page.wait_for_timeout(80)
        assert page.evaluate("packCalls.filter(c=>c[0]==='framePresented'&&c[3]===state.actionSequence).length")==1
        page.evaluate("Native.playAction('q','touch')")
        page.wait_for_function("packCalls.filter(c=>c[0]==='framePresented'&&c[3]===state.actionSequence).length===1")
        assert page.evaluate('state.actionSequence')==seq+1
        # A failed native image read must retain the visible custom role, not flash SVG.
        page.evaluate("Native.mockFrames('q','touch',2);renderFrame()")
        expect(page.locator('#hero-pet img')).to_be_visible();expect(page.locator('#hero-pet svg')).to_be_hidden()
        page.evaluate("""window.artBeforeFailure=document.querySelector('#hero-pet img').src;window.goodPreview=Native.previewFrame;window.goodThumbnail=Native.thumbnail;Native.previewFrame=()=>'';Native.thumbnail=()=>'';thumbnailCache={};Native.playAction('q','touch');""")
        expect(page.locator('#hero-pet svg')).to_be_hidden();expect(page.locator('#hero-pet img')).to_be_visible()
        assert page.locator('#hero-pet img').evaluate('(img)=>img.src')==page.evaluate('artBeforeFailure')
        page.evaluate("Native.previewFrame=goodPreview;Native.thumbnail=goodThumbnail;renderFrame()")
        page.wait_for_function("document.querySelector('#hero-pet img').complete&&document.querySelector('#hero-pet img').naturalWidth>0")
        print('PASS: temporary image read failure retains custom art and empty results are retried rather than replaced by the default SVG.')
        # Delayed authored image decoding must not borrow the previous idle nod.
        import base64
        held_routes=[]
        page.route('**/slow-touch.png',lambda route:held_routes.append(route))
        page.evaluate("window.mockPreviewData=new URL('/slow-touch.png',location.href).href;Native.mockFrames('q','touch',2);Native.playAction('q','touch')")
        page.wait_for_function("pendingVisualSrc.endsWith('/slow-touch.png')&&!document.querySelector('#hero-pet img').src.endsWith('/slow-touch.png')")
        assert not page.evaluate("document.querySelector('#hero-pet').classList.contains('touch-fallback')")
        assert page.locator('#hero-pet img').evaluate('(img)=>getComputedStyle(img).animationName')=='none'
        assert page.evaluate("packCalls.filter(c=>c[0]==='framePresented'&&c[3]===state.actionSequence).length")==0
        assert held_routes
        png=base64.b64decode('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aD1sAAAAASUVORK5CYII=')
        for route in held_routes:route.fulfill(status=200,content_type='image/png',body=png)
        page.wait_for_function("document.querySelector('#hero-pet img').complete&&document.querySelector('#hero-pet img').naturalWidth>0")
        page.wait_for_function("packCalls.filter(c=>c[0]==='framePresented'&&c[3]===state.actionSequence).length===1")
        assert not page.evaluate("document.querySelector('#hero-pet').classList.contains('touch-fallback')")
        assert page.locator('#hero-pet img').evaluate('(img)=>getComputedStyle(img).animationName')=='none'
        page.unroute('**/slow-touch.png')
        page.evaluate("tab('actions')")
        touch=page.locator('.library-card[data-action="touch"]')
        before=page.evaluate("packCalls.filter(c=>c[0]==='actionChange'&&c[2].operation==='delete').length")
        confirm_decision['accept']=False
        touch.get_by_role('button',name='删除动作').click()
        expect(touch).to_have_count(1)
        assert page.evaluate("packCalls.filter(c=>c[0]==='actionChange'&&c[2].operation==='delete').length")==before
        confirm_decision['accept']=True
        touch.get_by_role('button',name='删除动作').click()
        expect(touch).to_have_count(0)
        assert page.evaluate("packCalls.some(c=>c[0]==='actionChange'&&c[1]==='q'&&c[2].operation==='delete'&&c[2].id==='touch')")
        expect(page.locator('#library-pack')).to_have_count(0);expect(touch).to_have_count(0)
        assert page.evaluate('JSON.parse(Native.snapshot()).ai.config.hasKey') is True
        assert not errors, errors
        page.evaluate("tab('chat')")
        # Recognition is a draft: no automatic AI send, preserve existing typed text.
        page.evaluate("window.voiceCalls=[];window.mockVoiceState={listening:false,automatic:true,status:'已就绪'};const voiceSnapshotBase=Native.snapshot;Native.snapshot=()=>JSON.stringify({...JSON.parse(voiceSnapshotBase()),voice:mockVoiceState});Native.voiceStart=()=>voiceCalls.push('start');Native.voiceCancel=()=>voiceCalls.push('cancel');Native.voiceStop=()=>voiceCalls.push('stop');Native.voiceRead=()=>voiceCalls.push('read');Native.voiceConfigure=value=>voiceCalls.push(['automatic',value]);null")
        before=page.evaluate('aiState.messages.length')
        page.locator('#chat-input').fill('我原来写的文字')
        page.evaluate("document.getElementById('home-assistant').open=true")
        page.locator('#voice-start').click()
        page.evaluate("voiceResult('今天心情很好')")
        expect(page.locator('#chat-input')).to_have_value('我原来写的文字\n今天心情很好')
        assert page.evaluate('aiState.messages.length')==before
        page.evaluate("mockVoiceState={listening:true,automatic:true,status:'正在听，请说话…'};applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#voice-start')).to_be_disabled()
        expect(page.locator('#voice-cancel')).to_be_visible()
        page.locator('#voice-cancel').click()
        page.evaluate("mockVoiceState={listening:false,automatic:true,status:'已取消'};applyNative(JSON.parse(Native.snapshot()))")
        page.locator('#voice-read').click();page.locator('#voice-stop').click()
        page.locator('#voice-auto').uncheck()
        assert page.evaluate("JSON.stringify(voiceCalls)")== '["start","cancel","read","stop",["automatic",false]]', page.evaluate("JSON.stringify(voiceCalls)")
        expect(page.locator('#chat-input')).to_have_value('我原来写的文字\n今天心情很好')
        # Operation mode keeps speech out of chat and never executes on recognition alone.
        page.evaluate("window.phoneCalls=[];Native.phoneOperation=command=>phoneCalls.push(command);Native.phoneControlSettings=()=>phoneCalls.push('settings');Native.phoneOperationCancel=()=>phoneCalls.push('cancel');null")
        page.locator('#voice-command-mode').check()
        before=page.evaluate('aiState.messages.length')
        page.evaluate("voiceResult('打开微信')")
        expect(page.locator('#phone-command')).to_have_value('打开微信')
        assert page.evaluate('phoneCalls.length')==0
        expect(page.locator('#chat-input')).to_have_value('我原来写的文字\n今天心情很好')
        page.locator('#phone-command-form button').click()
        assert page.evaluate('phoneCalls')==['打开微信']
        assert page.evaluate('aiState.messages.length')==before
        page.locator('[data-phone-command="返回"]').click()
        page.locator('#phone-control-settings').click();page.locator('#phone-operation-cancel').click()
        assert page.evaluate('phoneCalls')==['打开微信','返回','settings','cancel']
        page.evaluate("Native.mockPhoneControl({enabled:true,status:'手机操作已就绪',apps:[{label:'测试应用',package:'com.example.test'}]})")
        page.locator('#phone-app').select_option('com.example.test')
        expect(page.locator('#phone-command')).to_have_value('打开com.example.test')
        print('PASS: phone operation speech remains a separate draft until explicit preview, routes navigation/settings/cancel through native controls, and selects apps by unique package.')
        page.locator('.bottom-nav [data-tab="home"]').click()
        page.evaluate("window.suggestionCalls=[];Native.mockPhoneSuggestions([{id:'offer-not-command',label:'调整微信通知'}])")
        expect(page.locator('.phone-suggestion-actions button')).to_have_text('调整微信通知')
        assert page.evaluate('suggestionCalls.length')==0
        before_requests=page.evaluate('mockRequests.length')
        page.locator('.phone-suggestion-actions button').click()
        assert page.evaluate('suggestionCalls')==['offer-not-command']
        assert page.evaluate('mockRequests.length')==before_requests
        expect(page.locator('.phone-suggestion-actions button')).to_have_count(0)
        page.evaluate("Native.mockPhoneSuggestions([{id:'safe-id',label:'<img src=x onerror=window.injected=true>'}])")
        expect(page.locator('.phone-suggestion-actions button')).to_have_text('<img src=x onerror=window.injected=true>')
        expect(page.locator('.phone-suggestion-actions img')).to_have_count(0)
        page.locator('#chat-record-group').select_option('proactive')
        expect(page.locator('.phone-suggestion-actions button')).to_have_count(0)
        page.locator('#chat-record-group').select_option('chat')
        page.evaluate('Native.mockPhoneSuggestions([])')
        print('PASS: settings suggestions render as safe text, never execute on display, send only an opaque token on explicit click, and stay out of proactive history (mock bridge).')

        page.screenshot(path=str(root/'artifacts/对话模块预览.png'), full_page=True)
        print('PASS: Voice bridge leaves recognition as an editable draft without sending, preserves existing input, supports listening/cancel/read/stop and auto-read toggles.')
        page.locator('#chat-input').fill('只存本机的随手记录')
        page.evaluate("Native.quickNote=text=>{window.mockQuickNote=text;}")
        before_requests=page.evaluate('mockRequests.length');page.locator('#chat-save-note').click()
        assert page.evaluate('mockQuickNote')=='只存本机的随手记录';assert page.evaluate('mockRequests.length')==before_requests
        expect(page.locator('#chat-input')).to_have_value('只存本机的随手记录')
        page.evaluate("quickNoteSaved('只存本机的随手记录')");expect(page.locator('#chat-input')).to_have_value('')
        page.locator('#chat-input').fill('继续写的新内容');page.evaluate("quickNoteSaved('旧内容')");expect(page.locator('#chat-input')).to_have_value('继续写的新内容');page.locator('#chat-input').fill('')
        print('PASS: quick note button uses the local bridge without an AI request, preserves input until save acknowledgment, and never clears a newer draft (mock transport).')

        page.evaluate("""window.timerCalls=[];window.countdownMock={};const oldSnapshot=Native.snapshot;Native.snapshot=()=>JSON.stringify({...JSON.parse(oldSnapshot()),countdown:countdownMock});
        Native.timerStart=(seconds,system)=>{timerCalls.push(['start',seconds,system]);countdownMock=system?{external:true}:{running:true,remaining:seconds*1000};applyNative(JSON.parse(Native.snapshot()));};
        Native.timerCancel=()=>timerCalls.push(['cancel']);Native.timerClock=()=>timerCalls.push(['clock']);Native.timerSilence=()=>timerCalls.push(['silence']);tab('clock');""")
        page.locator('#countdown-length').fill('30');page.locator('#countdown-unit').select_option('1')
        page.locator('#countdown-form button[type=submit]').click()
        expect(page.locator('#countdown-status')).to_contain_text('30 秒')
        page.locator('#countdown-backend').select_option('system');page.locator('#countdown-form button[type=submit]').click()
        expect(page.locator('#countdown-status')).to_contain_text('系统时钟')
        page.locator('#countdown-length').fill('25');page.locator('#countdown-unit').select_option('3600');page.locator('#countdown-form button[type=submit]').click()
        page.locator('#countdown-cancel').click();page.locator('#countdown-clock').click();page.locator('#countdown-silence').click()
        assert page.evaluate('timerCalls')==[['start',30,False],['start',30,True],['cancel'],['clock'],['silence']]
        print('PASS: clock timer converts units, defaults to software notification countdown, supports system clock/status and cancel/clock/silence, and rejects durations above 24 hours (mock transport).')
        page.evaluate("""window.taskCalls=[];window.tasksMock={items:[],notifications:true,exact:true};const timerSnapshot=Native.snapshot;Native.snapshot=()=>JSON.stringify({...JSON.parse(timerSnapshot()),tasks:tasksMock});
        Native.taskAdd=(text,when,kind,tags)=>{taskCalls.push(['add',text,when,kind,tags]);tasksMock.items.push({id:'task'+(window.mockTaskSequence=(window.mockTaskSequence||0)+1),text,kind,tags:tags?tags.split(/[，,]/).map(t=>t.trim()):[],due:when?new Date(when).getTime():0,done:false,delivered:false});taskAdded();applyNative(JSON.parse(Native.snapshot()));};
        Native.taskChange=(id,op)=>{taskCalls.push([op,id]);if(op==='delete')tasksMock.items=tasksMock.items.filter(r=>r.id!==id);else if(op==='pin'||op==='unpin')tasksMock.items.find(r=>r.id===id).pinned=op==='pin';else tasksMock.items.find(r=>r.id===id).done=op==='done';applyNative(JSON.parse(Native.snapshot()));};
        Native.taskPermissions=()=>taskCalls.push(['permissions']);applyNative(JSON.parse(Native.snapshot()));""")
        page.locator('nav [data-tab="notes"]').click()
        expect(page.locator('#page-notes')).to_be_visible()
        expect(page.locator('#tasks-form')).to_be_hidden()
        page.locator('[data-task-type="todo"]').click();page.locator('#new-note').click()
        page.locator('#task-text').fill('买牛奶');page.locator('#task-save').click()
        expect(page.locator('#task-text')).to_have_value('');expect(page.locator('#tasks-list')).to_contain_text('买牛奶')
        page.locator('#new-note').click()
        page.locator('#task-text').fill('<img src=x onerror=alert(1)>取快递');page.locator('#todo-remind').check();page.locator('#task-when').fill('2030-01-02T15:00');page.locator('#task-save').click()
        assert page.locator('#tasks-list img').count()==0
        assert page.evaluate('taskCalls.slice(0,2)')==[['add','买牛奶','','todo',''],['add','<img src=x onerror=alert(1)>取快递','2030-01-02T15:00','todo','']]
        page.locator('#tasks-list').get_by_role('checkbox',name='标记完成：买牛奶',exact=True).click()
        expect(page.locator('#tasks-list')).not_to_contain_text('买牛奶')
        page.locator('#tasks-filter').select_option('done');expect(page.locator('#tasks-list')).to_contain_text('买牛奶')
        page.locator('#tasks-list').get_by_role('checkbox',name='恢复待办：买牛奶',exact=True).click();page.locator('#tasks-filter').select_option('pending')
        confirm_decision['accept']=False;before=page.evaluate('taskCalls.length');page.locator('.todo-card').filter(has_text='买牛奶').get_by_role('button',name='删除',exact=True).click();assert page.evaluate('taskCalls.length')==before
        confirm_decision['accept']=True;page.locator('.todo-card').filter(has_text='买牛奶').get_by_role('button',name='删除',exact=True).click();expect(page.locator('#tasks-list')).not_to_contain_text('买牛奶')
        page.locator('#page-notes .notes-help').filter(has=page.locator('#tasks-permissions')).locator('summary').click();page.locator('#tasks-permissions').click();assert page.evaluate('taskCalls.at(-1)')==['permissions']
        print('PASS: local tasks form separates undated todos from dated reminders, clears only acknowledged input, renders text safely, supports completed filters/undo, and respects canceled deletion (mock transport).')
        page.evaluate("""Native.taskUpdate=(id,text,tags)=>{taskCalls.push(['edit',id,text,tags]);const row=tasksMock.items.find(r=>r.id===id);row.text=text;row.tags=tags.split(/[，,]/);taskAdded();applyNative(JSON.parse(Native.snapshot()));};Native.alarmAdd=(time,text)=>{taskCalls.push(['alarm',time,text]);tasksMock.items.push({id:'alarm1',text,kind:'alarm',due:Date.now()+3600000,tags:[],done:false,delivered:false});applyNative(JSON.parse(Native.snapshot()));};""")
        page.locator('[data-task-type="note"]').click();page.locator('#new-note').click();page.locator('#task-text').fill('读书笔记\n第二行');page.locator('#task-tags').fill('读书，生活');page.locator('#task-save').click()
        expect(page.locator('#tasks-list')).to_contain_text('读书笔记');expect(page.locator('#tasks-list')).not_to_contain_text('取快递')
        assert page.locator('#tasks-list').get_by_role('checkbox').count()==0
        expect(page.locator('#tasks-form')).to_be_hidden()
        assert page.locator('.note-card').count()==1
        page.locator('#tasks-tag-filter').select_option('读书');expect(page.locator('#tasks-list')).to_contain_text('第二行')
        page.locator('#tasks-list .note-row-menu summary').click();page.locator('#tasks-list').get_by_role('button',name='编辑',exact=True).click();page.locator('#task-text').fill('修改后的读书笔记');page.locator('#task-tags').fill('读书');page.locator('#task-save').click()
        expect(page.locator('#tasks-list')).to_contain_text('修改后的读书笔记')
        page.screenshot(path=str(root/'artifacts/笔记页面预览.png'),full_page=True)
        page.locator('nav [data-tab="clock"]').click()
        expect(page.locator('#page-clock')).to_be_visible()
        page.locator('#alarm-time').fill('08:30');page.locator('#alarm-text').fill('起床');page.locator('#alarm-form button').click()
        expect(page.locator('#alarm-list')).to_contain_text('起床');assert page.evaluate('taskCalls.at(-1)')==['alarm','08:30','起床']
        page.locator('#alarm-list').get_by_role('button',name='取消闹钟').last.click();expect(page.locator('#alarm-list')).to_contain_text('已取消')
        print('PASS: independent alarm creation/cancel and note tabs, multiple tag filters, multiline notes and editing preserve task types (mock transport).')
        page.evaluate("tasksMock.items.push({id:'voice-reminder',kind:'todo',text:'喝水',tags:[],created:Date.now(),due:Date.now()+120000,done:false,delivered:false});applyNative(JSON.parse(Native.snapshot()));")
        page.locator('nav [data-tab="notes"]').click();page.locator('[data-task-type="all"]').click();page.locator('#tasks-tag-filter').select_option('')
        expect(page.locator('#tasks-list')).to_contain_text('修改后的读书笔记');expect(page.locator('#tasks-list')).to_contain_text('喝水');expect(page.locator('#tasks-list')).not_to_contain_text('起床')
        reminder=page.locator('.todo-card').filter(has_text='喝水');expect(reminder).to_contain_text('响铃提醒');expect(reminder).to_contain_text('待提醒')
        count=page.evaluate('tasksMock.items.length');reminder.get_by_role('checkbox').click()
        expect(reminder.get_by_role('checkbox')).to_be_checked();expect(reminder).to_contain_text('已完成');assert page.evaluate('taskCalls.at(-1)')==['done','voice-reminder'];assert page.evaluate('tasksMock.items.length')==count
        expect(page.locator('#notes-state-filter')).to_be_hidden();page.locator('[data-task-type=todo]').click();expect(page.locator('#tasks-list')).not_to_contain_text('喝水')
        page.locator('#tasks-filter').select_option('done');expect(reminder).to_be_visible();reminder.get_by_role('checkbox').click();expect(page.locator('#tasks-list')).not_to_contain_text('喝水')
        page.evaluate("tasksMock.items.find(r=>r.id==='voice-reminder').delivered=true;applyNative(JSON.parse(Native.snapshot()));")
        page.locator('#tasks-filter').select_option('pending');expect(reminder).to_contain_text('已提醒');expect(reminder.get_by_role('checkbox')).not_to_be_checked()
        page.locator('#notes-search').fill('喝水');expect(page.locator('.todo-card')).to_have_count(1);expect(page.locator('.note-card')).to_have_count(0);page.locator('#notes-search').fill('')
        page.locator('[data-task-type="note"]').click();expect(page.locator('#tasks-list')).not_to_contain_text('喝水');page.locator('#new-note').click();expect(page.locator('#task-kind')).to_have_value('note');page.locator('#task-edit-cancel').click()
        print('PASS: reminders and notes share the default All list without duplicating records; reminder checkbox updates the original ID, completed filters work, and delivery remains distinct from completion (mock transport).')

        page.screenshot(path=str(root/'artifacts/时钟页面预览.png'),full_page=True)
        page.locator('nav [data-tab="notes"]').click()
        page.locator('#tasks-tag-filter').select_option('')
        page.locator('#new-note').click();page.locator('#task-text').fill('工作备忘\n明天提交报告');page.locator('#task-tags').fill('工作');page.locator('#task-save').click()
        page.locator('#notes-search').fill('提交报告');expect(page.locator('.note-card')).to_have_count(1);expect(page.locator('#tasks-list')).to_contain_text('工作备忘')
        page.locator('#notes-search').fill('读书');expect(page.locator('.note-card')).to_have_count(1);expect(page.locator('#tasks-list')).to_contain_text('修改后的读书笔记')
        page.locator('#notes-search').fill('<img>');expect(page.locator('.note-card')).to_have_count(0);expect(page.locator('#tasks-list')).to_contain_text('没有找到')
        page.locator('#notes-search').fill('');page.locator('.note-card').filter(has_text='修改后的读书笔记').locator('.note-row-menu summary').click();page.locator('.note-card').filter(has_text='修改后的读书笔记').get_by_role('button',name='置顶',exact=True).click()
        expect(page.locator('.note-card').first).to_contain_text('置顶 · 修改后的读书笔记')
        page.locator('.note-card').first.locator('.note-row-menu summary').click();page.locator('.note-card').first.get_by_role('button',name='取消置顶').click();expect(page.locator('#tasks-list')).not_to_contain_text('置顶 ·')
        # Editing drafts are isolated by note ID and do not replace the saved original until acknowledgment.
        page.locator('.note-card').filter(has_text='修改后的读书笔记').locator('.note-row-menu summary').click();page.locator('.note-card').filter(has_text='修改后的读书笔记').get_by_role('button',name='编辑',exact=True).click();page.locator('#task-text').fill('编辑草稿，尚未覆盖原文');page.locator('#task-edit-cancel').click()
        expect(page.locator('#tasks-list')).to_contain_text('修改后的读书笔记');expect(page.locator('#tasks-list')).not_to_contain_text('编辑草稿')
        page.locator('.note-card').filter(has_text='修改后的读书笔记').locator('.note-row-menu summary').click();page.locator('.note-card').filter(has_text='修改后的读书笔记').get_by_role('button',name='编辑',exact=True).click();expect(page.locator('#task-text')).to_have_value('编辑草稿，尚未覆盖原文')
        page.locator('#task-save').click();expect(page.locator('#tasks-list')).to_contain_text('编辑草稿，尚未覆盖原文')
        assert page.evaluate("Object.keys(localStorage).filter(k=>k.startsWith('pet.noteDraft.')).length")==0
        # Durable drafts survive a page restart; canceled discard and failed writes keep content.
        page.locator('#new-note').click();page.locator('#task-text').fill('未完成的草稿\n正文');page.locator('#task-tags').fill('草稿')
        expect(page.locator('#note-autosave-status')).to_contain_text('已自动保存')
        page.locator('#task-edit-cancel').click();expect(page.locator('#note-draft-hint')).to_contain_text('未完成')
        page.reload();page.locator('nav [data-tab="notes"]').click();page.locator('#new-note').click()
        expect(page.locator('#task-text')).to_have_value('未完成的草稿\n正文');expect(page.locator('#task-tags')).to_have_value('草稿')
        confirm_decision['accept']=False;page.locator('#note-discard-draft').click();expect(page.locator('#tasks-form')).to_be_visible()
        page.evaluate("Native.noteDraftWrite=()=>false");page.locator('#task-text').fill('保存失败仍保留');page.locator('#task-edit-cancel').click();expect(page.locator('#tasks-form')).to_be_visible();expect(page.locator('#task-text')).to_have_value('保存失败仍保留')
        page.evaluate('delete Native.noteDraftWrite');confirm_decision['accept']=True;page.locator('#note-discard-draft').click();expect(page.locator('#tasks-form')).to_be_hidden()
        page.locator('#new-note').click();expect(page.locator('#task-text')).to_have_value('');page.locator('#task-edit-cancel').click()
        print('PASS: notebook search matches body and tags safely; pin/unpin reorders cards; drafts restore across reload, canceled discard preserves input, and failed persistence blocks leaving editor (mock transport).')
        page.evaluate("""window.overlayCalls=[];window.overlayRequested=true;const overlayBase=Native.snapshot;window.originalOverlay=Native.overlay;Native.snapshot=()=>{const root=JSON.parse(overlayBase());root.overlayLifecycle={requested:overlayRequested,running:true,waiting:overlayRequested};root.overlayActive=false;root.overlayPermission=false;return JSON.stringify(root);};Native.overlay=on=>{overlayCalls.push(on);overlayRequested=on;applyNative(JSON.parse(Native.snapshot()));};window.restoreOverlayMock=()=>{Native.snapshot=overlayBase;Native.overlay=originalOverlay;applyNative(JSON.parse(Native.snapshot()));};applyNative(JSON.parse(Native.snapshot()));tab('home');""")
        expect(page.locator('#overlay-switch')).to_have_attribute('aria-checked','true');expect(page.locator('#overlay-description')).to_contain_text('等待系统恢复')
        page.locator('#overlay-switch').click();assert page.evaluate('overlayCalls')==[False];expect(page.locator('#overlay-switch')).to_have_attribute('aria-checked','false')
        page.evaluate('restoreOverlayMock()')
        print('PASS: a temporarily unavailable overlay retains its requested switch state and an explicit click turns it off instead of reopening permissions.')
        page.evaluate("window.widgetCalls=0;Native.widgetPin=()=>widgetCalls++;tab('settings')")
        page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        page.locator('#widget-add').click();assert page.evaluate('widgetCalls')==1
        page.evaluate("Native.widgetCheck=()=>widgetCalls++;tab('settings')")
        page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        assert page.locator('.home-widget-entry, #widget-add-home, #widget-home-status').count()==0;page.locator('#widget-check').click();assert page.evaluate('widgetCalls')==2
        page.evaluate("const widgetBase=Native.snapshot;Native.snapshot=()=>{const root=JSON.parse(widgetBase());root.widgetSupport={version:'0.2.62-day-night-widget',status:'系统尚未识别桌宠小部件',launcher:'测试桌面'};return JSON.stringify(root);};applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#widget-status')).to_contain_text('系统尚未识别');expect(page.locator('#app-version')).to_contain_text('0.2.62-day-night-widget')
        print('PASS: widget settings calls the native pin request and provides manual launcher instructions (mock transport).')
        assert page.locator('#payment-panel, [id^="payment-"]').count()==0
        assert page.locator('script[src="payments.js"]').count()==0
        print('PASS: the payment collection UI and script are removed; notes remain available.')
        page.evaluate("""window.newsCalls=[];window.newsMock={enabled:true,source:'mixed',seconds:3600,status:'等待新闻',latest:{}};const newsBase=Native.snapshot;Native.snapshot=()=>{const root=JSON.parse(newsBase());root.ai={...root.ai,news:newsMock};return JSON.stringify(root);};Native.newsConfigure=(enabled,source,seconds)=>{newsCalls.push(['configure',enabled,source,seconds]);Object.assign(newsMock,{enabled,source,seconds,status:'设置已保存'});return '';};Native.newsPreview=()=>{newsCalls.push(['preview']);newsMock.latest={title:'测试新闻标题',summary:'测试新闻的正文摘要，包含具体内容。',source:'中国新闻网',published:Date.now(),link:'https://www.chinanews.com.cn/gn/test.shtml'};newsMock.status='已播报';applyNative(JSON.parse(Native.snapshot()));};Native.newsOpen=()=>newsCalls.push(['open']);applyNative(JSON.parse(Native.snapshot()));tab('settings');""")
        page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        expect(page.locator('#news-source')).to_have_value('mixed');assert page.locator('#news-open').count()==0
        page.locator('#news-minutes').fill('45');page.locator('#news-form button[type=submit]').click();assert page.evaluate('newsCalls.at(-1)')==['configure',True,'mixed',2700]
        page.evaluate("""window.groupCalls=[];const groupBase=Native.snapshot;Native.snapshot=()=>{const root=JSON.parse(groupBase());root.ai={...root.ai,messages:[{role:'user',content:'手动聊天保留',time:new Date(2026,10,16,10,5).getTime()}],proactiveMessages:[{role:'assistant',content:'单独保存的新闻摘要',time:new Date(2025,0,1,0,1).getTime()}]};return JSON.stringify(root);};Native.aiClearMessages=group=>groupCalls.push(group);applyNative(JSON.parse(Native.snapshot()));tab('home');""")
        expect(page.locator('#chat-messages')).to_contain_text('手动聊天保留');expect(page.locator('#chat-messages time')).to_have_text('2026-11-16 10:05');expect(page.locator('#chat-messages')).not_to_contain_text('单独保存的新闻摘要')
        page.locator('#chat-record-group').select_option('proactive');expect(page.locator('#chat-messages')).to_contain_text('单独保存的新闻摘要');expect(page.locator('#chat-messages time')).to_have_text('2025-01-01 00:01');expect(page.locator('#chat-messages')).not_to_contain_text('手动聊天保留')
        page.locator('#chat-clear').click();assert page.evaluate('groupCalls')==['proactive']
        page.locator('#chat-record-group').select_option('chat');expect(page.locator('#chat-messages')).to_contain_text('手动聊天保留')
        page.evaluate("tab('settings')")
        page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        print('PASS: chat and proactive message groups render separately and clearing targets only the selected group (mock transport).')
        before=page.evaluate('mockRequests.length');page.locator('#news-preview').click();assert page.evaluate('mockRequests.length')==before;expect(page.locator('#news-latest')).to_have_text('测试新闻的正文摘要，包含具体内容。');assert page.locator('#news-open').count()==0
        page.locator('#news-enabled').uncheck();page.locator('#news-source').select_option('bbc');page.locator('#news-form button[type=submit]').click();assert page.evaluate('newsCalls.at(-1)')==['configure',False,'bbc',2700]
        print('PASS: proactive news defaults to domestic-first mixed sources, saves independent interval/source/enable, mock preview displays the body summary without exposing metadata and omits original-link controls (mock transport).')
        page.evaluate("Native.mockAiFields({memory:{enabled:true,automatic:true,limit:30,items:[{id:'purchase-merged',source:'purchase',category:'other',text:'已购买：店家「山间咖啡」；商品「冰美式」',purchaseCount:3,purchaseDays:2}]}})")
        page.locator('#memory-filter').select_option('all')
        expect(page.locator('.memory-badge')).to_contain_text('确认记录 3 次')
        print('PASS: consolidated purchase observation displays its conservative confirmation count (mock transport).')
        page.evaluate("Native.mockAiFields({purchaseStatus:'已暂存结算页的店家和商品，等待付款确认；尚未写入长期记忆'})")
        expect(page.locator('#purchase-status')).to_contain_text('尚未写入长期记忆')
        page.evaluate("Native.mockAiFields({purchaseStatus:'<img src=x onerror=alert(1)>'})")
        expect(page.locator('#purchase-status')).to_have_text('<img src=x onerror=alert(1)>');assert page.locator('#purchase-status img').count()==0
        print('PASS: purchase-stage status renders pending confirmation and untrusted text safely without claiming a saved purchase (mock transport).')
        page.locator('#memory-entry-editor').evaluate('(editor)=>editor.open=true')
        page.locator('#memory-text').fill('未保存的记忆草稿')
        before=page.evaluate('mockRequests.length')
        page.evaluate("window.previousMemorySnapshot=Native.snapshot;Native.snapshot=()=>{const root=JSON.parse(previousMemorySnapshot());root.ai.memory={enabled:true,automatic:true,items:[{id:'fresh-memory',text:'刷新后的购买记忆',category:'other',source:'purchase'}]};return JSON.stringify(root)};null")
        page.locator('#memory-refresh').click();expect(page.locator('#memory-list')).to_contain_text('刷新后的购买记忆');expect(page.locator('#memory-text')).to_have_value('未保存的记忆草稿');assert page.evaluate('mockRequests.length')==before
        page.evaluate("Native.snapshot=()=>{throw new Error('mock snapshot unavailable')};null")
        page.locator('#memory-refresh').click();expect(page.locator('#memory-list')).to_contain_text('刷新后的购买记忆');expect(page.locator('#memory-text')).to_have_value('未保存的记忆草稿')
        page.evaluate('Native.snapshot=previousMemorySnapshot;null')
        print('PASS: memory refresh reads the native snapshot without model calls, preserves editor drafts and retains displayed data on snapshot failure (mock transport).')
        page.locator('.app-header [data-tab="settings"]').click();page.evaluate("document.querySelectorAll('#page-settings details').forEach(d=>d.open=true)")
        page.evaluate("Native.memoryChange(JSON.stringify({operation:'configure',enabled:true,automatic:true}));Native.mockMemoryReview({pending:true,lastAt:1793678400000,status:'等待空闲归纳',topics:[{title:'<img src=x onerror=BAD=1>',role:'assistant'}]})")
        expect(page.locator('#memory-review-status')).to_contain_text('有记录待整理');expect(page.locator('#memory-review-topics')).to_contain_text('只代表聊过');assert page.locator('#memory-review-topics img').count()==0
        assert page.evaluate('window.reviewCalls||0')==0
        page.locator('#memory-review-now').click();assert page.evaluate('window.reviewCalls')==1;expect(page.locator('#memory-review-now')).to_be_disabled()
        page.evaluate("Native.mockMemoryReview({pending:false,running:false,status:'已整理20条记录；新增或更新2条记忆',topics:[]})");expect(page.locator('#memory-review-status')).to_contain_text('新增或更新2条');expect(page.locator('#memory-review-now')).to_be_enabled()
        page.evaluate("Native.memoryChange(JSON.stringify({operation:'configure',enabled:false,automatic:false}))");expect(page.locator('#memory-review-now')).to_be_disabled();expect(page.locator('#memory-review-status')).to_contain_text('长期记忆已停用')
        print('PASS: mock periodic memory review status, manual trigger/running disable, pending notice, safe topic titles, and off switch; no real background or model request tested.')
        page.evaluate("""window.asyncThumbCalls=[];const thumbSnapshot=Native.snapshot;Native.snapshot=()=>{const r=JSON.parse(thumbSnapshot());r.frameRevision=(r.frameRevision||0)+1000;r.customActionsByPack={q:{idle:1},normal:{}};r.customActions={idle:1};r.appearance='q';return JSON.stringify(r);};
        Native.thumbnail=()=>{throw new Error('synchronous thumbnail used');};Native.requestThumbnail=(pack,action,revision,ticket)=>{asyncThumbCalls.push([pack,action,revision,ticket]);setTimeout(()=>receiveThumbnail(ticket,'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jMZkAAAAASUVORK5CYII='),300);};applyNative(JSON.parse(Native.snapshot()));libraryPack='q';tab('actions');getThumbnail('idle','q');getThumbnail('idle','q');""")
        draft=page.locator('.library-card[data-action="idle"] [data-rule="name"]');draft.fill('未保存的动作名称')
        expect(page.locator('.library-card[data-action="idle"] img')).to_be_visible();expect(page.locator('.library-card[data-action="idle"] .library-preview svg')).to_be_hidden();expect(draft).to_have_value('未保存的动作名称')
        assert page.evaluate('asyncThumbCalls.length')==1
        print('PASS: thumbnails use the asynchronous bridge, coalesce duplicate requests, and update only the image without replacing unsaved action form text (mock transport).')
        page.evaluate("Native.frameTimings=()=>JSON.stringify([40,1500,60]);null")
        card=page.locator('.library-card[data-action="idle"]');card.get_by_role('button',name='查看GIF帧时长',exact=True).click()
        expect(card).to_contain_text('最长第2帧 1.50秒')
        card.locator('[data-rule="gifTiming"]').select_option('uniform');card.get_by_role('button',name='保存动作设置',exact=True).click()
        expect(card.locator('[data-rule="gifTiming"]')).to_have_value('uniform')
        print('PASS: GIF timing mode is saved per action and the local timing report identifies a long frame without reading an image or uploading it (mock transport).')
        assert not errors, errors
        browser.close()
        print('PASS: Native UI mock verifies key boundary, chat success/error behavior, safe model text, explicit screenshot attachment, memory CRUD/error preservation, independent deletion and casual settings, empty-response input preservation, plain-format recovery notice single appearance/sprite/metadata/frame bridge arguments, custom pet name and hold gesture routing; canceled deletion never reaches the bridge, confirmed deletion targets the selected pack only; first painted frame is acknowledged once per trigger, including cached repeat actions; delayed authored art has no borrowed idle nod or extra animation before or after loading.')
finally:
    server.shutdown(); server.server_close()

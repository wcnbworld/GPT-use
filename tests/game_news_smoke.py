"""Game/news settings with mocked Android metadata and native saving."""
from pathlib import Path
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from threading import Thread
from playwright.sync_api import sync_playwright,expect
root=Path(__file__).resolve().parents[1]
class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self,*args):pass
server=ThreadingHTTPServer(('127.0.0.1',0),partial(QuietHandler,directory=str(root/'app/src/main/assets')))
Thread(target=server.serve_forever,daemon=True).start()
try:
    with sync_playwright() as p:
        browser=p.chromium.launch(headless=True)
        page=browser.new_page(viewport={'width':390,'height':844});errors=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        page.add_init_script('''let sample;window.calls=[];
          window.Native={thumbnail:()=>'',snapshot:()=>{if(!sample){sample=PetModel.create(Date.now());sample.native=true;sample.phoneControl={apps:[{package:'com.example.game',label:'游戏 <文字>'},{package:'com.example.reader',label:'阅读'}]};}return JSON.stringify(sample);}};''')
        page.goto(f'http://127.0.0.1:{server.server_port}/')
        page.evaluate('''window.gameGate={enabled:true,packages:[],paused:false,status:'当前非游戏，按原间隔播报新闻'};
          const baseSnapshot=Native.snapshot;Native.snapshot=()=>{const root=JSON.parse(baseSnapshot());if(window.announcementPrefs)root.headphoneAnnouncements=announcementPrefs;if(typeof window.floatingReadSetting==="boolean")root.floatingChatRead=floatingReadSetting;root.floatingChatReadStatus=window.readPreviewStatus;root.floatingChatReadVoice=window.readVoice;root.kokoroVoicePack=window.kokoroPack;root.kokoroSmooth=window.smooth;root.doubaoVoice=window.doubaoVoice;root.ai={...aiState,news:{enabled:true,source:'mixed',seconds:3600,status:'等待新闻',gameGate}};return JSON.stringify(root);};
          Native.newsGameConfigure=payload=>{if(window.saveError)return saveError;gameGate={...gameGate,...JSON.parse(payload)};calls.push(JSON.parse(payload));return '';};applyNative(JSON.parse(Native.snapshot()));''')
        page.locator('.app-header [data-tab="settings"]').click();page.locator('#settings-category-senses').evaluate('(node)=>node.open=true');page.locator('#headphone-panel summary').click()
        page.evaluate("""window.floatingReadSetting=true;
          Native.floatingChatRead=value=>{floatingReadSetting=value;applyNative(JSON.parse(Native.snapshot()));};
          window.readVoice='system';window.previewVoices=[];
          window.kokoroPack={installed:false,busy:false,status:''};
          window.kokoroDownloads=0;window.kokoroImports=0;window.kokoroRemovals=0;window.smooth=false;
          window.doubaoVoice={speaker:'zh_female_shuangkuaisisi_uranus_bigtts',hasKey:false};
          window.doubaoCalls=[];
          Native.saveDoubaoVoice=(speaker,key,version,cloneId,speed,pitch,volume)=>{
            doubaoCalls.push([speaker,key.length,version,cloneId,speed,pitch,volume]);
            doubaoVoice={speaker,hasKey:doubaoVoice.hasKey||!!key,version,cloneId,speed,pitch,volume};
            applyNative(JSON.parse(Native.snapshot()));
            return '';
          };
          Native.clearDoubaoVoice=()=>{
            doubaoVoice.hasKey=false;
            applyNative(JSON.parse(Native.snapshot()));
            return '';
          };
          Native.kokoroSmooth=value=>{
            window.smooth=value;
            applyNative(JSON.parse(Native.snapshot()));
          };
          Native.downloadKokoroVoice=()=>{
            kokoroDownloads++;
            kokoroPack.busy=true;
            kokoroPack.status='正在下载晓晓 5%';
            applyNative(JSON.parse(Native.snapshot()));
          };
          Native.importKokoroVoice=()=>{
            kokoroImports++;
            kokoroPack={installed:true,busy:false,removable:true,status:'晓晓已导入'};
            applyNative(JSON.parse(Native.snapshot()));
          };
          Native.removeKokoroVoice=()=>{
            kokoroRemovals++;
            readVoice='system';
            kokoroPack={installed:false,busy:false,removable:false,status:'晓晓已卸载'};
            applyNative(JSON.parse(Native.snapshot()));
          };
          Native.floatingChatReadVoice=value=>{
            window.readVoice=value;
            applyNative(JSON.parse(Native.snapshot()));
          };
          Native.floatingChatReadPreview=()=>{
            previewVoices.push(readVoice);
            window.readPreviewStatus='媒体音量为零或已静音，请调高媒体音量';
            applyNative(JSON.parse(Native.snapshot()));
          };
          applyNative(JSON.parse(Native.snapshot()));""")
        floating_read=page.get_by_role('checkbox',name='自动朗读聊天和气泡回复')
        expect(floating_read).to_be_checked()
        floating_read.click()
        expect(floating_read).not_to_be_checked()
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(floating_read).not_to_be_checked()
        voice=page.locator('#floating-chat-read-voice')
        preview=page.locator('#floating-chat-read-preview')
        expect(voice).to_have_value('system')
        voice.select_option('xiaoya')
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(voice).to_have_value('xiaoya')
        preview.click()
        kokoro=page.locator('#floating-chat-read-voice-kokoro')
        download=page.locator('#kokoro-voice-download')
        expect(kokoro).to_have_js_property('disabled',True)
        download.click()
        assert page.evaluate('kokoroDownloads')==1
        expect(download).to_be_disabled()
        expect(page.locator('#kokoro-voice-import')).to_be_disabled()
        expect(page.locator('#kokoro-voice-status')).to_have_text('正在下载晓晓 5%')
        page.evaluate("kokoroPack={installed:false,busy:false,status:'晓晓下载失败，请检查网络后重试'};applyNative(JSON.parse(Native.snapshot()))")
        expect(download).to_be_enabled()
        expect(kokoro).to_have_js_property('disabled',True)
        download.click()
        assert page.evaluate('kokoroDownloads')==2
        page.evaluate("kokoroPack={installed:true,busy:false,status:''};applyNative(JSON.parse(Native.snapshot()))")
        expect(download).to_be_hidden()
        expect(kokoro).to_have_js_property('disabled',False)
        voice.select_option('kokoro-xiaoxiao')
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(voice).to_have_value('kokoro-xiaoxiao')
        smooth=page.locator('#kokoro-smooth')
        expect(smooth).to_be_visible()
        expect(smooth).not_to_be_checked()
        smooth.check()
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(smooth).to_be_checked()
        preview.click()
        remove=page.locator('#kokoro-voice-remove')
        import_voice=page.locator('#kokoro-voice-import')
        expect(import_voice).to_be_hidden()
        page.once('dialog',lambda dialog:dialog.dismiss())
        remove.click()
        assert page.evaluate('kokoroRemovals')==0
        page.once('dialog',lambda dialog:dialog.accept())
        remove.click()
        assert page.evaluate('kokoroRemovals')==1
        expect(voice).to_have_value('system')
        expect(remove).to_be_hidden()
        expect(kokoro).to_have_js_property('disabled',True)
        import_voice.click()
        assert page.evaluate('kokoroImports')==1
        expect(remove).to_be_visible()
        expect(kokoro).to_have_js_property('disabled',False)
        expect(page.locator('#kokoro-voice-status')).to_have_text('晓晓已导入')
        voice.select_option('system')
        expect(smooth).to_be_hidden()
        preview.click()
        voice.select_option('doubao-online')
        doubao_form=page.locator('#doubao-voice-form')
        expect(doubao_form).to_be_visible()
        doubao_speaker=page.locator('#doubao-voice-speaker')
        voice_key=page.locator('#doubao-voice-key')
        doubao_speaker.select_option('zh_female_wenrouxiaoya_uranus_bigtts')
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(doubao_speaker).to_have_value('zh_female_wenrouxiaoya_uranus_bigtts')
        voice_key.fill('mock-key')
        doubao_form.get_by_role('button',name='保存豆包语音').click()
        expect(voice_key).to_have_value('')
        expect(voice_key).to_have_attribute('placeholder','已保存，留空继续使用')
        assert page.evaluate('doubaoCalls')==[['zh_female_wenrouxiaoya_uranus_bigtts',8,'preset','',100,0,100]]
        assert 'mock-key' not in page.evaluate('Native.snapshot()')
        version=page.locator('#doubao-voice-version')
        clone=page.locator('#doubao-clone-id')
        version.select_option('icl3')
        expect(doubao_speaker).to_be_hidden()
        expect(clone).to_be_visible()
        clone.fill('StudioVoice_01')
        page.locator('#doubao-voice-speed').fill('85')
        page.locator('#doubao-voice-pitch').fill('-2')
        page.locator('#doubao-voice-volume').fill('120')
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(clone).to_have_value('StudioVoice_01')
        expect(version).to_have_value('icl3')
        doubao_form.get_by_role('button',name='保存豆包语音').click()
        assert page.evaluate('doubaoCalls.at(-1)')==['zh_female_wenrouxiaoya_uranus_bigtts',0,'icl3','StudioVoice_01',85,-2,120]
        expect(voice_key).to_have_attribute('placeholder','已保存，留空继续使用')
        preview.click()
        assert page.evaluate('previewVoices')==['xiaoya','kokoro-xiaoxiao','system','doubao-online']
        page.locator('#doubao-voice-clear').click()
        expect(voice_key).to_have_attribute('placeholder','从火山引擎语音控制台获取')
        voice.select_option('system')
        expect(doubao_form).to_be_hidden()
        expect(page.locator('#floating-chat-read-status')).to_contain_text('媒体音量为零或已静音')
        expect(floating_read).not_to_be_checked()
        toggle=page.locator('#headphone-announcements')
        expect(toggle).to_be_disabled()
        page.evaluate("""window.announcementChanges=[];window.previewCalls=0;Native.headphonePreview=()=>previewCalls++;
          Native.announcementOption=(key,value)=>{announcementChanges.push([key,value]);window.announcementPrefs[key]=value;};
          window.announcementPrefs={supported:true,enabled:false,permission:true};applyNative(JSON.parse(Native.snapshot()));""")
        expect(toggle).to_be_enabled()
        toggle.click()
        assert page.evaluate('announcementChanges')==[['enabled',True]]
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(toggle).to_be_checked()
        page.locator('#headphone-preview').click()
        assert page.evaluate('previewCalls')==1
        page.evaluate("window.announcementPrefs.status='媒体正在播放，本次已跳过';applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#headphone-announcements-status')).to_contain_text('媒体正在播放，本次已跳过')
        only=page.locator('#announcement-headphones-only')
        over=page.locator('#announcement-play-over-media')
        expect(only).to_be_checked()
        expect(over).not_to_be_checked()
        page.evaluate("window.announcementPrefs.permission=false;applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#announcement-bluetooth-permission')).to_be_visible()
        expect(page.locator('#headphone-preview')).to_be_disabled()
        only.click()
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(only).not_to_be_checked()
        expect(page.locator('#announcement-bluetooth-permission')).to_be_hidden()
        expect(page.locator('#headphone-preview')).to_be_enabled()
        over.click()
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(over).to_be_checked()
        expect(only).not_to_be_checked()
        toggle.click()
        assert page.evaluate('announcementChanges')==[['enabled',True],['headphonesOnly',False],['playOverMedia',True],['enabled',False]]
        page.evaluate('applyNative(JSON.parse(Native.snapshot()))')
        expect(toggle).not_to_be_checked()
        page.locator('#settings-category-company').evaluate('(node)=>node.open=true');page.locator('#news-panel summary').first.click()
        expect(page.locator('#news-game-enabled')).to_be_checked()
        expect(page.locator('#news-game-apps option').first).to_have_text('游戏 <文字>')
        page.locator('#news-game-apps').select_option(['com.example.game'])
        page.evaluate("gameGate.status='等待识别';applyNative(JSON.parse(Native.snapshot()))")
        assert page.locator('#news-game-apps').input_value()=='com.example.game'
        page.locator('#news-game-form button[type=submit]').click()
        assert page.evaluate('calls[0]')=={'enabled':True,'packages':['com.example.game']}
        page.evaluate("gameGate.paused=true;gameGate.status='游戏中，已暂停自动新闻';applyNative(JSON.parse(Native.snapshot()))")
        expect(page.locator('#news-game-status')).to_have_text('游戏中，已暂停自动新闻')
        page.locator('#news-game-enabled').uncheck();page.evaluate("window.saveError='保存失败'")
        page.locator('#news-game-form button[type=submit]').click();assert page.evaluate('calls.length')==1
        expect(page.locator('#news-game-enabled')).not_to_be_checked()
        page.evaluate("window.saveError=''");page.locator('#news-game-form button[type=submit]').click()
        assert page.evaluate('calls[1].enabled') is False
        assert page.evaluate('document.documentElement.scrollWidth<=innerWidth')
        assert not errors,errors
        browser.close();print('PASS: Doubao voice configuration, Kokoro download, import, removal, retry and saved smooth playback, chat voice selection and preview, game news default, safe app names, manual selection, status refresh preserving draft, save failures and opt-out (mock only).')
finally:server.shutdown()

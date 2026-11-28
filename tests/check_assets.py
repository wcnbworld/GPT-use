from pathlib import Path
from html.parser import HTMLParser
import re
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
assets = root / 'app/src/main/assets'

class Inspector(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()
        self.references = []
    def handle_starttag(self, tag, attributes):
        attrs = dict(attributes)
        if 'id' in attrs:
            assert attrs['id'] not in self.ids, 'Duplicate element ID: ' + attrs['id']
            self.ids.add(attrs['id'])
        if tag == 'use' and attrs.get('href', '').startswith('#'):
            self.references.append(attrs['href'][1:])
        if tag in ['script', 'link']:
            local = attrs.get('src') or attrs.get('href')
            if local:
                assert (assets / local).is_file(), 'Missing asset: ' + local

inspector = Inspector()
inspector.feed((assets / 'index.html').read_text())
script = (assets / 'app.js').read_text() + (assets / 'ai.js').read_text() + (assets / 'notifications.js').read_text() + (assets / 'news.js').read_text() + (assets / 'auto-watch.js').read_text() + (assets / 'ambient.js').read_text() + (assets / 'notes.js').read_text()
for identifier in re.findall(r"\$\('([^']+)'\)", script):
    assert identifier in inspector.ids, 'Missing UI element: ' + identifier
for reference in inspector.references:
    assert reference in inspector.ids, 'Missing SVG symbol: ' + reference
for tab in ['home', 'clock', 'notes', 'actions', 'settings']:
    assert 'page-' + tab in inspector.ids
assert 'chat-section' in inspector.ids
assert 'page-chat' not in inspector.ids
for setting in ['size', 'opacity']:
    assert setting + '-output' in inspector.ids
for path in (root / 'app/src/main').rglob('*.xml'):
    ET.parse(path)
manifest=(root/'app/src/main/AndroidManifest.xml').read_text()
assert 'PaymentListener' not in manifest
assert '.PetNotificationService' in manifest and 'BIND_NOTIFICATION_LISTENER_SERVICE' in manifest
assert 'android.service.notification.NotificationListenerService' in manifest
assert not (assets/'payments.js').exists()
activity=(root/'app/src/main/java/com/requiem/pet/MainActivity.java').read_text()
assert 'ACTION_NOTIFICATION_LISTENER_SETTINGS' in activity
assert 'payment' not in activity.lower()
assert not any(i.startswith('payment-') for i in inspector.ids)
assert not list((root/'app/src/main/java/com/requiem/pet').glob('Payment*.java'))
assert 'ReminderSoundService' in manifest and 'android.permission.POST_NOTIFICATIONS' in manifest
ns={'a':'http://schemas.android.com/apk/res/android'}
widget=ET.parse(root/'app/src/main/res/xml/pet_widget_info.xml').getroot()
assert widget.get('{'+ns['a']+'}initialLayout')=='@layout/pet_widget'
assert widget.get('{'+ns['a']+'}updatePeriodMillis')=='0'
receiver=ET.parse(root/'app/src/main/AndroidManifest.xml').getroot().find("application/receiver[@a:name='.PetWidgetProvider']",ns)
assert receiver is not None and receiver.get('{'+ns['a']+'}exported')=='true'
assert receiver.get('{'+ns['a']+'}permission')=='android.permission.BIND_APPWIDGET'
assert receiver.find('meta-data',ns).get('{'+ns['a']+'}resource')=='@xml/pet_widget_info'
assert 'widget-add' in inspector.ids
assert 'widget-add-home' not in inspector.ids and 'widget-home-status' not in inspector.ids
layout=ET.parse(root/'app/src/main/res/layout/pet_widget.xml').getroot()
widget_ids={node.get('{'+ns['a']+'}id','') for node in layout.iter()}
assert '@+id/widget_message' in widget_ids and '@+id/widget_name' not in widget_ids
assert '@+id/widget_chat' not in widget_ids and '@+id/widget_refresh' not in widget_ids
assert len(list(layout.iter('Button')))==2
provider=(root/'app/src/main/java/com/requiem/pet/PetWidgetProvider.java').read_text()
assert 'R.id.widget_message,open(c,id,"home")' in provider
assert (root/'app/src/main/res/drawable-nodpi/widget_day_scene.png').is_file()
assert (root/'app/src/main/res/drawable-nodpi/widget_night_scene.png').is_file()
assert '@+id/widget_scene' in widget_ids
assert 'WidgetThemeReceiver' in manifest
print('Assets checked: unique IDs, UI and SVG references, local files, five pages with integrated home chat, and Android XML.')

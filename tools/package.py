from pathlib import Path
import re
import base64
import zipfile
import shutil
import hashlib

root = Path(__file__).resolve().parents[1]
assets = root / 'app/src/main/assets'
output = root / 'artifacts'
output.mkdir(exist_ok=True)
html = (assets / 'index.html').read_text()
html = html.replace('src="app-logo.png"', 'src="data:image/png;base64,' + base64.b64encode((assets / 'app-logo.png').read_bytes()).decode() + '"')
html = html.replace('<link rel="stylesheet" href="style.css">', '<style>' + (assets / 'style.css').read_text() + '</style>')
for name in ['model.js', 'local-lines.js', 'action-model.js', 'note-tags.js', 'app.js', 'chat-time.js', 'ai.js', 'news.js', 'cloud.js', 'web-search.js', 'notifications.js', 'auto-watch.js', 'ambient.js', 'notes.js']:
    # Escape any HTML script terminator if one is added to future source text.
    source = (assets / name).read_text().replace('</script', '<\\/script')
    html = html.replace(f'<script src="{name}"></script>', '<script>' + source + '</script>')
preview = output / '安魂曲-交互样本.html'
preview.write_text(html)
apk = root / 'app/build/outputs/apk/debug/app-debug.apk'
delivery_apk = output / '安魂曲-安卓桌宠样本.apk'
if apk.is_file():
    shutil.copy2(apk, delivery_apk)
    digest = hashlib.sha256(delivery_apk.read_bytes()).hexdigest()
    (output / 'SHA256SUMS.txt').write_text(digest + '  ' + delivery_apk.name + '\n')
zip_path = output / '安魂曲-安卓桌宠样本.zip'
with zipfile.ZipFile(zip_path, 'w', zipfile.ZIP_DEFLATED) as package:
    for path in sorted(root.rglob('*')):
        relative = path.relative_to(root)
        if not path.is_file() or relative.parts[0] in ['artifacts', '.gradle', '.git'] or 'build' in relative.parts or path.name == 'local.properties' or path.suffix in ['.keystore', '.jks']:
            continue
        package.write(path, 'requiem-pet/' + relative.as_posix())
    package.write(preview, preview.name)
    if apk.is_file():
        package.write(delivery_apk, delivery_apk.name)
print(f'Created standalone preview: {preview} ({preview.stat().st_size} bytes)')
print(f'Created Android source archive: {zip_path} ({zip_path.stat().st_size} bytes)')

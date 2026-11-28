"""Package a verified build as an arm64-only APK, keeping the original signer."""
from pathlib import Path
import hashlib,json,os,re,shutil,subprocess,tempfile,zipfile
root=Path(__file__).resolve().parents[1];artifacts=root/'artifacts'
version=re.search(r"versionName '([^']+)'",(root/'app/build.gradle').read_text()).group(1).split('-')[0]
report=json.loads((artifacts/f'v{version}-verification.json').read_text())
original=root/'app/build/outputs/apk/debug/app-debug.apk'
assert hashlib.sha256(original.read_bytes()).hexdigest()==report['apkSHA256']
cert='4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532'
output=artifacts/f'pet-{version}-arm64.apk';universal=artifacts/f'pet-{version}.apk'
bin=Path('/workspace/tooling/android-sdk/build-tools/35.0.0');env={**os.environ,'JAVA_HOME':'/workspace/tooling/jdk17'}
with zipfile.ZipFile(original) as archive:
 architectures={name.split('/')[1] for name in archive.namelist() if name.startswith('lib/') and name.endswith('.so')}
if architectures=={'arm64-v8a'}:
 shutil.copy2(original,output)
else:
 shutil.copy2(original,universal)
 with tempfile.TemporaryDirectory(prefix='pet-arm64-') as temporary:
  temporary=Path(temporary);unsigned=temporary/'unsigned.apk';aligned=temporary/'aligned.apk'
  with zipfile.ZipFile(original) as before,zipfile.ZipFile(unsigned,'w') as after:
   for info in before.infolist():
    if info.filename.startswith('lib/') and not info.filename.startswith('lib/arm64-v8a/'):continue
    if info.filename.startswith('META-INF/') and (info.filename.endswith(('.SF','.RSA','.DSA','.EC')) or info.filename=='META-INF/MANIFEST.MF'):continue
    after.writestr(info,before.read(info.filename))
  subprocess.run([str(bin/'zipalign'),'-f','-P','16','4',str(unsigned),str(aligned)],check=True,capture_output=True)
  subprocess.run([str(bin/'apksigner'),'sign','--v3-signing-enabled','false','--v4-signing-enabled','false','--ks','/workspace/tooling/android-user/debug.keystore','--ks-key-alias','androiddebugkey','--ks-pass','pass:android','--key-pass','pass:android','--out',str(output),str(aligned)],check=True,capture_output=True,env=env)
signed=subprocess.check_output([str(bin/'apksigner'),'verify','--verbose','--print-certs',str(output)],env=env,text=True);assert cert in signed
badging=subprocess.check_output([str(bin/'aapt'),'dump','badging',str(output)],text=True);assert "name='com.requiem.pet'" in badging and "native-code: 'arm64-v8a'" in badging
with zipfile.ZipFile(original) as before,zipfile.ZipFile(output) as after:
 for name in before.namelist():
  if name.startswith(('assets/','res/')) or name.endswith('.dex') or name=='AndroidManifest.xml' or name.startswith('lib/arm64-v8a/'):assert before.read(name)==after.read(name),name
variant={'version':version,'baseSHA256':report['apkSHA256'],'sha256':hashlib.sha256(output.read_bytes()).hexdigest(),'certificateSHA256':cert,'sameSourceAssetsAndDex':True,'architecture':'arm64-v8a','realDeviceTested':False}
(artifacts/f'v{version}-arm64-verification.json').write_text(json.dumps(variant,indent=2))
print(json.dumps({'arm64':str(output),'arm64MiB':round(output.stat().st_size/1048576,1),'universalMiB':round(universal.stat().st_size/1048576,1) if architectures!={'arm64-v8a'} else None,'sameSigner':True}))

"""Verify a tested APK without creating or uploading source archives.

Usage: python tools/verify_apk.py artifacts/feature-tests.log ...
Then: python tools/package_arm64.py
"""
from pathlib import Path
import hashlib,json,os,re,subprocess,sys,zipfile
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1];artifacts=root/'artifacts'
config=(root/'app/build.gradle').read_text();version=re.search(r"versionName '([^']+)'",config)[1];code=int(re.search(r'versionCode (\d+)',config)[1]);short=version.split('-')[0]
assert 'BUILD SUCCESSFUL' in (artifacts/'android-build.log').read_text()
results=[ET.parse(p).getroot() for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
counts={k:sum(int(r.get(k,0)) for r in results) for k in ['tests','failures','errors','skipped']}
assert counts['tests'] and counts['failures']==counts['errors']==0
issues=ET.parse(root/'app/build/reports/lint-results-debug.xml').getroot();assert not [i for i in issues if i.get('severity') in ['Error','Fatal']]
logs=[]
for arg in sys.argv[1:]:
 p=root/arg;s=p.read_text();assert 'PASS:' in s and 'Traceback' not in s,arg;logs.append(arg)
apk=root/'app/build/outputs/apk/debug/app-debug.apk'
with zipfile.ZipFile(apk) as z:
 for p in (root/'app/src/main/assets').rglob('*'):
  if p.is_file():assert z.read('assets/'+p.relative_to(root/'app/src/main/assets').as_posix())==p.read_bytes(),str(p)
bin=Path('/workspace/tooling/android-sdk/build-tools/35.0.0');env={**os.environ,'JAVA_HOME':'/workspace/tooling/jdk17'}
signature=subprocess.check_output([str(bin/'apksigner'),'verify','--verbose','--print-certs',str(apk)],text=True,env=env)
certificate='4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532';assert certificate in signature
badging=subprocess.check_output([str(bin/'aapt'),'dump','badging',str(apk)],text=True)
assert "name='com.requiem.pet'" in badging and f"versionCode='{code}'" in badging and f"versionName='{version}'" in badging
report={'version':version,'versionCode':code,'package':'com.requiem.pet','junit':counts,'apkSHA256':hashlib.sha256(apk.read_bytes()).hexdigest(),'certificateSHA256':certificate,'sameUpgradeCertificate':True,'assetsMatchSource':True,'browserChecks':logs,'realDeviceTested':False}
(artifacts/f'v{short}-verification.json').write_text(json.dumps(report,indent=2));print(json.dumps(report,ensure_ascii=False))

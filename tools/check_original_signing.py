"""Check the project's existing upgrade certificate without creating a key."""
from pathlib import Path
import json,os,shutil,subprocess,sys
ROOT=Path(__file__).resolve().parents[1]
EXPECTED='4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532'
store=ROOT/'signing/debug.keystore'
if not store.is_file():raise SystemExit('Missing signing/debug.keystore. Restore the original key; do not generate another.')
java_home=os.environ.get('JAVA_HOME','')
keytool=Path(java_home)/'bin'/('keytool.exe' if os.name=='nt' else 'keytool') if java_home else shutil.which('keytool')
if not keytool or not Path(keytool).is_file():raise SystemExit('Set JAVA_HOME to JDK 17 or put keytool on PATH.')
result=subprocess.run([str(keytool),'-J-Duser.language=en','-J-Duser.country=US','-list','-v','-keystore',str(store),'-storepass','android','-alias','androiddebugkey'],capture_output=True,text=True)
if result.returncode:raise SystemExit('Cannot read the original keystore. Check the file and JDK; no key was generated.')
match=next((line.split('SHA256:',1)[1].strip().replace(':','').lower() for line in result.stdout.splitlines() if 'SHA256:' in line),'')
if match!=EXPECTED:raise SystemExit('Certificate mismatch. Refusing to use this signing key.')
print(json.dumps({'originalCertificateVerified':True,'certificateSHA256':match},ensure_ascii=False))

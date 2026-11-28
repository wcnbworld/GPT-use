"""Create a compact, verified source handoff with the original public certificate; private keys are excluded unless explicitly requested."""
from pathlib import Path
from datetime import datetime
from zoneinfo import ZoneInfo
import argparse,hashlib,json,re,stat,zipfile,subprocess,sys

ROOT=Path(__file__).resolve().parents[1]
CERT='4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532'
DIRECTORIES={'app','tests','tools','docs','data','vendor','gradle','build-support','signing','verification'}
EXCLUDED={'.git','.gradle','build','.idea','__pycache__','.pytest_cache','.cxx','.kotlin','node_modules'}
ROOT_FILES={'.gitignore','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','LICENSE','NOTICE'}

def digest(path):
    value=hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda:stream.read(1024*1024),b''):value.update(block)
    return value.hexdigest()

def main():
    config=(ROOT/'app/build.gradle').read_text()
    full=re.search(r"versionName '([^']+)'",config).group(1);version=full.split('-')[0]
    code=int(re.search(r'versionCode (\d+)',config).group(1))
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output',type=Path,default=ROOT/'artifacts'/f'桌宠软件-v{version}-源码与接续资料.zip')
    parser.add_argument('--include-signing-key',action='store_true',help='Include only the original signing/debug.keystore for an explicitly authorized backup.')
    args=parser.parse_args()
    if args.include_signing_key and args.output==parser.get_default('output'):
        args.output=ROOT/'artifacts'/f'桌宠软件-v{version}-源码与接续资料-含原签名.zip'
    subprocess.run([sys.executable,str(ROOT/"tools/check_original_signing.py")],check=True)
    output=args.output.resolve();output.parent.mkdir(parents=True,exist_ok=True)
    payload={}
    for path in sorted(ROOT.rglob('*')):
        rel=path.relative_to(ROOT)
        if any(part in EXCLUDED for part in rel.parts) or rel.parts[0]=='artifacts':continue
        allowed=rel.parts[0] in DIRECTORIES or (len(rel.parts)==1 and (path.name in ROOT_FILES or path.suffix=='.md'))
        if not allowed or not path.is_file():continue
        if path.is_symlink():raise RuntimeError(f'Symlink not packaged: {rel}')
        if path.name=='local.properties' or path.suffix in {'.pyc','.pyo','.apk','.aab','.rqbackup'}:continue
        if path.suffix in {'.keystore','.jks','.p12','.pfx'} and not (args.include_signing_key and rel.as_posix()=='signing/debug.keystore'):continue
        payload[rel.as_posix()]=path
    for name in [f'v{version}-verification.json',f'v{version}-arm64-verification.json','android-build.log','story-review-final-build.log','role-story-ui.log','source-handoff-signing.log','source-handoff-extracted-check.log','source-handoff-extracted-check.json']:
        path=ROOT/'artifacts'/name
        if path.is_file():payload['verification/'+name]=path
    lint=ROOT/'app/build/reports/lint-results-debug.xml'
    if lint.is_file():payload['verification/lint-results-debug.xml']=lint
    for name in ['StoryBookTest','MemoryReviewTest','PersonaBookTest']:
        path=ROOT/'app/build/test-results/testDebugUnitTest'/f'TEST-com.requiem.pet.{name}.xml'
        if path.is_file():payload['verification/unit-results/'+path.name]=path
    required=['README.md','README-HISTORY.md','app/build.gradle','app/libs/sherpa-onnx-static-2.0.1.aar','signing/original-signing.cer','gradle/wrapper/gradle-wrapper.jar',f'docs/APP-OVERVIEW-v{version}.md',f'docs/DEVELOPMENT-HANDOFF-v{version}.md']
    if args.include_signing_key:required.append('signing/debug.keystore')
    for name in required:
        if name not in payload:raise RuntimeError(f'Required source missing: {name}')
    manifest={'format':1,'createdAt':datetime.now(ZoneInfo('Asia/Singapore')).isoformat(timespec='seconds'),'package':'com.requiem.pet','version':version,'versionName':full,'versionCode':code,'originalCertificateSHA256':CERT,'bundledToolchain':False,'bundledPhoneData':False,'includedOriginalSigningKey':args.include_signing_key,'signingKeyInclusion':'explicit user-authorized version backup' if args.include_signing_key else 'excluded','excluded':([] if args.include_signing_key else ['private signing keys'])+['old APKs','build outputs/caches','local.properties','phone runtime data','JDK/Android SDK/Gradle caches'],'verificationNote':'Included release logs are existing records, not a new full test run. Source organization separately verifies signing and archive integrity.','entries':[]}
    for name,path in sorted(payload.items()):manifest['entries'].append({'path':'requiem-pet/'+name,'bytes':path.stat().st_size,'sha256':digest(path)})
    encoded=json.dumps(manifest,ensure_ascii=False,indent=2).encode('utf-8')
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED,compresslevel=6,allowZip64=True) as archive:
        for name,path in sorted(payload.items()):archive.write(path,'requiem-pet/'+name)
        info=zipfile.ZipInfo('requiem-pet/SOURCE-MANIFEST.json');info.compress_type=zipfile.ZIP_DEFLATED;info.external_attr=(stat.S_IFREG|0o600)<<16;archive.writestr(info,encoded)
    with zipfile.ZipFile(output) as archive:
        if archive.testzip() is not None:raise RuntimeError('ZIP CRC check failed')
        names=archive.namelist();assert len(names)==len(set(names))==len(payload)+1
        for entry in manifest['entries']:
            value=hashlib.sha256();size=0
            with archive.open(entry['path']) as stream:
                for block in iter(lambda:stream.read(1024*1024),b''):value.update(block);size+=len(block)
            if value.hexdigest()!=entry['sha256'] or size!=entry['bytes']:raise RuntimeError('Archive content mismatch: '+entry['path'])
    report={'file':str(output),'version':version,'versionCode':code,'files':len(payload)+1,'sizeMiB':round(output.stat().st_size/1048576,2),'sourceMiB':round(sum(e['bytes'] for e in manifest['entries'])/1048576,2),'sha256':digest(output),'manifestSHA256':hashlib.sha256(encoded).hexdigest(),'crcVerified':True,'allFileHashesVerified':True,'containsOriginalKeystore':args.include_signing_key,'containsOriginalPublicCertificate':True,'realDeviceTested':False}
    (output.parent/f'v{version}-source-handoff{"-with-signing" if args.include_signing_key else ""}-verification.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
    print(json.dumps(report,ensure_ascii=False))

if __name__=='__main__':main()

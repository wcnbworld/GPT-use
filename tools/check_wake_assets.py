"""Verify bundled offline engine/model inputs and JNI ABI inventory, never load private audio."""
from pathlib import Path
import hashlib,json,zipfile
root=Path(__file__).resolve().parents[1]
manifest=json.loads((root/'vendor/wake/SOURCES.json').read_text())
for name,digest in manifest['sha256'].items():assert hashlib.sha256((root/name).read_bytes()).hexdigest()==digest,name
assets=root/'app/src/main/assets/wake-model'
vocabulary={line.rsplit(' ',1)[0] for line in (assets/'tokens.txt').read_text().splitlines()}
lexicon={line.split(' ',1)[0]:line.split(' ',1)[1] for line in (assets/'en.phone').read_text().splitlines() if ' ' in line}
assert all(word in lexicon and set(lexicon[word].split())<=vocabulary for word in ['HELLO','PET','ONE','TWO','THREE'])
parts=(assets/'keywords.txt').read_text().strip().split('@')
assert parts[1]=='你好桌宠' and set(parts[0].split())<=vocabulary
with zipfile.ZipFile(root/'app/libs/sherpa-onnx-static-2.0.1.aar') as aar:
 for abi,machine in [('arm64-v8a',183),('armeabi-v7a',40),('x86',3),('x86_64',62)]:
  binary=aar.read('jni/'+abi+'/libsherpa-onnx-jni.so');assert binary[:4]==b'\x7fELF' and int.from_bytes(binary[18:20],'little')==machine,abi
print('PASS: official AAR and bundled model/license hashes, bilingual vocabulary / lexicon, default Chinese token grammar and all four JNI architectures verified.')

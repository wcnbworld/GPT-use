"""Real offline Linux-engine smoke using bundled weights and public upstream speech fixtures.
Not an Android microphone, wake-phrase accuracy or MIUI background-launch test.
Run with the matching sherpa-onnx Python engine on PYTHONPATH/LD_LIBRARY_PATH.
"""
from pathlib import Path
import sys,tarfile,tempfile,wave,os
import numpy as np
import sherpa_onnx
root=Path(__file__).resolve().parents[1];assets=root/'app/src/main/assets/wake-model'
archive=Path('/workspace/tooling/wake-downloads/model-zh-en.tar.bz2')
tuning={"careful":(1.2,0.35,2),"balanced":(1.6,0.25,1),"sensitive":(2.0,0.18,1)}[os.environ.get("WAKE_SENSITIVITY","balanced")]
def kws(keywords):
 return sherpa_onnx.KeywordSpotter(tokens=str(assets/'tokens.txt'),encoder=str(assets/'encoder.int8.onnx'),decoder=str(assets/'decoder.onnx'),joiner=str(assets/'joiner.int8.onnx'),keywords_file=str(keywords),num_threads=1,sample_rate=16000,keywords_score=tuning[0],keywords_threshold=tuning[1],num_trailing_blanks=tuning[2])
def run(engine,samples):
 stream=engine.create_stream();heard=[]
 for chunk in np.array_split(np.concatenate([samples,np.zeros(16000,dtype=np.float32)]),max(1,(len(samples)+16000)//1600)):
  stream.accept_waveform(16000,chunk)
  while engine.is_ready(stream):
   engine.decode_stream(stream);word=engine.get_result(stream)
   if word:heard.append(word);engine.reset_stream(stream)
 return heard
with tempfile.TemporaryDirectory(prefix='pet-wake-public-') as folder:
 folder=Path(folder)
 with tarfile.open(archive) as tar:
  members=tar.getmembers();keys=next(m for m in members if m.name.endswith('/test_wavs/keywords.txt'))
  key_file=folder/'keywords.txt';key_file.write_bytes(tar.extractfile(keys).read())
  engine=kws(key_file);detected=[]
  for member in members:
   if not member.name.endswith('.wav'):continue
   sound=folder/Path(member.name).name;sound.write_bytes(tar.extractfile(member).read())
   with wave.open(str(sound)) as reader:
    assert reader.getframerate()==16000 and reader.getsampwidth()==2 and reader.getnchannels()==1
    samples=np.frombuffer(reader.readframes(reader.getnframes()),dtype='<i2').astype(np.float32)/32768
   detected+=run(engine,samples)
  assert 'LIGHT_UP' in detected and 'LOVELY_CHILD' in detected and any(any('\u4e00'<=c<='\u9fff' for c in w) for w in detected), detected
  assert detected, 'Bundled int8 model did not recognize any upstream keyword fixture'
  word=detected[0];lines=key_file.read_text().splitlines();single=next(line for line in lines if '@'+word in line)
  key_file.write_text(single+'\n');single_engine=kws(key_file)
  all_detected=[]
  for sound in folder.glob('*.wav'):
   with wave.open(str(sound)) as reader:samples=np.frombuffer(reader.readframes(reader.getnframes()),dtype='<i2').astype(np.float32)/32768
   all_detected+=run(single_engine,samples)
  assert word in all_detected and set(all_detected)=={word}, 'Configured single-word graph leaked other keywords'
  engine=kws(assets/'keywords.txt');assert run(engine,np.zeros(32000,dtype=np.float32))==[], 'Silence incorrectly woke the model'
  print('PASS: bundled 3M int8 Chinese/English model loaded with CPU/1 thread, recognized official public audio fixtures, obeyed a single configured keyword, and stayed silent on synthetic silence. Android microphone and actual user wake-phrase accuracy remain untested.')

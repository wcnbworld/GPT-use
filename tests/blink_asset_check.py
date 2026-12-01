"""The supplied sheet changes only the eye rectangle; there must be no body/pose jump."""
from pathlib import Path
from PIL import Image
import numpy as np, hashlib
p=Path(__file__).resolve().parents[1]/'app/src/main/assets/live-pet/blink-sheet.png'
sheet=np.asarray(Image.open(p).convert('RGBA'))
assert sheet.shape==(1728,2304,4)
base=sheet[:432,:384]
blue=lambda image: int(((image[:,:,2].astype(int)>image[:,:,0].astype(int)+24)&(image[:,:,2]>95)&(image[:,:,3]>180)).sum())
for cell in range(24):
 frame=sheet[(cell//6)*432:(cell//6+1)*432,(cell%6)*384:(cell%6+1)*384]
 changed=np.any(frame!=base,axis=2)
 if cell in range(9,15):
  y,x=np.where(changed);assert len(x)>0
  assert x.min()>=145 and x.max()<238 and y.min()>=98 and y.max()<131
 else: assert not changed.any()
closed=sheet[432:864,5*384:6*384][98:131,145:238]
assert blue(closed)<blue(base[98:131,145:238])*.25
print('PASS: 6x4 original blink sheet; six eye-only phases, stable canvas/body, closed-eye blue iris reduction. SHA256='+hashlib.sha256(p.read_bytes()).hexdigest())

#!/usr/bin/env python3
# Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
"""Sample the opaque UIKit grid interiors from an sRGB-tagged reference capture.
Usage: import_color_grid.py CAPTURE.png OUTPUT.txt
The reference is a 1206 x 2622 phone capture, with a 12 x 10 grid.
"""
import sys,hashlib
from pathlib import Path
from PIL import Image
source=Path(sys.argv[1]); image=Image.open(source)
assert image.size==(1206,2622)
assert 'srgb' in image.info and 'icc_profile' not in image.info, 'Supply the original sRGB capture, not an untagged conversion'
rows=[]
for row in range(10):
 values=[]
 for col in range(12):
  x=round(70+(col+.5)*(1071/12));y=round(1322+(row+.5)*(888/10))
  colors={image.getpixel((x+dx,y+dy))[:3] for dx in range(-2,3) for dy in range(-2,3)}
  assert len(colors)==1,(row,col,'Not an opaque flat swatch')
  values.append(''.join(f'{c:02X}' for c in colors.pop()))
 rows.append(' '.join(values))
Path(sys.argv[2]).write_text('# UIKit color grid; opaque interior samples from an sRGB reference capture.\n# Reference SHA256: '+hashlib.sha256(source.read_bytes()).hexdigest()+'\n'+'\n'.join(rows)+'\n')

# アイコンを作り直す：python assets/make_icons.py（Pillow・numpy が要る）
# 108dp の絵の真ん中 62dp に icon-1024.png を置く（丸く切られても葉の先が欠けない大きさ）。外側は端の色をのばす
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
here = os.path.dirname(os.path.abspath(__file__))
res = os.path.join(here, '..', 'android', 'app', 'src', 'main', 'res')
src = Image.open(os.path.join(here, 'icon-1024.png')).convert('RGB')
pad = round(1024 * (108 / 62 - 1) / 2)
wide = Image.fromarray(np.pad(np.asarray(src), ((pad, pad), (pad, pad), (0, 0)), mode='edge'))
soft = wide.filter(ImageFilter.GaussianBlur(24))
mask = Image.new('L', wide.size, 0)
ImageDraw.Draw(mask).rectangle([pad + 30, pad + 30, pad + 993, pad + 993], fill=255)
full = Image.composite(wide, soft, mask.filter(ImageFilter.GaussianBlur(10)))
n = full.width; c = round(n * 18 / 108)
seen = full.crop((c, c, n - c, n - c))   # 見える 72dp
def shape(im, size, r):
    big = Image.new('L', (size * 4, size * 4), 0)
    ImageDraw.Draw(big).rounded_rectangle([0, 0, size * 4 - 1, size * 4 - 1], radius=int(size * 4 * r), fill=255)
    out = im.resize((size, size), Image.LANCZOS).convert('RGBA'); out.putalpha(big.resize((size, size), Image.LANCZOS)); return out
for name, k in dict(mdpi=1, hdpi=1.5, xhdpi=2, xxhdpi=3, xxxhdpi=4).items():
    d = os.path.join(res, 'mipmap-' + name)
    full.resize((round(108 * k),) * 2, Image.LANCZOS).save(os.path.join(d, 'ic_launcher_foreground.png'), optimize=True)
    shape(seen, round(48 * k), .2).save(os.path.join(d, 'ic_launcher.png'), optimize=True)
    shape(seen, round(48 * k), .5).save(os.path.join(d, 'ic_launcher_round.png'), optimize=True)
src.resize((512, 512), Image.LANCZOS).save(os.path.join(here, 'play-icon-512.png'), optimize=True)   # ストアに出す絵

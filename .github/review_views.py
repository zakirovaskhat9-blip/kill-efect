"""Assemble the front and side captures from the real client for CI review."""
import base64
import io
from pathlib import Path
from PIL import Image, ImageDraw

images = sorted(Path('.').rglob('killeffect-view-*.png'))
assert images, "Missing review frames"
sheet = Image.new('RGB', (640, 200 * ((len(images) + 1) // 2)))
draw = ImageDraw.Draw(sheet)
for i, path in enumerate(images):
    im = Image.open(path).convert('RGB')
    w,h = im.size
    im = im.crop((w*.19,h*.09,w*.81,h*.91))
    im.thumbnail((320,178))
    x,y = i % 2 * 320,i // 2 * 200
    sheet.paste(im,(x+(320-im.width)//2,y))
    draw.text((x+6,y+179),path.stem.removeprefix('killeffect-view-'), fill='white')
out = io.BytesIO()
sheet.save(out, 'JPEG', quality=74)
encoded = base64.b64encode(out.getvalue()).decode()
for i in range(0,len(encoded),2400):
    print('REVIEW_FRAME '+encoded[i:i+2400])

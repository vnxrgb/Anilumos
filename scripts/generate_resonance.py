"""Render the approved AniLumos Resonance animation from the exact logo geometry.
Run: python scripts/generate_resonance.py (requires Pillow).
The committed GIF is served from an immutable public GitHub revision for Discord.
"""
from pathlib import Path
from PIL import Image, ImageDraw
import math

SIZE = 256
SCALE = 4
FRAMES = 56
DURATION = 50
OUT = Path("docs/assets/anilumos-resonance.gif")

def frame(i):
    n = SIZE * SCALE
    f = n / 100
    t = i / FRAMES
    u = min(1, t / .7)
    r = 8 + 62 * u
    a = .35 * (1-u)
    dot = 6.5 + 2.5*t/.12 if t < .12 else 9-2.5*(t-.12)/.18 if t < .3 else 6.5
    bg = (109, 61, 242, 255)
    im = Image.new("RGBA", (n,n), bg)
    d = ImageDraw.Draw(im)
    color = tuple(round(v+(255-v)*a) for v in bg[:3])+(255,)
    d.ellipse(((50-r)*f,(64-r)*f,(50+r)*f,(64+r)*f),outline=color,width=round(3*f))
    points = [(28*f,74*f),(50*f,26*f),(72*f,74*f)]
    d.line(points,fill="white",width=round(12*f),joint="curve")
    for x,y in points:
        d.ellipse((x-6*f,y-6*f,x+6*f,y+6*f), fill="white")
    d.ellipse(((50-dot)*f,(64-dot)*f,(50+dot)*f,(64+dot)*f), fill="#FFD23F")
    mask = Image.new("L",(n,n))
    ImageDraw.Draw(mask).rounded_rectangle((0,0,n-1,n-1),radius=22*f,fill=255)
    im.putalpha(mask)
    return im.resize((SIZE,SIZE),Image.Resampling.LANCZOS)

if __name__ == "__main__":
    frames = [frame(i) for i in range(FRAMES)]
    OUT.parent.mkdir(parents=True,exist_ok=True)
    frames[0].save(OUT,save_all=True,append_images=frames[1:],duration=DURATION,loop=0,disposal=2,optimize=False)

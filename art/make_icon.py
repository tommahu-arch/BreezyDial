#!/usr/bin/env python3
"""Draws the Breezy Dial icon: a sun that is also a clock face, with a cloud in front, in the Dematerialis palette on
the frame of Kilonova's icon (1024 px, rounded square 28..996, 14 px outline). Own drawing. Writes art/icon_app.png
and the launcher PNGs. Run from the repository root."""
import math
import os
from PIL import Image, ImageDraw

S = 4
OUTLINE, BG = "#081218", "#424f52"
GOLD, PALE, CLOUD = "#dfc187", "#d6ecc4", "#e9f1f2"
LW = 12

def canvas():
    img = Image.new("RGBA", (1024 * S, 1024 * S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for inset, r, c in ((28, 157, OUTLINE), (42, 143, BG)):
        d.rounded_rectangle([inset * S, inset * S, (1024 - inset) * S, (1024 - inset) * S], radius=r * S, fill=c)
    return img, d

def circle(d, x, y, r, fill):
    d.ellipse([(x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S], fill=fill)

def disc(d, x, y, r, fill):
    circle(d, x, y, r + LW, OUTLINE)
    circle(d, x, y, r, fill)

def polar(deg, r, c=(512, 512)):
    """Clock angle: 0 = twelve o'clock, clockwise."""
    a = math.radians(deg - 90)
    return c[0] + r * math.cos(a), c[1] + r * math.sin(a)

def line(d, pts, width, fill):
    d.line([(x * S, y * S) for x, y in pts], fill=fill, width=int(width * S), joint="curve")
    for x, y in pts:
        circle(d, x, y, width / 2, fill)

def hand(d, deg, length, width, fill, c=(512, 512)):
    line(d, [c, polar(deg, length, c)], width + 2 * LW, OUTLINE)
    line(d, [c, polar(deg, length, c)], width, fill)

def hands(d, fill, hour=(305, 150), minute=(60, 215), c=(512, 512)):
    hand(d, *hour, 52, fill, c)
    hand(d, *minute, 40, fill, c)
    disc(d, *c, 42, fill)
    circle(d, *c, 16, OUTLINE)

def cloud(d, x, y, k, fill):
    parts = [(-105, 20, 85), (10, -35, 125), (125, 25, 80)]
    for grow, colour in ((LW, OUTLINE), (0, fill)):
        for dx, dy, r in parts:
            circle(d, x + dx * k, y + dy * k, r * k + grow, colour)
        d.rounded_rectangle([(x - 105 * k - grow) * S, (y + 20 * k - grow) * S, (x + 125 * k + grow) * S,
                             (y + 105 * k + grow) * S], radius=int((10 + grow) * S), fill=colour)

img, d = canvas()
for i in (0, 1, 2, 3, 4, 7, 8, 9, 10, 11):  # the other two rays are behind the cloud
    hand(d, i * 30, 372, 40, GOLD, (512, 480))
disc(d, 512, 480, 270, BG)
disc(d, 512, 480, 238, GOLD)
hands(d, PALE, hour=(305, 125), minute=(60, 180), c=(512, 480))
cloud(d, 636, 746, 1.15, CLOUD)

img.resize((1024, 1024), Image.LANCZOS).save("art/icon_app.png")
for density, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
    os.makedirs(f"app/src/main/res/mipmap-{density}", exist_ok=True)
    img.resize((px, px), Image.LANCZOS).save(f"app/src/main/res/mipmap-{density}/ic_launcher.png")

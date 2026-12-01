#!/usr/bin/env python3
"""Effective opacity from captures over black and white backdrops: a = 1 - (white - black) / 255.
Usage: tools/alpha.py black.png white.png alpha-out.png   (regions assume a 1400x1000 window)"""
import sys
from PIL import Image, ImageChops, ImageStat

black = Image.open(sys.argv[1]).convert('L')
white = Image.open(sys.argv[2]).convert('L')
alpha = ImageChops.invert(ImageChops.subtract(white, black))
alpha.save(sys.argv[3])
REGIONS = {
    'header (title bar)': (700, 4, 900, 28),
    'left stripe': (2, 300, 28, 700),
    'project tree empty': (60, 400, 230, 800),
    'editor empty': (300, 650, 900, 900),
    'editor gutter': (270, 650, 300, 900),
    'status bar': (300, 978, 900, 996),
    'tab strip': (500, 36, 1300, 46),
}
for name, box in REGIONS.items():
    print(f"{name:22s} opacity={ImageStat.Stat(alpha.crop(box)).mean[0] / 255:.2f}")

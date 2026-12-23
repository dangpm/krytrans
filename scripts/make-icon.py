#!/usr/bin/env python3
"""Vẽ icon KryTrans: nền navy chuyển nhẹ, hạt noise mịn, nét tròn màu ngà. Cần numpy, Pillow.
Dùng: make-icon.py <thư mục ra>"""
import sys
import numpy as np
from PIL import Image, ImageDraw

# Họ hàng với logo ~dang.pm: navy, ngà, một chấm xanh nhạt. Gradient chỉ đổi sắc độ navy.
NAVY, IVORY, SKY = (23, 43, 69), (244, 242, 237), (157, 180, 203)
BLOBS = [(0.15, 0.0, 0.7, (40, 66, 98)), (0.95, 0.1, 0.5, (29, 51, 80)), (0.4, 1.0, 0.8, (17, 32, 53)), (1.0, 1.0, 0.5, (19, 36, 59))]

def mesh(w, h, grain=0.028, seed=7, blobs=BLOBS):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    x = x / w; y = y / h
    wx = x + 0.055 * np.sin(6.0 * y + 1.0) + 0.02 * np.sin(13 * x + 4 * y); wy = y + 0.055 * np.sin(5.0 * x + 2.0)
    num = np.zeros((h, w, 3), np.float32); den = np.zeros((h, w, 1), np.float32)
    for bx, by, r, c in blobs:
        k = np.exp(-(((wx - bx) ** 2 + (wy - by) ** 2) / (2 * (r * 0.52) ** 2)))[..., None]
        lin = (np.array(c, np.float32) / 255) ** 2.2   # trộn trong không gian tuyến tính để chỗ giao màu không bị xỉn
        num += k * lin; den += k
    rgb = (num / (den + 1e-6)) ** (1 / 2.2)
    n = np.random.default_rng(seed).normal(0, 1, (h, w, 1)).astype(np.float32)
    lum = rgb.mean(-1, keepdims=True)
    return np.clip(rgb + n * grain * (0.55 + 0.45 * (1 - lum)), 0, 1)

def bez(p, n=160):
    t = np.linspace(0, 1, n)[:, None]; p = np.array(p, float)
    return (1-t)**3*p[0] + 3*(1-t)**2*t*p[1] + 3*(1-t)*t*t*p[2] + t**3*p[3]

def mark(size):
    """Trả về hai mặt nạ: nét ngà và phần xanh nhạt."""
    N = size * 4; u = N / 1024; out = []
    def layer(strokes, dots=()):
        im = Image.new("L", (N, N), 0); d = ImageDraw.Draw(im)
        for pts, w in strokes:
            r = w * u / 2; q = [(x * u, y * u) for x, y in pts]
            d.line(q, fill=255, width=int(w * u), joint="curve")
            for x, y in q: d.ellipse((x - r, y - r, x + r, y + r), fill=255)
        for x, y, r in dots: d.ellipse(((x - r) * u, (y - r) * u, (x + r) * u, (y + r) * u), fill=255)
        out.append(im.resize((size, size), Image.LANCZOS))
    W = 74
    # K: thân đứng, tay lượn như dấu ngã trong logo ~dang.pm, chấm xanh ở chân
    layer([([(372, 316), (372, 708)], W), (bez([(676, 318), (640, 470), (520, 420), (456, 520)]), W), (bez([(456, 520), (500, 552), (534, 588), (562, 634)]), W)]); layer([], [(680, 692, 50)])
    return out

def icon(size=1024):
    y, x = np.mgrid[0:size * 2, 0:size * 2] / (size * 2) * 1024
    q = np.abs((x - 512) / 412) ** 5 + np.abs((y - 512) / 412) ** 5
    mask = Image.fromarray(((q <= 1) * 255).astype(np.uint8)).resize((size, size), Image.LANCZOS)
    b = int(size * 824 / 1024); o = (size - b) // 2
    base = Image.new("RGB", (size, size)); base.paste(Image.fromarray((mesh(b, b) * 255).astype(np.uint8)), (o, o))
    m, s = mark(size)
    base.paste(SKY, (0, 0), s); base.paste(IVORY, (0, 0), m)
    base.putalpha(mask); return base

if __name__ == "__main__":
    out = sys.argv[1]
    big = icon()
    for n in (1024, 512, 256, 128, 64, 32, 16): (big if n == 1024 else big.resize((n, n), Image.LANCZOS)).save(f"{out}/{n}.png")

"""
Draws the Nextbot Chase icon as 128x128 pixel art: a big "NB" ligature (the N's right stem is the B's stem),
a small "ext" tucked under the N's diagonal and a small "ot" after the B (together: "NextBot"), and CHASE below.

Usage: python make_icon.py <output folder> [font] [nb|words]  (writes icon[_words]_128.png and _512.png)
Letters are drawn from a bold Windows font at 8x size, then reduced to whole pixels, so they stay crisp.
"""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

N = 128          # icon size in pixels
UP = 8           # letters are drawn this many times bigger, then reduced to pixels
FONTS = {
    'bahnschrift': ('C:/Windows/Fonts/bahnschrift.ttf', 'Bold'),
    'arialblack': ('C:/Windows/Fonts/ariblk.ttf', None),
    'segoeblack': ('C:/Windows/Fonts/seguibl.ttf', None),
    'impact': ('C:/Windows/Fonts/impact.ttf', None),
}


def font(name, px):
    path, variation = FONTS[name]
    f = ImageFont.truetype(path, px)
    if variation:
        f.set_variation_by_name(variation)
    return f


def text_mask(name, text, cap_px):
    """Pixel mask (at icon scale) of text whose capital letters are cap_px pixels tall, cropped to the ink,
    plus the baseline offset (rows from the top of the crop to the baseline)."""
    size = cap_px * UP * 1.45
    for _ in range(3):  # adjust the font size until capitals are exactly cap_px tall
        f = font(name, int(size))
        box = f.getbbox('H', anchor='ls')
        size *= cap_px * UP / (box[3] - box[1])
    f = font(name, int(size))
    left, top, right, bottom = f.getbbox(text, anchor='ls')
    pad = UP * 2
    im = Image.new('L', (right - left + 2 * pad, bottom - top + 2 * pad), 0)
    ImageDraw.Draw(im).text((pad - left, pad - top), text, font=f, fill=255, anchor='ls')
    big = np.array(im, float) / 255
    # whole pixels: a pixel is ink if most of it is ink
    h, w = big.shape[0] // UP, big.shape[1] // UP
    small = big[:h * UP, :w * UP].reshape(h, UP, w, UP).mean(axis=(1, 3)) > 0.5
    baseline = (pad - top) / UP
    ys, xs = np.where(small)
    small = small[ys.min():ys.max() + 1, xs.min():xs.max() + 1]
    return small, round(baseline - ys.min())


def wide_n(cap, width, stem, diag):
    """An N as wide as needed (fonts make it narrow, leaving no room for "ext" under the diagonal).
    Stems and diagonal get the font's stroke weight."""
    w, h = width * UP, cap * UP
    im = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(im)
    st, dg = stem * UP, diag * UP
    d.rectangle((0, 0, st - 1, h - 1), fill=255)
    d.rectangle((w - st, 0, w - 1, h - 1), fill=255)
    d.polygon([(0, 0), (dg, 0), (w - 1, h - 1), (w - 1 - dg, h - 1)], fill=255)
    big = np.array(im, float) / 255
    return big.reshape(cap, UP, width, UP).mean(axis=(1, 3)) > 0.5


def stem_width(mask, from_right, at_bottom=False):
    """Width of an outer vertical stem, measured near the top (or bottom) of the letter, where it stands alone."""
    row = mask[-2] if at_bottom else mask[max(1, mask.shape[0] // 8)]
    cols = row[::-1] if from_right else row
    w = 0
    while w < len(cols) and cols[w]:
        w += 1
    return w


def dilate(m, r):
    """Grows a mask by r pixels in every direction (without wrapping around the edges)."""
    h, w = m.shape
    padded = np.zeros((h + 2 * r, w + 2 * r), bool)
    padded[r:r + h, r:r + w] = m
    out = np.zeros_like(m)
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            if dx * dx + dy * dy <= r * r + r:
                out |= padded[r + dy:r + dy + h, r + dx:r + dx + w]
    return out


def shift(m, dx, dy):
    out = np.zeros_like(m)
    h, w = m.shape
    out[max(0, dy):h + min(0, dy), max(0, dx):w + min(0, dx)] = m[max(0, -dy):h - max(0, dy), max(0, -dx):w - max(0, dx)]
    return out


def place(canvas, mask, x, y):
    h, w = mask.shape
    canvas[y:y + h, x:x + w] |= mask


def nextbot_group(fontname, cap, small_cap, gap):
    """The "NB" ligature (B's stem lies on the N's right stem) with "ext" under the N's diagonal.
    The N is made just wide enough for "ext" to fit with the gap on every side."""
    font_n, _ = text_mask(fontname, 'N', cap)
    b, _ = text_mask(fontname, 'B', cap)
    s = stem_width(font_n, from_right=True)
    row = font_n[cap // 2]
    diag = int(row[s:len(row) - s].sum())            # the font's diagonal thickness (horizontal)
    ext, ext_base = text_mask(fontname, 'ext', small_cap)
    for width in range(font_n.shape[1], 120):
        n = wide_n(cap, width, s, diag)
        bx = width - s
        nb_w = bx + b.shape[1]
        nb = np.zeros((cap, nb_w), bool)
        nb[:, :width] |= n
        nb[:, bx:bx + b.shape[1]] |= b[:cap]
        ex = s + gap
        ey = cap - ext_base
        test = np.zeros((cap + 12, nb_w), bool)
        test[ey:ey + ext.shape[0], ex:ex + ext.shape[1]] |= ext
        if not (dilate(test, gap)[:cap] & nb).any():
            return nb, nb_w, ext, ext_base, ex, ey
    raise SystemExit(f'{fontname}: "ext" does not fit under the N')


def build(fontname, cap=54, small_cap=13, gap=3):
    nb, nb_w, ext, ext_base, ex, ey = nextbot_group(fontname, cap, small_cap, gap)
    sc = small_cap
    ot, ot_base = text_mask(fontname, 'ot', sc)

    # where "ot" goes: as close to the B as the gap allows
    group_h = max(cap, ey + ext.shape[0], cap - ot_base + ot.shape[0])
    ox = nb_w - ot.shape[1]
    while True:
        test = np.zeros((group_h, nb_w + ot.shape[1] + 40), bool)
        oy = cap - ot_base
        test[oy:oy + ot.shape[0], ox:ox + ot.shape[1]] |= ot
        wide_nb = np.zeros_like(test)
        wide_nb[:cap, :nb_w] |= nb
        if not (dilate(test, gap) & wide_nb).any():
            break
        ox += 1
    group_w = ox + ot.shape[1]
    if group_w > N - 6:
        raise SystemExit(f'{fontname}: too wide ({group_w} px)')

    # --- CHASE: same font, as wide as the NextBot group
    chase = None
    for cc in range(30, 8, -1):
        c, _ = text_mask(fontname, 'CHASE', cc)
        if c.shape[1] <= group_w:
            chase = c
            break

    # --- lay everything out centered
    vgap = 9
    total_h = group_h + vgap + chase.shape[0]
    top = (N - total_h) // 2 - 1
    left = (N - group_w) // 2 - 1
    white = np.zeros((N, N), bool)
    place(white, nb, left, top)
    place(white, ext, left + ex, top + ey)
    place(white, ot, left + ox, top + cap - ot_base)
    red = np.zeros((N, N), bool)
    place(red, chase, (N - chase.shape[1]) // 2 - 1, top + group_h + vgap)

    return colorize(white, red, top + group_h + vgap + chase.shape[0] // 2 + 1)


def colorize(white, red, red_split_y):
    """Dark-to-red background; white letters with a dark outline and a red drop shadow; red letters with
    a darker lower half (from red_split_y down)."""
    yy, xx = np.mgrid[0:N, 0:N]
    t = np.round(yy / (N - 1) * 10) / 10
    img = np.array((20, 18, 24)) * (1 - t[..., None]) + np.array((92, 10, 18)) * t[..., None]
    d = np.sqrt((xx - 64) ** 2 + (yy - 60) ** 2) / 90
    img *= (1 - 0.55 * np.clip(d - 0.35, 0, 1))[..., None]
    img = np.clip(img, 0, 255)

    def paint(mask, c):
        img[mask] = c
    ink = white | red
    paint(shift(dilate(white, 1), 2, 2), (70, 6, 12))       # red drop shadow
    paint(shift(dilate(red, 1), 2, 2), (36, 2, 6))
    paint(dilate(ink, 1), (14, 6, 8))                       # dark outline
    paint(white, (238, 236, 230))
    paint(white & ~shift(white, 0, -1), (190, 184, 182))    # soft bottom edge
    paint(white & ~shift(white, 0, 1), (255, 255, 255))     # bright top edge
    paint(red, (226, 36, 44))
    paint(red & (yy >= red_split_y), (184, 22, 32))
    return Image.fromarray(img.astype(np.uint8))


def build_words(fontname, width=110, vgap=7):
    """The simple layout: "nextbot" in white over "CHASE" in red, both the same width, centered."""
    word = None
    for cap in range(60, 8, -1):
        word, word_base = text_mask(fontname, 'nextbot', cap)
        if word.shape[1] <= width:
            break
    chase = None
    for cap in range(60, 8, -1):
        chase, _ = text_mask(fontname, 'CHASE', cap)
        if chase.shape[1] <= word.shape[1]:
            break
    total_h = word.shape[0] + vgap + chase.shape[0]
    top = (N - total_h) // 2 - 1
    white = np.zeros((N, N), bool)
    place(white, word, (N - word.shape[1]) // 2 - 1, top)
    red = np.zeros((N, N), bool)
    cy = top + word.shape[0] + vgap
    place(red, chase, (N - chase.shape[1]) // 2 - 1, cy)
    return colorize(white, red, cy + chase.shape[0] // 2 + 1)


if __name__ == '__main__':
    # usage: python make_icon.py <output folder> [font] [layout]
    #   font:   one of FONTS (default bahnschrift)
    #   layout: "nb" (NB ligature with ext/ot, default) or "words" ("nextbot" over "CHASE")
    out = sys.argv[1]
    name = sys.argv[2] if len(sys.argv) > 2 else 'bahnschrift'
    layout = sys.argv[3] if len(sys.argv) > 3 else 'nb'
    im = build_words(name) if layout == 'words' else build(name)
    suffix = '' if layout == 'nb' else '_' + layout
    im.save(f'{out}/icon{suffix}_128.png')
    im.resize((512, 512), Image.NEAREST).save(f'{out}/icon{suffix}_512.png')

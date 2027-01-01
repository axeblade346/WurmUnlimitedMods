"""Picture files (.png, .jpg, .jpeg, .tga, .bmp) to .dds textures for Wurm Unlimited.

The game loads .png too, but .dds works a lot better: it stays compressed on the graphics card and
carries its own mipmaps. Wurm's own textures are DXT1 (no transparency) or DXT5 (transparency, and
normal maps), with a full mipmap chain, at power-of-two sizes (256, 512, 1024, 2048).
"""
import os

from PIL import Image, ImageOps

import womtex

SRC_EXT = ('.png', '.jpg', '.jpeg', '.tga', '.bmp')
FORMATS = {'auto': None, 'dxt1': 'DXT1', 'dxt5': 'DXT5', 'rgba': 'RGBA'}


def _pow2(n):
    return n > 0 and n & (n - 1) == 0


def _nearest_pow2(n):
    lo = 1 << (max(1, n).bit_length() - 1)
    return lo if n - lo < lo * 2 - n else lo * 2


def load_picture(path):
    """The picture upright (EXIF turn applied), as RGB or RGBA."""
    img = ImageOps.exif_transpose(Image.open(path))
    if img.mode in ('RGBA', 'LA') or (img.mode == 'P' and 'transparency' in img.info):
        return img.convert('RGBA')
    return img.convert('RGB')


def has_alpha(img):
    """True if any pixel is not fully opaque"""
    return img.mode == 'RGBA' and img.getchannel('A').getextrema()[0] < 255


def pick_format(img, path, fmt='auto'):
    if FORMATS.get(fmt):
        return FORMATS[fmt]
    if has_alpha(img) or womtex.is_normal_map(path):
        return 'DXT5'
    return 'DXT1'


def to_dds_file(src, dst=None, fmt='auto', mipmaps=True, resize=False, redo=False):
    """Convert one picture. Returns (dst, text for the report line)."""
    dst = dst or os.path.splitext(src)[0] + '.dds'
    if not redo and os.path.exists(dst) and os.path.getmtime(dst) >= os.path.getmtime(src):
        return dst, 'skipped (the .dds is newer; --redo to convert again)'
    img = load_picture(src)
    w, h = img.size
    note = ''
    if not (_pow2(w) and _pow2(h)):
        if resize:
            nw, nh = _nearest_pow2(w), _nearest_pow2(h)
            img = img.resize((nw, nh), Image.LANCZOS)
            note = '  (resized from %dx%d)' % (w, h)
            w, h = nw, nh
        else:
            note = '  WARNING: %dx%d is not a power of two (256, 512, 1024, 2048); --resize fixes it' % (w, h)
    fourcc = pick_format(img, src, fmt)
    if fourcc == 'DXT1' and img.mode == 'RGBA' and has_alpha(img):
        note += '  (transparency dropped: DXT1 has none; use --format dxt5)'
    d = os.path.dirname(dst)
    if d:
        os.makedirs(d, exist_ok=True)
    womtex.save_dds(img, dst, fourcc, mipmaps)
    return dst, '%dx%d %s%s%s' % (w, h, fourcc, ' + mipmaps' if mipmaps else '', note)


def to_dds_path(path, out=None, fmt='auto', mipmaps=True, resize=False, redo=False):
    """A picture file, or every picture in a folder and its subfolders.
    Files: the .dds goes next to it (or to `out`). Folders: next to each picture, or into `out`
    with the same subfolders. Returns the number of failures."""
    if os.path.isfile(path):
        jobs = [(path, out if out else None)]
    else:
        jobs = []
        for root, dirs, files in os.walk(path):
            dirs.sort()
            for f in sorted(files):
                if f.lower().endswith(SRC_EXT):
                    src = os.path.join(root, f)
                    dst = None
                    if out:
                        rel = os.path.relpath(os.path.splitext(src)[0] + '.dds', path)
                        dst = os.path.join(out, rel)
                    jobs.append((src, dst))
        if not jobs:
            print('No .png, .jpg, .tga or .bmp files in %s' % path)
            return 0
    fails = 0
    for src, dst in jobs:
        try:
            d, msg = to_dds_file(src, dst, fmt, mipmaps, resize, redo)
            print('%s -> %s  %s' % (src, os.path.basename(d), msg))
        except Exception as e:  # one broken picture shouldn't stop a folder
            fails += 1
            print('%s  FAILED: %s' % (src, e))
    print('%d picture%s, %d failed' % (len(jobs), '' if len(jobs) == 1 else 's', fails))
    return fails

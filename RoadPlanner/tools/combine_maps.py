"""Combine Road Planner .MAP files into one larger .MAP (autosaves and exports; the newest data wins).

Road Planner exports and autosaves carry their place on the server (worldX / worldY), so any number of
them can be put together: a few days of travel, or a whole server. The result opens in DeedPlanner 3
and in the Road planner web page.

Use:
  python combine_maps.py <files or folders...> [-o out.MAP] [--area X0 Y0 X1 Y1]
  or drag files / folders onto Combine_MAPs.bat

  Folders are searched with their subfolders for *.MAP.
  -o / --out       the file to write (default: combined_<date-time>.MAP in the RoadPlanner folder)
  --area           only tiles x X0..X1, y Y0..Y1 (world tile numbers), e.g. to cut one region out
  --server NAME    only files from this server (the server="" the mod writes since 1.9)
  --use-partial    also use the complete tiles of a damaged file (cut short), instead of skipping it
  --grid TILES     cut the result into squares of TILES x TILES (e.g. 256) for DeedPlanner 3, which can't
                   open a whole server at once; named <out>_x<from>-<to>_y<from>-<to>.MAP, empty squares skipped
  --split          one output file for each separate piece (files that don't touch any other, e.g. after
                   a teleport to spawn or your deed, or a respawn), instead of one map with gaps between

Every file is checked first: one that is cut short (no </map> at the end, e.g. a power cut while saving),
has zero bytes in it, or has a broken tile is skipped and named, so it can't spoil the combined map.

Which file wins where they overlap: the newer day wins. On the same day an autosave beats an export
(rp export ...), whatever the time; between two autosaves, or two exports, the newer one wins.
With no files given (double-click Combine_MAPs.bat) it takes the whole RoadPlanner folder: your exports
and everything in autosave. Results are saved in the RoadPlanner folder (where this script is), never
inside autosave. Earlier combined maps and grid squares are left out unless you name them yourself.
DeedPlanner's own exports and the LocalAreaExport mod's files have no place on the server, so they are skipped.
"""
import argparse
import os
import re
import sys
import time
from array import array

HEAD = re.compile(r'<map\b([^>]*)>')
ATTR = re.compile(r'(\w+)="([^"]*)"')
TILE = re.compile(r'^\s*<tile\b([^>]*)>\s*$')
NONE = -32768


def attrs(s):
    return dict(ATTR.findall(s))


def header(path):
    """(worldX, worldY, width, height, server) or None when the file has no place on the server"""
    with open(path, 'r', encoding='utf-8', errors='replace') as f:
        for _ in range(5):
            line = f.readline()
            if not line:
                break
            m = HEAD.search(line)
            if m:
                a = attrs(m.group(1))
                if 'worldX' not in a or 'worldY' not in a:
                    return None
                return int(a['worldX']), int(a['worldY']), int(a.get('width', 0)), int(a.get('height', 0)), a.get('server', '')
    return None


def check(path):
    """'' when the file looks whole, else what is wrong with it"""
    size = os.path.getsize(path)
    if size < 40:
        return 'empty or almost empty'
    with open(path, 'rb') as f:
        while True:
            b = f.read(1 << 22)
            if not b:
                break
            if b'\x00' in b:
                return 'has zero bytes in it (written during a crash or power cut)'
        f.seek(max(0, size - 64))
        if b'</map>' not in f.read():
            return 'cut short: no </map> at the end (a crash or power cut while saving?)'
        f.seek(0)
        if b'<tile' not in f.read(1 << 16):
            return 'EMPTY'
    return ''


HERE = os.path.dirname(os.path.abspath(__file__))


def is_result(path):
    """a map made from other maps (combined, a grid square or a cut): only used when named on its own"""
    n = os.path.basename(path).lower()
    if n.startswith('combined_') or os.path.basename(os.path.dirname(os.path.abspath(path))).lower() in ('squares', 'cuts'):
        return True
    try:
        with open(path, 'r', encoding='utf-8', errors='replace') as f:
            head = f.read(400)
            return 'combined="' in head or ' cut="' in head
    except OSError:
        return False


def is_autosave(path):
    return re.match(r'\d{4}_x\d+_y\d+\.map$', os.path.basename(path), re.I) is not None or \
        'autosave' in [p.lower() for p in os.path.abspath(path).split(os.sep)]


def rank(path):
    """sort key, lowest first: day, then exports below autosaves, then time"""
    t = os.path.getmtime(path)
    return (time.strftime('%Y%m%d', time.localtime(t)), 1 if is_autosave(path) else 0, t, path)


def find_maps(paths):
    out = []
    for p in paths:
        if os.path.isdir(p):
            for root, _, files in os.walk(p):
                found = [os.path.join(root, n) for n in files if n.lower().endswith('.map')]
                left = [f for f in found if is_result(f)]
                if left:
                    print('left out %d earlier combined map(s) / square(s) in %s' % (len(left), root))
                out += [f for f in found if not is_result(f)]
        elif os.path.isfile(p):
            out.append(p)
        else:
            print('not found:', p)
    return out


def main():
    ap = argparse.ArgumentParser(description='Combine Road Planner .MAP files into one (newer day wins; same day: autosave beats export).')
    ap.add_argument('inputs', nargs='*')
    ap.add_argument('-o', '--out')
    ap.add_argument('--area', nargs=4, type=int, metavar=('X0', 'Y0', 'X1', 'Y1'))
    ap.add_argument('--server')
    ap.add_argument('--use-partial', action='store_true')
    ap.add_argument('--split', action='store_true')
    ap.add_argument('--grid', type=int, metavar='TILES')
    a = ap.parse_args()
    damaged = []

    files = []
    if not a.inputs:
        a.inputs = [HERE]                              # double-clicked: the whole RoadPlanner folder
    for path in sorted(set(find_maps(a.inputs)), key=rank):   # lowest rank first, so the best is laid on top
        if a.out and os.path.abspath(path) == os.path.abspath(a.out):
            continue
        bad = check(path)
        if bad == 'EMPTY':
            print('skipped (no tiles in it):', path)
            continue
        if bad and not (a.use_partial and not bad.startswith('empty')):
            print('SKIPPED, damaged (%s): %s' % (bad, path)); damaged.append(path)
            continue
        if bad:
            print('damaged (%s), using its complete tiles: %s' % (bad, path))
        h = header(path)
        if h is None:
            print('skipped (no place on the server, not a Road Planner export):', path)
            continue
        if a.server and h[4] and h[4] != a.server:
            print('skipped (server %s):' % h[4], path)
            continue
        files.append((path, h))
    if not files:
        print('No Road Planner .MAP files to combine.')
        return 1
    groups = pieces(files)
    if len(groups) > 1:
        print('These files make %d separate pieces (not touching each other, e.g. after a teleport):' % len(groups))
        for g in groups:
            print('  x %d-%d, y %d-%d: %d file(s)' % (*box(g), len(g)))
        if not a.split:
            print('They go into one map with empty ground between them; --split makes one file per piece.')
    if a.split and len(groups) > 1:
        stamp = time.strftime('%Y%m%d-%H%M%S'); base = a.out[:-4] if a.out and a.out.lower().endswith('.map') else a.out
        rc = 0
        for k, g in enumerate(groups, 1):
            out = '%s_part%d.MAP' % (base, k) if base else os.path.join(HERE, 'combined_%s_part%d.MAP' % (stamp, k))
            rc |= combine(g, out, a, damaged)
        return rc
    return combine(files, a.out, a, damaged)


def box(files):
    """corners x0, x1, y0, y1 of a set of files"""
    return (min(h[0] for _, h in files), max(h[0] + h[2] for _, h in files),
            min(h[1] - h[3] for _, h in files), max(h[1] for _, h in files))


def pieces(files):
    """files whose areas touch or overlap, put together (largest piece first)"""
    parent = list(range(len(files)))
    def root(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]; i = parent[i]
        return i
    bx = [box([f]) for f in files]
    for i in range(len(files)):
        for j in range(i + 1, len(files)):
            a, b = bx[i], bx[j]
            if a[0] <= b[1] + 1 and b[0] <= a[1] + 1 and a[2] <= b[3] + 1 and b[2] <= a[3] + 1:
                parent[root(i)] = root(j)
    out = {}
    for i, f in enumerate(files):
        out.setdefault(root(i), []).append(f)
    return sorted(out.values(), key=len, reverse=True)


def combine(files, out, a, damaged):
    servers = sorted({h[4] for _, h in files if h[4]})
    if len(servers) > 1:
        print('Warning: these files come from more than one server:', ', '.join(servers), '- use --server NAME')

    # corners x0..x1, y0..y1 (world): worldX..worldX+width, worldY-height..worldY
    x0 = min(h[0] for _, h in files); x1 = max(h[0] + h[2] for _, h in files)
    y0 = min(h[1] - h[3] for _, h in files); y1 = max(h[1] for _, h in files)
    if a.area:
        ax0, ay0, ax1, ay1 = a.area
        x0, y0 = max(x0, min(ax0, ax1)), max(y0, min(ay0, ay1))
        x1, y1 = min(x1, max(ax0, ax1) + 1), min(y1, max(ay0, ay1) + 1)
        if x1 < x0 or y1 < y0:
            print('The area is outside all the files.')
            return 1
    W, H = x1 - x0 + 1, y1 - y0 + 1
    print('%d file(s), %s; area x %d-%d, y %d-%d (%d x %d corners)' % (len(files), ', '.join(servers) or 'server not named', x0, x1, y0, y1, W, H))
    if W * H > 4096 * 4096:
        print('That is more than a whole 4096 server: check the inputs (or use --area).')
        return 1

    height = array('h', [NONE]) * (W * H)
    ground = array('H', [0]) * (W * H)
    grounds = ['']                     # ground lines, each kept once
    gindex = {'': 0}
    levels = {}                        # index -> the tile's <level> lines, only where there is more than an empty level 0
    plain = '    <level value="0"/>\n'
    t0 = time.time()

    for n, (path, (wx, wy, _, _, _)) in enumerate(files, 1):
        print('[%d/%d] %s' % (n, len(files), os.path.basename(path)), end='', flush=True)
        count = 0
        with open(path, 'r', encoding='utf-8', errors='replace') as f:
            cur = None; gl = ''; lv = []
            for line in f:
                if cur is None:
                    m = TILE.match(line)
                    if not m:
                        continue
                    t = attrs(m.group(1))
                    try:
                        cx, cy = wx + int(t['x']), wy - int(t['y']); float(t.get('height', '0'))
                    except (KeyError, ValueError):
                        cur = -1; gl = ''; lv = []; continue      # a broken tile line: leave this tile out
                    if cx < x0 or cx > x1 or cy < y0 or cy > y1:
                        cur = -1
                    else:
                        cur = (cy - y0) * W + (cx - x0)
                        hv = int(round(float(t.get('height', '0'))))
                        height[cur] = max(-32767, min(32767, hv))
                    gl = ''; lv = []
                    continue
                s = line.strip()
                if s.startswith('</tile'):
                    if cur >= 0:
                        gi = gindex.get(gl)
                        if gi is None:
                            gi = gindex[gl] = len(grounds); grounds.append(gl)
                        ground[cur] = gi
                        text = ''.join(l for l in lv if 'id="token"' not in l)   # tokens: one per export, not wanted here
                        text = text.replace('    <level value="0">\n    </level>\n', plain)
                        if text and text != plain:
                            levels[cur] = text
                        else:
                            levels.pop(cur, None)
                        count += 1
                    cur = None
                elif s.startswith('<ground'):
                    gl = line if line.endswith('\n') else line + '\n'
                elif cur is not None and cur >= 0:
                    lv.append(line if line.endswith('\n') else line + '\n')
        print(' - %d corners' % count)

    out = out or os.path.join(HERE, 'combined_%s.MAP' % time.strftime('%Y%m%d-%H%M%S'))
    server = ' server="%s"' % servers[0] if len(servers) == 1 else ''

    def write(path, bx0, by0, bx1, by1):
        """corners bx0..bx1, by0..by1 (world) to one .MAP; (corners, with objects) or None when empty"""
        w, h = bx1 - bx0, by1 - by0
        written = withobj = 0
        part = path + '.part'                          # renamed when complete, like the mod's own files
        with open(part, 'w', encoding='utf-8', newline='\n') as f:
            f.write('<?xml version="1.0" encoding="UTF-8" standalone="no"?>\n')
            f.write('<map height="%d" width="%d" worldX="%d" worldY="%d" source="RoadPlanner" combined="%s"%s>\n' % (h, w, bx0, by1, time.strftime('%Y-%m-%d %H:%M'), server))
            for lx in range(w + 1):                   # the same order the mod writes
                for ly in range(h, -1, -1):
                    i = (by1 - ly - y0) * W + (bx0 + lx - x0)
                    hv = height[i]
                    if hv == NONE:
                        continue
                    f.write('  <tile height="%d.0" x="%d" y="%d">\n' % (hv, lx, ly))
                    f.write(grounds[ground[i]] or '    <ground id="gr"/>\n')
                    text = levels.get(i)
                    if text:
                        withobj += 1
                    f.write(text or plain)
                    f.write('  </tile>\n')
                    written += 1
            f.write('</map>\n')
            f.flush(); os.fsync(f.fileno())
        if not written:
            os.remove(part)
            return None
        os.replace(part, path)
        return written, withobj

    if damaged:
        print('%d damaged file(s) were left out (see above); --use-partial uses their complete tiles.' % len(damaged))
    if a.grid:
        # squares of a.grid tiles, sharing their edge corners so they line up; empty or nearly empty ones are left out
        g = a.grid; base = out[:-4] if out.lower().endswith('.map') else out
        made = 0
        for gy in range(y0, y1, g):
            for gx in range(x0, x1, g):
                bx1, by1 = min(gx + g, x1), min(gy + g, y1)
                have = sum(1 for yy in range(gy, by1 + 1, 4) for xx in range(gx, bx1 + 1, 4) if height[(yy - y0) * W + (xx - x0)] != NONE)
                if have * 16 < 0.02 * (bx1 - gx + 1) * (by1 - gy + 1):
                    continue                           # under ~2% known: skip
                path = '%s_x%d-%d_y%d-%d.MAP' % (base, gx, bx1, gy, by1)
                r = write(path, gx, gy, bx1, by1)
                if r:
                    made += 1
                    print('Saved %s: %d corners (%d with buildings or trees), %.0f MB' % (os.path.basename(path), r[0], r[1], os.path.getsize(path) / 1e6))
        print('%d square(s) of %d x %d tiles, in %.0f s. They share their edges, so they line up side by side.' % (made, g, g, time.time() - t0))
        return 0
    r = write(out, x0, y0, x1, y1)
    if r is None:
        print('Nothing to write.'); return 1
    print('Saved %s: %d corners (%d with buildings or trees), %.0f MB, in %.0f s' % (out, r[0], r[1], os.path.getsize(out) / 1e6, time.time() - t0))
    if x1 - x0 > 600 or y1 - y0 > 600:
        print('Note: %d x %d tiles is a lot for DeedPlanner 3; --grid 256 (or 512) cuts it into squares it can open.' % (x1 - x0, y1 - y0))
    return 0

if __name__ == '__main__':
    sys.exit(main())

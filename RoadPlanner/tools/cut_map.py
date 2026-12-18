#!/usr/bin/env python3
"""
cut_map.py - cut a section out of a big Road Planner .MAP (usually a combined one) so DeedPlanner 3
(PC or web) and the Road planner page can open it quickly.

Cut by deed (from the server's deeds.json, with tiles around it) or by game coordinates:
  python cut_map.py                                  asks what to cut (newest combined_*.MAP here)
  python cut_map.py --deed "Castle Black"            the deed, its perimeter and 20 tiles around it
  python cut_map.py --deed "Castle Black" --margin 50
  python cut_map.py --area 600 440 700 520           game tiles X1 Y1 X2 Y2 (X1,Y1,X2,Y2 works too)
  python cut_map.py --list [TEXT]                    deeds on this map (names containing TEXT)
  python cut_map.py --every-deed [--margin N]        one file per deed on this map, in one go
  python cut_map.py BIG.MAP --deed ...               another .MAP than the newest combined one
  other options:
    --out FILE.MAP      file name (one cut only)
    --deeds FILE|URL    a saved deeds.json or another address
    --server-num N      the deeds.json number (2 Liberty, 3 Novus, 4 Caza, 5 OLD Infinity, 6 New Infinity);
                        normally worked out from the server name in the .MAP

Cuts are saved in the "cuts" folder next to this script, named <server>_<deed>_x<from>-<to>_y<from>-<to>.MAP,
so the server and world position are in the name. Inside the file the <map> line also has server, deed,
mayor and worldX/worldY (what DeedPlanner shows as tile 0,0 is game tile worldX, worldY - height).
The deeds list is downloaded from web.game.sklotopolis.com and kept as deeds_<n>.json for use offline.
Only Python itself is needed.
"""
import os, re, sys, json, time, glob, urllib.request
from xml.sax.saxutils import quoteattr

HERE = os.path.dirname(os.path.abspath(__file__))
DEEDS_URL = 'https://web.game.sklotopolis.com/unlimited/%s/deeds.json'
SERVER_NUM = [('old infinity', '5'), ('new infinity', '6'), ('infinity', '6'), ('liberty', '2'), ('novus', '3'), ('caza', '4')]
SERVER_NAMES = {'2': 'Liberty', '3': 'Novus', '4': 'Caza', '5': 'OLD Infinity', '6': 'New Infinity'}
ATTR = re.compile(r'(\w+)="([^"]*)"')
TILE = re.compile(r'<tile\b[^>]*>')


def log(s=''):
    print(s, flush=True)


def map_header(path):
    with open(path, 'rb') as f:
        head = f.read(4096).decode('utf-8', 'replace')
    m = re.search(r'<map\b([^>]*)>', head)
    if not m:
        raise SystemExit('%s: not a DeedPlanner .MAP file' % path)
    a = dict(ATTR.findall(m.group(1)))
    if 'worldX' not in a or 'worldY' not in a:
        raise SystemExit('%s has no world position (worldX/worldY): only Road Planner files can be cut by game coordinates.' % path)
    return a


def check(path):
    size = os.path.getsize(path)
    if size < 40:
        return 'empty'
    with open(path, 'rb') as f:
        f.seek(max(0, size - 64))
        if b'</map>' not in f.read():
            return 'cut short (no </map> at the end)'
    return ''


# ---------- deeds
def server_num(name, forced):
    if forced:
        return str(forced)
    n = (name or '').lower()
    for key, num in SERVER_NUM:
        if key in n:
            return num
    return None


def parse_deeds(text):
    """deeds.json is a JavaScript line: var deeds; deeds =[ {...}, ... ] - the [ ... ] part is JSON"""
    a, b = text.find('['), text.rfind(']')
    if a < 0 or b < a:
        raise ValueError('no [ ... ] list in it')
    raw = json.loads(text[a:b + 1])
    num = lambda v: int(round(float(v))) if v not in (None, '') else 0
    out = []
    for d in raw:
        if not isinstance(d, dict) or d.get('x') is None or d.get('y') is None:
            continue
        x, y = num(d['x']), num(d['y'])
        x0, y0 = x - num(d.get('tilesWest')), y - num(d.get('tilesNorth'))
        x1, y1 = x + num(d.get('tilesEast')), y + num(d.get('tilesSouth'))
        per = num(d.get('tilesPerimeter'))
        out.append({'name': str(d.get('name') or '?'), 'mayor': str(d.get('mayor') or ''), 'x': x, 'y': y,
                    'box': (x0, y0, x1, y1), 'per': (x0 - per, y0 - per, x1 + per, y1 + per)})
    return out


def load_deeds(src, num):
    """(deeds, where they came from)"""
    if src and os.path.isfile(src):
        with open(src, encoding='utf-8', errors='replace') as f:
            return parse_deeds(f.read()), src
    url = src or (DEEDS_URL % num if num else None)
    if not url:
        raise SystemExit('Which server is this? Add --server-num N (2 Liberty, 3 Novus, 4 Caza, 5 OLD Infinity, 6 New Infinity).')
    cache = os.path.join(HERE, 'deeds_%s.json' % (num or 'custom'))
    try:
        req = urllib.request.Request(url + ('&' if '?' in url else '?') + 't=%d' % time.time(), headers={'User-Agent': 'RoadPlanner cut_map'})
        with urllib.request.urlopen(req, timeout=20) as r:
            text = r.read().decode('utf-8', 'replace')
        deeds = parse_deeds(text)
        with open(cache, 'w', encoding='utf-8') as f:
            f.write(text)
        return deeds, url
    except Exception as e:
        if os.path.isfile(cache):
            age = time.strftime('%Y-%m-%d %H:%M', time.localtime(os.path.getmtime(cache)))
            log('Could not download %s (%s); using the copy saved %s.' % (url, e, age))
            with open(cache, encoding='utf-8', errors='replace') as f:
                return parse_deeds(f.read()), cache + ' (saved ' + age + ')'
        raise SystemExit('Could not download the deeds list %s: %s' % (url, e))


def find_deed(deeds, text):
    t = text.strip().lower()
    exact = [d for d in deeds if d['name'].lower() == t]
    if exact:
        return exact
    return [d for d in deeds if t in d['name'].lower() or (d['mayor'] and t == d['mayor'].lower())]


def on_map(d, H):
    wx, wy = int(H['worldX']), int(H['worldY'])
    w, h = int(H.get('width', 0)), int(H.get('height', 0))
    x0, y0, x1, y1 = d['per']
    return x1 >= wx and x0 <= wx + w and y1 >= wy - h and y0 <= wy


# ---------- cutting
def safe(s):
    s = re.sub(r'[^\w\- ]+', '', s, flags=re.UNICODE).strip().replace(' ', '_')
    return s or 'cut'


def cut(path, H, jobs):
    """jobs: [{'box': (X1, Y1, X2, Y2) game tiles, 'out': path, 'deed': d or None}] - one pass over the big file"""
    wx0, wy0 = int(H['worldX']), int(H['worldY'])
    for j in jobs:
        X1, Y1, X2, Y2 = j['box']
        j['nwx'], j['nwy'] = X1, Y2 + 1          # new worldX/worldY: corners X1..X2+1, Y1..Y2+1
        j['w'], j['h'] = X2 + 1 - X1, Y2 + 1 - Y1
        j['parts'], j['n'] = [], 0
    cells = {}   # 64 x 64 tile cells -> the jobs touching them, so many cuts (--every-deed) stay quick
    for j in jobs:
        for cx in range(j['nwx'] >> 6, ((j['nwx'] + j['w']) >> 6) + 1):
            for cy in range((j['nwy'] - j['h']) >> 6, (j['nwy'] >> 6) + 1):
                cells.setdefault((cx, cy), []).append(j)
    t0 = time.time()
    total = 0
    block, targets = None, None
    with open(path, encoding='utf-8', errors='replace') as f:
        for line in f:
            if block is None:
                if '<tile' not in line:
                    continue
                m = TILE.search(line)
                if not m:
                    continue
                a = dict(ATTR.findall(m.group(0)))
                gx, gy = wx0 + int(a['x']), wy0 - int(a['y'])
                total += 1
                if total % 300000 == 0:
                    log('  %d tiles read (%.0f s)' % (total, time.time() - t0))
                targets = [j for j in cells.get((gx >> 6, gy >> 6), ()) if j['nwx'] <= gx <= j['nwx'] + j['w'] and j['nwy'] - j['h'] <= gy <= j['nwy']]
                if not targets:
                    if not m.group(0).endswith('/>'):
                        block = []          # skip to </tile>
                        targets = None
                    continue
                block = [line]
                if m.group(0).endswith('/>'):
                    for j in targets:
                        j['parts'].append(([line], gx, gy)); j['n'] += 1
                    block, targets = None, None
                continue
            if targets is not None:
                block.append(line)
            if '</tile>' in line:
                if targets:
                    for j in targets:
                        j['parts'].append((block, gx, gy)); j['n'] += 1
                block, targets = None, None
    for j in jobs:
        write_cut(j, H, path)
    return total


def write_cut(j, H, src):
    d = j['deed']
    extra = ''
    if d:
        extra = ' deed=%s mayor=%s' % (quoteattr(d['name']), quoteattr(d['mayor']))
    head = '<map height="%d" width="%d" worldX="%d" worldY="%d" source="RoadPlanner" cut="%s" server=%s%s from=%s>\n' % (
        j['h'], j['w'], j['nwx'], j['nwy'], time.strftime('%Y-%m-%d %H:%M'), quoteattr(H.get('server', '')), extra,
        quoteattr(os.path.basename(src)))
    os.makedirs(os.path.dirname(j['out']), exist_ok=True)
    part = j['out'] + '.part'
    with open(part, 'w', encoding='utf-8', newline='\n') as f:
        f.write('<?xml version="1.0" encoding="UTF-8" standalone="no"?>\n')
        f.write(head)
        for lines, gx, gy in j['parts']:
            first = re.sub(r'\bx="-?\d+"', 'x="%d"' % (gx - j['nwx']), lines[0], count=1)
            first = re.sub(r'\by="-?\d+"', 'y="%d"' % (j['nwy'] - gy), first, count=1)
            f.write(first)
            f.writelines(lines[1:])
        f.write('</map>\n')
        f.flush(); os.fsync(f.fileno())
    os.replace(part, j['out'])
    want = (j['w'] + 1) * (j['h'] + 1)
    X1, Y1, X2, Y2 = j['box']
    note = '' if j['n'] >= want * 0.9 else '  (only %d%% of it mapped so far)' % (100 * j['n'] // max(1, want))
    log('Saved %s: tiles %d,%d - %d,%d (%d x %d)%s' % (j['out'], X1, Y1, X2, Y2, X2 - X1 + 1, Y2 - Y1 + 1, note))
    j['parts'] = None


def deed_job(d, margin, H, out=None):
    x0, y0, x1, y1 = d['per']
    box = (x0 - margin, y0 - margin, x1 + margin, y1 + margin)
    name = '%s_%s_x%d-%d_y%d-%d.MAP' % (safe(H.get('server', 'server')), safe(d['name']), box[0], box[2], box[1], box[3])
    return {'box': box, 'deed': d, 'out': out or os.path.join(HERE, 'cuts', name)}


def area_job(v, H, out=None):
    X1, Y1, X2, Y2 = min(v[0], v[2]), min(v[1], v[3]), max(v[0], v[2]), max(v[1], v[3])
    name = '%s_area_x%d-%d_y%d-%d.MAP' % (safe(H.get('server', 'server')), X1, X2, Y1, Y2)
    return {'box': (X1, Y1, X2, Y2), 'deed': None, 'out': out or os.path.join(HERE, 'cuts', name)}


def show_deeds(deeds, H, text=''):
    L = [d for d in deeds if on_map(d, H) and (not text or text.lower() in d['name'].lower() or text.lower() in d['mayor'].lower())]
    L.sort(key=lambda d: d['name'].lower())
    log('%d deeds on this map%s:' % (len(L), ' matching "%s"' % text if text else ''))
    for d in L:
        x0, y0, x1, y1 = d['box']
        log('  %-32s mayor %-20s token %d,%d   deed %d,%d - %d,%d' % (d['name'], d['mayor'] or '?', d['x'], d['y'], x0, y0, x1, y1))
    return L


def numbers(text):
    v = [int(n) for n in re.findall(r'-?\d+', text)]
    return v if len(v) == 4 else None


def main():
    args = sys.argv[1:]
    o = {'deed': None, 'margin': 20, 'area': None, 'list': None, 'every': False, 'out': None, 'deeds': None, 'num': None}
    files, i = [], 0
    while i < len(args):
        a = args[i]
        nxt = args[i + 1] if i + 1 < len(args) else None
        if a == '--deed': o['deed'] = nxt; i += 1
        elif a == '--margin': o['margin'] = int(nxt); i += 1
        elif a == '--area':
            if nxt and ',' in nxt: o['area'] = [int(v) for v in nxt.split(',')]; i += 1
            else: o['area'] = [int(v) for v in args[i + 1:i + 5]]; i += 4
        elif a == '--list':
            o['list'] = nxt if nxt and not nxt.startswith('--') and not nxt.lower().endswith('.map') else ''
            if o['list']: i += 1
        elif a == '--every-deed': o['every'] = True
        elif a == '--out': o['out'] = nxt; i += 1
        elif a == '--deeds': o['deeds'] = nxt; i += 1
        elif a == '--server-num': o['num'] = nxt; i += 1
        elif a in ('-h', '--help'): print(__doc__); return
        else: files.append(a)
        i += 1
    if files:
        path = files[0]
    else:
        found = sorted(glob.glob(os.path.join(HERE, 'combined_*.MAP')) + glob.glob(os.path.join(HERE, 'combined_*.map')), key=os.path.getmtime)
        if not found:
            raise SystemExit('No .MAP given and no combined_*.MAP next to this script. Drag a .MAP onto Cut_MAP.bat.')
        path = found[-1]
    bad = check(path)
    if bad:
        raise SystemExit('%s is %s.' % (path, bad))
    H = map_header(path)
    num = server_num(H.get('server', ''), o['num'])
    log('Map: %s  (server %s, tiles %s,%d - %d,%s)' % (os.path.basename(path), H.get('server', '?'), H['worldX'],
        int(H['worldY']) - int(H.get('height', 0)), int(H['worldX']) + int(H.get('width', 0)), H['worldY']))

    deeds = None
    def get_deeds():
        nonlocal deeds
        if deeds is None:
            deeds, where = load_deeds(o['deeds'], num)
            log('Deeds: %d from %s' % (len(deeds), where))
        return deeds

    jobs = []
    if o['area']:
        jobs.append(area_job(o['area'], H, o['out']))
    elif o['deed']:
        m = find_deed(get_deeds(), o['deed'])
        if len(m) != 1:
            if not m: log('No deed called "%s".' % o['deed'])
            else: show_deeds(m, H) if any(on_map(d, H) for d in m) else log('Several deeds match: ' + ', '.join(d['name'] for d in m))
            raise SystemExit('Give the full deed name.' if m else 1)
        jobs.append(deed_job(m[0], o['margin'], H, o['out']))
    elif o['every']:
        L = [d for d in get_deeds() if on_map(d, H)]
        jobs = [deed_job(d, o['margin'], H) for d in L]
        log('Cutting %d deeds with %d tiles around each...' % (len(jobs), o['margin']))
    elif o['list'] is not None:
        show_deeds(get_deeds(), H, o['list'])
        return
    else:   # double-clicked: ask
        log()
        log('Type a deed name (or part of it), or four numbers X1 Y1 X2 Y2 for an area of game tiles.')
        log('"list" shows the deeds on this map, "list TEXT" the ones containing TEXT. Empty line: quit.')
        while True:
            try:
                ans = input('\nCut what? ').strip()
            except EOFError:
                return
            if not ans:
                return
            if ans.lower().startswith('list'):
                show_deeds(get_deeds(), H, ans[4:].strip())
                continue
            v = numbers(ans)
            if v:
                jobs = [area_job(v, H)]
            else:
                m = find_deed(get_deeds(), ans)
                if not m:
                    log('No deed with "%s" in its name.' % ans); continue
                if len(m) > 1:
                    show_deeds(m, H); log('Type the full name of one of these.'); continue
                try:
                    mg = input('Tiles around the deed and its perimeter [%d]: ' % o['margin']).strip()
                except EOFError:
                    mg = ''
                jobs = [deed_job(m[0], int(mg) if mg.isdigit() else o['margin'], H)]
                d = m[0]
                log('%s (mayor %s), token %d,%d' % (d['name'], d['mayor'] or '?', d['x'], d['y']))
            log('Cutting...')
            cut(path, H, jobs)
        return
    if not jobs:
        log('Nothing to cut.'); return
    t0 = time.time()
    cut(path, H, jobs)
    log('Done in %.0f s.' % (time.time() - t0))


if __name__ == '__main__':
    main()

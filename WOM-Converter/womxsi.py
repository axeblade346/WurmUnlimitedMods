"""
womxsi.py - read Softimage dotXSI text files (.xsi, versions 3.0 and 3.5/3.6, as used by the old Wurm
models) and write them as .obj + .mtl for Blender, with the textures linked and copied next to the .obj.

  python wom_tool.py xsi2obj spring.xsi                 -> spring.obj, spring.mtl (+ its texture)
  python wom_tool.py xsi2obj "Wurm Dae models"          -> "Wurm Dae models_obj" (same subfolders)

What is read: every SI_Model (also nested ones) with its SI_Transform, SI_Mesh > SI_Shape (positions,
normals, UV sets) and SI_TriangleList / SI_PolygonList / SI_TriangleStripList; materials from
XSI_Material (3.5/3.6: the image shader's "tex" clip, looked up in XSI_ImageLibrary) or SI_Material /
SI_Texture2D (3.0). Each model becomes one OBJ object, placed with its transform (and its parents'),
Y up like the game files, so Blender's default OBJ import is right. Cameras, lights, nulls, animation
and envelopes (bones) are skipped. Binary .xsi files are not supported.

Only needs Python 3 (no numpy).
"""
import math
import os
import re
import shutil

TOKEN = re.compile(r'"([^"]*)"|([{},])|([^\s{},"]+)')
IMAGE_EXT = ('.jpg', '.png', '.dds', '.tga', '.bmp', '.jpeg', '.gif')


# ---------------------------------------------------------------- reading the text into blocks
class Block:
    __slots__ = ('kind', 'name', 'items')

    def __init__(self, kind, name):
        self.kind, self.name, self.items = kind, name, []

    def blocks(self, kind=None):
        return [i for i in self.items if isinstance(i, Block) and (kind is None or i.kind == kind)]

    def values(self):
        return [i for i in self.items if not isinstance(i, Block)]

    def first(self, kind):
        for i in self.items:
            if isinstance(i, Block) and i.kind == kind:
                return i
        return None


class Str(str):
    """a quoted value (so "1" stays text and 1 is a number)"""


def parse(text):
    """dotXSI text -> a root Block holding the top-level blocks"""
    if not text.startswith('xsi '):
        raise ValueError('not a dotXSI text file (it does not start with "xsi ")')
    head = text.split('\n', 1)[0].split()
    if len(head) > 1 and 'txt' not in head[1]:
        raise ValueError('binary dotXSI (%s) is not supported, only text' % head[1])
    toks = []
    for m in TOKEN.finditer(text.split('\n', 1)[1] if '\n' in text else ''):
        s, p, w = m.groups()
        if s is not None:
            toks.append(('s', s))
        elif p is not None:
            toks.append(('p', p))
        else:
            toks.append(('w', w))
    root = Block('ROOT', '')
    stack = [root]
    i, n = 0, len(toks)
    while i < n:
        t, v = toks[i]
        if t == 'p':
            if v == '}':
                if len(stack) > 1:
                    stack.pop()
            i += 1
            continue
        if t == 's':
            stack[-1].items.append(Str(v))
            i += 1
            continue
        # a bare word: a block start ("Kind {" or "Kind name {") or a number / bare value
        if i + 1 < n and toks[i + 1] == ('p', '{'):
            b = Block(v, '')
            stack[-1].items.append(b)
            stack.append(b)
            i += 2
            continue
        if i + 2 < n and toks[i + 1][0] == 'w' and toks[i + 2] == ('p', '{') and not _isnum(v):
            b = Block(v, toks[i + 1][1])
            stack[-1].items.append(b)
            stack.append(b)
            i += 3
            continue
        stack[-1].items.append(_num(v))
        i += 1
    return root


def _isnum(v):
    try:
        float(v)
        return True
    except ValueError:
        return False


def _num(v):
    try:
        f = float(v)
        return int(f) if re.fullmatch(r'[-+]?\d+', v) else f
    except ValueError:
        return v


# ---------------------------------------------------------------- materials and images
def short(name):
    """DefaultLib.Material95 -> Material95"""
    return name.split('.', 1)[1] if name.startswith('DefaultLib.') else name


def materials(root):
    """{material name: {'tex': file name or None, 'kd': (r,g,b), 'uvset': projection name or ''}}"""
    clips = {}
    for lib in root.blocks('XSI_ImageLibrary'):
        for img in lib.blocks('XSI_Image'):
            v = img.values()
            if v and isinstance(v[0], Str):
                clips[img.name] = v[0]
    out = {}
    for lib in root.blocks('SI_MaterialLibrary'):
        for m in lib.blocks():
            info = {'tex': None, 'kd': (0.7, 0.7, 0.7), 'uvset': ''}
            if m.kind == 'XSI_Material':                      # dotXSI 3.5 / 3.6
                for sh in m.blocks('XSI_Shader'):
                    v = sh.values()
                    kd = {}
                    for k in range(len(v) - 2):
                        a, b, c = v[k], v[k + 1], v[k + 2]
                        if a == 'tex' and c == 'IMAGE' and isinstance(b, str) and b in clips and not info['tex']:
                            info['tex'] = clips[b]
                        if a == 'tspace_id' and b == 'STRING' and isinstance(c, Str) and c:
                            info['uvset'] = c
                        if isinstance(a, Str) and a.startswith('diffuse.') and b == 'FLOAT':
                            kd[a[8:]] = c
                    if 'red' in kd and sh.name.lower().startswith(('phong', 'lambert', 'blinn', 'constant')):
                        info['kd'] = (kd.get('red', .7), kd.get('green', .7), kd.get('blue', .7))
            elif m.kind == 'SI_Material':                     # dotXSI 3.0
                v = m.values()
                nums = [x for x in v if isinstance(x, (int, float))]
                if len(nums) >= 3:
                    info['kd'] = tuple(float(x) for x in nums[:3])
                t = m.first('SI_Texture2D')
                if t and t.values() and isinstance(t.values()[0], Str):
                    info['tex'] = t.values()[0]
            else:
                continue
            out[m.name] = info
    return out


# ---------------------------------------------------------------- transforms
def matmul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(4)) for j in range(4)] for i in range(4)]


def srt(v):
    """SI_Transform: scale x y z, rotation x y z (degrees, applied X then Y then Z), translation x y z"""
    if len(v) < 9:
        return [[1, 0, 0, 0], [0, 1, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]
    sx, sy, sz, rx, ry, rz, tx, ty, tz = [float(x) for x in v[:9]]
    cx, snx = math.cos(math.radians(rx)), math.sin(math.radians(rx))
    cy, sny = math.cos(math.radians(ry)), math.sin(math.radians(ry))
    cz, snz = math.cos(math.radians(rz)), math.sin(math.radians(rz))
    Rx = [[1, 0, 0, 0], [0, cx, -snx, 0], [0, snx, cx, 0], [0, 0, 0, 1]]
    Ry = [[cy, 0, sny, 0], [0, 1, 0, 0], [-sny, 0, cy, 0], [0, 0, 0, 1]]
    Rz = [[cz, -snz, 0, 0], [snz, cz, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]
    S = [[sx, 0, 0, 0], [0, sy, 0, 0], [0, 0, sz, 0], [0, 0, 0, 1]]
    T = [[1, 0, 0, tx], [0, 1, 0, ty], [0, 0, 1, tz], [0, 0, 0, 1]]
    return matmul(T, matmul(Rz, matmul(Ry, matmul(Rx, S))))


def normal_matrix(m):
    """inverse transpose of the upper 3x3"""
    a = [row[:3] for row in m[:3]]
    det = (a[0][0] * (a[1][1] * a[2][2] - a[1][2] * a[2][1]) - a[0][1] * (a[1][0] * a[2][2] - a[1][2] * a[2][0])
           + a[0][2] * (a[1][0] * a[2][1] - a[1][1] * a[2][0]))
    if abs(det) < 1e-12:
        return a
    inv = [[(a[(j + 1) % 3][(i + 1) % 3] * a[(j + 2) % 3][(i + 2) % 3] - a[(j + 1) % 3][(i + 2) % 3] * a[(j + 2) % 3][(i + 1) % 3]) / det
            for j in range(3)] for i in range(3)]
    return [[inv[j][i] for j in range(3)] for i in range(3)]


# ---------------------------------------------------------------- meshes
COMPONENTS = {'POSITION': 3, 'NORMAL': 3, 'COLOR': 4}


def shape_arrays(shape):
    """SI_Shape -> {'POSITION': [(x,y,z)...], 'NORMAL': [...], 'TEX_COORD_UV0': [...], ...}, uv set names"""
    v = shape.values()
    if len(v) < 2:
        return {}, {}
    count, mode = int(v[0]), str(v[1]).upper()
    arrays, names = {}, {}
    i = 2
    for _ in range(count):
        if i + 1 >= len(v):
            break
        n, kind = int(v[i]), str(v[i + 1])
        i += 2
        if kind.startswith('TEX_COORD_UV') and i < len(v) and isinstance(v[i], Str):
            names[kind] = v[i]
            i += 1
        comp = COMPONENTS.get(kind, 2 if kind.startswith('TEX_COORD_UV') else 3)
        step = comp + (1 if mode == 'INDEXED' else 0)
        data = [float(x) for x in v[i:i + n * step]]
        i += n * step
        if mode == 'INDEXED':
            arr = [None] * n
            for k in range(n):
                idx = int(data[k * step])
                if 0 <= idx < n:
                    arr[idx] = tuple(data[k * step + 1:k * step + step])
            arrays[kind] = [a if a is not None else (0.0,) * comp for a in arr]
        else:
            arrays[kind] = [tuple(data[k * comp:k * comp + comp]) for k in range(n)]
    return arrays, names


def face_lists(block):
    """SI_TriangleList / SI_PolygonList / SI_TriangleStripList -> (material, [faces]),
    each face a list of {'POSITION': i, 'NORMAL': i, 'TEX_COORD_UV0': i ...} corners"""
    v = block.values()
    if len(v) < 2:
        return None, []
    n = int(v[0])
    flags = [f for f in str(v[1]).split('|') if f]
    has_mat = len(v) > 2 and isinstance(v[2], Str)
    mat = v[2] if has_mat else ''
    rest = v[3 if has_mat else 2:]
    kinds = ['POSITION'] + flags
    if block.kind == 'SI_TriangleList':
        sizes = [3] * n
    elif block.kind == 'SI_PolygonList':
        total = int(rest[0])
        sizes = [int(x) for x in rest[1:1 + n]]
        rest = rest[1 + n:]
    elif block.kind == 'SI_TriangleStripList':
        sizes = [int(x) for x in rest[:n]]                     # vertices per strip
        rest = rest[n:]
    else:
        return mat, []
    total = sum(sizes)
    lists = {}
    for k, kind in enumerate(kinds):
        lists[kind] = [int(x) for x in rest[k * total:(k + 1) * total]]
    faces, at = [], 0
    for s in sizes:
        corners = [{kind: lists[kind][at + c] for kind in kinds if at + c < len(lists[kind])} for c in range(s)]
        at += s
        if block.kind == 'SI_TriangleStripList':
            for c in range(s - 2):                              # a strip: every 3 in a row, every other one flipped
                tri = [corners[c], corners[c + 1], corners[c + 2]] if c % 2 == 0 else [corners[c + 1], corners[c], corners[c + 2]]
                faces.append(tri)
        else:
            faces.append(corners)
    return mat, faces


def models(block, parent_m, out, path=''):
    """every SI_Model with a mesh: (name, world matrix, SI_Mesh)"""
    for mdl in block.blocks('SI_Model'):
        t = mdl.first('SI_Transform')
        m = matmul(parent_m, srt(t.values())) if t else parent_m
        name = mdl.name[4:] if mdl.name.startswith('MDL-') else mdl.name
        for mesh in mdl.blocks('SI_Mesh'):
            out.append((name, m, mesh, mdl))
        models(mdl, m, out, path + '/' + name)
    return out


# ---------------------------------------------------------------- writing .obj / .mtl
def find_texture(name, xsi_dir, roots, index):
    """the texture file: next to the .xsi, in a folder above it, anywhere under roots, or the same name
    with another picture extension; returns a full path or None"""
    if not name:
        return None
    base = os.path.basename(name.replace('\\', '/'))
    stem = os.path.splitext(base)[0].lower()
    d = xsi_dir
    while True:
        p = os.path.join(d, base)
        if os.path.isfile(p):
            return p
        up = os.path.dirname(d)
        if up == d or not any(os.path.abspath(d).lower().startswith(os.path.abspath(r).lower()) for r in roots):
            break
        d = up
    if index is not None:
        hit = index.get(base.lower())
        if hit:
            return hit
        for ext in IMAGE_EXT:
            hit = index.get(stem + ext)
            if hit:
                return hit
    for ext in IMAGE_EXT:
        p = os.path.join(xsi_dir, stem + ext)
        if os.path.isfile(p):
            return p
    return None


def xsi2obj(path, out_base=None, roots=None, index=None, copy_textures=True, log=print):
    """one .xsi -> out_base.obj / .mtl (+ textures copied next to it). Returns (objects, faces, missing textures)"""
    with open(path, 'r', encoding='latin-1') as f:
        root = parse(f.read())
    mats = materials(root)
    out_base = out_base or os.path.splitext(path)[0]
    out_dir = os.path.dirname(os.path.abspath(out_base))
    os.makedirs(out_dir, exist_ok=True)
    roots = roots or [os.path.dirname(os.path.abspath(path))]
    ident = [[1, 0, 0, 0], [0, 1, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]]
    found = models(root, ident, [])
    vlines, vt, vn, body = [], [], [], []
    used_mats, missing = {}, []
    nfaces = 0
    for name, m, mesh, mdl in found:
        shape = mesh.first('SI_Shape')
        if shape is None:
            continue
        arrays, uvnames = shape_arrays(shape)
        pos = arrays.get('POSITION', [])
        if not pos:
            continue
        nm = normal_matrix(m)
        v0, t0, n0 = len(vlines), len(vt), len(vn)
        for p in pos:
            x, y, z = p[:3]
            vlines.append((m[0][0] * x + m[0][1] * y + m[0][2] * z + m[0][3],
                           m[1][0] * x + m[1][1] * y + m[1][2] * z + m[1][3],
                           m[2][0] * x + m[2][1] * y + m[2][2] * z + m[2][3]))
        for nv in arrays.get('NORMAL', []):
            x, y, z = nv[:3]
            a = (nm[0][0] * x + nm[0][1] * y + nm[0][2] * z, nm[1][0] * x + nm[1][1] * y + nm[1][2] * z,
                 nm[2][0] * x + nm[2][1] * y + nm[2][2] * z)
            ln = math.sqrt(a[0] ** 2 + a[1] ** 2 + a[2] ** 2) or 1.0
            vn.append((a[0] / ln, a[1] / ln, a[2] / ln))
        uvsets = sorted(k for k in arrays if k.startswith('TEX_COORD_UV'))
        body.append('o %s' % name)
        gmat = mdl.first('SI_GlobalMaterial')
        default_mat = gmat.values()[0] if gmat and gmat.values() else ''
        lists = [b for b in mesh.blocks() if b.kind in ('SI_TriangleList', 'SI_PolygonList', 'SI_TriangleStripList')]
        uvbase = {}
        for k in uvsets:
            uvbase[k] = len(vt)
            vt.extend(arrays[k])
        for lst in lists:
            mat, faces = face_lists(lst)
            mat = mat or default_mat
            info = mats.get(mat, {'tex': None, 'kd': (0.7, 0.7, 0.7), 'uvset': ''})
            # the UV set the material's texture uses (by projection name), else the first one this list has
            uvk = None
            if info['uvset']:
                for k, nmv in uvnames.items():
                    if nmv == info['uvset'] and k in uvbase:
                        uvk = k
            flags = [f for f in str(lst.values()[1]).split('|') if f] if len(lst.values()) > 1 else []
            if uvk is None or uvk not in flags:
                uvk = next((f for f in flags if f.startswith('TEX_COORD_UV') and f in uvbase), None)
            mname = short(mat) if mat else 'default'
            used_mats[mname] = info
            body.append('usemtl %s' % mname)
            for face in faces:
                parts = []
                for c in face:
                    pi = c.get('POSITION', 0) + v0 + 1
                    ti = c[uvk] + uvbase[uvk] + 1 if uvk and uvk in c else None
                    ni = c['NORMAL'] + n0 + 1 if 'NORMAL' in c and vn else None
                    parts.append('%d/%s/%s' % (pi, '' if ti is None else ti, '' if ni is None else ni) if ni
                                 else ('%d/%d' % (pi, ti) if ti else '%d' % pi))
                if len(parts) >= 3:
                    body.append('f ' + ' '.join(parts))
                    nfaces += 1
    # materials and textures
    mtl_name = os.path.basename(out_base) + '.mtl'
    mtl = ['# from %s' % os.path.basename(path)]
    for mname, info in used_mats.items():
        mtl.append('')
        mtl.append('newmtl %s' % mname)
        mtl.append('Kd %.6f %.6f %.6f' % tuple(info['kd']))
        if info['tex']:
            src = find_texture(info['tex'], os.path.dirname(os.path.abspath(path)), roots, index)
            texname = os.path.basename(src) if src else os.path.basename(info['tex'].replace('\\', '/'))
            if src and copy_textures:
                dst = os.path.join(out_dir, texname)
                if os.path.abspath(src) != os.path.abspath(dst) and not os.path.exists(dst):
                    shutil.copy2(src, dst)
            if not src:
                missing.append(info['tex'])
            mtl.append('map_Kd %s' % texname)
    with open(out_base + '.mtl', 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(mtl) + '\n')
    with open(out_base + '.obj', 'w', encoding='utf-8', newline='\n') as f:
        f.write('# %s, converted from dotXSI by wom_tool.py xsi2obj\n' % os.path.basename(path))
        f.write('mtllib %s\n' % mtl_name)
        f.writelines('v %.6f %.6f %.6f\n' % p for p in vlines)
        f.writelines('vt %.6f %.6f\n' % (t[0], t[1]) for t in vt)
        f.writelines('vn %.6f %.6f %.6f\n' % n for n in vn)
        f.write('\n'.join(body) + '\n')
    return len([b for b in body if b.startswith('o ')]), nfaces, missing


def is_xsi(name):
    return name.lower().endswith('.xsi')


def xsi_folder(folder, out=None, log=print):
    """every .xsi under folder -> out (default <folder>_obj), same subfolders"""
    folder = os.path.abspath(folder)
    out = os.path.abspath(out or folder.rstrip('\\/') + '_obj')
    index = {}
    for dp, dn, fn in os.walk(folder):
        for n in fn:
            if n.lower().endswith(IMAGE_EXT):
                index.setdefault(n.lower(), os.path.join(dp, n))
    files = [os.path.join(dp, n) for dp, dn, fn in os.walk(folder) for n in fn if is_xsi(n)]
    files.sort()
    if not files:
        log('No .xsi files in %s' % folder)
        return
    ok = bad = 0
    missing_all = set()
    for k, p in enumerate(files, 1):
        rel = os.path.relpath(p, folder)
        dst = os.path.join(out, os.path.splitext(rel)[0])
        try:
            objs, faces, missing = xsi2obj(p, dst, roots=[folder], index=index)
            ok += 1
            missing_all.update(missing)
            log('[%d/%d] %s: %d object%s, %d faces%s' % (k, len(files), rel, objs, '' if objs == 1 else 's', faces,
                                                        ('  (texture not found: %s)' % ', '.join(missing)) if missing else ''))
        except Exception as e:
            bad += 1
            log('[%d/%d] %s: NOT converted: %s' % (k, len(files), rel, e))
    log('')
    log('Converted %d of %d .xsi files into %s%s' % (ok, len(files), out, ('; %d failed' % bad) if bad else ''))
    if missing_all:
        log('Textures not found anywhere in the folder: %s' % ', '.join(sorted(missing_all)))

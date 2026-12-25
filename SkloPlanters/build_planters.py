"""Build pottery planter models for the Sklo Planters userpack.

  python build_planters.py <graphics_obj folder> <out folder> [planters.json] [name ...]

graphics_obj = the game models exported with wom_tool.py batch (has .womdata.json files).
Writes <out>/<name>Planter.obj + .mtl for each planter in planters.json; then run
  python wom_tool.py obj2wom <name>Planter.obj -o <name>Planter.wom
The pot and soil come from the game's basil planter (herb cards removed, planters.dds);
the plant is the game's own item model, copied, scaled and turned as planters.json says.
"""
import json, math, os, sys
import numpy as np

def load_mesh(path):
    m = json.load(open(path))['model']['meshes']
    out = []
    for x in m:
        P = np.array([v['pos'] for v in x['verts']], float)
        N = np.array([v['normal'] for v in x['verts']], float)
        U = np.array([v['uv'] for v in x['verts']], float)
        I = np.array(x['indices']).reshape(-1, 3)
        out.append((x['name'], x['materials'][0], P, N, U, I))
    return out

def roty(deg):
    a = math.radians(deg)
    return np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])

UPRIGHT = np.array([[1, 0, 0], [0, 0, -1], [0, 1, 0]], float)  # -Z end -> +Y

def build(gobj, out_dir, cfg, name):
    c = cfg['planters'][name]
    soil = cfg['soil_y']
    pname, pmat, P, N, U, I = load_mesh(os.path.join(gobj, cfg['pot']))[0]
    keep = np.array([t for t in I if U[t, 0].max() < 0.255])  # pot + soil part of the atlas
    sname, smat, SP, SN, SU, SI = load_mesh(os.path.join(gobj, c['source']))[0]
    if c.get('upright'):
        SP = SP @ UPRIGHT.T; SN = SN @ UPRIGHT.T
    if not c.get('keep_y'):
        SP = SP - np.array([0, SP[:, 1].min(), 0])  # lowest point at 0
    sink = c.get('sink', 0.0)
    aP, aN, aU, aI = [], [], [], []
    for sc, rot, dx, dz in c['copies']:
        R = roty(rot)
        off = sum(len(p) for p in aP)
        aP.append((SP * sc) @ R.T + np.array([dx, soil - sink, dz]))
        aN.append(SN @ R.T); aU.append(SU); aI.append(SI + off)
    SP, SN, SU, SI = np.vstack(aP), np.vstack(aN), np.vstack(aU), np.vstack(aI)
    base = name + 'Planter'
    lines = ['# %s: game basil planter pot + %s (%s), built by build_planters.py' % (base, sname, c['source']),
             'mtllib %s.mtl' % base]
    vo = 0
    def emit(oname, mat, P, N, U, T):
        nonlocal vo
        lines.append('o %s' % oname); lines.append('usemtl %s' % mat)
        lines.extend(['v %.6f %.6f %.6f' % tuple(p) for p in P])
        lines.extend(['vt %.6f %.6f' % (u[0], 1 - u[1]) for u in U])
        lines.extend(['vn %.6f %.6f %.6f' % tuple(n) for n in N])
        for t in T:
            a, b, cc = t + 1 + vo
            lines.append('f %d/%d/%d %d/%d/%d %d/%d/%d' % (a, a, a, b, b, b, cc, cc, cc))
        vo += len(P)
    emit('planterPotMesh', pmat['name'], P, N, U, keep)
    emit('%sMesh' % name, smat['name'], SP, SN, SU, SI)
    open(os.path.join(out_dir, base + '.obj'), 'w').write('\n'.join(lines) + '\n')
    def mtl(m):
        return 'newmtl %s\nNs %r\nKd 1 1 1\nKs %r %r %r\nKe 0.0 0.0 0.0\nmap_Kd %s\n' % (
            m['name'], m['shininess'][0], *m['specular'][:3], m['texture'])
    open(os.path.join(out_dir, base + '.mtl'), 'w').write(mtl(pmat) + '\n' + mtl(smat))
    return base, pmat, smat, c

if __name__ == '__main__':
    gobj, out_dir = sys.argv[1], sys.argv[2]
    cfgp = sys.argv[3] if len(sys.argv) > 3 else os.path.join(os.path.dirname(os.path.abspath(__file__)), 'planters.json')
    cfg = json.load(open(cfgp))
    names = sys.argv[4:] or list(cfg['planters'])
    os.makedirs(out_dir, exist_ok=True)
    for n in names:
        base, pmat, smat, c = build(gobj, out_dir, cfg, n)
        print('%-16s %s.obj  textures: %s, %s' % (n, base, pmat['texture'], smat['texture']))

import json,sys,math
import numpy as np
planter_json, plant_json, out_obj, plant_name = sys.argv[1:5]
soil_y=float(sys.argv[5]) if len(sys.argv)>5 else 0.433
d=json.load(open(planter_json))['model']['meshes'][0]
P=np.array([v['pos'] for v in d['verts']]);N=np.array([v['normal'] for v in d['verts']]);U=np.array([v['uv'] for v in d['verts']])
I=np.array(d['indices']).reshape(-1,3)
# keep pot+soil: triangles whose UVs are in the pot area of the atlas (u < 0.255)
keep=[t for t in I if U[t,0].max()<0.255]
s=json.load(open(plant_json))['model']['meshes'][0]
SP=np.array([v['pos'] for v in s['verts']]);SN=np.array([v['normal'] for v in s['verts']]);SU=np.array([v['uv'] for v in s['verts']])
SI=np.array(s['indices']).reshape(-1,3)
copies=[(1.0,0,0.0,0.0),(0.72,130,0.12,0.06),(0.6,250,-0.08,-0.11)]
allP,allN,allU,allI=[],[],[],[]
for sc,rot,dx,dz in copies:
    a=math.radians(rot);R=np.array([[math.cos(a),0,math.sin(a)],[0,1,0],[-math.sin(a),0,math.cos(a)]])
    off=sum(len(p) for p in allP)
    allP.append((SP*sc)@R.T+np.array([dx,soil_y,dz]));allN.append(SN@R.T);allU.append(SU);allI.append(SI+off)
SP=np.vstack(allP);SN=np.vstack(allN);SU=np.vstack(allU);SI=np.vstack(allI)
smat=s['materials'][0]
lines=['# Pottery planter with %s, built from basilPlanter (pot) + %s' % (plant_name, s['name']),
       'mtllib %s' % (out_obj.rsplit('/',1)[-1][:-4]+'.mtl')]
vo=0
def emit(name,mat,P,N,U,T):
    global vo
    lines.append('o %s' % name); lines.append('usemtl %s' % mat)
    for p in P: lines.append('v %.6f %.6f %.6f' % tuple(p))
    for u in U: lines.append('vt %.6f %.6f' % (u[0], 1-u[1]))
    for n in N: lines.append('vn %.6f %.6f %.6f' % tuple(n))
    for t in T:
        a,b,c=(t+1+vo)
        lines.append('f %d/%d/%d %d/%d/%d %d/%d/%d' % (a,a,a,b,b,b,c,c,c))
    vo+=len(P)
emit('planterPotMesh','planterMat',P,N,U,np.array(keep))
emit('%sMesh' % plant_name, smat['name'], SP,SN,SU,SI)
open(out_obj,'w').write('\n'.join(lines)+'\n')
print('pot tris',len(keep),'plant tris',len(SI),'mat',smat)

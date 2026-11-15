"""Overlay compiled VR changes onto the exact supplied TaCZ release; Python 3, no packages."""
from pathlib import Path
import hashlib,json,zipfile
ROOT=Path(__file__).resolve().parent
BASE_SHA256='44d01ee110d9887284aa0843d0f708ad743db319417250f7b617c98e8ed8b364'
base=ROOT/'libs/tacz-base.jar'
assert hashlib.sha256(base.read_bytes()).hexdigest()==BASE_SHA256,'Unexpected TaCZ base: use the supplied 1.0.0-neo1.2.0+mc1.21.1 release'
patch=ROOT/'build/libs/TaCZ-JYVR-Fabric-patch-0.2.0.jar'
out=ROOT/'build/libs/TaCZ-JYVR-Fabric-0.2.0-mc1.21.1.jar'
with zipfile.ZipFile(base) as z: files={n:z.read(n) for n in z.namelist()}
def read_json(data):return json.loads(data.decode('utf-8'))
def encoded(data):return json.dumps(data,ensure_ascii=False,indent=2).encode('utf-8')
original=files.copy()
with zipfile.ZipFile(patch) as z:
    for n in z.namelist():
        if n.endswith('/') or n in ('fabric.mod.json','META-INF/MANIFEST.MF','tacz.accesswidener','jyvr.accesswidener'):continue
        data=z.read(n)
        if n in files and (n.startswith('assets/tacz/lang/') or n=='assets/tacz/sounds.json'):
            merged=read_json(files[n]);merged.update(read_json(data));data=encoded(merged)
        files[n]=data
meta=read_json(files['fabric.mod.json'])
meta['version']='0.2.0'
meta['name']='TaCZ Refabricated + JYVR'
meta['description']='TaCZ Refabricated 1.0.0-neo1.2.0 for Minecraft 1.21.1, with JYVR 0.2.0 Vivecraft integration.'
meta['entrypoints']['main'].append('com.tacz.guns.compat.jyvr.fabric.JYVRFabric')
meta['entrypoints']['client'].append('com.tacz.guns.compat.jyvr.fabric.JYVRFabricClient')
meta['mixins'].append('jyvr.mixins.json')
meta['depends']['fabricloader']='>=0.19.3'
meta['depends']['java']='>=21'
meta.setdefault('suggests',{})['vivecraft']='1.21.1-1.3.15'
files['fabric.mod.json']=encoded(meta)
# Recompiled original mixins remain in the original config; extend its refmap.
ref=read_json(files['tacz.refmap.json']);extra=read_json(files['jyvr.refmap.json'])
ref.setdefault('mappings',{}).update(extra.get('mappings',{}))
for env,mapping in extra.get('data',{}).items():ref.setdefault('data',{}).setdefault(env,{}).update(mapping)
files['tacz.refmap.json']=encoded(ref)
files['META-INF/jyvr-build.json']=encoded({'version':'0.2.0','minecraft':'1.21.1','loader':'0.19.3','base_sha256':BASE_SHA256,'vivecraft_target':'1.21.1-1.3.15-fabric'})
with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as z:
    for n,data in sorted(files.items()):z.writestr(n,data)
changed=[n for n in files if original.get(n)!=files[n]]
(ROOT/'build/integrated-changes.json').write_text(json.dumps(changed,indent=2),encoding='utf-8')
print(out.name,hashlib.sha256(out.read_bytes()).hexdigest(),len(changed),'changed/added entries')

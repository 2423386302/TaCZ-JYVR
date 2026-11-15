from pathlib import Path
import zipfile,struct,json
root=Path(__file__).resolve().parent.parent
base=zipfile.ZipFile(root/'libs/tacz-base.jar')
new=zipfile.ZipFile(root/'build/libs/TaCZ-JYVR-Fabric-0.2.0-mc1.21.1.jar')
def members(data):
    pos=8
    def u2():
        nonlocal pos
        x=struct.unpack_from('>H',data,pos)[0];pos+=2;return x
    n=u2();cp=[None]*n;i=1
    while i<n:
        t=data[pos];pos+=1
        if t==1:
            size=u2();cp[i]=data[pos:pos+size].decode('utf-8',errors='replace');pos+=size
        elif t in (3,4):pos+=4
        elif t in (5,6):pos+=8;i+=1
        elif t in (7,8,16,19,20):pos+=2
        elif t in (9,10,11,12,17,18):pos+=4
        elif t==15:pos+=3
        else:raise ValueError(t)
        i+=1
    pos+=6
    ni=u2();pos+=2*ni
    found=set()
    for kind in ('field','method'):
        for _ in range(u2()):
            access=u2();name=cp[u2()];desc=cp[u2()]
            # Include package access too; base classes may call package helpers.
            if not access&2:found.add((kind,name,desc))
            for _ in range(u2()):
                pos+=2;length=struct.unpack_from('>I',data,pos)[0];pos+=4+length
    return found
missing=[];count=0
for name in new.namelist():
    if name.endswith('.class') and name in base.namelist() and new.read(name)!=base.read(name):
        count+=1
        for m in members(base.read(name))-members(new.read(name)):missing.append((name,m))
assert not missing,missing
meta=json.loads(new.read('fabric.mod.json'))
assert meta['version']=='0.2.0'
assert 'client.JYVRCameraFrameMixin' in json.loads(new.read('jyvr.mixins.json'))['client']
assert meta['id']=='tacz' and meta['depends']['minecraft']==['1.21.1']
assert len(meta['entrypoints']['main'])==2 and 'jyvr.mixins.json' in meta['mixins']
for nested in meta['jars']:assert new.read(nested['file'])==base.read(nested['file'])
for name in base.namelist():
    if name.startswith('assets/tacz/custom/') and not name.endswith('/'):assert new.read(name)==base.read(name),name
assert set(n for n in base.namelist() if n.endswith('/')) <= set(new.namelist()), 'Directory entries are required for default gun-pack export'
assert not any('jyvr/test/' in n or 'jyvr-smoke' in n for n in new.namelist()), 'Test-only code must not ship'
assert 'renderItem' in json.loads(new.read('tacz.refmap.json'))['mappings']['com/tacz/guns/mixin/client/ItemInHandRendererMixin']
assert 'getProjectionMatrix' in json.loads(new.read('jyvr.refmap.json'))['mappings']['com/tacz/guns/mixin/client/JYVRProjectionMixin']
print('PASS integrated release:',count,'replaced classes retain every original accessible member; base gun packs/nested libraries unchanged; metadata/refmaps present')

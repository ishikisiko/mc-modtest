"""把正式地标构件的外露面和整件贴图带到州城网页。"""
import gzip
import io
import struct

import numpy as np
from PIL import Image

PREFIX = 'yuanxian:capital_landmark_'
SKIN = 'assets/yuanxian/textures/block/capital_landmark/'


def add_landmark(resources, city, out, slug, combine):
    """直接读取游戏的页表和烘焙面，不再为网页维护一份造型。"""
    assembly = io.BytesIO(gzip.decompress(resources.read('data/yuanxian/capital_landmark/assembly.bin.gz')))
    data = io.BytesIO(gzip.decompress(resources.read('assets/yuanxian/capital_landmark/mesh.bin.gz')))
    tag,_,regions = struct.unpack('>4sHB',assembly.read(7))
    model,width,height,_ = struct.unpack('>4sHHI',data.read(12))
    if tag != b'YXL2' or model != b'YLM2':
        raise ValueError('州城地标模型格式无效')
    data.seek(16*4,1)  # 未成形材质不进入城镇全景。
    rows = []
    origin = city['blueprint']['landmark']['origin']
    for _ in range(regions):
        name = assembly.read(int.from_bytes(assembly.read(2),'big')).decode()
        _,_,count = struct.unpack('>BBI',assembly.read(6))
        for x,y,z,_,_,_ in struct.iter_unpack('>bbbBHQ',assembly.read(count*14)):
            _,faces = data.read(2)
            block = data.read(faces*6)
            if name != city['region_id']:
                continue
            for code,bounds,u,v in struct.iter_unpack('>BBHH',block):
                direction,plane = divmod(code,5)
                a,h = divmod(bounds>>4,4)
                c,w = divmod(bounds&15,4)
                uv = np.array([(0,0),(h+1,0),(h+1,w+1),(0,w+1)])
                first,second = ((uv+[a,c])*.25).T
                fixed = np.full(4,plane*.25)
                points = np.column_stack(((fixed,first,second),(first,fixed,second),(first,second,fixed))[direction//2])
                points += np.array([x,y,z])+origin
                texture = (uv*4+[u,v])/[width,height]
                light = (.75,.85,.60,1.06,.80,.98)[direction]
                rows.append(np.column_stack((points,texture,np.full(4,light))))
        if rows:
            break
    appearance=Image.open(io.BytesIO(resources.read(SKIN+'atlas.png'))).convert('RGBA')
    path=out/(slug+'.parts.png')
    mesh_path=out/(slug+'.parts.gz')
    native=np.vstack(rows).astype('<f4')
    if combine:
        with Image.open(path) as image:
            other=image.convert('RGBA')
        mesh=np.frombuffer(gzip.decompress(mesh_path.read_bytes()),'<f4').copy().reshape(-1,6)
        width=max(other.width,appearance.width)
        height=other.height+appearance.height
        atlas=Image.new('RGBA',(width,height))
        atlas.paste(other,(0,0))
        atlas.paste(appearance,(0,other.height))
        mesh[:,3:5]*=np.array([other.width/width,other.height/height])
        native[:,3:5]*=np.array([appearance.width/width,appearance.height/height])
        native[:,4]+=other.height/height
        appearance=atlas
        native=np.concatenate((mesh,native))
    appearance.save(path)
    mesh_path.write_bytes(gzip.compress(native.tobytes(),mtime=0))

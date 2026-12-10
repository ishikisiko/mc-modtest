"""把正式地标构件的外露面和整件贴图带到州城网页。"""
import gzip
import io
import struct

import numpy as np
from PIL import Image

PREFIX = 'yuanxian:capital_landmark_'
SKIN = 'assets/yuanxian/textures/block/capital_landmark/'


def cell_surface(state):
    name = state['Name']
    if name == PREFIX+'finish':
        return PREFIX + 'finish/' + state['Properties']['finish']
    if name == PREFIX+'display':
        return PREFIX + 'display/' + state['Properties']['kind']
    return name


def add_landmark(resources, city, out, slug, combine):
    region = city['region_id']
    target = ('donghuang','lingyue').index(region)
    data = gzip.decompress(resources.read('assets/yuanxian/capital_landmark/mesh.bin.gz'))
    if data[:5] != b'YLM1\x02':
        raise ValueError('州城地标模型格式无效')
    cursor = 5
    for kind in range(target+1):
        x0,y0,x1,y1,count = struct.unpack_from('>bbbbH',data,cursor)
        cursor += 6
        rows = []
        for _ in range(count):
            x,y,z,faces = struct.unpack_from('>bbbB',data,cursor)
            cursor += 5  # 跳过游戏内流光遮罩位。
            end = cursor+faces*6
            if kind==target:
                for direction,plane,a,b,c,d in struct.iter_unpack('>6B',data[cursor:end]):
                    axis=direction//2
                    f=plane*.25
                    uv=np.array([(a,c),(b,c),(b,d),(a,d)])*.25
                    first,second=uv.T
                    fixed=np.full(4,f)
                    points=np.column_stack(((fixed,first,second),(first,fixed,second),(first,second,fixed))[axis])
                    points+=np.array([x,y,z])+city['blueprint']['landmark']['origin']
                    local=points[:,:2]-city['blueprint']['landmark']['origin'][:2]
                    texture=(local-[x0,y0])/[x1-x0,y1-y0]
                    light=(.75,.85,.60,1.06,.80,.98)[direction]
                    rows.append(np.column_stack((points,texture,np.full(4,light))))
            cursor=end
    appearance=Image.open(io.BytesIO(resources.read(SKIN+region+'.png'))).convert('RGBA')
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

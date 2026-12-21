"""Generator-owned material textures and bounded vanilla JSON elements."""
from tools import block_relief

def model_elements(boxes):
    result=[]
    for b in boxes:
        x0,y0,z0=b['from'];x1,y1,z1=b['to']
        faces={
            'down':([x0,16-z1,x1,16-z0],y0==0),
            'up':([x0,z0,x1,z1],y1==16),
            'north':([16-x1,16-y1,16-x0,16-y0],z0==0),
            'south':([x0,16-y1,x1,16-y0],z1==16),
            'west':([z0,16-y1,z1,16-y0],x0==0),
            'east':([16-z1,16-y1,16-z0,16-y0],x1==16),
        }
        result.append({'from':b['from'],'to':b['to'],'faces':{side:{'uv':uv,'texture':'#'+b['material'],**({'cullface':side} if boundary else {})} for side,(uv,boundary) in faces.items()}})
    return result

def png_texture(material, spec):
    return block_relief.png(spec['finish'], spec['color'], 'courtyard_' + material)

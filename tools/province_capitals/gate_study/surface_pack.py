"""用同一组营造材面生成 Minecraft 资源包和网页图集，沿用已注册方块。"""
import io
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

import numpy as np
from PIL import Image, ImageChops, ImageOps

TILE_SIZE = 64
ASSETS = 'assets/yuanxian/'
WALLS = ('manor_donghuang_stone', 'manor_donghuang_stone_dark',
         'manor_lingyue_stone', 'manor_lingyue_stone_dark')


def finish_tile(sheet, crop, mean, contrast):
    raw = sheet.crop(crop).resize((TILE_SIZE,TILE_SIZE),Image.Resampling.BOX)
    pixels = np.array(raw,dtype=float)
    pixels = (pixels-pixels.mean(axis=(0,1)))*contrast + mean
    # 将裁切线两侧的同一石面接平，保留纹理内部的砌缝和凿痕。
    for axis in (0,1):
        strip = np.swapaxes(pixels,0,axis)
        middle = (strip[0]+strip[-1])/2
        strip[0] = strip[-1] = middle
        strip[1] = .75*strip[1]+.25*middle
        strip[-2] = .75*strip[-2]+.25*middle
    return Image.fromarray(np.uint8(np.clip(pixels,0,255)))


def png(tile):
    buf=io.BytesIO()
    tile.save(buf,format='PNG')
    return buf.getvalue()


def make_pack(out):
    sheet=Image.open(Path(__file__).with_name('art')/'gate-surfaces.png').convert('RGB')
    sandstone=(0,26,256,240)
    slate=(256,47,512,240)
    tiles={
        WALLS[0]:finish_tile(sheet,sandstone,(158,125,88),.87),
        WALLS[1]:finish_tile(sheet,sandstone,(113,92,72),.65),
        WALLS[2]:finish_tile(sheet,slate,(149,164,158),.94),
        WALLS[3]:finish_tile(sheet,slate,(98,117,120),.74),
        'manor_town_grey_ashlar':finish_tile(sheet,(271,104,498,198),(164,171,161),.69),
        'manor_town_chestnut_frame':finish_tile(sheet,(2,258,254,512),(98,59,41),.78),
        'manor_donghuang_roof':finish_tile(sheet,(291,280,473,441),(54,77,76),.77),
        'manor_lingyue_roof':finish_tile(sheet,(291,280,473,441),(77,91,110),.82),
    }
    files={}
    variants={}
    for name,tile in tiles.items():
        files[f'{ASSETS}textures/block/lord_manors/{name}.png']=png(tile)
        if name not in WALLS:
            continue
        # 同一石种的三种切面共享层高和灰缝宽度，拼接时竖缝自然错开。
        alternates=[ImageChops.offset(tile,22,0),ImageChops.offset(ImageOps.mirror(tile),11,0)]
        variants['yuanxian:'+name]=alternates
        choices=[{'model':'yuanxian:block/'+name}]
        for index,variant in enumerate(alternates,1):
            ref=f'block/gate_study/{name}_{index}'
            files[f'{ASSETS}textures/{ref}.png']=png(variant)
            files[f'{ASSETS}models/{ref}.json']=json.dumps({
                'parent':'minecraft:block/cube_all','textures':{'all':'yuanxian:'+ref}}).encode()
            choices.append({'model':'yuanxian:'+ref})
        files[f'{ASSETS}blockstates/{name}.json']=json.dumps({'variants':{'':choices}}).encode()
    with ZipFile(out/'gate-surfaces.zip','w',ZIP_DEFLATED) as pack:
        meta=json.dumps({'pack':{'pack_format':34,'description':'源仙 · 东荒与灵岳城关材质试样'}},ensure_ascii=False)
        for path,data in {'pack.mcmeta':meta,**files}.items():
            pack.writestr(ZipInfo(path),data,compress_type=ZIP_DEFLATED)
    return files,variants


def vary_masonry(volume, palette, variants, origin):
    """按局部世界坐标为已放置的砌石选图，近景和整城始终选到同一块石面。"""
    added={}
    for name,images in variants.items():
        if name not in palette:continue
        code=palette[name]
        x,y,z=np.where(volume==code)
        # 每层用不同的整数量打散竖缝；坐标包含裁切起点，因此取景大小不影响结果。
        a,b,c=x+origin[0],y+origin[1],z+origin[2]
        pattern=((a*7349 ^ b*9151 ^ c*3571) * 31) % (1+len(images))
        for index,tile in enumerate(images,1):
            tile_id=len(palette)+len(added)+1
            selected=pattern==index
            volume[x[selected],y[selected],z[selected]]=tile_id
            added[tile_id]=tile
    return added

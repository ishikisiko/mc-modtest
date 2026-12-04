#!/usr/bin/env python3
"""生成生产设备的机壳、工具和独立可动部件。"""
import argparse
import json
import random
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
from tools.gen_talisman_assets import Raster, png
from tools.talisman.array_console import bevel, rgb
from tools.workstation_icon_art import PARTS, equipment
from tools.workstation_panel_art import WORKSTATION

OUT = ROOT / 'src/main/resources/assets/yuanxian/textures/gui/sprites/workstation'
MATERIALS = {
    'iron': ('b9b6b0','e2ded2','5b5d60','a7a39e'),
    'bronze': ('c9b79b','f0deba','70604d','b7a68d'),
    'clay': ('d7c4a7','f1dfbf','795747','c7ac91'),
    'wood': ('cfb991','ead7b3','6c503d','bea57e'),
    'slate': ('bab8c5','e1dfeb','565565','a9a7b4'),
    'paper': ('efe5cc','fff3d5','8b755b','e5dbc1'),
}
DARK='38343a'; GOLD='eac691'; RED='a84732'; COPPER='b58556'; TIMBER='91694b'; IVORY='e9d8ad'

def finish(name, palette):
    face, top, shadow, grain = palette
    a=Raster()
    bevel(a,0,0,31,31,face,top,shadow)
    bevel(a,1,1,30,30,face,top,grain)
    rng=random.Random(name)
    strength = 0.36 if name == 'wood' else 0.23
    fiber = tuple(round(base + (dark - base) * strength) for base, dark in zip(rgb(face), rgb(grain)))
    for _ in range(9 if name == 'wood' else 5):
        x, y = rng.randrange(4, 23), rng.randrange(4, 28)
        length = rng.randrange(3, 8) if name == 'wood' else rng.randrange(1, 5)
        a.line((x, y, x + length, y), fill=fiber)
    if name!='paper':
        for x,y in [(2,2),(27,2),(2,27),(27,27)]:
            bevel(a,x,y,x+2,y+2,grain,top,shadow)
            a.point((x+1,y+1),rgb(shadow))
    return a


class Icon(Raster):
    def path(self,coords,color,width=1): self.line(coords,fill=rgb(color),width=width)
    def shape(self,coords,color,edge=DARK): self.polygon(coords,fill=rgb(color),outline=rgb(edge))


def retained_icon(kind):
    a=Icon()
    if kind == 'brush':
        a.path((9,22,25,4),DARK,4);a.path((10,21,25,3),TIMBER,3);a.path((12,19,25,4),GOLD)
        a.shape([(4,29),(6,21),(11,17),(14,20),(11,25)],IVORY);a.shape([(4,29),(6,24),(9,26)],RED,RED)
        a.path((10,19,13,22),COPPER,2)
    else:
        a.shape([(7,4),(22,3),(27,8),(24,28),(6,27),(4,22)],'a29eae')
        a.path((12,10,20,8,16,15,22,15,12,22,15,17,9,16),'524663',2)
        a.path((21,4,25,8,21,8),IVORY)
    return a

def outputs():
    out={}
    meta=(json.dumps({'gui':{'scaling':{'type':'nine_slice','width':32,'height':32,'border':5}}})+'\n').encode()
    for name,palette in MATERIALS.items():
        p=OUT/f'{name}.png';out[p]=png(finish(name,palette));out[p.with_suffix('.png.mcmeta')]=meta
    for name in ('brush', 'rune'):
        out[OUT/f'{name}_part.png']=png(retained_icon(name))
    for name in PARTS:
        out[OUT/f'{name}_part.png']=png(equipment(Raster, name))
    for name, draw in WORKSTATION.items():
        out[OUT/f'{name}.png']=png(draw(Raster))
    return out


if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('--check',action='store_true');args=parser.parse_args()
    stale=[]
    for p,data in outputs().items():
        if not p.is_file() or p.read_bytes()!=data:
            if args.check:stale.append(str(p.relative_to(ROOT)))
            else:p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(data)
    if stale:raise SystemExit('\n'.join(stale))
    print('生产工位 GUI 资源已核对' if args.check else '生产工位 GUI 资源已生成')

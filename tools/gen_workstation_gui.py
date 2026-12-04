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

OUT = ROOT / 'src/main/resources/assets/yuanxian/textures/gui/sprites/workstation'
MATERIALS = {
    'iron': ('b9b6b0','e2ded2','5b5d60','a7a39e'),
    'bronze': ('c9b79b','f0deba','70604d','b7a68d'),
    'clay': ('d7c4a7','f1dfbf','795747','c7ac91'),
    'wood': ('cfb991','ead7b3','6c503d','bea57e'),
    'slate': ('bab8c5','e1dfeb','565565','a9a7b4'),
    'paper': ('efe5cc','fff3d5','8b755b','e5dbc1'),
}
DARK='38343a'; STEEL='727b86'; LIGHT='d1cabe'; COPPER='b58556'; GOLD='eac691'
RED='a84732'; FLAME='e4803d'; AMBER='f5c969'; INK='514339'; TIMBER='91694b'
IVORY='e9d8ad'; BLUE='628d9b'; VIOLET='8a739e'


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
    def box(self,x,y,X,Y,color): self.rectangle((x,y,X,Y),fill=rgb(color))
    def slab(self,x,y,X,Y,face,upper,lower): bevel(self,x,y,X,Y,face,upper,lower)
    def path(self,coords,color,width=1): self.line(coords,fill=rgb(color),width=width)
    def shape(self,coords,color,edge=DARK): self.polygon(coords,fill=rgb(color),outline=rgb(edge))
    def oval(self,box,color,edge=DARK): self.ellipse(box,fill=rgb(color),outline=rgb(edge))


def part(kind):
    a=Icon()
    if kind in ('fire','pot','retort','crucible'):
        if kind in ('fire','retort'):
            a.slab(6,22,26,28,'655850','b49776',DARK)
            a.box(11,23,21,27,'4b3431')
            a.shape([(12,26),(13,23),(16,21),(15,18),(19,22),(20,26)],FLAME,RED)
            a.path((15,26,17,23,18,26),AMBER)
        if kind=='fire':
            a.shape([(7,21),(5,13),(9,7),(23,7),(27,13),(24,21)],COPPER)
            a.oval((8,5,24,10),'967553',DARK);a.slab(11,4,21,6,STEEL,LIGHT,DARK)
            a.box(15,1,18,4,GOLD);a.path((8,12,11,17,22,17,25,12),GOLD)
            a.path((6,11,3,11,4,17,8,18),COPPER,2);a.path((24,10,28,10,27,16,24,17),COPPER,2)
        elif kind=='pot':
            a.shape([(4,14),(6,24),(11,28),(21,28),(26,23),(28,14)],'555e63')
            a.oval((4,11,27,18),'a26d47');a.oval((7,13,24,16),'d4a16a',COPPER)
            a.slab(1,13,5,16,TIMBER,IVORY,DARK);a.slab(27,13,30,16,TIMBER,IVORY,DARK)
            for x in (11,17):a.path((x,10,x-1,8,x+1,5,x+1,3),LIGHT)
            a.path((18,15,26,5),TIMBER,2)
        elif kind=='retort':
            a.shape([(9,20),(7,15),(9,11),(13,8),(13,3),(19,3),(19,8),(23,11),(25,16),(22,21)],'9b9c96')
            a.slab(11,2,20,5,STEEL,LIGHT,DARK);a.path((11,15,13,18,20,18,22,14),GOLD,2)
            a.path((20,9,24,8,26,5,29,5),COPPER,2)
        else:
            a.shape([(3,10),(7,25),(24,25),(28,10)],'67595c');a.oval((3,6,28,14),'875640')
            a.oval((7,9,24,12),FLAME,COPPER);a.slab(9,25,22,28,STEEL,LIGHT,DARK)
            a.path((9,16,12,22,20,22),COPPER)
    elif kind=='hammer':
        a.path((7,26,21,9),DARK,4);a.path((7,26,20,10),TIMBER,3);a.path((8,26,20,11),GOLD)
        a.shape([(12,5),(17,2),(29,12),(25,17),(21,17),(17,12),(12,10)],STEEL)
        a.path((14,6,17,4,27,12),LIGHT,2);a.path((21,15,24,13,27,14),COPPER)
    elif kind=='anvil':
        a.shape([(2,9),(15,9),(15,7),(29,7),(29,14),(21,17),(18,22),(22,25),(24,26),(24,28),(8,28),(8,25),(13,22),(12,17),(6,14)],STEEL)
        a.path((3,10,15,10,17,8,27,8),LIGHT,2);a.box(9,25,23,26,'92969a')
    elif kind=='bellows':
        a.shape([(3,17),(16,6),(23,10),(25,19),(17,25),(5,22)],TIMBER)
        a.shape([(5,16),(16,9),(21,11),(22,17),(16,22),(6,20)],'a56043')
        for i in (0,3,6):a.path((7+i,16-i//2,10+i,19-i//2),GOLD)
        a.shape([(22,11),(29,5),(30,7),(25,16)],STEEL)
    elif kind=='clamp':
        a.slab(3,22,28,27,TIMBER,GOLD,DARK);a.slab(6,10,11,21,STEEL,LIGHT,DARK)
        a.slab(20,11,25,21,STEEL,LIGHT,DARK);a.slab(11,15,20,18,COPPER,GOLD,DARK)
        a.slab(23,18,29,20,STEEL,LIGHT,DARK);a.slab(27,14,29,24,TIMBER,GOLD,DARK)
    elif kind=='spool':
        a.oval((6,3,25,10),TIMBER);a.box(8,8,23,23,'9b6855')
        for y in range(8,22,3):a.path((8,y+1,23,y-1),IVORY,2)
        a.oval((5,21,26,28),TIMBER);a.path((18,23,22,26,28,25),GOLD)
    elif kind=='brush':
        a.path((9,22,25,4),DARK,4);a.path((10,21,25,3),TIMBER,3);a.path((12,19,25,4),GOLD)
        a.shape([(4,29),(6,21),(11,17),(14,20),(11,25)],IVORY);a.shape([(4,29),(6,24),(9,26)],RED,RED)
        a.path((10,19,13,22),COPPER,2)
    elif kind in ('rune','seal'):
        if kind=='seal':
            a.slab(5,18,26,25,COPPER,GOLD,DARK);a.slab(8,14,23,19,STEEL,LIGHT,DARK);a.oval((10,4,21,16),RED)
            a.path((12,7,16,5,18,7),'df9364')
        else:
            a.shape([(7,4),(22,3),(27,8),(24,28),(6,27),(4,22)],'a29eae')
            a.path((12,10,20,8,16,15,22,15,12,22,15,17,9,16),'524663',2)
            a.path((21,4,25,8,21,8),IVORY)
    elif kind in ('drill','condenser','coil'):
        if kind=='drill':
            a.slab(5,3,26,8,STEEL,LIGHT,DARK);a.slab(10,7,21,12,COPPER,GOLD,DARK)
            a.shape([(10,12),(22,12),(18,24),(15,29),(11,21)],STEEL)
            for y in (13,17,21):a.path((12,y+2,19,y-1),LIGHT,2)
        elif kind=='condenser':
            a.slab(4,24,27,28,STEEL,LIGHT,DARK)
            for x in (5,23):a.slab(x,8,x+3,24,COPPER,GOLD,DARK)
            a.shape([(9,17),(15,7),(22,17),(16,25)],BLUE);a.path((15,10,12,17,15,21),'b8d7d7',2)
            a.slab(4,4,27,8,STEEL,LIGHT,DARK)
        else:
            a.slab(12,3,19,29,STEEL,LIGHT,DARK)
            for y in (5,11,17,23):a.slab(5,y,26,y+3,COPPER,GOLD,DARK)
    elif kind=='shuttle':
        a.shape([(2,17),(8,11),(24,9),(30,13),(23,20),(8,23)],TIMBER);a.shape([(9,16),(19,12),(23,14),(12,19)],IVORY)
        a.path((15,16,20,18,26,24,29,23),RED)
    elif kind=='book':
        a.shape([(2,6),(11,5),(16,8),(21,5),(29,6),(28,25),(21,24),(16,27),(10,24),(2,25)],'b79462')
        a.shape([(3,6),(10,6),(15,9),(15,23),(9,21),(3,22)],IVORY);a.shape([(17,9),(22,6),(28,7),(27,22),(22,21),(17,23)],'f6e9c4')
        for y in (11,15):a.path((5,y,10,y,13,y+2),'a98868');a.path((20,y+1,25,y-1),'a98868')
    elif kind=='gear':
        from tools.talisman.array_console import gear
        return gear(Raster)
    else:
        raise ValueError(kind)
    return a


def outputs():
    out={}
    meta=(json.dumps({'gui':{'scaling':{'type':'nine_slice','width':32,'height':32,'border':5}}})+'\n').encode()
    for name,palette in MATERIALS.items():
        p=OUT/f'{name}.png';out[p]=png(finish(name,palette));out[p.with_suffix('.png.mcmeta')]=meta
    for name in ('fire','pot','retort','crucible','hammer','anvil','bellows','clamp','spool','brush','rune','seal','drill','condenser','coil','shuttle','book','gear'):
        out[OUT/f'{name}_part.png']=png(part(name))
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

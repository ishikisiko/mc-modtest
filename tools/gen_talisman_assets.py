#!/usr/bin/env python3
"""制符专属模型/贴图/配方/规则/中文键；--preview 写 ignored reports。"""
from __future__ import annotations
import argparse
import io
import json
from pathlib import Path
import random
import sys
import struct
import zlib

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path: sys.path.insert(0, str(ROOT))
SOURCE = ROOT / 'tools/talisman'
ASSETS = Path('src/main/resources/assets/yuanxian')
DATA = Path('src/main/resources/data/yuanxian')
FACES = ('up','down','north','south','east','west')

def encoded(value): return (json.dumps(value, ensure_ascii=False, indent=2) + '\n').encode()
class Raster:
    """图标和工位像素画共用的 RGBA 画布。"""
    def __init__(self, width=32, height=32):
        self.width, self.height = width, height
        self.rows=[[(0,0,0,0) for _ in range(width)] for _ in range(height)]
    def __setitem__(self,xy,color): self.point(xy,color)
    def point(self,xy,fill):
        x,y=map(int,xy)
        if 0<=x<self.width and 0<=y<self.height: self.rows[y][x]=tuple(fill)+(255,) if len(fill)==3 else tuple(fill)
    def line(self,xy,fill,width=1):
        for k in range(0,len(xy)-2,2):
            x,y,X,Y=xy[k:k+4];steps=max(abs(X-x),abs(Y-y),1)
            for i in range(steps+1):
                px,py=round(x+(X-x)*i/steps),round(y+(Y-y)*i/steps)
                for dx in range(width):
                    for dy in range(width): self.point((px+dx,py+dy),fill)
    def rectangle(self,box,fill=None,outline=None,width=1):
        x,y,X,Y=box
        if fill:
            for v in range(y,Y+1):
                for u in range(x,X+1): self.point((u,v),fill)
        if outline:
            for k in range(width): self.line((x+k,y+k,X-k,y+k,X-k,Y-k,x+k,Y-k,x+k,y+k),outline)
    def polygon(self,points,fill=None,outline=None):
        if fill:
            for y in range(self.height):
                for x in range(self.width):
                    signs=[]
                    for i,(a,b) in enumerate(points):
                        c,d=points[(i+1)%len(points)];signs.append((c-a)*(y-b)-(d-b)*(x-a))
                    if all(v>=0 for v in signs) or all(v<=0 for v in signs):self.point((x,y),fill)
        if outline:
            p=points+[points[0]];self.line(tuple(n for xy in p for n in xy),outline)
    def ellipse(self,box,fill=None,outline=None):
        x,y,X,Y=box;cx,cy=(x+X)/2,(y+Y)/2;rx,ry=(X-x)/2,(Y-y)/2
        for v in range(y,Y+1):
            for u in range(x,X+1):
                distance=((u-cx)/rx)**2+((v-cy)/ry)**2
                if distance<=1:
                    color=outline if outline and distance>.65 else fill
                    if color:self.point((u,v),color)

def png(image):
    def chunk(kind,data):return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
    raw=b''.join(b'\0'+bytes(c for pixel in row for c in pixel) for row in image.rows)
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',image.width,image.height,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b'')

def print_sheet():
    sheet = Raster()
    sheet.rectangle((0, 0, 31, 31), fill=(245, 241, 233), outline=(86, 75, 66))
    sheet.line((1, 29, 1, 1, 30, 1), fill=(255, 251, 243))
    sheet.line((1, 30, 30, 30, 30, 2), fill=(174, 156, 138))
    sheet.line((2, 29, 29, 29, 29, 3), fill=(228, 218, 204))
    for x, y, length in ((6, 9, 2), (15, 7, 1), (20, 15, 3), (10, 18, 1), (7, 24, 2), (23, 25, 1)):
        sheet.line((x, y, x + length, y), fill=(241, 236, 227))
    return sheet

def print_press():
    w, h = 310, 149
    im = Raster(w, h)
    edge, bevel, bronze = (40, 29, 25), (110, 75, 50), (171, 127, 79)
    im.rectangle((1, 0, w - 2, h - 1), fill=edge)
    im.rectangle((0, 1, w - 1, h - 2), fill=edge)
    im.rectangle((2, 2, w - 3, h - 3), fill=(70, 48, 37), outline=bevel)
    rng = random.Random(4202)
    for y in range(4, h - 4):
        x = 4 + rng.randrange(12)
        while x < w - 5:
            length = rng.randrange(3, 22)
            value = rng.choice((-5, -3, 2, 4))
            im.line((x, y, min(x + length, w - 5), y),
                    fill=(70 + value, 48 + value, 37 + value))
            x += length + rng.randrange(3, 18)
    im.line((4, 22, w - 5, 22), fill=(38, 26, 23))
    im.line((4, 23, w - 5, 23), fill=bevel)
    # Platen, bronze transverse rails and the recessed bed under the current talisman.
    im.rectangle((7, 28, 131, 94), fill=(37, 27, 23), outline=(28, 22, 19))
    im.rectangle((9, 30, 129, 92), fill=(81, 60, 45), outline=bevel)
    im.rectangle((14, 35, 63, 85), fill=(38, 31, 28), outline=(140, 103, 70))
    im.rectangle((18, 38, 61, 82), fill=(91, 72, 59), outline=(119, 92, 68))
    for rail_y in (30, 86):
        im.rectangle((10, rail_y, 128, rail_y + 5), fill=(98, 70, 44), outline=edge)
        im.line((12, rail_y+1, 126, rail_y+1), fill=bronze)
        im.line((13, rail_y+2, 125, rail_y+2), fill=(142, 100, 62))
    # The feed and discharge wells sit in a separate wooden tray.
    im.rectangle((5, 108, 304, 145), fill=(59, 43, 34), outline=(41, 30, 26))
    im.line((7, 109, 302, 109), fill=(128, 91, 62))
    im.line((7, 144, 302, 144), fill=(90, 64, 46))
    for x,y in ((5,5),(304,5),(5,143),(304,143),(12,30),(124,30),(12,86),(124,86)):
        im.rectangle((x,y,x+2,y+2),fill=(81, 57, 38))
        im.line((x,y,x+1,y),fill=(207, 165, 105))
        im.point((x+1,y+1),(153, 114, 74))
    return im

def read(name): return json.loads((SOURCE/name).read_text())
def font(size):
    from PIL import ImageFont
    for path in ['/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc','/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc']:
        if Path(path).exists(): return ImageFont.truetype(path,size)
    return ImageFont.load_default()
def texture(kind):
    palettes={'wood':(65,48,36),'copper':(111,82,53),'paper_surface':(227,208,155),'inkwell':(46,47,41)}
    im=Raster(); p=im; base=palettes[kind]
    for y in range(32):
        for x in range(32):
            n=(x*11+y*7+x*y)%11-5
            if kind=='wood': n+=5 if x%7==0 else -4 if x%7==1 else 0
            p[x,y]=tuple(max(0,min(255,c+n)) for c in base)+(255,)
    d=im
    if kind=='copper':
        d.line((1,1,30,1),fill=(180,137,73)); d.line((1,1,1,30),fill=(143,111,66));d.rectangle((12,12,18,18),outline=(78,116,104))
    if kind=='paper_surface':
        d.rectangle((2,2,29,29),outline=(158,58,42));d.line((16,4,12,10,20,13,11,18,19,21,15,28),fill=(158,58,42),width=2)
    return im

# Folded mulberry paper, two-pixel seal strokes and a separate rank binding.
# Each pair of source pixels remains a legible mark in a 16-pixel inventory slot.
SEALS = {
    'lightning': ('ember', ('....###.', '...###..', '..###...', '.######.', '....##..', '...##...', '..##....', '.#......')),
    'snare': ('jade', ('...##...', '.######.', '.#.##.#.', '.######.', '...##...', '.######.', '...##...', '...##...')),
    'ward': ('jade', ('..####..', '.######.', '.##..##.', '.#.++.#.', '.#....#.', '..#..#..', '...##...', '...++...')),
    'home': ('earth', ('...##...', '..####..', '.##..##.', '########', '..#..#..', '..#++#..', '.##++##.', '########')),
    'recall': ('plum', ('..####..', '.##..##.', '.#....#.', '....###.', '...###..', '.#.##...', '#####...', '.###....')),
    'blade': ('slate', ('......##', '.....###', '....##+.', '...##+..', '.###....', '..###...', '.##..#..', '##......')),
    'flame': ('ember', ('....#...', '...##...', '.#.###..', '.#####..', '###++##.', '.##+###.', '..####..', '...##...')),
    'frost': ('slate', ('.#.#..#.', '..###...', '#..#..#.', '.#####..', '...#....', '.#####..', '#..#..#.', '...#....')),
    'repel': ('earth', ('..#..#..', '..##.##.', '...##.##', '#...#..#', '#...#..#', '...##.##', '..##.##.', '..#..#..')),
    'break_shield': ('plum', ('.###.##.', '##.#..##', '#...#.##', '#..#...#', '##..#..#', '.#...###', '..##..#.', '...#....')),
    'break_armor': ('ember', ('##...###', '.##.#...', '####.###', '...##...', '###.####', '..##....', '.##.####', '##......')),
    'iron_skin': ('slate', ('.##..##.', '###..###', '########', '#.####.#', '..#++#..', '..####..', '..####..', '..####..')),
    'poise': ('earth', ('...##...', '..####..', '.##..##.', '..####..', '...##...', '.#.##.#.', '.######.', '########')),
    'unbind': ('plum', ('.###....', '##.##...', '#...#..+', '.#.#..+.', '..+.#.#.', '.+.#...#', '...##.##', '....###.')),
    'heal': ('jade', ('...##...', '...##...', '.######.', '.######.', '...##...', '...##...', '.++.....', '..++++..')),
    'regeneration': ('jade', ('.....###', '....##.#', '.##.###.', '##.###..', '.####...', '...#.++.', '..##++..', '.##.....')),
}
# Paper, ink and accent. The glyph also identifies every form without colour.
SEAL_PALETTES = {
    'ember': ((244,200,124), (142,47,34), (218,103,42)),
    'jade':  ((230,217,162), (32,95,76), (124,160,103)),
    'slate': ((234,224,187), (50,78,110), (98,156,162)),
    'plum':  ((238,204,160), (104,53,87), (176,100,114)),
    'earth': ((236,199,132), (109,64,39), (182,113,43)),
}
RANK_CORD = [(146,68,49), (42,109,85), (155,103,21), (76,76,141), (98,43,69)]

def rank_binding(d, rank):
    d.rectangle((6, 3, 19, 6), fill=RANK_CORD[rank-1])
    for notch in range(rank):
        x = 7 + notch * 2
        d.line((x, 4, x, 5), fill=(255,230,162))

def icon(kind):
    d = Raster()
    edge, shadow, light = (99,67,41), (156,112,64), (255,238,189)
    if kind == 'spiritual_ink':
        d.polygon([(5,15),(10,11),(22,11),(26,16),(26,25),(22,29),(8,28),(4,24)], fill=(52,72,64), outline=(35,45,42))
        d.polygon([(6,18),(12,20),(12,26),(7,24)], fill=(82,112,97))
        d.rectangle((14,20,23,23), fill=(208,180,117))
        d.rectangle((16,20,19,23), fill=(156,53,38))
        d.ellipse((5,10,25,19), fill=(75,42,35), outline=(185,146,86))
        d.ellipse((9,12,21,16), fill=(164,57,39))
        d.line((15,14,25,3), fill=(68,54,38), width=3)
        d.line((17,12,26,3), fill=(211,167,95), width=2)
        d.line((14,16,17,11), fill=(224,117,67), width=2)
        return d
    if kind == 'talisman_paper':
        d.polygon([(3,8),(21,5),(26,25),(7,30)], fill=(200,166,101), outline=edge)
        d.polygon([(7,3),(25,5),(24,27),(5,25)], fill=(230,202,139), outline=shadow)
        d.polygon([(10,2),(23,3),(27,8),(24,25),(7,23)], fill=light, outline=edge)
        d.polygon([(22,3),(27,8),(22,8)], fill=(211,171,99), outline=shadow)
        d.line((10,20,18,21), fill=(228,201,144))
        return d
    palette, glyph = SEALS[kind.removeprefix('talisman_')]
    paper, ink, accent = SEAL_PALETTES[palette]
    d.polygon([(6,1),(22,1),(27,6),(27,28),(24,30),(5,29),(4,26),(4,4)], fill=shadow, outline=edge)
    d.polygon([(6,2),(21,2),(25,6),(25,27),(23,28),(6,27)], fill=paper)
    d.line((6,7,6,25), fill=light)
    d.line((24,8,24,24), fill=shadow)
    d.polygon([(21,2),(26,7),(21,7)], fill=light, outline=shadow)
    rank_binding(d, 1)
    for y, row in enumerate(glyph):
        for x, mark in enumerate(row):
            if mark != '.':
                px, py = 7 + x*2, 8 + y*2
                d.rectangle((px, py, px+1, py+1), fill=ink if mark == '#' else accent)
    d.line((8,25,15,25), fill=accent)
    d.rectangle((19,25,22,27), fill=(157,57,42))
    d.point((21,26), fill=light)
    return d

def outputs():
    rule=read('rules.json');desk=read('desk.json');out={DATA/'talisman/rules.json':encoded({k:v for k,v in rule.items() if k!='names'})}
    sheet = ASSETS / 'textures/gui/sprites/talisman/print_sheet.png'
    out[sheet] = png(print_sheet())
    out[sheet.with_name('print_press.png')] = png(print_press())
    out[sheet.with_suffix('.png.mcmeta')] = encoded({
        'gui': {'scaling': {'type': 'nine_slice', 'width': 32, 'height': 32, 'border': 5}}
    })
    for kind in ('wood','copper','paper_surface','inkwell'): out[ASSETS/f'textures/block/talisman_{kind}.png']=png(texture(kind))
    elements=[{'from':p['from'],'to':p['to'],'faces':{f:{'texture':'#'+p['material']} for f in FACES}} for p in desk['parts']]
    model={'parent':'minecraft:block/block','textures':{k:'yuanxian:block/'+v for k,v in desk['textures'].items()},'elements':elements}
    model['textures']['particle']=model['textures']['wood']
    out[ASSETS/'models/block/talisman_desk.json']=encoded(model)
    out[ASSETS/'blockstates/talisman_desk.json']=encoded({'variants':{'':{'model':'yuanxian:block/talisman_desk'}}})
    out[ASSETS/'models/item/talisman_desk.json']=encoded({'parent':'yuanxian:block/talisman_desk'})
    for kind in rule['names']:
        if kind=='talisman_desk': continue
        out[ASSETS/f'textures/item/{kind}.png']=png(icon(kind))
        out[ASSETS/f'models/item/{kind}.json']=encoded({'parent':'minecraft:item/generated','textures':{'layer0':f'yuanxian:item/{kind}'}})
    variant_names={}
    for index,(realm,label) in enumerate(rule['realms'].items()):
        if index:
            binding = Raster()
            rank_binding(binding, index + 1)
            out[ASSETS/f'textures/item/talisman_binding_{realm}.png'] = png(binding)
        for form in rule['battle']:
            base=f'talisman_{form}'
            variant=base if index==0 else f'{base}_{realm}'
            variant_names[variant]=f"{label}·{rule['names'][base]}"
            if index:
                out[ASSETS/f'models/item/{variant}.json']=encoded({'parent':f'yuanxian:item/{base}', 'textures':{'layer1':f'yuanxian:item/talisman_binding_{realm}'}})
    for name,recipe in read('recipes.json').items(): out[DATA/f'recipe/{name}.json']=encoded(recipe)
    out[DATA/'loot_table/blocks/talisman_desk.json']=encoded({'type':'minecraft:block','pools':[]})
    from tools.talisman import array_assets
    out.update(array_assets.outputs(SOURCE, ASSETS, DATA, encoded))
    # Only new keys are owned here; existing alchemy/forging translations keep their generator.
    for language in ('zh_cn','en_us'):
        langpath=ASSETS/f'lang/{language}.json'; lang=json.loads((ROOT/langpath).read_text())
        for name,label in rule['names'].items(): lang[('block' if name=='talisman_desk' else 'item')+'.yuanxian.'+name]=label
        lang.update({f'item.yuanxian.{item}': name for item,name in variant_names.items()})
        lang.update({'screen.yuanxian.crafting.talisman':'制符','screen.yuanxian.crafting.talisman_awaken':'前往测灵碑觉醒灵根，测定炼丹、炼器与制符天资。','screen.yuanxian.crafting.talisman_footer':'三项天资独立保存。制符案持续按住注灵，松开暂停；同一符式按品质增强。'})
        if language == 'zh_cn':
            lang.update({f'block.yuanxian.{part}': name for part, name in array_assets.PARTS.items()})
        out[langpath]=encoded(lang)
    return out

def preview():
    from PIL import Image, ImageDraw
    target=ROOT/'reports/talisman-preview';target.mkdir(parents=True,exist_ok=True)
    # Exact model cuboids, isometric offline projection; no Minecraft process.
    im=Image.new('RGB',(1440,850),(29,36,33));d=ImageDraw.Draw(im)
    d.text((32,24),'朱纹制符案资源预览',font=font(28),fill=(231,220,185))
    # Reuse the established Minecraft JSON-model rasterizer, including final UV textures and depth.
    if str(ROOT) not in sys.path: sys.path.insert(0,str(ROOT))
    import numpy as np
    from tools.combat_preview import item_model as pim
    from tools.beastgen.preview import Frame, render
    assets=pim.Assets([ROOT/'src/main/resources'],pim.VANILLA_JAR)
    if assets.jar is None:
        # Only the vanilla transform parent is missing in isolated worktrees; exact cuboids/UVs are local.
        model=assets.model_json('yuanxian:block/talisman_desk');model.pop('parent',None)
    else: model=assets.model_json('yuanxian:block/talisman_desk')
    ref='yuanxian:block/talisman_desk'
    resolved=pim.resolve_model(assets,model,ref)
    if resolved.errors or resolved.warnings: raise ValueError(resolved.errors+resolved.warnings)
    quads=[((q.pos-np.array([8,0,8]))/16,q.uv,q.tex,None) for idx,el in enumerate(resolved.elements) for q in pim.element_quads(assets,resolved,el,idx)]
    desk=render(quads,Frame((-1,.9,-1.3),520,560,460,(0,.4,0),ss=2),bg=(29,36,33),body_rot=180)
    desk.save(target/'desk_model.png');im.paste(desk,(10,120))
    # Formal texture assets at enlarged nearest-neighbour resolution.
    for i,kind in enumerate(('talisman_paper','spiritual_ink','talisman_lightning','talisman_snare','talisman_ward','talisman_home','talisman_recall')):
        pic=Image.open(ROOT/ASSETS/f'textures/item/{kind}.png').resize((96,96),Image.Resampling.NEAREST)
        im.paste(pic,(560+i*120,105),pic);d.text((560+i*120,210),read('rules.json')['names'][kind],font=font(18),fill=(220,204,165))
    # Same GUI geometry as TalismanScreen, shown at 2x; a planning/readability check, not runtime evidence.
    ui=Image.new('RGB',(300,238),(235,227,205));u=ImageDraw.Draw(ui)
    u.rectangle((0,0,299,237),outline=(149,128,84));u.text((9,7),'朱纹制符案',font=font(11),fill=(41,61,51))
    for i,label in enumerate(('引雷符','镇步符','护身符','回城符','闪回符')):
        y=30+24*i;u.rectangle((8,y,96,y+20),fill=(225,211,177),outline=(156,121,60));u.text((20,y+3),label,font=font(11),fill=(41,61,51))
    for x,label in ((116,'符纸'),(152,'灵墨'),(262,'成符')):
        u.text((x-2,22),label,font=font(9),fill=(101,117,93));u.rectangle((x-1,33,x+17,51),outline=(156,121,60))
    paper=Image.open(ROOT/ASSETS/'textures/item/talisman_ward.png');ui.paste(paper,(201,31),paper)
    u.text((110,72),'朱纹渐成 · 持续注灵',font=font(11),fill=(41,61,51));u.text((110,86),'冻结资质 90 · 极品  24/40',font=font(10),fill=(101,117,93))
    u.rectangle((110,100,288,103),fill=(193,189,162));u.rectangle((110,100,217,103),fill=(151,79,63))
    u.rectangle((110,111,288,133),fill=(225,211,177),outline=(156,121,60));u.text((126,116),'持续注灵中 · 松开暂停',font=font(11),fill=(41,61,51))
    u.rectangle((0,148,299,237),fill=(29,36,33))
    u.rectangle((0,148,107,198),fill=(235,227,205))
    inventory_texture = assets.read('assets/minecraft/textures/gui/container/inventory.png')
    if inventory_texture is not None:
        inventory = Image.open(io.BytesIO(inventory_texture)).convert('RGBA')
        inventory = inventory.resize((256, 256), Image.Resampling.NEAREST).crop((0, 79, 176, 166))
        ui.paste(inventory, (110, 151), inventory)
    im.paste(ui.resize((600,476),Image.Resampling.NEAREST),(560,285))
    d.text((32,700),'小型木案 / 深铜包边 / 朱纸墨池 / 青金灵光',font=font(19),fill=(204,191,161))
    d.text((32,740),'离线资源与布局自查；游戏光照、手感、多人均未验证。',font=font(18),fill=(163,177,155))
    im.save(target/'contact_sheet.png');ui.save(target/'layout.png')
    (target/'manifest.json').write_bytes(encoded({'source':'generated block model + exact item textures + GUI geometry mockup','runtime':'not_verified','screen':[300,238],'hold':[110,111,178,22]}))
    print(target/'contact_sheet.png')

def main():
    p=argparse.ArgumentParser();p.add_argument('--check',action='store_true');p.add_argument('--preview',action='store_true');args=p.parse_args()
    changed=[]
    for path,data in outputs().items():
        dest=ROOT/path
        if not dest.exists() or dest.read_bytes()!=data:
            changed.append(str(path))
            if not args.check: dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(data)
    if args.check and changed: print('制符资源漂移：\n'+'\n'.join(changed));return 1
    if args.preview: preview()
    print(f'制符资源 {"检查通过" if args.check else "已生成"}');return 0
if __name__=='__main__':raise SystemExit(main())

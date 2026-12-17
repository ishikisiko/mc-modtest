"""街市近景布景人。复用 npcgen 的脸与头发，单独制作工作装、工具和坐姿，整条街共用一张图。"""
from copy import deepcopy
from dataclasses import dataclass
import json
import math

import numpy as np
from PIL import Image

from ..beastgen import cuboid, paint
from ..beastgen.builder import Builder
from . import build, male
from .humanoid import _box, _form, _hash, _mix, _rgb, _tone


@dataclass(frozen=True)
class Look:
    head: str
    jacket: str
    sash: str
    hair: str
    dress: str


# 序号与七城预览的 actors.role 一致。每组依次为行人、摊主、厨子、铁匠、坐客、舟子、脚夫和守卫。
CAST = (
    (Look('m_01_01_a', '416d70', '944330', 'ink', 'traveller'),
     Look('f_novice_03_b_03', 'a64b3b', '57364a', 'brown', 'coat'),
     Look('m_05_03_a', '60526d', '354255', 'grey', 'coat'),
     Look('f_novice_01_a_pants', '698362', '955637', 'ink', 'traveller')),
    (Look('m_04_02_b', '45597b', '653731', 'brown', 'vendor'),
     Look('f_novice_03_d_01', '346962', 'a74937', 'ink', 'tea'),
     Look('m_02_04_b', '7c413b', '273947', 'ink', 'vendor'),
     Look('f_novice_01_b_03', '87445c', '422d39', 'brown', 'vendor'),
     Look('m_05_03_a', '746148', '284547', 'grey', 'tea')),
    (Look('f_novice_02_d_01', 'e0c69c', '346064', 'brown', 'cook'),
     Look('m_03_02_c', 'd9c5a2', '743632', 'ink', 'cook')),
    (Look('m_04_04_b', '54444a', '914631', 'brown', 'smith'),),
    (Look('m_03_05_a', '607681', '603638', 'ink', 'seated'),
     Look('f_novice_02_c_robe', '8f685d', '344960', 'brown', 'seated')),
    (Look('m_02_02_b', '405f78', '835238', 'brown', 'boat'),),
    (Look('m_04_04_b', '76674c', '84402c', 'brown', 'porter'),
     Look('m_01_02_b', '536e6b', '48313b', 'ink', 'porter')),
    (Look('m_02_01_b', '394257', '8d3433', 'ink', 'guard'),),
)
HAIR = {
    'ink': paint.ramp('111321','1d1e2a','292936','353643','4b4f61','686d80','9999aa'),
    'brown': paint.ramp('1e151b','322124','482f2c','5a3a30','724c39','99674d','bc8868'),
    'grey': paint.ramp('302d36','45414a','615e62','787575','969396','b7b4ae','d8cfc1'),
}


def distribute(cast):
    """预览按摊位分批写人，记录顺序不反映远近。优先选附近同业尚未穿过的衣装。"""
    positions = [[] for group in CAST for _ in group]
    for x,_,z,_,_,_,role,_ in cast:
        first = sum(len(group) for group in CAST[:role])
        def separation(index):
            return min(((x-u)**2+(z-v)**2 for u,v in positions[index]), default=math.inf)
        index = max(range(first,first+len(CAST[role])),key=separation)
        positions[index].append((x,z))
        yield index


def figure(look):
    source = build.definition('cultivator_'+look.head)
    source.HAIR = HAIR[look.hair]
    if look.hair == 'brown':
        source.IRIS_TOP,source.IRIS = '#502e22','#bd7845'
    elif look.hair == 'grey':
        source.IRIS_TOP,source.IRIS = '#392c31','#806255'
    reference = source.build_model()
    head_painter = source.painter(reference)
    b = Builder('yuanxian:street_crowd', look=reference.look)
    model = b.model
    model.scale = reference.scale
    heads = male.head_bones(reference)
    for bone in reference.bones:
        if bone.name == 'body':
            b.bone('body','root',at_local=bone.pivot)
        elif bone.name in heads:
            model.bones.append(deepcopy(bone))
    head_cubes = {c.name for _,c in model.cubes()}
    neck = 24-reference.rest_matrices()['head'][1][3]
    style = look.dress
    seated = style == 'seated'
    apron = style in ('vendor','tea','cook','smith')
    long_skirt = look.head.startswith('f_') and style in ('vendor','tea','coat')
    # 肩、腰、膝都依照 32 像素一格建模；围裙不与腰带共面。
    _box(b,'body','coat',-8,24,-5,16,22,10)
    _box(b,'body','collar',-5,45.75,-4.25,10,3,8)
    if look.hair == 'grey':
        _box(b,'head','beard',-2,neck-2.45,-6.85,4,3,2)
    _box(b,'body','belt',-8.5,27,-5.5,17,4,11)
    _box(b,'body','clasp',-2,27.5,-6.3,4,3,1)
    if seated:
        _box(b,'body','lap',-8,21,-6,16,6,12,inflate=.14)
    elif long_skirt and style!='coat':
        _box(b,'body','skirt',-9,8,-5.8,18,19,12)
        _box(b,'body','hemline',-9.5,4.15,-6.2,19,4,13)
        _box(b,'body','streamer',4.5,9.25,-6.5,2,18,1)
    elif not long_skirt:
        _box(b,'body','hem',-8.5,19,-5.4,17,8,11)
    if apron:
        _box(b,'body','apron',-6,13.2,-6.7,12,14,1)
        _box(b,'body','pocket',-5,19,-7.1,7,5,1)
        _box(b,'body','tie',5,21,-7.3,2,8,1)
        if style in ('smith','cook'):
            _box(b,'body','bib',-6,30,-5.3,12,9,1)
    if style == 'traveller':
        _box(b,'body','bag',4,22,-8.25,6,8,5)
        _box(b,'body','flap',3.5,26,-8.75,7,3,5)
    if style == 'guard':
        _box(b,'body','cuirass',-8.5,31,-5.6,17,12,11)
        _box(b,'body','guard_badge',-2,36,-6.15,4,4,1)
        _box(b,'body','scabbard',7.8,10,1,3,24,3)
    if style == 'porter':
        _box(b,'body','parcel',-9,29,-18.5,18,13,12)
        _box(b,'body','lid',-9.5,40,-19,19,3,13)
        for side in (-1,1):
            _box(b,'body','rope_'+str(side),side*5-1,28.75,-19.25,2,15,14)
            _box(b,'body','grip_'+str(side),side*9-1,32,-16,2,3,8)
    if style in ('cook','smith','porter','vendor'):
        _box(b,'head','kerchief',-8.5,neck+9,-8,17,3,16,inflate=.18)
        _box(b,'head','knot',5.5,neck+8,7.8,4,4,3)
        _box(b,'head','ribbon_end',6,neck+3,9,2,6,1)
        if style == 'cook':
            _box(b,'head','cap',-8,neck+12,-8.25,16,4,17)
            _box(b,'head','fold',-6,neck+16,-6,12,1,13)
    elif style == 'boat':
        for i,(width,depth) in enumerate(((28,26),(22,20),(16,16),(10,9))):
            _box(b,'head',f'straw_{i}',-width/2,neck+10.25+2*i,-depth/2,width,2,depth)
    for sign,side in ((-1,'right'),(1,'left')):
        arm, forearm, leg = 'arm_'+side, 'forearm_'+side, 'leg_'+side
        if style == 'porter':
            shoulder, elbow = -12, -72
        elif style=='tea':
            shoulder, elbow = (-7,-60) if sign<0 else (-6,-54)
        elif style=='cook':
            shoulder, elbow = (-5,-35) if sign<0 else (-9,-60)
        elif seated or apron:
            shoulder, elbow = (-8,-56) if sign<0 else (-3,-31)
        else:
            shoulder, elbow = -2,-6
        b.bone(arm,'body',at=(sign*11.5,-44,0),rot=(shoulder,0,-2*sign))
        b.box_local(arm,'sleeve_'+side,(-3.5,-2,-4),(7,12,8))
        if style == 'guard':
            b.box_local(arm,'pauldron_'+side,(-4,-3,-4.5),(8,6,9))
        reach = 6 if style=='porter' else 15 if seated or apron else 0
        if style=='tea':
            reach = 32
        b.bone(forearm,arm,at_local=(0,9,0),rot=(elbow,sign*reach,0))
        b.box_local(forearm,'wrap_'+side,(-3,-1,-3.5),(6,9,7))
        b.box_local(forearm,'cuff_'+side,(-3.5,6,-4),(7,3,8))
        b.box_local(forearm,'hand_'+side,(-2.5,8.5,-2.5),(5,5,5))
        b.bone(leg,'root',at=(sign*3.55,-24,0))
        front = -12 if seated else 0
        if long_skirt and style == 'coat':
            # 行走时两边裙摆跟随各自的膝盖，短打和原地站立的长裙不需要这个分缝。
            left = -9 if sign<0 else 0
            _box(b,leg,'skirt_'+side,left,8.15,-5.8,9,19,12)
            _box(b,leg,'hemline_'+side,left,4.15,-6.2,9,4,13)
            if sign>0:
                _box(b,leg,'streamer',4,9.25,-6.5,2,18,1)
        if seated:
            _box(b,leg,'thigh_'+side,sign*3.55-3.5,14,-15.5,7,7,19)
        _box(b,leg,'trouser_'+side,sign*3.55-3.5,10,front-3.5,7,4 if seated else 15,7)
        _box(b,leg,'gaiter_'+side,sign*3.55-3.5,4,front-4,7,6,8)
        _box(b,leg,'boot_'+side,sign*3.55-3.5,0,front-6,7,4,10)
    if model.problems():
        raise ValueError((look,model.problems()))
    cuboid.pack(model)
    colors = Garment(look)
    face = _tone(male.HEAD_SKIN if look.head.startswith('m_') else source.SKIN,5.5)
    def pixel(t):
        if t.cube not in head_cubes:
            return colors(t)
        original = head_painter(t)
        if t.cube in ('skull','headstudy_skull'):
            return colors.portrait(t,original,face)
        return original
    texels = paint.texels(model,{c.name for _,c in model.cubes()})
    pixels = paint.image(model,pixel,texels)
    # 保留原头型的五官落点和 UV，只在街市模型中把鬓发、刘海、发饰分到不同外层。
    for _,cube in model.cubes():
        name = cube.name
        if name not in head_cubes:
            continue
        if name in ('skull','headstudy_skull') or name.startswith('study_loose_tip_'):
            cube.inflate -= .06
        elif 'fringe' in name:
            x,y,z = cube.origin
            cube.origin = x,y-.14,z
        elif name in ('hair_cap','headstudy_cap'):
            cube.inflate += .025
        elif name in ('hair_back_head','headstudy_back'):
            cube.inflate += .045
        elif name.startswith(('hair_side_','headstudy_side_')):
            cube.inflate += .08
        elif 'wisp' in name or 'temple' in name or name.endswith(('_pin','_crown','_tail_band')):
            cube.inflate += .12
    if seated:
        # 先在标准身高下画五官和交领，再把上身落到凳面。
        body = model.bone('body')
        body.pivot = (0,body.pivot[1]+6,0)
    return model, pixels


class Garment:
    """按衣片位置画压领、袖缘、围裙针脚、扎腿和货箱包角。"""
    def __init__(self, look):
        self.jacket = _rgb(look.jacket)
        self.sash = _rgb(look.sash)
        self.lining = _rgb('e4cfaa')
        self.iron = _rgb('435365')
        self.leather = _rgb('694332')
        self.brass = _rgb('dda95b')
        self.style = look.dress
        self.skin = _rgb('dfa17b' if self.style in ('porter','boat','smith') else 'f2c4a1')
        self.hair = HAIR[look.hair]
        self.elder = look.hair == 'grey'
        self.pants = {'traveller': _rgb('575268'), 'boat': _rgb('806249'),
                      'porter': _rgb('594e49'), 'cook': _rgb('465960')}.get(self.style,_rgb('39404c'))
        self.apron = {'smith':self.leather,'cook':self.sash,'tea':_rgb('b58756')}.get(self.style,_rgb('c1a479'))

    def portrait(self,t,original,face):
        """五官、鬓角仍按原头型取样，脸、耳和露出的手使用同一组肤色。"""
        if t.face != 'NORTH':
            return _mix(self.skin,self.leather,.26 if t.face=='DOWN' else .13)
        x = abs(t.p[0])
        row = int(t.box_hi[1]-t.local[1])
        if row == 1 and x < .95:
            return _mix(self.skin,_rgb('762e2d'),.69)
        if self.elder and (row==0 or (row==1 and x>=4)):
            return self.hair[3 if row==0 else 2]
        if original != face:
            return original
        if row==1 and x>=3:
            return _mix(self.skin,_rgb('da795f'),.34)
        if row==0 or x>=5:
            return _mix(self.skin,self.leather,.13)
        return self.skin

    def __call__(self, t):
        name = t.cube.split('_')[0]
        x,h,z = t.p[0],t.height,t.p[2]
        u,v = int(t.local[0]-t.box_lo[0]),int(t.local[1]-t.box_lo[1])
        base = self.jacket
        light = .07*_form(t) + .06*(_hash(t.u,t.v)-.5)
        if name == 'coat':
            if t.face == 'NORTH':
                down = 46-h
                lapel = abs(x-(3.6-.46*down))
                under = abs(x+(3.6-.46*down))
                if lapel < 1.4 or (down < 8 and under < 1.4):
                    base = self.lining
                elif lapel < 2.6 or (down < 8 and under < 2.6):
                    base = self.sash
                if self.style == 'traveller' and abs(x+.69*(h-36)) < 1.3:
                    base = self.leather
            if h < 33 or h >= 44:
                light -= .14
        elif name == 'hand':
            base = self.skin
            if v==0:
                light -= .17
        elif name == 'collar':
            base = self.lining if t.face=='NORTH' and abs(x)>=3 else self.sash
            light -= .2
        elif name == 'beard':
            base = self.hair[3 if u in (1,3) else 2]
        elif name in ('sleeve','wrap','hem','trouser','skirt','lap','hemline','thigh'):
            if name == 'trouser':
                base = self.pants
            if name == 'skirt':
                base = _mix(self.jacket,self.sash,.28)
            if name == 'hemline':
                base = self.lining if v in (1,3) else self.sash
                if v == 1 and u%4 in (0,1):
                    base = self.brass
            if name == 'wrap' and self.style in ('smith','porter','guard'):
                base = self.leather
            light += (.06,-.05,-.02,.02,-.09,.05)[u%6]
            if v in (0,1):
                light -= .10
            if name == 'hem' and v>=6:
                base = self.sash if v==7 else self.lining
        elif name in ('belt','tie','cuff','kerchief','knot','ribbon','cap','fold','streamer'):
            base = self.sash
            if name == 'cuff' and v==2:
                base = self.lining
            if name in ('kerchief','cap','fold','knot','ribbon') and self.style == 'cook':
                base = _rgb('f1dfbf')
            if name in ('kerchief','belt') and v==0:
                light += .14
        elif name in ('apron','pocket','bib'):
            base = self.apron
            if name=='apron' and (u in (0,11) or v in (11,13)):
                base = self.sash
            elif name=='pocket':
                light -= .15
                if v==0 or (v==4 and u%2==0):
                    base = self.lining
            elif u in (2,3,9):
                light -= .09
        elif name in ('cuirass','pauldron','grip'):
            base = self.iron
            if v%4==3 or u%4==0:
                light -= .24
            elif u%4==2 and v%4==0:
                base = self.brass
        elif name in ('clasp','guard'):
            base = self.brass
            if t.face=='NORTH' and 0<u<3 and v==1:
                base = self.sash
        elif name in ('boot','gaiter','scabbard'):
            base = _rgb('332d31') if name=='boot' else _mix(self.pants,self.leather,.32)
            if name=='boot' and v==3:
                base = _rgb('a58a67')
            if name=='gaiter' and (u+2*v)%8<2:
                base = _mix(self.leather,self.lining,.2)
            if name=='scabbard' and v in (0,4,21):
                base = self.brass
        elif name in ('bag','flap','parcel','lid'):
            base = self.leather if name in ('bag','flap') else _rgb('9f6034')
            if name=='flap' or v%5==0:
                light -= .18
            light += .17*(_hash(u//4,v)-.5)
            if name=='lid' and u in (0,18):
                base = self.iron
        elif name in ('rope','straw'):
            base = _rgb('cf9f61')
            light += .12 if (u+v+int(z))%3==0 else -.06
        shade = (255,237,196) if light>0 else (18,14,24)
        return _mix(base,shade,min(abs(light),1))


def emit(out):
    """坐标、骨骼和 UV 由同一份模型写出。多套工装合进一张图，渲染不逐人切换纹理。"""
    figures = [figure(look) for group in CAST for look in group]
    width = max(m.texture_size[0] for m,_ in figures)
    height = max(m.texture_size[1] for m,_ in figures)
    columns = math.ceil(math.sqrt(len(figures)*height/width))
    atlas = Image.new('RGBA',(width*columns,height*math.ceil(len(figures)/columns)))
    docs = []
    for i,(model,pixels) in enumerate(figures):
        x,y = (i%columns)*width,(i//columns)*height
        atlas.paste(Image.fromarray(np.asarray(pixels,np.uint8)),(x,y))
        for _,cube in model.cubes():
            cube.uv = cube.uv[0]+x,cube.uv[1]+y
        model.texture_size = atlas.size
        docs.append(cuboid.model_json(model))
    assets = out/'assets/yuanxian'
    texture = assets/'textures/entity/street_crowd.png'
    texture.parent.mkdir(parents=True,exist_ok=True)
    atlas.save(texture)
    models = assets/'capital_street/people.json'
    models.parent.mkdir(parents=True,exist_ok=True)
    models.write_text(json.dumps(docs, separators=(',',':'))+'\n')

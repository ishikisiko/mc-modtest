"""灵岳下市按 12-08 体素预览落成 1/64 细木作，柜面和买家站位随预览铺面确定。

盒子、人物、灯笼和双面匾额由 lingyue_preview.py 预先换到城坐标，terrain.scenery 不再把这些盒子铺成整格。
这里从预览柜面中心认出有货铺子的交易格与买家站位，再交给 street_details.install 打包。
药栈、山货行、菜果摊和药市五个摊位没有对应货单，只作陈设。
"""
import math

import numpy as np

from .donghuang_market import counters, open_counters
from .street_details import install
from . import lingyue_gate
from .terrain import PAVE, market_field

FIELD = market_field('lingyue')
# 沿用原先挂牌柜台的货单分配。
STOCK = {'南关面馆': 'noodles', '山茶铺': 'tea', '桂蜜糖画': 'candy', '锦灯坊': 'lamps', '松烟纸墨': 'paper',
         '驿路粮行': 'grain', '竹篾杂货': 'general', '客栈汤面': 'noodles', '泉边茶楼': 'tea', '桥脚茶棚': 'tea',
         '芝麻酥糖': 'candy', '本草书铺': 'paper', '东埠粮仓': 'grain', '南坊米市': 'grain', '行旅杂货': 'general',
         '竹纸灯摊': 'lamps'}


def pave(w, aprons, lanes):
    """预览铺前的浅色石台和下市街面：地表顶格未被道路或建筑换过、上方也空着的列换成灰石板。

    石台只铺脚底与铺面同高的列；街面沿预览路线中线按原宽度铺，不改地形高低。
    """
    stone = w.code(PAVE)
    paved = set()

    def lay(x, z, floor=None):
        top = int(w.ground[z, x])
        if floor is not None and top != floor-1:
            return
        if not w.blocks[top:top+3, z, x].any():
            w.blocks[top, z, x] = stone
            paved.add((x, z))

    for cx, cz, width, depth, angle, floor in aprons.tolist():
        c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
        rx, rz = (abs(c)*width+abs(s)*depth)/2, (abs(s)*width+abs(c)*depth)/2
        for x in range(max(0, math.floor(cx-rx)), min(w.w, math.ceil(cx+rx))):
            for z in range(max(0, math.floor(cz-rz)), min(w.d, math.ceil(cz+rz))):
                dx, dz = x+.5-cx, z+.5-cz
                if abs(c*dx-s*dz) <= width/2 and abs(s*dx+c*dz) <= depth/2:
                    lay(x, z, int(floor))
    for x0, z0, x1, z1, radius in lanes.tolist():
        dx, dz = x1-x0, z1-z0
        length = dx*dx+dz*dz
        for x in range(max(0, math.floor(min(x0, x1)-radius)), min(w.w, math.ceil(max(x0, x1)+radius))):
            for z in range(max(0, math.floor(min(z0, z1)-radius)), min(w.d, math.ceil(max(z0, z1)+radius))):
                t = min(1, max(0, ((x+.5-x0)*dx+(z+.5-z0)*dz)/length))
                if math.hypot(x+.5-x0-t*dx, z+.5-z0-t*dz) <= radius:
                    lay(x, z)
    return len(paved)


def dress(w, cfg, out):
    city = w.city
    w.walkways = getattr(w, 'walkways', {})
    with np.load(FIELD, allow_pickle=False) as data:
        field = {k: data[k] for k in data.files}
    names = field['shops'].tolist()
    wanted = [name for name in names if name in STOCK]
    found = counters(w, field, dict(zip(names, field['floors'].tolist())), wanted)
    missing = [name for name in wanted if name not in found]
    if missing:
        raise ValueError(('预览里找不到这些铺子的柜面', missing))
    shops = [dict(id=STOCK[name], name=name) for name in wanted]
    targets = open_counters(w, [(row, found[row['name']]) for row in shops])
    city['market'] = shops
    city['street_signs'] = [dict(name=title, position=[round(v) for v in position])
                            for title, position in zip(field['signs'].tolist(), field['sign_positions'].tolist())]
    paved = pave(w, field['aprons'], field['lanes'])
    lingyue_gate.fittings(w, field, w.gate_title)
    install(w, field, targets, out)
    city['coverage']['streetscape'].update(paved=paved)

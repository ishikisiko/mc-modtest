"""检查地面图：格式、亮度、起伏、接边、大图的格线，以及几种岩石是否共用同一套岩理。"""
import numpy as np
from PIL import Image

from . import paths

# 名称，数量，亮度，起伏%，透明%，乘色
SPECS = [
    ("short_grass",4,(135,150),(14,20),(62,75),"84a85e"),
    ("gravel",2,(118,134),(14,20),(0,0),None),
    ("mushroom_stem",1,(160,180),(8,14),(0,0),None),
    ("tall_grass_bottom",2,(130,145),(14,20),None,"84a85e"),
    ("tall_grass_top",2,(130,145),(14,20),None,"84a85e"),
    ("fern",2,(120,135),(16,22),None,"84a85e"),
]


FLOWERS = "poppy dandelion orange_tulip red_tulip white_tulip pink_tulip".split()
SMALL = FLOWERS+["red_mushroom","brown_mushroom"]
SPECS.extend((name,1,None,None,None,None) for name in SMALL)
SPECS.extend([
    ("grass_block_side_overlay",3,(140,155),(8,14),(65,80),"84a85e"),
    ("grass_block_top",4,(142,152),[(3.5,5)]*3+[(0,6)],(0,0),"84a85e")
])

WALLS = {
    "stone":((118,132),(9,13)), "andesite":((128,142),(9,13)), "tuff":((102,116),(9,13)),
    "mossy_cobblestone":(None,(9,13)),
    "stone_top":((128,142),(5,8)), "andesite_top":((128,142),(5,8)), "tuff_top":((102,116),(5,8)),
    "mossy_cobblestone_top":(None,(5,8)),
    "moss_block":((92,108),(6,9)), "dirt":((88,104),(7,11)), "coarse_dirt":((82,98),(7,11)),
    "red_mushroom_block":((62,80),(8,13)), "brown_mushroom_block":((105,120),None)
}


def grid_ratio(rgb,axis):
    # 只比较内部三条格线，不把首末行同色的拼缝算进去。
    diff = np.abs(np.diff(rgb,axis=axis)).swapaxes(0,axis)
    cuts = (np.arange(diff.shape[0])+1)%32 == 0
    return diff[cuts].mean()/max(1e-9,diff[~cuts].mean())


def check_walls(problems):
    references={}
    print("大图                      亮度   起伏%  横线比 竖线比   RGB均值      苔%")
    for key,(brightness,cv) in WALLS.items():
        path=paths.file("ground", key+"_wall")
        if not path.exists():
            problems.append(f"{key}: 缺少大图")
            continue
        with Image.open(path) as im:
            if im.size!=(128,128) or im.mode!="RGBA" or im.format!="PNG":
                problems.append(f"{key}: 格式或尺寸")
                continue
            pixels=np.array(im)
        if (pixels[:,:,3]!=255).any():
            problems.append(f"{key}: 透明像素")
        if not np.array_equal(pixels[0],pixels[-1]) or not np.array_equal(pixels[:,0],pixels[:,-1]):
            problems.append(f"{key}: 四边没有闭合")
        rgb=pixels[:,:,:3].astype(float)
        luma=rgb@[.2126,.7152,.0722]
        mean=luma.mean()
        variation=100*luma.std()/mean
        ratios=[grid_ratio(rgb,ax) for ax in (0,1)]
        for label,val,limits in [("亮度",mean,brightness),("起伏",variation,cv)]:
            if limits and not limits[0]<=val<=limits[1]:
                problems.append(f"{key}: {label} {val:.2f} 超出 {limits}")
        if max(ratios)>1.15 or max(grid_ratio(luma,axis) for axis in (0,1))>1.15:
            problems.append(f"{key}: 格线两侧差异超过 1.15 倍")
        coverage="-"
        if key.startswith("mossy"):
            moss=rgb[:,:,1]-rgb[:,:,0]>14
            amount=100*moss.mean()
            coverage=f"{amount:.1f}"
            if not (0<amount<=50 if key.endswith("_top") else 25<=amount<=35):
                problems.append(f"{key}: 苔覆盖 {coverage}%")
        if key.removesuffix("_top") in ("stone","andesite","tuff"):
            top=key.endswith("_top")
            levels,index=np.unique(luma,return_inverse=True)
            if not top and not 5<=len(levels)<=6:
                problems.append(f"{key}: 岩面色阶数 {len(levels)}")
            if not np.array_equal(index,references.setdefault(top,index)):
                problems.append(f"{key}: 跨石种岩理不匹配")
        avg=" ".join(f"{v:3.0f}" for v in rgb.mean((0,1)))
        print(f"{key:23} {mean:6.2f} {variation:6.2f} {ratios[0]:6.3f} {ratios[1]:6.3f}  {avg}  {coverage:>4}")


def names(group, count):
    return [group] if count == 1 else [f"{group}_{i}" for i in range(count)]


def check():
    problems = []
    expected = {n for g,c,*_ in SPECS for n in names(g,c)}
    expected.update(key+"_wall" for key in WALLS)
    extra = {p.stem for p in paths.colors("ground")} - expected
    if extra:
        problems.append(f"多余文件 {sorted(extra)}")
    check_walls(problems)
    for spec in SPECS:
        group,count,mean,cv,alpha,tint = spec
        size = 64 if group.endswith("_bush") else 32
        rim = np.ones((size,size),bool)
        rim[2:-2,2:-2] = False
        reference = None
        for index,name in enumerate(names(group,count)):
            bounds = cv[index] if isinstance(cv,list) else cv
            path = paths.file("ground", name)
            if not path.is_file():
                problems.append(f"{name}: 缺图")
                continue
            with Image.open(path) as image:
                if image.format != "PNG" or image.mode != "RGBA" or image.size != (size,size):
                    problems.append(f"{name}: 格式或尺寸")
                    continue
                pixels = np.array(image)
            a = pixels[:,:,3]
            if not np.isin(a,[0,255]).all() or not a.any():
                problems.append(f"{name}: 透明通道")
                continue
            if tint and (pixels[:,:,:3] != pixels[:,:,:1]).any():
                problems.append(f"{name}: 非中性灰")
            if reference is None:
                reference = pixels[rim]
            elif not np.array_equal(reference,pixels[rim]):
                problems.append(f"{name}: 变体外圈不同")
            if not np.array_equal(pixels[:,0],pixels[:,-1]):
                problems.append(f"{name}: 左右未闭合")
            if group == "grass_block_side_overlay":
                if not a[0].all() or a[13:].any() or not a[:6].all():
                    problems.append(f"{name}: 草檐越界")
            elif group == "tall_grass_top":
                joint = np.array(Image.open(paths.file("ground", name.replace("_top","_bottom"))))[0]
                if not np.array_equal(pixels[-1],joint):
                    problems.append(f"{name}: 芒草断接")
            elif group in SMALL+["short_grass","fern","tall_grass_bottom"]:
                if group in FLOWERS:
                    area = (pixels[:,:,0]>pixels[:,:,1]).mean()*100
                    if not 5<=area<=10:
                        problems.append(f"{name}: 花色面积 {area:.1f}%")
                roots = np.flatnonzero(a[-1])
                if not len(roots) or a[:,[0,-1]].any():
                    problems.append(f"{name}: 未落地或侧缘越界")
                elif group=="short_grass" and not 18<=np.ptp(roots)+1<=24:
                    problems.append(f"{name}: 根幅")
                if group!="tall_grass_bottom" and a[:2].any():
                    problems.append(f"{name}: 顶端留白")
                if group in ("red_mushroom","brown_mushroom") and not 10<=32-np.nonzero(a)[0].min()<=16:
                    problems.append(f"{name}: 菌株高度")
            elif not np.array_equal(pixels[0],pixels[-1]):
                problems.append(f"{name}: 上下未闭合")
            if size == 64 and (a[rim].any() or any(a[y:y+10,x:x+10].any()
                    for y in (0,54) for x in (0,54))):
                problems.append(f"{name}: 丛叶边角")
            rgb = pixels[a>0,:3]
            luma = rgb @ [0.2126,0.7152,0.0722]
            avg = luma.mean()
            contrast = luma.std()/avg*100
            clear = 100*(a==0).mean()
            for label,value,limits in [("亮度",avg,mean),("起伏",contrast,bounds),("透明",clear,alpha)]:
                if limits and not limits[0]<=value<=limits[1]:
                    problems.append(f"{name}: {label} {value:.2f} 超出 {limits}")
    print(f"地面 {len(expected)} 张，其中 {len(WALLS)} 张大图")
    return problems

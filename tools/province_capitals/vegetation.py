"""州城施工区与景观树的作者边界。坐标使用成品蓝图的本地 X,Z。"""
from PIL import Image, ImageDraw
import numpy as np


def enclosed_columns(width, depth, points):
    mask = Image.new('1', (width, depth))
    ImageDraw.Draw(mask).polygon([tuple(p) for p in points], fill=1)
    return np.asarray(mask)


def scenery_boxes(boxes, inside, trunk, crown, *, scale=1):
    """两份盒式研究稿都按树干、树冠顺序记录树；以树根决定保留整棵。"""
    keep_crown = False
    for box in boxes:
        if trunk(box):
            x, _, z, w, _, d = box[:6]
            keep_crown = bool(inside[int((z+d/2)*scale), int((x+w/2)*scale)])
            if keep_crown:
                yield box
        elif crown(box):
            # 有些研究稿已按地块裁掉树干，剩余树冠不导入。
            if keep_crown:
                yield box
        else:
            keep_crown = False
            yield box


def prune_tree_scenery(blocks, palette, ground, inside):
    """整城占格稿只清理林木层。共有 `log` 同时用于栈道，只有棕榈树干入组。"""
    log_codes = [i for i, name in enumerate(palette) if name.startswith('minecraft:') and name.endswith('_log')]
    leaf_codes = [i for i, name in enumerate(palette) if name.endswith('_leaves') or name in ('leaves', 'leafSun')]
    if not leaf_codes:
        return
    stems = {tuple(p) for p in np.argwhere(np.isin(blocks, log_codes))}
    crowns = {tuple(p) for p in np.argwhere(np.isin(blocks, leaf_codes))}
    if 'log' in palette and 'leafSun' in palette:
        # 西漠棕榈为同列的地面木干及冠心；通用木桩不具备该构造。
        wood = palette.index('log')
        for y, z, x in crowns:
            bottom = int(ground[z, x])+1
            if y-bottom >= 6 and np.all(blocks[bottom:y, z, x] == wood):
                stems.update((h, z, x) for h in range(bottom, y))
    snow = palette.index('minecraft:snow·积雪') if 'minecraft:snow·积雪' in palette else -1
    pending = stems | crowns
    while pending:
        group = [pending.pop()]
        for y, z, x in group:
            # 预览树冠允许斜向枝叶（包括棕榈的对角叶片）。
            for dy in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    for dx in (-1, 0, 1):
                        p = y+dy, z+dz, x+dx
                        if p in pending:
                            pending.remove(p)
                            group.append(p)
        roots = [(z,x) for y,z,x in group if (y,z,x) in stems and y <= ground[z,x]+1]
        locations = roots if roots else ((z,x) for _,z,x in group)
        if all(inside[z,x] for z,x in locations):
            continue
        for y,z,x in group:
            blocks[y,z,x] = 0
            if snow >= 0 and y+1 < blocks.shape[0] and blocks[y+1,z,x] == snow:
                blocks[y+1,z,x] = 0

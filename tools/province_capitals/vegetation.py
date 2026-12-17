"""州城施工区与景观树的作者边界。坐标使用成品蓝图的本地 X,Z。"""
from dataclasses import dataclass
import math

from PIL import Image, ImageDraw
import numpy as np


def enclosed_columns(width, depth, points):
    mask = Image.new('1', (width, depth))
    ImageDraw.Draw(mask).polygon([tuple(p) for p in points], fill=1)
    return np.asarray(mask)


@dataclass
class Tree:
    # 和 Volume.blocks 一样按 y,z,x 记坐标。树冠、树干和枝头积雪一起落位。
    roots: list
    cells: dict


def scenery_boxes(boxes, inside, trunk, crown, *, scale=1, trees=None):
    """两份盒式研究稿都按树干、树冠顺序记录树。施工时先单独收集，防止后盖的房屋切树。"""
    tree = None
    for box in boxes:
        if trunk(box):
            x, _, z, w, _, d = box[:6]
            tree = [box] if inside[int((z+d/2)*scale), int((x+w/2)*scale)] else None
            if tree is not None:
                if trees is None:
                    yield box
                else:
                    trees.append(tree)
        elif crown(box):
            if tree is not None:
                if trees is None:
                    yield box
                else:
                    tree.append(box)
        else:
            tree = None
            yield box


def boxed_tree(world, boxes, scale, lift, wood):
    """树干按格心只取一次。沿原稿各团枝叶的位置取椭圆断面，边界不重复采样相邻两格。"""
    x, y, z, w, height, depth = boxes[0][:6]
    root_x, root_z = int((x+w/2)*scale), int((z+depth/2)*scale)
    root_y = round(y)+lift+1
    leaf = world.code(f'minecraft:{wood}_leaves[persistent=true,distance=1,waterlogged=false]')
    log = world.code(f'minecraft:{wood}_log[axis=y]')
    cells = {}
    for x, y, z, w, h, d, *_ in boxes[1:]:
        cx, cz = (x+w/2)*scale, (z+d/2)*scale
        rx, rz = w*scale/2, d*scale/2
        bottom = max(root_y+2, math.floor(y)+lift)
        top = max(bottom+1, round(y+h)+lift)
        for v in range(math.floor(cz-rz), math.ceil(cz+rz)):
            for u in range(math.floor(cx-rx), math.ceil(cx+rx)):
                if ((u+.5-cx)/rx)**2 + ((v+.5-cz)/rz)**2 <= 1:
                    for level in range(bottom, top):
                        cells[level,v,u] = leaf
    if not cells:
        return
    for level in range(root_y, root_y+round(height)):
        cells[level,root_z,root_x] = log
    # 小团枝叶取整后偶尔与主冠分离。这样的点位不留下悬空叶团。
    root = root_y,root_z,root_x
    pending = set(cells)
    pending.remove(root)
    connected = [root]
    for y,z,x in connected:
        for p in ((y+1,z,x),(y-1,z,x),(y,z+1,x),(y,z-1,x),(y,z,x+1),(y,z,x-1)):
            if p in pending:
                pending.remove(p)
                connected.append(p)
    if not pending:
        world.trees.append(Tree([root], cells))


def prune_tree_scenery(blocks, palette, ground, inside):
    """整城占格稿只清理林木层。共有 `log` 同时用于栈道，只有棕榈树干入组。"""
    log_codes = [i for i, name in enumerate(palette) if name.startswith('minecraft:') and name.endswith('_log')]
    leaf_codes = [i for i, name in enumerate(palette) if name.endswith('_leaves') or name in ('leaves', 'leafSun')]
    if not leaf_codes:
        return []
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
    groups = []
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
        roots = [(y,z,x) for y,z,x in group if (y,z,x) in stems and y == ground[z,x]+1]
        if snow >= 0:
            group += [(y+1,z,x) for y,z,x in group if y+1 < blocks.shape[0] and blocks[y+1,z,x] == snow]
        if roots and all(inside[z,x] for _,z,x in roots) and any(p in crowns for p in group):
            groups.append((roots,group))
            continue
        for y,z,x in group:
            blocks[y,z,x] = 0
    return groups


def collect_trees(world, blocks, palette, ground, inside, lookup, lift=0):
    world.trees = []
    for roots, group in prune_tree_scenery(blocks, palette, ground, inside):
        cells = {}
        for y,z,x in group:
            cells[int(y)+lift,int(z),int(x)] = lookup[blocks[y,z,x]]
            blocks[y,z,x] = 0
        world.trees.append(Tree([(int(y)+lift,int(z),int(x)) for y,z,x in roots], cells))


def plant_trees(world, blocked):
    """城墙、道路、院墙和摊架都落成后才种树。任一构件冲突就放弃该株，不按列削枝。"""
    planted = 0
    for tree in world.trees:
        if any(not (0 <= y < world.h and 0 <= z < world.d and 0 <= x < world.w)
               or blocked[y,z,x] or world.blocks[y,z,x] for y,z,x in tree.cells):
            continue
        # 浮岛的草面不在底层高度场中。其他点必须仍落在原地表，且不能在新铺的路上生根。
        if any((y != world.ground[z,x]+1 and world.states[world.blocks[y-1,z,x]] != 'minecraft:grass_block')
               or (hasattr(world, 'street') and world.street[z,x] >= 0)
               for y,z,x in tree.roots):
            continue
        for pos, code in tree.cells.items():
            world.blocks[pos] = code
        planted += 1
    world.city['coverage']['scenery_trees'] = planted

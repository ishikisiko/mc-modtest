"""州城施工区与景观树的作者边界。坐标使用成品蓝图的本地 X,Z。"""
from dataclasses import dataclass
from itertools import product
import math

from PIL import Image, ImageDraw
import numpy as np

from tools.texture_pack import planting


def enclosed_columns(width, depth, points):
    mask = Image.new('1', (width, depth))
    ImageDraw.Draw(mask).polygon([tuple(p) for p in points], fill=1)
    return np.asarray(mask)


@dataclass
class Tree:
    # 和 Volume.blocks 一样按 y,z,x 记坐标。树冠、树干和枝头积雪一起落位。
    roots: list
    cells: dict
    species: str | None = None


FACES = ((1,0,0),(-1,0,0),(0,1,0),(0,-1,0),(0,0,1),(0,0,-1))
NEIGHBOURS = tuple(product((-1,0,1), repeat=3))


def natural_tree(roots, cells):
    """只处理有树根的景观树。原木可以斜接，原版树叶的距离只沿六个面传播。"""
    logs = {p: state for p, state in cells.items() if '_log[' in state}
    leaves = {p: state.partition('[')[0] for p, state in cells.items() if '_leaves' in state}
    if not leaves or not roots or not all(p in logs for p in roots):
        return {}
    # 模型采样、山坡裁切后脱离树干的木格不能充当永久支点。
    wood = list(roots)
    connected = set(wood)
    for y,z,x in wood:
        for dy,dz,dx in NEIGHBOURS:
            p = y+dy,z+dz,x+dx
            if p in logs and p not in connected:
                connected.add(p)
                wood.append(p)
    for p in logs.keys() - connected:
        leaves[p] = next(iter(leaves.values()))
        del logs[p]
    while True:
        queue = sorted(logs)
        distance = dict.fromkeys(queue, 0)
        parent = {}
        for y,z,x in queue:
            for dy,dz,dx in FACES:
                p = y+dy,z+dz,x+dx
                if p in leaves and p not in distance:
                    parent[p] = y,z,x
                    distance[p] = distance[y,z,x]+1
                    queue.append(p)
        # 棕榈等斜生叶片在格角相接，用最短的同种叶枝把它们接回树冠。
        missing = leaves.keys() - distance.keys()
        if missing:
            joined = False
            for y,z,x in sorted(missing):
                for dy,dz,dx in NEIGHBOURS:
                    if (y+dy,z+dz,x+dx) not in distance:
                        continue
                    for p in ((y+dy,z,x), (y+dy,z+dz,x)):
                        if p not in cells and p not in leaves:
                            leaves[p] = leaves[y,z,x]
                            joined = True
                    break
            if joined:
                continue
        farthest = queue[-1]
        if distance[farthest] <= 6:
            break
        # 沿树冠内部的最短路径延长枝干，留下末端六格枝叶，避免整片树梢自行衰减。
        p = farthest
        for _ in range(6):
            p = parent[p]
        branch = []
        while p not in logs:
            branch.append(p)
            p = parent[p]
        for twig in branch:
            logs[twig] = logs[p]
            del leaves[twig]
    if not parent:
        return {}
    result = {p: state for p, state in cells.items() if p not in leaves and p not in logs}
    result.update(logs)
    for p in parent:
        result[p] = f'{leaves[p]}[distance={distance[p]},persistent=false,waterlogged=false]'
    return result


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
    """树根吸附到方格中心后，整冠随树根平移。宽一格的树尖也能覆盖中心采样点。"""
    x, trunk_y, z, w, height, depth = boxes[0][:6]
    anchor_x, anchor_z = (x+w/2)*scale, (z+depth/2)*scale
    root_x, root_z = int(anchor_x), int(anchor_z)
    root_y = round(trunk_y)+lift+1
    leaf = world.code(f'minecraft:{wood}_leaves')
    log = world.code(f'minecraft:{wood}_log[axis=y]')
    cells = {}
    for x, y, z, w, h, d, *_ in boxes[1:]:
        cx = root_x+.5 + ((x+w/2)*scale-anchor_x)
        cz = root_z+.5 + ((z+d/2)*scale-anchor_z)
        rx, rz = w*scale/2, d*scale/2
        bottom = root_y + max(2, round(y-trunk_y))
        top = max(bottom+1, root_y+round(y+h-trunk_y))
        for v in range(math.floor(cz-rz), math.ceil(cz+rz)):
            for u in range(math.floor(cx-rx), math.ceil(cx+rx)):
                if ((u+.5-cx)/rx)**2 + ((v+.5-cz)/rz)**2 <= 1:
                    for level in range(bottom, top):
                        cells[level,v,u] = leaf
    if not cells:
        return
    # 松树的树干和最高一层针叶有时止于同一标高；顶格保留针叶。
    tip = min(root_y+round(height), max(y for y,_,_ in cells))
    for level in range(root_y, tip):
        cells[level,root_z,root_x] = log
    cells[tip,root_z,root_x] = leaf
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
        world.trees.append(Tree([root], cells, wood))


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
        roots = sorted((int(y)+lift, int(z), int(x)) for y,z,x in roots)
        # 棕榈树是西漠单独设计的树形，树干和栈桥共用作者色号；不把它改成南疆榕树。
        if 'leafSun' in palette:
            world.trees.append(Tree(roots, cells))
            continue
        for root in roots:
            kind = world.states[cells[root]].split(':')[1].split('_log')[0]
            world.trees.append(Tree([root], cells, kind))


def scenery_choices(world, tree):
    """整城占格稿和盒式稿给出种植点。雪冠按新树梢重排，避免留在旧树顶的高度。"""
    if not tree.species:
        yield natural_tree(tree.roots, {p: world.states[code] for p, code in tree.cells.items()})
        return
    y, z, x = tree.roots[0]
    snow = next((world.states[c] for c in tree.cells.values() if world.states[c].startswith('minecraft:snow[')), None)
    for variant in planting.candidates(tree.species, (x, y, z), (x, z)):
        cells = {(h, v, u): s for (u, h, v), s in variant.items()}
        if snow:
            tops = {}
            for h, v, u in cells:
                tops[v, u] = max(tops.get((v, u), h), h)
            for (v, u), h in tops.items():
                if '_leaves[' in cells[h, v, u] and (u + v) % 3 == 0:
                    cells[h+1, v, u] = snow
        yield cells


def fits(world, blocked, cells, root_y):
    for (y, z, x), state in cells.items():
        if not (0 < y < world.h and 0 <= z < world.d and 0 <= x < world.w):
            return False
        if blocked[y,z,x] or world.blocks[y,z,x]:
            return False
        if '_log[' not in state and '_wood[' not in state:
            continue
        if y == root_y:
            if y != world.ground[z,x]+1 and world.states[world.blocks[y-1,z,x]] != 'minecraft:grass_block':
                return False
            if hasattr(world, 'street') and world.street[z,x] >= 0:
                return False
        # 同种木料必须与建筑和别的树隔开，避免整树采伐碰到梁柱。
        family = state.partition('[')[0].rsplit('_', 1)[0]
        nearby = world.blocks[y-1:y+2, max(0,z-1):z+2, max(0,x-1):x+2]
        if any(world.states[c].partition('[')[0] in (family + '_log', family + '_wood') for c in np.unique(nearby) if c):
            return False
    return bool(cells)


def plant_trees(world, blocked):
    """城墙、道路、院墙和摊架都落成后才种树。任一构件冲突就换整株或放弃，不按列削枝。"""
    planted = 0
    original = {}
    for tree in world.trees:
        cells = next((shape for shape in scenery_choices(world, tree)
                      if fits(world, blocked, shape, tree.roots[0][0])), None)
        if not cells:
            continue
        for y,z,x in tree.roots:
            world.blocks[y-1,z,x] = world.code('minecraft:dirt')
        for (y,z,x), state in cells.items():
            world.blocks[y,z,x] = world.code(state)
            original[x, y, z] = state
        planted += 1
    planting.settle_canopies(original)
    for (x, y, z), state in original.items():
        if '[distance=' in state:
            world.blocks[y, z, x] = world.code(state)
    world.city['coverage']['scenery_trees'] = planted
    return set(original)

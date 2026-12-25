"""奇观的成片山林。树形与古迹相同，用整格原木分枝；种不下的位置直接略过。"""

from tools.dungeons.components import boxes
from tools.dungeons.geometry import LAND, MATERIAL
from tools.dungeons.trees import silhouette
from tools.lord_manors.geometry import cells

SHRUBS = {MATERIAL[name] for name in ("bush", "fern", "sprig")}
NEARBY = [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2)]


def tree(g, x, y, z, h, kind="red", lean=0):
    g.plantings.append((x, y, z, h, kind, lean))


def pine(g, x, y, z, h, lean=1):
    tree(g, x, y, z, h, "pine", lean)


def plant(g):
    """建筑全部就位后再种，整棵树都不碰构件。先原地试，再挪一两格，仍放不下就缩小树形。"""
    built = cells({"boxes": boxes(g)}).keys()

    def fits(x, y, z, blocks):
        for dx, dy, dz in blocks:
            u, h, v = x + dx, y + dy, z + dz
            if not (g.x0 <= u <= g.x1 and g.z0 <= v <= g.z1 and 0 <= h < g.h) or (u, h, v) in built:
                return False
            at = g.get(u, h, v)
            if at and not (dy < 2 and at in SHRUBS):
                return False
        return True

    grown = 0
    for x, y, z, height, kind, lean in g.plantings:
        roots = [(x + dx, g.soil(x + dx, z + dz), z + dz) for dx, dz in NEARBY]
        roots = [r for r in roots if abs(r[1] - y) <= 2]
        for size in range(height, max(3, height - 5), -1):
            blocks = silhouette(kind, size, lean, f"{g.key}:{x}:{z}")
            root = next((r for r in roots if fits(*r, blocks)), None)
            if root:
                with g.layer(LAND):
                    for (dx, dy, dz), role in blocks.items():
                        g.set(role, root[0] + dx, root[1] + dy, root[2] + dz)
                grown += 1
                break
    g.plantings = []
    return grown

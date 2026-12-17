"""城市按职业分配外观编号。换装不改变编号或站位。"""
import math

# 序号与七城预览的 actors.role 一致。每组依次为行人、摊主、厨子、铁匠、坐客、舟子、脚夫和守卫。
ROLES = (
    ('traveller', 'townswoman', 'scholar', 'walker'),
    ('hawker', 'tea_host', 'merchant', 'stallkeeper', 'tea_seller'),
    ('cook', 'chef'),
    ('smith',),
    ('guest', 'diner'),
    ('boatman',),
    ('carrier', 'porter'),
    ('guard',),
)


def distribute(cast):
    """预览按摊位分批写人，记录顺序不反映远近。优先选附近同业尚未穿过的衣装。"""
    positions = [[] for group in ROLES for _ in group]
    for x, _, z, _, _, _, role, _ in cast:
        if not 0 <= role < len(ROLES):
            raise ValueError(f"未知的街市职业：{role}")
        first = sum(len(group) for group in ROLES[:role])

        def separation(index):
            return min(((x - u)**2 + (z - v)**2 for u, v in positions[index]), default=math.inf)

        index = max(range(first, first + len(ROLES[role])), key=separation)
        positions[index].append((x, z))
        yield index

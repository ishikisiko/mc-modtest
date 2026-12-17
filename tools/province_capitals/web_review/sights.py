"""整城和局部视角复用同一套城内坐标。"""

# 相对地标核心的取景点与相机偏移。沿用 0.200.0 实机复看的角度，避开近处屋檐和山壁。
LANDMARK_VIEWS = {
    'donghuang': ((1, 26, .5), (19, 13, 54)),
    'lingyue': ((1.5, 18, .5), (15, 13, 38)),
    'beiyuan': ((5.5, 9, -.5), (17, 19, 30)),
    'donghai': ((1, 5, 3.5), (7, 25, 23.5)),
    'ximo': ((2.5, 20, 0), (13, 11, 41)),
    'nanjiang': ((2, 22, 1), (21, 19, 50)),
    'moyu': ((2, 16.5, 1), (6, 20, 39)),
}

# 从城外斜看一段墙身和相邻角楼。取景点与 0.204.0 实机复看的城内坐标一致。
WALL_VIEWS = {
    'donghuang': ((70, 20, 430), (15, 8, 24)),
    'lingyue': ((179, 31, 579), (-19.5, 2.5, 26.5)),
    'beiyuan': ((52, 30, 325), (17.5, 9.5, 30.5)),
    'donghai': ((94, 40, 428.5), (18.5, 8.5, 30)),
    'ximo': ((214.5, 51, 39), (-17.5, 8, -30)),
    'nanjiang': ((66, 43.6, 457), (20.5, 8.4, 31.5)),
    'moyu': ((91, 68, 448.5), (20.5, 10, 30)),
}

# 沿店面取景，窄巷的相机落在两排铺面之间，南疆从雨廊下看向柜台。
# 店种、相对第一处同类铺面的取景点、镜头偏移。
MARKET_VIEWS = {
    'donghuang': ('tea', (0, 4, -4), (10, 9, 16)),
    'lingyue': ('candy', (5, 4, 0), (2, 8, 22)),
    'beiyuan': ('noodles', (-2, 3, -9), (-14, 9, 19)),
    'donghai': ('dried_fish', (0, 3, 0), (16, 9, 20)),
    'ximo': ('carpet', (3, 3, -6), (3, 1, 12)),
    'nanjiang': ('bamboo', (0, 2, 0), (4, 0, 12)),
    'moyu': ('ironwork', (5, 3, 0), (1, 4, 17)),
}


def above(point, rise):
    x, y, z = point
    return [x, y + rise, z]


def looking_in(facing, side, rise, distance):
    dx, dz = {'east': (1, 0), 'west': (-1, 0), 'south': (0, 1), 'north': (0, -1)}[facing]
    return [distance * dx + side * dz, rise, distance * dz - side * dx]


def sights(city):
    result = []
    mark = city.get('blueprint', {}).get('landmark')
    if mark:
        target, offset = LANDMARK_VIEWS.get(city['region_id'], ((0, 21, 0), (19, 9, 71)))
        point = [origin + delta for origin, delta in zip(mark['origin'], target)]
        result.append(dict(key='landmark', name=mark['name'], point=point, offset=offset, fov=70))

    if city.get('market'):
        kind, target, offset = MARKET_VIEWS[city['region_id']]
        shop = next(row for row in city['market'] if row['id'] == kind)
        point = [p + delta for p, delta in zip(shop['position'], target)]
        result.append(dict(key='market', name='街市', point=point, offset=offset, fov=62))

    for gate in city.get('city_gates', []):
        name = {'north': '北门', 'south': '南门'}[gate['facing']]
        result.append(dict(key=gate['id'], gate=gate['id'], name=name, point=above(gate['door'], 12),
                           offset=looking_in(gate['facing'], 20, 18, 67)))
    if city.get('town_wall') and city['region_id'] in WALL_VIEWS:
        point, offset = WALL_VIEWS[city['region_id']]
        result.append(dict(key='wall', name='城墙', point=point, offset=offset, fov=48))
    for gate in city.get('water_gates', []):
        x, _, z = gate['center']
        if gate['axis'] == 'x':
            facing = 'east' if x > city['size'][0] / 2 else 'west'
        else:
            facing = 'south' if z > city['size'][2] / 2 else 'north'
        result.append(dict(key='water-' + facing, name=gate['name'], point=above(gate['center'], 7),
                           offset=looking_in(facing, 17, 20, 58)))

    entries = {entry['id']: entry for entry in city['entries']}
    if 'lord_manor' in entries:
        manor = next(b for b in city['buildings'] if b['id'] == 'lord_manor')
        center = [(lo + hi) / 2 for lo, hi in zip(manor['bounds']['min'], manor['bounds']['max'])]
        width = max(manor['size'])
        result.append(dict(key='manor', name='城主府', point=center, fov=56,
                           offset=looking_in(entries['lord_manor']['facing'], .35 * width, .7 * width, width)))
    return result

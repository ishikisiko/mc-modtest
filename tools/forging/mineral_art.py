"""矿物图案、晶簇和化石木。普通矿石复用炼器原有的 16 像素岩面。"""

from tools.ore_textures.generate import overlay, texture


def paint(rows, pattern, palette, x=0, y=0):
    for dy, line in enumerate(pattern):
        for dx, pixel in enumerate(line):
            if pixel != '.':
                rows[y + dy][x + dx] = (*palette[pixel], 255)
    return rows


def wood(end=False):
    palette = [(64, 54, 57), (86, 68, 63), (111, 90, 79), (135, 109, 85), (159, 132, 96)]
    rows = []
    for y in range(16):
        row = []
        for x in range(16):
            if end:
                radius = max(abs(x - 7), abs(y - 8), (abs(x - 7) + abs(y - 8)) * .68)
                shade = (1, 3, 2, 4, 3, 2, 1, 0)[min(7, int(radius))]
            else:
                shade = (1, 2, 0, 3, 2, 1, 2, 3, 0, 1, 3, 2, 1, 0, 2, 3)[x]
                if (x * 17 + y // 5) % 7 == 0:
                    shade = min(4, shade + 1)
            grain = (x * 37 + y * 13 + x * y * 3) % 15 - 7
            row.append(tuple(v + grain for v in palette[shade]) + (255,))
        rows.append(row)
    return rows


def ore(spec, rock):
    colors = dict(zip('smlh', spec['shades'], strict=True))
    if spec['base'] == 'petrified':
        rows = wood()
    elif spec['base'] == 'xuantie':
        rows = texture('xuantie_ore')
    else:
        return overlay(rock[spec['base']], spec['clusters'], colors)
    for cluster in spec['clusters']:
        paint(rows, cluster['pixels'], colors, cluster['x'], cluster['y'])
    return rows


def details(specs, rock):
    def colors(name):
        return dict(zip('smlh', specs[name]['shades'], strict=True))

    frost = paint(overlay(rock['stone'], [], {}), [
        '.........l...l..', '....l.....l..m..', '...mh.....lhm...', '....hlm....h....',
        '....mh...lhm....', '..llmhlllhm.....', '.....mh.mh....l.', '......hlh...lh..',
        '....lhhhlllhm...', '..lhm.h..m......', 'lhm..lh..ml.....', 'm...hm....h.....',
        '...lh..lm..l....', '..hl.....l......', '.lm.......l.....', '.l..............',
    ], colors('cold_iron_ore'))
    bed = paint(overlay(rock['deepslate'], [], {}), [
        '....lhl...lhm.', '...hmmhl.hmms.', '..lms..mhmss..', '.lm..lllm..ml.',
        'hms.lhhllm..hl', 'lm.lhllmmlm.lm', 'ms.hlmssmms.ms', '.m.lms..ss..m.',
        '.lm..mss...lm.', '..mm.....lls..', '...shllmms....', '.....ss.......',
    ], colors('tide_crystal_ore'), 1, 2)
    crystal = []
    for y in range(16):
        row = []
        for x in range(16):
            shade = (2, 3, 2, 2, 1, 1, 2, 1)[x % 8]
            if y > 10:
                shade -= 1
            if y < 2 or (x + y) % 13 == 0:
                shade = min(3, shade + 1)
            row.append((*specs['tide_crystal_ore']['shades'][shade], 255))
        crystal.append(row)
    charged = paint(ore(specs['thunder_sand_ore'], rock), [
        '.........hl.', '........hls.', '.......hls..', '......hls...', '.....hls....',
        '....hlmmmm..', '...hhhhhhls.', '..mms..hls..', '......hls...', '.....hls....',
        '....hls.....', '...hls......', '..hls.......', '.hl.........',
    ], {'s': (67, 41, 77), 'm': (99, 66, 138), 'l': (163, 150, 249), 'h': (255, 253, 222)}, 2, 1)
    heart = paint(wood(True), [
        '...llll....', '..lhhlll...', '.hlhhhllm..', 'hhlllmllmm.', 'hllmmsllmm.',
        'lllmssmlmm.', '.llmssmmmms', '.lllmsmmms.', '..llmmmss..', '...mmsss...',
    ], colors('amber_ore'), 3, 3)
    mother = paint(ore(specs['gengjin_ore'], rock), [
        '....lh.....', '..lhhlll...', '.hlmmmhll..', 'lhmlhhmlmm.', 'hlmhllhmlms',
        'hlmllmlmlms', 'mlmhlmmmlms', '.mlmhhllms.', '..mlllmms..', '...mmss....',
    ], colors('gengjin_ore'), 3, 3)
    return dict(frost_trace=frost, tide_crystal_bed=bed, tide_crystal_ore=crystal,
                thunder_crystal_ore=charged, petrified_log=wood(), petrified_log_end=wood(True),
                amber_heart=heart, gengjin_mother=mother)


def crystal_model():
    elements = []
    for x, z, w, height in [(2, 4, 4, 9), (8, 7, 5, 7), (5, 3, 5, 13), (4, 10, 3, 5)]:
        for offset, bottom, top in [(0, 0, height - 2), (1, height - 2, height)]:
            end = w - offset
            elements.append({'from': [x + offset, bottom, z + offset], 'to': [x + end, top, z + end],
                             'faces': {face: {'texture': '#crystal', 'uv': [0, 14 - top, w, 14 - bottom]}
                                       for face in ['up', 'north', 'east', 'south', 'west', 'down']}})
    return {'parent': 'minecraft:block/block', 'textures': {'particle': '#crystal',
            'crystal': 'yuanxian:block/tide_crystal_ore'}, 'elements': elements}

import base64
import gzip
import json
import struct
import unittest
from pathlib import Path

import numpy as np

from tools.province_capitals.vegetation import enclosed_columns, prune_tree_scenery, scenery_boxes
from tools.worldplan.decoration import encode_columns
from province_capitals.game.capital_vegetation import protect_columns

ROOT = Path(__file__).resolve().parents[2]


class PerimeterVegetationTest(unittest.TestCase):
    def test_tree_root_keeps_or_removes_the_whole_box_group(self):
        inside = enclosed_columns(16, 16, [(2, 2), (8, 2), (8, 12), (2, 12)])
        exterior_trunk = (10, 1, 4, 1, 6, 1, 'trunk')
        exterior_crown = (7, 4, 3, 5, 3, 4, 'crown')  # 一部分伸入城内
        inner_trunk = (7, 1, 8, 1, 6, 1, 'trunk')
        inner_crown = (5, 4, 7, 5, 3, 4, 'crown')
        bridge_post = (10, 1, 5, 1, 6, 1, 'bridge')
        self.assertEqual([bridge_post, inner_trunk, inner_crown], list(scenery_boxes(
            [exterior_trunk, exterior_crown, bridge_post, inner_trunk, inner_crown], inside,
            lambda b: b[-1] == 'trunk', lambda b: b[-1] == 'crown')))

    def test_voxel_scenery_preserves_pier_and_inner_tree(self):
        inside = enclosed_columns(32, 16, [(2, 2), (12, 2), (12, 12), (2, 12)])
        ground = np.ones((16, 32), np.int16)
        blocks = np.zeros((16, 16, 32), np.uint8)
        palette = ['air', 'log', 'leaves', 'leafSun', 'minecraft:snow·积雪']
        blocks[2:9, 7, 27] = 1  # 栈桥桩与棕榈共用作者色号
        for x in (10, 20):
            blocks[2:9, 7, x] = 1
            blocks[9, 7, x-2:x+3] = 2
            blocks[9, 7, x+3] = 3
            blocks[10, 7, x] = 4
        prune_tree_scenery(blocks, palette, ground, inside)
        self.assertEqual(7, np.count_nonzero(blocks[:, 7, 27]))
        self.assertEqual(7, np.count_nonzero(blocks[2:9, 7, 10]))
        self.assertEqual(0, np.count_nonzero(blocks[:, 7, 18:24]))
        self.assertEqual(4, blocks[10, 7, 10])

    def test_final_occupation_includes_road_air_and_buildings_but_not_open_grass(self):
        inside = np.zeros((16, 16), bool)
        inside[2, 5] = True
        tile = {'x': 0, 'z': 0}
        blocks = {(2, 60, 0): ('minecraft:grass_block',),
                  (3, 60, 0): ('minecraft:stone_bricks',),
                  (4, 63, 0): ('minecraft:air',),
                  (5, 59, 0): ('minecraft:stone',),
                  (6, 68, 0): ('minecraft:oak_log',),
                  (7, 60, 0): ('minecraft:mud',),
                  (8, 60, 0): ('minecraft:deepslate',)}
        actual = protect_columns(inside, 'minecraft:deepslate', lambda x,z: 60, [(tile, None, blocks, None)])
        self.assertEqual({(0, 3), (0, 4), (0, 6), (2, 5)}, set(map(tuple, np.argwhere(actual))))
        self.assertEqual((1 << 3) | (1 << 4) | (1 << 6), gzip.decompress(base64.b64decode(encode_columns(actual)))[0])
        self.assertEqual(0, inside[:1].sum())

    def test_all_current_sect_forms_exclude_tree_trunks_and_saplings(self):
        root = ROOT/'blueprints/sects'
        for row in json.loads((root/'catalog.json').read_text())['layouts']:
            path = root/row['source']
            spec = json.loads(path.read_bytes())
            self.assertEqual([], spec['tiles'], spec['id'])
            palette = [m['state'].split('[')[0] for m in spec['form']['materials']]
            runs = gzip.decompress(path.with_name('form.bin.gz').read_bytes())
            used = {palette[i] for _,_,_,_,i in struct.iter_unpack('<5H', runs)}
            self.assertFalse(any(s.endswith(('_log','_sapling','propagule')) or s=='minecraft:bamboo' for s in used), spec['id'])
            self.assertLessEqual({s for s in used if s.endswith('_leaves')}, {'minecraft:azalea_leaves'}, spec['id'])

"""城门裁片必须沿用整城的页地址，保留同一格里的斜面和招牌。"""
import gzip
import json
from pathlib import Path
import struct
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from PIL import Image

from province_capitals.web_review.local import road_views, street_digest
from province_capitals.web_review.street import export_street, record_cell
from runtime_resources.read import DirectoryResources
from tools.release_resources import ReleaseResources


class RoadReviewTest(unittest.TestCase):
    def test_street_views_include_both_approaches_and_keep_grade_separate_from_turns(self):
        road = dict(points=[[5, 12, 8], [4, 12, 8], [3, 12, 8], [2, 13, 8], [2, 13, 9]])
        views, stats = road_views(road)
        self.assertEqual([v['point'] for v in views], [[5.5, 13, 8.5], [3.5, 13, 8.5], [2.5, 14, 9.5]])
        self.assertEqual(stats, dict(points=5, grade_changes=1, turns=1))
        self.assertEqual(len(road_views(dict(points=road['points'][:2]))[0]), 2)

    def test_changed_house_path_invalidates_review_even_with_same_tiles(self):
        city = dict(roads=[], access_paths=[dict(points=[[4, 13, 8]])])
        changed = json.loads(json.dumps(city))
        changed['access_paths'][0]['points'][0][1] += 1
        self.assertNotEqual(street_digest(city), street_digest(changed))


class ReleaseTest(unittest.TestCase):
    def test_split_bundle_reads_like_one_jar(self):
        with TemporaryDirectory() as temp:
            root = Path(temp)
            content = root / 'config/yuanxian/content'
            for folder in (root / 'mods', content):
                folder.mkdir(parents=True)
            for path, name in ((root / 'mods/yuanxian-9.9.9.jar', 'a.json'), (content / 'world.zip', 'b.json')):
                with ZipFile(path, 'w') as archive:
                    archive.writestr(name, name)
            with ReleaseResources(root) as release:
                self.assertEqual('yuanxian-9.9.9.jar', release.name)
                self.assertEqual([b'a.json', b'b.json'], [release.read(name) for name in ('a.json', 'b.json')])
                with self.assertRaises(FileNotFoundError):
                    release.read('c.json')
            with ReleaseResources(root / 'mods/yuanxian-9.9.9.jar') as single:
                self.assertEqual(b'a.json', single.read('a.json'))


class TownPreviewTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.resources = DirectoryResources(self.root)
        self.city = {'region_id': 'test', 'size': [64, 32, 64],
                     'coverage': {'streetscape': {'blocks': 2, 'pages': 1}}}
        self.state = {'Name': 'yuanxian:capital_street_test', 'Properties': {'page': '0'}}
        self.cells = {}
        record_cell(self.cells, self.state, 19, 8, 34, x0=11, z0=29)
        self.mesh = self.root / 'assets/yuanxian/capital_street/test.bin.gz'
        self.mesh.parent.mkdir(parents=True)
        atlas = self.root / 'assets/yuanxian/textures/block/capital_street/test.png'
        atlas.parent.mkdir(parents=True)
        Image.new('RGB', (640, 640)).save(atlas)

    def write_mesh(self, part):
        # 第 0 格在裁片外。第 35 格对应 (19 % 16, 34 % 16)，裁剪后在 (8, 5)。
        parts = [b''] * 256
        parts[0] = struct.pack('>6BH', 0, 0, 0, 64, 64, 64, 1024)
        parts[35] = part
        header = struct.pack('>4sI256I', b'YXM1', len(parts), *map(len, parts))
        self.mesh.write_bytes(gzip.compress(header + b''.join(parts)))

    def test_mixed_geometry_in_translated_crop(self):
        # 五边形朝南，拆为一个四边形和一个末点重复的三角形。
        ring = [(0, 0, 0), (192, 0, 48), (192, 96, 48), (96, 192, 24), (0, 96, 0)]
        polygon = struct.pack('>6BH', 5, 0, 0, 0, 0, 0, 7) + b''.join(map(bytes, ring))
        sign = struct.pack('>6BH4B', 0, 0, 0, 8, 16, 32, 1539, 1, 2, 200, 255)
        self.write_mesh(polygon + sign)
        meta = export_street(self.resources, self.city, self.cells, self.root, crop_name='gate')
        self.assertEqual(meta, {'cells': 1, 'boxes': 1, 'slantedQuads': 2})
        raw = gzip.decompress((self.root / 'gate.street.gz').read_bytes())
        self.assertEqual(struct.unpack_from('<14H', raw),
                         (8, 8, 5, 1539, 0, 0, 0, 8, 16, 32, 1, 2, 200, 255))
        vertices = list(struct.iter_unpack('<6f', raw[28:]))
        expected = [(512+x/3, 512+y/3, 320+z/3, 7*8+5, x*85, y*85) for x,y,z in ring]
        self.assertEqual(vertices, [expected[i] for i in (0, 1, 2, 3, 0, 3, 4, 4)])
        with self.assertRaisesRegex(ValueError, '占格数量'):
            export_street(self.resources, self.city, self.cells, self.root)

    def test_truncated_polygon_cannot_read_the_next_cell(self):
        self.write_mesh(struct.pack('>6BH', 3, 0, 0, 0, 0, 0, 7) + bytes(8))
        with self.assertRaisesRegex(ValueError, '斜面记录无效'):
            export_street(self.resources, self.city, self.cells, self.root, crop_name='gate')

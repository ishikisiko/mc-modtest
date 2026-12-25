from contextlib import closing
import gzip
import io
import json
from pathlib import Path
import sqlite3
import struct
import tempfile
import unittest
import zipfile
from PIL import Image

from tools.runtime_resources.pack import (CONFIG, decode_records, encode_records, encoded,
                                         pack, png_recompress, valid_path)
from tools.yxbuild.architecture import Catalog
from tools.runtime_resources.archive import compact
from tools.yxbuild.files import sha
from tools.yxbuild.receipts import checked_entries


class RuntimeResourcesTest(unittest.TestCase):
    def test_incremental_jar_is_byte_identical_and_recovers_from_a_bad_deflate_record(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cold, hot = root / 'cold.jar', root / 'hot.jar'
            db = root / 'compressed.sqlite'

            def assemble(path, files, method):
                with zipfile.ZipFile(path, 'w') as out:
                    for name, data in files.items():
                        out.writestr(zipfile.ZipInfo(name), data, compress_type=method, compresslevel=9)

            content = {'META-INF/': b'', 'META-INF/MANIFEST.MF': b'Manifest-Version: 1.0\r\n',
                       'model.json': b'unchanged' * 1000, 'change.class': b'first', 'removed': b'obsolete'}
            assemble(hot, content, zipfile.ZIP_STORED)
            compact(hot, cache_path=db, gradle=True)
            del content['removed']
            content.update({'change.class': b'other', '新文件.txt': b'unchanged' * 1000})
            assemble(hot, content, zipfile.ZIP_STORED)
            receipt = root / 'reports/verified.json'
            stats = compact(hot, cache_path=db, gradle=True, receipt=receipt)
            self.assertEqual(json.loads(receipt.read_bytes()), dict(sha256=sha(hot), entries=checked_entries(hot)))
            self.assertEqual(1, stats['misses']['deflate'])
            self.assertEqual(4, stats['hits']['deflate'])
            assemble(cold, content, zipfile.ZIP_DEFLATED)
            self.assertEqual(cold.read_bytes(), hot.read_bytes())
            with closing(sqlite3.connect(db)) as con, con:
                con.execute("UPDATE objects SET value=x'00'")
            assemble(hot, content, zipfile.ZIP_STORED)
            self.assertGreater(compact(hot, cache_path=db, gradle=True)['corrupt'], 0)
            self.assertEqual(cold.read_bytes(), hot.read_bytes())

    def test_materials_glass_and_lettering_reuse_the_same_bounds(self):
        catalog = Catalog(dict(marker_role="books", textures=["yuanxian:block/book"]))
        palette = {
            "wood": dict(opaque=True, texture="yuanxian:block/wood", layer="solid"),
            "glass": dict(opaque=False, texture="yuanxian:block/glass", layer="translucent"),
            "sign": dict(opaque=True, texture="yuanxian:block/wood", layer="solid",
                         sides={"north": "glyph:plaque:灵"}, rotate_top=True)
        }
        glyphs = {"glyph:plaque:灵": dict(texture="yuanxian:block/quarters/signs", rect=[8, 8, 64, 64, 160, 80])}
        box = [0, 0, 4, 16, 16, 12]
        for role in palette:
            catalog.model([[*box, role]], palette, glyphs, particle=None)
        self.assertEqual([tuple(box)], list(catalog.bounds))
        wood, glass, sign = catalog.models
        self.assertEqual(wood[1], glass[1])
        self.assertNotEqual(wood[2], glass[2])
        self.assertEqual(3, len(sign[1::2]))
        self.assertTrue(any(len(f) == 8 and f[-1] == 180 for f in catalog.finishes))
        self.assertIn((catalog.textures["yuanxian:block/quarters/signs"], "solid", 0, .8, 1.6, 7.2, 14.4, 0),
                      catalog.finishes)
        self.assertEqual(catalog.volume([box]), catalog.volume([box, box]))
        with self.assertRaises(ValueError):
            catalog.volume([[0, 0, 0, 17, 1, 1]])

    def test_counter_particle_uses_visible_wood_instead_of_hidden_lining(self):
        catalog = Catalog(dict(marker_role="books"))
        palette = {name: dict(opaque=True, texture="yuanxian:block/" + name, layer="solid")
                   for name in ("lining", "wood")}
        shape = [[2, 2, 2, 14, 14, 14, "lining"], [0, 0, 0, 16, 16, 16, "wood"]]
        row = dict(boxes=shape, collision=[], occlusion=[], translucent={})
        catalog.profile(row, palette, {}, mesh=None, family="quarters")
        self.assertEqual(catalog.textures["yuanxian:block/wood"], next(iter(catalog.models))[0])

    def test_book_rows_remain_parameters_and_do_not_create_a_static_mesh(self):
        catalog = Catalog(dict(marker_role="books", textures=["yuanxian:block/book"]))
        box = [0, 1, 2, 3, 4, 5]
        row = dict(boxes=[[*box, "books", 0, -8]], collision=[], occlusion=[], translucent={})
        catalog.profile(row, {}, {}, mesh=None, family="qianji")
        self.assertEqual([[*box, 0, -8]], row["books"])
        self.assertEqual([], list(catalog.bases))
        self.assertEqual([(0,)], list(catalog.models))

    def test_binary_roundtrip_and_malformed_lengths(self):
        values=[b'',gzip.compress(b'NBT payload',mtime=0),b'\x00\xff']
        blob=encode_records(values);self.assertEqual(values,decode_records(blob,1024))
        for broken in [b'',b'BAD!'+blob[4:],blob[:-1],blob+b'X',b'MVRB\x01'+struct.pack('>I',5000)]:
            with self.assertRaises(ValueError):decode_records(broken,1024)
        with self.assertRaises(ValueError):decode_records(blob,1)

    def test_path_validation_rejects_traversal_and_namespaces(self):
        self.assertTrue(valid_path('assets/yuanxian/models/block/a.json'))
        for value in ['', '/absolute','../escape','a//b','a/../b','a/./b','a\\b','a:b']:
            self.assertFalse(valid_path(value),value)

    def test_png_recompression_preserves_pixels_and_metadata(self):
        image=Image.new('RGBA',(32,32),(10,20,30,40));out=io.BytesIO();image.save(out,format='PNG',compress_level=0)
        blob=out.getvalue();fresh=png_recompress(blob)
        self.assertLess(len(fresh),len(blob));self.assertEqual(image.tobytes(),Image.open(io.BytesIO(fresh)).tobytes())
        self.assertEqual(fresh,png_recompress(fresh))
        with self.assertRaises(ValueError):png_recompress(blob[:-1])

    def test_catalog_is_stored_once_alongside_regular_grouped_models_and_structures(self):
        with tempfile.TemporaryDirectory()as tmp:
            root=Path(tmp);cfg=json.loads(CONFIG.read_text());cfg.update(png_recompress=False)
            config=root/'rules.json';config.write_bytes(encoded(cfg))
            def write(name,value):
                f=root/name;f.parent.mkdir(parents=True,exist_ok=True);f.write_bytes(value)
            catalog = 'data/yuanxian/architecture/catalog.json'
            original = encoded(dict(schema=1, families={}))
            write(catalog, original)
            write('assets/yuanxian/models/equipment/probe.obj',b'mtllib probe.mtl\nv 0 0 0\n')
            write('assets/yuanxian/models/equipment/probe.mtl',b'newmtl material\n')
            write('assets/yuanxian/models/item/other.json',b'{ "parent": "minecraft:item/generated" }\n')
            raw=gzip.compress(b'original structure bytes',mtime=0);write('data/yuanxian/structure/sample.nbt',raw)
            result=pack(root,config_path=config)
            self.assertEqual(4,result['logical_files'])
            self.assertEqual(3,result['other_model_resources'])
            self.assertFalse((root/'data/yuanxian/structure/sample.nbt').exists())
            self.assertEqual(original, (root/catalog).read_bytes())
            self.assertTrue((root/'yuanxian_packed/manifest.json').exists());self.assertTrue((root/'yuanxian_packed/rules.json').exists())
            from tools.runtime_resources.read import DirectoryResources
            reader=DirectoryResources(root)
            self.assertEqual(raw,reader.read('data/yuanxian/structure/sample.nbt'))
            self.assertNotIn(catalog, reader.entries)
            self.assertEqual(b'mtllib probe.mtl\nv 0 0 0\n',reader.read('assets/yuanxian/models/equipment/probe.obj'))
            self.assertEqual(b'{ "parent": "minecraft:item/generated" }\n',reader.read('assets/yuanxian/models/item/other.json'))

    def test_archive_normalization_preserves_payloads_and_chooses_smaller_group_storage(self):
        with tempfile.TemporaryDirectory()as tmp:
            path=Path(tmp)/'test.jar';original={'META-INF/MANIFEST.MF':b'Manifest-Version: 1.0\n','test.class':b'\xca\xfe\xba\xbe','yuanxian_packed/0.bytes.gz':gzip.compress(bytes(range(256)),mtime=0)}
            with zipfile.ZipFile(path,'w',compression=zipfile.ZIP_DEFLATED)as z:
                for name,value in original.items():z.writestr(name,value)
            compact(path)
            with zipfile.ZipFile(path)as z:
                self.assertEqual(original,{n:z.read(n)for n in z.namelist()})
                self.assertEqual(zipfile.ZIP_STORED,z.getinfo('yuanxian_packed/0.bytes.gz').compress_type)
            repeated=gzip.compress(b'abc'*4096,mtime=0)
            with zipfile.ZipFile(path,'a')as z:z.writestr('yuanxian_packed/repeated.bytes.gz',repeated)
            compact(path)
            with zipfile.ZipFile(path)as z:
                self.assertEqual(repeated,z.read('yuanxian_packed/repeated.bytes.gz'))
                self.assertEqual(zipfile.ZIP_DEFLATED,z.getinfo('yuanxian_packed/repeated.bytes.gz').compress_type)


if __name__=='__main__':unittest.main()

"""资源族按目录自动发现，检查共享、异常输入和原始字节。"""
import gzip
import json
from pathlib import Path
import struct
import tempfile
import unittest

from tools.runtime_resources import city_rows, mesh_parts
from tools.runtime_resources.pack import CONFIG, pack
from tools.runtime_resources.read import DirectoryResources
from tools.sect_blueprints import columns


def tile(anchor, extra=b''):
    state = city_rows.STATE + city_rows.INT.pack(0)
    rows = [city_rows.POS + city_rows.XYZ.pack(x, 7, anchor) + state + (extra if x == 0 else b'') + b'\0'
            for x in (0, 3, 15)]
    raw = b'\x0a\x00\x00' + city_rows.BLOCKS + city_rows.INT.pack(len(rows)) + b''.join(rows) + b'\0'
    return gzip.compress(raw, compresslevel=9, mtime=0)


class StructuralPackingTest(unittest.TestCase):
    def test_sect_columns_share_a_profile_at_different_elevations(self):
        rows = b''.join(columns.ROW.pack(*values) for values in [
            (0, 0, 2, 2, 1), (0, 0, 7, 1, 2), (2, 0, 5, 2, 1), (2, 0, 10, 1, 2)])
        packed = columns.encode(rows, 4, 2)
        self.assertEqual(columns.HEADER.unpack_from(packed), (columns.MAGIC, 4, 2, 2))
        self.assertEqual(columns.restore(packed), rows)

    def test_city_rows_share_across_tiles_and_keep_block_entity_types_and_order(self):
        compound = b'\x0a\x00\x03nbt\x08\x00\x04Text\x00\x03abc\x00'
        a, b, other = tile(1, compound), tile(8), gzip.compress(b'artist supplied format', mtime=0)
        parts = city_rows.encode_group([a, b, other], [True, True, False], 1 << 16, 1 << 20)
        self.assertEqual(len(parts[0]), city_rows.STRIP.size)
        self.assertEqual([row[:1] for row in parts[1:]], [b'R', b'R', b'L'])
        for row, original in zip(parts[1:], (a,b,other)):
            self.assertEqual(city_rows.restore(parts[0], row, 1 << 20), original)
        with self.assertRaises((ValueError, struct.error)):
            city_rows.restore(b'', parts[1], 1 << 20)

    def test_new_obj_series_is_discovered_and_raw_text_is_restored(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            cfg = json.loads(CONFIG.read_text())
            cfg.update(catalogs=[], png_recompress=False, mesh_parts_group_bytes=50)
            config = root/'rules.json'
            config.write_text(json.dumps(cfg))
            family = cfg['shared_mesh_roots'][0] + '/future/'
            material = family + 'new.mtl'
            values = {material: b'newmtl metal\n'}
            for stage in ('quenched', 'finished', 'hot'):
                values[f'{family}{stage}.obj'] = (b'# future\r\nv 0 0 0\r\n' + f'usemtl {stage}\n'.encode()
                                                   + b'vt 0 1\nf 1/1 1/1 1/1')
            for name, value in values.items():
                file = root/name
                file.parent.mkdir(parents=True, exist_ok=True)
                file.write_bytes(value)
            result = pack(root, config_path=config)
            self.assertEqual(result['shared_meshes'], 3)
            store = DirectoryResources(root)
            recipes = []
            for path, original in values.items():
                self.assertEqual(store.read(path), original)
                if path.endswith('.obj'):
                    group, index, *_ = store.entries[path]
                    recipes.append(list(mesh_parts.REFERENCE.iter_unpack(store.group(group)[index])))
            self.assertEqual(len({row[0] for row in recipes}), 1)
            self.assertEqual(len({row[4] for row in recipes}), 3)


if __name__ == '__main__':
    unittest.main()

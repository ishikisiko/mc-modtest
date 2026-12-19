import contextlib
import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

from tools.runtime_resources.pack import CONFIG, pack
from tools.yxbuild import bundle, content
from tools.yxbuild.files import digest, files, inventory, load, save, write


class ContentBundleTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.build = Path(temp.name)
        self.source = self.build / 'source'
        self.output = self.build / 'yx/content'
        for path in load(CONFIG)['catalogs']:
            write(self.source / path, dict(banks=[]))
        write(self.source / load(CONFIG)['catalogs'][0], dict(banks=[dict(id='gate', profiles=[{}])]))
        for name in ('assets/yuanxian/blockstates/gate.json', 'assets/yuanxian/models/item/gate.json',
                     'data/yuanxian/loot_table/blocks/gate.json', 'assets/yuanxian/models/item/amulet.json',
                     'data/c/tags/item/stones.json', 'assets/yuanxian/particles/spirit.json',
                     'data/yuanxian/regiongen/regions.json', 'assets/yuanxian/guideme_guides/guide.json'):
            write(self.source / name, {})
        write(self.source / 'assets/yuanxian/models/block/gate/shape_0.json', dict(textures=dict(all='stone')))
        save(self.build / 'yx/guidebook/start.md', b'# guide')
        self.recipe = self.source / 'data/yuanxian/recipe/gate.json'
        write(self.recipe, dict(count=8))
        self.version = '0.1.0'
        replace = patch('tools.yxbuild.resources.ROOT', self.build)
        replace.start()
        self.addCleanup(replace.stop)
        replace = patch('tools.yxbuild.resources.RES', 'source/')
        replace.start()
        self.addCleanup(replace.stop)

    def plan(self):
        raw = self.build / 'yx/raw'
        source = inventory(self.source)
        write(raw / 'inventory.json', source)
        write(raw / 'owners.json', {path: 'static' for path in source})
        content.partition(self.build)
        return inventory(self.output / 'inputs')

    def test_recipe_invalidates_one_part_and_unpaired_blocks_fail_at_collection(self):
        before = self.plan()
        write(self.recipe, dict(count=4))
        after = self.plan()
        self.assertEqual(['rules.json'], [key for key in before if before[key] != after[key]])
        (self.source / 'data/yuanxian/loot_table/blocks/gate.json').unlink()
        with self.assertRaisesRegex(ValueError, 'gate'):
            self.plan()

    def test_logical_parity_distribution_and_stale_files(self):
        self.plan()
        with contextlib.redirect_stdout(io.StringIO()):
            for part in content.PARTS:
                content.build_part(self.build, part, None, None, 0, True)
            full = self.build / 'full'
            pack(self.source, output=full)
        save(full / content.GUIDE / 'start.md', b'# guide')
        jar = self.build / 'full.jar'
        core = self.output / 'core/resources'
        for directory, dest in ((full, jar), (core, self.build / 'core.jar')):
            content.archive(dest, [(path.relative_to(directory).as_posix(), path) for path in files(directory)])
        bundle.assemble(self.build, self.version, self.build / 'core.jar')
        bundle.verify(self.build, self.version, jar, None)
        bundle.distribute(self.build, self.version)
        out = self.build / 'distributions/yuanxian'
        for side, count in (('client', 8), ('server', 4)):
            with zipfile.ZipFile(out / f'yuanxian-{self.version}-{side}.zip') as dist:
                self.assertEqual(count, len(dist.infolist()))
                self.assertEqual(side == 'client', str(bundle.CONTENT / 'art.zip') in dist.namelist())
        root = self.build / 'bundle'
        key = 'data/yuanxian/loot_table/blocks/gate.json'
        self.assertEqual(digest(b'{}' + b'\n'), bundle.logical(self.build / 'core.jar', None, 'core')[key])
        bad = root / bundle.CONTENT / 'rules.zip'
        with zipfile.ZipFile(bad, 'a') as dest:
            dest.writestr(key, b'{}')
        with self.assertRaisesRegex(ValueError, '清单'):
            bundle.check_manifest(root, self.version)
        manifest = root / bundle.CONTENT / 'bundle.json'
        data = load(manifest)
        data['parts']['rules'] = bundle.details('rules', bad)
        write(manifest, data)
        with self.assertRaisesRegex(ValueError, '跨包重复'):
            bundle.verify(self.build, self.version, jar, None)

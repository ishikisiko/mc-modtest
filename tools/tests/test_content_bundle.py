import contextlib
import io
from pathlib import Path
import struct
import tempfile
import unittest
from unittest.mock import patch
import zipfile

from tools.runtime_resources.pack import pack
from tools.yxbuild import bundle, content, override, resources, worker
from tools.yxbuild.files import digest, files, inventory, load, save, write


class ContentBundleTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.build = Path(temp.name)
        self.source = self.build / 'source'
        self.output = self.build / 'yx/content'
        write(self.source / 'data/yuanxian/architecture/catalog.json', dict(schema=1, families={}))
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
        for module in ('tools.yxbuild.resources', 'tools.yxbuild.content'):
            replace = patch.multiple(module, ROOT=self.build, RES='source/')
            replace.start()
            self.addCleanup(replace.stop)

    def test_cold_guide_has_no_dependency_on_world_or_model_manifests(self):
        content.build_guide(self.build)
        guide = bundle.logical(self.output / 'guide/guide.zip', None, 'guide')
        self.assertEqual({'assets/yuanxian/guideme_guides/guide.json', content.GUIDE + 'start.md'}, set(guide))

    def test_split_archives_reuse_only_identical_payloads_and_match_zipfile(self):
        cold, hot = self.build / 'cold.zip', self.build / 'hot.zip'
        entries = [('one', b'first'), ('two', b''), ('插图.png', bytes(range(256)) * 8)]
        cache = self.build / 'deflate.sqlite'
        content.archive(hot, entries, cache_path=cache)
        for items in (entries, [('other', entries[-1][1]), ('two', b'changed')]):
            content.archive(cold, items)
            content.archive(hot, items, cache_path=cache)
            self.assertEqual(cold.read_bytes(), hot.read_bytes())

    def test_export_unpacks_models_and_never_replaces_an_authors_edits(self):
        self.plan()
        name = 'assets/yuanxian/models/block/gate/shape_0.json'
        with contextlib.redirect_stdout(io.StringIO()):
            content.build_part(self.build, 'blocks', None, None, 0, True)
        zip_path = self.output / 'blocks/blocks.zip'
        root = self.build / 'custom'
        out = override.extract(zip_path, name, root)
        self.assertEqual(root / 'config/yuanxian/appearance' / name, out)
        self.assertEqual((self.source / name).read_bytes(), out.read_bytes())
        out.write_bytes(b'edited')
        with self.assertRaises(FileExistsError):
            override.extract(zip_path, name, root)
        self.assertEqual(b'edited', out.read_bytes())
        self.assertEqual('tuning', override.destination('data/yuanxian/recipe/gate.json'))
        for invalid in ('assets/../escape', 'data/yuanxian/structure/capital.nbt', 'META-INF/mods.toml'):
            with self.assertRaises(ValueError):
                override.destination(invalid)

    def collect(self):
        raw = self.build / 'yx/raw'
        source = inventory(self.source)
        owners = {path: 'static' for path in source}
        write(raw / 'inventory.json', source)
        write(raw / 'owners.json', owners)
        return resources.assembly_inputs(self.build, raw, owners, source)

    def plan(self):
        self.collect()
        content.partition(self.build)
        return inventory(self.output / 'inputs')

    def test_recipe_invalidates_one_part_and_missing_shared_catalog_fails_at_collection(self):
        before = self.plan()
        write(self.recipe, dict(count=4))
        after = self.plan()
        self.assertEqual(['rules.json'], [key for key in before if before[key] != after[key]])
        (self.source / 'data/yuanxian/architecture/catalog.json').unlink()
        with self.assertRaisesRegex(ValueError, '构件总目录'):
            self.plan()

    def test_plain_edits_leave_the_encoded_layer_byte_identical(self):
        raw = self.build / 'yx/raw'
        target = self.build / 'yx/plain'

        first = self.collect()
        encoded = load(raw / 'encoded.json')
        plain = load(raw / 'plain.json')
        self.assertIn('data/yuanxian/loot_table/blocks/gate.json', plain)
        self.assertIn('assets/yuanxian/blockstates/gate.json', plain)
        self.assertIn('assets/yuanxian/models/block/gate/shape_0.json', encoded)
        self.assertIn('data/yuanxian/architecture/catalog.json', plain)
        resources.copy_plain(self.build)
        recipe = target / 'data/yuanxian/recipe/gate.json'
        self.assertEqual(8, load(recipe)['count'])
        write(self.recipe, dict(count=4))
        with self.assertRaisesRegex(ValueError, '直存资源'):
            resources.copy_plain(self.build)
        self.assertEqual(8, load(recipe)['count'])
        self.assertEqual(first, self.collect())
        resources.copy_plain(self.build)
        self.assertEqual(4, load(recipe)['count'])
        self.recipe.unlink()
        self.assertEqual(first, self.collect())
        resources.copy_plain(self.build)
        self.assertFalse(recipe.exists())
        for path in ('assets/yuanxian/blockstates/furnace.json', 'data/yuanxian/loot_table/blocks/furnace.json'):
            write(self.source / path, dict(changed=True))
            self.assertEqual(first, self.collect())
            self.assertIn(path, load(raw / 'plain.json'))
        write(self.source / 'assets/yuanxian/blockstates/gate.json', dict(changed=True))
        self.assertEqual(first, self.collect())
        write(self.source / 'assets/yuanxian/models/item/gate.json', dict(changed=True))
        self.assertNotEqual(first, self.collect())

    def test_texture_replacement_and_removal_do_not_repack_the_model_groups(self):
        raw = self.build / 'yx/raw'
        packed = self.build / 'yx/packed'
        reference = self.build / 'test.jar'
        save(reference, b'test reference')
        items = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/yuanxian/textures/item'
        picture = self.source / 'assets/example/textures/item/stone.png'
        cache = self.build / 'groups.sqlite'
        for i, variant in enumerate(['array_stone', 'array_stone_refined', None]):
            if variant:
                save(picture, (items / (variant + '.png')).read_bytes())
            else:
                picture.unlink()
            key = self.collect()
            with contextlib.redirect_stdout(io.StringIO()):
                if i == 0:
                    first = (raw / 'encoded.json').read_bytes()
                    resources.assemble(self.build, reference, cache, False, 1 << 20)
                self.assertEqual(first, (raw / 'encoded.json').read_bytes())
                resources.assemble(self.build, reference, cache, False, 1 << 20, textures=True)
                resources.copy_plain(self.build)
                resources.combine(self.build)
                original = self.build / ('control-' + str(i))
                stats = pack(self.source, output=original)
            combined = load(packed / 'resource-result.json')
            self.assertEqual(key, combined['encoded'])
            self.assertEqual(inventory(original), combined['files'] | inventory(self.build / 'yx/plain'))
            report = load(self.build / 'reports/runtime-resources.json')
            for field in ('logical_files', 'physical_chunks', 'pngs_checked', 'pngs_recompressed', 'png_raw_bytes_saved'):
                self.assertEqual(stats[field], report[field])

    def test_core_classes_cannot_read_external_files_from_the_jar(self):
        core = self.build / 'core.jar'

        def check(*texts, name='Rules.class'):
            # 前面放一个占两格的 long 常量，确认后续文本没有错位。
            pool = b'\x05' + bytes(8) + b''.join(
                b'\x01' + struct.pack('>H', len(text.encode())) + text.encode() for text in texts)
            data = b'\xca\xfe\xba\xbe' + bytes(4) + struct.pack('>H', len(texts) + 3) + pool
            content.archive(core, [(name, data), ('data/yuanxian/stats/rules.json', b'{}')])
            bundle.check_direct_reads(core)

        read = 'getResourceAsStream'
        check(read, '/data/yuanxian/stats/rules.json')
        check(read, 'data/yuanxian/stats/\x01.json')
        check('open', '/data/yuanxian/flying_sword/rules.json')
        for path in ('/data/yuanxian/flying_sword/rules.json', '/assets/yuanxian/font/\x01', 'assets/yuanxian/hmenu/'):
            with self.assertRaisesRegex(ValueError, 'Rules.class'):
                check(read, path)
        owner, folder = next(iter(bundle.EXTERNAL))
        check(read, folder + '/', name=owner)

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
        report = self.build / 'reports/yx/bundle-parity.json'
        serial = report.read_bytes()
        report.unlink()
        bundle.verify(self.build, self.version, jar, None, parallel=True)
        self.assertEqual(serial, report.read_bytes())
        extra = self.build / 'with-extra.jar'
        extra.write_bytes(jar.read_bytes())
        with zipfile.ZipFile(extra, 'a') as dest:
            dest.writestr('unexpected.json', b'{}')
        with self.assertRaisesRegex(ValueError, '拆分结果'):
            bundle.verify(self.build, self.version, extra, None, parallel=True)
        bundle.distribute(self.build, self.version)
        out = self.build / 'distributions/yuanxian'
        for side, count in (('client', 8), ('server', 4)):
            with zipfile.ZipFile(out / f'yuanxian-{self.version}-{side}.zip') as dist:
                self.assertEqual(count, len(dist.infolist()))
                self.assertEqual(side == 'client', str(bundle.CONTENT / 'art.zip') in dist.namelist())
        for goal, count in (('yxDist', 2), ('yxBundle', 8)):
            job = self.build / 'jobs' / goal
            records = worker.save_bundle(self.build, job / 'attempt', goal)
            self.assertEqual(count, len(records))
            write(job / 'state.json', dict(phase='succeeded', exit=0, artifacts=records))
            self.assertEqual('succeeded', worker.status(job)['phase'])
            (job / records[0]['file']).unlink()
            self.assertEqual('invalid-artifact', worker.status(job)['phase'])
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

"""构建边界回归：用微型真实文件树复现缓存污染和共享输出冲突。"""
import gzip
import io
import json
import os
from pathlib import Path
import sqlite3
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from PIL import Image

from tools.runtime_resources.pack import CONFIG, encoded, pack, png_recompress
from tools.runtime_resources.read import DirectoryResources
from tools.runtime_resources.test_structural import tile
from tools.yxbuild import capital_exports, colab, worker
from tools.yxbuild.catalog import ASSET, DATA, JOBS, LANG, ROOT, language_inputs
from tools.yxbuild.colab import main as colab_main, q
from tools.yxbuild.files import digest, inventory, publishing, save, write
from tools.yxbuild.guidebook import assemble as assemble_guide
from tools.yxbuild.merge import check_layers, producer, road_layout
from tools.yxbuild.ownership import combine
from tools.yxbuild.receipts import compare, create, explain, source_files, verify_prebuilt
from tools.yxbuild.stage import run


class ColabTest(unittest.TestCase):
    def test_only_a_fresh_failed_borrowed_layer_allows_recovery(self):
        with tempfile.TemporaryDirectory() as temp:
            report = Path(temp) / 'checks.json'
            row = dict(task=':yxCheckLayer_bags', status='FAILED', borrowed='bags')
            checks = dict(run='new', status='FAILED', tasks=[row])
            write(report, checks)
            self.assertEqual(worker.failed_layer(report, 'old'), 'bags')
            self.assertIsNone(worker.failed_layer(report, 'new'))
            for failure in (dict(task=':test', status='FAILED'), dict(task=':yxCheckLayer_bags', status='FAILED')):
                write(report, dict(checks, tasks=[failure]))
                self.assertIsNone(worker.failed_layer(report, 'old'))

    def test_small_delta_is_checked_before_atomic_publish_and_tolerates_replay(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / 'objects').mkdir()
            pack = root / 'new.pack'
            pack.write_bytes(b'incremental source')
            key = worker.sha(pack)
            target = root / 'objects' / key
            known = 'c' * 64
            with patch.object(colab, 'q') as remote, patch.object(colab, 'upload') as upload:
                inline = colab.transfer('test', {known: root / 'ignored', key: pack}, {'known': [known]}, root)
                remote.assert_not_called()
                upload.assert_not_called()
            self.assertEqual(list(inline), [key])
            target.write_bytes(b'incomplete')
            scope = {'root': root, 'hashlib': colab.hashlib}
            with self.assertRaisesRegex(ValueError, '差量传输对象损坏'):
                exec(colab.install_objects({key: 'YmFk'}), scope)
            self.assertEqual(target.read_bytes(), b'incomplete')
            for _ in range(2):
                exec(colab.install_objects(inline), scope)
                self.assertEqual(target.read_bytes(), pack.read_bytes())
                self.assertEqual(list(target.parent.iterdir()), [target])

    def test_large_delta_preserves_deduplication_and_upload_routing(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            pack = root / 'full.pack'
            pack.write_bytes(b'x' * (colab.INLINE_LIMIT + 1))
            key = worker.sha(pack)
            with patch.object(colab, 'q', side_effect=[[key], []]), patch.object(colab, 'upload') as upload:
                self.assertEqual({}, colab.transfer('test', {key: pack}, {'known': []}, root))
                upload.assert_not_called()
                self.assertEqual({}, colab.transfer('test', {key: pack}, {'known': []}, root))
                upload.assert_called_once_with('test', pack, colab.REMOTE + '/objects/' + key, root)

    def test_repeated_delta_checkouts_can_still_read_the_first_tree(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            repo = root / 'repo'
            repo.mkdir()
            objects = root / 'objects'
            objects.mkdir()

            def git(*args):
                return subprocess.check_output(['git', *args], cwd=repo, text=True).strip()

            git('init', '-q')
            save(repo / 'exmod/mod_block_catalog.json', b'{}')
            save(repo / '.gitignore', (worker.PAL + '\n').encode())
            model = worker.MODELS + 'block/fixture.json'
            save(repo / model, b'original model')
            pal = b'test library'
            library = objects / digest(pal)
            library.write_bytes(pal)
            previous, revision = '', ''
            with patch.object(colab, 'ROOT', repo):
                for i in range(10):
                    save(repo / f'file-{i}', str(i).encode())
                    git('add', '.')
                    git('-c', 'user.name=test', '-c', 'user.email=test@example.invalid',
                        'commit', '--no-gpg-sign', '-qm', str(i))
                    commit = git('rev-parse', 'HEAD')
                    pack = root / 'delta.pack'
                    colab.write_pack(commit, revision, pack)
                    checksum = worker.sha(pack)
                    pack.rename(objects / checksum)
                    spec = dict(commit=commit, tree=git('rev-parse', 'HEAD^{tree}'), pal=library.name,
                                catalog=worker.sha(repo / 'exmod/mod_block_catalog.json'))
                    envelope = dict(spec=spec, base=previous, base_commit=revision, pack=checksum)
                    if i in (0, 1, 2):
                        spec['goal'] = 'yxRulesTest'
                    if i == 2:
                        spec['required'] = {model: worker.sha(repo / model)}
                    result = worker.checkout(root, envelope)
                    self.assertEqual(b'0', (result / 'file-0').read_bytes())
                    self.assertEqual(str(i), (result / f'file-{i}').read_text())
                    if i in (0, 1):
                        self.assertFalse((result / model).exists())
                        if i == 1:
                            spec['goal'] = 'jar'
                            self.assertEqual(result, worker.checkout(root, envelope))
                            self.assertEqual((result / model).read_bytes(), b'original model')
                            with patch('sys.stdout', new=io.StringIO()) as log:
                                worker.checkout(root, envelope)
                            self.assertNotIn('恢复模型目录', log.getvalue())
                    else:
                        self.assertEqual((result / model).read_bytes(), b'original model')
                    previous, revision = str(result), commit

    @patch('tools.yxbuild.colab.submit', return_value={})
    def test_focused_jobs_do_not_request_an_artifact(self, submit):
        base = ['colab', '-s', 'offline', 'submit']
        goals = ('test', *worker.FOCUSED_TESTS, 'yxCityDonghuang', 'compileJava', 'yxBundle', 'yxBundleTest',
                 'yxRules', 'yxDist', 'yxVerifyBundle', 'yxCapitalBase', 'yxDungeonLoot', 'jar')
        for goal in goals:
            options = ['--goal', goal] if goal != 'yxBundle' else []
            if goal == 'test':
                options += ['--tests', '*RoadGeometryTest']
            if goal in ('yxRulesTest', 'yxReloadTest', 'yxTuningTest'):
                options += ['--tests', '*RulesTest' if goal == 'yxRulesTest' else '*GameplayTuningTest']
            with patch.object(sys, 'argv', base + options), patch('sys.stdout', new=io.StringIO()):
                self.assertEqual(colab_main(), 0)
            self.assertEqual(submit.call_args.args[0].goal, goal)
        for invalid in (['--goal', 'test'], ['--workers', '0']):
            with patch.object(sys, 'argv', base + invalid), patch('sys.stderr', new=io.StringIO()):
                with self.assertRaises(SystemExit):
                    colab_main()
        self.assertEqual(submit.call_count, len(goals))

    def test_default_bundle_keeps_requested_tests_and_explicit_full_jar(self):
        submit = ['-s', 'offline', 'submit', '--tests', '*Elemental*']
        args = colab.parse_args(submit)
        self.assertEqual(('yxBundle', ['*Elemental*']), (args.goal, args.tests))
        self.assertEqual('jar', colab.parse_args(submit + ['--goal', 'jar']).goal)

    @patch('tools.yxbuild.colab.subprocess.run')
    def test_connection_loss_replays_only_idempotent_requests(self, run):
        lost = subprocess.CompletedProcess([], 1, '', 'WebSocketConnectionClosedException: Connection is already closed.')
        ready = subprocess.CompletedProcess([], 0, 'YX:{"pid":123}\n', '')
        run.side_effect = [lost, ready]
        with patch('sys.stderr', new=io.StringIO()):
            self.assertEqual(q('session', 'result = {}'), {'pid': 123})
        self.assertEqual(run.call_args_list[0], run.call_args_list[1])

        for failure, replay_safe in [(lost, False), (subprocess.CompletedProcess([], 1, '', 'ValueError'), True)]:
            run.reset_mock()
            run.side_effect = [failure, ready]
            with self.assertRaises(RuntimeError):
                q('session', 'result = {}', replay_safe=replay_safe)
            self.assertEqual(run.call_count, 1)


class OwnerTest(unittest.TestCase):
    def test_only_structural_translations_affect_their_producers(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            write(root / DATA / 'ruins/danxia.json', dict(manual='yuanxian:manual'))
            write(root / DATA / 'yuanxian/technique/manual.json', dict(translation_key='technique.manual'))
            path = root / ASSET / 'lang/zh_cn.json'
            labels = {'block.yuanxian.dungeon_seal': '封印', 'technique.manual': '心法', 'menu.other': '界面'}
            write(path, labels)
            before = language_inputs(root)
            self.assertEqual(set(before), {key for key, job in JOBS.items() if job.get('scopedLanguage')})
            for owner in before:
                self.assertNotIn(LANG, JOBS[owner]['sources'])
            for key, affected in [('menu.other', []), ('technique.manual', ['encounters']),
                                  ('block.yuanxian.dungeon_seal', ['capital_world'])]:
                write(path, {**labels, key: '改变'})
                after = language_inputs(root)
                self.assertEqual([owner for owner in before if before[owner] != after[owner]], affected)

    def test_fragment_reads_but_does_not_take_ownership_of_another_translation(self):
        with tempfile.TemporaryDirectory() as temp:
            folder = Path(temp)
            job = dict(task='fixture', owner='encounters', args=['fixture.py'], tracked=True, check=False,
                       fragment=True, scopedLanguage=True, language={'source': 'original'})
            source = folder / 'fixture.py'
            script = ("import json, pathlib\n"
                      "p = pathlib.Path('src/main/resources/assets/yuanxian/lang/zh_cn.json')\n"
                      "words = json.loads(p.read_text())\n"
                      "words['owned'] = words['source'] + ' !'\n")
            source.write_text(script + 'p.write_text(json.dumps(words))')
            dest = folder / 'result'
            run(job, {'fixture.py': source}, dest, {})
            fragment = dest / 'fragments/assets/yuanxian/lang/zh_cn.json'
            self.assertEqual(json.loads(fragment.read_text()), {'owned': 'original !'})
            source.write_text(script + "words['source'] = 'replaced'\np.write_text(json.dumps(words))")
            with self.assertRaisesRegex(ValueError, '其他作者'):
                run(job, {'fixture.py': source}, dest, {})
            self.assertEqual(json.loads(fragment.read_text()), {'owned': 'original !'})

    def test_default_plan_does_not_request_an_unbuilt_standalone_city(self):
        with tempfile.TemporaryDirectory() as tmp, patch('tools.yxbuild.receipts.ROOT', Path(tmp)):
            with patch('sys.stdout', new=io.StringIO()) as log:
                explain(Path(tmp) / 'build', {})
            self.assertNotIn('generateWorldPlanAssets', log.getvalue())
            self.assertIn('yxCapitalBase', log.getvalue())
            self.assertIn('yxDungeonLoot', log.getvalue())

    def test_early_capital_exports_have_disjoint_regions_and_join_before_aggregation(self):
        for stage, owner in [('v8', 'province_capitals'), ('v9', 'province_capitals_v9'), ('v10', 'province_capitals_v10')]:
            exports, _ = capital_exports.commands(stage)
            self.assertEqual(JOBS[owner]['parallelCities'], len(exports))
        seven, _ = capital_exports.commands('v9')
        eight, _ = capital_exports.commands('v10')
        self.assertEqual(7, len({c[-1] for c in seven}))
        self.assertEqual(8, len({c[2] for c in eight}))
        self.assertEqual({c[2] for c in seven}, {c[2] for c in eight} - {'zhongzhou'})
        with patch.dict(os.environ, YX_CITY_WORKERS='3'), patch.object(capital_exports, 'invoke') as invoke:
            capital_exports.main('v9')
            self.assertEqual(invoke.call_count, len(seven) + 1)
            self.assertIn('--aggregate-only', invoke.call_args.args[0])
            invoke.reset_mock()
            invoke.side_effect = RuntimeError('export failed')
            with self.assertRaisesRegex(RuntimeError, 'export failed'):
                capital_exports.main('v10')
            self.assertTrue(all('--aggregate-only' not in call.args[0] for call in invoke.call_args_list))

    def test_entry_receipt_cannot_be_reused_for_a_replaced_jar(self):
        with tempfile.TemporaryDirectory() as temp:
            build = Path(temp)
            write(build / 'yx/indices/Classes.json', {})
            write(build / 'yx/indices/Runtime.json', {})
            write(build / 'yx/archive/entries.json', dict(sha256=digest(b'original'), entries={}))
            jar = build / 'changed.jar'
            jar.write_bytes(b'replaced')
            with self.assertRaisesRegex(ValueError, '归档回读后发生变化'):
                create(build, jar, [], {})

    def test_artifact_receipt_keeps_archive_digest_after_comparing_individual_entries(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            build = root / 'build'
            classes = {'com/example/yuanxian/YuanxianMod.class': b'class'}
            metadata = 'META-INF/neoforge.mods.toml'
            data = 'data/yuanxian/recipe/test.json'
            resources = {metadata: b'metadata', data: b'{}'}
            for name, value in resources.items():
                save(root / 'src/main/resources' / name, value)
                save(build / 'resources/main' / name, value)
            for name, value in classes.items():
                save(build / 'classes/java/main' / name, value)
            save(build / 'generated/housing_java/java/Fixture.java', b'class Fixture {}')
            indices = build / 'yx/indices'
            write(indices / 'Classes.json', inventory(build / 'classes/java/main'))
            write(indices / 'Runtime.json', inventory(build / 'resources/main'))
            write(indices / 'Static.json', {data: digest(resources[data])})
            write(indices / 'Models.json', {})
            write(indices / 'Authors.json', {})
            write(build / 'yx/raw/plain.json', {data: ['static', digest(resources[data])]})
            write(build / 'yx/raw/resource-inputs.json', dict(raw='raw', encoded='encoded'))
            write(build / 'yx/packed/resource-result.json',
                  dict(files={}, encoded='encoded', reference=digest(b'reference'), logical=0))
            jar = build / 'libs/test.jar'
            jar.parent.mkdir()
            contents = {**classes, **resources, 'META-INF/jarjar/jzlib-1.1.3.jar': b'reference',
                        'META-INF/jarjar/metadata.json': b'{}'}
            with ZipFile(jar, 'w') as out:
                for name, value in contents.items():
                    out.writestr(name, value)
            checksum = digest(jar.read_bytes())
            write(build / 'yx/archive/entries.json',
                  dict(sha256=checksum, entries={name: digest(value) for name, value in contents.items()}))
            with patch('tools.yxbuild.receipts.ROOT', root), patch('tools.yxbuild.receipts.source_id', return_value={}):
                create(build, jar, [], {})
                self.assertEqual(verify_prebuilt(root)['sha256'], checksum)

    def test_dungeon_loot_checks_references_without_building_the_terrain(self):
        job = JOBS['dungeon_loot']
        inputs = {name: ROOT / name for name in job['sources'] if (ROOT / name).is_file()}
        alchemy = 'src/main/resources/data/yuanxian/alchemy/rules.json'
        for owner in ('capital_world', 'province_capitals_v11'):
            self.assertNotIn(alchemy, JOBS[owner]['sources'])
            self.assertIn('blueprints/wilderness/dungeons/loot.json', JOBS[owner]['exclude'])
        with tempfile.TemporaryDirectory() as temp:
            dest = Path(temp) / 'generated/dungeon_loot'
            run(job, inputs, dest, {})
            baseline = inventory(dest / 'resources')
            self.assertTrue(baseline)
            self.assertTrue(all(name.startswith('data/yuanxian/loot_table/chests/dungeons/') for name in baseline))
            adjusted = json.loads(inputs[alchemy].read_bytes())
            adjusted['recipes'][0]['duration_ticks'] += 1
            inputs[alchemy] = Path(temp) / 'alchemy.json'
            write(inputs[alchemy], adjusted)
            run(job, inputs, dest, {})
            self.assertEqual(inventory(dest / 'resources'), baseline)

    def test_author_receipt_covers_hidden_files_excluded_by_gradle(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            save(root / 'art/book/.gitignore', b'generated/')
            save(root / 'art/book/page.png', b'image')
            save(root / 'tools/__pycache__/ignored.pyc', b'bytecode')
            current = source_files(root)
            self.assertEqual({'art/book/.gitignore', 'art/book/page.png'}, set(current))
            cached = {'art/book/page.png': digest(b'image'), 'art/book/removed.png': digest(b'old')}
            self.assertEqual(current, source_files(root, cached))

    def test_borrowed_outputs_still_require_their_actual_files_to_match(self):
        with tempfile.TemporaryDirectory() as tmp, patch('tools.yxbuild.merge.JOBS', {'sample': {'package': True}}):
            root = Path(tmp)
            prior = root / 'prior/generated'
            build = root / 'next'
            layer = prior / 'sample'
            item = layer / 'resources/data/yuanxian/example.json'
            save(item, b'first')
            write(layer / 'manifest.json', dict(schema=1, owner='sample', files=inventory(layer)))
            with patch.dict(os.environ, YX_PACKAGED_LAYERS=json.dumps({'sample': str(layer)})):
                check_layers(build, build / 'verified.json')
                self.assertEqual(layer, producer(build, 'sample', json.loads((build / 'verified.json').read_bytes()))[0])
                save(item, b'other')
                with self.assertRaisesRegex(ValueError, 'example.json'):
                    check_layers(build, build / 'verified.json')
            self.assertFalse((build / 'generated').exists())

    def test_layer_checks_can_mix_sources_and_isolate_unrelated_changes(self):
        jobs = {name: {'package': True} for name in ('one', 'two', 'local')}
        with tempfile.TemporaryDirectory() as temp, patch('tools.yxbuild.merge.JOBS', jobs):
            root = Path(temp)
            build = root / 'build'
            borrowed = {'one': str(root / 'first/one'), 'two': str(root / 'second/two')}
            for owner in jobs:
                layer = Path(borrowed.get(owner, build / 'generated' / owner))
                save(layer / 'resources/same.json', owner.encode())
                write(layer / 'manifest.json', dict(schema=1, owner=owner, files=inventory(layer)))
            with patch.dict(os.environ, YX_PACKAGED_LAYERS=json.dumps(borrowed)):
                receipt = root / 'all.json'
                check_layers(build, receipt)
                combined = json.loads(receipt.read_bytes())
                self.assertEqual(set(combined), set(jobs))
                save(root / 'first/one/resources/same.json', b'broken')
                for owner in ('two', 'local'):
                    check_layers(build, receipt, owner)
                    self.assertEqual(json.loads(receipt.read_bytes()), {owner: combined[owner]})
                with self.assertRaisesRegex(ValueError, 'same.json'):
                    check_layers(build, receipt, 'one')

    def test_checked_layer_receipt_rejects_changed_tree_or_swapped_manifest(self):
        with tempfile.TemporaryDirectory() as tmp, patch('tools.yxbuild.merge.JOBS', {'sample': {'package': True}}):
            build = Path(tmp)
            folder = build / 'generated/sample'
            item = folder / 'resources/recipe.json'
            save(item, b'one')
            manifest = dict(schema=1, owner='sample', files=inventory(folder))
            write(folder / 'manifest.json', manifest)
            receipt = build / 'checked.json'
            check_layers(build, receipt)
            checked = json.loads(receipt.read_bytes())
            self.assertEqual(manifest, producer(build, 'sample', checked)[1])
            save(item, b'two')
            with self.assertRaisesRegex(ValueError, 'recipe.json'):
                check_layers(build, receipt)
            self.assertEqual(checked, json.loads(receipt.read_bytes()))
            write(folder / 'manifest.json', {**manifest, 'key': 'swapped'})
            with self.assertRaisesRegex(ValueError, '校验后发生变化'):
                producer(build, 'sample', checked)

    def test_gate_references_can_rotate_but_the_actual_corridor_must_match(self):
        port = dict(city_sha256='old', gate_source_templates={'tile': 'old'}, gate_cells=[[3, 5, 26]])
        changed = dict(port, city_sha256='new', gate_source_templates={'tile': 'new'})
        reference = road_layout({'ports': [port]})
        self.assertEqual(reference, road_layout({'ports': [changed]}))
        self.assertEqual(changed['city_sha256'], 'new')
        self.assertNotEqual(reference, road_layout({'ports': [dict(changed, gate_cells=[[3, 5, 27]])]}))
        self.assertNotEqual(reference, road_layout({'ports': [changed], 'width': 7}))

    def test_guide_keeps_original_pack_encoding_without_rewriting_sources(self):
        with tempfile.TemporaryDirectory() as folder:
            source, output = Path(folder) / 'guide', Path(folder) / 'ready'
            image = io.BytesIO()
            Image.new('RGB', (44, 44), 'green').save(image, format='PNG', compress_level=0)
            save(source / 'page/demo.png', image.getvalue())
            save(source / 'page/text.md', b'# Title\n')
            original = inventory(source)
            assemble_guide(source, output)
            self.assertEqual(original, inventory(source))
            cfg = json.loads(CONFIG.read_bytes())
            expected = png_recompress(image.getvalue(), cfg['compression_level']) if cfg['png_recompress'] else image.getvalue()
            self.assertEqual(expected, (output / 'page/demo.png').read_bytes())
            (source / 'page/demo.png').unlink()
            assemble_guide(source, output)
            self.assertEqual(inventory(source), inventory(output))

    def test_private_writer_and_deletion(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            source = root / 'fixture.py'
            static = root / 'src/main/resources/assets/example/old'
            save(static, b'untouched')
            output = root / 'published'
            job = dict(task='buildFixture', owner='test', args=['fixture.py'], tracked=True, check=False)
            inputs = {'fixture.py': source, 'src/main/resources/assets/example/old': static}
            for name in ('old', 'new'):
                source.write_text(f'from pathlib import Path\nPath("src/main/resources/assets/example/{name}").write_text("v2")')
                run(job, inputs, output, {})
                self.assertEqual(b'untouched', static.read_bytes())
                self.assertEqual([f'assets/example/{name}'], list(inventory(output / 'resources')))
            before = inventory(output)
            source.write_text('from pathlib import Path\nPath("settings.gradle").write_text("unowned")')
            with self.assertRaisesRegex(ValueError, '未登记'):
                run(job, inputs, output, {})
            self.assertEqual(before, inventory(output))
            with self.assertRaises(InterruptedError):
                with publishing(output) as stage:
                    save(stage / 'junk', b'junk')
                    raise InterruptedError()
            self.assertEqual(before, inventory(output))

    def test_shared_entries_keep_author_order_and_only_remove_owned_keys(self):
        path = 'src/main/resources/assets/yuanxian/lang/zh_cn.json'
        baseline = '{"z":"旧","a":"保留","b":"退出"}'
        registry = {'one': {'shared': {path: ['b']}}}
        parts = {'one': {'z': '新', 'c': '新增'}, 'two': {'d': '词条'}}
        self.assertEqual(list(json.loads(combine(path, baseline, parts, registry))), ['z', 'a', 'c', 'd'])
        parts['two']['z'] = '冲突'
        with self.assertRaisesRegex(ValueError, 'one.*two'):
            combine(path, baseline, parts, registry)
        path = 'tags/test.json'
        baseline = '{"replace":false,"values":["first","old","other"]}'
        registry = {'one': {'shared': {path: ['old']}}}
        additions = {'one': {'replace': False, 'values': ['current']}}
        self.assertEqual(['first', 'other', 'current'], json.loads(combine(path, baseline, additions, registry))['values'])
        additions['one']['replace'] = True
        with self.assertRaisesRegex(ValueError, 'replace'):
            combine(path, baseline, additions, registry)


class GroupTest(unittest.TestCase):
    def test_cold_restore_corrupt_and_reorder(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            source = root / 'source'
            rules = root / 'packing.json'
            cache = root / 'content.sqlite'
            catalog = 'data/yuanxian/template.json'
            cfg = json.loads(CONFIG.read_bytes())
            cfg.update(catalogs=[catalog], models_per_group=1, files_per_group=2)
            rules.write_bytes(encoded(cfg))
            image = io.BytesIO()
            Image.new('RGBA', (3, 4), 'green').save(image, format='PNG')
            save(source / 'assets/picture.png', image.getvalue())
            obj = source / cfg['shared_mesh_roots'][0] / 'tool.obj'
            save(obj, b'# mesh\nv 1 2 3\nusemtl one\nf 1 1 1\n')
            old = source / 'assets/yuanxian/models/item/old.json'
            save(old, b'{}')
            region = cfg['city_structure_roots'][0] + '/capital_test/'
            save(source / region / 'a.nbt', tile(1))
            save(source / region / 'b.nbt', gzip.compress(b'fallback', mtime=0))

            def bank(ids):
                save(source / catalog, encoded({'banks': [{'id': i, 'profiles': [{}]} for i in ids]}))
                for name in ids:
                    for directory in ('assets/yuanxian/blockstates', 'assets/yuanxian/models/item',
                                      'data/yuanxian/loot_table/blocks'):
                        save(source / directory / (name + '.json'), b'{}')
                    model = {'parent': 'base/' + name, 'textures': {'a': 'wood'}}
                    save(source / 'assets/yuanxian/models/block' / name / 'shape_0.json', encoded(model) + b'\n')

            def check(label, db):
                root_out = root / label
                before = inventory(source)
                with patch('tools.runtime_resources.reference_deflate.reproducible',
                           return_value={region + 'a.nbt'}):
                    stats = pack(source, output=root_out, config_path=rules, cache_path=db)
                self.assertEqual(before, inventory(source))
                actual = DirectoryResources(root_out)
                for name in actual.entries:
                    self.assertEqual((source / name).read_bytes(), actual.read_packed(name))
                return inventory(root_out), stats

            bank(['b'])
            a, initial = check('cold', cache)
            again, reused = check('again', cache)
            self.assertEqual(a, again)
            self.assertEqual(0, reused['decoded_now'])
            self.assertEqual(initial['logical_files'], reused['verified_by_digest'])
            with sqlite3.connect(cache) as db:
                db.execute('UPDATE objects SET value=? WHERE rowid=(SELECT min(rowid) FROM objects)', (b'broken',))
            db.close()
            recovered, details = check('recovered', cache)
            self.assertEqual(1, details['reuse']['corrupt'])
            self.assertEqual(a, recovered)
            bank(['a', 'b'])
            old.rename(old.with_name('renamed.json'))
            save(obj, b'v 3 2 1\nf 1 1 1')
            b, update = check('partial', cache)
            clean, _ = check('clean', None)
            self.assertEqual(b, clean)
            self.assertNotEqual(a, b)
            self.assertGreater(update['reuse']['hits']['city_rows'], 0)
            self.assertNotIn('assets/yuanxian/models/item/old.json', DirectoryResources(root / 'partial').entries)

            # 多个只读来源共享逻辑目录。跨目录解析后的分组次序、内容和直存资源必须保持不变。
            other = root / 'other'
            layers = {}
            for i, (name, checksum) in enumerate(sorted(inventory(source).items())):
                origin = other if i % 2 else source
                if origin == other:
                    save(other / name, (source / name).read_bytes())
                    (source / name).unlink()
                layers[name] = (origin, checksum)
            with patch('tools.runtime_resources.reference_deflate.reproducible',
                       return_value={region + 'a.nbt'}):
                pack(root / 'index', output=root / 'layered', config_path=rules, layers=layers)
            self.assertEqual(clean, inventory(root / 'layered'))

            name = 'assets/picture.png'
            save(layers[name][0] / name, b'changed after merge')
            with self.assertRaisesRegex(ValueError, 'picture.png'):
                pack(root / 'index', output=root / 'stale', config_path=rules, cache_path=cache, layers=layers)

    def test_parity_checks_actual_entries_not_only_file_names(self):
        with tempfile.TemporaryDirectory() as folder:
            paths = [Path(folder) / f'{n}.jar' for n in range(3)]
            for i, path in enumerate(paths):
                with ZipFile(path, 'w') as jar:
                    jar.writestr('sample.class', b'a' if i < 2 else b'b')
            self.assertEqual({}, compare(paths[0], paths[1])['differences'])
            with self.assertRaisesRegex(ValueError, 'sample.class'):
                compare(paths[0], paths[2])


if __name__ == '__main__':
    unittest.main()

"""自动更新只在输入变化时生成，失败后保留原网页并留下说明。"""
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest
from unittest import mock

from tools.drop_workbench import install, publish
from tools.drop_workbench.server import Store


class UpdateTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.site = self.root / 'www/drop-workbench'
        self.install('1', {'items': []})
        self.main('aaa', '1.0.0')

    def install(self, label, catalogue):
        source = self.root / ('source-' + label)
        source.mkdir()
        (source / 'catalogue.json').write_text(json.dumps(catalogue))
        install.publish(source, self.root / 'releases', self.site, label)
        return source

    def main(self, tree, version):
        """替换 git 的回答：提交、输入清单和版本号。"""
        answers = {'rev-parse': 'c-' + tree, 'ls-tree': tree, 'show': f'a=1\nmod_version={version}\nb=2'}
        self.git = lambda command, *args: answers[command]

    def run_update(self, **update):
        with mock.patch.multiple(publish, SITE=self.site, LOCK=self.root / 'lock', git=self.git), \
                mock.patch.object(publish, 'update', **update) as called:
            try:
                publish.main()
            except subprocess.CalledProcessError:
                pass
        return called.call_count

    def status(self):
        return json.loads((self.site / 'status.json').read_text())

    def test_unchanged_inputs_are_not_built_again(self):
        self.assertEqual(1, self.run_update(return_value=True))
        self.assertEqual(0, self.run_update(return_value=True))
        self.main('bbb', '1.0.1')
        self.assertEqual(1, self.run_update(return_value=True))
        self.assertEqual('1.0.1', self.status()['version'])

    def test_failure_is_reported_and_retried_later_or_when_fixed(self):
        self.run_update(return_value=True)
        self.main('bbb', '1.0.1')
        broken = subprocess.CalledProcessError(1, 'quests')
        self.assertEqual(1, self.run_update(side_effect=broken))
        self.assertEqual(('1.0.0', '1.0.1'), (self.status()['version'], self.status()['failed']['version']))
        self.assertEqual(0, self.run_update(side_effect=broken))
        with mock.patch.object(publish.time, 'time', return_value=self.status()['failed']['at'] + 3601):
            self.assertEqual(1, self.run_update(side_effect=broken))
        self.main('ccc', '1.0.2')
        self.assertEqual(1, self.run_update(return_value=True))
        self.assertNotIn('failed', self.status())

    def test_returning_to_published_inputs_clears_the_notice(self):
        self.run_update(return_value=True)
        self.main('bbb', '1.0.1')
        self.run_update(side_effect=subprocess.CalledProcessError(1, 'quests'))
        self.main('aaa', '1.0.0')
        self.assertEqual(0, self.run_update(return_value=True))
        self.assertNotIn('failed', self.status())

    def test_new_release_keeps_the_live_connection_and_is_used_for_saving(self):
        (self.site / 'connection.json').write_text('{"status": "ready"}')
        store = Store(self.root, self.site / 'catalogue.json', self.root / 'state')
        source = self.install('2', {'items': [{'id': 'yuanxian:new'}]})
        self.assertEqual('{"status": "ready"}', (self.site / 'connection.json').read_text())
        self.assertIn('yuanxian:new', store.catalogue.read_text())
        # 运行记录和 ZIP 的打包时间不算内容变化。
        (self.site / 'creature-views.zip').write_text('x')
        self.assertTrue(publish.same(source, self.site))
        (source / 'icons').mkdir()
        (source / 'icons/a.png').write_text('a')
        self.assertFalse(publish.same(source, self.site))


if __name__ == '__main__':
    unittest.main()

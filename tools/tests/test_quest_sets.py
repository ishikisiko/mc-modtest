"""校验 FTB 任务书第五章「套装图鉴」的生成结果、排版坐标与中文合并稳定性。"""
from __future__ import annotations

import json
import unittest

from tools.drop_workbench import quest_sets, quest_techniques, quests


class QuestSetsTest(unittest.TestCase):
    def test_generated_files_match_repository(self):
        outputs = quest_sets.generate()
        self.assertEqual(set(outputs), {quest_sets.CHAPTER, quest_sets.LANG})
        for path, expected in outputs.items():
            self.assertTrue(path.is_file(), f'缺少生成文件：{path}')
            self.assertEqual(path.read_text(encoding='utf-8'), expected, f'文件未同步：{path}')

    def test_chapter_structure_and_data_parity(self):
        chapter = quests.snbt(quest_sets.CHAPTER.read_text(encoding='utf-8'))
        texts = quests.snbt(quest_sets.LANG.read_text(encoding='utf-8'))
        catalogue, grades, _, _, _, _, _ = quest_sets.load_sources()
        sets_by_id = {row['id']: row for row in catalogue['sets']}

        self.assertEqual(chapter['id'], quest_sets.CHAPTER_ID)
        self.assertEqual(chapter['filename'], 'set_atlas')
        self.assertEqual(int(chapter['order_index']), 4)
        self.assertEqual(len(chapter['quests']), 15)

        quest_ids = {q['id'] for q in chapter['quests']}
        task_ids = [task['id'] for quest in chapter['quests'] for task in quest['tasks']]
        self.assertEqual(len(task_ids), len(set(task_ids)))
        self.assertIn(chapter['autofocus_id'], quest_ids)

        # 检查每个境界 3 套，列坐标按境界递增，行坐标按材阶 Ⅰ→Ⅱ→Ⅲ 递增。
        by_realm_rank = {}
        for tier, quest in zip(grades['tiers'], chapter['quests'], strict=True):
            entry = sets_by_id[tier['set']]
            self.assertEqual(quest['icon']['id'], f'yuanxian:{tier["set"]}_chestplate')
            self.assertTrue(quest['optional'])
            self.assertTrue(quest['disable_toast'])
            expected_shape = 'hexagon' if 'qi_cost' in entry['bonuses']['four'] else 'circle'
            self.assertEqual(quest['shape'], expected_shape)

            # 四件防具决定完成与否，剑、枪、拳套只作选做。
            required = [task['item']['id'] for task in quest['tasks'] if not task.get('optional_task')]
            optional = [task['item']['id'] for task in quest['tasks'] if task.get('optional_task')]
            self.assertEqual(required, [part['id'] for part in entry['armor']])
            self.assertEqual(optional, [f'yuanxian:{tier["set"]}_{kind}' for kind in ('sword', 'spear', 'gauntlet')])
            self.assertTrue(all(task['type'] == 'item' for task in quest['tasks']))

            qid = quest['id']
            self.assertEqual(texts[f'quest.{qid}.title'], entry['name'])
            self.assertIn(quest_sets.RANK_LABELS[tier['rank']], texts[f'quest.{qid}.quest_subtitle'])
            desc = texts[f'quest.{qid}.quest_desc']
            self.assertGreaterEqual(len(desc), 7)
            guide = json.loads(desc[-1])
            self.assertEqual(guide['click_action'],
                             'run_command:guidemec yuanxian:cultivation open yuanxian:getting_started/forging.md')

            by_realm_rank[tier['realm'], tier['rank']] = (quest['x'], quest['y'])

        for realm in range(5):
            xs = [by_realm_rank[realm, rank][0] for rank in (1, 2, 3)]
            ys = [by_realm_rank[realm, rank][1] for rank in (1, 2, 3)]
            self.assertEqual(len(set(xs)), 1)
            self.assertEqual(ys, sorted(ys))
            self.assertEqual(len(set(ys)), 3)
            if realm > 0:
                self.assertGreater(xs[0], by_realm_rank[realm - 1, 1][0])

        # 检查画布标签没有全透明底图，且点击动作全部指向有效任务。
        open_targets = set()
        for image in chapter['images']:
            self.assertEqual(image['image'], '#01000000')
            self.assertIn(f'image.{image["id"]}.title', texts)
            if action := image.get('click_action'):
                self.assertTrue(action.startswith('open_quest:'))
                target = action.split(':', 1)[1]
                self.assertIn(target, quest_ids)
                open_targets.add(target)
        self.assertEqual(open_targets, quest_ids)

    def test_merge_chinese_preserves_order_for_both_atlases(self):
        original = (
            '{\n'
            '\tchapter.5958010000000000.title: "凡人到筑基"\n'
            '\tchapter.5958040000000000.title: "功法图鉴"\n'
            '\tquest.5958040100000001.title: "旧功法"\n'
            '\tchapter.5958050000000000.title: "套装图鉴"\n'
            '\tquest.5958050100000001.title: "旧套装"\n'
            '}\n'
        )
        updated_tech = quest_techniques.merge_chinese(
            original,
            {
                'chapter.5958040000000000.title': '功法图鉴',
                'quest.5958040100000001.title': '新功法',
            },
        )
        self.assertLess(updated_tech.index('5958040000000000'), updated_tech.index('5958050000000000'))
        self.assertIn('新功法', updated_tech)
        self.assertIn('旧套装', updated_tech)

        updated_sets = quest_techniques.merge_chinese(
            updated_tech,
            {
                'chapter.5958050000000000.title': '套装图鉴',
                'quest.5958050100000001.title': '新套装',
            },
            prefix=quest_sets.PREFIX,
            label='套装图鉴',
        )
        self.assertLess(updated_sets.index('5958040000000000'), updated_sets.index('5958050000000000'))
        self.assertIn('新功法', updated_sets)
        self.assertIn('新套装', updated_sets)


if __name__ == '__main__':
    unittest.main()

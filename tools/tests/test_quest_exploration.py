"""校验 FTB 任务书第六章「首领与探索图鉴」的生成结果、数据引用、排版坐标与网页解析。"""
from __future__ import annotations

import json
from pathlib import Path
import unittest

from tools.drop_workbench import quest_exploration, quest_sets, quest_techniques, quests

RES = quest_exploration.ROOT / 'src/main/resources'
VALID_SHAPES = {'hexagon', 'rsquare', 'circle', 'diamond'}


class QuestExplorationTest(unittest.TestCase):
    def test_generated_files_match_repository(self):
        outputs = quest_exploration.generate()
        self.assertEqual(set(outputs), {quest_exploration.CHAPTER, quest_exploration.LANG})
        for path, expected in outputs.items():
            self.assertTrue(path.is_file(), f'缺少生成文件：{path}')
            self.assertEqual(path.read_text(encoding='utf-8'), expected, f'文件未同步：{path}')

    def test_chapter_structure_references_and_layout(self):
        chapter = quests.snbt(quest_exploration.CHAPTER.read_text(encoding='utf-8'))
        texts = quests.snbt(quest_exploration.LANG.read_text(encoding='utf-8'))
        src = quest_exploration.load_sources()
        zh = src['zh']

        self.assertEqual(chapter['id'], quest_exploration.CHAPTER_ID)
        self.assertEqual(chapter['filename'], 'exploration_atlas')
        self.assertEqual(int(chapter['order_index']), 5)
        self.assertEqual(len(chapter['quests']), len(quest_exploration.NODE_ORDER))

        quest_ids = {q['id'] for q in chapter['quests']}
        self.assertIn(chapter['autofocus_id'], quest_ids)

        # 校验图标、任务类型、实体/群系/结构/物品引用、正文跳转与指南按钮。
        coords = []
        boss_count = 0
        site_count = 0
        guide_root = quest_exploration.ROOT / 'guidebook'
        for quest in chapter['quests']:
            qid = quest['id']
            self.assertTrue(quest['optional'])
            self.assertTrue(quest['disable_toast'])
            self.assertIn(quest['shape'], VALID_SHAPES)
            if quest['shape'] in ('hexagon', 'diamond'):
                boss_count += 1
            else:
                site_count += 1

            icon_id = quest['icon']['id']
            self._assert_item_exists(icon_id, zh)
            coords.append((quest['x'], quest['y']))

            self.assertGreaterEqual(len(quest['tasks']), 1)
            for task in quest['tasks']:
                ttype = task['type']
                if ttype == 'item':
                    self._assert_item_exists(task['item']['id'], zh)
                elif ttype == 'kill':
                    ns, path = task['entity'].split(':', 1)
                    self.assertIn(f'entity.{ns}.{path}', zh)
                    self.assertGreaterEqual(int(task['value']), 1)
                elif ttype == 'biome':
                    ns, path = task['biome'].split(':', 1)
                    self.assertTrue((RES / f'data/{ns}/worldgen/biome/{path}.json').is_file())
                    self.assertIn(f'biome.{ns}.{path}', zh)
                elif ttype == 'structure':
                    ns, path = task['structure'].split(':', 1)
                    self.assertTrue((RES / f'data/{ns}/worldgen/structure/{path}.json').is_file())
                    self.assertIn(f'task.{task["id"]}.title', texts)
                elif ttype == 'checkmark':
                    self.assertIn(f'task.{task["id"]}.title', texts)
                else:
                    self.fail(f'未预期的任务项类型：{ttype}')

            self.assertIn(f'quest.{qid}.title', texts)
            self.assertIn(f'quest.{qid}.quest_subtitle', texts)
            desc = texts[f'quest.{qid}.quest_desc']
            self.assertGreaterEqual(len(desc), 4)
            for line in desc:
                if line.startswith('['):
                    for part in json.loads(line):
                        if isinstance(part, dict) and 'clickEvent' in part:
                            click = part['clickEvent']
                            self.assertEqual(click['action'], 'change_page')
                            self.assertIn(click['value'], quest_ids)
            guide = json.loads(desc[-1])
            self.assertTrue(guide['click_action'].startswith('run_command:guidemec yuanxian:cultivation open yuanxian:'))
            page = guide['click_action'].split('yuanxian:')[-1]
            self.assertTrue((guide_root / page).is_file(), f'指南页不存在：{page}')

        self.assertEqual(boss_count, 13)
        self.assertEqual(site_count, 15)

        # 校验任意两节点坐标不重合且同行横向间距充足。
        self.assertEqual(len(set(coords)), len(coords))
        by_row: dict[float, list[float]] = {}
        for x, y in coords:
            by_row.setdefault(y, []).append(x)
        for y, xs in by_row.items():
            xs_sorted = sorted(xs)
            for a, b in zip(xs_sorted, xs_sorted[1:]):
                self.assertGreaterEqual(round(b - a, 4), 3.0, f'第 y={y} 行间距过小：{a} 与 {b}')

        # 校验画布图片不使用全透明底图，且每个节点都有可点击标题。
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

    def test_workbench_pages_parses_all_six_chapters(self):
        zh = quest_exploration.load_sources()['zh']

        class NamesWithVanillaFallback(dict):
            def __contains__(self, key):
                return super().__contains__(key) or (isinstance(key, str) and '.minecraft.' in key)

            def __getitem__(self, key):
                if super().__contains__(key):
                    return super().__getitem__(key)
                if isinstance(key, str) and '.minecraft.' in key:
                    return key.split('.')[-1]
                raise KeyError(key)

        pages = quests.Pages(quest_exploration.ROOT, None, NamesWithVanillaFallback(zh))
        book = pages.book()
        self.assertEqual(len(book['chapters']), 6)
        sixth = book['chapters'][5]
        self.assertEqual(sixth['name'], '首领与探索图鉴')
        self.assertEqual(len(sixth['quests']), len(quest_exploration.NODE_ORDER))
        for q in sixth['quests']:
            self.assertTrue(q['goals'], f'任务缺少目标项：{q["title"]}')

    def test_merge_chinese_preserves_order_across_three_atlases(self):
        original = (
            '{\n'
            '\tchapter.5958040000000000.title: "功法图鉴"\n'
            '\tchapter.5958050000000000.title: "套装图鉴"\n'
            '\tchapter.5958060000000000.title: "旧探索图鉴"\n'
            '\tquest.5958060100000001.title: "旧节点"\n'
            '}\n'
        )
        updated = quest_techniques.merge_chinese(
            original,
            {
                'chapter.5958060000000000.title': '首领与探索图鉴',
                'quest.5958060100000001.title': '新节点',
            },
            prefix=quest_exploration.PREFIX,
            label='首领与探索图鉴',
        )
        self.assertLess(updated.index('5958040000000000'), updated.index('5958050000000000'))
        self.assertLess(updated.index('5958050000000000'), updated.index('5958060000000000'))
        self.assertIn('新节点', updated)
        self.assertNotIn('旧节点', updated)

    def _assert_item_exists(self, item_id: str, zh: dict):
        ns, path = item_id.split(':', 1)
        if ns == 'yuanxian':
            self.assertTrue(
                f'item.{ns}.{path}' in zh or f'block.{ns}.{path}' in zh,
                f'缺少源仙中文名：{item_id}',
            )
            self.assertTrue(
                (RES / f'assets/{ns}/models/item/{path}.json').is_file(),
                f'缺少物品模型：{item_id}',
            )


if __name__ == '__main__':
    unittest.main()

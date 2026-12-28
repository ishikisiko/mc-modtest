"""任务书主线：成品与任务表一致，走捷径突破的玩家不会卡在中间。"""
from __future__ import annotations

import unittest

from tools.drop_workbench import quest_journey, quests


class QuestJourneyTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.outputs = quest_journey.generate()
        cls.quests = {quest['id']: quest for path, text in cls.outputs.items() if path.parent.name == 'chapters'
                      for quest in quests.snbt(text)['quests']}

    def test_generated_files_match_repository(self):
        for path, expected in self.outputs.items():
            self.assertEqual(expected, path.read_text(encoding='utf-8'), f'文件未同步：{path}')

    def test_realms_never_wait_for_materials(self):
        """丹药能买，天道筑基不用丹，境界任务不能被采料和造机器的任务挡住。"""
        gate = lambda quest: all(task['type'] == 'advancement' or task.get('optional_task') for task in quest['tasks'])

        def reachable(ident):
            quest = self.quests[ident]
            passed = [reachable(dep) for dep in quest.get('dependencies', [])]
            one = quest.get('dependency_requirement') == 'one_completed'
            return gate(quest) and (any(passed) if one and passed else all(passed))

        names = quests.snbt(self.outputs[quest_journey.LANG])
        realms = [ident for ident, quest in self.quests.items() if quest['shape'] == 'circle']
        self.assertEqual(16, len(realms))
        for ident in realms:
            self.assertTrue(reachable(ident), names[f'quest.{ident}.title'] + ' 会被别的任务卡住')


if __name__ == '__main__':
    unittest.main()

#!/usr/bin/env python3
"""资质培养物品的作者入口；使用已有果实与原版书籍外观。"""
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RECIPES = Path('src/main/resources/data/yuanxian/recipe')


def plan(root=ROOT):
    source = json.loads((root / 'tools/aptitudes/content.json').read_text())
    rules = json.loads((root / 'src/main/resources/data/yuanxian/aptitudes/rules.json').read_text())
    assert set(source['memory_weapons']) == set(rules['weapons'])
    assert len(source['memory_catalysts']) == rules['growth']['item_tiers']
    result = {}
    for item, parent in source['models'].items():
        result[Path(f'src/main/resources/assets/yuanxian/models/item/{item}.json')] = {'parent': parent}
    for topic, ingredient in source['memory_weapons'].items():
        for tier, catalyst in enumerate(source['memory_catalysts'], 1):
            result[RECIPES / f'combat_memory_{topic}_{tier}.json'] = {
                'type': 'minecraft:crafting_shapeless',
                'ingredients': [{'item': 'minecraft:writable_book'}, {'item': ingredient}, {'item': catalyst}],
                'result': {'id': 'yuanxian:combat_memory', 'count': 1,
                           'components': {'minecraft:custom_data': {'yuanxian_aptitude': {'aptitude': topic, 'tier': tier}}}}}
    for locale in ['zh_cn', 'en_us']:
        path = Path(f'src/main/resources/assets/yuanxian/lang/{locale}.json')
        lang = json.loads((root / path).read_text())
        for item, name in source['names'].items():
            lang['item.yuanxian.' + item] = name
        if locale == 'zh_cn':
            lang['screen.yuanxian.cultivation.tab.crafting'] = '资质'
            lang['screen.yuanxian.crafting.aptitude'] = '资质点数'
            lang['screen.yuanxian.crafting.meaning'] = '五行、兵器与技艺资质可独立培养；学习条件和效果按对应点数计算。'
            lang['screen.yuanxian.crafting.awaken'] = '在自身页觉醒灵根后查看资质。'
        result[path] = lang
    return {path: json.dumps(doc, ensure_ascii=False, indent=2) + '\n' for path, doc in result.items()}


def main():
    p = argparse.ArgumentParser(); p.add_argument('--check', action='store_true'); args = p.parse_args()
    stale = []
    outputs = plan()
    retired = {'yuanxian:aptitude_fruit', 'yuanxian:aptitude_treatise', 'yuanxian:research_notes'}
    for pattern in ('aptitude_*_[0-9]*.json', 'research_notes_*_[0-9]*.json'):
        for target in sorted((ROOT / RECIPES).glob(pattern)):
            result = json.loads(target.read_text()).get('result')
            if not isinstance(result, dict) or result.get('id') not in retired:
                continue
            stale.append(str(target.relative_to(ROOT)))
            if not args.check:
                target.unlink()
    for path, content in outputs.items():
        target = ROOT / path
        if not target.exists() or target.read_text() != content:
            stale.append(str(path))
            if not args.check:
                target.parent.mkdir(parents=True, exist_ok=True); target.write_text(content)
    if args.check and stale:
        raise SystemExit('资质资源未同步：' + ', '.join(stale))
    print(f'资质资源：{len(outputs)} 文件；' + ('检查通过' if args.check else f'更新 {len(stale)} 文件'))


if __name__ == '__main__':
    main()

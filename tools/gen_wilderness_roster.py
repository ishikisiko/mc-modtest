#!/usr/bin/env python3
"""Export the wilderness roster's data, item art, recipes and Chinese guide; --check is read-only."""
from __future__ import annotations
import argparse
import copy
import json
from pathlib import Path
from tools.gen_qingfeng_sword_model import encode_png
from tools.item_icons import png
from tools.pill_art.render import pill_icon
from tools.pill_art.formulas import rows as formula_rows

ROOT = Path(__file__).resolve().parents[1]
CATALOGUE = ROOT / 'tools/wilderness_roster/catalogue.json'

def catalogue():
    return json.loads(CATALOGUE.read_text())

def scaled_moves(m):
    moves=copy.deepcopy(m['moves']);scale=m['body_scale']
    for move in moves:
        if move['_mode']=='melee':
            for field in ('forward','height'):
                move['hit'][field]=[round(v*scale,6) for v in move['hit'][field]]
            move['hit']['half_width']=round(move['hit']['half_width']*scale,6)
            move['use_range']=[round(v*scale,6) for v in move['use_range']]
    return [{k:v for k,v in move.items() if not k.startswith('_')} for move in moves]

def outputs(root=ROOT):
    c=catalogue();out={};res=root/'src/main/resources'
    def add(path,obj):out[res/path]=(json.dumps(obj,ensure_ascii=False,indent=2)+'\n').encode()
    add('data/yuanxian/wilderness/roster.json',c)
    # Existing authored legacy rules remain intact; this generator owns only these new IDs.
    ar=json.loads((res/'data/yuanxian/alchemy/rules.json').read_text())
    medicine_recipes={}
    fr=json.loads((res/'data/yuanxian/forging/rules.json').read_text())
    langs={loc:json.loads((res/f'assets/yuanxian/lang/{loc}.json').read_text()) for loc in ('zh_cn','en_us')}
    other_pills = {}
    def name(key,value):
        for lang in langs.values():lang[key]=value
    for m in c['mobs']:
        mid,pill,trait=m['material_id'],m['pill_id'],m['trait_id'];id=m['id']
        if m['moves']:
            moves=scaled_moves(m)
            add(f'data/yuanxian/beast/{id}.json',{'schema':1,'entity':'yuanxian:'+id,'attributes':m['attributes'],'chase':c['chase'],'stagger':{'animation':'stagger'},'moves':moves})
        for item,label,kind in [(mid,m['material'],mid),('pill_'+pill,m['pill'],'pill'),('formula_'+pill,m['pill']+'方（难度'+str(m['alchemy_difficulty'])+'）','formula')]:
            name('item.yuanxian.'+item,label)
            add('assets/yuanxian/models/item/'+item+'.json',{'parent':'minecraft:item/generated','textures':{'layer0':'yuanxian:item/'+item}})
            out[res/f'assets/yuanxian/textures/item/{item}.png']=encode_png(pill_icon(pill)) if kind=='pill' else encode_png(formula_rows(pill,root)) if kind=='formula' else png(kind)
        name('entity.yuanxian.'+id,m['name']);name('item.yuanxian.'+id+'_spawn_egg',m['name']+'刷怪蛋')
        name('tooltip.yuanxian.alchemy.pill_'+pill,('立即清除中毒，并在 %2$s 秒内持续清毒。' if c['medicines'][pill].get('quality_duration',False) else m['pillEffect']+' 强度：%s；持续 %s 秒。'))
        other_pills[mid] = list(dict.fromkeys(
            langs['zh_cn']['item.' + recipe['output'].replace(':', '.')]
            for recipe in ar['recipes']
            if recipe['id'] != pill and 'yuanxian:' + mid in recipe['ingredients']
        ))
        uses = '、'.join([m['pill'], *other_pills[mid]])
        name('tooltip.yuanxian.wilderness.'+mid,m['material']+'：可炼制'+uses+'，或炼灵为「'+m['trait']+'」。')
        name('forging.yuanxian.trait.'+trait,m['trait'])
        name('screen.yuanxian.forging.trait.'+trait,m['traitEffect'])
        name('tooltip.yuanxian.forging.'+trait,m['traitEffect'])
        add(f'assets/yuanxian/models/item/{id}_spawn_egg.json',{'parent':'minecraft:item/template_spawn_egg'})
        loot_functions = [
            {'function': 'minecraft:set_count', 'count': {
                'type': 'minecraft:uniform', 'min': m['drop_count'][0], 'max': m['drop_count'][1],
            }},
            {'function': 'minecraft:enchanted_count_increase', 'enchantment': 'minecraft:looting',
             'count': {'type': 'minecraft:uniform', 'min': 0, 'max': 1}},
        ]
        add(f'data/yuanxian/loot_table/entities/{id}.json', {
            'type': 'minecraft:entity',
            'pools': [{'rolls': 1, 'entries': [{
                'type': 'minecraft:item', 'name': 'yuanxian:' + mid, 'functions': loot_functions,
            }]}],
        })
        add(f'data/yuanxian/tags/worldgen/biome/has_{id}.json',{'replace':False,'values':m['biomes']})
        add(f'data/yuanxian/neoforge/biome_modifier/add_{id}_spawns.json',{'type':'neoforge:add_spawns','biomes':'#yuanxian:has_'+id,'spawners':[{'type':'yuanxian:'+id,'weight':m['spawn_weight'],'minCount':m['spawn_group'][0],'maxCount':m['spawn_group'][1]}]})
        formula='formula_'+pill
        medicine_recipes[pill]={'id':pill,'formula':'yuanxian:'+formula,'ingredients':['yuanxian:'+mid,*m['alchemy_herbs']],'fuel_count':m['fuel_count'],'duration_ticks':m['brew_ticks'],'output':'yuanxian:pill_'+pill,'output_count':m['output_count'],'minimum_aptitude':m['minimum_aptitude'],'quality_tier':m['alchemy_tier'],'difficulty':m['alchemy_difficulty'],'minimum_furnace':'single'}
        fr['traits'][trait]={'costs':{'yuanxian:'+mid:m['trait_cost']},'values':c['traits'][trait]['values']}
        for recipe in fr['recipes']:
            if recipe['id'] in ('qingfeng_sword','lingxiao_spear') and trait not in recipe['traits']:recipe['traits'].append(trait)
    # 更新战备丹方时保留已展示的顺序，新丹方追加到末尾。
    ar['recipes']=[medicine_recipes.pop(recipe['id'],recipe) for recipe in ar['recipes']]+list(medicine_recipes.values())
    add('data/yuanxian/alchemy/rules.json',ar);add('data/yuanxian/forging/rules.json',fr)
    index=json.loads((res/'data/yuanxian/beast/index.json').read_text())
    # schema-1 index is a list wrapped under beasts.
    entries=index['beasts']
    for m in c['mobs']:
        if m['moves'] and 'yuanxian:'+m['id'] not in entries:entries.append('yuanxian:'+m['id'])
    add('data/yuanxian/beast/index.json',index)
    for loc,lang in langs.items():add(f'assets/yuanxian/lang/{loc}.json',lang)
    guide=['---','navigation:','  title: 野外历练与战利品','  parent: topics/wilds.md','  position: 20','  icon: yuanxian:qingfeng_sword','---','','# 野外历练与战利品','','六种普通敌对生物按群系自然出现。出生境界由当地地区确定，搬迁和重载不重抽。','','主材稳定掉落；每种既能炼丹，也能为青锋剑或凌霄枪选择一种专长。新旧专长互斥，已有炼灵器物不会自动重铸。','','战备丹方可从古迹宝箱、商行特供或宗门琳琅阁取得，也能用炼丹研究手记复原。学会后，用青铜丹炉或丹炉阵炼制。丹药按种类冷却，同种药效结束后才能再服用该丹。当前药效显示在生命条上方。','']
    for m in c['mobs']:
        extra = other_pills[m['material_id']]
        medicine = '- 炼丹：' + m['pill'] + '。' + m['pillEffect']
        if extra:
            medicine += m['material'] + '还可用来炼制' + '、'.join(extra) + '。'
        guide += ['## '+m['name'],'',m['habitat'], '',m['fight']+' 应对：'+m['counter'],'','- 主材：'+m['material'],medicine,'- 炼器：'+m['trait']+'。'+m['traitEffect'],'']
    out[root/'guidebook/getting_started/wilderness_roster.md']=('\n'.join(guide)+'\n').encode()
    return out

def removed_formula_paths(root=ROOT):
    for mob in catalogue()['mobs']:
        for folder in ('recipe', 'advancement/recipes/misc'):
            yield root / 'src/main/resources/data/yuanxian' / folder / f"formula_{mob['pill_id']}.json"


def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--check',action='store_true');args=parser.parse_args();bad=[]
    for obsolete in removed_formula_paths():
        if obsolete.exists():
            if args.check: bad.append(str(obsolete.relative_to(ROOT)))
            else: obsolete.unlink()
    for path,data in outputs().items():
        if not path.exists() or path.read_bytes()!=data:
            if args.check:bad.append(str(path.relative_to(ROOT)))
            else:path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)
    if bad:print('\n'.join('STALE '+p for p in bad));return 1
    print('wilderness roster: '+('up to date' if args.check else 'generated'));return 0
if __name__=='__main__':raise SystemExit(main())

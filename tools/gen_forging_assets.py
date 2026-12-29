#!/usr/bin/env python3
"""Forging resources: iron/copper ding, existing pattern books and acquisition assets."""
import argparse
import json
from pathlib import Path
import sys
ROOT=Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:sys.path.insert(0,str(ROOT))
from tools.forging import armor_sets,ding,materials,acquisition,workshop,infusion,foundry
LANG={
 'tag.item.c.spirit_stones.low_grade':('Low-Grade Spirit Stones','下品灵石'),
 'block.yuanxian.forging_table':('Forging Ding','炼器鼎'),
 'item.yuanxian.pattern_qingfeng_sword':('Pattern: Qingfeng Sword','青锋剑器谱'),
 'item.yuanxian.pattern_lingxiao_spear':('Pattern: Lingxiao Spear','凌霄枪器谱'),
 'tooltip.yuanxian.forging.pattern_learn':('Use to permanently learn this pattern.','右键使用，永久学会此器谱。'),
 'message.yuanxian.forging.formula_learned':('Learned %s','已学会：%s'),
 'message.yuanxian.forging.formula_known':('Already learned %s','已经学会：%s'),
 'tooltip.yuanxian.forging.mark':('%s · %s','%s · %s'),
 'forging.yuanxian.quality.0':('Mundane','凡品'),
 'tooltip.yuanxian.forging.sharp':('Forging attack bonus: +%s','炼器攻击加成：+%s'),
 'tooltip.yuanxian.forging.channeling':('Sword Qi cost reduction: %s%%','剑气耗灵降低：%s%%'),
 'tooltip.yuanxian.forging.tough':('Durability and repair yield: ×%s','耐久与维修效率：×%s'),
}
for i,(en,zh) in enumerate([('Lower','下品'),('Middle','中品'),('Upper','上品'),('Perfect','极品')],1):LANG[f'forging.yuanxian.quality.{i}']=(en,zh)
for key,en,zh in [('sharp','Sharp','锋锐'),('channeling','Channeling','导灵'),('tough','Tough','坚韧')]:LANG[f'forging.yuanxian.trait.{key}']=(en,zh)
SCREEN={
 'forge':('Forge','炼制'),'repair':('Repair','维修'),'cap':('Quality cap: %s','品质上限：%s'),
 'awaken':('Awaken before forging','觉醒后可炼制'),'costs':('Materials from inventory','从背包消耗以下材料'),
 'slots':('In → Out','维修 / 产物'),'learn_hint':('Use the matching pattern first.','先右键使用对应器谱。'),
 'forge_hint':('Forge one weapon. Quality is rolled within your aptitude cap. Take the output before forging again.','每次炼制一件，随机品质不超过资质上限。取走产物后才能再次炼制。'),
 'repair_hint':('Put a damaged sword or spear in the left slot. Repair preserves quality, name and enchantments. Costs per use:','将受损剑枪放入左槽。维修保留品质、命名与附魔。每次消耗：'),
 'trait.sharp':('Edge-tempering sand increases attack damage. Quality improves the bonus.','淬锋砂提高攻击伤害，品质越高加成越大。'),
 'trait.channeling':('Reduces the spiritual power cost of learned Sword Qi.','降低已学剑气的耗灵。'),
 'trait.tough':('Increases durability and repair yield.','提高最大耐久和单次维修量。'),
 'unsupported':('This weapon has no matching Qi skill yet.','此武器暂时没有对应的耗灵主动技。'),
 'status.0':('Choose a pattern and trait.','选择器谱和专长。'),'status.1':('Pattern not learned.','尚未学会器谱。'),
 'status.2':('Awaken first.','请先觉醒。'),'status.3':('Take the output first.','请先取走产物。'),
 'status.4':('Missing materials.','背包材料不足。'),'status.5':('Insert a damaged weapon.','请放入受损剑枪。'),
 'status.6':('Check repair slot / trait.','检查维修槽或专长。'),'status.7':('Forged. Take the weapon.','炼制完成，请取走。'),
 'status.8':('Repaired. Take the weapon.','维修完成，请取走。')}
LANG.update({'screen.yuanxian.forging.'+k:v for k,v in SCREEN.items()})
LANG.update(materials.lang())
LANG.update(acquisition.LANG)
LANG.update(workshop.LANG)
LANG.update(foundry.lang())
# New player-facing text stays Chinese in both locale files.
for key, value in {
 'title':'炼器', 'materials':'起坯主材', 'output':'成品', 'workshop':'锻造制作',
 'pattern':'需先研读器谱', 'no_pattern':'无需学习器谱',
 'pattern_hint':'器谱只需学习一次，制作时不消耗器谱。',
 'quality':'成器品质由装配时的炼器资质决定，图中不指定品质。',
 'overview':'普通鼎起坯或自动制作；手工使用窑、锻台和组装台，成品在多方块鼎炼灵。',
 'auxiliaries':'仅列起坯主材；煤炭、淬火用水和后续炼灵材料另备。',
}.items():LANG['jei.yuanxian.forging.'+key]=(value,value)
for key, value in {
    'message.yuanxian.life.reason.harvest_herbs': '药材已熟，该去收获入库了。',
    'forging.yuanxian.trait.seek_vein': '寻脉',
    'forging.yuanxian.trait.replant_tree': '补种',
    'forging.yuanxian.trait.grade_ground': '挖高补低',
    'forging.yuanxian.trait.harvest_herbs': '留茬采药',
    'screen.yuanxian.forging.trait.seek_vein': '挖矿后记住矿种。潜行右键敲击洞壁，消耗灵力寻找同种矿石。品质提高搜索距离。',
    'screen.yuanxian.forging.trait.replant_tree': '潜行右键砍伐天然树。伐完后在树根的位置补种同种树苗。',
    'screen.yuanxian.forging.trait.grade_ground': '潜行右键地面取高度，再潜行右键选择施工区。将挖出的泥土用来填低处。',
    'screen.yuanxian.forging.trait.harvest_herbs': '右键收获成熟灵植并留根，植株回到生长期。品质越高，额外收获的机会越大。',
    'workshop.yuanxian.specialty.seek_sample': '先用这把镐挖一种矿石。',
    'workshop.yuanxian.specialty.seek_qi': '灵力不足，无法寻脉。',
    'workshop.yuanxian.specialty.seek_empty': '附近的岩石没有传来同种矿石的回响。',
    'workshop.yuanxian.specialty.seek_direct': '岩壁正后方有同种矿石。',
    'workshop.yuanxian.specialty.seek_found': '附近有同种矿石，留意岩壁上的光点。',
    'workshop.yuanxian.specialty.tree_unavailable': '这棵树暂时无法伐后补种。',
    'workshop.yuanxian.specialty.grade_height': '已记下高度 %s，潜行右键选择施工地面。',
    'workshop.yuanxian.specialty.grade_result': '挖掉 %s 格，回填 %s 格。',
    'workshop.yuanxian.specialty.grade_empty': '这片地面没有可以处理的土方。请重新选取高度。',
    'workshop.yuanxian.specialty.herbs_bonus': '额外收获 %s 份药材。',
}.items():LANG[key]=(value,value)
ZH = {
    **workshop.MANUAL_HINTS,
    'screen.yuanxian.ingot_forge.operation.4': '器谱',
    'screen.yuanxian.ingot_forge.action.4': '制作器谱',
    'screen.yuanxian.ingot_forge.search': '找器谱或套装',
    'screen.yuanxian.ingot_forge.no_match': '没有匹配的器谱',
    'screen.yuanxian.foundry.search': '搜器物或套装',
    'screen.yuanxian.foundry.no_match': '未找到器物',
}
def encoded(value):return (json.dumps(value,ensure_ascii=False,indent=2)+'\n').encode()
def language_outputs(root=ROOT):
    from tools.immortal_implements import content
    files={}
    names=workshop.tool_language(root)
    for lang,i in [('en_us',0),('zh_cn',1)]:
        path=root/f'src/main/resources/assets/yuanxian/lang/{lang}.json'
        current=json.loads(path.read_text());current.update({k:v[i] for k,v in LANG.items()});current.update(names)
        if lang == 'zh_cn':
            from tools.forging import industry_assets
            current.update(acquisition.minerals.language(root))
            current.update(industry_assets.language(root))
            current.update(ZH)
            current.update(armor_sets.language(armor_sets.pieces(root),workshop.STAGES,workshop.STAGE_NAMES))
            current.update(content.lang(root,workshop.STAGES,workshop.STAGE_NAMES))
        files[path]=encoded(workshop.prune_language(current,root))
    return files
def outputs(root=ROOT):
    from tools.forging import industry_prices
    path, prices = industry_prices.output(root / 'src/main/resources/data/yuanxian')
    files={path: prices}
    def add(p,v):files[root/'src/main/resources'/p]=encoded(v)
    add('assets/yuanxian/blockstates/forging_table.json',{'variants':{'':{'model':'yuanxian:block/forging_table'}}})
    add('assets/yuanxian/models/block/forging_table.json',{'parent':'minecraft:block/smithing_table'})
    add('assets/yuanxian/models/item/forging_table.json',{'parent':'yuanxian:block/forging_table'})
    add('data/yuanxian/loot_table/blocks/forging_table.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'yuanxian:forging_table'}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
    def shapeless(id,items,output=None):add('data/yuanxian/recipe/'+id+'.json',{'type':'minecraft:crafting_shapeless','category':'misc','ingredients':[{'tag':i[1:]} if i.startswith('#') else {'item':i} for i in items],'result':{'id':'yuanxian:'+(output or id),'count':1}})
    shapeless('forging_table',['minecraft:smithing_table','#c:spirit_stones/low_grade'])
    # Raw dark iron is the mining product; only the smelted result is an ingot.
    for kind,ticks in [('smelting',200),('blasting',100)]:
        rid='xuantie_ingot_from_'+kind
        add('data/yuanxian/recipe/'+rid+'.json',{'type':'minecraft:'+kind,'category':'misc',
            'ingredient':{'item':'yuanxian:raw_xuantie'},
            'result':{'id':'yuanxian:xuantie_ingot','count':1},'experience':0.7,'cookingtime':ticks})
        add('data/yuanxian/advancement/recipes/misc/'+rid+'.json',{
            'parent':'minecraft:recipes/root',
            'criteria':{
                'has_raw_xuantie':{'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':['yuanxian:raw_xuantie']}]}},
                'has_the_recipe':{'trigger':'minecraft:recipe_unlocked','conditions':{'recipe':'yuanxian:'+rid}}},
            'requirements':[['has_raw_xuantie','has_the_recipe']],
            'rewards':{'recipes':['yuanxian:'+rid]}})
    for id,material in [('qingfeng_sword','minecraft:quartz'),('lingxiao_spear','minecraft:iron_ingot')]:
        name='pattern_'+id
        shapeless(name,['minecraft:book',material,'#c:spirit_stones/low_grade'])
    for lang,i in [('en_us',0),('zh_cn',1)]:
        path=root/f'src/main/resources/assets/yuanxian/lang/{lang}.json'
        current=json.loads(path.read_text());current.pop('tooltip.yuanxian.forging_material.craft',None);current.update({k:v[i] for k,v in LANG.items()});files[path]=encoded(current)
    path=root/'src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json'
    tag=json.loads(path.read_text());tag['values']=list(dict.fromkeys([*tag['values'],'yuanxian:forging_table']));files[path]=encoded(tag)
    files.update(ding.outputs(root))
    files.update(materials.outputs(root))
    files.update(acquisition.outputs(root))
    workshop_files=workshop.outputs(root)
    forge_rules=json.loads(workshop_files[root/'src/main/resources/data/yuanxian/forging/rules.json'])
    files.update(infusion.outputs(root,rules=forge_rules))
    for generated in (workshop_files, foundry.outputs(root)):
        for path, data in generated.items():
            if path in files and path.parent.name == 'lang':
                merged = json.loads(files[path]); merged.update(json.loads(data)); files[path] = encoded(merged)
            elif path.name == 'pickaxe.json' and path in files:
                merged = json.loads(files[path])
                merged['values'] = list(dict.fromkeys([*merged['values'], *json.loads(data)['values']]))
                files[path] = encoded(merged)
            else:
                files[path] = data
    # Workshop reads the on-disk lang, so re-apply the authored base strings last;
    # otherwise stale material names can overwrite the current ones.
    names=workshop.tool_language(root)
    for lang,i in [('en_us',0),('zh_cn',1)]:
        path=root/f'src/main/resources/assets/yuanxian/lang/{lang}.json'
        data=json.loads(files[path]);data.update({k:v[i] for k,v in LANG.items()});data.update(names)
        if lang == 'zh_cn':data.update(acquisition.minerals.language(root));data.update(ZH)
        files[path]=encoded(workshop.prune_language(data,root))
    return files
def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--check',action='store_true');p.add_argument('--lang-only',action='store_true',help='Only update/check the authored forging language keys');p.add_argument('--preview',action='store_true');p.add_argument('--materials-preview',action='store_true');a=p.parse_args();stale=[]
    for path,data in (language_outputs() if a.lang_only else outputs()).items():
        if a.check:
            if not path.exists() or path.read_bytes()!=data:stale.append(str(path.relative_to(ROOT)))
        else:path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)
    from tools.forging.tool_models import retired_tool_meshes
    retired=[] if a.lang_only else list(materials.retired_paths(ROOT))+workshop.retired_paths(ROOT)+list(retired_tool_meshes(ROOT))
    if not a.lang_only:
        retired.append(ROOT/'src/main/resources/data/yuanxian/recipe/jindan_jinwu_gauntlet.json')
    crafts=json.loads((ROOT/'src/main/resources/data/yuanxian/forging/workshop.json').read_text())['crafts']
    for craft in ([] if a.lang_only else crafts):
        rid=craft['recipe']
        retired.extend(ROOT/f'src/main/resources/assets/yuanxian/textures/item/workpiece_{rid}_{stage}.png' for stage in workshop.STAGES)
        if rid.startswith('forged_'):retired.append(ROOT/f'src/main/resources/assets/yuanxian/textures/item/{rid}.png')
    if not a.lang_only:retired.extend(workshop.retired_workpieces(ROOT))
    for path in retired:
        if path.exists():
            if a.check:stale.append(str(path.relative_to(ROOT)))
            else:path.unlink()
    if stale:print('\n'.join(stale));return 1
    print('Forging assets '+('match' if a.check else 'generated'))
    if a.preview:ding.preview()
    if a.materials_preview:materials.preview()
    return 0
if __name__=='__main__':raise SystemExit(main())

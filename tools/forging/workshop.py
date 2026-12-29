"""Authored forge silhouettes, restrained paper UI and vanilla-backed metal sound events."""
import json
import re
from pathlib import Path
from tools.gen_alchemy_assets import Canvas,png
from tools.gen_flying_swords import XUANTIE_NAME
from tools.forging.tool_models import added_tools
ROOT=Path(__file__).resolve().parents[2]
STAGES=('rough','shaped','quenched')
NAMES={'qingfeng_sword':('Qingfeng sword','青锋剑'),'lingxiao_spear':('Lingxiao spear','凌霄枪'),
       'forged_pickaxe':('Forged pickaxe','玄铁镐'),'forged_axe':('Forged axe','玄铁斧'),
       'forged_shovel':('Forged shovel','玄铁铲'),'forged_hoe':('Forged hoe','玄铁锄')}
ARMOR_NAMES={'xuantie_helmet':'玄铁盔','xuantie_chestplate':'玄铁甲','xuantie_leggings':'玄铁腿甲','xuantie_boots':'玄铁靴'}
ARMOR_EARNED_HINT='穿戴此甲承受敌对生物伤害可积累历练，主动近战收益较少；环境伤害和背包携带不增加历练。'
STAGE_NAMES=[('Rough billet','粗坯'),('Shaped blank','成形坯'),('Quenched blank','淬火坯')]
DING_REALMS={'yuanxian:golden_core','yuanxian:nascent_soul','yuanxian:spirit_transformation'}
MANUAL_HINTS = {
    'workshop.yuanxian.manual.hammer_hint': '潜行右键锻器台锻打，潜行右键相邻加热窑转移器物。',
    'workshop.yuanxian.manual.take_first': '台上已有器物，请先取回。',
    'workshop.yuanxian.status.17': '关闭面板后，持锤潜行右键锻打。',
}
LANG={
 'item.yuanxian.rideable_flying_sword':('Black Iron Flying Sword',XUANTIE_NAME),
 'item.yuanxian.pattern_xuantie_flying_sword':(XUANTIE_NAME+'器谱',)*2,
 'workshop.yuanxian.status.15':('Take the implement to a forging ding for spirit infusion.','炼灵须移步炼器鼎，器物可随身带走。'),
 'workshop.yuanxian.strike_gain.attack':('This strike: +%s attack','此锤收益：攻击 +%s'),
 'workshop.yuanxian.strike_gain.speed':('This strike: +%s%% work speed','此锤收益：效率 +%s%%'),
 'workshop.yuanxian.strike_gain.durability':('This strike: +%s%% durability','此锤收益：耐久 +%s%%'),
 'workshop.yuanxian.strike_gain.qi':('This strike: %s%% less Qi','此锤收益：节灵 %s%%'),
 'block.yuanxian.forging_anvil':('Smithing hearth','锻器台'),
 'tag.item.yuanxian.forging_fuels':('Coal or charcoal','煤炭或木炭'),
 'workshop.yuanxian.title':('Forge','锻器'),
 'workshop.yuanxian.seal':('工','工'),
 'workshop.yuanxian.patterns':('Patterns','器谱'),
 'workshop.yuanxian.resume':('Keep this piece; continue at a smithing hearth or forging ding.','在工位界面取放，或潜行右键快速取放。'),
 'workshop.yuanxian.formed':('Shaping %s / %s','成形 %s / %s'),
 'workshop.yuanxian.experience':('Experience %s · %s strikes ready','历练 %s · 可锻 %s 次'),
 'workshop.yuanxian.tempering':('Tempering %s / %s','再锻 %s / %s'),
 'workshop.yuanxian.bonus.attack':('Tempered attack +%s','再锻攻击 +%s'),
 'workshop.yuanxian.bonus.speed':('Tempered work speed +%s%%','再锻效率 +%s%%'),
 'workshop.yuanxian.bonus.durability':('Tempered durability +%s%%','再锻耐久 +%s%%'),
 'workshop.yuanxian.bonus.qi':('Tempered Qi saving %s%%','再锻节灵 %s%%'),
 'workshop.yuanxian.heat.cold':('Cold · reheat','已冷 · 须回炉'),
 'workshop.yuanxian.heat.hot':('Ready for the hammer','火候正好'),
 'workshop.yuanxian.heat.none':('Prepare a billet','备料起坯'),
 'workshop.yuanxian.directions':('Tempering direction','再锻所向'),
 'workshop.yuanxian.traits':('Spirit affinity','炼灵专长'),
 'workshop.yuanxian.path.1':('Edge / work','精工'),
 'workshop.yuanxian.path.2':('Endurance','耐用'),
 'workshop.yuanxian.path.3':('Qi flow','导灵'),
 'workshop.yuanxian.path_hint.1':('Each strike improves attack for weapons, work speed for tools.','每锤提高兵器攻击，或工具采掘效率。'),
 'workshop.yuanxian.path_hint.2':('Each strike permanently increases maximum durability.','每锤永久提高最大耐久。'),
 'workshop.yuanxian.path_hint.3':('Each strike reduces Qi costs. Requires an infused compatible weapon.','每锤降低耗灵；须为可导灵且已经炼灵的兵器。'),
 'workshop.yuanxian.treatment':('Heat treatment','热处理取向'),
 'workshop.yuanxian.treatment.0':('Balanced','中和'),
 'workshop.yuanxian.treatment.1':('Edge','保刃'),
 'workshop.yuanxian.treatment.2':('Tough','韧性'),
 'workshop.yuanxian.treatment_hint.0':('Half edge/work and half durability benefit. Fixed on quenching.','兼顾刃口与耐用，淬火时定下取向。'),
 'workshop.yuanxian.treatment_hint.1':('More attack or work speed. Fixed on quenching.','侧重攻击或采掘效率，淬火时定下取向。'),
 'workshop.yuanxian.treatment_hint.2':('More durability. Fixed on quenching.','侧重耐久，淬火时定下取向。'),
 'workshop.yuanxian.per_strike':('Next: %s exp + materials','每锤：%s 历练及辅材'),
 'workshop.yuanxian.hold':('Hold to hammer; release to stop.','持锤潜行时按住右键连续锻打。'),
 'workshop.yuanxian.mode.training':('Train','再锻'),
 'workshop.yuanxian.cap':('Spirit quality: %s','炼灵上限：%s'),
 'workshop.yuanxian.cap_locked':('Awaken to infuse','觉醒后可炼灵'),
 'workshop.yuanxian.costs':('Consumes:','消耗：'),
 'workshop.yuanxian.no_cost':('No extra materials','无额外耗材'),
 'workshop.yuanxian.input':('In','器物'),
 'workshop.yuanxian.output':('Out','成器'),
 'workshop.yuanxian.take':('Take the finished item','请取走成器'),
 'workshop.yuanxian.inventory':('Belongings','行囊'),
 'workshop.yuanxian.earned_hint':('Use the item to earn more experience. Placed/reworked blocks do not count.','使用器物积累历练；人工放置或重复采集不计入。'),
 'workshop.yuanxian.stage.5':('Finished implement','器身已成'),
}
# New UI text is Chinese; compatibility language files retain their existing entries.
for key,value in {
 'infusion.title':'装备炼灵', 'infusion.equipment':'待炼装备',
 'infusion.page':'专长 %s / %s ›', 'infusion.empty_traits':'放入装备后选择专长',
 'infusion.hint':'炼灵保留成器品质，完成后右键鼎取回。', 'infusion.working':'正在炼灵…',
 'infusion.quality':'成器品质：%s', 'infusion.quality_missing':'尚未确定成器品质',
 'status.18':'该操作不属于当前工位。',
 'status.19':'鼎中已有器物，待炼成取回后再用。',
 'status.20':'须先锻造成器并确定品质，再进行炼灵。',
 'world.running':'灵气正在入器，稍候取回。', 'world.owned':'这是其他人的器物。',
 'world.taken':'已取回鼎中器物。',
}.items():LANG['workshop.yuanxian.'+key]=(value,value)
for i,names in enumerate(STAGE_NAMES):LANG[f'workshop.yuanxian.stage.{i}']=names
for k,v in {'start':('Prepare billet','起坯'),'heat':('Reheat','入火'),'strike':('Hammer','锻打'),'quench':('Quench','淬火'),
            'assemble':('Fit handle','装柄'),'infuse':('Infuse','炼灵'),
            'repair':('Repair','修补'),'idle':('At rest','待作'),'copper':('Spirit copper','赤铜灌灵')}.items():LANG['workshop.yuanxian.action.'+k]=v
STATUSES=[('Prepare a billet, or insert an unfinished piece or implement.','可起新坯，也可放入器坯或成品续作。'),
('Take the finished item first.','先取走成器。'),('This operation does not match the current stage.','此工序不适用于当前阶段。'),
('The piece is cold. Reheat before striking or quenching.','器物已冷，请先入火再锻打或淬火。'),('Materials are missing; nothing was spent.','材料不足，本次未扣除。'),
('Use this item to earn experience before tempering it again.','历练不足，携此器历练后再锻。'),('This implement has reached its tempering limit.','此器已达可锻上限。'),
('Awaken before infusing; ordinary smithing is available now.','觉醒后可炼灵；普通锻造不受限制。'),('Read the matching pattern first.','须先研读对应器谱。'),
('Insert a piece, or empty the work slot before preparing a new one.','请放入器物；起新坯前须清空器物槽。'),('The current motion is finishing.','当前工序尚未结束。'),
('This direction or affinity is not available on this implement.','此器不支持该方向或专长。'),('Complete shaping first.','先完成锻打成形。'),
('Strike committed.','此锤已成。'),('Operation complete. Continue, or take the piece away.','此序已毕，可续作或取走保存。')]
for i,v in enumerate(STATUSES):LANG[f'workshop.yuanxian.status.{i}']=v
for recipe,names in NAMES.items():
 if recipe.startswith('forged_'):
  LANG['item.yuanxian.'+recipe]=names
  LANG['item.yuanxian.pattern_'+recipe]=('Pattern: '+names[0],names[1]+'器谱')
 for stage,stage_names in zip(STAGES,STAGE_NAMES):
  LANG[f'item.yuanxian.workpiece_{recipe}_{stage}']=(names[0]+' · '+stage_names[0],names[1]+'·'+stage_names[1])

for stage,names in zip(STAGES,STAGE_NAMES):
 LANG[f'item.yuanxian.workpiece_xuantie_flying_sword_{stage}']=(XUANTIE_NAME+'·'+names[1],)*2


def panel(infusion=False):
    rows=[]
    for y in range(234):
        row=[]
        for x in range(316):
            grain=((x*29+y*17+x*y*3)%11)//4-1
            base=(219,207,178) if 4<x<311 and 4<y<229 else (53,52,44)
            if not infusion and 8<x<82 and 26<y<128:base=(207,191,157)
            if not infusion and 87<x<209 and 26<y<124:base=(193,179,149)
            if 140<x<308 and 146<y<229:base=(47,51,46)
            if x in (3,312) or y in (3,230):base=(139,112,70)
            if (not infusion and x in (85,211) and 27<y<126) or (y==144 and 10<x<306):base=(155,136,100)
            row.append(tuple(max(0,min(255,n+grain)) for n in base)+(255,))
        rows.append(row)
    return rows


def anvil_sprite():
    c=Canvas();c.poly([(2,9),(26,9),(30,11),(25,14),(20,14),(19,21),(25,24),(25,27),(7,27),(7,24),(12,21),(11,14),(5,13)],(40,43,42))
    c.rect(5,9,25,11,(133,141,132));c.line(6,9,24,9,(193,195,170));c.rect(13,14,17,22,(68,76,72));c.rect(8,24,24,25,(81,87,78));return c.rows


def hammer_sprite():
    c=Canvas();c.rect(14,11,17,29,(47,33,24));c.rect(15,12,16,28,(135,86,44));c.rect(7,5,24,13,(38,43,42));c.rect(8,6,22,11,(104,120,115));c.rect(8,6,22,7,(190,196,174));c.rect(10,11,22,12,(65,76,71));c.rect(14,8,17,12,(144,101,56));return c.rows


def stages(kind,tier):
    """金丹起在多方块鼎直接成器，没有器坯；护甲和拳套淬火后就是成品。"""
    if tier in DING_REALMS:return ()
    return STAGES[:2] if kind in ('helmet','chestplate','leggings','boots','gauntlet') else STAGES


def workpieces(root=ROOT):
    base=root/'src/main/resources/data/yuanxian/forging'
    tiers={r['id']:r['quality_tier'] for r in json.loads((base/'rules.json').read_text())['recipes']}
    return {f"workpiece_{c['recipe']}_{stage}" for c in json.loads((base/'workshop.json').read_text())['crafts']
            for stage in stages(c['kind'],tiers[c['recipe']])}


def prune_language(data,root=ROOT):
    """各套装的命名函数按全部阶段写名，这里去掉没有注册的器坯。"""
    valid={'item.yuanxian.'+name for name in workpieces(root)}
    for key in [k for k in data if k.startswith('item.yuanxian.workpiece_') and k not in valid]:del data[key]
    for key in ('workshop.yuanxian.stage.3','workshop.yuanxian.stage.4','workshop.yuanxian.action.temper','workshop.yuanxian.action.grind',
                'workshop.yuanxian.action.armor.assemble','workshop.yuanxian.action.armor.grind',
                'subtitles.yuanxian.forging.temper','subtitles.yuanxian.forging.grind'):data.pop(key,None)
    return data


def retired_paths(root=ROOT):
    # Armor patterns are sold by the pill merchant; remove their former workbench recipes.
    return [root/f'src/main/resources/data/yuanxian/recipe/pattern_{recipe}.json'
            for recipe in ARMOR_NAMES]


def retired_workpieces(root=ROOT):
    """去掉的阶段和没有注册的器坯，连同再没有模型引用的网格。"""
    models=root/'src/main/resources/assets/yuanxian/models'
    current=workpieces(root)
    dead={path for path in (models/'item').glob('workpiece_*.json') if path.stem not in current}
    dead|={path for path in (models/'block/workshop').glob('*.json') if re.search(r'_[34](_hot)?$',path.stem)}
    if not dead:return []
    used=set()
    for path in models.rglob('*.json'):
        if path not in dead:used|=set(re.findall(r'"yuanxian:models/equipment/forging/([^"]+)[.]obj"',path.read_text()))
    meshes=[path for path in (models/'equipment/forging').glob('*.obj') if path.stem not in used]
    return sorted(dead)+[file for path in meshes for file in (path,path.with_suffix('.mtl'))]


def tool_language(root):
    lang={}
    for rid,_,name,_ in added_tools(root):
        lang[f'item.yuanxian.{rid}']=name
        lang[f'item.yuanxian.pattern_{rid}']=name+'器谱'
        for stage,(_,label) in zip(STAGES,STAGE_NAMES):
            lang[f'item.yuanxian.workpiece_{rid}_{stage}']=name+'·'+label
    return lang

def outputs(root=ROOT):
    base=root/'src/main/resources';out={};encode=lambda o:(json.dumps(o,ensure_ascii=False,indent=2)+'\n').encode()
    def add(path,obj):out[base/path]=encode(obj)
    add('assets/yuanxian/font/forge_detail.json',{'providers':[
        {'type':'ttf','file':'yuanxian:book.ttf','size':10.0,'oversample':4.0,'shift':[0.0,0.0],'skip':'回'},
        {'type':'ttf','file':'yuanxian:panel_body.ttf','size':10.0,'oversample':4.0,'shift':[0.0,0.0]},
        {'type':'reference','id':'minecraft:default'}]})
    out[base/'assets/yuanxian/textures/gui/equipment_infusion_panel.png']=png(panel(infusion=True))
    from tools.forging import armor_sets
    from tools.immortal_implements import content
    equipment=armor_sets.pieces(root)
    forging,config=armor_sets.configs(root,equipment)
    forging,config=content.configs(root,forging,config)
    add('data/yuanxian/forging/implement_tools.json',list(content.tools(root)))
    add('data/yuanxian/forging/rules.json',forging)
    add('data/yuanxian/forging/workshop.json',config)
    for recipe in forging['recipes']:
        if recipe['id'].startswith('forged_'):
            pattern = recipe['pattern'].split(':')[1]
            metal = recipe['infusion_material']
            ingredient = {'tag': metal[1:]} if metal.startswith('#') else {'item': metal}
            add(f'data/yuanxian/recipe/{pattern}.json', {'type': 'minecraft:crafting_shapeless',
                'ingredients': [{'item': 'minecraft:book'}, ingredient], 'result': {'id': recipe['pattern']}})
    tool_tags={}
    for rid,kind,_,material in added_tools(root):
        pattern='pattern_'+rid
        add(f'data/yuanxian/recipe/{pattern}.json',{'type':'minecraft:crafting_shapeless','category':'equipment',
            'ingredients':[{'item':'minecraft:book'},{'item':material['ingot']},{'tag':'c:spirit_stones/low_grade'}],
            'result':{'id':'yuanxian:'+pattern,'count':1}})
        tool_tags.setdefault(kind,[]).append('yuanxian:'+rid)
    for spec in content.items(root):
        if spec['kind'] in content.TOOLS:
            tool_tags.setdefault(spec['kind'],[]).append('yuanxian:'+spec['id'])
    for kind,items in tool_tags.items():
        path=f'data/minecraft/tags/item/{kind}s.json'
        tag=json.loads((base/path).read_text())
        tag['values']=list(dict.fromkeys(tag['values']+items))
        add(path,tag)
    for name,rows in [('panel',panel()),('anvil',anvil_sprite()),('hammer',hammer_sprite())]:out[base/f'assets/yuanxian/textures/gui/workshop_{name}.png']=png(rows)
    add('data/yuanxian/tags/item/forging_fuels.json',{'replace':False,'values':['minecraft:coal','minecraft:charcoal']})
    from tools.forging import anvil
    out.update(anvil.outputs(base))
    from tools.forging.models import Catalogue
    catalogue=Catalogue(root)
    out.update(catalogue.outputs())
    from tools.forging import patterns
    out.update(armor_sets.workpiece_models(base,equipment,workpieces(root),out))
    out.update(patterns.outputs(root,catalogue,recipes=forging['recipes'],equipment=equipment))
    from tools.forging import trough
    out.update(trough.outputs(base))
    add('assets/yuanxian/models/item/forging_anvil.json',{'parent':'yuanxian:block/forging_anvil','display':{'gui':{'rotation':[25,225,0],'scale':[.65,.65,.65]}}})
    add('data/yuanxian/loot_table/blocks/forging_anvil.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'yuanxian:forging_anvil'}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
    add('data/yuanxian/recipe/forging_anvil.json',{'type':'minecraft:crafting_shaped','pattern':['III','WWW','SSS'],'key':{'I':{'item':'minecraft:iron_ingot'},'W':{'tag':'minecraft:logs'},'S':{'item':'minecraft:cobblestone'}},'result':{'id':'yuanxian:forging_anvil'}})
    tagpath=base/'data/minecraft/tags/block/mineable/pickaxe.json';tag=json.loads(tagpath.read_text());tag['values']=sorted(set(tag['values'])|{'yuanxian:forging_anvil','yuanxian:forging_table','yuanxian:quenching_trough'});out[tagpath]=encode(tag)
    sounds_path=base/'assets/yuanxian/sounds.json';sounds=json.loads(sounds_path.read_text())
    for name in ('temper','grind'):sounds.pop('forging.'+name,None)
    events={'strike':[('block.anvil.use',1.55,.65),('block.anvil.use',1.7,.58),('block.anvil.use',1.4,.7)],
            'heat':[('item.firecharge.use',.65,.45)],'quench':[('block.fire.extinguish',.75,.7)],
            'assemble':[('block.smithing_table.use',.85,.6)],'infuse':[('block.amethyst_block.chime',.75,.6)],'repair':[('block.anvil.use',1.2,.55)]}
    for name,variants in events.items():
        key='forging.'+name;sounds[key]={'subtitle':'subtitles.yuanxian.'+key,'sounds':[{'name':'minecraft:'+e,'type':'event','pitch':p,'volume':v} for e,p,v in variants]}
    out[sounds_path]=encode(sounds)
    for lang,i in [('en_us',0),('zh_cn',1)]:
        path=base/f'assets/yuanxian/lang/{lang}.json';data=json.loads(path.read_text());data.update({k:v[i] for k,v in LANG.items()})
        for name in events:data['subtitles.yuanxian.forging.'+name]=LANG['workshop.yuanxian.action.'+name][i]
        out[path]=encode(data)
    path=base/'assets/yuanxian/lang/zh_cn.json'
    data=json.loads(out[path]);data['workshop.yuanxian.occupied']='此台正有人锻器，请稍候或使用另一座锻器台。';out[path]=encode(data)
    for recipe,name in ARMOR_NAMES.items():
        data['item.yuanxian.pattern_'+recipe]=name+'器谱'
        for stage,names in zip(STAGES,STAGE_NAMES):data[f'item.yuanxian.workpiece_{recipe}_{stage}']=name+'·'+names[1]
    data.update(armor_sets.language(equipment,STAGES,STAGE_NAMES))
    data.update(content.lang(root,STAGES,STAGE_NAMES))
    data.update({'workshop.yuanxian.recipe_page':'器谱 %s/%s ›',
        'workshop.yuanxian.armor_earned_hint':ARMOR_EARNED_HINT})
    data.update({
        'item.yuanxian.forging_hammer':json.loads((root/'equipment/workshop/hammer.json').read_text())['name'],
        **MANUAL_HINTS,
        'workshop.yuanxian.manual.panel_hint':'手持锻锤',
        'workshop.yuanxian.occupied':'此台正在操作，请稍候或使用另一座锻器台。',
    })
    data.update({
        'block.yuanxian.quenching_trough': '淬火水槽',
        'workshop.yuanxian.status.16': '须在锻台同层紧邻处摆放有水且空闲的淬火水槽。',
        'workshop.yuanxian.trough.empty': '空槽：用水桶注水，随后可在相邻锻器台淬火。',
        'workshop.yuanxian.trough.ready': '水已备好，可在相邻锻器台淬火；空桶可取回水。',
        'workshop.yuanxian.trough.busy': '正在淬火，请待器坯出水。',
        'workshop.yuanxian.trough.cost': '消耗相邻水槽内一桶水；水桶注水时已返还空桶。',
    })
    out[path]=encode(data)
    return out

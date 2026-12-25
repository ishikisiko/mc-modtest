#!/usr/bin/env python3
"""Generate bilingual GuideME exploration pages from the runtime configuration and language inputs."""
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def outputs(root=ROOT):
    data = json.loads((root/'src/main/resources/data/yuanxian/exploration/rules.json').read_text())
    bosses = {p['entity']: p for p in json.loads((root/'src/main/resources/data/yuanxian/exploration/bosses.json').read_text())['profiles']}
    files = {}
    for lang, prefix in [('zh_cn', ''), ('en_us', '_en_us/')]:
        words = json.loads((root/f'src/main/resources/assets/yuanxian/lang/{lang}.json').read_text())
        zh = lang == 'zh_cn'
        title = '探索、境界与城镇向导' if zh else 'Exploration, Realms and the Town Guide'
        lines = ['---', 'navigation:', f'  title: {title}', '  parent: topics/wilds.md', '  position: 10',
                 '  icon: minecraft:compass', '---', f'# {title}', '',
                 ('路线建议：凡人安家，炼气探索主世界，筑基深入下界，金丹准备末地。默认允许境界不足提前进入，装备、药水、地形和技巧也影响结果；管理员可另行启用传送门门槛。'
                  if zh else 'Suggested route: settle as a mortal, explore the Overworld in Qi Refining, venture into the Nether in Foundation, then prepare for the End in Golden Core. Early entry is allowed by default; gear, potions, terrain and skill still matter. Administrators can opt into native portal gates.'), '',
                 ('以下是低阶洲域的基础建议。高阶洲域会提高当地结构的建议境界、普通怪物范围与修炼奖励。'
                  if zh else 'These are baseline recommendations. Higher-realm Overworld regions raise local structure advice, ordinary encounters and cultivation rewards.'), '',
                 ('## 城镇向导' if zh else '## Town Guide'), '',
                 ('云山客栈接待区会从当地现有居民中安排一位向导，白天接待、夜间回客房。右键询问下一步，再点击聊天中的提示链接继续听 tips。每位玩家的境界、测灵传功状态和原版进度分别读取。'
                  if zh else 'An existing local resident becomes the guide in Yunshan’s inn reception area, on duty by day and resting at night. Right-click for your next step, then use the chat link for more tips. Advice reads each player’s realm, initiation and vanilla advancements separately.'), '',
                 ('`/exploration` 查看当前地点；`/exploration guide` 查看下一步；`/exploration guide tips` 再听一条；`/exploration guide side` 查看可选首领支线；`/exploration guide where` 查询已就位向导的位置；`/exploration catalogue` 查看全部基础建议。普通生存玩家可用，无需管理员权限。'
                  if zh else '`/exploration` shows your current location, `/exploration guide` your next step, `/exploration guide tips` another tip, `/exploration guide side` optional boss branches, `/exploration guide where` the assigned guide’s position, and `/exploration catalogue` all baseline advice. Available without operator permission.'), '',
                 ('没有空闲的当地人物或真实设施尚未加载时，岗位会空缺；不会凭空生成另一个人物。'
                  if zh else 'The role remains vacant if local candidates or observed facilities are unavailable; no new person is fabricated.'), '']
        if zh:
            lines.extend([
                '## 八州古迹', '',
                '开启结构生成后，修仙大陆每州各有两座塔院、两座古陵和两座山寨。在野外使用一只搜寻罗盘，会在舆图上标出本州最近一座还没上图的古迹，并开始追踪。罗盘在桥头杂货铺有售，江湖榜的「肃清野径」也会送一只。进入古迹后，输入 `/yuanxian dungeon` 能查看已完成的房间数、房间总数和赤匣开启条件。甲、乙两处各自记录进度。', '',
                '- 镇妖浮屠塔院：二、四、六层各有一道阵印。破印能让七层的镇塔剑灵少用一种招式。右击七层玉璧可以挑战剑灵，塔底石室的入口在后院。',
                '- 沉渊古陵地宫：同州两座古陵的下墓路线不同。照井环陵从浮桥下行，悬棺断谷走谷底，归潮水宫从水祠或东闸下墓，九门藏楼从高廊转入下层街巷。在祭殿看灯纹，去对应的两间墓室击败掌灯校尉。两灯熄灭后，从前殿石棺旁的铜边石阶下到三层深墓。沿途的支室数量随古陵而变。穿过宿卫殿就到镇棺殿。镇陵尸王近身会用左爪抓人，举起青铜钺时向侧面躲开。它俯身准备冲锋时，绕到殿柱后，等它撞停再反击。',
                '- 黑风悬崖大寨：西哨、东哨、高哨分别指挥长屋、锻坊和校场。先夺哨楼或清掉驻军都能减少援兵，东崖的前匣需要占领任意两座哨楼。', '',
                '古迹中有一半是原版箱，大家共用一份物品。每箱都有灵石，粮仓里能找到灵膳，药房里有丹药，锻坊和内库更容易找到本州境界的锭。', '',
                '铜箍木箱、青玉嵌匣和赤漆镇印匣分别为每位玩家保存物品。铜箱可以直接开，青玉匣要先清理对应战区。每座古迹的三只赤匣各有一张同名残卷，叠在一起后右击合卷。', '',
                '在古迹内靠近队友，输入 `/yuanxian dungeon invite 玩家名` 邀请，对方输入 `/yuanxian dungeon accept` 确认。每人至少参加一场战斗，才能共享同时在场的普通战果。首领战需亲自参加。用 `/yuanxian dungeon leave` 退出。', '',
                '遇到别人已经清过的房间，可右击地面印石补战，取得自己的开箱资格。补战没有额外掉落，已经开过的箱子保留原来的库存。', '',
                '## 江湖榜远征', '',
                '到千机阁江湖榜第二页接取山寨清剿或兽巢讨伐，按 <KeyBind id="key.yuanxian.open_cultivation_profile" /> 打开修仙面板，在「行迹」里选择进入远征。输入 `/expedition status` 可查本轮粮车或岩柱厅的方位，以及归程台的位置。暂离后再进入，仍是同一张图。', '',
                '清除必经守敌后，按进度条的提示找到归程台，右击磁石验核，回榜领取报酬。下次自己接同一委托，地图会换一种布局。', '',
            ])
        def realm(k):
            rid, stage = k['realm'], k['stage']
            if rid == 'yuanxian:mortal': return words['exploration.yuanxian.mortal']
            if rid == 'yuanxian:qi_refining': return words['exploration.yuanxian.qi'] % (stage+1)
            return words['exploration.yuanxian.realm_stage'] % (words['cultivation.realm.'+rid.replace(':','.')], words['exploration.yuanxian.stage.'+str(stage)])
        lines.extend(['## '+('主线路线' if zh else 'Main Route'), ''])
        for stage in data['milestones']:
            lines.append('- **'+words['exploration.yuanxian.guide.'+stage['id']]+'** ('+realm(stage['minimum'])+')')
            for tip in stage['tips']:
                lines.append('  - '+words['exploration.yuanxian.tip.'+tip])
        lines.extend(['', '## '+('可选首领支线' if zh else 'Optional Boss Branches'), '',
            ('以下支线不进入主线完成条件。监守者的正面击杀永远不是末地主线前置；古城可以潜行取物后撤离。'
             if zh else 'These branches do not gate the main route. Killing a warden is never required for End progress; ancient cities can be looted stealthily with a planned retreat.'), ''])
        for route in data['side_routes']:
            boss = bosses[route['entity']]
            stages = boss['cultivation']['stages']
            low, high = [realm({'realm': boss['realm'], 'stage': stage}) for stage in (min(stages), max(stages))]
            band = low if low == high else words['exploration.yuanxian.range'] % (low, high)
            lines.append('- **'+words['exploration.yuanxian.side.'+route['id']]+'** — '+band)
            for tip in route['tips']:
                lines.append('  - '+words['exploration.yuanxian.tip.'+tip])
        lines.extend(['', '## '+('可选传送门门槛' if zh else 'Optional Portal Gates'), '',
            ('规则默认关闭门槛，仅给建议。若管理员启用，仅通过原生维度门前往下界／末地时检查境界；返回主世界、同维度移动、管理员传送命令和非玩家实体保持原有行为。'
             if zh else 'Gates are disabled by default. When enabled, realm checks apply only to players entering the Nether or End through native dimension portals. Returning to the Overworld, same-dimension travel, administrator teleport commands and non-player entities keep their original behavior.'), ''])
        gates = data['portal_gates']
        lines.append(('默认门槛状态：' if zh else 'Default gate state: ')+str(gates['enabled']).lower())
        lines.append('')
        lines.append('- '+('下界：' if zh else 'Nether: ')+realm(gates['nether_minimum']))
        lines.append('- '+('末地：' if zh else 'End: ')+realm(gates['end_minimum']))
        lines.extend(['', ('服主可在实例目录的 `config/yuanxian-exploration-server.toml` 中设置 `[portal_gates] enabled = true`。若 `<世界目录>/serverconfig/` 中已有同名文件，该世界优先读取该覆盖文件；可手动创建以按世界设置。`defaultconfigs/` 的同名文件仅用于缺失基础配置时的初始化，不会为每个新世界自动创建覆盖文件。境界阈值仍以规则 JSON 为唯一来源。'
                           if zh else 'Server owners can set `[portal_gates] enabled = true` in the instance’s `config/yuanxian-exploration-server.toml`. An existing file of the same name in `<world>/serverconfig/` takes precedence for that world; create it manually for a world-specific override. A matching `defaultconfigs/` file initializes a missing base configuration; it does not automatically create an override for each new world. Realm thresholds remain owned by the rules JSON.'), ''])
        for dimension, name in [('minecraft:overworld', '主世界' if zh else 'Overworld'),
                                ('minecraft:the_nether', '下界' if zh else 'Nether'),
                                ('minecraft:the_end', '末地' if zh else 'End')]:
            lines.extend(['## '+name, ''])
            for l in data['locations']:
                if l['dimension'] != dimension: continue
                bounds = l['recommended']; a, b = realm(bounds['min']), realm(bounds['max'])
                band = a if a == b else words['exploration.yuanxian.range'] % (a,b)
                lines.append('- **'+words['exploration.yuanxian.location.'+l['id']]+'：'+band+'** — '+words['exploration.yuanxian.prepare.'+l['id']])
            lines.append('')
        lines.extend(['## '+('探索收益' if zh else 'Exploration Rewards'), '',
            ('指定原版箱子和普通/不祥试炼宝库会在原版战利品之外追加有限修炼物资，随所在地点的实际危险提高档次。刷怪掉落、可重复刷怪笼结算和村民交易不追加此奖励；开过的原版箱子不会补发。'
             if zh else 'Selected vanilla chests and normal/ominous vaults append bounded cultivation supplies alongside vanilla loot, scaled to local risk. Mob drops, repeatable spawner payouts and villager trades do not receive this bonus. Previously opened chests are not refilled.'), '',
            ('普通炼器鼎可以给铜锭灌注灵力，制成用于导灵和炼锭的赤铜锭。'
             if zh else 'A forging ding infuses copper with qi to make spirit copper for forging.'), '',
            ('末地城仅向原版有限箱子追加现有修炼物资和带功法数据的秘籍；潜影盒、龙息与末地船鞘翅保留各自原版价值。第二版为末影龙、凋灵、监守者和远古守卫者设置独立首领档，护甲与原版减伤仍只执行一次。'
             if zh else 'End cities append existing cultivation supplies and usable manuals only to finite native chests. Shulker boxes, dragon breath and ship elytra retain their native value. V2 defines independent profiles for the dragon, wither, warden and elder guardian; vanilla mitigation still runs once.'), ''])
        files[root/f'guidebook/{prefix}getting_started/exploration.md'] = '\n'.join(lines)
    return files


def main():
    parser=argparse.ArgumentParser();parser.add_argument('--check',action='store_true');args=parser.parse_args()
    stale=[]
    for path, text in outputs().items():
        if args.check:
            if not path.exists() or path.read_text()!=text:stale.append(str(path.relative_to(ROOT)))
        else:path.parent.mkdir(parents=True,exist_ok=True);path.write_text(text)
    if stale:print('\n'.join(stale));return 1
    print('Exploration guide '+('matches' if args.check else 'generated'));return 0


if __name__=='__main__':raise SystemExit(main())

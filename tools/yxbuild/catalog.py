"""生成任务声明。路径相对项目根；上游选择器相对 build/generated/<owner>。

Gradle 只向生成器的临时副本提供这些输入。空目录不沿用上次构建的数据；
CLI 仍按原来的文件布局执行，包括从 __file__ 解析路径的子脚本。
"""
from __future__ import annotations

import json
import shlex
import sys
from pathlib import Path
from tools.yxbuild import architecture

ROOT = Path(__file__).resolve().parents[2]
RES = 'src/main/resources/'
ASSET = RES + 'assets/yuanxian/'
DATA = RES + 'data/yuanxian/'
JAVA = 'src/main/java/com/example/yuanxian/'
LANG = ASSET + 'lang/*.json'
TAGS = RES + 'data/minecraft/tags/**'
FONT = ASSET + 'font/brush.ttf'
MODSET = ['exmod/mod_block_catalog.json', 'tools/buildgen/**', 'tools/json_to_nbt.py',
          'docs/ai-kb/references/blocks_121.json', 'tools/validate_structure_json.py', 'tools/validate_blueprint.py', 'tools/voxel_dump_to_structures.py']
BUILDING_BLOCKS = [ASSET + kind + '/' + name + '.json'
                   for kind in ('models/block', 'blockstates')
                   for name in ('alchemy_furnace', 'forging_table', 'spirit_soil', 'spirit_testing_stele',
                                'technique_inheritance_stele')]
LANGUAGE = ['tools/language_assets.py', LANG]
TREE_SHAPES = ['tools/texture_pack/__init__.py', 'tools/texture_pack/tree_shapes.py',
               'tools/texture_pack/planting.py', 'tools/texture_pack/trees.json']
MANOR = [*TREE_SHAPES, 'tools/lord_manors/**', 'tools/architecture_kit/**', 'tools/block_relief.py', 'tools/gen_alchemy_assets.py', 'blueprints/lord_manors/**',
         DATA + 'decoration/demon_pact_pillar.json']
CENTRAL = [*TREE_SHAPES, 'blueprints/province_capitals/central/**', 'web/yunshan-city/src/**',
           'blueprints/player_estates/zhongzhou_placement.json', 'blueprints/qianji/zhongzhou_infill.json',
           'blueprints/tianheng/sites.json',
           'web/yunshan-city/package*.json', 'tools/province_capitals/central/**',
           'tools/province_capitals/blueprint_plan/central.py',
           'tools/province_capitals/schema.py', 'tools/province_capitals/vegetation.py']
RESIDENCES = ['tools/residence_study/craft.py', 'tools/wilderness_landmarks/geometry.py',
              'tools/house_choices/model.py', 'tools/reference_courtyard/assembly_scene.py',
              'tools/reference_courtyard/assemblies.json', 'tools/reference_courtyard/window_layout.py']
HOUSING = ['blueprints/housing/**', 'tools/house_choices/**',
           'tools/reference_courtyard/**', *json.loads((ROOT / 'blueprints/housing/generator_inputs.json').read_text())]
REGIONS = ('beiyuan', 'donghai', 'donghuang', 'lingyue', 'moyu', 'nanjiang', 'ximo', 'zhongzhou')
REGIONAL = [region for region in REGIONS if region != 'zhongzhou']
CITY_BATCHES = {
    'province_capitals': 2,  # 中州导出器和七州共用导出器
    'province_capitals_v9': len(REGIONAL),
    'province_capitals_v10': len(REGIONS),
    'capital_facilities': len(REGIONAL),
    'capital_donors': len(REGIONAL),
}
CAPITAL = 'tools/province_capitals/'
BLUEPRINT = 'blueprints/province_capitals/'
CITY_COMPILERS = [CAPITAL + 'game/compile*.py', CAPITAL + 'game/capital_*.py', CAPITAL + 'game/market_support.py']
EARLY = [*MODSET, *CENTRAL, CAPITAL + 'game/compile.py', CAPITAL + 'regional/**',
         CAPITAL + 'environment_v3/**', CAPITAL + 'environment_design/**',
         CAPITAL + 'game/compile_v9.py', CAPITAL + 'game/compile_v10.py',
         BLUEPRINT + 'regional/**', BLUEPRINT + 'environment_v3/**', BLUEPRINT + 'environment_design/**',
         BLUEPRINT + 'catalog.json', 'blueprints/worldplan/rules_v8.json', 'blueprints/worldplan/rules_v9.json', 'blueprints/worldplan/rules_v10.json']
READER = ['tools/runtime_resources/' + name + '.py' for name in
          ('read', 'model', 'records', 'mesh_parts', 'city_rows', 'reference_deflate')]
CAPITAL_INPUTS = ['config/roads/capital_zhongzhou_port.json', 'config/roads/prototype.json', 'tools/worldplan/decoration.py', 'tools/regiongen/bay_assets.py',
                  'tools/player_economy_sites.py', 'blueprints/economy/town_boards.json',
                  'blueprints/tianheng/**', 'tools/tianheng/**', *MANOR, 'tools/language_assets.py', *HOUSING, *EARLY,
                  'blueprints/qianji/**', 'tools/qianji/**', 'blueprints/player_estates/**', 'tools/player_estates/**',
                  'blueprints/worldplan/rules_v11.json', DATA + 'world_sim/rules.json', 'blueprints/street_furniture/**',
                  BLUEPRINT + 'blueprint_plan/**', BLUEPRINT + 'market/**', DATA + 'market/**',
                  'tools/street_furniture/**', 'blueprints/capital_waystones/**', 'tools/capital_waystones/**',
                  CAPITAL + 'blueprint_plan/**', CAPITAL + 'environment_v4/**', BLUEPRINT + 'environment_v4/**',
                  CAPITAL + 'inner_neighborhoods/**', BLUEPRINT + 'inner_neighborhoods/**', *CITY_COMPILERS,
                  'tools/gen_meridian_figure.py', 'tools/road_port_sources.py', *READER,
                  'tools/preview_structure.py', 'tools/block_colors.json', 'tools/web/*.js',
                  ASSET + 'models/block/demon_pact_pillar/part_*.json', FONT]
RENOVATION = [BLUEPRINT + 'renovation/**', CAPITAL + 'renovation/**/*.py',
              'docs/design/provincial-renovation/2026-12-08/*.zip',
              'docs/design/provincial-renovation/2026-12-08/gates/gates.json']
DUNGEON_LOOT = ['tools/dungeons/loot.py', 'blueprints/wilderness/dungeons/loot.json']
WORLD = ['blueprints/wilderness/**', 'tools/wilderness_habitats/**', 'tools/wilderness_landmarks/**',
         DATA + 'worldgen/region_profile/**', 'tools/dungeons/**/*.py',
         'blueprints/worldplan/lotus_mountain/**', 'tools/lotus_mountain/**',
         'blueprints/worldplan/folded_ridge/**', 'tools/folded_ridge/**/*.py', 'tools/wonders/**/*.py',
         'tools/gen_qingfeng_sword_model.py',
         'blueprints/worldplan/provincial_biomes.json', 'tools/field_encounters/provincial.py', 'tools/field_encounters/items.py', 'tools/equipment/**']
ARTS = ['tools/realm_arts_runtime/**', 'tools/realm_arts_preview/**', 'tools/early_realm_arts/arts.json',
        'tools/golden_core_arts/arts.json', 'tools/ascendant_arts/arts.json', 'tools/elemental_arts/arts.json']
EXCLUDE = ['**/__pycache__/**', '**/*.pyc', '**/*.pyo', '**/.pytest_cache/**', '**/node_modules/**', '**/.DS_Store']
JOBS = {}
FRAGMENTS = {'lord_manors', 'qianji', 'housing', 'kitchen', 'beast_materials', 'bags', 'tree_pack',
             'technique_growth', 'street_furniture', 'roads', 'encounters'}


def job(name, owner, command, sources, *, upstream=None, package=True, tracked=False,
        exclude=(), check=False, node=False):
    """每个 owner 独占一棵输出树。tracked 表示脚本仍用 src 或 guidebook 作输出根。"""
    if owner in JOBS:
        raise ValueError(f'输出归属重复：{owner}')
    args = shlex.split(command)
    scripts = [args[0]] if args[0].endswith('.py') else []
    paths = set([*sources, *scripts, 'tools/__init__.py'])
    if owner in FRAGMENTS:
        paths.difference_update((LANG, TAGS))
    JOBS[owner] = dict(task=name, owner=owner, args=args, sources=sorted(paths), exclude=[*EXCLUDE, *exclude],
                       upstream=upstream or {}, package=package and not check, tracked=tracked, check=check, node=node)
    if owner in FRAGMENTS:
        JOBS[owner]['fragment'] = True
    if owner in ('encounters', 'capital_world', 'sect_blueprints', 'tianheng'):
        JOBS[owner]['scopedLanguage'] = True
    if owner in CITY_BATCHES:
        JOBS[owner]['parallelCities'] = CITY_BATCHES[owner]
    if owner == 'capital_donors':
        import importlib.metadata as packages
        try:
            JOBS[owner]['scipy'] = packages.version('scipy')
        except packages.PackageNotFoundError:
            JOBS[owner]['scipy'] = 'missing'
    if owner in ('lord_manors', 'capital_facilities', 'capital_world', 'housing_geometry') or owner.startswith('city_'):
        # native_trees.engine_versions 仅核对游戏和加载器的版本；模组发版不改变树形。
        properties = (ROOT / 'gradle.properties').read_text().splitlines()
        JOBS[owner]['engine'] = [s for s in properties if s.startswith(('minecraft_version=', 'neo_version='))]


job('yxTreePack', 'tree_pack', '-m tools.texture_pack.generate',
    [*TREE_SHAPES, 'tools/texture_pack/generate.py', 'tools/texture_pack/pack.py',
     'tools/texture_pack/paths.py', 'tools/texture_pack/textures/trees/**'], tracked=True)
job('yxStructureLibrary', 'structures',
    'tools/generate_all_structures.py --library-only --mc-version 1.21.1 --output src/main/resources/data/yuanxian/structure',
    [*MODSET, 'tools/generate_*library.py', 'tools/generate_mod_block_fallbacks.py',
     DATA + 'plaque_bindings.json', DATA + 'painting_variant/inscription/**',
     ASSET + 'textures/painting/inscription/**', 'docs/rockery_compressed.json', 'examples/test_house_03.json'],
    tracked=True)
job('yxEncounterAssets', 'encounters', 'tools/generate_all_structures.py --encounters-only',
    [*MODSET, *LANGUAGE, 'tools/gen_danxia_ruin.py', 'tools/gen_combat_ruins.py', 'tools/gen_thunder_tiger_lair.py',
     'tools/gen_legacy_encounters.py', 'tools/gen_qingfeng_sword_model.py', 'tools/legacy_encounters/**',
     'tools/held_gear/forms.py', 'tools/held_gear/relics.py', 'equipment/weapons/held/pigments.json',
     'tools/forging/mesh_profiles.py', 'tools/forging/tool_components.py',
     'tools/gen_demon_trial.py', 'tools/wilderness_habitats/**', 'tools/reference_courtyard/**', 'tools/block_relief.py',
     'tools/player_homes/door_model.py', 'blueprints/player_homes/door_study.json',
     'tools/beastgen/**', 'tools/field_encounters/**', 'blueprints/worldplan/provincial_biomes.json',
     'blueprints/beasts/provincial_enemies/catalogue.json', 'art/items/zhenyue_ruler/material_tones.png',
     *['art/entities/' + mob['id'] + '/material_tones.png' for mob in
       json.loads((ROOT / 'tools/legacy_encounters/catalogue.json').read_text())['mobs']],
     'tools/gen_alchemy_assets.py', 'tools/item_icons/**', 'blueprints/wilderness/habitats.json',
     'genops/contracts/entities/**', 'tools/equipment/**', 'equipment/display.json', FONT,
     DATA + 'ruins/*.json', DATA + 'boss/*.json', DATA + 'yuanxian/technique/**', DATA + 'beast/index.json',
     DATA + 'combat/index.json', DATA + 'combat/style/basic_sword.json', TAGS], tracked=True)
job('generateLordManorAssets', 'lord_manors', 'tools/lord_manors/generate.py',
    [*MANOR, *MODSET, *LANGUAGE, 'config/roads/prototype.json'], tracked=True)
job('generateQianjiAssets', 'qianji', 'tools/qianji/generate_assets.py',
    [*MANOR, *CENTRAL, *MODSET, *LANGUAGE, 'blueprints/qianji/**', 'tools/qianji/**',
     'tools/player_estates/**', 'blueprints/player_estates/**', *EARLY,
     CAPITAL + 'blueprint_plan/**', BLUEPRINT + 'blueprint_plan/**', 'tools/preview_structure.py',
     'tools/block_colors.json', FONT], tracked=True, node=True)
job('generateQianjiAtmosphere', 'qianji_atmosphere', 'tools/qianji/generate_atmosphere.py',
    ['blueprints/qianji/**', 'tools/qianji/**', *MANOR, *MODSET, 'tools/language_assets.py', FONT], tracked=True)
job('generateStreetFurnitureAssets', 'street_furniture', 'tools/street_furniture/generate.py',
    ['blueprints/street_furniture/**', 'tools/street_furniture/**', 'tools/block_relief.py', FONT, LANG, TAGS,
     BLUEPRINT + 'blueprint_plan/road_surfaces.json', BLUEPRINT + 'central/game-spec.json',
     'blueprints/regiongen/bay_terraces_v1.json'], tracked=True)
job('generateWorkstationGui', 'workstation', 'tools/gen_workstation_gui.py',
    ['tools/gen_talisman_assets.py', 'tools/talisman/array_console.py',
     'tools/workstation_icon_art.py', 'tools/workstation_panel_art.py'], tracked=True)
job('generateTechniqueGrowth', 'technique_growth', 'tools/gen_technique_growth.py',
    ['tools/technique_growth/sample.json', LANG], tracked=True)
HOUSING_CODE = ['tools/housing/generate.py', 'tools/housing/materialize.py']
job('yxHousingGeometry', 'housing_geometry', '-m tools.housing.generate --geometry build/generated/housing_geometry',
    [*MODSET, *HOUSING, *MANOR, *RESIDENCES, CAPITAL+'quarters/**', BLUEPRINT+'quarters/trees.json',
     *['tools/residence_study/'+name+'.py' for name in (
         'homes', 'island', 'water_courts', 'library_bridge', 'workshop_courts', 'shanlang', 'chitao', 'yantai')]],
    package=False, node=True)
job('yxHousingJava', 'housing_java', '-m tools.housing.generate --registration build/generated/housing_geometry/groups.json',
    HOUSING_CODE, package=False, upstream={'housing_geometry': ['groups.json']})
job('generateHousingAssets', 'housing', '-m tools.housing.generate --resources build/generated/housing_geometry',
    [*HOUSING_CODE, *MODSET, *LANGUAGE, 'tools/housing/textures.json', 'tools/housing/preview.py',
     'tools/reference_courtyard/materials.py', 'tools/block_relief.py', 'tools/preview_structure.py', 'tools/block_colors.json',
     'tools/architecture_kit/**', 'tools/lord_manors/geometry.py'],
    tracked=True, upstream={'housing_geometry': ['houses.json', 'shapes.json', 'island.json']})
job('generateBeastMaterials', 'beast_materials', '-m tools.beast_materials.generate',
    [*LANGUAGE, 'tools/beast_materials/catalogue.json', 'tools/beast_materials/generate.py'], tracked=True)
job('generateKitchenAssets', 'kitchen', '-m tools.kitchen.generate',
    [*LANGUAGE, 'tools/kitchen/**', DATA + 'kitchen/rules.json'], tracked=True)
job('generateLogisticsAssets', 'logistics', '-m tools.logistics.generate --out build/generated/logistics/resources',
    ['tools/logistics/**', 'tools/gen_alchemy_assets.py', *LANGUAGE, TAGS])
job('generateStorageBags', 'bags', '-m tools.gen_storage_bags',
    ['tools/gen_storage_bags.py', *LANGUAGE, 'tools/beast_materials/catalogue.json', 'tools/forging/materials.json',
     'tools/legacy_encounters/catalogue.json', 'tools/wilderness_roster/catalogue.json', 'tools/ingot_shape.py',
     'tools/forging/minerals.*', 'tools/forging/mineral_*.py', 'tools/ore_textures/generate.py', 'tools/gen_alchemy_assets.py',
     'art/storage-bags/**', DATA + 'alchemy/rules.json', DATA + 'storage_bags/tiers.json',
     DATA + 'immortal_equipment/catalogue.json'], tracked=True)
job('generateNpcLifePlaces', 'npc_life', 'tools/gen_npc_life_places.py',
    [*MODSET, *BUILDING_BLOCKS, 'blueprints/npc_life/**', 'blueprints/yunshan/**', 'blueprints/worldplan/**',
     'tools/yunshan/**', 'tools/worldplan/**'], tracked=True)
job('generateExplorationGuide', 'guide', 'tools/gen_exploration_guide.py',
    [DATA + 'exploration/rules.json', DATA + 'exploration/bosses.json', LANG], package=False, tracked=True)
job('yxBrandJava', 'brand_java', 'tools/gen_branding.py --check-java',
    ['tools/branding.json', 'tools/language_assets.py', JAVA + 'ModBrand.java'], check=True)
job('generateModBranding', 'brand', 'tools/gen_branding.py',
    ['tools/branding.json', *LANGUAGE, 'settings.gradle', 'gradle.properties',
     RES + 'META-INF/neoforge.mods.toml', RES + 'pack.mcmeta'], package=False, tracked=True)
job('packNpcResources', 'npc_packed', '-m tools.npcgen.pack --output build/generated/npc_packed/resources',
    ['tools/npcgen/pack.py', 'tools/npcgen/packing.json', ASSET + 'npc/*_model.json', ASSET + 'npc/*_animations.json'])
job('generateRealmArtAssets', 'realm_arts', 'tools/realm_arts_runtime/generate.py --out build/generated/realm_arts/resources',
    [*ARTS, 'tools/language_assets.py'], node=True)
job('generateCombatTargeting', 'combat_targeting',
    'tools/combat_targeting/generate.py --out build/generated/combat_targeting/resources',
    [*ARTS, 'tools/language_assets.py', 'tools/combat_targeting/**', DATA + 'yuanxian/technique/*.json',
     DATA + 'combat/index.json', DATA + 'combat/basic_combat.json', DATA + 'combat/style/*.json'])
job('generateTianhengAssets', 'tianheng', '-m tools.tianheng.components --out build/generated/tianheng/resources',
    ['tools/block_relief.py', 'tools/language_assets.py', 'blueprints/tianheng/architecture.json', 'tools/tianheng/components.py'])
job('generateStarterMineAssets', 'starter_mine', '-m tools.starter_mine.generate',
    [*MODSET, 'blueprints/starter_mine/**', 'tools/starter_mine/**'])
job('generateQuestRealms', 'quest_realms', '-m tools.quest_realms.game --out build/generated/quest_realms/resources',
    ['blueprints/quest_realms/**', 'tools/quest_realms/**', 'tools/structure_variants.py', *MODSET])
job('generateQianzhenStoryAssets', 'qianzhen',
    'tools/qianzhen/story_assets.py --opening --out build/generated/qianzhen/resources',
    [*MODSET, *BUILDING_BLOCKS, 'blueprints/qianzhen/**', 'blueprints/qianzhen_opening/**', 'tools/qianzhen/**', 'tools/yunshan/**'])
job('generateQianzhenRegionAssets', 'qianzhen_region', '-m tools.regiongen.qianzhen_assets',
    [*MODSET, *BUILDING_BLOCKS, 'blueprints/qianzhen/**', 'blueprints/regiongen/qianzhen_region_v1.json',
     'tools/qianzhen/**', 'tools/yunshan/**', 'tools/regiongen/qianzhen_assets.py'])
job('generateBayTerracesAssets', 'regiongen', '-m tools.regiongen.bay_assets',
    [*MODSET, *BUILDING_BLOCKS, 'blueprints/regiongen/**', 'blueprints/yunshan/**', 'tools/regiongen/**', 'tools/yunshan/**',
     'tools/worldplan/decoration.py', 'blueprints/economy/settlement_board.json'])
job('generateWorldPlanAssets', 'worldplan', 'tools/worldplan/generate_assets.py',
    [*MODSET, *BUILDING_BLOCKS, *[f'blueprints/worldplan/rules_v{i}.json' for i in range(1, 8)], 'blueprints/worldplan/yunshan_placeholder_v1.json', 'blueprints/worldplan/compatible_v4.json', 'blueprints/yunshan/**', DATA + 'worldgen/region_profile/**',
     'tools/worldplan/**', 'tools/yunshan/**', 'tools/regiongen/**'], package=False,
    upstream={'regiongen': ['resources/**'], 'qianzhen_region': ['resources/**']})
job('yxCapitalBase', 'capital_base',
    'tools/worldplan/generate_assets.py --capital-base build/generated/capital_base/base.json',
    [*MODSET, *[f'blueprints/worldplan/rules_v{i}.json' for i in (1, 3, 5, 7)],
     DATA + 'worldgen/region_profile/**', 'tools/worldplan/decoration.py', 'tools/regiongen/**', 'tools/yunshan/**'],
    package=False, upstream={'regiongen': ['resources/data/yuanxian/regiongen/bay_terraces_v1.json']})
TOWN_MATERIALS = ['tools/lord_manors/town_materials.py', 'tools/block_relief.py', 'blueprints/lord_manors/town_materials.json']
PREVIEW_LIBS = ['web/yunshan-city/vendor/three.module.min.js', 'tools/web/three.min.js', 'tools/web/OrbitControls.js']


def capital_files(version, region):
    return [f'resources/data/yuanxian/{kind}/{version}/capital_{region}/**'
            for kind in ('capitals', 'structure/province_capitals')]


def environment_bases(regions):
    inputs = {}
    for region in regions:
        plan = ROOT / BLUEPRINT / 'environment_v3/cities' / (region + '.json')
        version = json.loads(plan.read_bytes())['base_version']
        owner = {'v1': 'province_capitals', 'v2': 'province_capitals_v9'}[version]
        inputs.setdefault(owner, []).extend(capital_files(version, region))
    return inputs


PRESET = 'resources/data/yuanxian/worldgen/world_preset/cultivation.json'
V8_INPUTS = [PRESET, 'resources/data/yuanxian/worldplan/frozen_v8.json',
             'resources/data/yuanxian/capitals/v1/*/city.json']
for definition in json.loads((ROOT / 'blueprints/worldplan/rules_v9.json').read_bytes())['assets']['cities']:
    if definition['resource_version'] == 'v1':
        V8_INPUTS.extend(capital_files('v1', definition['region_id']))

job('generateProvinceCapitalAssets', 'province_capitals', 'tools/yxbuild/capital_exports.py v8',
    [*MODSET, *CENTRAL, CAPITAL + 'game/compile.py', CAPITAL + 'regional/*.py',
     CAPITAL + 'regional/game_viewer.js', CAPITAL + 'regional/game_template.html', BLUEPRINT + 'regional/**',
     BLUEPRINT + 'catalog.json', 'blueprints/worldplan/rules_v8.json', *PREVIEW_LIBS],
    exclude=[BLUEPRINT + 'regional/v2/**'],
    package=False, node=True, upstream={'capital_base': ['base.json']})
job('generateProvinceCapitalV9Assets', 'province_capitals_v9', 'tools/yxbuild/capital_exports.py v9',
    [*MODSET, *PREVIEW_LIBS, *TOWN_MATERIALS, CAPITAL + 'game/compile.py', CAPITAL + 'game/compile_v9.py',
     CAPITAL + 'regional/v2/**', BLUEPRINT + 'regional/v2/**', BLUEPRINT + 'catalog.json',
     'blueprints/worldplan/rules_v8.json', 'blueprints/worldplan/rules_v9.json'],
    package=False, upstream={'province_capitals': V8_INPUTS})
BASE = environment_bases(REGIONS)
BASE.setdefault('province_capitals_v9', []).extend([PRESET, 'resources/data/yuanxian/worldplan/frozen_v9.json'])
job('generateProvinceCapitalV10Assets', 'province_capitals_v10', 'tools/yxbuild/capital_exports.py v10',
    [*MODSET, *TOWN_MATERIALS, CAPITAL + 'game/compile.py', CAPITAL + 'game/compile_v9.py',
     CAPITAL + 'game/compile_v10.py', CAPITAL + 'regional/v2/**', CAPITAL + 'environment_v3/**',
     CAPITAL + 'environment_design/**', BLUEPRINT + 'environment_v3/**', BLUEPRINT + 'environment_design/**',
     BLUEPRINT + 'catalog.json', 'blueprints/worldplan/rules_v10.json'], package=False, upstream=BASE)
job('generateSectBlueprintAssets', 'sect_blueprints', 'tools/sect_blueprints/runtime.py',
    [*MODSET, *MANOR, 'tools/language_assets.py', 'tools/sect_blueprints/**', 'blueprints/sects/**', 'tools/web/*.js',
     CAPITAL + 'regional/v2/**', CAPITAL + 'blueprint_plan/nbt_entities.py', CAPITAL + 'blueprint_plan/atomic_blocks.py',
     ASSET + 'models/block/demon_pact_pillar/part_*.json'],
    upstream={'structures': ['resources/data/yuanxian/structure/' + pattern + '*.nbt' for pattern in
                             ('sect_', 'scripture_pavilion_', 'disciple_quarters_', 'alchemy_room_', 'bell_drum_tower_')]})

# 独立检查器在原始已跟踪输入上只读运行；不借用校验来生产后续依赖。
def check_names(*names):
    folders = [ASSET + 'blockstates/', ASSET + 'models/block/', ASSET + 'models/item/',
               ASSET + 'textures/block/', ASSET + 'textures/item/', DATA + 'loot_table/blocks/',
               DATA + 'recipe/', DATA + 'advancement/recipes/misc/']
    return [folder + name for folder in folders for name in names]


for task, owner, command, other in [
    ('verifySwordQiDecorationAssets', 'sword_qi', 'tools/gen_sword_qi_decoration.py',
     [ASSET + 'sword_qi/appearance.json', 'tools/item_icons/**', *check_names('sword_qi_*')]),
    ('verifyDemonPactPillarAssets', 'pillar', 'tools/demon_pact_pillar/generate.py',
     ['tools/demon_pact_pillar/**', DATA + 'decoration/demon_pact_pillar.json',
      *check_names('demon_pact_pillar.json', 'demon_pact_pillar/**')]),
    ('verifyProductionAssets', 'production', 'tools/gen_production_assets.py',
     ['tools/production/**', 'tools/item_icons/**', 'tools/gathering/visual.json', DATA + 'production/rules.json',
      DATA + 'worldgen/*/natural_mine_eye.json', DATA + 'neoforge/biome_modifier/add_natural_mine_eyes.json',
      TAGS, ASSET + 'textures/block/production_*.png', *check_names('*mine_*', '*conden*', '*crystal*')]),
    ('verifyIngotBlockAssets', 'ingot', '-m tools.gen_ingot_blocks',
     [JAVA + 'item/ModItems.java', 'tools/gen_ingot_blocks.py', 'equipment/ingot_blocks.json', 'equipment/ingot_blocks/**',
      DATA + 'immortal_equipment/catalogue.json', ASSET + 'textures/block/ingot_blocks/**', *check_names('*_block.json'),
      DATA + 'tags/*/ingot_blocks.json', RES + 'data/c/tags/*/storage_blocks.json',
      DATA + 'advancement/recipes/building_blocks/*_block.json']),
    ('verifyTreasureChestAssets', 'chest', '-m tools.gen_treasure_chests',
     [JAVA + 'block/TreasureChestGeometry.java', 'tools/gen_treasure_chests.py', 'blueprints/treasure_chests/**',
      'tools/branding.json', 'tools/equipment/**', 'equipment/display.json', 'tools/gen_qingfeng_sword_model.py',
      *check_names('*treasure_chest*', 'treasure_chest/**', 'technique_fragment.*')])
]:
    job(task, owner, command + ' --check', [*other, 'tools/gen_alchemy_assets.py', *LANGUAGE], check=True)


# V11：设施只做一次，施工、地图和城门各自按城失效。
CITY_CODE = ['tools/yxbuild/cities.py', CAPITAL + 'game/compile*.py']
ROAD_CODE = ['tools/yxbuild/gates.py', 'tools/gen_road_ports.py', 'tools/road_port_sources.py',
             *READER, 'tools/buildgen/nbtread.py', 'tools/namespace_migration.py',
             CAPITAL + 'game/compile.py']
RULES_11 = 'blueprints/worldplan/rules_v11.json'
FROZEN_10 = ['resources/data/yuanxian/worldplan/frozen_v10.json']
FINAL_CITIES = 'resources/data/yuanxian/capitals/v4/*/city.json'
V11 = 'province_capitals_v11'
CITY_RESOURCE = ['resources/data/yuanxian/capitals/v4/**', 'resources/data/yuanxian/structure/province_capitals/v4/**']
AUTHOR = BLUEPRINT + 'renovation/'
RULES_IN = [RULES_11, AUTHOR + 'cities.json', 'config/roads/prototype.json']
PORTS = {p['region']: p['layout'] for p in json.loads((ROOT / 'config/roads/prototype.json').read_text())['ports']}
job('yxCapitalRules', 'capital_rules', '-m tools.yxbuild.cities rules', [*CITY_CODE, *RULES_IN], package=False)
job('yxCapitalFacilities', 'capital_facilities', '-m tools.yxbuild.donors facilities',
    [*CAPITAL_INPUTS, 'tools/yxbuild/donors.py', 'tools/player_homes/door_model.py',
     'blueprints/player_homes/door_study.json', 'tools/equipment/**', *PREVIEW_LIBS], package=False, node=True,
    upstream={**environment_bases(['zhongzhou']), 'province_capitals_v10': capital_files('v3', 'zhongzhou'),
              'lord_manors': ['resources/data/yuanxian/lord_manors/**',
                              'resources/data/yuanxian/structure/lord_manors/**'],
              'qianji': ['model.json.gz', 'resources/data/yuanxian/qianji/**'],
              'street_furniture': ['resources/data/yuanxian/street_furniture/**'],
              'housing_geometry': ['houses.json', 'shapes.json'],
              'regiongen': ['resources/data/yuanxian/regiongen/bay_terraces_v1.json']})
job('yxCapitalDonors', 'capital_donors', '-m tools.yxbuild.donors neighborhoods',
    [*CAPITAL_INPUTS, 'tools/yxbuild/donors.py', 'tools/player_homes/door_model.py',
     'blueprints/player_homes/door_study.json', 'tools/equipment/**', *PREVIEW_LIBS],
    package=False, upstream={'capital_facilities': ['resources/**'],
                             'housing': ['resources/data/yuanxian/housing/**', 'roof_shapes.json'],
                             'street_furniture': ['resources/data/yuanxian/street_furniture/**']})
job('yxDungeonLoot', 'dungeon_loot', '-m tools.dungeons.loot --out build/generated/dungeon_loot/resources',
    [*DUNGEON_LOOT, 'blueprints/wilderness/dungeons/encounters.json',
     'tools/dungeons/__init__.py', 'tools/tianheng/components.py', 'tools/block_relief.py',
     DATA + 'wilderness/rules.json', DATA + 'exploration/personal_treasure.json',
     DATA + 'spirit_stones/denominations.json', DATA + 'forging/ingots.json', DATA + 'forging/industry.json',
     DATA + 'alchemy/rules.json', DATA + 'kitchen/rules.json', DATA + 'aptitudes/rules.json'])
job('yxWorldTemplates', 'capital_world', '-m tools.yxbuild.cities world',
    [*CITY_CODE, *WORLD, *MODSET, *MANOR, 'tools/language_assets.py', 'blueprints/qianji/**', 'tools/qianji/**',
     'tools/tianheng/**', 'blueprints/tianheng/**', 'tools/foliage.py', FONT], package=False, node=True, exclude=DUNGEON_LOOT)
HOUSE_RULES = BLUEPRINT + 'regional/v2/cities/'
WAYSTATIONS = 'blueprints/capital_waystones/sites.json'
WARD_CODE = ['tools/residence_study/'+name+'.py' for name in
             ('parcels', 'plots', 'reserves', 'streets', 'ward', *REGIONAL)]
CITY_TOOLS = [*CITY_CODE, *MODSET, *RESIDENCES, *WARD_CODE, DATA+'orchard/wangquan.json',
              CAPITAL+'quarters/**', BLUEPRINT+'quarters/**', 'config/roads/prototype.json',
              'tools/tianheng/components.py', 'tools/tianheng/runtime.py', 'tools/language_assets.py', *MANOR, 'tools/qianji/**', 'blueprints/qianji/**',
              'tools/road_port_sources.py', *READER,
              'tools/npcgen/__init__.py', 'tools/npcgen/street_roles.py', AUTHOR + 'streets.json',
              CAPITAL + 'blueprint_plan/road_surfaces.py', BLUEPRINT + 'blueprint_plan/road_surfaces.json',
              *CITY_COMPILERS, CAPITAL + 'blueprint_plan/nbt_entities.py', CAPITAL + 'central/**',
              CAPITAL + 'vegetation.py', CAPITAL + 'environment_design/**', CAPITAL + 'regional/v2/**',
              BLUEPRINT + 'environment_design/**', 'tools/worldplan/decoration.py', FONT, DATA + 'market/**']
job('yxCapitalCommon', 'capital_common', '-m tools.yxbuild.cities common',
    [*CITY_TOOLS, AUTHOR + 'cities.json', AUTHOR + 'landmark_lights.json', AUTHOR + 'landmarks.zip',
     CAPITAL + 'renovation/*.py', 'tools/npcgen/**/*.py', 'tools/npcgen/*.json', 'tools/beastgen/**/*.py',
     'tools/gen_qingfeng_sword_model.py', 'tools/equipment/**', 'equipment/display.json'], package=False)
for region in REGIONS:
    title = region.capitalize()
    local = [AUTHOR + 'landmark_lights.json', AUTHOR + 'landmarks.zip', AUTHOR + 'beiyuan.json',
             AUTHOR + 'beiyuan.npz', AUTHOR + region + '.*', AUTHOR + region + '_market.npz',
             CAPITAL + 'renovation/*.py', CAPITAL + 'renovation/region_rules/' + region + '.py', *RENOVATION[2:]]
    upstream = {'capital_donors': [p.removesuffix('**') + 'capital_' + region + '/**' for p in CITY_RESOURCE],
                'capital_rules': [region + '/rules.json'], 'province_capitals_v10': FROZEN_10}
    if region in REGIONAL:
        local.extend([CAPITAL + 'renovation/houses/*.py', HOUSE_RULES + region + '.json', WAYSTATIONS])
        upstream['housing'] = ['resources/data/yuanxian/housing/houses/*.json']
    if region == 'donghuang':
        local.append(RULES_11)
    job('yxCity' + title, 'city_' + region, '-m tools.yxbuild.cities city ' + region,
        [*CITY_TOOLS, *local], package=False, upstream=upstream)
    job('yxMap' + title, 'map_' + region, '-m tools.yxbuild.cities draw ' + region,
        [*CITY_CODE, 'tools/gen_town_maps.py', 'tools/gen_meridian_figure.py', 'tools/buildgen/nbtread.py'],
        package=False, upstream={'city_' + region: ['map.json', 'resources/data/yuanxian/capitals/**/*.gz',
                                                     'resources/data/yuanxian/structure/**']})
    job('yxGateWindow' + title, 'gate_window_' + region, '-m tools.yxbuild.gates window ' + region,
        [*ROAD_CODE, PORTS[region]], package=False,
        upstream={'city_' + region: CITY_RESOURCE, 'capital_rules': [region + '/gate.json']})
    job('yxGate' + title, 'gate_' + region, '-m tools.yxbuild.gates sample ' + region,
        [*ROAD_CODE, PORTS[region]], package=False, upstream={'gate_window_' + region: ['request.json', 'data/**']})

job('generateProvinceCapitalV11Assets', V11, '-m tools.yxbuild.cities finalize',
    [*CITY_TOOLS, *RENOVATION, HOUSE_RULES + '*.json', WAYSTATIONS, 'tools/npcgen/street.py',
     RULES_11, *WORLD, 'tools/regiongen/**', 'tools/yunshan/**',
     DATA + 'world_sim/rules.json', 'blueprints/worldplan/yunshan_placeholder_v1.json'],
    exclude=DUNGEON_LOOT, upstream={'capital_rules': ['*/rules.json'], 'capital_common': ['resources/**'],
              'capital_world': ['resources/**', 'hashes.json'],
              'province_capitals_v10': [*FROZEN_10, PRESET],
              'sect_blueprints': ['resources/**'], 'starter_mine': ['resources/**'],
              'regiongen': ['resources/data/yuanxian/regiongen/bay_terraces_v1.json'],
              **{'city_' + r: ['resources/**', 'check.json'] for r in REGIONS}})
job('generateTownMaps', 'town_maps', '-m tools.yxbuild.cities maps',
    [*CITY_CODE, 'tools/gen_town_maps.py', 'tools/gen_meridian_figure.py', 'tools/buildgen/nbtread.py'],
    upstream={V11: [FINAL_CITIES, 'resources/data/yuanxian/worldplan/frozen_v11.json'],
              **{'map_' + r: ['resources/**'] for r in REGIONS}})
job('yxArchitectureCatalog', 'architecture', '-m tools.yxbuild.architecture',
    ['tools/yxbuild/architecture.py', 'tools/lord_manors/surfaces.py'], upstream=architecture.inputs())
job('generateRoadPorts', 'roads', '-m tools.yxbuild.gates merge',
    [*ROAD_CODE, 'config/roads/**', 'tools/ningyuan_tree/vanilla_templates.json', LANG, TAGS],
    tracked=True, upstream={V11: [FINAL_CITIES], **{'gate_' + r: ['port.json'] for r in REGIONS},
                            'lord_manors': ['resources/assets/yuanxian/textures/block/lord_manors/**']})


def language_inputs(root):
    # 丹霞遗迹将功法名写入告示牌。古迹和野外小结构的构件校验只读取自己负责的中文键。
    # 两者都按本次实际值进入任务声明，普通界面文案不会使结构重新施工。
    from tools.language_assets import load_language
    zh = load_language((root / ASSET / 'lang/zh_cn.json').read_text(encoding='utf-8'))
    manual = json.loads((root / DATA / 'ruins/danxia.json').read_bytes())['manual'].split(':')[1]
    technique = json.loads((root / DATA / 'yuanxian/technique' / (manual + '.json')).read_bytes())
    key = technique['translation_key']
    return {
        'encounters': {key: zh[key]},
        'sect_blueprints': {k: v for k, v in zh.items() if k.startswith('block.yuanxian.sect_detail_')},
        'tianheng': {k: v for k, v in zh.items() if k.startswith('block.yuanxian.tianheng_')},
        'capital_world': {name: value for name, value in zh.items() if name.startswith(('block.yuanxian.dungeon_', 'block.yuanxian.wayside_', 'block.yuanxian.building_'))},
    }


def tool_versions():
    import importlib.metadata as packages
    import platform
    import shutil
    import subprocess
    import zlib

    info = {'python': platform.python_version(), 'system': platform.system(), 'machine': platform.machine(),
            'zlib': zlib.ZLIB_RUNTIME_VERSION}
    for name in ('Pillow', 'numpy', 'PyYAML'):
        try:
            info[name] = packages.version(name)
        except packages.PackageNotFoundError:
            info[name] = 'missing'
    if info['Pillow'] != 'missing':
        from PIL import features
        info['freetype'] = features.version_module('freetype2')
    node = shutil.which('node')
    return dict(python=info, node=subprocess.check_output([node, '--version'], text=True).strip() if node else 'missing')


if __name__ == '__main__':
    if sys.argv[1:] == ['--language-inputs']:
        print(json.dumps(language_inputs(ROOT)))
        sys.exit(0)
    from tools.runtime_resources.cache import reader_sources
    print(json.dumps(dict(jobs=JOBS, versions=tool_versions(),
                          readers=[file.relative_to(ROOT).as_posix() for file in reader_sources()])))
